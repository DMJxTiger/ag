package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.policy.PolicyAuditStatus

@Composable
fun PermissionsChecklistCard(
  permissions: PermissionAuditState,
  onRequestFineLocation: () -> Unit,
  onRequestBackgroundLocation: () -> Unit,
  onRequestPhoneState: () -> Unit,
  onRequestNotifications: () -> Unit,
  onRequestBatteryOptimization: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.large,
    modifier =
      modifier
        .fillMaxWidth()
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
          text = "Permissions & Power",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        StatusBadge(
          label = if (permissions.allCriticalGranted) "READY" else "ACTION NEEDED",
          isPositive = permissions.allCriticalGranted,
        )
      }

      PermissionRow(
        icon = Icons.Filled.LocationOn,
        title = "Precise Location",
        subtitle = "ACCESS_FINE_LOCATION for GPS fix",
        granted = permissions.fineLocation,
        testTag = "perm_fine_location_button",
        onRequest = onRequestFineLocation,
      )

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        PermissionRow(
          icon = Icons.Filled.LocationOn,
          title = "Background Location",
          subtitle =
            if (permissions.fineLocation) "ACCESS_BACKGROUND_LOCATION (Allow all the time)"
            else "Grant Precise Location first",
          granted = permissions.backgroundLocation,
          testTag = "perm_background_location_button",
          onRequest = onRequestBackgroundLocation,
        )
      }

      PermissionRow(
        icon = Icons.Filled.PhoneAndroid,
        title = "SIM & Network Telemetry",
        subtitle = "READ_PHONE_STATE for carrier & 5G/LTE type",
        granted = permissions.phoneState,
        testTag = "perm_phone_state_button",
        onRequest = onRequestPhoneState,
      )

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        PermissionRow(
          icon = Icons.Filled.Notifications,
          title = "Persistent & Lock Alerts",
          subtitle = "POST_NOTIFICATIONS for foreground & lock screen",
          granted = permissions.postNotifications,
          testTag = "perm_notifications_button",
          onRequest = onRequestNotifications,
        )
      }

      PermissionRow(
        icon = Icons.Filled.BatteryChargingFull,
        title = "Unrestricted Battery",
        subtitle = "Ignore battery optimizations for 30s check-ins",
        granted = permissions.ignoringBatteryOptimizations,
        testTag = "perm_battery_opt_button",
        onRequest = onRequestBatteryOptimization,
      )
    }
  }
}

@Composable
private fun PermissionRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  granted: Boolean,
  testTag: String,
  onRequest: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
      modifier = Modifier.size(20.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (granted) {
      Icon(
        imageVector = Icons.Filled.CheckCircle,
        contentDescription = "$title granted",
        tint = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.size(22.dp),
      )
    } else {
      TextButton(
        onClick = onRequest,
        modifier = Modifier.testTag(testTag),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
      ) {
        Text("Grant")
      }
    }
  }
}

@Composable
fun DeviceOwnerPoliciesCard(
  policyAudit: PolicyAuditStatus,
  onReapplyPolicies: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val adbCommand = "adb shell dpm set-device-owner com.aegisguard.agent/.AegisDeviceAdminReceiver"

  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.large,
    modifier =
      modifier
        .fillMaxWidth()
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
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.AdminPanelSettings,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "Device Owner Hardening",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        StatusBadge(
          label = if (policyAudit.isDeviceOwner) "DEVICE OWNER" else "STANDARD",
          isPositive = policyAudit.isDeviceOwner,
        )
      }

      if (!policyAudit.isDeviceOwner) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "Provision Device Owner via QR or ADB:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = adbCommand,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(
              onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("ADB Device Owner Command", adbCommand))
                Toast.makeText(context, "ADB command copied", Toast.LENGTH_SHORT).show()
              },
              modifier = Modifier.testTag("copy_adb_command_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "Copy ADB command",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PolicyAuditItem("Uninstall Blocked", policyAudit.uninstallBlocked)
        PolicyAuditItem("Disallow Factory Reset", policyAudit.disallowFactoryReset)
        PolicyAuditItem("Disallow Safe Boot", policyAudit.disallowSafeBoot)
        PolicyAuditItem("Disallow USB Debugging", policyAudit.disallowDebugging)
        PolicyAuditItem("Disallow USB File Transfer", policyAudit.disallowUsbTransfer)
        PolicyAuditItem("Disallow Unknown Sources", policyAudit.disallowUnknownSources)
        PolicyAuditItem("Disallow Add User", policyAudit.disallowAddUser)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          PolicyAuditItem(
            label =
              if (policyAudit.frpAccounts.isNotEmpty())
                "FRP Locked (${policyAudit.frpAccounts.first()})"
              else "Factory Reset Protection (API 30+)",
            enforced = policyAudit.frpPolicyConfigured,
          )
        }
      }

      OutlinedButton(
        onClick = onReapplyPolicies,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reapply_policies_button"),
        shape = MaterialTheme.shapes.medium,
      ) {
        Icon(
          imageVector = Icons.Filled.Refresh,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Enforce & Audit Policies", style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun PolicyAuditItem(label: String, enforced: Boolean) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.size(8.dp)
            .clip(CircleShape)
            .background(
              if (enforced) MaterialTheme.colorScheme.secondary
              else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            )
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
    Text(
      text = if (enforced) "ENFORCED" else "INACTIVE",
      style = MaterialTheme.typography.labelSmall,
      color =
        if (enforced) MaterialTheme.colorScheme.secondary
        else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
fun StatusBadge(
  label: String,
  isPositive: Boolean,
  isDanger: Boolean = false,
) {
  val containerColor =
    when {
      isDanger -> MaterialTheme.colorScheme.errorContainer
      isPositive -> MaterialTheme.colorScheme.secondaryContainer
      else -> MaterialTheme.colorScheme.tertiaryContainer
    }
  val contentColor =
    when {
      isDanger -> MaterialTheme.colorScheme.onErrorContainer
      isPositive -> MaterialTheme.colorScheme.onSecondaryContainer
      else -> MaterialTheme.colorScheme.onTertiaryContainer
    }
  val icon =
    when {
      isDanger -> Icons.Filled.Warning
      isPositive -> Icons.Filled.Security
      else -> Icons.Filled.Warning
    }

  Surface(
    color = containerColor,
    shape = RoundedCornerShape(50),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
