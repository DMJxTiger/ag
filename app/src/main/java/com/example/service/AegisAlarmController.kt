package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object AegisAlarmController {
  private const val TAG = "AegisAlarmController"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  @Volatile private var mediaPlayer: MediaPlayer? = null
  @Volatile private var fallbackToneJob: Job? = null
  @Volatile private var toneGenerator: ToneGenerator? = null
  @Volatile private var previousAlarmVolume: Int? = null
  @Volatile private var isPlaying: Boolean = false

  @Synchronized
  fun startSiren(context: Context) {
    val appContext = context.applicationContext
    val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    if (audioManager != null) {
      if (previousAlarmVolume == null) {
        previousAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
      }
      try {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
      } catch (e: SecurityException) {
        Log.w(TAG, "Unable to override alarm volume", e)
      }
    }

    if (isPlaying) return

    val alarmUri =
      RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    if (alarmUri != null) {
      try {
        val player =
          MediaPlayer().apply {
            setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            )
            setDataSource(appContext, alarmUri)
            isLooping = true
            prepare()
            start()
          }
        mediaPlayer = player
        isPlaying = true
        Log.i(TAG, "Stolen-mode alarm siren started via MediaPlayer")
        return
      } catch (e: Exception) {
        Log.w(TAG, "MediaPlayer siren failed, falling back to ToneGenerator", e)
      }
    }

    startFallbackToneLoop()
  }

  private fun startFallbackToneLoop() {
    isPlaying = true
    fallbackToneJob?.cancel()
    fallbackToneJob =
      scope.launch(Dispatchers.Default) {
        val tg =
          try {
            ToneGenerator(AudioManager.STREAM_ALARM, 100)
          } catch (e: Exception) {
            Log.e(TAG, "ToneGenerator unavailable", e)
            null
          }
        toneGenerator = tg
        while (isActive && isPlaying) {
          try {
            tg?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 900)
          } catch (_: Exception) {
            break
          }
          delay(1000L)
        }
      }
  }

  @Synchronized
  fun stopSiren(context: Context) {
    isPlaying = false
    fallbackToneJob?.cancel()
    fallbackToneJob = null

    try {
      toneGenerator?.stopTone()
      toneGenerator?.release()
    } catch (_: Exception) {}
    toneGenerator = null

    try {
      mediaPlayer?.let { player ->
        if (player.isPlaying) player.stop()
        player.release()
      }
    } catch (_: Exception) {}
    mediaPlayer = null

    val savedVol = previousAlarmVolume
    if (savedVol != null) {
      val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      try {
        audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, savedVol, 0)
      } catch (_: Exception) {}
      previousAlarmVolume = null
    }
    Log.i(TAG, "Alarm siren stopped")
  }
}
