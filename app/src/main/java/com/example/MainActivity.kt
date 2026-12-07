package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.CheckInOrchestrator
import com.example.ui.AegisViewModel
import com.example.ui.DashboardScreen
import com.example.ui.EnrollmentScreen
import com.example.ui.StatusBadge
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

  private val viewModel: AegisViewModel by viewModels()

  @OptIn(ExperimentalMaterial3Api::class)
  @SuppressLint("BatteryLife")
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    setContent {
      MyApplicationTheme(darkTheme = true) {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val context = LocalContext.current

        LaunchedEffect(uiState.snapshot.isLocked) {
          if (uiState.snapshot.isLocked) {
            CheckInOrchestrator.launchLockOverlay(context, uiState.snapshot.lockMessage)
          }
        }

        val fineLocationLauncher =
          rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
          ) {
            viewModel.refreshSystemAudit()
          }

        val singlePermissionLauncher =
          rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
          ) {
            viewModel.refreshSystemAudit()
          }

        val settingsLauncher =
          rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
          ) {
            viewModel.refreshSystemAudit()
          }

        val requestFineLocation = {
          fineLocationLauncher.launch(
            arrayOf(
              Manifest.permission.ACCESS_FINE_LOCATION,
              Manifest.permission.ACCESS_COARSE_LOCATION,
            )
          )
        }

        val requestBackgroundLocation = {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (!uiState.permissions.fineLocation) {
              requestFineLocation()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
              // Android 11+ directs users to App Location Settings for "Allow all the time"
              val intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                  data = Uri.fromParts("package", context.packageName, null)
                }
              settingsLauncher.launch(intent)
            } else {
              singlePermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
          }
        }

        val requestPhoneState = {
          singlePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
        }

        val requestNotifications = {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            singlePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }

        val requestBatteryOptimization = {
          val intent =
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
              data = Uri.parse("package:${context.packageName}")
            }
          settingsLauncher.launch(intent)
        }

        Scaffold(
          modifier = Modifier.fillMaxSize(),
          contentWindowInsets = WindowInsets.safeDrawing,
          containerColor = MaterialTheme.colorScheme.background,
          topBar = {
            TopAppBar(
              title = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                  )
                  Text(
                    text = "AegisGuard Agent",
                    style = MaterialTheme.typography.titleMedium,
                  )
                }
              },
              actions = {
                StatusBadge(
                  label = if (uiState.snapshot.isEnrolled) "ONLINE" else "SETUP",
                  isPositive = uiState.snapshot.isEnrolled,
                )
              },
              colors =
                TopAppBarDefaults.topAppBarColors(
                  containerColor = MaterialTheme.colorScheme.background,
                  titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
          },
        ) { innerPadding ->
          Column(
            modifier =
              Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
          ) {
            AnimatedVisibility(visible = !uiState.bannerMessage.isNullOrBlank()) {
              val isErr = uiState.bannerIsError
              Surface(
                color =
                  if (isErr) MaterialTheme.colorScheme.errorContainer
                  else MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .border(
                      1.dp,
                      if (isErr) MaterialTheme.colorScheme.error
                      else MaterialTheme.colorScheme.secondary,
                      MaterialTheme.shapes.small,
                    ),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = uiState.bannerMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                      if (isErr) MaterialTheme.colorScheme.onErrorContainer
                      else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(onClick = viewModel::clearBanner) {
                    Icon(
                      imageVector = Icons.Filled.Close,
                      contentDescription = "Dismiss banner",
                      tint =
                        if (isErr) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                  }
                }
              }
            }

            if (uiState.snapshot.isEnrolled) {
              DashboardScreen(
                uiState = uiState,
                onCheckInNow = viewModel::triggerImmediateCheckIn,
                onRestartService = viewModel::restartTrackingService,
                onRequestFineLocation = requestFineLocation,
                onRequestBackgroundLocation = requestBackgroundLocation,
                onRequestPhoneState = requestPhoneState,
                onRequestNotifications = requestNotifications,
                onRequestBatteryOptimization = requestBatteryOptimization,
                onReapplyPolicies = viewModel::reapplyPolicies,
                modifier = Modifier.weight(1f),
              )
            } else {
              EnrollmentScreen(
                uiState = uiState,
                onDeviceNameChange = viewModel::updateDeviceName,
                onOwnerNameChange = viewModel::updateOwnerName,
                onRecoveryPhoneChange = viewModel::updateRecoveryPhone,
                onUnlockPinChange = viewModel::updateUnlockPin,
                onImeiChange = viewModel::updateImei,
                onRecoveryAccountChange = viewModel::updateRecoveryAccount,
                onEnrollClick = viewModel::enrollDevice,
                onRequestFineLocation = requestFineLocation,
                onRequestBackgroundLocation = requestBackgroundLocation,
                onRequestPhoneState = requestPhoneState,
                onRequestNotifications = requestNotifications,
                onRequestBatteryOptimization = requestBatteryOptimization,
                onReapplyPolicies = viewModel::reapplyPolicies,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.refreshSystemAudit()
  }
}
