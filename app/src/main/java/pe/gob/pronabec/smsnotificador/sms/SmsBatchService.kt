package pe.gob.pronabec.smsnotificador.sms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import pe.gob.pronabec.smsnotificador.data.ApiClientFactory
import pe.gob.pronabec.smsnotificador.data.AppPreferences
import pe.gob.pronabec.smsnotificador.data.AuthEvents
import pe.gob.pronabec.smsnotificador.data.UpdateStatusRequest
import pe.gob.pronabec.smsnotificador.pdf.SmsEvidencePdfGenerator
import retrofit2.HttpException
import java.util.Date

data class BatchProgressState(
    val running: Boolean = false,
    val excelId: String = "",
    val total: Int = 0,
    val processed: Int = 0,
    val sentOk: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val currentLabel: String = "",
)

class SmsBatchService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var stopRequested = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        serviceScope.launch {
            AuthEvents.sessionExpired.collect {
                stopRequested = true
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRequested = true
                _progress.value = _progress.value.copy(currentLabel = "Deteniendo tras finalizar SMS actual…")
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val excelId = intent.getStringExtra(EXTRA_EXCEL_ID).orEmpty()
                if (excelId.isBlank() || _progress.value.running) {
                    return START_NOT_STICKY
                }
                stopRequested = false
                startForeground(NOTIF_ID, buildNotification("Iniciando envío de SMS…"))
                serviceScope.launch {
                    runBatch(excelId)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runBatch(excelId: String) {
        val prefs = AppPreferences(applicationContext)
        val api = ApiClientFactory.get(applicationContext)
        val simOpt = SmsSenderHelper.listActiveSims(applicationContext)
            .firstOrNull { it.subscriptionId == prefs.selectedSubId }
        val simLabel = simOpt?.carrierName ?: "SIM Principal"

        try {
            val pending = api.listItems(excelId, estado = "PENDIENTE")
                .filter { it.telefono.isNotBlank() }

            _progress.value = BatchProgressState(
                running = true,
                excelId = excelId,
                total = pending.size,
                processed = 0,
                sentOk = 0,
                failed = 0,
                skipped = 0,
                currentLabel = "Preparando ${pending.size} SMS pendientes…",
            )

            var okCount = 0
            var failCount = 0
            var skippedCount = 0

            for ((idx, item) in pending.withIndex()) {
                if (stopRequested) break

                val stepText = "Enviando ${idx + 1}/${pending.size}: ${item.telefono} (Exp. ${item.expediente})"
                _progress.value = _progress.value.copy(currentLabel = stepText)
                updateNotification(stepText)

                // Reclamo atómico en Backend para evitar doble envío cuando propietario y Admin operan en paralelo
                var claimed = true
                try {
                    api.updateStatus(item.id, UpdateStatusRequest(estado = "ENVIANDO", simInfo = simLabel))
                } catch (e: HttpException) {
                    if (e.code() == 409) {
                        claimed = false
                        skippedCount += 1
                        val skipText = "Omitido (ya procesado en otro dispositivo): ${item.telefono}"
                        _progress.value = _progress.value.copy(
                            processed = idx + 1,
                            skipped = skippedCount,
                            currentLabel = skipText,
                        )
                        updateNotification(skipText)
                    } else if (e.code() == 403) {
                        _progress.value = _progress.value.copy(
                            currentLabel = "Sin permiso: ${ApiClientFactory.extractErrorMessage(e)}",
                        )
                        break
                    }
                } catch (_: Exception) {
                }

                if (!claimed) {
                    continue
                }

                val sendRes = SmsSenderHelper.sendMultipartSms(
                    context = applicationContext,
                    phoneNumber = item.telefono,
                    message = item.mensajeTexto,
                    subscriptionId = prefs.selectedSubId,
                    simLabel = simLabel,
                    useE164 = prefs.useE164Prefix,
                    waitForDeliveryMs = 0L,
                )

                if (sendRes.ok) {
                    val sentAt = Date()
                    val estadoFinal = if (sendRes.delivered) "ENTREGADO" else "ENVIADO"
                    val estadoTextoPdf = if (sendRes.delivered) "Entregado" else "Enviado"
                    val pdfFile = SmsEvidencePdfGenerator.generateAndroid16SmsEvidencePdf(
                        context = applicationContext,
                        item = item,
                        sentAt = sentAt,
                        simInfo = simLabel,
                        deliveryStatus = estadoTextoPdf,
                    )
                    try {
                        val filePart = MultipartBody.Part.createFormData(
                            "file",
                            pdfFile.name,
                            pdfFile.asRequestBody("application/pdf".toMediaType()),
                        )
                        val textType = "text/plain".toMediaType()
                        api.uploadEvidence(
                            id = item.id,
                            file = filePart,
                            estado = estadoFinal.toRequestBody(textType),
                            modoEvidencia = "AUTO_PDF".toRequestBody(textType),
                            simInfo = "$simLabel (subId=${sendRes.effectiveSubId})".toRequestBody(textType),
                        )
                        okCount += 1
                    } catch (e: Exception) {
                        failCount += 1
                        try {
                            api.updateStatus(
                                item.id,
                                UpdateStatusRequest(
                                    estado = "ERROR",
                                    simInfo = simLabel,
                                    errorDetalle = "SMS enviado pero falló subida PDF: ${ApiClientFactory.extractErrorMessage(e)}",
                                ),
                            )
                        } catch (_: Exception) {
                        }
                    } finally {
                        pdfFile.delete()
                    }
                } else {
                    failCount += 1
                    try {
                        api.updateStatus(
                            item.id,
                            UpdateStatusRequest(
                                estado = "ERROR",
                                simInfo = simLabel,
                                errorDetalle = sendRes.error ?: "Error enviando SMS",
                            ),
                        )
                    } catch (_: Exception) {
                    }
                }

                _progress.value = _progress.value.copy(
                    processed = idx + 1,
                    sentOk = okCount,
                    failed = failCount,
                    skipped = skippedCount,
                )

                if (!stopRequested && idx < pending.lastIndex) {
                    delay(prefs.pauseSeconds * 1000L)
                }
            }
        } catch (e: Exception) {
            _progress.value = _progress.value.copy(
                currentLabel = "Error: ${ApiClientFactory.extractErrorMessage(e)}",
            )
        } finally {
            _progress.value = _progress.value.copy(
                running = false,
                currentLabel = if (stopRequested) "Envío detenido" else "Lote finalizado",
            )
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Envío de SMS — SGDTOOLS APP",
                NotificationManager.IMPORTANCE_LOW,
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SGDTOOLS APP")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "pe.gob.pronabec.smsnotificador.START_BATCH"
        const val ACTION_STOP = "pe.gob.pronabec.smsnotificador.STOP_BATCH"
        const val EXTRA_EXCEL_ID = "extra_excel_id"
        private const val CHANNEL_ID = "pronabec_sms_batch"
        private const val NOTIF_ID = 4101

        private val _progress = MutableStateFlow(BatchProgressState())
        val progress: StateFlow<BatchProgressState> = _progress
    }
}
