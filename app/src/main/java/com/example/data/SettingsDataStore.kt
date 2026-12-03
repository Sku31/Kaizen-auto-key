package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.ClipboardClearDelay
import com.example.domain.model.SecuritySettings
import com.example.domain.model.ThemeMode
import com.example.security.LockoutStateSeal
import com.example.security.PinCredential
import com.example.security.ThreatDefensePolicy
import com.example.security.WrappedKeyStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.crypto.SecretKey

private val Context.kaizenSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "kaizen_security_settings",
)

data class PersistedLockoutState(
  val failedAttempts: Int = 0,
  val lockoutUntilMillis: Long = 0L,
  val isTampered: Boolean = false,
)

/**
 * Local DataStore for non-secret security preferences, salted PBKDF2 PIN hash,
 * HMAC-SHA256-sealed lockout counters, and Android Keystore-wrapped DEK bytes.
 * Never stores plaintext secrets or PINs.
 */
class SettingsDataStore(
  private val dataStore: DataStore<Preferences>,
) : WrappedKeyStorage {

  constructor(context: Context) : this(context.kaizenSettingsDataStore)

  val settingsFlow: Flow<SecuritySettings> = dataStore.data.map { prefs ->
    SecuritySettings(
      biometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] ?: false,
      pinEnabled = prefs[KEY_PIN_ENABLED] ?: false,
      autoLockTimeout = prefs[KEY_AUTO_LOCK_TIMEOUT]
        ?.let { name -> AutoLockTimeout.entries.firstOrNull { it.name == name } }
        ?: AutoLockTimeout.ONE_MINUTE,
      screenshotProtectionEnabled = prefs[KEY_SCREENSHOT_PROTECTION] ?: false,
      clipboardClearDelay = prefs[KEY_CLIPBOARD_CLEAR_DELAY]
        ?.let { name -> ClipboardClearDelay.entries.firstOrNull { it.name == name } }
        ?: ClipboardClearDelay.THIRTY_SECONDS,
      themeMode = prefs[KEY_THEME_MODE]
        ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
        ?: ThemeMode.DARK,
      showNextCode = prefs[KEY_SHOW_NEXT_CODE] ?: true,
      clockDriftSeconds = prefs[KEY_CLOCK_DRIFT_SECONDS] ?: 0L,
      lastBackupTimestamp = prefs[KEY_LAST_BACKUP_TS] ?: 0L,
      backupReminderDays = prefs[KEY_BACKUP_REMINDER_DAYS] ?: 30,
      threatDefensePolicy = prefs[KEY_THREAT_DEFENSE_POLICY]
        ?.let { name -> ThreatDefensePolicy.entries.firstOrNull { it.name == name } }
        ?: ThreatDefensePolicy.REQUIRE_REAUTH_ON_THREAT,
    )
  }

  suspend fun setBiometricEnabled(enabled: Boolean) {
    dataStore.edit { it[KEY_BIOMETRIC_ENABLED] = enabled }
  }

  suspend fun setAutoLockTimeout(timeout: AutoLockTimeout) {
    dataStore.edit { it[KEY_AUTO_LOCK_TIMEOUT] = timeout.name }
  }

  suspend fun setScreenshotProtection(enabled: Boolean) {
    dataStore.edit { it[KEY_SCREENSHOT_PROTECTION] = enabled }
  }

  suspend fun setClipboardClearDelay(delay: ClipboardClearDelay) {
    dataStore.edit { it[KEY_CLIPBOARD_CLEAR_DELAY] = delay.name }
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    dataStore.edit { it[KEY_THEME_MODE] = mode.name }
  }

  suspend fun setShowNextCode(show: Boolean) {
    dataStore.edit { it[KEY_SHOW_NEXT_CODE] = show }
  }

  suspend fun setClockDriftSeconds(offsetSeconds: Long) {
    dataStore.edit { it[KEY_CLOCK_DRIFT_SECONDS] = offsetSeconds.coerceIn(-120L, 120L) }
  }

  suspend fun setThreatDefensePolicy(policy: ThreatDefensePolicy) {
    dataStore.edit { it[KEY_THREAT_DEFENSE_POLICY] = policy.name }
  }

  suspend fun recordBackupCompleted(timestampMillis: Long) {
    dataStore.edit { it[KEY_LAST_BACKUP_TS] = timestampMillis }
  }

  suspend fun savePinCredential(credential: PinCredential) {
    dataStore.edit {
      it[KEY_PIN_HASH] = credential.hashBase64
      it[KEY_PIN_SALT] = credential.saltBase64
      it[KEY_PIN_ENABLED] = true
    }
  }

  suspend fun clearPinCredential() {
    dataStore.edit {
      it.remove(KEY_PIN_HASH)
      it.remove(KEY_PIN_SALT)
      it.remove(KEY_PIN_FAILED_ATTEMPTS)
      it.remove(KEY_PIN_LOCKOUT_UNTIL)
      it.remove(KEY_PIN_LOCKOUT_HMAC)
      it[KEY_PIN_ENABLED] = false
    }
  }

  suspend fun readPinCredential(): PinCredential? {
    val prefs = dataStore.data.first()
    val hash = prefs[KEY_PIN_HASH]
    val salt = prefs[KEY_PIN_SALT]
    return if (!hash.isNullOrBlank() && !salt.isNullOrBlank()) {
      PinCredential(hashBase64 = hash, saltBase64 = salt)
    } else {
      null
    }
  }

  suspend fun readSignedPinLockout(
    integrityKey: SecretKey,
    nowMillis: Long = System.currentTimeMillis(),
  ): PersistedLockoutState {
    val prefs = dataStore.data.first()
    val attempts = prefs[KEY_PIN_FAILED_ATTEMPTS] ?: 0
    val lockoutUntil = prefs[KEY_PIN_LOCKOUT_UNTIL] ?: 0L
    val tag = prefs[KEY_PIN_LOCKOUT_HMAC]

    val valid = LockoutStateSeal.verify(
      integrityKey = integrityKey,
      failedAttempts = attempts,
      lockoutUntilMillis = lockoutUntil,
      storedTagBase64 = tag,
    )
    if (!valid) {
      val defensiveUntil = nowMillis + 120_000L
      writeSignedPinLockout(integrityKey, maxOf(attempts, 6), defensiveUntil)
      return PersistedLockoutState(
        failedAttempts = maxOf(attempts, 6),
        lockoutUntilMillis = defensiveUntil,
        isTampered = true,
      )
    }
    return PersistedLockoutState(
      failedAttempts = attempts,
      lockoutUntilMillis = lockoutUntil,
      isTampered = false,
    )
  }

  suspend fun writeSignedPinLockout(
    integrityKey: SecretKey,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
  ) {
    val cleanAttempts = failedAttempts.coerceAtLeast(0)
    val cleanUntil = lockoutUntilMillis.coerceAtLeast(0L)
    val tag = LockoutStateSeal.computeTag(integrityKey, cleanAttempts, cleanUntil)
    dataStore.edit {
      it[KEY_PIN_FAILED_ATTEMPTS] = cleanAttempts
      it[KEY_PIN_LOCKOUT_UNTIL] = cleanUntil
      it[KEY_PIN_LOCKOUT_HMAC] = tag
    }
  }

  override suspend fun readWrappedKey(): Pair<String, String>? {
    val prefs = dataStore.data.first()
    val ciphertext = prefs[KEY_WRAPPED_DEK]
    val iv = prefs[KEY_WRAPPED_DEK_IV]
    return if (!ciphertext.isNullOrBlank() && !iv.isNullOrBlank()) {
      ciphertext to iv
    } else {
      null
    }
  }

  override suspend fun writeWrappedKey(wrappedCiphertextBase64: String, ivBase64: String) {
    dataStore.edit {
      it[KEY_WRAPPED_DEK] = wrappedCiphertextBase64
      it[KEY_WRAPPED_DEK_IV] = ivBase64
    }
  }

  companion object {
    private val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
    private val KEY_PIN_ENABLED = booleanPreferencesKey("pin_enabled")
    private val KEY_PIN_HASH = stringPreferencesKey("pin_hash_b64")
    private val KEY_PIN_SALT = stringPreferencesKey("pin_salt_b64")
    private val KEY_PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
    private val KEY_PIN_LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until_ms")
    private val KEY_PIN_LOCKOUT_HMAC = stringPreferencesKey("pin_lockout_hmac_b64")
    private val KEY_AUTO_LOCK_TIMEOUT = stringPreferencesKey("auto_lock_timeout")
    private val KEY_SCREENSHOT_PROTECTION = booleanPreferencesKey("screenshot_protection")
    private val KEY_CLIPBOARD_CLEAR_DELAY = stringPreferencesKey("clipboard_clear_delay")
    private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    private val KEY_SHOW_NEXT_CODE = booleanPreferencesKey("show_next_code")
    private val KEY_CLOCK_DRIFT_SECONDS = longPreferencesKey("clock_drift_seconds")
    private val KEY_LAST_BACKUP_TS = longPreferencesKey("last_backup_timestamp")
    private val KEY_BACKUP_REMINDER_DAYS = intPreferencesKey("backup_reminder_days")
    private val KEY_THREAT_DEFENSE_POLICY = stringPreferencesKey("threat_defense_policy")
    private val KEY_WRAPPED_DEK = stringPreferencesKey("wrapped_dek_b64")
    private val KEY_WRAPPED_DEK_IV = stringPreferencesKey("wrapped_dek_iv_b64")
  }
}
