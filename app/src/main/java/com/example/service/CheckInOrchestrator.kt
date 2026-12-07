package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.AegisApplication
import com.example.R
import com.example.data.CheckInRequest
import com.example.data.DirectBootStorage
import com.example.data.LockDirectiveDto
import com.example.data.MotherRepository
import com.example.policy.DeviceOwnerManager
import com.example.telemetry.DeviceTelemetryCollector
import com.example.ui.LockOverlayActivity

object CheckInOrchestrator {
  private const val TAG = "CheckInOrchestrator"
  private const val LOCK_ALERT_NOTIFICATION_ID = 4102

  suspend fun performCheckIn(
    context: Context,
    repository: MotherRepository = MotherRepository(),
  ): Result<LockDirectiveDto> {
    val dpsContext = context.createDeviceProtectedStorageContext()
    DirectBootStorage.init(dpsContext)

    val deviceId =
      DirectBootStorage.getDeviceId(dpsContext)
        ?: return Result.failure(IllegalStateException("Device not enrolled"))

    val telemetry = DeviceTelemetryCollector.collectTelemetry(dpsContext)
    val request =
      CheckInRequest(
        lat = telemetry.lat,
        lng = telemetry.lng,
        accuracyMeters = telemetry.accuracyMeters,
        batteryLevel = telemetry.batteryLevel,
        isCharging = telemetry.isCharging,
        networkType = telemetry.networkType,
        simCarrier = telemetry.simCarrier,
        osVersion = telemetry.osVersion,
        source = "gps",
      )

    val result = repository.checkIn(deviceId, request)
    result
      .onSuccess { directive ->
        DirectBootStorage.updateTelemetry(
          context = dpsContext,
          lat = telemetry.lat,
          lng = telemetry.lng,
          accuracyMeters = telemetry.accuracyMeters,
          batteryLevel = telemetry.batteryLevel,
          isCharging = telemetry.isCharging,
          networkType = telemetry.networkType,
          simCarrier = telemetry.simCarrier,
        )
        applyLockDirective(dpsContext, directive)
      }
      .onFailure { error ->
        Log.w(TAG, "Check-in failed: ${error.message}")
        DirectBootStorage.recordError(dpsContext, error.message)
      }

    return result
  }

  fun applyLockDirective(context: Context, directive: LockDirectiveDto) {
    val dpsContext = context.createDeviceProtectedStorageContext()
    val wasLocked = DirectBootStorage.isLocked(dpsContext)
    val fallbackPhone = DirectBootStorage.getSnapshot(dpsContext).recoveryPhone.orEmpty()
    val resolvedPhone = directive.recoveryPhone.ifBlank { fallbackPhone }
    val resolvedMessage =
      directive.lockMessage.ifBlank { context.getString(R.string.lock_default_message) }

    DirectBootStorage.updateLockDirective(
      context = dpsContext,
      isLocked = directive.isLocked,
      sirenActive = directive.sirenActive,
      lockMessage = resolvedMessage,
      recoveryPhone = resolvedPhone,
      status = directive.status.ifBlank { if (directive.isLocked) "locked" else "active" },
    )

    if (directive.sirenActive) {
      AegisAlarmController.startSiren(dpsContext)
    } else {
      AegisAlarmController.stopSiren(dpsContext)
    }

    if (directive.isLocked) {
      if (!wasLocked) {
        DeviceOwnerManager.lockDeviceNow(dpsContext)
      }
      launchLockOverlay(dpsContext, resolvedMessage)
    } else {
      cancelLockAlertNotification(dpsContext)
    }
  }

  fun launchLockOverlay(context: Context, message: String? = null) {
    val dpsContext = context.createDeviceProtectedStorageContext()
    val intent =
      Intent(dpsContext, LockOverlayActivity::class.java).apply {
        addFlags(
          Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        )
      }

    try {
      dpsContext.startActivity(intent)
    } catch (e: Exception) {
      Log.w(TAG, "Direct LockOverlayActivity start deferred; posting full-screen intent", e)
    }

    postFullScreenLockNotification(
      dpsContext,
      intent,
      message ?: dpsContext.getString(R.string.lock_default_message),
    )
  }

  private fun postFullScreenLockNotification(
    context: Context,
    intent: Intent,
    message: String,
  ) {
    AegisApplication.createNotificationChannels(context)
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        LOCK_ALERT_NOTIFICATION_ID,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val notification =
      NotificationCompat.Builder(context, AegisApplication.CHANNEL_ALERT)
        .setSmallIcon(android.R.drawable.ic_lock_lock)
        .setContentTitle("DEVICE LOCKED — STOLEN MODE")
        .setContentText(message)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setOngoing(true)
        .setFullScreenIntent(pendingIntent, true)
        .setContentIntent(pendingIntent)
        .build()

    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    nm?.notify(LOCK_ALERT_NOTIFICATION_ID, notification)
  }

  fun cancelLockAlertNotification(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    nm?.cancel(LOCK_ALERT_NOTIFICATION_ID)
  }
}
