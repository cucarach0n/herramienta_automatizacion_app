package pe.gob.pronabec.smsnotificador

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import pe.gob.pronabec.smsnotificador.data.ApiClientFactory
import pe.gob.pronabec.smsnotificador.data.ApkReleaseInfo
import pe.gob.pronabec.smsnotificador.data.AppPreferences
import pe.gob.pronabec.smsnotificador.data.AuthEvents
import pe.gob.pronabec.smsnotificador.data.AuthStorage
import pe.gob.pronabec.smsnotificador.data.MobileLogoutRequest
import pe.gob.pronabec.smsnotificador.data.MobileUser
import pe.gob.pronabec.smsnotificador.data.OperatorItem
import pe.gob.pronabec.smsnotificador.data.SimOption
import pe.gob.pronabec.smsnotificador.data.SmsLot
import pe.gob.pronabec.smsnotificador.data.SmsQueueItem
import pe.gob.pronabec.smsnotificador.data.UpdatePhoneRequest
import pe.gob.pronabec.smsnotificador.data.UpdateStatusRequest
import pe.gob.pronabec.smsnotificador.pdf.SmsEvidencePdfGenerator
import pe.gob.pronabec.smsnotificador.sms.SmsBatchService
import pe.gob.pronabec.smsnotificador.sms.SmsSenderHelper
import pe.gob.pronabec.smsnotificador.ui.ChangePasswordScreen
import pe.gob.pronabec.smsnotificador.ui.LoginScreen
import pe.gob.pronabec.smsnotificador.ui.theme.BrandIconWithSantaHat
import pe.gob.pronabec.smsnotificador.ui.theme.ChristmasGarlandStrip
import pe.gob.pronabec.smsnotificador.ui.theme.SgdTheme
import pe.gob.pronabec.smsnotificador.ui.theme.SgdToolsTheme
import retrofit2.HttpException
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SgdToolsTheme {
                SgdToolsAppRoot()
            }
        }
    }
}

