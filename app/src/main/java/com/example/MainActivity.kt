package com.example

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.navigation.KaizenRoute
import com.example.presentation.MainViewModel
import com.example.presentation.UiMessage
import com.example.presentation.screens.AddAccountSheet
import com.example.presentation.screens.BackupCenterScreen
import com.example.presentation.screens.EditAccountScreen
import com.example.presentation.screens.LockScreen
import com.example.presentation.screens.ManualEntryScreen
import com.example.presentation.screens.PrivacyDashboardScreen
import com.example.presentation.screens.QrScannerScreen
import com.example.presentation.screens.SecurityCenterScreen
import com.example.presentation.screens.VaultScreen
import com.example.scanner.QrCodeGenerator
import com.example.security.BiometricPromptConfig
import com.example.security.BiometricPromptResult
import com.example.security.BiometricPromptSession
import com.example.ui.theme.KaizenAuthenticatorTheme
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

  private var activeBiometricSession: BiometricPromptSession? = null

  private val viewModel: MainViewModel by viewModels {
    val container = (application as KaizenApplication).container
    MainViewModel.Factory(
      repository = container.vaultRepository,
      settingsStore = container.settingsDataStore,
      biometricPromptHelper = container.biometricPromptHelper,
      clipboardManager = container.clipboardSecurityManager,
      encryptionManager = container.encryptionManager,
      runtimeSecurityShield = container.runtimeSecurityShield,
    )
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handleOtpAuthIntent(intent)

    val container = (application as KaizenApplication).container

    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()

      LaunchedEffect(uiState.settings.screenshotProtectionEnabled) {
        if (uiState.settings.screenshotProtectionEnabled) {
          window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
      }

      KaizenAuthenticatorTheme(themeMode = uiState.settings.themeMode) {
        if (uiState.isLocked) {
          var biometricStatusMessage by remember { mutableStateOf<String?>(null) }
          val securityWarning = if (uiState.securityPosture.threatLevel == com.example.security.ThreatLevel.COMPROMISED) {
            "Runtime Shield: ${uiState.securityPosture.findings.firstOrNull()?.title ?: "Active tamper threat detected"}"
          } else {
            null
          }
          LockScreen(
            biometricEnabled = uiState.settings.biometricEnabled,
            pinEnabled = uiState.settings.pinEnabled,
            biometricErrorMessage = biometricStatusMessage,
            securityWarningMessage = securityWarning,
            onTriggerBiometric = {
              biometricStatusMessage = null
              activeBiometricSession?.cancel()
              activeBiometricSession = container.biometricPromptHelper.authenticate(
                activity = this@MainActivity,
                config = BiometricPromptConfig(
                  title = getString(R.string.biometric_prompt_title),
                  subtitle = getString(R.string.biometric_prompt_subtitle),
                  negativeButtonText = if (uiState.settings.pinEnabled) {
                    getString(R.string.biometric_prompt_negative)
                  } else {
                    getString(R.string.action_cancel)
                  },
                  allowDeviceCredentialFallback = !uiState.settings.pinEnabled,
                ),
              ) { result ->
                when (result) {
                  is BiometricPromptResult.Succeeded -> {
                    activeBiometricSession = null
                    biometricStatusMessage = null
                    viewModel.unlockWithBiometricSuccess()
                  }
                  is BiometricPromptResult.Lockout -> {
                    activeBiometricSession = null
                    biometricStatusMessage = result.message
                  }
                  is BiometricPromptResult.Error -> {
                    activeBiometricSession = null
                    biometricStatusMessage = result.message
                  }
                  is BiometricPromptResult.Cancelled -> {
                    activeBiometricSession = null
                  }
                  BiometricPromptResult.FailedAttempt -> Unit
                }
              }
            },
            onVerifyPin = { pin, callback ->
              viewModel.verifyPinAndUnlock(pin, callback)
            },
          )
        } else {
          KaizenAppShell(viewModel = viewModel)
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleOtpAuthIntent(intent)
  }

  override fun onStop() {
    super.onStop()
    activeBiometricSession?.cancel()
    activeBiometricSession = null
    viewModel.onAppBackgrounded()
  }

  override fun onStart() {
    super.onStart()
    viewModel.onAppForegrounded()
  }

  private fun handleOtpAuthIntent(intent: Intent?) {
    val data = intent?.dataString
    if (!data.isNullOrBlank() && data.startsWith("otpauth://", ignoreCase = true)) {
      viewModel.setPendingDeepLinkUri(data)
    }
  }
}

private data class TopLevelDestination(
  val route: KaizenRoute,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val TopLevelDestinations = listOf(
  TopLevelDestination(
    route = KaizenRoute.Vault,
    label = "Vault",
    selectedIcon = Icons.Rounded.Shield,
    unselectedIcon = Icons.Outlined.Shield,
    testTag = "nav_tab_vault",
  ),
  TopLevelDestination(
    route = KaizenRoute.SecurityCenter,
    label = "Security",
    selectedIcon = Icons.Rounded.Security,
    unselectedIcon = Icons.Outlined.Security,
    testTag = "nav_tab_security",
  ),
  TopLevelDestination(
    route = KaizenRoute.BackupCenter,
    label = "Backup",
    selectedIcon = Icons.Rounded.CloudSync,
    unselectedIcon = Icons.Outlined.CloudSync,
    testTag = "nav_tab_backup",
  ),
)

@Composable
private fun KaizenAppShell(viewModel: MainViewModel) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val context = LocalContext.current

  var showAddSheet by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.messages.collect { message ->
      when (message) {
        is UiMessage.Snackbar -> {
          snackbarHostState.showSnackbar(message.text)
        }
      }
    }
  }

  LaunchedEffect(uiState.pendingDeepLinkUri) {
    val pending = viewModel.consumePendingDeepLinkUri()
    if (!pending.isNullOrBlank()) {
      navController.navigate(KaizenRoute.ManualEntry(prefilledUri = pending))
    }
  }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      runCatching {
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val source = ImageDecoder.createSource(context.contentResolver, uri)
          ImageDecoder.decodeBitmap(source).copy(Bitmap.Config.ARGB_8888, false)
        } else {
          @Suppress("DEPRECATION")
          MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
        QrCodeGenerator.decodeQrFromBitmap(bitmap)
          ?: throw IllegalArgumentException("No QR code detected in the selected image")
      }.onSuccess { decoded ->
        navController.navigate(KaizenRoute.ManualEntry(prefilledUri = decoded))
      }.onFailure { err ->
        scope.launch {
          snackbarHostState.showSnackbar(err.message ?: "Failed to read QR code image")
        }
      }
    }
  }

  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination
  val showPrimaryNavigation = currentDestination?.let { dest ->
    dest.hasRoute<KaizenRoute.Vault>() ||
      dest.hasRoute<KaizenRoute.SecurityCenter>() ||
      dest.hasRoute<KaizenRoute.BackupCenter>()
  } ?: true

  fun navigateTopLevel(route: KaizenRoute) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHostState) },
      containerColor = MaterialTheme.colorScheme.background,
      bottomBar = {
        if (showPrimaryNavigation && !useNavigationRail) {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          ) {
            TopLevelDestinations.forEach { dest ->
              val selected = currentDestination?.hasRoute(dest.route::class) == true
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTopLevel(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                  )
                },
                label = { Text(dest.label) },
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (showPrimaryNavigation && useNavigationRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          ) {
            TopLevelDestinations.forEach { dest ->
              val selected = currentDestination?.hasRoute(dest.route::class) == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTopLevel(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                  )
                },
                label = { Text(dest.label) },
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = KaizenRoute.Vault,
          modifier = Modifier.weight(1f),
        ) {
          composable<KaizenRoute.Vault> {
            VaultScreen(
              uiState = uiState,
              onSearchQueryChanged = viewModel::onSearchQueryChanged,
              onCategorySelected = viewModel::onCategorySelected,
              onToggleReorderMode = viewModel::toggleReorderMode,
              onMoveAccount = viewModel::moveAccount,
              onCopyCode = viewModel::copyCode,
              onHotpIncrement = viewModel::incrementHotp,
              onLockNow = viewModel::lockVaultNow,
              onOpenAddSheet = { showAddSheet = true },
              onNavigateScanQr = { navController.navigate(KaizenRoute.QrScanner) },
              onNavigateManualEntry = { navController.navigate(KaizenRoute.ManualEntry()) },
              onNavigateEditAccount = { id -> navController.navigate(KaizenRoute.EditAccount(id)) },
              onNavigateBackupCenter = { navigateTopLevel(KaizenRoute.BackupCenter) },
              onNavigateSecurityCenter = { navigateTopLevel(KaizenRoute.SecurityCenter) },
              onDeleteAccount = { id -> viewModel.deleteAccount(id) },
              onRequestExportUri = { id -> viewModel.buildExportUri(id) },
            )
          }

          composable<KaizenRoute.QrScanner> {
            QrScannerScreen(
              onBack = { navController.popBackStack() },
              onEnterManually = {
                navController.popBackStack()
                navController.navigate(KaizenRoute.ManualEntry())
              },
              onSaveAccount = { draft, onSuccess, onError ->
                viewModel.addAccount(draft, { onSuccess() }, onError)
              },
            )
          }

          composable<KaizenRoute.ManualEntry> { entry ->
            val route = entry.toRoute<KaizenRoute.ManualEntry>()
            ManualEntryScreen(
              prefilledUri = route.prefilledUri,
              onBack = { navController.popBackStack() },
              onSaveAccount = { draft, onSuccess, onError ->
                viewModel.addAccount(draft, { onSuccess() }, onError)
              },
            )
          }

          composable<KaizenRoute.EditAccount> { entry ->
            val route = entry.toRoute<KaizenRoute.EditAccount>()
            val account = uiState.codeItems.firstOrNull { it.account.id == route.accountId }?.account
            EditAccountScreen(
              account = account,
              onBack = { navController.popBackStack() },
              onSave = { issuer, accountName, category, iconKey ->
                viewModel.updateAccount(route.accountId, issuer, accountName, category, iconKey) {
                  navController.popBackStack()
                }
              },
              onDelete = {
                viewModel.deleteAccount(route.accountId) {
                  navController.popBackStack()
                }
              },
            )
          }

          composable<KaizenRoute.SecurityCenter> {
            SecurityCenterScreen(
              settings = uiState.settings,
              biometricAvailability = uiState.biometricAvailability,
              isHardwareKeystoreBacked = uiState.isHardwareKeystoreBacked,
              hardwareSecurityLevel = uiState.hardwareSecurityLevel,
              securityPosture = uiState.securityPosture,
              onToggleBiometric = viewModel::setBiometricEnabled,
              onSavePin = viewModel::savePin,
              onDisablePin = viewModel::disablePin,
              onSelectAutoLock = viewModel::setAutoLockTimeout,
              onToggleScreenshotProtection = viewModel::setScreenshotProtection,
              onSelectClipboardDelay = viewModel::setClipboardClearDelay,
              onToggleShowNextCode = viewModel::setShowNextCode,
              onChangeClockDrift = viewModel::setClockDriftSeconds,
              onSelectTheme = viewModel::setThemeMode,
              onSelectThreatDefensePolicy = viewModel::setThreatDefensePolicy,
              onRunIntegrityScan = { viewModel.refreshSecurityPosture(notifyUser = true) },
              onOpenPrivacyDashboard = { navController.navigate(KaizenRoute.PrivacyDashboard) },
            )
          }

          composable<KaizenRoute.BackupCenter> {
            BackupCenterScreen(
              accountCount = uiState.codeItems.size,
              lastBackupTimestamp = uiState.settings.lastBackupTimestamp,
              onCreateEncryptedBackup = { password ->
                viewModel.createEncryptedBackupPayload(password)
              },
              onMarkBackupCompleted = viewModel::markBackupCompleted,
              onRestoreBackup = viewModel::restoreEncryptedBackup,
              onShowMessage = { msg, _ ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
              },
            )
          }

          composable<KaizenRoute.PrivacyDashboard> {
            PrivacyDashboardScreen(
              uiState = uiState,
              onBack = { navController.popBackStack() },
            )
          }
        }
      }
    }
  }

  if (showAddSheet) {
    AddAccountSheet(
      onDismiss = { showAddSheet = false },
      onScanQr = { navController.navigate(KaizenRoute.QrScanner) },
      onImportQrImage = {
        photoPickerLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
      },
      onEnterManually = { navController.navigate(KaizenRoute.ManualEntry()) },
    )
  }
}
