package com.example.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.backup.EncryptedBackupManager
import com.example.data.SettingsDataStore
import com.example.domain.model.AccountCategory
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.ClipboardClearDelay
import com.example.domain.model.OtpAccount
import com.example.domain.model.OtpAccountDraft
import com.example.domain.model.OtpCodeItem
import com.example.domain.model.SecuritySettings
import com.example.domain.model.ThemeMode
import com.example.domain.repository.VaultRepository
import com.example.security.BiometricAvailability
import com.example.security.BiometricPromptHelper
import com.example.security.ClipboardSecurityManager
import com.example.security.EncryptionManager
import com.example.security.HardwareSecurityLevel
import com.example.security.LockoutStateSeal
import com.example.security.PinManager
import com.example.security.RuntimeSecurityShield
import com.example.security.SecurityPostureReport
import com.example.security.ThreatDefensePolicy
import com.example.security.ThreatLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.crypto.SecretKey

data class VaultUiState(
  val isInitialized: Boolean = false,
  val isLocked: Boolean = false,
  val codeItems: List<OtpCodeItem> = emptyList(),
  val searchQuery: String = "",
  val selectedCategory: AccountCategory = AccountCategory.ALL,
  val isReorderMode: Boolean = false,
  val settings: SecuritySettings = SecuritySettings(),
  val biometricAvailability: BiometricAvailability = BiometricAvailability.UNAVAILABLE,
  val isHardwareKeystoreBacked: Boolean = true,
  val hardwareSecurityLevel: HardwareSecurityLevel = HardwareSecurityLevel.UNKNOWN,
  val securityPosture: SecurityPostureReport = SecurityPostureReport(),
  val pinFailedAttempts: Int = 0,
  val pinLockoutUntilMillis: Long = 0L,
  val pendingDeepLinkUri: String? = null,
) {
  val filteredItems: List<OtpCodeItem>
    get() {
      val q = searchQuery.trim().lowercase()
      return codeItems.filter { item ->
        val matchesCategory = selectedCategory == AccountCategory.ALL ||
          item.account.category == selectedCategory
        val matchesQuery = q.isEmpty() ||
          item.account.issuer.lowercase().contains(q) ||
          item.account.accountName.lowercase().contains(q)
        matchesCategory && matchesQuery
      }
    }

  val isBackupReminderDue: Boolean
    get() {
      if (codeItems.isEmpty()) return false
      if (settings.lastBackupTimestamp == 0L) return true
      val daysElapsed = (System.currentTimeMillis() - settings.lastBackupTimestamp) / (1000L * 60 * 60 * 24)
      return daysElapsed >= settings.backupReminderDays
    }
}

sealed interface UiMessage {
  data class Snackbar(val text: String, val isError: Boolean = false) : UiMessage
}

