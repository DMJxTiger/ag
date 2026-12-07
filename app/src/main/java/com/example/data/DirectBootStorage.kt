package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AgentSnapshot(
  val deviceId: String? = null,
  val recoveryPin: String? = null,
  val deviceName: String? = null,
  val ownerName: String? = null,
  val recoveryPhone: String? = null,
  val recoveryAccount: String? = null,
  val imei: String? = null,
  val isLocked: Boolean = false,
  val sirenActive: Boolean = false,
  val lockMessage: String = "",
  val lockRecoveryPhone: String = "",
  val lockStatus: String = "active",
  val lastCheckInEpochMs: Long = 0L,
  val lastLat: Double = 0.0,
  val lastLng: Double = 0.0,
  val lastAccuracyMeters: Int = 0,
  val lastBatteryLevel: Int = 0,
  val lastIsCharging: Boolean = false,
  val lastNetworkType: String = "Unknown",
  val lastSimCarrier: String = "Unknown",
  val lastError: String? = null,
  val checkInCount: Int = 0,
) {
  val isEnrolled: Boolean
    get() = !deviceId.isNullOrBlank()
}

object DirectBootStorage {
  private const val PREFS_NAME = "aegis_direct_boot_prefs"

  private const val KEY_DEVICE_ID = "device_id"
  private const val KEY_RECOVERY_PIN = "recovery_pin"
  private const val KEY_DEVICE_NAME = "device_name"
  private const val KEY_OWNER_NAME = "owner_name"
  private const val KEY_RECOVERY_PHONE = "recovery_phone"
  private const val KEY_RECOVERY_ACCOUNT = "recovery_account"
  private const val KEY_IMEI = "imei"
  private const val KEY_IS_LOCKED = "is_locked"
  private const val KEY_SIREN_ACTIVE = "siren_active"
  private const val KEY_LOCK_MESSAGE = "lock_message"
  private const val KEY_LOCK_RECOVERY_PHONE = "lock_recovery_phone"
  private const val KEY_LOCK_STATUS = "lock_status"
  private const val KEY_LAST_CHECKIN_MS = "last_checkin_epoch_ms"
  private const val KEY_LAST_LAT = "last_lat"
  private const val KEY_LAST_LNG = "last_lng"
  private const val KEY_LAST_ACCURACY = "last_accuracy"
  private const val KEY_LAST_BATTERY = "last_battery"
  private const val KEY_LAST_CHARGING = "last_charging"
  private const val KEY_LAST_NETWORK = "last_network"
  private const val KEY_LAST_CARRIER = "last_carrier"
  private const val KEY_LAST_ERROR = "last_error"
  private const val KEY_CHECKIN_COUNT = "checkin_count"

  @Volatile private var prefs: SharedPreferences? = null

  private val _snapshot = MutableStateFlow(AgentSnapshot())
  val snapshot: StateFlow<AgentSnapshot> = _snapshot.asStateFlow()

  private fun prefs(context: Context): SharedPreferences {
    val existing = prefs
    if (existing != null) return existing
    return synchronized(this) {
      val doubleCheck = prefs
      if (doubleCheck != null) return@synchronized doubleCheck
      val dpsContext = context.createDeviceProtectedStorageContext()
      dpsContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also {
        prefs = it
        _snapshot.value = readSnapshot(it)
      }
    }
  }

  fun init(context: Context) {
    prefs(context)
  }

  fun getSnapshot(context: Context): AgentSnapshot {
    val p = prefs(context)
    return readSnapshot(p).also { _snapshot.value = it }
  }

