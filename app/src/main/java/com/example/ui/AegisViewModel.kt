package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AgentSnapshot
import com.example.data.DirectBootStorage
import com.example.data.EnrollDeviceRequest
import com.example.data.MotherRepository
import com.example.policy.DeviceOwnerManager
import com.example.policy.PolicyAuditStatus
import com.example.service.AegisTrackingService
import com.example.service.CheckInOrchestrator
import com.example.telemetry.DeviceTelemetryCollector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PermissionAuditState(
  val fineLocation: Boolean = false,
  val backgroundLocation: Boolean = false,
  val phoneState: Boolean = false,
  val postNotifications: Boolean = false,
  val ignoringBatteryOptimizations: Boolean = false,
) {
  val allCriticalGranted: Boolean
    get() = fineLocation && backgroundLocation && phoneState && postNotifications && ignoringBatteryOptimizations
}

data class EnrollmentFormState(
  val deviceName: String = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
  val ownerName: String = "",
  val recoveryPhone: String = "",
  val unlockPin: String = "",
  val imei: String = "",
  val recoveryAccount: String = "",
)

data class AegisUiState(
  val snapshot: AgentSnapshot = AgentSnapshot(),
  val policyAudit: PolicyAuditStatus = PolicyAuditStatus(),
  val permissions: PermissionAuditState = PermissionAuditState(),
  val form: EnrollmentFormState = EnrollmentFormState(),
  val isEnrolling: Boolean = false,
  val isCheckingIn: Boolean = false,
  val bannerMessage: String? = null,
  val bannerIsError: Boolean = false,
)

class AegisViewModel(application: Application) : AndroidViewModel(application) {
  private val dpsContext: Context = application.createDeviceProtectedStorageContext()
  private val repository = MotherRepository()

  private val _uiState = MutableStateFlow(AegisUiState())
  val uiState: StateFlow<AegisUiState> = _uiState.asStateFlow()

  init {
    DirectBootStorage.init(dpsContext)
    viewModelScope.launch {
      DirectBootStorage.snapshot.collect { snap ->
        _uiState.update { it.copy(snapshot = snap) }
      }
    }
    refreshSystemAudit()
    if (!DirectBootStorage.getDeviceId(dpsContext).isNullOrBlank()) {
      AegisTrackingService.start(dpsContext, immediateCheckIn = false)
    }
  }

  fun refreshSystemAudit() {
    val permissions = readPermissionState(dpsContext)
    val policy = DeviceOwnerManager.getPolicyAuditStatus(dpsContext)
    val snap = DirectBootStorage.getSnapshot(dpsContext)
    _uiState.update {
      it.copy(
        snapshot = snap,
        permissions = permissions,
        policyAudit = policy,
      )
    }
  }

  fun updateDeviceName(value: String) =
    _uiState.update { it.copy(form = it.form.copy(deviceName = value)) }

  fun updateOwnerName(value: String) =
    _uiState.update { it.copy(form = it.form.copy(ownerName = value)) }

  fun updateRecoveryPhone(value: String) =
    _uiState.update { it.copy(form = it.form.copy(recoveryPhone = value)) }

  fun updateUnlockPin(value: String) =
    _uiState.update { it.copy(form = it.form.copy(unlockPin = value.filter { ch -> ch.isDigit() }.take(12))) }

  fun updateImei(value: String) =
    _uiState.update { it.copy(form = it.form.copy(imei = value)) }

  fun updateRecoveryAccount(value: String) =
    _uiState.update { it.copy(form = it.form.copy(recoveryAccount = value)) }

  fun clearBanner() = _uiState.update { it.copy(bannerMessage = null, bannerIsError = false) }

