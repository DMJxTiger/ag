package com.example.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DirectBootStorage
import com.example.data.MotherRepository
import com.example.data.UnlockResult
import com.example.policy.DeviceOwnerManager
import com.example.service.AegisAlarmController
import com.example.service.CheckInOrchestrator
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LockOverlayActivity : ComponentActivity() {

  private val repository = MotherRepository()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    configureLockScreenWindow()

    val dpsContext = createDeviceProtectedStorageContext()
    DirectBootStorage.init(dpsContext)

    if (DeviceOwnerManager.isDeviceOwner(dpsContext)) {
      try {
        startLockTask()
      } catch (_: Exception) {
        // Not whitelisted or lock task already active
      }
    }

    setContent {
      MyApplicationTheme(darkTheme = true) {
        val snapshot by DirectBootStorage.snapshot.collectAsStateWithLifecycle()

        // If unlocked remotely by Mother Web check-in, close lock overlay immediately
        LaunchedEffect(snapshot.isLocked) {
          if (!snapshot.isLocked) {
            releaseLockOverlay()
          }
        }

        BackHandler(enabled = true) {
          // Back navigation intentionally disabled while Stolen Mode is active
        }

        LockOverlayScreen(
          lockMessage =
            snapshot.lockMessage.ifBlank { getString(R.string.lock_default_message) },
          recoveryPhone = snapshot.lockRecoveryPhone,
          sirenActive = snapshot.sirenActive,
          deviceId = snapshot.deviceId.orEmpty(),
          onCallRecoveryPhone = { phone ->
            if (phone.isNotBlank()) {
              val dialIntent =
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
                  addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
              startActivity(dialIntent)
            }
          },
          onVerifyPin = { pin ->
            val devId = DirectBootStorage.getDeviceId(dpsContext).orEmpty()
            withContext(Dispatchers.IO) { repository.verifyUnlockPin(devId, pin) }
          },
          onUnlockSucceeded = {
            DirectBootStorage.markUnlocked(dpsContext)
            releaseLockOverlay()
          },
        )
      }
    }
  }

  private fun configureLockScreenWindow() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)
    }
    @Suppress("DEPRECATION")
    window.addFlags(
      WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
    )
  }

  private fun releaseLockOverlay() {
    val dpsContext = createDeviceProtectedStorageContext()
    AegisAlarmController.stopSiren(dpsContext)
    CheckInOrchestrator.cancelLockAlertNotification(dpsContext)
    try {
      stopLockTask()
    } catch (_: Exception) {}
    finish()
  }
}

@Composable
private fun LockOverlayScreen(
  lockMessage: String,
  recoveryPhone: String,
  sirenActive: Boolean,
  deviceId: String,
  onCallRecoveryPhone: (String) -> Unit,
  onVerifyPin: suspend (String) -> UnlockResult,
  onUnlockSucceeded: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  var pin by remember { mutableStateOf("") }
  var showPin by remember { mutableStateOf(false) }
  var isVerifying by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  val pulse = rememberInfiniteTransition(label = "lockPulse")
  val borderColor by
    pulse.animateColor(
      initialValue = MaterialTheme.colorScheme.error,
      targetValue = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 800),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "lockBorderPulse",
    )

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors =
              listOf(
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.background,
              )
          )
        )
        .systemBarsPadding()
        .padding(horizontal = 24.dp, vertical = 20.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier.widthIn(max = 520.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      Spacer(modifier = Modifier.height(8.dp))

      Box(
        modifier =
          Modifier.size(88.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.errorContainer)
            .border(2.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = "Device Locked",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(42.dp),
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "STOLEN MODE ACTIVE",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.error,
          textAlign = TextAlign.Center,
        )
        if (deviceId.isNotBlank()) {
          Text(
            text = "ID: $deviceId",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (sirenActive) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(50),
          modifier = Modifier.border(1.dp, borderColor, RoundedCornerShape(50)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.NotificationsActive,
              contentDescription = "Alarm Siren Active",
              tint = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "MAX VOLUME SIREN SOUNDING",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onErrorContainer,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Shield,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Owner Notice",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Text(
            text = lockMessage,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("lock_message_text"),
          )
        }
      }

      if (recoveryPhone.isNotBlank()) {
        OutlinedButton(
          onClick = { onCallRecoveryPhone(recoveryPhone) },
          modifier =
            Modifier.fillMaxWidth()
              .height(54.dp)
              .testTag("call_recovery_phone_button"),
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.outlinedButtonColors(
              contentColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
          Icon(
            imageVector = Icons.Filled.Call,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "Call Recovery Phone ($recoveryPhone)",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = MaterialTheme.shapes.large,
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(
            text = "Remote PIN Verification",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          OutlinedTextField(
            value = pin,
            onValueChange = { next ->
              pin = next.filter { it.isDigit() }.take(12)
              errorText = null
            },
            label = { Text("Enter Recovery PIN") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation =
              if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(onClick = { showPin = !showPin }) {
                Icon(
                  imageVector = if (showPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (showPin) "Hide PIN" else "Show PIN",
                )
              }
            },
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
              ),
            modifier = Modifier.fillMaxWidth().testTag("lock_pin_input"),
          )

          if (!errorText.isNullOrBlank()) {
            Text(
              text = errorText.orEmpty(),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.testTag("lock_error_text"),
            )
          }

          Button(
            onClick = {
              if (pin.length < 4) {
                errorText = "Enter your recovery PIN (4+ digits)."
                return@Button
              }
              scope.launch {
                isVerifying = true
                errorText = null
                when (val res = onVerifyPin(pin)) {
                  is UnlockResult.Unlocked -> onUnlockSucceeded()
                  is UnlockResult.Rejected -> errorText = res.reason
                  is UnlockResult.NetworkError ->
                    errorText = "Cannot reach Mother Web: ${res.reason}"
                }
                isVerifying = false
              }
            },
            enabled = !isVerifying,
            modifier =
              Modifier.fillMaxWidth()
                .height(54.dp)
                .testTag("verify_unlock_button"),
            shape = MaterialTheme.shapes.medium,
          ) {
            if (isVerifying) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text("Verifying with Mother Web…")
            } else {
              Icon(
                imageVector = Icons.Filled.LockOpen,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text("Verify & Unlock Device", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }
    }
  }
}
