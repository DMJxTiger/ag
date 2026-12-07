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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@Composable
fun DashboardScreen(
  uiState: AegisUiState,
  onCheckInNow: () -> Unit,
  onRestartService: () -> Unit,
  onRequestFineLocation: () -> Unit,
  onRequestBackgroundLocation: () -> Unit,
  onRequestPhoneState: () -> Unit,
  onRequestNotifications: () -> Unit,
  onRequestBatteryOptimization: () -> Unit,
  onReapplyPolicies: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snap = uiState.snapshot
  val lastSyncText =
    if (snap.lastCheckInEpochMs > 0L) {
      DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(snap.lastCheckInEpochMs))
    } else {
      "Pending first check-in"
    }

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
      // Hero Status Card
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(
              Brush.linearGradient(
                colors =
                  listOf(
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    MaterialTheme.colorScheme.surface,
                  )
              )
            )
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .padding(20.dp)
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f))
                    .border(1.dp, MaterialTheme.colorScheme.secondary, CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.Radar,
                  contentDescription = "Tracking Active",
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(24.dp),
                )
              }
              Column {
                Text(
                  text = snap.deviceName ?: Build.MODEL,
                  style = MaterialTheme.typography.headlineSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Owner: ${snap.ownerName ?: "Registered"}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            StatusBadge(
              label = if (snap.isLocked) "LOCKED" else "ARMED",
              isPositive = !snap.isLocked,
              isDanger = snap.isLocked,
            )
          }

          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "ENROLLED DEVICE ID (DIRECT BOOT STORAGE)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = snap.deviceId.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("enrolled_device_id_text"),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = onCheckInNow,
              enabled = !uiState.isCheckingIn,
              modifier = Modifier.weight(1f).height(48.dp).testTag("checkin_now_button"),
              shape = MaterialTheme.shapes.medium,
            ) {
              if (uiState.isCheckingIn) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              } else {
                Icon(
                  imageVector = Icons.Filled.Sync,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text("Check In Now")
            }

            OutlinedButton(
              onClick = onRestartService,
              modifier = Modifier.height(48.dp).testTag("restart_service_button"),
              shape = MaterialTheme.shapes.medium,
            ) {
              Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Restart foreground service",
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Keepalive")
            }
          }
        }
      }

      // Live Telemetry Grid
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
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Telemetry Snapshot",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "#${snap.checkInCount} • $lastSyncText",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          TelemetryRow(
            icon = Icons.Filled.GpsFixed,
            label = "GPS Fix",
            value =
              if (snap.lastLat != 0.0 || snap.lastLng != 0.0)
                "%.5f, %.5f (±%dm)".format(snap.lastLat, snap.lastLng, snap.lastAccuracyMeters)
              else "Awaiting location fix",
          )

          TelemetryRow(
            icon = Icons.Filled.CellTower,
            label = "Network & SIM",
            value = "${snap.lastNetworkType} • ${snap.lastSimCarrier}",
          )

          TelemetryRow(
            icon = Icons.Filled.BatteryStd,
            label = "Power",
            value =
              "${snap.lastBatteryLevel}%${if (snap.lastIsCharging) " (Charging)" else ""}",
          )

          if (!snap.lastError.isNullOrBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
              shape = MaterialTheme.shapes.small,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "Last Sync Note: ${snap.lastError}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(10.dp),
              )
            }
          }
        }
      }

      // Lock Directive Status
      Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Mother Web Lock Directive",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Text(
            text = "Status: ${snap.lockStatus.uppercase()} • Siren: ${if (snap.sirenActive) "ACTIVE" else "IDLE"}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Recovery Phone: ${snap.lockRecoveryPhone.ifBlank { snap.recoveryPhone.orEmpty() }}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      DeviceOwnerPoliciesCard(
        policyAudit = uiState.policyAudit,
        onReapplyPolicies = onReapplyPolicies,
      )

      PermissionsChecklistCard(
        permissions = uiState.permissions,
        onRequestFineLocation = onRequestFineLocation,
        onRequestBackgroundLocation = onRequestBackgroundLocation,
        onRequestPhoneState = onRequestPhoneState,
        onRequestNotifications = onRequestNotifications,
        onRequestBatteryOptimization = onRequestBatteryOptimization,
      )

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun TelemetryRow(
  icon: ImageVector,
  label: String,
  value: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(0.36f),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(0.64f),
    )
  }
}
