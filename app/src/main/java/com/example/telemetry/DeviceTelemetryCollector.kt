package com.example.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

data class LocationReading(
  val lat: Double,
  val lng: Double,
  val accuracyMeters: Int,
  val hasFix: Boolean,
)

data class DeviceTelemetry(
  val lat: Double,
  val lng: Double,
  val accuracyMeters: Int,
  val batteryLevel: Int,
  val isCharging: Boolean,
  val networkType: String,
  val simCarrier: String,
  val osVersion: String,
)

object DeviceTelemetryCollector {

  fun hasLocationPermission(context: Context): Boolean {
    val fine =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarse =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  fun isNetworkConnected(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  fun getBatteryStatus(context: Context): Pair<Int, Boolean> {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level =
      bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        ?: run {
          val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
          val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
          if (rawLevel >= 0 && scale > 0) ((rawLevel * 100f) / scale).toInt() else 0
        }
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging =
      status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL ||
        (bm?.isCharging == true)
    return level.coerceIn(0, 100) to isCharging
  }

  fun getSimCarrier(context: Context): String {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val name =
      try {
        tm?.networkOperatorName?.takeIf { it.isNotBlank() }
          ?: tm?.simOperatorName?.takeIf { it.isNotBlank() }
      } catch (_: SecurityException) {
        null
      }
    return name ?: "Unknown"
  }

  @SuppressLint("MissingPermission", "HardwareIds")
  fun resolveHardwareId(context: Context): String {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val hasPhoneState =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED
    if (hasPhoneState && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      try {
        @Suppress("DEPRECATION")
        val imei = tm?.imei
        if (!imei.isNullOrBlank()) return imei
      } catch (_: SecurityException) {
        // Fall through to ANDROID_ID
      }
    }
    return try {
      Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        ?.takeIf { it.isNotBlank() } ?: "UNKNOWN_HW_ID"
    } catch (_: Exception) {
      "UNKNOWN_HW_ID"
    }
  }

  @SuppressLint("MissingPermission")
  fun getNetworkType(context: Context): String {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "Offline"
    val network = cm.activeNetwork ?: return "Offline"
    val caps = cm.getNetworkCapabilities(network) ?: return "Offline"

    return when {
      caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
      caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
      caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
        val hasPhoneState =
          ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) {
          "LTE"
        } else {
          val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
          val dataType =
            try {
              tm?.dataNetworkType ?: TelephonyManager.NETWORK_TYPE_UNKNOWN
            } catch (_: SecurityException) {
              TelephonyManager.NETWORK_TYPE_UNKNOWN
            }
          when (dataType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_GPRS -> "2G"
            else -> "LTE"
          }
        }
      }
      else -> "Connected"
    }
  }

  @SuppressLint("MissingPermission")
  suspend fun getBestLocation(context: Context): LocationReading {
    if (!hasLocationPermission(context)) {
      return LocationReading(0.0, 0.0, 0, hasFix = false)
    }

    val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    val cts = CancellationTokenSource()

    val current: Location? =
      withTimeoutOrNull(6_000L) {
        try {
          fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).awaitNullable()
        } catch (_: Exception) {
          null
        }
      } ?: run {
        cts.cancel()
        null
      }

    val resolved: Location? =
      current
        ?: withTimeoutOrNull(2_000L) {
          try {
            fusedClient.lastLocation.awaitNullable()
          } catch (_: Exception) {
            null
          }
        }
        ?: getLastKnownPlatformLocation(context)

    return if (resolved != null) {
      LocationReading(
        lat = resolved.latitude,
        lng = resolved.longitude,
        accuracyMeters = resolved.accuracy.toInt().coerceAtLeast(1),
        hasFix = true,
      )
    } else {
      LocationReading(0.0, 0.0, 0, hasFix = false)
    }
  }

  @SuppressLint("MissingPermission")
  private fun getLastKnownPlatformLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    return providers
      .mapNotNull { provider ->
        try {
          lm.getLastKnownLocation(provider)
        } catch (_: Exception) {
          null
        }
      }
      .maxByOrNull { it.time }
  }

  suspend fun collectTelemetry(context: Context): DeviceTelemetry {
    val location = getBestLocation(context)
    val (battery, charging) = getBatteryStatus(context)
    return DeviceTelemetry(
      lat = location.lat,
      lng = location.lng,
      accuracyMeters = location.accuracyMeters,
      batteryLevel = battery,
      isCharging = charging,
      networkType = getNetworkType(context),
      simCarrier = getSimCarrier(context),
      osVersion = "Android ${Build.VERSION.RELEASE}",
    )
  }

  private suspend fun <T> Task<T>.awaitNullable(): T? =
    suspendCancellableCoroutine { cont ->
      addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
      }
      addOnFailureListener {
        if (cont.isActive) cont.resume(null)
      }
      addOnCanceledListener {
        if (cont.isActive) cont.resume(null)
      }
    }
}
