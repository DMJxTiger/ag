package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.example.data.DirectBootStorage

class AegisApplication : Application() {

  override fun onCreate() {
    super.onCreate()
    DirectBootStorage.init(this)
    createNotificationChannels(this)
  }

  companion object {
    const val CHANNEL_TRACKING = "aegis_tracking_channel"
    const val CHANNEL_ALERT = "aegis_lock_alert_channel"

    fun createNotificationChannels(context: Context) {
      val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

      val trackingChannel =
        NotificationChannel(
            CHANNEL_TRACKING,
            context.getString(R.string.notification_channel_tracking_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = context.getString(R.string.notification_channel_tracking_desc)
            setShowBadge(false)
          }

      val alertChannel =
        NotificationChannel(
            CHANNEL_ALERT,
            context.getString(R.string.notification_channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH,
          )
          .apply {
            description = context.getString(R.string.notification_channel_alert_desc)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            enableVibration(true)
          }

      notificationManager.createNotificationChannel(trackingChannel)
      notificationManager.createNotificationChannel(alertChannel)
    }
  }
}
