package pe.gob.pronabec.smsnotificador.sms

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import pe.gob.pronabec.smsnotificador.data.SimOption
import java.util.UUID

data class SmsSendResult(
    val ok: Boolean,
    val simInfo: String,
    val error: String? = null,
    val formattedPhone: String = "",
    val partsCount: Int = 0,
    val delivered: Boolean = false,
    val effectiveSubId: Int = -1,
    val sentErrorCode: Int = -1,
    val deliveryDetail: String = "",
)

object SmsSenderHelper {

    /**
     * Normaliza un celular peruano al formato internacional E.164 (+51XXXXXXXXX).
     */
    fun formatToE164Peru(phoneNumber: String): String {
        val raw = phoneNumber.trim()
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 9 && digits.startsWith("9") -> "+51$digits"
            digits.length == 11 && digits.startsWith("51") -> "+$digits"
            raw.startsWith("+") && digits.length >= 10 -> "+$digits"
            digits.length >= 9 -> "+51${digits.takeLast(9)}"
            else -> ""
        }
    }

    /**
     * Formatea el destino según preferencia: +51XXXXXXXXX (E.164) o XXXXXXXXX (9 dígitos locales).
     */
    fun formatDestination(phoneNumber: String, useE164: Boolean): String {
        val e164 = formatToE164Peru(phoneNumber)
        if (e164.isBlank()) return ""
        if (useE164) return e164
        val digits = e164.filter { it.isDigit() }
        return if (digits.length == 11 && digits.startsWith("51")) digits.substring(2) else digits
    }

    @SuppressLint("MissingPermission")
    fun listActiveSims(context: Context): List<SimOption> {
        val defaultSmsSubId = SubscriptionManager.getDefaultSmsSubscriptionId()
        val list = mutableListOf(
            SimOption(
                subscriptionId = -1,
                label = if (defaultSmsSubId > 0) {
                    "SIM Predeterminada SMS (subId $defaultSmsSubId)"
                } else {
                    "SIM Predeterminada del sistema"
                },
                carrierName = "Default",
            )
        )
        try {
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val active = sm?.activeSubscriptionInfoList ?: emptyList()
            for (info in active) {
                val carrier = info.carrierName?.toString()?.takeIf { it.isNotBlank() } ?: "Operadora"
                val slot = info.simSlotIndex + 1
                val isEsim = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info.isEmbedded
                val kind = if (isEsim) "eSIM" else "SIM"
                val isDefaultTag = if (info.subscriptionId == defaultSmsSubId) " ★" else ""
                list.add(
                    SimOption(
                        subscriptionId = info.subscriptionId,
                        label = "$kind $slot — $carrier (subId ${info.subscriptionId})$isDefaultTag",
                        carrierName = "$kind $carrier",
                    )
                )
            }
        } catch (_: Exception) {
            // Si falta permiso READ_PHONE_STATE se usa la SIM predeterminada
        }
        return list
    }

    private fun resolveSmsManager(context: Context, subscriptionId: Int): Pair<SmsManager, Int> {
        val effectiveSubId = if (subscriptionId > 0) {
            subscriptionId
        } else {
            val defSub = SubscriptionManager.getDefaultSmsSubscriptionId()
            if (defSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID && defSub > 0) defSub else -1
        }

        val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (effectiveSubId > 0) base.createForSubscriptionId(effectiveSubId) else base
        } else {
            @Suppress("DEPRECATION")
            if (effectiveSubId > 0) {
                SmsManager.getSmsManagerForSubscriptionId(effectiveSubId)
            } else {
                SmsManager.getDefault()
            }
        }
        return manager to effectiveSubId
    }

    /**
     * Envía un SMS real usando el subId explícito (eSIM/SIM o getDefaultSmsSubscriptionId),
     * captura SENT + errorCode real del módem y espera reporte DELIVERED (GSM Status Report TP-ST).
     */
    suspend fun sendMultipartSms(
        context: Context,
        phoneNumber: String,
        message: String,
        subscriptionId: Int,
        simLabel: String,
        useE164: Boolean = true,
        waitForDeliveryMs: Long = 10_000L,
    ): SmsSendResult {
        val destination = formatDestination(phoneNumber, useE164)
        if (destination.isBlank()) {
            return SmsSendResult(false, simLabel, "Número de celular inválido: $phoneNumber")
        }

        val (smsManager, effectiveSubId) = try {
            resolveSmsManager(context, subscriptionId)
        } catch (e: Exception) {
            return SmsSendResult(false, simLabel, "No se pudo obtener SmsManager: ${e.message}", destination)
        }

        val parts = smsManager.divideMessage(message)
        if (parts.isEmpty()) {
            return SmsSendResult(false, simLabel, "El texto del SMS está vacío", destination, effectiveSubId = effectiveSubId)
        }

        val token = UUID.randomUUID().toString()
        val actionSent = "pe.gob.pronabec.smsnotificador.SMS_SENT.$token"
        val actionDelivered = "pe.gob.pronabec.smsnotificador.SMS_DELIVERED.$token"

        val sentDeferred = CompletableDeferred<Triple<Boolean, String?, Int>>()
        val deliveredDeferred = CompletableDeferred<Pair<Boolean, String>>()

        var remainingSent = parts.size
        var firstError: String? = null
        var lastErrorCode = -1

        val sentReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val code = resultCode
                val errCode = intent?.getIntExtra("errorCode", -1) ?: -1
                if (errCode != -1) lastErrorCode = errCode
                if (code != Activity.RESULT_OK && firstError == null) {
                    val extra = if (errCode != -1) " (errorCode=$errCode)" else ""
                    firstError = when (code) {
                        SmsManager.RESULT_ERROR_NO_SERVICE -> "Sin servicio de red móvil$extra"
                        SmsManager.RESULT_ERROR_RADIO_OFF -> "Modo avión o radio apagada$extra"
                        SmsManager.RESULT_ERROR_NULL_PDU -> "Error de PDU al construir SMS$extra"
                        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Error genérico de operadora$extra"
                        else -> "Fallo de envío SMS (código $code)$extra"
                    }
                }
                remainingSent -= 1
                if (remainingSent <= 0 && !sentDeferred.isCompleted) {
                    sentDeferred.complete(Triple(firstError == null, firstError, lastErrorCode))
                }
            }
        }

        var remainingDelivered = parts.size
        var anyDeliveredOk = false
        var lastDeliveryMsg = ""

        val deliveredReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val pdu = intent?.getByteArrayExtra("pdu")
                val format = intent?.getStringExtra("format")
                var statusCode = -1
                if (pdu != null) {
                    try {
                        val msg = if (format != null) {
                            SmsMessage.createFromPdu(pdu, format)
                        } else {
                            @Suppress("DEPRECATION")
                            SmsMessage.createFromPdu(pdu)
                        }
                        statusCode = msg?.status ?: -1
                    } catch (_: Exception) {
                    }
                }

                if (resultCode == Activity.RESULT_OK && (statusCode == 0 || statusCode == -1)) {
                    anyDeliveredOk = true
                    lastDeliveryMsg = if (statusCode == 0) "Entregado ✓✓ (TP-ST=0)" else "Entregado ✓✓"
                } else if (statusCode in 32..63) {
                    lastDeliveryMsg = "Pendiente en red operadora (TP-ST=$statusCode)"
                } else if (statusCode >= 64) {
                    lastDeliveryMsg = "Rechazado por red (TP-ST=$statusCode)"
                } else {
                    lastDeliveryMsg = "Reporte entrega resultCode=$resultCode, TP-ST=$statusCode"
                }

                remainingDelivered -= 1
                if (remainingDelivered <= 0 && !deliveredDeferred.isCompleted) {
                    deliveredDeferred.complete(anyDeliveredOk to lastDeliveryMsg)
                }
            }
        }

        val requestDelivery = waitForDeliveryMs > 0L

        ContextCompat.registerReceiver(
            context,
            sentReceiver,
            IntentFilter(actionSent),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        if (requestDelivery) {
            ContextCompat.registerReceiver(
                context,
                deliveredReceiver,
                IntentFilter(actionDelivered),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        return try {
            val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag

            val sentIntents = ArrayList<PendingIntent>(parts.size)
            val deliveryIntents = if (requestDelivery) ArrayList<PendingIntent>(parts.size) else null
            for (idx in parts.indices) {
                val iSent = Intent(actionSent).setPackage(context.packageName)
                sentIntents.add(PendingIntent.getBroadcast(context, idx, iSent, flags))

                if (deliveryIntents != null) {
                    val iDel = Intent(actionDelivered).setPackage(context.packageName)
                    deliveryIntents.add(PendingIntent.getBroadcast(context, 1000 + idx, iDel, flags))
                }
            }

            if (parts.size == 1) {
                smsManager.sendTextMessage(
                    destination,
                    null,
                    parts[0],
                    sentIntents[0],
                    deliveryIntents?.get(0),
                )
            } else {
                smsManager.sendMultipartTextMessage(
                    destination,
                    null,
                    parts,
                    sentIntents,
                    deliveryIntents,
                )
            }

            val sentOutcome = withTimeoutOrNull(25_000L) { sentDeferred.await() }
                ?: return SmsSendResult(
                    ok = false,
                    simInfo = simLabel,
                    error = "Tiempo de espera agotado esperando confirmación SENT de la operadora",
                    formattedPhone = destination,
                    partsCount = parts.size,
                    effectiveSubId = effectiveSubId,
                )

            if (!sentOutcome.first) {
                return SmsSendResult(
                    ok = false,
                    simInfo = simLabel,
                    error = sentOutcome.second,
                    formattedPhone = destination,
                    partsCount = parts.size,
                    effectiveSubId = effectiveSubId,
                    sentErrorCode = sentOutcome.third,
                )
            }

            // Esperar reporte DELIVERED (GSM Status Report) solo si fue solicitado
            val deliveryOutcome = if (requestDelivery) {
                withTimeoutOrNull(waitForDeliveryMs) { deliveredDeferred.await() }
            } else {
                null
            }

            SmsSendResult(
                ok = true,
                simInfo = simLabel,
                error = null,
                formattedPhone = destination,
                partsCount = parts.size,
                delivered = deliveryOutcome?.first == true,
                effectiveSubId = effectiveSubId,
                sentErrorCode = sentOutcome.third,
                deliveryDetail = if (!requestDelivery) {
                    "Enviado a red (SENT OK)"
                } else {
                    deliveryOutcome?.second ?: "Sin reporte DELIVERED en ${waitForDeliveryMs / 1000}s (enviado a red)"
                },
            )
        } catch (se: SecurityException) {
            SmsSendResult(false, simLabel, "Permiso SEND_SMS denegado: ${se.message}", destination, parts.size, effectiveSubId = effectiveSubId)
        } catch (e: Exception) {
            SmsSendResult(false, simLabel, "Error enviando SMS: ${e.message}", destination, parts.size, effectiveSubId = effectiveSubId)
        } finally {
            try {
                context.unregisterReceiver(sentReceiver)
            } catch (_: Exception) {
            }
            if (requestDelivery) {
                try {
                    context.unregisterReceiver(deliveredReceiver)
                } catch (_: Exception) {
                }
            }
        }
    }
}