  fun enrollDevice() {
    val form = _uiState.value.form
    if (form.deviceName.isBlank() || form.ownerName.isBlank() || form.recoveryPhone.isBlank() || form.unlockPin.length < 4) {
      _uiState.update {
        it.copy(
          bannerMessage = "Enter device name, owner name, recovery phone, and a 4+ digit unlock PIN.",
          bannerIsError = true,
        )
      }
      return
    }

    viewModelScope.launch(Dispatchers.IO) {
      _uiState.update { it.copy(isEnrolling = true, bannerMessage = null, bannerIsError = false) }

      val resolvedImei = form.imei.trim().ifBlank { DeviceTelemetryCollector.resolveHardwareId(dpsContext) }
      val simCarrier = DeviceTelemetryCollector.getSimCarrier(dpsContext)
      val request =
        EnrollDeviceRequest(
          name = form.deviceName.trim(),
          manufacturer = Build.MANUFACTURER,
          model = Build.MODEL,
          osVersion = "Android ${Build.VERSION.RELEASE}",
          imei = resolvedImei,
          simCarrier = simCarrier,
          ownerName = form.ownerName.trim(),
          recoveryPhone = form.recoveryPhone.trim(),
          unlockPin = form.unlockPin.trim(),
          enrollmentType = "android-enterprise-do",
        )

      repository
        .enroll(request)
        .onSuccess { deviceId ->
          DirectBootStorage.saveEnrollment(
            context = dpsContext,
            deviceId = deviceId,
            recoveryPin = form.unlockPin.trim(),
            deviceName = form.deviceName.trim(),
            ownerName = form.ownerName.trim(),
            recoveryPhone = form.recoveryPhone.trim(),
            recoveryAccount = form.recoveryAccount.trim().ifBlank { null },
            imei = resolvedImei,
          )
          val updatedPolicies =
            DeviceOwnerManager.applyAntiBypassPolicies(
              dpsContext,
              form.recoveryAccount.trim().ifBlank { null },
            )
          AegisTrackingService.start(dpsContext, immediateCheckIn = true)
          _uiState.update {
            it.copy(
              isEnrolling = false,
              policyAudit = updatedPolicies,
              bannerMessage = "Enrolled successfully. Device ID: $deviceId",
              bannerIsError = false,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isEnrolling = false,
              bannerMessage = error.message ?: "Enrollment request failed",
              bannerIsError = true,
            )
          }
        }
    }
  }

  fun triggerImmediateCheckIn() {
    viewModelScope.launch(Dispatchers.IO) {
      _uiState.update { it.copy(isCheckingIn = true, bannerMessage = null, bannerIsError = false) }
      val result = CheckInOrchestrator.performCheckIn(dpsContext, repository)
      _uiState.update {
        it.copy(
          isCheckingIn = false,
          bannerMessage =
            if (result.isSuccess) "Check-in synced with Mother Web."
            else "Check-in failed: ${result.exceptionOrNull()?.message ?: "Offline"}",
          bannerIsError = result.isFailure,
        )
      }
      refreshSystemAudit()
    }
  }

  fun reapplyPolicies() {
    val account = DirectBootStorage.getRecoveryAccount(dpsContext)
    val audit = DeviceOwnerManager.applyAntiBypassPolicies(dpsContext, account)
    _uiState.update {
      it.copy(
        policyAudit = audit,
        bannerMessage =
          if (audit.isDeviceOwner) "Anti-bypass Device Owner policies enforced."
          else "App is not Device Owner yet. Provision via QR or adb dpm command.",
        bannerIsError = !audit.isDeviceOwner,
      )
    }
  }

  fun restartTrackingService() {
    AegisTrackingService.start(dpsContext, immediateCheckIn = true)
    _uiState.update {
      it.copy(
        bannerMessage = "Persistent tracking service signaled.",
        bannerIsError = false,
      )
    }
  }

  private fun readPermissionState(context: Context): PermissionAuditState {
    val fine =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val bg =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        fine
      }
    val phone =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED
    val notifications =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val ignoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

    return PermissionAuditState(
      fineLocation = fine,
      backgroundLocation = bg,
      phoneState = phone,
      postNotifications = notifications,
      ignoringBatteryOptimizations = ignoringBattery,
    )
  }
}
