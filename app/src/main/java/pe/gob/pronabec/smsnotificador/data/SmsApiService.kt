package pe.gob.pronabec.smsnotificador.data

import android.content.Context
import android.os.Build
import pe.gob.pronabec.smsnotificador.BuildConfig
import com.google.gson.Gson
import com.google.gson.JsonParser
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface SmsApiService {
    // ---- Autenticación Móvil ----
    @POST("api/auth/mobile/login")
    suspend fun mobileLogin(@Body body: MobileLoginRequest): MobileAuthResponse

    @POST("api/auth/mobile/qr-login")
    suspend fun mobileQrLogin(@Body body: MobileQrLoginRequest): MobileAuthResponse

    @POST("api/auth/mobile/refresh")
    suspend fun mobileRefresh(@Body body: MobileRefreshRequest): MobileAuthResponse

    @POST("api/auth/mobile/logout")
    suspend fun mobileLogout(@Body body: MobileLogoutRequest): SimpleOkResponse

    @POST("api/auth/mobile/change-password")
    suspend fun mobileChangePassword(@Body body: ChangePasswordRequest): MobileAuthResponse

    @GET("api/auth/me")
    suspend fun me(): MeResponse

    // ---- Catálogo de Operadores ----
    @GET("api/users/operators")
    suspend fun listOperators(): List<OperatorItem>

    // ---- SMS Gateway ----
    @GET("api/sms/app/ping")
    suspend fun ping(): PingResponse

    @GET("api/sms/apk/info")
    suspend fun getApkInfo(): ApkReleaseInfo

    @GET("api/sms/app/lots")
    suspend fun listLots(@Query("userId") userId: String? = null): List<SmsLot>

    @GET("api/sms/app/lots/{excelId}/items")
    suspend fun listItems(
        @Path("excelId") excelId: String,
        @Query("estado") estado: String? = null,
    ): List<SmsQueueItem>

    @PATCH("api/sms/app/items/{id}/phone")
    suspend fun updatePhone(
        @Path("id") id: String,
        @Body body: UpdatePhoneRequest,
    ): SmsQueueItem

    @PATCH("api/sms/app/items/{id}/status")
    suspend fun updateStatus(
        @Path("id") id: String,
        @Body body: UpdateStatusRequest,
    ): SmsQueueItem

    @Multipart
    @POST("api/sms/app/items/{id}/evidence")
    suspend fun uploadEvidence(
        @Path("id") id: String,
        @Part file: MultipartBody.Part,
        @Part("estado") estado: RequestBody,
        @Part("modoEvidencia") modoEvidencia: RequestBody,
        @Part("simInfo") simInfo: RequestBody,
    ): UploadEvidenceResponse
}

object ApiClientFactory {
    private val refreshLock = Any()
    private val gson = Gson()

    @Volatile
    private var cachedBaseUrl: String? = null

    @Volatile
    private var cachedService: SmsApiService? = null

    fun currentDeviceName(): String {
        return "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})".trim()
    }

