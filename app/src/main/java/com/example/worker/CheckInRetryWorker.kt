package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.DirectBootStorage
import com.example.service.AegisTrackingService
import com.example.service.CheckInOrchestrator
import java.util.concurrent.TimeUnit

class CheckInRetryWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val dpsContext = applicationContext.createDeviceProtectedStorageContext()
    DirectBootStorage.init(dpsContext)

    if (DirectBootStorage.getDeviceId(dpsContext).isNullOrBlank()) {
      return Result.success()
    }

    // Ensure foreground location tracking service resumes as soon as connectivity returns
    AegisTrackingService.start(dpsContext)

    val checkInResult = CheckInOrchestrator.performCheckIn(dpsContext)
    return if (checkInResult.isSuccess) {
      Log.i(TAG, "WorkManager check-in succeeded")
      Result.success()
    } else {
      Log.w(TAG, "WorkManager check-in failed, scheduling retry")
      Result.retry()
    }
  }

  companion object {
    private const val TAG = "CheckInRetryWorker"
    private const val UNIQUE_WORK_NAME = "aegis_checkin_retry_work"

    fun enqueue(context: Context) {
      val constraints =
        Constraints.Builder()
          .setRequiredNetworkType(NetworkType.CONNECTED)
          .build()

      val request =
        OneTimeWorkRequestBuilder<CheckInRetryWorker>()
          .setConstraints(constraints)
          .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
          .build()

      try {
        WorkManager.getInstance(context.applicationContext)
          .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
      } catch (e: Exception) {
        Log.w(TAG, "Failed to enqueue WorkManager retry (may be Direct Boot pre-unlock)", e)
      }
    }
  }
}
