package com.example.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun EnrollmentScreen(
  uiState: AegisUiState,
  onDeviceNameChange: (String) -> Unit,
  onOwnerNameChange: (String) -> Unit,
  onRecoveryPhoneChange: (String) -> Unit,
  onUnlockPinChange: (String) -> Unit,
  onImeiChange: (String) -> Unit,
  onRecoveryAccountChange: (String) -> Unit,
  onEnrollClick: () -> Unit,
  onRequestFineLocation: () -> Unit,
  onRequestBackgroundLocation: () -> Unit,
  onRequestPhoneState: () -> Unit,
  onRequestNotifications: () -> Unit,
  onRequestBatteryOptimization: () -> Unit,
  onReapplyPolicies: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showPin by remember { mutableStateOf(false) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      // Hero Banner
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(
              Brush.linearGradient(
                colors =
                  listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                    MaterialTheme.colorScheme.surface,
                  )
              )
            )
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .padding(20.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Box(
            modifier =
              Modifier.size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.Shield,
              contentDescription = "AegisGuard Shield",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(30.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Device Provisioning",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Enroll into Mother Web for Direct Boot telemetry and remote Stolen Mode.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      PermissionsChecklistCard(
        permissions = uiState.permissions,
        onRequestFineLocation = onRequestFineLocation,
        onRequestBackgroundLocation = onRequestBackgroundLocation,
        onRequestPhoneState = onRequestPhoneState,
        onRequestNotifications = onRequestNotifications,
        onRequestBatteryOptimization = onRequestBatteryOptimization,
      )

      // Enrollment Form
      Surface(
        color = MaterialTheme.colorScheme.surface,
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
            text = "Device & Owner Identity",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          OutlinedTextField(
            value = uiState.form.deviceName,
            onValueChange = onDeviceNameChange,
            label = { Text("Device Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("enroll_device_name_input"),
          )

          OutlinedTextField(
            value = uiState.form.ownerName,
            onValueChange = onOwnerNameChange,
            label = { Text("Owner Full Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("enroll_owner_name_input"),
          )

          OutlinedTextField(
            value = uiState.form.recoveryPhone,
            onValueChange = onRecoveryPhoneChange,
            label = { Text("Recovery Phone *") },
            placeholder = { Text("+1 555 0199") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth().testTag("enroll_recovery_phone_input"),
          )

          OutlinedTextField(
            value = uiState.form.unlockPin,
            onValueChange = onUnlockPinChange,
            label = { Text("Remote Unlock PIN (4+ digits) *") },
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
            modifier = Modifier.fillMaxWidth().testTag("enroll_unlock_pin_input"),
          )

          OutlinedTextField(
            value = uiState.form.imei,
            onValueChange = onImeiChange,
            label = { Text("IMEI / Serial (Optional)") },
            placeholder = { Text("Auto-detects hardware ID if blank") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("enroll_imei_input"),
          )

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            OutlinedTextField(
              value = uiState.form.recoveryAccount,
              onValueChange = onRecoveryAccountChange,
              label = { Text("Owner Google Account ID (FRP, Optional)") },
              placeholder = { Text("owner@gmail.com") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
              modifier = Modifier.fillMaxWidth().testTag("enroll_recovery_account_input"),
            )
          }

          Spacer(modifier = Modifier.height(4.dp))

          Button(
            onClick = onEnrollClick,
            enabled = !uiState.isEnrolling,
            modifier =
              Modifier.fillMaxWidth()
                .height(54.dp)
                .testTag("enroll_submit_button"),
            shape = MaterialTheme.shapes.medium,
          ) {
            if (uiState.isEnrolling) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text("Enrolling with Mother Web…")
            } else {
              Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text("Enroll & Activate Shield", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }

      DeviceOwnerPoliciesCard(
        policyAudit = uiState.policyAudit,
        onReapplyPolicies = onReapplyPolicies,
      )

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
