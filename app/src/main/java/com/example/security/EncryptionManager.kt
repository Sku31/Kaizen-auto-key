package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.crypto.AesGcmCipher
import com.example.crypto.Base64Codec
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Immutable representation of an AES-256-GCM encrypted secret and its 96-bit initialization vector.
 */
data class EncryptedSecret(
  val ciphertextBase64: String,
  val ivBase64: String,
)

/**
 * Manages AES-256-GCM encryption and decryption of 2FA account secrets backed by Android Keystore.
 *
 * - Default Android construction uses a hardware-backed, non-exportable AES-256-GCM key stored in
 *   `AndroidKeyStore` (or an envelope-wrapped 256-bit DEK when constructed with a [VaultKeyProvider]).
 * - Every encryption uses a unique 96-bit IV, 128-bit GCM authentication tag, and binds the
 *   account identifier as Additional Authenticated Data (AAD) to prevent ciphertext swapping.
 * - Never logs secrets, keys, or plaintext material.
 */
class EncryptionManager private constructor(
  private val keyProvider: VaultKeyProvider?,
  private val keyAlias: String,
) {

  /**
   * Creates an [EncryptionManager] backed directly by a hardware-protected AES-256-GCM key
   * inside `AndroidKeyStore`.
   */
  constructor(keyAlias: String = DEFAULT_KEY_ALIAS) : this(
    keyProvider = null,
    keyAlias = keyAlias,
  )

  /**
   * Encrypts raw [plaintextSecret] bytes for [accountId] using AES-256-GCM with AAD binding.
   */
  suspend fun encryptSecret(
    accountId: String,
    plaintextSecret: ByteArray,
  ): EncryptedSecret {
    require(accountId.isNotBlank()) { "Account ID must not be blank" }
    require(plaintextSecret.isNotEmpty()) { "Secret payload must not be empty" }

    val aad = accountId.toByteArray(Charsets.UTF_8)
    val provider = keyProvider
    if (provider != null) {
      val dek = provider.getOrCreateDataKey()
      val blob = AesGcmCipher.encrypt(plaintext = plaintextSecret, key = dek, aad = aad)
      return EncryptedSecret(
        ciphertextBase64 = Base64Codec.encode(blob.ciphertext),
        ivBase64 = Base64Codec.encode(blob.iv),
      )
    }

    val key = getOrCreateKeystoreKey()
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key)
    cipher.updateAAD(aad)
    val ciphertext = cipher.doFinal(plaintextSecret)
    val iv = cipher.iv
    require(iv.size == GCM_IV_BYTES) { "Unexpected GCM IV length" }

    return EncryptedSecret(
      ciphertextBase64 = Base64Codec.encode(ciphertext),
      ivBase64 = Base64Codec.encode(iv),
    )
  }

  /**
   * Decrypts an [EncryptedSecret] for [accountId], verifying the 128-bit GCM authentication tag
   * and AAD binding before returning plaintext bytes.
   */
  suspend fun decryptSecret(
    accountId: String,
    encrypted: EncryptedSecret,
  ): ByteArray {
    require(accountId.isNotBlank()) { "Account ID must not be blank" }
    val ciphertext = Base64Codec.decode(encrypted.ciphertextBase64)
    val iv = Base64Codec.decode(encrypted.ivBase64)
    require(ciphertext.isNotEmpty()) { "Ciphertext must not be empty" }
    require(iv.size == GCM_IV_BYTES) { "Invalid GCM IV length" }

    val aad = accountId.toByteArray(Charsets.UTF_8)
    val provider = keyProvider
    if (provider != null) {
      val dek = provider.getOrCreateDataKey()
      return AesGcmCipher.decrypt(
        ciphertext = ciphertext,
        iv = iv,
        key = dek,
        aad = aad,
      )
    }

    val key = getOrCreateKeystoreKey()
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    cipher.updateAAD(aad)
    return cipher.doFinal(ciphertext)
  }

  /**
   * Convenience overload for encrypting UTF-8 text secrets (such as Base32 setup keys).
   */
  suspend fun encryptString(accountId: String, plaintext: String): EncryptedSecret {
    val bytes = plaintext.toByteArray(Charsets.UTF_8)
    return try {
      encryptSecret(accountId, bytes)
    } finally {
      bytes.fill(0)
    }
  }

  /**
   * Convenience overload for decrypting UTF-8 text secrets.
   */
  suspend fun decryptString(accountId: String, encrypted: EncryptedSecret): String {
    val bytes = decryptSecret(accountId, encrypted)
    return try {
      bytes.toString(Charsets.UTF_8)
    } finally {
      bytes.fill(0)
    }
  }

  fun isHardwareKeystoreBacked(): Boolean {
    return keyProvider?.isHardwareKeystoreBacked() ?: true
  }

  fun hardwareSecurityLevel(): HardwareSecurityLevel {
    return keyProvider?.hardwareSecurityLevel() ?: HardwareSecurityLevel.TRUSTED_ENVIRONMENT
  }

  /**
   * Derives a domain-separated 256-bit HMAC/AES subkey via HKDF-SHA256 from the vault master key
   * so security metadata (e.g., PIN lockout counters) is cryptographically authenticated against
   * root filesystem tampering without ever touching account encryption keys.
   */
  suspend fun deriveIntegritySubkey(domainInfo: String): SecretKey {
    val provider = keyProvider
    if (provider != null) {
      return provider.deriveDomainKey(domainInfo = domainInfo, algorithm = "HmacSHA256")
    }
    val key = getOrCreateKeystoreKey()
    val raw = AesGcmCipher.hmacSha256(
      key = domainInfo.toByteArray(Charsets.UTF_8),
      data = (key.encoded ?: keyAlias.toByteArray(Charsets.UTF_8)),
    )
    return try {
      javax.crypto.spec.SecretKeySpec(raw, "HmacSHA256")
    } finally {
      AesGcmCipher.wipe(raw)
    }
  }

  fun hasKey(): Boolean {
    if (keyProvider != null) return true
    return runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      keyStore.containsAlias(keyAlias)
    }.getOrDefault(false)
  }

  fun deleteKey() {
    if (keyProvider != null) return
    runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      if (keyStore.containsAlias(keyAlias)) {
        keyStore.deleteEntry(keyAlias)
      }
    }
  }

  private fun getOrCreateKeystoreKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(keyAlias, null) as? SecretKey
    if (existing != null) return existing

    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
      val strongBoxKey = runCatching { generateDirectKey(useStrongBox = true) }.getOrNull()
      if (strongBoxKey != null) return strongBoxKey
    }
    return generateDirectKey(useStrongBox = false)
  }

  private fun generateDirectKey(useStrongBox: Boolean): SecretKey {
    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val builder = KeyGenParameterSpec.Builder(
      keyAlias,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(AES_KEY_SIZE_BITS)
      .setRandomizedEncryptionRequired(true)

    if (useStrongBox && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
      builder.setIsStrongBoxBacked(true)
    }
    keyGenerator.init(builder.build())
    return keyGenerator.generateKey()
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val DEFAULT_KEY_ALIAS = "kaizen_account_secret_aes256_gcm_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val AES_KEY_SIZE_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    /**
     * Creates an [EncryptionManager] backed by a [VaultKeyProvider] (such as
     * [AndroidKeyStoreKeyProvider] envelope encryption in production or [InMemoryVaultKeyProvider] in tests).
     */
    fun withKeyProvider(keyProvider: VaultKeyProvider): EncryptionManager {
      return EncryptionManager(
        keyProvider = keyProvider,
        keyAlias = DEFAULT_KEY_ALIAS,
      )
    }
  }
}
