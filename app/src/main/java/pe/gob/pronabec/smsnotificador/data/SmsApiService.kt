package pe.gob.pronabec.smsnotificador.data

import okhttp3.Interceptor
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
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
    @GET("api/sms/app/ping")
    suspend fun ping(): PingResponse

    @GET("api/sms/app/lots")
    suspend fun listLots(): List<SmsLot>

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
    fun create(baseUrl: String, apiKey: String): SmsApiService {
        val normalizedBase = baseUrl.trim().trimEnd('/') + "/"
        val authInterceptor = Interceptor { chain ->
            val req = chain.request().newBuilder()
                .addHeader("X-App-Api-Key", apiKey.trim())
                .build()
            chain.proceed(req)
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(normalizedBase)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SmsApiService::class.java)
    }
}
