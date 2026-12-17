package pe.gob.pronabec.smsnotificador.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.gob.pronabec.smsnotificador.data.ApiClientFactory
import pe.gob.pronabec.smsnotificador.data.AppPreferences
import pe.gob.pronabec.smsnotificador.data.AuthStorage
import pe.gob.pronabec.smsnotificador.data.MobileLoginRequest
import pe.gob.pronabec.smsnotificador.data.MobileQrLoginRequest
import pe.gob.pronabec.smsnotificador.data.MobileUser
import pe.gob.pronabec.smsnotificador.data.QrLoginPayload
import pe.gob.pronabec.smsnotificador.ui.theme.BrandIconWithSantaHat
import pe.gob.pronabec.smsnotificador.ui.theme.ChristmasGarlandStrip
import pe.gob.pronabec.smsnotificador.ui.theme.ChristmasSnowfallOverlay
import pe.gob.pronabec.smsnotificador.ui.theme.HOLIDAY_GREETING
import pe.gob.pronabec.smsnotificador.ui.theme.SgdTheme

@Composable
fun LoginScreen(
    prefs: AppPreferences,
    authStorage: AuthStorage,
    initialNotice: String? = null,
    onLoginSuccess: (MobileUser) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gson = remember { Gson() }

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var qrLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf(initialNotice) }

    var showServerConfig by remember { mutableStateOf(false) }
    var serverUrl by remember { mutableStateOf(prefs.serverUrl) }
    var pingStatus by remember { mutableStateOf<String?>(null) }

    var pendingQrServerConfirm by remember { mutableStateOf<QrLoginPayload?>(null) }

    fun redeemQrCode(code: String, targetServerUrl: String) {
        val cleanUrl = targetServerUrl.trim().trimEnd('/')
        if (cleanUrl.isNotEmpty()) {
            prefs.serverUrl = cleanUrl
            serverUrl = cleanUrl
            ApiClientFactory.invalidateCache()
        }
        scope.launch {
            qrLoading = true
            errorMsg = null
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClientFactory.get(context, prefs.serverUrl).mobileQrLogin(
                        MobileQrLoginRequest(
                            code = code,
                            deviceName = ApiClientFactory.currentDeviceName(),
                        ),
                    )
                }
                authStorage.saveSession(res.accessToken, res.refreshToken, res.user)
                onLoginSuccess(res.user)
            } catch (e: Exception) {
                errorMsg = ApiClientFactory.extractErrorMessage(
                    e,
                    "No se pudo validar el código QR. Genera uno nuevo en la web e intenta otra vez.",
                )
            } finally {
                qrLoading = false
            }
        }
    }

    fun startQrScan() {
        errorMsg = null
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()

        val scanner = GmsBarcodeScanning.getClient(context, options)
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val raw = barcode.rawValue?.trim().orEmpty()
                if (raw.isEmpty()) {
                    errorMsg = "El código QR escaneado está vacío."
                    return@addOnSuccessListener
                }
                val parsed = try {
                    gson.fromJson(raw, QrLoginPayload::class.java)
                } catch (_: Exception) {
                    null
                }
                if (parsed == null || parsed.app != "SGDTOOLS_APP" || parsed.code.isBlank()) {
                    errorMsg = "Este código QR no pertenece a SGDTOOLS APP."
                    return@addOnSuccessListener
                }

                val qrUrl = parsed.serverUrl.trim().trimEnd('/')
                val currentUrl = serverUrl.trim().trimEnd('/')
                val isQrLocalhost = qrUrl.contains("localhost", ignoreCase = true) ||
                    qrUrl.contains("127.0.0.1")

                val validExternalQrUrl = qrUrl.startsWith("https://", ignoreCase = true) ||
                    qrUrl.startsWith("http://", ignoreCase = true)

                if (validExternalQrUrl && !isQrLocalhost && !qrUrl.equals(currentUrl, ignoreCase = true)) {
                    pendingQrServerConfirm = parsed.copy(serverUrl = qrUrl)
                } else {
                    redeemQrCode(parsed.code, currentUrl)
                }
            }
            .addOnFailureListener { e ->
                errorMsg = "No se pudo abrir el escáner QR de Google: ${e.message ?: "verifica Google Play Services"}."
            }
    }

    fun submitLogin() {
        val u = username.trim()
        val p = password
        if (u.isEmpty() || p.isEmpty()) {
            errorMsg = "Ingresa tu usuario (username) y contraseña."
            return
        }
        prefs.serverUrl = serverUrl.trim().trimEnd('/')
        ApiClientFactory.invalidateCache()

        scope.launch {
            loading = true
            errorMsg = null
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClientFactory.get(context, prefs.serverUrl).mobileLogin(
                        MobileLoginRequest(
                            username = u,
                            password = p,
                            deviceName = ApiClientFactory.currentDeviceName(),
                        ),
                    )
                }
                authStorage.saveSession(res.accessToken, res.refreshToken, res.user)
                onLoginSuccess(res.user)
            } catch (e: Exception) {
                errorMsg = ApiClientFactory.extractErrorMessage(
                    e,
                    "No se pudo iniciar sesión. Verifica tu conexión y credenciales.",
                )
            } finally {
                loading = false
            }
        }
    }

    val anyLoading = loading || qrLoading
    val themeColors = SgdTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = themeColors.loginGradient,
                ),
            ),
    ) {
        // Nieve sutil de fondo durante la ventana navideña (1 dic – 6 ene)
        ChristmasSnowfallOverlay(
            modifier = Modifier.fillMaxSize(),
            flakeCount = 28,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            ) {
                // Cabecera institucional
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(themeColors.headerBg)
                        .padding(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BrandIconWithSantaHat(
                        icon = Icons.Default.Sms,
                        boxSize = 54.dp,
                        iconSize = 28.dp,
                        cornerRadius = 16.dp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "SGDTOOLS APP",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                    )
                    if (themeColors.isChristmas) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = themeColors.festivePillBg,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, themeColors.festivePillBorder),
                        ) {
                            Text(
                                text = "✦ $HOLIDAY_GREETING",
                                color = themeColors.festivePillText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        text = "Envío SMS y Evidencia PDF · Acceso autorizado",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                ChristmasGarlandStrip()

                // Formulario
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!errorMsg.isNullOrBlank()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = errorMsg ?: "",
                                color = Color(0xFFB91C1C),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Usuario (username)") },
                        placeholder = { Text("Ej. admin o jperez") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !anyLoading,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next,
                        ),
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "Ocultar" else "Mostrar",
                                )
                            }
                        },
                        visualTransformation = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !anyLoading,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitLogin() }),
                    )

                    Button(
                        onClick = { submitLogin() },
                        enabled = !anyLoading && username.isNotBlank() && password.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = themeColors.primaryButton),
                    ) {
                        if (loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Ingresando…")
                        } else {
                            Text("Iniciar Sesión", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Divisor + Acceso rápido por código QR
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFFE2E8F0))
                        Text(
                            text = "  o acceso rápido  ",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFFE2E8F0))
                    }

                    OutlinedButton(
                        onClick = { startQrScan() },
                        enabled = !anyLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        if (qrLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Validando código QR…")
                        } else {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Ingresar con código QR", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    Text(
                        text = "¿Olvidaste tu contraseña o necesitas una cuenta? Solicita el restablecimiento o creación al Administrador del sistema.",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Configuración opcional de servidor antes del login
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        TextButton(onClick = { showServerConfig = !showServerConfig }) {
                            Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (showServerConfig) "Ocultar servidor" else "Configurar servidor",
                                fontSize = 12.sp,
                            )
                        }
                    }

                    AnimatedVisibility(visible = showServerConfig) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = serverUrl,
                                onValueChange = { serverUrl = it },
                                label = { Text("URL del Servidor") },
                                placeholder = { Text("https://sgdtools.soporgram.com") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        prefs.serverUrl = serverUrl.trim().trimEnd('/')
                                        ApiClientFactory.invalidateCache()
                                        scope.launch {
                                            pingStatus = "Probando conexión…"
                                            try {
                                                val r = withContext(Dispatchers.IO) {
                                                    ApiClientFactory.get(context, prefs.serverUrl).ping()
                                                }
                                                pingStatus = "Conectado OK: ${r.service}"
                                            } catch (e: Exception) {
                                                pingStatus = "Sin conexión: ${ApiClientFactory.extractErrorMessage(e)}"
                                            }
                                        }
                                    },
                                ) {
                                    Text("Probar conexión", fontSize = 12.sp)
                                }
                                TextButton(onClick = {
                                    prefs.resetToBuildEnvDefaults()
                                    serverUrl = prefs.serverUrl
                                    ApiClientFactory.invalidateCache()
                                    pingStatus = "Restaurado a ${prefs.serverUrl}"
                                }) {
                                    Text("Restaurar", fontSize = 12.sp)
                                }
                            }
                            if (!pingStatus.isNullOrBlank()) {
                                Text(
                                    text = pingStatus ?: "",
                                    fontSize = 11.sp,
                                    color = if (pingStatus?.startsWith("Conectado OK") == true) {
                                        Color(0xFF15803D)
                                    } else {
                                        themeColors.accentText
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Diálogo de confirmación si el QR apunta a un servidor diferente al configurado actualmente
    val pending = pendingQrServerConfirm
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { pendingQrServerConfirm = null },
            title = { Text("Confirmar servidor del QR", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "El código QR escaneado indica un servidor distinto al configurado actualmente:",
                        fontSize = 12.sp,
                    )
                    Text(
                        text = pending.serverUrl,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = themeColors.accentText,
                    )
                    Text(
                        "¿Deseas conectarte a ese servidor e iniciar sesión?",
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    pendingQrServerConfirm = null
                    redeemQrCode(pending.code, pending.serverUrl)
                }) {
                    Text("Sí, conectar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingQrServerConfirm = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}
