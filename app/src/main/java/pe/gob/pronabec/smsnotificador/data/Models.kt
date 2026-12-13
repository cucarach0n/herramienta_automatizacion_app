package pe.gob.pronabec.smsnotificador.data

import com.google.gson.annotations.SerializedName

data class PingResponse(
    val ok: Boolean = false,
    val service: String = "",
    val timestamp: String = "",
)

data class SmsLot(
    val excelId: String = "",
    val nombreOriginal: String = "",
    val creadoEn: String = "",
    val total: Int = 0,
    val pendientes: Int = 0,
    val enviados: Int = 0,
    val errores: Int = 0,
    val sinTelefono: Int = 0,
)

data class SmsQueueItem(
    val id: String = "",
    val excelId: String = "",
    val filaExcel: Int = 0,
    val expediente: Int = 0,
    val dni: String = "",
    val nombre: String = "",
    val sigedo: String = "",
    val oficio: String = "",
    val carpetaOficio: String = "",
    val correlativo: Int = 1,
    val telefono: String = "",
    val telefonosRaw: String = "",
    val mensajeTexto: String = "",
    val fechaNotificacion: String = "",
    val estado: String = "PENDIENTE",
    val modoEvidencia: String? = null,
    val archivoEvidenciaPdf: String = "",
    val simInfo: String = "",
    val errorDetalle: String? = null,
    val enviadoEn: String? = null,
)

data class UpdatePhoneRequest(
    val telefono: String,
)

data class UpdateStatusRequest(
    val estado: String,
    val simInfo: String? = null,
    val errorDetalle: String? = null,
)

data class UploadEvidenceResponse(
    val ok: Boolean = false,
    val fileName: String = "",
    val replicadoTrabajados: Boolean = false,
    val item: SmsQueueItem? = null,
)

data class SimOption(
    val subscriptionId: Int,
    val label: String,
    val carrierName: String,
)
