package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CheckInRequest
import com.example.data.DirectBootStorage
import com.example.data.EnrollDeviceRequest
import com.example.data.MotherNetworkClient
import com.example.data.MotherRepository
import com.example.data.UnlockResult
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `app_name matches AegisGuard`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("AegisGuard", appName)
  }

  @Test
  fun `DirectBootStorage persists enrollment and lock directive`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    DirectBootStorage.clearEnrollment(context)
    DirectBootStorage.saveEnrollment(
      context = context,
      deviceId = "dev-9912",
      recoveryPin = "482910",
      deviceName = "Field Pixel",
      ownerName = "Alex Mercer",
      recoveryPhone = "+15550199",
      recoveryAccount = "owner@example.com",
      imei = "359881122334455",
    )

    assertEquals("dev-9912", DirectBootStorage.getDeviceId(context))
    assertEquals("482910", DirectBootStorage.getRecoveryPin(context))

    DirectBootStorage.updateLockDirective(
      context = context,
      isLocked = true,
      sirenActive = true,
      lockMessage = "Return to HQ",
      recoveryPhone = "+15550199",
      status = "stolen",
    )

    val snap = DirectBootStorage.getSnapshot(context)
    assertTrue(snap.isLocked)
    assertTrue(snap.sirenActive)
    assertEquals("Return to HQ", snap.lockMessage)
    assertEquals("stolen", snap.lockStatus)
  }

  @Test
  fun `MotherRepository parses enroll checkin and unlock responses`() = runTest {
    val fakeInterceptor = Interceptor { chain ->
      val request = chain.request()
      val path = request.url.encodedPath
      val (code, json) =
        when {
          path == "/api/devices" -> 201 to """{"device":{"id":"dev-abc-123"}}"""
          path == "/api/devices/dev-abc-123/checkin" ->
            200 to
              """{"lockDirective":{"isLocked":true,"sirenActive":false,"lockMessage":"Locked remotely","recoveryPhone":"+15550100","status":"stolen"}}"""
          path == "/api/devices/dev-abc-123/unlock" ->
            200 to """{"unlocked":true,"message":"Device unlocked"}"""
          else -> 404 to """{"error":"not found"}"""
        }
      Response.Builder()
        .code(code)
        .message("OK")
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .body(json.toResponseBody("application/json".toMediaType()))
        .build()
    }

    val client = OkHttpClient.Builder().addInterceptor(fakeInterceptor).build()
    val api = MotherNetworkClient.createApiService("https://example.test/", client)
    val repo = MotherRepository(api)

    val enrolledId =
      repo
        .enroll(
          EnrollDeviceRequest(
            name = "Test Phone",
            manufacturer = "Google",
            model = "Pixel 8",
            osVersion = "Android 14",
            imei = "1234567890",
            simCarrier = "T-Mobile",
            ownerName = "Alex",
            recoveryPhone = "+15550100",
            unlockPin = "1234",
          )
        )
        .getOrThrow()
    assertEquals("dev-abc-123", enrolledId)

    val directive =
      repo
        .checkIn(
          enrolledId,
          CheckInRequest(
            lat = 37.422,
            lng = -122.084,
            accuracyMeters = 12,
            batteryLevel = 84,
            isCharging = false,
            networkType = "5G",
            simCarrier = "T-Mobile",
            osVersion = "Android 14",
          ),
        )
        .getOrThrow()
    assertTrue(directive.isLocked)
    assertEquals("Locked remotely", directive.lockMessage)

    val unlockRes = repo.verifyUnlockPin(enrolledId, "1234")
    assertTrue(unlockRes is UnlockResult.Unlocked)
  }
}
