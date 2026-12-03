package com.example.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import com.example.crypto.AesGcmCipher
import com.example.crypto.Base64Codec
import com.example.crypto.EncryptedBlob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware protection tier reported by Android Keystore [KeyInfo].
 */
enum class HardwareSecurityLevel(val label: String) {
  STRONGBOX("StrongBox HSM"),
  TRUSTED_ENVIRONMENT("Hardware TEE"),
  SOFTWARE("Software Keystore"),
  UNKNOWN("Checking"),
}

/**
 * Abstraction for obtaining the vault's AES-256 Data Encryption Key (DEK) and
 * HKDF-SHA256 domain-separated subkeys.
 */
interface VaultKeyProvider {
  suspend fun getOrCreateDataKey(): SecretKey
  fun isHardwareKeystoreBacked(): Boolean

  fun hardwareSecurityLevel(): HardwareSecurityLevel {
    return if (isHardwareKeystoreBacked()) {
      HardwareSecurityLevel.TRUSTED_ENVIRONMENT
    } else {
      HardwareSecurityLevel.SOFTWARE
    }
  }

  suspend fun deriveDomainKey(domainInfo: String, algorithm: String = "AES"): SecretKey {
    val masterBytes = getOrCreateDataKey().encoded
      ?: throw IllegalStateException("Vault key material unavailable")
    return try {
      val derived = AesGcmCipher.hkdfSha256(
        ikm = masterBytes,
        salt = DOMAIN_HKDF_SALT,
        info = domainInfo.toByteArray(Charsets.UTF_8),
        outputLengthBytes = AesGcmCipher.AES_256_KEY_BYTES,
      )
      try {
        SecretKeySpec(derived, algorithm)
      } finally {
        AesGcmCipher.wipe(derived)
      }
    } finally {
      AesGcmCipher.wipe(masterBytes)
    }
  }

  companion object {
    private val DOMAIN_HKDF_SALT = "kaizen-auth-domain-salt-v2".toByteArray(Charsets.UTF_8)
  }
}

/**
 * Persists the Keystore-wrapped DEK ciphertext and IV so it survives app restarts.
 */
interface WrappedKeyStorage {
  suspend fun readWrappedKey(): Pair<String, String>?
  suspend fun writeWrappedKey(wrappedCiphertextBase64: String, ivBase64: String)
}

/**
 * Production Android Keystore envelope encryption manager.
 * Generates a non-exportable AES-256-GCM Key Encryption Key (KEK) in AndroidKeyStore
 * (preferring StrongBox when supported, with automatic TEE fallback), and uses it to
 * wrap/unwrap a random 256-bit Data Encryption Key (DEK).
 */
