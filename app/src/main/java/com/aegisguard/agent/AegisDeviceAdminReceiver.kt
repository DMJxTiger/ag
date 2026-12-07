package com.aegisguard.agent

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.DirectBootStorage
import com.example.policy.DeviceOwnerManager
import com.example.service.AegisTrackingService

class AegisDeviceAdminReceiver : DeviceAdminReceiver() {

  override fun onEnabled(context: Context, intent: Intent) {
    super.onEnabled(context, intent)
    Log.i(TAG, "Device Admin enabled; checking Device Owner policy enforcement")
    enforcePoliciesIfOwner(context)
  }

  override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
    super.onProfileProvisioningComplete(context, intent)
    Log.i(TAG, "Android Enterprise provisioning complete")
    enforcePoliciesIfOwner(context)
  }

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    if (intent.action == ACTION_DEVICE_OWNER_CHANGED) {
      Log.i(TAG, "Device Owner status changed")
      enforcePoliciesIfOwner(context)
    }
  }

  private fun enforcePoliciesIfOwner(context: Context) {
    val dpsContext = context.createDeviceProtectedStorageContext()
    DirectBootStorage.init(dpsContext)
    val recoveryAccount = DirectBootStorage.getRecoveryAccount(dpsContext)
    if (DeviceOwnerManager.isDeviceOwner(dpsContext)) {
      DeviceOwnerManager.applyAntiBypassPolicies(dpsContext, recoveryAccount)
      if (!DirectBootStorage.getDeviceId(dpsContext).isNullOrBlank()) {
        AegisTrackingService.start(dpsContext)
      }
    }
  }

  companion object {
    private const val TAG = "AegisDeviceAdminRcvr"
    private const val ACTION_DEVICE_OWNER_CHANGED =
      "android.app.action.DEVICE_OWNER_CHANGED"
  }
}
