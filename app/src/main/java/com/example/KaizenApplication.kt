package com.example

import android.app.Application
import com.example.data.SettingsDataStore
import com.example.data.VaultRepositoryImpl
import com.example.database.KaizenDatabase
import com.example.domain.repository.VaultRepository
import com.example.security.AndroidKeyStoreKeyProvider
import com.example.security.AndroidRuntimeEnvironmentSource
import com.example.security.BiometricAuthManager
import com.example.security.BiometricPromptHelper
import com.example.security.ClipboardSecurityManager
import com.example.security.EncryptionManager
import com.example.security.InMemoryVaultKeyProvider
import com.example.security.RuntimeSecurityShield
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.security.KeyStore

/**
 * Clean constructor-injection container for Kaizen Authenticator.
 * Falls back gracefully only if AndroidKeyStore is absent in non-device Robolectric JVM tests.
 */
class KaizenAppContainer(application: Application) {
  private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  val settingsDataStore: SettingsDataStore = SettingsDataStore(application)
  val database: KaizenDatabase = KaizenDatabase.getInstance(application)

  private val vaultKeyProvider = if (isAndroidKeyStoreAvailable()) {
    AndroidKeyStoreKeyProvider(storage = settingsDataStore)
  } else {
    InMemoryVaultKeyProvider()
  }

  val encryptionManager: EncryptionManager = EncryptionManager.withKeyProvider(vaultKeyProvider)

  val runtimeSecurityShield: RuntimeSecurityShield = RuntimeSecurityShield(
    environmentSource = AndroidRuntimeEnvironmentSource(application),
    keyProvider = vaultKeyProvider,
  )

  val vaultRepository: VaultRepository = VaultRepositoryImpl(
    dao = database.accountDao(),
    encryptionManager = encryptionManager,
  )

  val biometricPromptHelper: BiometricPromptHelper = BiometricPromptHelper(application)
  val biometricAuthManager: BiometricAuthManager = BiometricAuthManager(application)
  val clipboardSecurityManager: ClipboardSecurityManager =
    ClipboardSecurityManager(application, applicationScope)

  private fun isAndroidKeyStoreAvailable(): Boolean {
    return runCatching {
      KeyStore.getInstance("AndroidKeyStore").load(null)
      true
    }.getOrDefault(false)
  }
}

class KaizenApplication : Application() {
  lateinit var container: KaizenAppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = KaizenAppContainer(this)
  }
}