  fun getDeviceId(context: Context): String? =
    prefs(context).getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }

  fun getRecoveryPin(context: Context): String? =
    prefs(context).getString(KEY_RECOVERY_PIN, null)?.takeIf { it.isNotBlank() }

  fun getRecoveryAccount(context: Context): String? =
    prefs(context).getString(KEY_RECOVERY_ACCOUNT, null)?.takeIf { it.isNotBlank() }

  fun isLocked(context: Context): Boolean = prefs(context).getBoolean(KEY_IS_LOCKED, false)

  fun isSirenActive(context: Context): Boolean = prefs(context).getBoolean(KEY_SIREN_ACTIVE, false)

  fun saveEnrollment(
    context: Context,
    deviceId: String,
    recoveryPin: String,
    deviceName: String,
    ownerName: String,
    recoveryPhone: String,
    recoveryAccount: String?,
    imei: String?,
  ) {
    val p = prefs(context)
    p.edit()
      .putString(KEY_DEVICE_ID, deviceId)
      .putString(KEY_RECOVERY_PIN, recoveryPin)
      .putString(KEY_DEVICE_NAME, deviceName)
      .putString(KEY_OWNER_NAME, ownerName)
      .putString(KEY_RECOVERY_PHONE, recoveryPhone)
      .putString(KEY_RECOVERY_ACCOUNT, recoveryAccount?.trim().orEmpty())
      .putString(KEY_IMEI, imei?.trim().orEmpty())
      .putString(KEY_LOCK_RECOVERY_PHONE, recoveryPhone)
      .remove(KEY_LAST_ERROR)
      .apply()
    _snapshot.value = readSnapshot(p)
  }

  fun updateTelemetry(
    context: Context,
    lat: Double,
    lng: Double,
    accuracyMeters: Int,
    batteryLevel: Int,
    isCharging: Boolean,
    networkType: String,
    simCarrier: String,
  ) {
    val p = prefs(context)
    val nextCount = p.getInt(KEY_CHECKIN_COUNT, 0) + 1
    p.edit()
      .putLong(KEY_LAST_CHECKIN_MS, System.currentTimeMillis())
      .putLong(KEY_LAST_LAT, java.lang.Double.doubleToRawLongBits(lat))
      .putLong(KEY_LAST_LNG, java.lang.Double.doubleToRawLongBits(lng))
      .putInt(KEY_LAST_ACCURACY, accuracyMeters)
      .putInt(KEY_LAST_BATTERY, batteryLevel)
      .putBoolean(KEY_LAST_CHARGING, isCharging)
      .putString(KEY_LAST_NETWORK, networkType)
      .putString(KEY_LAST_CARRIER, simCarrier)
      .putInt(KEY_CHECKIN_COUNT, nextCount)
      .remove(KEY_LAST_ERROR)
      .apply()
    _snapshot.value = readSnapshot(p)
  }

  fun updateLockDirective(
    context: Context,
    isLocked: Boolean,
    sirenActive: Boolean,
    lockMessage: String,
    recoveryPhone: String,
    status: String,
  ) {
    val p = prefs(context)
    p.edit()
      .putBoolean(KEY_IS_LOCKED, isLocked)
      .putBoolean(KEY_SIREN_ACTIVE, sirenActive)
      .putString(KEY_LOCK_MESSAGE, lockMessage)
      .putString(KEY_LOCK_RECOVERY_PHONE, recoveryPhone)
      .putString(KEY_LOCK_STATUS, status)
      .apply()
    _snapshot.value = readSnapshot(p)
  }

  fun markUnlocked(context: Context) {
    val p = prefs(context)
    p.edit()
      .putBoolean(KEY_IS_LOCKED, false)
      .putBoolean(KEY_SIREN_ACTIVE, false)
      .putString(KEY_LOCK_STATUS, "unlocked")
      .apply()
    _snapshot.value = readSnapshot(p)
  }

  fun recordError(context: Context, message: String?) {
    val p = prefs(context)
    p.edit().putString(KEY_LAST_ERROR, message).apply()
    _snapshot.value = readSnapshot(p)
  }

  fun clearEnrollment(context: Context) {
    val p = prefs(context)
    p.edit().clear().apply()
    _snapshot.value = readSnapshot(p)
  }

  private fun readSnapshot(p: SharedPreferences): AgentSnapshot {
    val latBits = p.getLong(KEY_LAST_LAT, 0L)
    val lngBits = p.getLong(KEY_LAST_LNG, 0L)
    return AgentSnapshot(
      deviceId = p.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() },
      recoveryPin = p.getString(KEY_RECOVERY_PIN, null)?.takeIf { it.isNotBlank() },
      deviceName = p.getString(KEY_DEVICE_NAME, null)?.takeIf { it.isNotBlank() },
      ownerName = p.getString(KEY_OWNER_NAME, null)?.takeIf { it.isNotBlank() },
      recoveryPhone = p.getString(KEY_RECOVERY_PHONE, null)?.takeIf { it.isNotBlank() },
      recoveryAccount = p.getString(KEY_RECOVERY_ACCOUNT, null)?.takeIf { it.isNotBlank() },
      imei = p.getString(KEY_IMEI, null)?.takeIf { it.isNotBlank() },
      isLocked = p.getBoolean(KEY_IS_LOCKED, false),
      sirenActive = p.getBoolean(KEY_SIREN_ACTIVE, false),
      lockMessage = p.getString(KEY_LOCK_MESSAGE, "").orEmpty(),
      lockRecoveryPhone =
        p.getString(KEY_LOCK_RECOVERY_PHONE, null)
          ?: p.getString(KEY_RECOVERY_PHONE, "").orEmpty(),
      lockStatus = p.getString(KEY_LOCK_STATUS, "active").orEmpty(),
      lastCheckInEpochMs = p.getLong(KEY_LAST_CHECKIN_MS, 0L),
      lastLat = if (latBits == 0L) 0.0 else java.lang.Double.longBitsToDouble(latBits),
      lastLng = if (lngBits == 0L) 0.0 else java.lang.Double.longBitsToDouble(lngBits),
      lastAccuracyMeters = p.getInt(KEY_LAST_ACCURACY, 0),
      lastBatteryLevel = p.getInt(KEY_LAST_BATTERY, 0),
      lastIsCharging = p.getBoolean(KEY_LAST_CHARGING, false),
      lastNetworkType = p.getString(KEY_LAST_NETWORK, "Unknown") ?: "Unknown",
      lastSimCarrier = p.getString(KEY_LAST_CARRIER, "Unknown") ?: "Unknown",
      lastError = p.getString(KEY_LAST_ERROR, null)?.takeIf { it.isNotBlank() },
      checkInCount = p.getInt(KEY_CHECKIN_COUNT, 0),
    )
  }
}