class AndroidKeyStoreKeyProvider(
  private val storage: WrappedKeyStorage,
  private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : VaultKeyProvider {

  private val mutex = Mutex()
  @Volatile
  private var cachedDek: SecretKey? = null

  @Volatile
  private var cachedSecurityLevel: HardwareSecurityLevel? = null

  override suspend fun getOrCreateDataKey(): SecretKey {
    cachedDek?.let { return it }
    return mutex.withLock {
      cachedDek?.let { return it }

      val kek = getOrCreateMasterKek()
      cachedSecurityLevel = inspectKeySecurityLevel(kek)
      val existing = storage.readWrappedKey()
      val dek = if (existing != null) {
        val ciphertext = Base64Codec.decode(existing.first)
        val iv = Base64Codec.decode(existing.second)
        val rawDek = unwrapKey(ciphertext, iv, kek)
        try {
          SecretKeySpec(rawDek, "AES")
        } finally {
          AesGcmCipher.wipe(rawDek)
        }
      } else {
        val rawDek = AesGcmCipher.randomBytes(AesGcmCipher.AES_256_KEY_BYTES)
        try {
          val wrapped = wrapKey(rawDek, kek)
          storage.writeWrappedKey(
            wrappedCiphertextBase64 = Base64Codec.encode(wrapped.ciphertext),
            ivBase64 = Base64Codec.encode(wrapped.iv),
          )
          SecretKeySpec(rawDek, "AES")
        } finally {
          AesGcmCipher.wipe(rawDek)
        }
      }

      cachedDek = dek
      dek
    }
  }

  override fun isHardwareKeystoreBacked(): Boolean {
    return when (hardwareSecurityLevel()) {
      HardwareSecurityLevel.STRONGBOX,
      HardwareSecurityLevel.TRUSTED_ENVIRONMENT -> true
      HardwareSecurityLevel.SOFTWARE,
      HardwareSecurityLevel.UNKNOWN -> false
    }
  }

  override fun hardwareSecurityLevel(): HardwareSecurityLevel {
    cachedSecurityLevel?.let { return it }
    val detected = runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      val key = keyStore.getKey(keyAlias, null) as? SecretKey
      if (key != null) inspectKeySecurityLevel(key) else HardwareSecurityLevel.UNKNOWN
    }.getOrDefault(HardwareSecurityLevel.UNKNOWN)
    if (detected != HardwareSecurityLevel.UNKNOWN) {
      cachedSecurityLevel = detected
    }
    return detected
  }

  private fun getOrCreateMasterKek(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existingKey = keyStore.getKey(keyAlias, null) as? SecretKey
    if (existingKey != null) return existingKey

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val strongBoxResult = runCatching {
        generateMasterKek(useStrongBox = true)
      }
      val strongBoxKey = strongBoxResult.getOrNull()
      if (strongBoxKey != null) {
        return strongBoxKey
      }
      val err = strongBoxResult.exceptionOrNull()
      if (err !is StrongBoxUnavailableException && err?.cause !is StrongBoxUnavailableException) {
        // Retry cleanly on TEE if OEM StrongBox threw ProviderException/IllegalStateException
      }
    }
    return generateMasterKek(useStrongBox = false)
  }

  private fun generateMasterKek(useStrongBox: Boolean): SecretKey {
    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val builder = KeyGenParameterSpec.Builder(
      keyAlias,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .setRandomizedEncryptionRequired(true)

    if (useStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      builder.setIsStrongBoxBacked(true)
    }

    keyGenerator.init(builder.build())
    return keyGenerator.generateKey()
  }

  private fun inspectKeySecurityLevel(key: SecretKey): HardwareSecurityLevel {
    return runCatching {
      val factory = SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE)
      val info = factory.getKeySpec(key, KeyInfo::class.java) as KeyInfo
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        when (info.securityLevel) {
          KeyProperties.SECURITY_LEVEL_STRONGBOX -> HardwareSecurityLevel.STRONGBOX
          KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT,
          KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE -> HardwareSecurityLevel.TRUSTED_ENVIRONMENT
          KeyProperties.SECURITY_LEVEL_SOFTWARE -> HardwareSecurityLevel.SOFTWARE
          else -> HardwareSecurityLevel.UNKNOWN
        }
      } else {
        @Suppress("DEPRECATION")
        if (info.isInsideSecureHardware) {
          HardwareSecurityLevel.TRUSTED_ENVIRONMENT
        } else {
          HardwareSecurityLevel.SOFTWARE
        }
      }
    }.getOrDefault(HardwareSecurityLevel.TRUSTED_ENVIRONMENT)
  }

  private fun wrapKey(rawDek: ByteArray, kek: SecretKey): EncryptedBlob {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, kek)
    val ciphertext = cipher.doFinal(rawDek)
    return EncryptedBlob(ciphertext = ciphertext, iv = cipher.iv)
  }

  private fun unwrapKey(ciphertext: ByteArray, iv: ByteArray, kek: SecretKey): ByteArray {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(128, iv))
    return cipher.doFinal(ciphertext)
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val DEFAULT_KEY_ALIAS = "kaizen_vault_master_kek_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
  }
}

/**
 * Encrypts and decrypts individual account secrets bound to their account ID via GCM AAD.
 */
class SecretVaultCrypto(
  private val keyProvider: VaultKeyProvider,
) {
  suspend fun encryptSecret(accountId: String, rawSecretBytes: ByteArray): Pair<String, String> {
    val dek = keyProvider.getOrCreateDataKey()
    val blob = AesGcmCipher.encrypt(
      plaintext = rawSecretBytes,
      key = dek,
      aad = accountId.toByteArray(Charsets.UTF_8),
    )
    return Pair(
      Base64Codec.encode(blob.ciphertext),
      Base64Codec.encode(blob.iv),
    )
  }

  suspend fun decryptSecret(
    accountId: String,
    encryptedSecretBase64: String,
    ivBase64: String,
  ): ByteArray {
    val dek = keyProvider.getOrCreateDataKey()
    val ciphertext = Base64Codec.decode(encryptedSecretBase64)
    val iv = Base64Codec.decode(ivBase64)
    return AesGcmCipher.decrypt(
      ciphertext = ciphertext,
      iv = iv,
      key = dek,
      aad = accountId.toByteArray(Charsets.UTF_8),
    )
  }

  fun isHardwareBacked(): Boolean = keyProvider.isHardwareKeystoreBacked()
}

/**
 * In-memory AES-256 key provider strictly for local JVM unit testing where AndroidKeyStore is absent.
 */
class InMemoryVaultKeyProvider(
  private val key: SecretKey = AesGcmCipher.generateAes256Key(),
  private val reportedSecurityLevel: HardwareSecurityLevel = HardwareSecurityLevel.SOFTWARE,
) : VaultKeyProvider {
  override suspend fun getOrCreateDataKey(): SecretKey = key
  override fun isHardwareKeystoreBacked(): Boolean =
    reportedSecurityLevel == HardwareSecurityLevel.STRONGBOX ||
      reportedSecurityLevel == HardwareSecurityLevel.TRUSTED_ENVIRONMENT

  override fun hardwareSecurityLevel(): HardwareSecurityLevel = reportedSecurityLevel
}
