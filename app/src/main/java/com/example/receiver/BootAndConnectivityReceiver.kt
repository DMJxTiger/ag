package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.util.Log
import com.example.data.DirectBootStorage
import com.example.policy.DeviceOwnerManager
import com.example.service.AegisAlarmController
import com.example.service.AegisTrackingService
import com.example.service.CheckInOrchestrator
import com.example.telemetry.DeviceTelemetryCollector
import com.example.worker.CheckInRetryWorker

class BootAndConnectivityReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    Log.i(TAG, "Received broadcast: $action")

    val dpsContext = context.createDeviceProtectedStorageContext()
    DirectBootStorage.init(dpsContext)

    if (DeviceOwnerManager.isDeviceOwner(dpsContext)) {
      DeviceOwnerManager.applyAntiBypassPolicies(
        dpsContext,
        DirectBootStorage.getRecoveryAccount(dpsContext),
      )
    }

    val deviceId = DirectBootStorage.getDeviceId(dpsContext)
    if (deviceId.isNullOrBlank()) {
      Log.i(TAG, "Device not enrolled yet; skipping background tracker start")
      return
    }

    when (action) {
      Intent.ACTION_LOCKED_BOOT_COMPLETED,
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_MY_PACKAGE_REPLACED -> {
        AegisTrackingService.start(dpsContext, immediateCheckIn = true)
        if (DirectBootStorage.isLocked(dpsContext)) {
          if (DirectBootStorage.isSirenActive(dpsContext)) {
            AegisAlarmController.startSiren(dpsContext)
          }
          CheckInOrchestrator.launchLockOverlay(dpsContext)
        }
        if (!DeviceTelemetryCollector.isNetworkConnected(dpsContext)) {
          CheckInRetryWorker.enqueue(dpsContext)
        }
      }
      @Suppress("DEPRECATION")
      ConnectivityManager.CONNECTIVITY_ACTION -> {
        if (DeviceTelemetryCollector.isNetworkConnected(dpsContext)) {
          AegisTrackingService.start(dpsContext, immediateCheckIn = true)
        }
      }
    }
  }

  companion object {
    private const val TAG = "BootAndConnReceiver"
  }
}
