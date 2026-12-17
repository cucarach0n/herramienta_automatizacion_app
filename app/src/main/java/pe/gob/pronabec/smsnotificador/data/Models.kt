package pe.gob.pronabec.smsnotificador.data

data class PingResponse(
    val ok: Boolean = false,
    val service: String = "",
    val timestamp: String = "",
)

data class MobileUser(
    val id: String = "",
    val username: String = "",
    val nombreCompleto: String = "",
    val email: String? = null,
    val rol: String = "OPERADOR",
    val mustChangePassword: Boolean = false,
)

data class MobileLoginRequest(
    val username: String,
    val password: String,
    val deviceName: String? = null,
)

data class MobileQrLoginRequest(
    val code: String,
    val deviceName: String? = null,
)

data class QrLoginPayload(
    val v: Int = 1,
    val app: String = "",
    val serverUrl: String = "",
    val code: String = "",
)

data class MobileRefreshRequest(
    val refreshToken: String,
    val deviceName: String? = null,
)

data class MobileLogoutRequest(
    val refreshToken: String? = null,
)

data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String,
)

data class MobileAuthResponse(
    val ok: Boolean = false,
    val accessToken: String = "",
    val refreshToken: String = "",
    val accessExpiresInSeconds: Int = 900,
    val user: MobileUser = MobileUser(),
)

data class MeResponse(
    val user: MobileUser = MobileUser(),
)

data class SimpleOkResponse(
    val ok: Boolean = false,
)

data class OperatorItem(
    val id: String = "",
    val username: String = "",
    val nombreCompleto: String = "",
    val rol: String = "OPERADOR",
    val activo: Boolean = true,
    val totalLotes: Int = 0,
)

data class LotOwner(
    val id: String = "",
    val username: String = "",
    val nombreCompleto: String = "",
)

data class SmsLot(
    val excelId: String = "",
    val nombreOriginal: String = "",
    val creadoEn: String = "",
    val creadoPorUsuarioId: String? = null,
    val owner: LotOwner? = null,
    val canExecute: Boolean = false,
    val isDelegatedAdmin: Boolean = false,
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
    val enviadoPorUsuarioId: String? = null,
)

data class ApkReleaseInfo(
    val available: Boolean = false,
    val versionName: String = "",
    val versionCode: Int = 0,
    val originalName: String = "",
    val fileName: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val releaseNotes: String = "",
    val uploadedAt: String? = null,
    val uploadedBy: LotOwner? = null,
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