class MainViewModel(
  private val repository: VaultRepository,
  private val settingsStore: SettingsDataStore,
  private val biometricPromptHelper: BiometricPromptHelper,
  private val clipboardManager: ClipboardSecurityManager,
  private val encryptionManager: EncryptionManager? = null,
  private val runtimeSecurityShield: RuntimeSecurityShield? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    VaultUiState(
      biometricAvailability = biometricPromptHelper.checkAvailability(),
      isHardwareKeystoreBacked = repository.isHardwareKeystoreBacked(),
      hardwareSecurityLevel = encryptionManager?.hardwareSecurityLevel() ?: HardwareSecurityLevel.UNKNOWN,
    ),
  )
  val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

  private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
  val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

  private var backgroundedAtMillis: Long = 0L
  private var initialLockApplied: Boolean = false

  init {
    observeSettingsAndAccounts()
    startOtpTicker()
    refreshSecurityPosture(notifyUser = false)
  }

  private suspend fun getLockoutIntegrityKey(): SecretKey? {
    val manager = encryptionManager ?: return null
    return withContext(Dispatchers.Default) {
      runCatching {
        manager.deriveIntegritySubkey(PIN_LOCKOUT_HKDF_DOMAIN)
      }.getOrNull()
    }
  }

  private fun observeSettingsAndAccounts() {
    viewModelScope.launch {
      combine(
        settingsStore.settingsFlow,
        repository.accountsFlow,
      ) { settings, accounts ->
        Pair(settings, accounts)
      }.collectLatest { (settings, _) ->
        val shouldLockInitially = !initialLockApplied && settings.isVaultLockConfigured
        if (!initialLockApplied) {
          initialLockApplied = true
        }
        _uiState.update { state ->
          state.copy(
            isInitialized = true,
            settings = settings,
            isLocked = if (shouldLockInitially) true else (state.isLocked && settings.isVaultLockConfigured),
            biometricAvailability = biometricPromptHelper.checkAvailability(),
          )
        }
        refreshCodes()
      }
    }
  }

  private fun startOtpTicker() {
    viewModelScope.launch {
      while (isActive) {
        val state = _uiState.value
        if (!state.isLocked && state.codeItems.isNotEmpty()) {
          refreshCodes()
        }
        delay(300L)
      }
    }
  }

  private suspend fun refreshCodes() {
    val settings = _uiState.value.settings
    val items = repository.generateCodeItems(
      epochMillis = System.currentTimeMillis(),
      clockDriftSeconds = settings.clockDriftSeconds,
      includeNextCode = settings.showNextCode,
    )
    _uiState.update { it.copy(codeItems = items) }
  }

  fun refreshSecurityPosture(notifyUser: Boolean = true) {
    viewModelScope.launch {
      val integrityKey = getLockoutIntegrityKey()
      val persistedLockout = if (integrityKey != null) {
        settingsStore.readSignedPinLockout(integrityKey)
      } else {
        null
      }
      val tamperDetected = persistedLockout?.isTampered == true
      val posture = withContext(Dispatchers.Default) {
        runtimeSecurityShield?.evaluatePosture(integrityTamperDetected = tamperDetected)
          ?: SecurityPostureReport(
            hardwareSecurityLevel = encryptionManager?.hardwareSecurityLevel() ?: HardwareSecurityLevel.UNKNOWN,
            isIntegrityStateValid = !tamperDetected,
            evaluatedAtMillis = System.currentTimeMillis(),
          )
      }

      _uiState.update { state ->
        val enforceLock = posture.threatLevel == ThreatLevel.COMPROMISED &&
          state.settings.isVaultLockConfigured &&
          state.settings.threatDefensePolicy != ThreatDefensePolicy.MONITOR_AND_WARN
        state.copy(
          securityPosture = posture,
          hardwareSecurityLevel = posture.hardwareSecurityLevel,
          isHardwareKeystoreBacked = repository.isHardwareKeystoreBacked(),
          pinFailedAttempts = persistedLockout?.failedAttempts ?: state.pinFailedAttempts,
          pinLockoutUntilMillis = persistedLockout?.lockoutUntilMillis ?: state.pinLockoutUntilMillis,
          isLocked = if (enforceLock) true else state.isLocked,
        )
      }

      if (notifyUser) {
        val msg = when (posture.threatLevel) {
          ThreatLevel.SECURE -> "Runtime integrity check passed (${posture.hardwareSecurityLevel.label})"
          ThreatLevel.ELEVATED -> "Integrity scan complete: ${posture.findings.size} diagnostic notice(s)"
          ThreatLevel.COMPROMISED -> "Runtime Shield warning: ${posture.findings.firstOrNull()?.title ?: "Threat detected"}"
        }
        _messages.tryEmit(
          UiMessage.Snackbar(
            text = msg,
            isError = posture.threatLevel == ThreatLevel.COMPROMISED,
          ),
        )
      }
    }
  }

  fun onAppBackgrounded() {
    backgroundedAtMillis = System.currentTimeMillis()
  }

  fun onAppForegrounded() {
    refreshSecurityPosture(notifyUser = false)
    val settings = _uiState.value.settings
    if (!settings.isVaultLockConfigured) return
    if (backgroundedAtMillis <= 0L) return

    val timeout = settings.autoLockTimeout
    if (timeout == AutoLockTimeout.NEVER) return

    val elapsed = System.currentTimeMillis() - backgroundedAtMillis
    if (elapsed >= timeout.millis) {
      _uiState.update { it.copy(isLocked = true) }
    }
    backgroundedAtMillis = 0L
  }

  fun lockVaultNow() {
    if (_uiState.value.settings.isVaultLockConfigured) {
      _uiState.update { it.copy(isLocked = true) }
    }
  }

  fun unlockWithBiometricSuccess() {
    viewModelScope.launch {
      getLockoutIntegrityKey()?.let { key ->
        settingsStore.writeSignedPinLockout(key, failedAttempts = 0, lockoutUntilMillis = 0L)
      }
      _uiState.update { it.copy(isLocked = false, pinFailedAttempts = 0, pinLockoutUntilMillis = 0L) }
      refreshCodes()
    }
  }

  fun verifyPinAndUnlock(pin: String, onResult: (Boolean, String?) -> Unit) {
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val integrityKey = getLockoutIntegrityKey()
      val persisted = integrityKey?.let { settingsStore.readSignedPinLockout(it, now) }

      val currentAttempts = persisted?.failedAttempts ?: _uiState.value.pinFailedAttempts
      val currentLockoutUntil = persisted?.lockoutUntilMillis ?: _uiState.value.pinLockoutUntilMillis

      if (persisted?.isTampered == true) {
        _uiState.update {
          it.copy(
            pinFailedAttempts = currentAttempts,
            pinLockoutUntilMillis = currentLockoutUntil,
          )
        }
        val waitSec = ((currentLockoutUntil - now) / 1000L).coerceAtLeast(1L)
        onResult(false, "Security state tampered. Locked for ${waitSec}s.")
        return@launch
      }

      if (currentLockoutUntil > now) {
        val waitSec = ((currentLockoutUntil - now) / 1000L).coerceAtLeast(1L)
        _uiState.update {
          it.copy(
            pinFailedAttempts = currentAttempts,
            pinLockoutUntilMillis = currentLockoutUntil,
          )
        }
        onResult(false, "Too many attempts. Try again in ${waitSec}s.")
        return@launch
      }

      val credential = settingsStore.readPinCredential()
      if (credential == null) {
        _uiState.update { it.copy(isLocked = false) }
        onResult(true, null)
        return@launch
      }

      val verified = withContext(Dispatchers.Default) {
        PinManager.verify(pin, credential)
      }
      if (verified) {
        if (integrityKey != null) {
          settingsStore.writeSignedPinLockout(integrityKey, failedAttempts = 0, lockoutUntilMillis = 0L)
        }
        _uiState.update { it.copy(isLocked = false, pinFailedAttempts = 0, pinLockoutUntilMillis = 0L) }
        refreshCodes()
        onResult(true, null)
      } else {
        val attempts = currentAttempts + 1
        val lockoutDuration = LockoutStateSeal.nextLockoutDurationMillis(attempts)
        val lockoutUntil = if (lockoutDuration > 0L) now + lockoutDuration else 0L
        if (integrityKey != null) {
          settingsStore.writeSignedPinLockout(integrityKey, attempts, lockoutUntil)
        }
        _uiState.update { it.copy(pinFailedAttempts = attempts, pinLockoutUntilMillis = lockoutUntil) }
        val errorMsg = if (lockoutDuration > 0L) {
          "Too many failed attempts. Locked for ${lockoutDuration / 1000L} seconds."
        } else {
          "Incorrect PIN (${5 - attempts} attempts remaining)"
        }
        onResult(false, errorMsg)
      }
    }
  }

  fun setPendingDeepLinkUri(uri: String?) {
    _uiState.update { it.copy(pendingDeepLinkUri = uri) }
  }

  fun consumePendingDeepLinkUri(): String? {
    val current = _uiState.value.pendingDeepLinkUri
    if (current != null) {
      _uiState.update { it.copy(pendingDeepLinkUri = null) }
    }
    return current
  }

  fun onSearchQueryChanged(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  fun onCategorySelected(category: AccountCategory) {
    _uiState.update { it.copy(selectedCategory = category) }
  }

  fun toggleReorderMode() {
    _uiState.update { it.copy(isReorderMode = !it.isReorderMode) }
  }

  fun moveAccount(accountId: String, direction: Int) {
    viewModelScope.launch {
      val currentList = _uiState.value.codeItems.map { it.account.id }.toMutableList()
      val index = currentList.indexOf(accountId)
      val targetIndex = index + direction
      if (index < 0 || targetIndex !in currentList.indices) return@launch
      val moved = currentList.removeAt(index)
      currentList.add(targetIndex, moved)
      repository.reorderAccounts(currentList)
      refreshCodes()
    }
  }

  fun copyCode(item: OtpCodeItem) {
    val delaySeconds = _uiState.value.settings.clipboardClearDelay.seconds
    clipboardManager.copyOtpCode(
      code = item.rawCode,
      clearAfterSeconds = delaySeconds,
      onCleared = {
        _messages.tryEmit(UiMessage.Snackbar("Clipboard cleared automatically"))
      },
    )
    val suffix = if (delaySeconds > 0) " (clears in ${delaySeconds}s)" else ""
    _messages.tryEmit(UiMessage.Snackbar("Copied ${item.account.issuer} code$suffix"))
  }

  fun incrementHotp(accountId: String) {
    viewModelScope.launch {
      repository.incrementHotpCounter(accountId)
      refreshCodes()
      _messages.tryEmit(UiMessage.Snackbar("Generated next HOTP code"))
    }
  }

  fun addAccount(draft: OtpAccountDraft, onSuccess: (OtpAccount) -> Unit, onError: (String) -> Unit) {
    viewModelScope.launch {
      runCatching {
        repository.addAccount(draft)
      }.onSuccess { account ->
        refreshCodes()
        _messages.tryEmit(UiMessage.Snackbar("Added ${account.issuer} to encrypted vault"))
        onSuccess(account)
      }.onFailure { err ->
        onError(err.message ?: "Unable to save account")
      }
    }
  }

  fun updateAccount(
    id: String,
    issuer: String,
    accountName: String,
    category: AccountCategory,
    iconKey: String,
    onDone: () -> Unit,
  ) {
    viewModelScope.launch {
      repository.updateAccountMetadata(id, issuer, accountName, category, iconKey)
      refreshCodes()
      _messages.tryEmit(UiMessage.Snackbar("Account updated"))
      onDone()
    }
  }

  fun deleteAccount(id: String, onDone: () -> Unit = {}) {
    viewModelScope.launch {
      repository.deleteAccount(id)
      refreshCodes()
      _messages.tryEmit(UiMessage.Snackbar("Account deleted permanently"))
      onDone()
    }
  }

  suspend fun buildExportUri(accountId: String): String? {
    return repository.buildExportUri(accountId)
  }

  fun setBiometricEnabled(enabled: Boolean) {
    viewModelScope.launch {
      if (enabled && biometricPromptHelper.checkAvailability() != BiometricAvailability.AVAILABLE) {
        _messages.tryEmit(
          UiMessage.Snackbar(
            "Enroll fingerprint or face unlock in Android Settings first",
            isError = true,
          ),
        )
        return@launch
      }
      settingsStore.setBiometricEnabled(enabled)
      _messages.tryEmit(
        UiMessage.Snackbar(if (enabled) "Biometric unlock enabled" else "Biometric unlock disabled"),
      )
    }
  }

  fun savePin(pin: String, onDone: () -> Unit, onError: (String) -> Unit) {
    if (!PinManager.isValidPinFormat(pin)) {
      onError("PIN must be 4 to 8 digits")
      return
    }
    viewModelScope.launch {
      val credential = withContext(Dispatchers.Default) { PinManager.createCredential(pin) }
      settingsStore.savePinCredential(credential)
      _messages.tryEmit(UiMessage.Snackbar("Vault PIN enabled"))
      onDone()
    }
  }

  fun disablePin() {
    viewModelScope.launch {
      settingsStore.clearPinCredential()
      _messages.tryEmit(UiMessage.Snackbar("Vault PIN removed"))
    }
  }

  fun setAutoLockTimeout(timeout: AutoLockTimeout) {
    viewModelScope.launch { settingsStore.setAutoLockTimeout(timeout) }
  }

  fun setScreenshotProtection(enabled: Boolean) {
    viewModelScope.launch {
      settingsStore.setScreenshotProtection(enabled)
      _messages.tryEmit(
        UiMessage.Snackbar(
          if (enabled) "Screenshot protection enabled (FLAG_SECURE)"
          else "Screenshot protection disabled",
        ),
      )
    }
  }

  fun setClipboardClearDelay(delay: ClipboardClearDelay) {
    viewModelScope.launch { settingsStore.setClipboardClearDelay(delay) }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { settingsStore.setThemeMode(mode) }
  }

  fun setShowNextCode(show: Boolean) {
    viewModelScope.launch { settingsStore.setShowNextCode(show) }
  }

  fun setClockDriftSeconds(offsetSeconds: Long) {
    viewModelScope.launch {
      settingsStore.setClockDriftSeconds(offsetSeconds)
      refreshCodes()
    }
  }

  fun setThreatDefensePolicy(policy: ThreatDefensePolicy) {
    viewModelScope.launch {
      settingsStore.setThreatDefensePolicy(policy)
      _messages.tryEmit(UiMessage.Snackbar("Runtime shield policy: ${policy.label}"))
      refreshSecurityPosture(notifyUser = false)
    }
  }

  suspend fun createEncryptedBackupPayload(password: String): Result<String> {
    return runCatching {
      val records = repository.exportRecordsForBackup()
      withContext(Dispatchers.Default) {
        EncryptedBackupManager.createEncryptedBackup(records, password)
      }
    }
  }

  fun markBackupCompleted() {
    viewModelScope.launch {
      settingsStore.recordBackupCompleted(System.currentTimeMillis())
      _messages.tryEmit(UiMessage.Snackbar("Encrypted backup saved securely"))
    }
  }

  fun restoreEncryptedBackup(
    rawJson: String,
    password: String,
    replaceExisting: Boolean,
    onResult: (Result<Int>) -> Unit,
  ) {
    viewModelScope.launch {
      val decrypted = withContext(Dispatchers.Default) {
        EncryptedBackupManager.decryptBackup(rawJson, password)
      }
      decrypted.fold(
        onSuccess = { payload ->
          val count = repository.importRecordsFromBackup(payload.accounts, replaceExisting)
          refreshCodes()
          val msg = if (count == 0) {
            "Backup verified — all accounts already exist in vault"
          } else {
            "Restored $count encrypted account${if (count == 1) "" else "s"}"
          }
          _messages.tryEmit(UiMessage.Snackbar(msg))
          onResult(Result.success(count))
        },
        onFailure = { error ->
          _messages.tryEmit(UiMessage.Snackbar(error.message ?: "Restore failed", isError = true))
          onResult(Result.failure(error))
        },
      )
    }
  }

  class Factory(
    private val repository: VaultRepository,
    private val settingsStore: SettingsDataStore,
    private val biometricPromptHelper: BiometricPromptHelper,
    private val clipboardManager: ClipboardSecurityManager,
    private val encryptionManager: EncryptionManager? = null,
    private val runtimeSecurityShield: RuntimeSecurityShield? = null,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return MainViewModel(
        repository = repository,
        settingsStore = settingsStore,
        biometricPromptHelper = biometricPromptHelper,
        clipboardManager = clipboardManager,
        encryptionManager = encryptionManager,
        runtimeSecurityShield = runtimeSecurityShield,
      ) as T
    }
  }

  companion object {
    private const val PIN_LOCKOUT_HKDF_DOMAIN = "kaizen:vault:pin-lockout:v1"
  }
}
