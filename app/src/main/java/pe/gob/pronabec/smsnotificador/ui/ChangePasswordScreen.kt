package pe.gob.pronabec.smsnotificador.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.gob.pronabec.smsnotificador.data.ApiClientFactory
import pe.gob.pronabec.smsnotificador.data.AuthStorage
import pe.gob.pronabec.smsnotificador.data.ChangePasswordRequest
import pe.gob.pronabec.smsnotificador.data.MobileUser
import pe.gob.pronabec.smsnotificador.ui.theme.ChristmasGarlandStrip
import pe.gob.pronabec.smsnotificador.ui.theme.SgdTheme

@Composable
fun ChangePasswordScreen(
    user: MobileUser,
    mandatory: Boolean,
    authStorage: AuthStorage,
    onPasswordChanged: (MobileUser) -> Unit,
    onCancelOrLogout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var confirmPwd by remember { mutableStateOf("") }
    var showCurrent by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val hasLen = newPwd.length >= 10
    val hasUpper = newPwd.any { it.isUpperCase() }
    val hasLower = newPwd.any { it.isLowerCase() }
    val hasDigit = newPwd.any { it.isDigit() }
    val hasSymbol = newPwd.any { !it.isLetterOrDigit() }
    val matchesConfirm = confirmPwd.isNotEmpty() && newPwd == confirmPwd
    val canSubmit = currentPwd.isNotEmpty() && hasLen && hasUpper && hasLower && hasDigit && hasSymbol && matchesConfirm
    val themeColors = SgdTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(themeColors.pageBg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(themeColors.headerBg)
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFFCD34D))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (mandatory) "Cambio obligatorio de contraseña" else "Cambiar mi contraseña",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                        Text(
                            text = "SGDTOOLS APP · @${user.username}",
                            color = themeColors.headerSubtitle,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            ChristmasGarlandStrip()

            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (mandatory) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB))) {
                        Text(
                            text = "Por seguridad, establece una nueva contraseña personal antes de continuar.",
                            color = Color(0xFF92400E),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2))) {
                        Text(
                            text = errorMsg ?: "",
                            color = Color(0xFFB91C1C),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = currentPwd,
                    onValueChange = { currentPwd = it },
                    label = { Text("Contraseña actual (o temporal)") },
                    trailingIcon = {
                        IconButton(onClick = { showCurrent = !showCurrent }) {
                            Icon(
                                if (showCurrent) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                            )
                        }
                    },
                    visualTransformation = if (showCurrent) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !loading,
                )

                OutlinedTextField(
                    value = newPwd,
                    onValueChange = { newPwd = it },
                    label = { Text("Nueva contraseña") },
                    trailingIcon = {
                        IconButton(onClick = { showNew = !showNew }) {
                            Icon(
                                if (showNew) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                            )
                        }
                    },
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !loading,
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PasswordRuleRow("Al menos 10 caracteres", hasLen)
                    PasswordRuleRow("Una letra mayúscula (A-Z)", hasUpper)
                    PasswordRuleRow("Una letra minúscula (a-z)", hasLower)
                    PasswordRuleRow("Un número (0-9)", hasDigit)
                    PasswordRuleRow("Un símbolo (ej. !@#$%&*?)", hasSymbol)
                }

                OutlinedTextField(
                    value = confirmPwd,
                    onValueChange = { confirmPwd = it },
                    label = { Text("Confirmar nueva contraseña") },
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !loading,
                )
                if (confirmPwd.isNotEmpty() && !matchesConfirm) {
                    Text("Las contraseñas no coinciden.", color = Color(0xFFB91C1C), fontSize = 11.sp)
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onCancelOrLogout,
                        enabled = !loading,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (mandatory) "Cerrar sesión" else "Cancelar")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                loading = true
                                errorMsg = null
                                try {
                                    val res = withContext(Dispatchers.IO) {
                                        ApiClientFactory.get(context).mobileChangePassword(
                                            ChangePasswordRequest(
                                                currentPassword = currentPwd,
                                                newPassword = newPwd,
                                            ),
                                        )
                                    }
                                    authStorage.saveSession(res.accessToken, res.refreshToken, res.user)
                                    onPasswordChanged(res.user)
                                } catch (e: Exception) {
                                    errorMsg = ApiClientFactory.extractErrorMessage(
                                        e,
                                        "No se pudo cambiar la contraseña.",
                                    )
                                } finally {
                                    loading = false
                                }
                            }
                        },
                        enabled = !loading && canSubmit,
                        modifier = Modifier.weight(1.3f),
                        colors = ButtonDefaults.buttonColors(containerColor = themeColors.primaryButton),
                    ) {
                        if (loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text("Guardar clave")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordRuleRow(label: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (ok) Color(0xFF15803D) else Color(0xFF94A3B8),
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (ok) Color(0xFF15803D) else Color(0xFF64748B),
        )
    }
}