    fun get(context: Context, baseUrlOverride: String? = null): SmsApiService {
        val appCtx = context.applicationContext
        val rawBase = (baseUrlOverride ?: AppPreferences(appCtx).serverUrl).trim().trimEnd('/')
        val normalizedBase = "$rawBase/"

        synchronized(this) {
            if (cachedService != null && cachedBaseUrl == normalizedBase) {
                return cachedService!!
            }

            val authStorage = AuthStorage(appCtx)

            val plainClient = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()

            val authInterceptor = Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val skipAuth = path.endsWith("/api/auth/mobile/login") ||
                    path.endsWith("/api/auth/mobile/qr-login") ||
                    path.endsWith("/api/auth/mobile/refresh") ||
                    path.endsWith("/api/sms/app/ping")

                val builder = req.newBuilder()
                    .header("X-Requested-With", "SGDTOOLS-APP")
                    .header("X-App-Version", BuildConfig.VERSION_NAME)

                if (!skipAuth && req.header("Authorization").isNullOrBlank()) {
                    val token = authStorage.getAccessToken()
                    if (!token.isNullOrBlank()) {
                        builder.header("Authorization", "Bearer $token")
                    }
                }

                val response = chain.proceed(builder.build())

                if (response.code == 403) {
                    val peek = response.peekBody(2048).string()
                    if (peek.contains("PASSWORD_CHANGE_REQUIRED")) {
                        authStorage.getSavedUser()?.let { saved ->
                            authStorage.updateUser(saved.copy(mustChangePassword = true))
                        }
                        AuthEvents.emitPasswordChangeRequired()
                    }
                }

                response
            }

            val tokenAuthenticator = object : Authenticator {
                override fun authenticate(route: Route?, response: Response): Request? {
                    val reqPath = response.request.url.encodedPath
                    if (reqPath.contains("/api/auth/mobile/login") ||
                        reqPath.contains("/api/auth/mobile/qr-login") ||
                        reqPath.contains("/api/auth/mobile/refresh") ||
                        reqPath.contains("/api/auth/mobile/logout")
                    ) {
                        return null
                    }
                    if (response.request.header(HEADER_AUTH_RETRY) == "1") {
                        return null
                    }

                    val failedToken = response.request.header("Authorization")
                        ?.removePrefix("Bearer ")
                        ?.trim()

                    synchronized(refreshLock) {
                        val currentToken = authStorage.getAccessToken()
                        if (!currentToken.isNullOrBlank() && currentToken != failedToken) {
                            return response.request.newBuilder()
                                .header("Authorization", "Bearer $currentToken")
                                .header(HEADER_AUTH_RETRY, "1")
                                .build()
                        }

                        val refreshToken = authStorage.getRefreshToken()
                        if (refreshToken.isNullOrBlank()) {
                            authStorage.clearSession()
                            AuthEvents.emitSessionExpired()
                            return null
                        }

                        return try {
                            val jsonBody = gson.toJson(
                                MobileRefreshRequest(
                                    refreshToken = refreshToken,
                                    deviceName = currentDeviceName(),
                                ),
                            )
                            val refreshReq = Request.Builder()
                                .url("${normalizedBase}api/auth/mobile/refresh")
                                .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                                .header("X-Requested-With", "SGDTOOLS-APP")
                                .build()

                            plainClient.newCall(refreshReq).execute().use { refreshResp ->
                                if (refreshResp.isSuccessful) {
                                    val bodyStr = refreshResp.body?.string().orEmpty()
                                    val parsed = gson.fromJson(bodyStr, MobileAuthResponse::class.java)
                                    if (parsed != null && parsed.accessToken.isNotBlank() && parsed.refreshToken.isNotBlank()) {
                                        authStorage.saveSession(parsed.accessToken, parsed.refreshToken, parsed.user)
                                        response.request.newBuilder()
                                            .header("Authorization", "Bearer ${parsed.accessToken}")
                                            .header(HEADER_AUTH_RETRY, "1")
                                            .build()
                                    } else {
                                        authStorage.clearSession()
                                        AuthEvents.emitSessionExpired()
                                        null
                                    }
                                } else {
                                    if (refreshResp.code == 401 || refreshResp.code == 403) {
                                        authStorage.clearSession()
                                        AuthEvents.emitSessionExpired()
                                    }
                                    null
                                }
                            }
                        } catch (_: Exception) {
                            // Error de red temporal: no cerrar la sesión local
                            null
                        }
                    }
                }
            }

            val client = OkHttpClient.Builder()
                .addInterceptor(authInterceptor)
                .authenticator(tokenAuthenticator)
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(45, TimeUnit.SECONDS)
                .build()

            val service = Retrofit.Builder()
                .baseUrl(normalizedBase)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(SmsApiService::class.java)

            cachedBaseUrl = normalizedBase
            cachedService = service
            return service
        }
    }

    fun invalidateCache() {
        synchronized(this) {
            cachedBaseUrl = null
            cachedService = null
        }
    }

    fun extractErrorMessage(e: Throwable, fallback: String = "Error de conexión"): String {
        if (e is HttpException) {
            val raw = try {
                e.response()?.errorBody()?.string()
            } catch (_: Exception) {
                null
            }
            if (!raw.isNullOrBlank()) {
                try {
                    val obj = JsonParser.parseString(raw).asJsonObject
                    val msgEl = obj.get("message")
                    if (msgEl != null) {
                        if (msgEl.isJsonArray) {
                            val parts = msgEl.asJsonArray.mapNotNull { it.asString }
                            if (parts.isNotEmpty()) return parts.joinToString(". ")
                        } else if (msgEl.isJsonPrimitive) {
                            return msgEl.asString
                        }
                    }
                } catch (_: Exception) {
                }
            }
            return "Error HTTP ${e.code()}"
        }
        return e.message ?: fallback
    }

    private const val HEADER_AUTH_RETRY = "X-Auth-Retry"
}
