package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.AegisApplication
import com.example.MainActivity
import com.example.R
import com.example.data.DirectBootStorage
import com.example.telemetry.DeviceTelemetryCollector
import com.example.worker.CheckInRetryWorker
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AegisTrackingService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var loopJob: Job? = null
  private val checkInInProgress = AtomicBoolean(false)
  private var networkCallback: ConnectivityManager.NetworkCallback? = null

  override fun onCreate() {
    super.onCreate()
    val dpsContext = createDeviceProtectedStorageContext()
    DirectBootStorage.init(dpsContext)
    AegisApplication.createNotificationChannels(dpsContext)
    startAsForeground()
    registerNetworkReconnectCallback()
    startTrackingLoop()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    startAsForeground()
    if (intent?.action == ACTION_IMMEDIATE_CHECKIN) {
      triggerImmediateCheckIn()
    }
    if (loopJob?.isActive != true) {
      startTrackingLoop()
    }
    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    super.onDestroy()
    unregisterNetworkCallback()
    serviceScope.cancel()
  }

  private fun startAsForeground() {
    val notification = buildNotification()
    val fgsType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
      } else {
        0
      }

    try {
      ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    } catch (e: SecurityException) {
      Log.w(TAG, "Location foreground service permission not yet granted: ${e.message}")
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        startForeground(NOTIFICATION_ID, notification)
      } else {
        stopSelf()
      }
    }
  }

  private fun buildNotification(): Notification {
    val launchIntent = Intent(this, MainActivity::class.java)
    val pendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    return NotificationCompat.Builder(this, AegisApplication.CHANNEL_TRACKING)
      .setSmallIcon(android.R.drawable.ic_menu_mylocation)
      .setContentTitle(getString(R.string.notification_tracking_title))
      .setContentText(getString(R.string.notification_tracking_body))
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setOngoing(true)
      .setContentIntent(pendingIntent)
      .build()
  }

  private fun startTrackingLoop() {
    loopJob?.cancel()
    loopJob =
      serviceScope.launch {
        while (isActive) {
          val dpsContext = createDeviceProtectedStorageContext()
          if (DirectBootStorage.getDeviceId(dpsContext).isNullOrBlank()) {
            delay(CHECKIN_INTERVAL_MS)
            continue
          }

          if (DeviceTelemetryCollector.isNetworkConnected(dpsContext)) {
            runCheckInSafely(dpsContext)
          } else {
            DirectBootStorage.recordError(dpsContext, "Offline — queued WorkManager retry")
            CheckInRetryWorker.enqueue(dpsContext)
          }

          delay(CHECKIN_INTERVAL_MS)
        }
      }
  }

  private fun triggerImmediateCheckIn() {
    serviceScope.launch {
      val dpsContext = createDeviceProtectedStorageContext()
      if (DeviceTelemetryCollector.isNetworkConnected(dpsContext)) {
        runCheckInSafely(dpsContext)
      } else {
        CheckInRetryWorker.enqueue(dpsContext)
      }
    }
  }

  private suspend fun runCheckInSafely(context: Context) {
    if (!checkInInProgress.compareAndSet(false, true)) return
    try {
      val res = CheckInOrchestrator.performCheckIn(context)
      if (res.isFailure) {
        CheckInRetryWorker.enqueue(context)
      }
    } finally {
      checkInInProgress.set(false)
    }
  }

  private fun registerNetworkReconnectCallback() {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    val request =
      NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()
    val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          Log.i(TAG, "Network available — triggering immediate check-in")
          triggerImmediateCheckIn()
        }
      }
    networkCallback = callback
    try {
      cm.registerNetworkCallback(request, callback)
    } catch (e: Exception) {
      Log.w(TAG, "registerNetworkCallback failed", e)
    }
  }

  private fun unregisterNetworkCallback() {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    networkCallback?.let {
      try {
        cm.unregisterNetworkCallback(it)
      } catch (_: Exception) {}
    }
    networkCallback = null
  }

  companion object {
    private const val TAG = "AegisTrackingService"
    private const val NOTIFICATION_ID = 4101
    private const val CHECKIN_INTERVAL_MS = 30_000L
    const val ACTION_IMMEDIATE_CHECKIN = "com.example.action.IMMEDIATE_CHECKIN"

    fun start(context: Context, immediateCheckIn: Boolean = true) {
      val intent =
        Intent(context, AegisTrackingService::class.java).apply {
          if (immediateCheckIn) action = ACTION_IMMEDIATE_CHECKIN
        }
      try {
        ContextCompat.startForegroundService(context, intent)
      } catch (e: Exception) {
        Log.w(TAG, "Failed to start AegisTrackingService: ${e.message}")
        CheckInRetryWorker.enqueue(context)
      }
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, AegisTrackingService::class.java))
    }
  }
}
