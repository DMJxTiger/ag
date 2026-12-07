package com.example.policy

import android.app.admin.DevicePolicyManager
import android.app.admin.FactoryResetProtectionPolicy
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.UserManager
import android.util.Log
import com.aegisguard.agent.AegisDeviceAdminReceiver

data class PolicyAuditStatus(
  val isAdminActive: Boolean = false,
  val isDeviceOwner: Boolean = false,
  val uninstallBlocked: Boolean = false,
  val disallowFactoryReset: Boolean = false,
  val disallowSafeBoot: Boolean = false,
  val disallowDebugging: Boolean = false,
  val disallowUsbTransfer: Boolean = false,
  val disallowUnknownSources: Boolean = false,
  val disallowAddUser: Boolean = false,
  val frpPolicyConfigured: Boolean = false,
  val frpAccounts: List<String> = emptyList(),
)

object DeviceOwnerManager {
  private const val TAG = "DeviceOwnerManager"

  fun adminComponent(context: Context): ComponentName =
    ComponentName(context.applicationContext, AegisDeviceAdminReceiver::class.java)

  fun dpm(context: Context): DevicePolicyManager? =
    context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager

  fun isAdminActive(context: Context): Boolean {
    val manager = dpm(context) ?: return false
    return try {
      manager.isAdminActive(adminComponent(context))
    } catch (_: Exception) {
      false
    }
  }

  fun isDeviceOwner(context: Context): Boolean {
    val manager = dpm(context) ?: return false
    return try {
      manager.isDeviceOwnerApp(context.packageName)
    } catch (_: Exception) {
      false
    }
  }

  fun applyAntiBypassPolicies(
    context: Context,
    recoveryAccount: String? = null,
  ): PolicyAuditStatus {
    val manager = dpm(context) ?: return PolicyAuditStatus()
    val admin = adminComponent(context)
    if (!isDeviceOwner(context)) {
      return getPolicyAuditStatus(context)
    }

    try {
      manager.setUninstallBlocked(admin, context.packageName, true)
    } catch (e: Exception) {
      Log.w(TAG, "setUninstallBlocked failed", e)
    }

    val restrictions = listOf(
      UserManager.DISALLOW_FACTORY_RESET,
      UserManager.DISALLOW_SAFE_BOOT,
      UserManager.DISALLOW_DEBUGGING_FEATURES,
      UserManager.DISALLOW_USB_FILE_TRANSFER,
      UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
      UserManager.DISALLOW_ADD_USER,
    )
    restrictions.forEach { restriction ->
      try {
        manager.addUserRestriction(admin, restriction)
      } catch (e: Exception) {
        Log.w(TAG, "addUserRestriction($restriction) failed", e)
      }
    }

    try {
      manager.setLockTaskPackages(admin, arrayOf(context.packageName))
    } catch (e: Exception) {
      Log.w(TAG, "setLockTaskPackages failed", e)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val account = recoveryAccount?.trim()?.takeIf { it.isNotEmpty() }
      if (account != null) {
        try {
          val frpPolicy =
            FactoryResetProtectionPolicy.Builder()
              .setFactoryResetProtectionAccounts(listOf(account))
              .setFactoryResetProtectionEnabled(true)
              .build()
          manager.setFactoryResetProtectionPolicy(admin, frpPolicy)
        } catch (e: Exception) {
          Log.w(TAG, "setFactoryResetProtectionPolicy failed", e)
        }
      }
    }

    return getPolicyAuditStatus(context)
  }

  fun lockDeviceNow(context: Context): Boolean {
    val manager = dpm(context) ?: return false
    if (!isAdminActive(context) && !isDeviceOwner(context)) return false
    return try {
      manager.lockNow()
      true
    } catch (e: SecurityException) {
      Log.w(TAG, "lockNow failed", e)
      false
    }
  }

  fun getPolicyAuditStatus(context: Context): PolicyAuditStatus {
    val manager = dpm(context) ?: return PolicyAuditStatus()
    val admin = adminComponent(context)
    val adminActive = isAdminActive(context)
    val deviceOwner = isDeviceOwner(context)

    if (!deviceOwner) {
      return PolicyAuditStatus(
        isAdminActive = adminActive,
        isDeviceOwner = false,
      )
    }

    val restrictions =
      try {
        manager.getUserRestrictions(admin)
      } catch (_: Exception) {
        null
      }

    val uninstallBlocked =
      try {
        manager.isUninstallBlocked(admin, context.packageName)
      } catch (_: Exception) {
        false
      }

    var frpConfigured = false
    var frpAccounts = emptyList<String>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      try {
        val frp = manager.getFactoryResetProtectionPolicy(admin)
        if (frp != null && frp.isFactoryResetProtectionEnabled) {
          frpConfigured = true
          frpAccounts = frp.factoryResetProtectionAccounts
        }
      } catch (_: Exception) {
        // Ignore OEM exceptions when reading FRP
      }
    }

    return PolicyAuditStatus(
      isAdminActive = adminActive,
      isDeviceOwner = true,
      uninstallBlocked = uninstallBlocked,
      disallowFactoryReset = restrictions?.getBoolean(UserManager.DISALLOW_FACTORY_RESET, false) == true,
      disallowSafeBoot = restrictions?.getBoolean(UserManager.DISALLOW_SAFE_BOOT, false) == true,
      disallowDebugging = restrictions?.getBoolean(UserManager.DISALLOW_DEBUGGING_FEATURES, false) == true,
      disallowUsbTransfer = restrictions?.getBoolean(UserManager.DISALLOW_USB_FILE_TRANSFER, false) == true,
      disallowUnknownSources =
        restrictions?.getBoolean(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, false) == true,
      disallowAddUser = restrictions?.getBoolean(UserManager.DISALLOW_ADD_USER, false) == true,
      frpPolicyConfigured = frpConfigured,
      frpAccounts = frpAccounts,
    )
  }
}