@Composable
fun SgdToolsAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { AppPreferences(context) }
    val authStorage = remember { AuthStorage(context) }

    var currentUser by remember {
        mutableStateOf(if (authStorage.hasSession()) authStorage.getSavedUser() else null)
    }
    var loginNotice by remember { mutableStateOf<String?>(null) }
    var showVoluntaryChangePwd by remember { mutableStateOf(false) }

    fun stopBatchIfRunning() {
        val i = Intent(context, SmsBatchService::class.java).apply {
            action = SmsBatchService.ACTION_STOP
        }
        context.startService(i)
    }

    fun performLogout(notice: String? = null, notifyServer: Boolean = true) {
        stopBatchIfRunning()
        val refreshToken = authStorage.getRefreshToken()
        if (notifyServer && !refreshToken.isNullOrBlank()) {
            scope.launch(Dispatchers.IO) {
                try {
                    ApiClientFactory.get(context).mobileLogout(MobileLogoutRequest(refreshToken))
                } catch (_: Exception) {
                }
            }
        }
        authStorage.clearSession()
        showVoluntaryChangePwd = false
        loginNotice = notice
        currentUser = null
    }

    LaunchedEffect(Unit) {
        AuthEvents.sessionExpired.collect { reason ->
            performLogout(notice = reason, notifyServer = false)
        }
    }

    LaunchedEffect(Unit) {
        AuthEvents.passwordChangeRequired.collect {
            currentUser = currentUser?.copy(mustChangePassword = true)
        }
    }

    val activeUser = currentUser
    when {
        activeUser == null -> {
            LoginScreen(
                prefs = prefs,
                authStorage = authStorage,
                initialNotice = loginNotice,
                onLoginSuccess = { loggedUser ->
                    loginNotice = null
                    showVoluntaryChangePwd = false
                    currentUser = loggedUser
                },
            )
        }

        activeUser.mustChangePassword || showVoluntaryChangePwd -> {
            ChangePasswordScreen(
                user = activeUser,
                mandatory = activeUser.mustChangePassword,
                authStorage = authStorage,
                onPasswordChanged = { updatedUser ->
                    showVoluntaryChangePwd = false
                    currentUser = updatedUser
                    Toast.makeText(context, "Contraseña actualizada correctamente", Toast.LENGTH_SHORT).show()
                },
                onCancelOrLogout = {
                    if (activeUser.mustChangePassword) {
                        performLogout(notice = null, notifyServer = true)
                    } else {
                        showVoluntaryChangePwd = false
                    }
                },
            )
        }

        else -> {
            SgdToolsMainApp(
                user = activeUser,
                prefs = prefs,
                onOpenChangePassword = { showVoluntaryChangePwd = true },
                onLogout = { performLogout(notice = null, notifyServer = true) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SgdToolsMainApp(
    user: MobileUser,
    prefs: AppPreferences,
    onOpenChangePassword: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) }
    var operators by remember { mutableStateOf<List<OperatorItem>>(emptyList()) }
    var selectedOperatorId by remember(user.id) { mutableStateOf(user.id) }
    var lots by remember { mutableStateOf<List<SmsLot>>(emptyList()) }
    var selectedLot by remember { mutableStateOf<SmsLot?>(null) }
    var items by remember { mutableStateOf<List<SmsQueueItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var busyItemId by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    var editingItem by remember { mutableStateOf<SmsQueueItem?>(null) }
    var editingPhone by remember { mutableStateOf("") }
    var manualCaptureItem by remember { mutableStateOf<SmsQueueItem?>(null) }
    var pendingDelegatedBatchLot by remember { mutableStateOf<SmsLot?>(null) }
    var apkInfo by remember { mutableStateOf<ApkReleaseInfo?>(null) }

    val batchState by SmsBatchService.progress.collectAsState()

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    var hasSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        hasSmsPermission = grants[Manifest.permission.SEND_SMS] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
    }

    fun getApi() = ApiClientFactory.get(context)

    fun loadOperatorsAndLots(targetOperatorId: String = selectedOperatorId) {
        scope.launch {
            loading = true
            errorBanner = null
            try {
                val ops = withContext(Dispatchers.IO) { getApi().listOperators() }
                operators = ops
                val fetchedLots = withContext(Dispatchers.IO) {
                    getApi().listLots(userId = targetOperatorId)
                }
                lots = fetchedLots
            } catch (e: Exception) {
                errorBanner = "Error conectando al servidor: ${ApiClientFactory.extractErrorMessage(e)}"
            } finally {
                loading = false
            }
        }
    }

    fun loadLotsOnly(targetOperatorId: String = selectedOperatorId) {
        scope.launch {
            loading = true
            errorBanner = null
            try {
                lots = withContext(Dispatchers.IO) {
                    getApi().listLots(userId = targetOperatorId)
                }
            } catch (e: Exception) {
                errorBanner = "Error cargando lotes: ${ApiClientFactory.extractErrorMessage(e)}"
            } finally {
                loading = false
            }
        }
    }

    fun loadItemsForLot(lot: SmsLot) {
        scope.launch {
            loading = true
            errorBanner = null
            try {
                items = withContext(Dispatchers.IO) { getApi().listItems(lot.excelId) }
            } catch (e: Exception) {
                errorBanner = "Error cargando cola SMS: ${ApiClientFactory.extractErrorMessage(e)}"
            } finally {
                loading = false
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        val target = manualCaptureItem
        manualCaptureItem = null
        if (uri != null && target != null) {
            scope.launch {
                busyItemId = target.id
                try {
                    val pdfFile = withContext(Dispatchers.IO) {
                        SmsEvidencePdfGenerator.generatePdfFromManualImage(context, uri, target)
                    }
                    try {
                        val filePart = MultipartBody.Part.createFormData(
                            "file",
                            pdfFile.name,
                            pdfFile.asRequestBody("application/pdf".toMediaType()),
                        )
                        val textType = "text/plain".toMediaType()
                        val res = withContext(Dispatchers.IO) {
                            getApi().uploadEvidence(
                                id = target.id,
                                file = filePart,
                                estado = "ENVIADO".toRequestBody(textType),
                                modoEvidencia = "CAPTURA_MANUAL".toRequestBody(textType),
                                simInfo = "Captura Manual".toRequestBody(textType),
                            )
                        }
                        Toast.makeText(context, "PDF guardado: ${res.fileName}", Toast.LENGTH_LONG).show()
                        selectedLot?.let { loadItemsForLot(it) }
                    } finally {
                        pdfFile.delete()
                    }
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "Error subiendo captura: ${ApiClientFactory.extractErrorMessage(e)}",
                        Toast.LENGTH_LONG,
                    ).show()
                } finally {
                    busyItemId = null
                }
            }
        }
    }

    fun loadApkInfoSilently() {
        scope.launch {
            try {
                apkInfo = withContext(Dispatchers.IO) { getApi().getApkInfo() }
            } catch (_: Exception) {
                // Endpoint opcional: no interrumpir flujo si el servidor es anterior
            }
        }
    }

    fun startBatchServiceForLot(lot: SmsLot) {
        val i = Intent(context, SmsBatchService::class.java).apply {
            action = SmsBatchService.ACTION_START
            putExtra(SmsBatchService.EXTRA_EXCEL_ID, lot.excelId)
        }
        ContextCompat.startForegroundService(context, i)
    }

    fun openWebForApkUpdate() {
        try {
            val base = prefs.serverUrl.trim().trimEnd('/')
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(base))
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "No se pudo abrir el navegador: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(user.id) {
        if (!hasSmsPermission) {
            permLauncher.launch(requiredPermissions)
        }
        selectedOperatorId = user.id
        selectedLot = null
        items = emptyList()
        loadOperatorsAndLots(user.id)
        loadApkInfoSilently()
    }

    LaunchedEffect(batchState.processed, batchState.running) {
        if (selectedLot != null && batchState.excelId == selectedLot?.excelId) {
            loadItemsForLot(selectedLot!!)
        }
    }

    val themeColors = SgdTheme.colors
    val navItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = themeColors.navSelectedContent,
        selectedTextColor = themeColors.navSelectedContent,
        indicatorColor = themeColors.navIndicator,
        unselectedIconColor = themeColors.navUnselectedContent,
        unselectedTextColor = themeColors.navUnselectedContent,
    )

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            BrandIconWithSantaHat(
                                icon = Icons.Default.Sms,
                                boxSize = 34.dp,
                                iconSize = 18.dp,
                                cornerRadius = 10.dp,
                            )
                            Column {
                                Text("SGDTOOLS APP", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text(
                                    text = selectedLot?.nombreOriginal ?: "@${user.username} · ${user.nombreCompleto}",
                                    fontSize = 11.sp,
                                    color = themeColors.headerSubtitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = themeColors.headerBg,
                        titleContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
                    actions = {
                        IconButton(onClick = {
                            if (activeTab == 1 && selectedLot != null) loadItemsForLot(selectedLot!!)
                            else loadOperatorsAndLots(selectedOperatorId)
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Actualizar")
                        }
                    },
                )
                ChristmasGarlandStrip()
            }
        },
        bottomBar = {
            NavigationBar(containerColor = themeColors.navContainer) {
                NavigationBarItem(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0; loadLotsOnly(selectedOperatorId) },
                    icon = { Icon(Icons.Default.Folder, contentDescription = "Lotes") },
                    label = { Text("Lotes") },
                    colors = navItemColors,
                )
                NavigationBarItem(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    icon = { Icon(Icons.Default.Sms, contentDescription = "Cola SMS") },
                    label = { Text("Cola SMS") },
                    colors = navItemColors,
                )
                NavigationBarItem(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Configuración") },
                    label = { Text("Config") },
                    colors = navItemColors,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(themeColors.pageBg)
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (!hasSmsPermission) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Falta permiso SEND_SMS para enviar mensajes.",
                                color = Color(0xFF991B1B),
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Button(onClick = { permLauncher.launch(requiredPermissions) }) {
                                Text("Permitir", fontSize = 12.sp)
                            }
                        }
                    }
                }

                val updateAvailable = apkInfo?.let {
                    it.available && it.versionCode > BuildConfig.VERSION_CODE
                } == true
                if (updateAvailable) {
                    val info = apkInfo!!
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Default.SystemUpdate,
                                contentDescription = null,
                                tint = Color(0xFF15803D),
                                modifier = Modifier.size(20.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Nueva versión disponible: v${info.versionName}",
                                    color = Color(0xFF065F46),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                )
                                Text(
                                    text = "Instalada: v${BuildConfig.VERSION_NAME} · Descárgala desde la web.",
                                    color = Color(0xFF047857),
                                    fontSize = 11.sp,
                                )
                            }
                            OutlinedButton(
                                onClick = { openWebForApkUpdate() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text("Abrir web", fontSize = 11.sp)
                            }
                        }
                    }
                }

                if (errorBanner != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7ED)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = errorBanner ?: "",
                            color = Color(0xFF9A3412),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                when (activeTab) {
                    0 -> LotsScreen(
                        currentUser = user,
                        operators = operators,
                        selectedOperatorId = selectedOperatorId,
                        lots = lots,
                        loading = loading,
                        onChangeOperator = { newOpId ->
                            selectedOperatorId = newOpId
                            selectedLot = null
                            items = emptyList()
                            loadLotsOnly(newOpId)
                        },
                        onSelectLot = { lot ->
                            selectedLot = lot
                            activeTab = 1
                            loadItemsForLot(lot)
                        },
                    )

                    1 -> QueueScreen(
                        lot = selectedLot,
                        items = items,
                        loading = loading,
                        busyItemId = busyItemId,
                        batchState = batchState,
                        onStartBatch = { lot ->
                            if (!lot.canExecute) {
                                Toast.makeText(context, "Modo solo lectura: no puedes enviar SMS en lotes de otro operador.", Toast.LENGTH_SHORT).show()
                                return@QueueScreen
                            }
                            if (!hasSmsPermission) {
                                permLauncher.launch(requiredPermissions)
                                return@QueueScreen
                            }
                            if (lot.isDelegatedAdmin) {
                                pendingDelegatedBatchLot = lot
                            } else {
                                startBatchServiceForLot(lot)
                            }
                        },
                        onStopBatch = {
                            val i = Intent(context, SmsBatchService::class.java).apply {
                                action = SmsBatchService.ACTION_STOP
                            }
                            context.startService(i)
                        },
                        onSendSingle = { item ->
                            val lot = selectedLot
                            if (lot == null || !lot.canExecute) {
                                Toast.makeText(context, "Modo solo lectura: lote de otro operador.", Toast.LENGTH_SHORT).show()
                                return@QueueScreen
                            }
                            if (!hasSmsPermission) {
                                permLauncher.launch(requiredPermissions)
                                return@QueueScreen
                            }
                            scope.launch {
                                busyItemId = item.id
                                try {
                                    val simOpt = SmsSenderHelper.listActiveSims(context)
                                        .firstOrNull { it.subscriptionId == prefs.selectedSubId }
                                    val simLabel = simOpt?.carrierName ?: "SIM Principal"

                                    // Reclamo atómico en Backend para evitar doble envío en paralelo
                                    val claimed = try {
                                        withContext(Dispatchers.IO) {
                                            getApi().updateStatus(
                                                item.id,
                                                UpdateStatusRequest("ENVIANDO", simLabel),
                                            )
                                        }
                                        true
                                    } catch (e: HttpException) {
                                        if (e.code() == 409) {
                                            Toast.makeText(
                                                context,
                                                ApiClientFactory.extractErrorMessage(
                                                    e,
                                                    "Este SMS ya fue enviado o está siendo procesado por otro dispositivo.",
                                                ),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                            selectedLot?.let { loadItemsForLot(it) }
                                            false
                                        } else {
                                            throw e
                                        }
                                    }
                                    if (!claimed) return@launch

                                    val res = withContext(Dispatchers.IO) {
                                        SmsSenderHelper.sendMultipartSms(
                                            context = context,
                                            phoneNumber = item.telefono,
                                            message = item.mensajeTexto,
                                            subscriptionId = prefs.selectedSubId,
                                            simLabel = simLabel,
                                            useE164 = prefs.useE164Prefix,
                                            waitForDeliveryMs = 0L,
                                        )
                                    }
                                    if (res.ok) {
                                        val estadoFinal = if (res.delivered) "ENTREGADO" else "ENVIADO"
                                        val estadoPdf = if (res.delivered) "Entregado" else "Enviado"
                                        val pdf = withContext(Dispatchers.IO) {
                                            SmsEvidencePdfGenerator.generateAndroid16SmsEvidencePdf(
                                                context = context,
                                                item = item,
                                                sentAt = Date(),
                                                simInfo = simLabel,
                                                deliveryStatus = estadoPdf,
                                            )
                                        }
                                        try {
                                            val filePart = MultipartBody.Part.createFormData(
                                                "file",
                                                pdf.name,
                                                pdf.asRequestBody("application/pdf".toMediaType()),
                                            )
                                            val textType = "text/plain".toMediaType()
                                            val uploadRes = withContext(Dispatchers.IO) {
                                                getApi().uploadEvidence(
                                                    id = item.id,
                                                    file = filePart,
                                                    estado = estadoFinal.toRequestBody(textType),
                                                    modoEvidencia = "AUTO_PDF".toRequestBody(textType),
                                                    simInfo = "$simLabel (subId=${res.effectiveSubId})".toRequestBody(textType),
                                                )
                                            }
                                            Toast.makeText(
                                                context,
                                                "$estadoPdf (${res.deliveryDetail}) · ${uploadRes.fileName}",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        } finally {
                                            pdf.delete()
                                        }
                                    } else {
                                        withContext(Dispatchers.IO) {
                                            getApi().updateStatus(
                                                item.id,
                                                UpdateStatusRequest("ERROR", simLabel, res.error),
                                            )
                                        }
                                        Toast.makeText(context, res.error ?: "Error enviando SMS", Toast.LENGTH_LONG).show()
                                    }
                                    selectedLot?.let { loadItemsForLot(it) }
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        context,
                                        "Error: ${ApiClientFactory.extractErrorMessage(e)}",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                } finally {
                                    busyItemId = null
                                }
                            }
                        },
                        onEditPhone = { item ->
                            if (selectedLot?.canExecute != true) return@QueueScreen
                            editingItem = item
                            editingPhone = item.telefono.ifBlank { item.telefonosRaw }
                        },
                        onAttachManual = { item ->
                            if (selectedLot?.canExecute != true) return@QueueScreen
                            manualCaptureItem = item
                            imagePickerLauncher.launch("image/*")
                        },
                        onOpenMessagesApp = { item ->
                            if (selectedLot?.canExecute != true) return@QueueScreen
                            val e164 = SmsSenderHelper.formatToE164Peru(item.telefono)
                            if (e164.isBlank()) {
                                Toast.makeText(context, "Celular inválido para abrir en Mensajes", Toast.LENGTH_SHORT).show()
                                return@QueueScreen
                            }
                            try {
                                val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$e164")).apply {
                                    putExtra("sms_body", item.mensajeTexto)
                                }
                                context.startActivity(smsIntent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "No se pudo abrir Google Mensajes: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        },
                    )

                    2 -> ConfigScreen(
                        user = user,
                        prefs = prefs,
                        apkInfo = apkInfo,
                        onRefreshApkInfo = { loadApkInfoSilently() },
                        onOpenWebForUpdate = { openWebForApkUpdate() },
                        onOpenChangePassword = onOpenChangePassword,
                        onLogout = onLogout,
                    )
                }
            }
        }
    }

    // Diálogo de confirmación explícito cuando un ADMIN va a enviar el lote SMS de otro operador
    val delegatedLot = pendingDelegatedBatchLot
    if (delegatedLot != null) {
        val ownerDesc = delegatedLot.owner?.let { "${it.nombreCompleto} (@${it.username})" } ?: "otro operador"
        val pendCount = items.count { it.estado == "PENDIENTE" && it.telefono.isNotBlank() }
        AlertDialog(
            onDismissRequest = { pendingDelegatedBatchLot = null },
            title = { Text("Confirmar envío como Administrador", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Vas a enviar $pendCount SMS pendiente(s) del lote #${delegatedLot.excelId} (${delegatedLot.nombreOriginal}) perteneciente a $ownerDesc.",
                        fontSize = 13.sp,
                    )
                    Text(
                        text = "Los mensajes saldrán desde la SIM de este celular y las evidencias PDF se guardarán automáticamente en las carpetas del propietario.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = delegatedLot
                    pendingDelegatedBatchLot = null
                    startBatchServiceForLot(target)
                }) {
                    Text("Sí, enviar lote")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelegatedBatchLot = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    // Diálogo para editar el celular de un becario (solo disponible en lotes propios)
    if (editingItem != null) {
        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("Editar Celular", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(editingItem?.nombre.orEmpty(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (!editingItem?.telefonosRaw.isNullOrBlank()) {
                        Text("Columna I: ${editingItem?.telefonosRaw}", fontSize = 11.sp, color = Color.Gray)
                    }
                    OutlinedTextField(
                        value = editingPhone,
                        onValueChange = { editingPhone = it },
                        label = { Text("Celular (9 dígitos)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = editingItem ?: return@Button
                    editingItem = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                getApi().updatePhone(target.id, UpdatePhoneRequest(editingPhone))
                            }
                            Toast.makeText(context, "Celular actualizado", Toast.LENGTH_SHORT).show()
                            selectedLot?.let { loadItemsForLot(it) }
                        } catch (e: Exception) {
                            Toast.makeText(
                                context,
                                "Error: ${ApiClientFactory.extractErrorMessage(e)}",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun LotsScreen(
    currentUser: MobileUser,
    operators: List<OperatorItem>,
    selectedOperatorId: String,
    lots: List<SmsLot>,
    loading: Boolean,
    onChangeOperator: (String) -> Unit,
    onSelectLot: (SmsLot) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isAdmin = currentUser.rol.equals("ADMIN", ignoreCase = true)
    val isAllSelected = isAdmin && selectedOperatorId == "all"
    val isOwn = selectedOperatorId == currentUser.id
    val selectedOp = operators.firstOrNull { it.id == selectedOperatorId }
    val selectedLabel = when {
        isAllSelected -> "Todos los operadores (Vista Admin)"
        isOwn -> "Mis lotes — ${currentUser.nombreCompleto} (@${currentUser.username})"
        selectedOp != null -> "${selectedOp.nombreCompleto} (@${selectedOp.username})"
        else -> "Operador #$selectedOperatorId"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Selector de Operador
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = SgdTheme.colors.headerBg,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Operador", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = SgdTheme.colors.headerBg)
                    }
                    when {
                        isAllSelected -> StatusChip("Todos · Admin", Color(0xFFE0F2FE), Color(0xFF0369A1))
                        isOwn -> StatusChip("Mis lotes", Color(0xFFDCFCE7), Color(0xFF15803D))
                        isAdmin -> StatusChip("Modo Admin", Color(0xFFE0F2FE), Color(0xFF0369A1))
                        else -> StatusChip("Solo lectura", Color(0xFFFEF3C7), Color(0xFFB45309))
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = selectedLabel,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                        )
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.fillMaxWidth(0.9f),
                    ) {
                        if (isAdmin) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Todos los operadores (todas las colas SMS)",
                                        fontSize = 12.sp,
                                        fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = SgdTheme.colors.accentText,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    if (selectedOperatorId != "all") {
                                        onChangeOperator("all")
                                    }
                                },
                            )
                        }

                        val effectiveOps = if (operators.any { it.id == currentUser.id }) {
                            operators
                        } else {
                            listOf(
                                OperatorItem(
                                    id = currentUser.id,
                                    username = currentUser.username,
                                    nombreCompleto = currentUser.nombreCompleto,
                                    rol = currentUser.rol,
                                    activo = true,
                                    totalLotes = lots.size,
                                ),
                            ) + operators
                        }

                        effectiveOps.forEach { op ->
                            val label = if (op.id == currentUser.id) {
                                "Mis lotes — ${op.nombreCompleto} (@${op.username})"
                            } else {
                                "${op.nombreCompleto} (@${op.username}) [${op.totalLotes} lotes]"
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (op.id == selectedOperatorId) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    if (op.id != selectedOperatorId) {
                                        onChangeOperator(op.id)
                                    }
                                },
                            )
                        }
                    }
                }

                if (!isOwn) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isAdmin) {
                                "Modo Administrador: envío SMS, edición y evidencias habilitados. Los PDFs se guardan en las carpetas del propietario."
                            } else {
                                "Consulta en solo lectura. No podrás enviar SMS."
                            },
                            fontSize = 11.sp,
                            color = if (isAdmin) Color(0xFF0369A1) else Color(0xFFB45309),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { onChangeOperator(currentUser.id) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text("Mis lotes", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        if (loading && lots.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        if (lots.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = if (isOwn) {
                        "No tienes lotes en cola SMS.\nDesde la web abre uno de tus Marcos de Trabajo y presiona 'Enviar a Cola SMS'."
                    } else {
                        "Este operador no tiene lotes encolados en Fase 4 (SMS)."
                    },
                    color = Color(0xFF475569),
                    fontSize = 13.sp,
                )
            }
            return
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(lots, key = { it.excelId }) { lot ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectLot(lot) },
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Lote #${lot.excelId}", fontSize = 11.sp, color = Color(0xFF64748B))
                            if (lot.isDelegatedAdmin && lot.canExecute) {
                                StatusChip("Admin · Habilitado", Color(0xFFE0F2FE), Color(0xFF0369A1))
                            } else if (!lot.canExecute) {
                                StatusChip("Solo lectura", Color(0xFFFEF3C7), Color(0xFFB45309))
                            }
                        }
                        Text(lot.nombreOriginal, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (lot.owner != null) {
                            Text(
                                "Operador: ${lot.owner.nombreCompleto} (@${lot.owner.username})",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusChip("Pend: ${lot.pendientes}", Color(0xFFE0F2FE), Color(0xFF0369A1))
                            StatusChip("Env: ${lot.enviados}", Color(0xFFDCFCE7), Color(0xFF15803D))
                            if (lot.errores > 0) StatusChip("Err: ${lot.errores}", Color(0xFFFEE2E2), Color(0xFFB91C1C))
                            if (lot.sinTelefono > 0) StatusChip("Sin Tel: ${lot.sinTelefono}", Color(0xFFFEF3C7), Color(0xFFB45309))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueScreen(
    lot: SmsLot?,
    items: List<SmsQueueItem>,
    loading: Boolean,
    busyItemId: String?,
    batchState: pe.gob.pronabec.smsnotificador.sms.BatchProgressState,
    onStartBatch: (SmsLot) -> Unit,
    onStopBatch: () -> Unit,
    onSendSingle: (SmsQueueItem) -> Unit,
    onEditPhone: (SmsQueueItem) -> Unit,
    onAttachManual: (SmsQueueItem) -> Unit,
    onOpenMessagesApp: (SmsQueueItem) -> Unit,
) {
    if (lot == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Selecciona un lote en la pestaña 'Lotes' para ver su cola SMS.", color = Color(0xFF475569))
        }
        return
    }

    val readOnly = !lot.canExecute

    Column(modifier = Modifier.fillMaxSize()) {
        // Banner de Solo Lectura o Modo Administrador delegado cuando el lote es de otro operador
        if (readOnly) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Visibility,
                        contentDescription = null,
                        tint = Color(0xFFB45309),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Modo Solo Lectura · Lote de ${lot.owner?.nombreCompleto ?: "otro operador"}. Puedes consultar estados, pero no enviar SMS ni editar números.",
                        color = Color(0xFF92400E),
                        fontSize = 11.sp,
                    )
                }
            }
        } else if (lot.isDelegatedAdmin) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = null,
                        tint = Color(0xFF0369A1),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Modo Administrador · Lote de ${lot.owner?.nombreCompleto ?: "otro operador"} (@${lot.owner?.username ?: ""}). Los SMS saldrán desde este celular y las evidencias PDF se guardarán en las carpetas del propietario.",
                        color = Color(0xFF0C4A6E),
                        fontSize = 11.sp,
                    )
                }
            }
        }

        // Barra de resumen / acción masiva
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val pendCount = items.count { it.estado == "PENDIENTE" && it.telefono.isNotBlank() }
                    val sentCount = items.count { it.estado == "ENVIADO" || it.estado == "ENTREGADO" }
                    Column(Modifier.weight(1f)) {
                        Text(
                            lot.nombreOriginal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (readOnly) {
                                "$sentCount enviado(s) · $pendCount pendiente(s) (Solo lectura)"
                            } else {
                                "$pendCount pendiente(s) listos para envío"
                            },
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                        )
                    }
                    if (!readOnly) {
                        if (!batchState.running) {
                            Button(
                                onClick = { onStartBatch(lot) },
                                enabled = pendCount > 0,
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Enviar Lote")
                            }
                        } else {
                            Button(
                                onClick = onStopBatch,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Detener")
                            }
                        }
                    }
                }

                if (!readOnly && batchState.running && batchState.total > 0) {
                    LinearProgressIndicator(
                        progress = { batchState.processed.toFloat() / batchState.total.toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        buildString {
                            append("${batchState.currentLabel} (${batchState.sentOk} OK · ${batchState.failed} Err")
                            if (batchState.skipped > 0) append(" · ${batchState.skipped} Omit.")
                            append(")")
                        },
                        fontSize = 11.sp,
                        color = SgdTheme.colors.accentText,
                    )
                }
            }
        }

        if (loading && items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items, key = { it.id }) { item ->
                val isBusy = busyItemId == item.id
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                item.nombre,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val (bg, fg) = when (item.estado) {
                                "ENVIADO", "ENTREGADO" -> Color(0xFFDCFCE7) to Color(0xFF15803D)
                                "PENDIENTE" -> Color(0xFFE0F2FE) to Color(0xFF0369A1)
                                else -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
                            }
                            StatusChip(item.estado, bg, fg)
                        }

                        Text(
                            "EXP N° ${item.expediente} · DNI ${item.dni} · SIGEDO ${item.sigedo}",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (item.telefono.isNotBlank()) "Cel: ${item.telefono}" else "Sin celular",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = if (item.telefono.isNotBlank()) Color(0xFF0F172A) else Color(0xFFB91C1C),
                            )
                            if (!readOnly) {
                                IconButton(onClick = { onEditPhone(item) }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Editar celular", tint = SgdTheme.colors.accentIcon)
                                }
                            }
                        }

                        if (item.archivoEvidenciaPdf.isNotBlank()) {
                            Text(
                                text = "Evidencia PDF: ${item.archivoEvidenciaPdf}",
                                fontSize = 11.sp,
                                color = Color(0xFF15803D),
                            )
                        }

                        if (!item.errorDetalle.isNullOrBlank()) {
                            Text(item.errorDetalle, fontSize = 11.sp, color = Color(0xFFB91C1C))
                        }

                        if (!readOnly) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onSendSingle(item) },
                                    enabled = !isBusy && !batchState.running && item.telefono.isNotBlank(),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text(if (isBusy) "Enviando…" else "Enviar + PDF", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = { onOpenMessagesApp(item) },
                                    enabled = !isBusy && item.telefono.isNotBlank(),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mensajes", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = { onAttachManual(item) },
                                    enabled = !isBusy && !batchState.running,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Default.AttachFile, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Captura", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigScreen(
    user: MobileUser,
    prefs: AppPreferences,
    apkInfo: ApkReleaseInfo?,
    onRefreshApkInfo: () -> Unit,
    onOpenWebForUpdate: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var serverUrl by remember { mutableStateOf(prefs.serverUrl) }
    var pauseSec by remember { mutableIntStateOf(prefs.pauseSeconds) }
    var selectedSubId by remember { mutableIntStateOf(prefs.selectedSubId) }
    var useE164 by remember { mutableStateOf(prefs.useE164Prefix) }
    val defaultOfficialSms = remember {
        "Estimado(a),\nTienes una notificacion nueva en tu casilla electronica del PRONABEC para su recepcion (ingresa al INTRANET DEL BENEFICIARIO), enviado el 12/12/2026. Documento notificado (OFICIO No 5167-2026-MINEDU/VMGI-PRONABEC-DIAB)."
    }
    var pingStatus by remember { mutableStateOf<String?>(null) }
    var testPhone by remember { mutableStateOf("") }
    var testMessage by remember { mutableStateOf(defaultOfficialSms) }
    var testSmsStatus by remember { mutableStateOf<String?>(null) }
    var testingSms by remember { mutableStateOf(false) }
    val sims: List<SimOption> = remember { SmsSenderHelper.listActiveSims(context) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Tarjeta de Cuenta Activa
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Cuenta activa", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(user.nombreCompleto, fontSize = 13.sp, color = Color(0xFF0F172A))
                            Text("@${user.username}", fontSize = 12.sp, color = SgdTheme.colors.accentText)
                        }
                        StatusChip(
                            text = user.rol,
                            bg = if (user.rol == "ADMIN") Color(0xFFE0F2FE) else Color(0xFFF1F5F9),
                            fg = if (user.rol == "ADMIN") Color(0xFF0369A1) else Color(0xFF334155),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenChangePassword,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cambiar clave", fontSize = 12.sp)
                        }
                        Button(
                            onClick = onLogout,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        ) {
                            Icon(Icons.Default.ExitToApp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cerrar sesión", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Tarjeta de Versión y Actualizaciones de la App
        item {
            val hasNewer = apkInfo?.let { it.available && it.versionCode > BuildConfig.VERSION_CODE } == true
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Versión de SGDTOOLS APP", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        StatusChip(
                            text = if (hasNewer) "Actualización" else "Al día",
                            bg = if (hasNewer) Color(0xFFFEF3C7) else Color(0xFFDCFCE7),
                            fg = if (hasNewer) Color(0xFFB45309) else Color(0xFF15803D),
                        )
                    }
                    Text(
                        text = "Instalada: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                        fontSize = 12.sp,
                        color = Color(0xFF334155),
                    )
                    if (apkInfo?.available == true) {
                        Text(
                            text = "Publicada en servidor: v${apkInfo.versionName} (code ${apkInfo.versionCode})",
                            fontSize = 12.sp,
                            color = SgdTheme.colors.accentText,
                            fontWeight = FontWeight.Medium,
                        )
                        if (apkInfo.releaseNotes.isNotBlank()) {
                            Text(
                                text = apkInfo.releaseNotes,
                                fontSize = 11.sp,
                                color = Color(0xFF64748B),
                            )
                        }
                    } else {
                        Text(
                            text = "No hay una actualización publicada en el servidor.",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (apkInfo?.available == true) {
                            Button(
                                onClick = onOpenWebForUpdate,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (hasNewer) "Descargar v${apkInfo.versionName}" else "Abrir web", fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = onRefreshApkInfo,
                        ) {
                            Text("Verificar", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Conexión y parámetros SIM
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Conexión con Backend NestJS", fontWeight = FontWeight.Bold, fontSize = 15.sp)

                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("URL del Servidor") },
                        placeholder = { Text("https://sgdtools.soporgram.com") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )

                    Text("Pausa entre SMS en lote: $pauseSec segundos", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Slider(
                        value = pauseSec.toFloat(),
                        onValueChange = { pauseSec = it.toInt() },
                        valueRange = 2f..15f,
                        steps = 12,
                    )

                    Text("Chip SIM para envíos", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    sims.forEach { sim ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedSubId = sim.subscriptionId },
                        ) {
                            RadioButton(
                                selected = selectedSubId == sim.subscriptionId,
                                onClick = { selectedSubId = sim.subscriptionId },
                            )
                            Text(sim.label, fontSize = 13.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Usar prefijo +51 (E.164)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                if (useE164) "Enviará como +519XXXXXXXX" else "Enviará como 9XXXXXXXX (local)",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B),
                            )
                        }
                        Switch(
                            checked = useE164,
                            onCheckedChange = {
                                useE164 = it
                                prefs.useE164Prefix = it
                            },
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            prefs.serverUrl = serverUrl
                            prefs.pauseSeconds = pauseSec
                            prefs.selectedSubId = selectedSubId
                            prefs.useE164Prefix = useE164
                            ApiClientFactory.invalidateCache()
                            Toast.makeText(context, "Configuración guardada", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("Guardar")
                        }

                        OutlinedButton(onClick = {
                            prefs.serverUrl = serverUrl
                            ApiClientFactory.invalidateCache()
                            scope.launch {
                                pingStatus = "Probando conexión…"
                                try {
                                    val r = withContext(Dispatchers.IO) {
                                        ApiClientFactory.get(context, serverUrl).ping()
                                    }
                                    pingStatus = "Conectado OK: ${r.service} (${r.timestamp})"
                                } catch (e: Exception) {
                                    pingStatus = "Error de conexión: ${ApiClientFactory.extractErrorMessage(e)}"
                                }
                            }
                        }) {
                            Text("Probar conexión")
                        }
                    }

                    TextButton(onClick = {
                        prefs.resetToBuildEnvDefaults()
                        serverUrl = prefs.serverUrl
                        pauseSec = prefs.pauseSeconds
                        ApiClientFactory.invalidateCache()
                        Toast.makeText(context, "Restaurado desde .env del APK", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Restaurar valores de .env del APK", fontSize = 12.sp)
                    }

                    if (pingStatus != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(pingStatus!!, fontSize = 12.sp, color = SgdTheme.colors.accentText)
                    }
                }
            }
        }

        // Tarjeta de Diagnóstico: Probar SMS
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Probar Envío SMS (Diagnóstico Real)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Prueba hacia otro celular físico distinto a tu propia línea. Muestra subId real, SENT y reporte DELIVERED (TP-ST) de la operadora.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                    )

                    OutlinedTextField(
                        value = testPhone,
                        onValueChange = { testPhone = it },
                        label = { Text("Celular destino (otro teléfono, 9 dígitos)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )

                    val destPreview = SmsSenderHelper.formatDestination(testPhone, useE164)
                    if (testPhone.isNotBlank()) {
                        Text(
                            text = if (destPreview.isNotBlank()) "Destino a enviar: $destPreview" else "Número inválido (debe tener 9 dígitos)",
                            fontSize = 11.sp,
                            color = if (destPreview.isNotBlank()) Color(0xFF15803D) else Color(0xFFB91C1C),
                        )
                    }

                    OutlinedTextField(
                        value = testMessage,
                        onValueChange = { testMessage = it },
                        label = { Text("Mensaje SMS a enviar (editable)") },
                        placeholder = { Text("Escribe aquí el mensaje de prueba…") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 4,
                        maxLines = 8,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${testMessage.length} caracteres",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(
                                onClick = { testMessage = defaultOfficialSms },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("Oficial", fontSize = 11.sp)
                            }
                            TextButton(
                                onClick = { testMessage = "Hola prueba 1" },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("Hola", fontSize = 11.sp)
                            }
                            TextButton(
                                onClick = { testMessage = "" },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("Limpiar", fontSize = 11.sp)
                            }
                        }
                    }

                    Button(
                        enabled = !testingSms && destPreview.isNotBlank() && testMessage.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            prefs.selectedSubId = selectedSubId
                            prefs.useE164Prefix = useE164
                            val simOpt = sims.firstOrNull { it.subscriptionId == selectedSubId }
                            val simLabel = simOpt?.label ?: "SIM Predeterminada"
                            val bodyToSend = testMessage.trim()
                            scope.launch {
                                testingSms = true
                                testSmsStatus = "Enviando SMS a $destPreview y esperando DELIVERED…"
                                val res = withContext(Dispatchers.IO) {
                                    SmsSenderHelper.sendMultipartSms(
                                        context = context,
                                        phoneNumber = testPhone,
                                        message = bodyToSend,
                                        subscriptionId = selectedSubId,
                                        simLabel = simLabel,
                                        useE164 = useE164,
                                        waitForDeliveryMs = 10_000L,
                                    )
                                }
                                testSmsStatus = if (res.ok) {
                                    "SENT OK | Destino: ${res.formattedPhone} | subId=${res.effectiveSubId} | Seg: ${res.partsCount}\nDELIVERED: ${res.deliveryDetail}"
                                } else {
                                    "ERROR SENT -> ${res.error} | Destino: ${res.formattedPhone} | subId=${res.effectiveSubId}"
                                }
                                testingSms = false
                            }
                        },
                    ) {
                        Text(if (testingSms) "Enviando…" else "Enviar SMS de prueba", fontSize = 13.sp)
                    }

                    if (testSmsStatus != null) {
                        Text(
                            text = testSmsStatus!!,
                            fontSize = 12.sp,
                            color = if (testSmsStatus!!.startsWith("SENT OK")) Color(0xFF15803D) else Color(0xFFB91C1C),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(text: String, bg: Color, fg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
