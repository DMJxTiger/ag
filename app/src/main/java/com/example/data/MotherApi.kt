package com.example.data

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path

@JsonClass(generateAdapter = true)
data class EnrollDeviceRequest(
  val name: String,
  val manufacturer: String,
  val model: String,
  val osVersion: String,
  val imei: String?,
  val simCarrier: String,
  val ownerName: String,
  val recoveryPhone: String,
  val unlockPin: String,
  val enrollmentType: String = "android-enterprise-do",
)

@JsonClass(generateAdapter = true)
data class EnrolledDeviceDto(
  val id: String,
)

@JsonClass(generateAdapter = true)
data class EnrollDeviceResponse(
  val device: EnrolledDeviceDto,
)

@JsonClass(generateAdapter = true)
data class CheckInRequest(
  val lat: Double,
  val lng: Double,
  val accuracyMeters: Int,
  val batteryLevel: Int,
  val isCharging: Boolean,
  val networkType: String,
  val simCarrier: String,
  val osVersion: String,
  val source: String = "gps",
)

@JsonClass(generateAdapter = true)
data class LockDirectiveDto(
  val isLocked: Boolean = false,
  val sirenActive: Boolean = false,
  val lockMessage: String = "",
  val recoveryPhone: String = "",
  val status: String = "active",
)

@JsonClass(generateAdapter = true)
data class CheckInResponse(
  val lockDirective: LockDirectiveDto? = null,
)

@JsonClass(generateAdapter = true)
data class UnlockPinRequest(
  val pin: String,
)

@JsonClass(generateAdapter = true)
data class UnlockPinResponse(
  val unlocked: Boolean? = null,
  val valid: Boolean? = null,
  val success: Boolean? = null,
  val message: String? = null,
)

interface MotherApiService {
  @POST("api/devices")
  suspend fun enrollDevice(@Body request: EnrollDeviceRequest): Response<EnrollDeviceResponse>

  @POST("api/devices/{deviceId}/checkin")
  suspend fun checkIn(
    @Path("deviceId") deviceId: String,
    @Body request: CheckInRequest,
  ): Response<CheckInResponse>

  @POST("api/devices/{deviceId}/unlock")
  suspend fun unlockDevice(
    @Path("deviceId") deviceId: String,
    @Body request: UnlockPinRequest,
  ): Response<UnlockPinResponse>
}

object MotherNetworkClient {
  const val BASE_URL = "https://ais-pre-nfjvq55nseufsflji6txgy-35538175373.europe-west1.run.app/"

  private val moshi: Moshi by lazy {
    Moshi.Builder()
      .addLast(KotlinJsonAdapterFactory())
      .build()
  }

  private val okHttpClient: OkHttpClient by lazy {
    val logging =
      HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
      }
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .addInterceptor(logging)
      .build()
  }

  val apiService: MotherApiService by lazy {
    createApiService(BASE_URL, okHttpClient)
  }

  fun createApiService(baseUrl: String, client: OkHttpClient = okHttpClient): MotherApiService {
    val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    return Retrofit.Builder()
      .baseUrl(normalized)
      .client(client)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(MotherApiService::class.java)
  }
}

sealed interface UnlockResult {
  data class Unlocked(val message: String?) : UnlockResult
  data class Rejected(val reason: String) : UnlockResult
  data class NetworkError(val reason: String) : UnlockResult
}

class MotherRepository(
  private val api: MotherApiService = MotherNetworkClient.apiService,
) {
  suspend fun enroll(request: EnrollDeviceRequest): Result<String> = runCatching {
    val response = api.enrollDevice(request)
    if (!response.isSuccessful) {
      val errBody = response.errorBody()?.string()?.take(200)
      throw IllegalStateException("Enrollment failed (HTTP ${response.code()}): ${errBody ?: response.message()}")
    }
    val deviceId = response.body()?.device?.id
    if (deviceId.isNullOrBlank()) {
      throw IllegalStateException("Enrollment response missing device.id")
    }
    deviceId
  }

  suspend fun checkIn(deviceId: String, request: CheckInRequest): Result<LockDirectiveDto> = runCatching {
    val response = api.checkIn(deviceId, request)
    if (!response.isSuccessful) {
      val errBody = response.errorBody()?.string()?.take(200)
      throw IllegalStateException("Check-in failed (HTTP ${response.code()}): ${errBody ?: response.message()}")
    }
    response.body()?.lockDirective ?: LockDirectiveDto()
  }

  suspend fun verifyUnlockPin(deviceId: String, pin: String): UnlockResult {
    return try {
      val response = api.unlockDevice(deviceId, UnlockPinRequest(pin = pin))
      if (response.isSuccessful) {
        val body = response.body()
        val isApproved =
          when {
            body?.unlocked != null -> body.unlocked
            body?.valid != null -> body.valid
            body?.success != null -> body.success
            else -> true
          }
        if (isApproved) {
          UnlockResult.Unlocked(body?.message)
        } else {
          UnlockResult.Rejected(body?.message ?: "Incorrect recovery PIN")
        }
      } else if (response.code() in 400..499) {
        val msg = response.errorBody()?.string()?.take(180)
        UnlockResult.Rejected(if (msg.isNullOrBlank()) "Invalid PIN (HTTP ${response.code()})" else msg)
      } else {
        UnlockResult.NetworkError("Server error (HTTP ${response.code()})")
      }
    } catch (e: Exception) {
      UnlockResult.NetworkError(e.message ?: "Network unavailable")
    }
  }
}
