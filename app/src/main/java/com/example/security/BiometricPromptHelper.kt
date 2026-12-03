package com.example.security

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Granular hardware and enrollment status for Android Biometric authentication.
 */
enum class BiometricStatus {
  AVAILABLE,
  NONE_ENROLLED,
  NO_HARDWARE,
  HARDWARE_UNAVAILABLE,
  SECURITY_UPDATE_REQUIRED,
  UNSUPPORTED;

  val isAvailable: Boolean
    get() = this == AVAILABLE

  fun toAvailability(): BiometricAvailability = when (this) {
    AVAILABLE -> BiometricAvailability.AVAILABLE
    NONE_ENROLLED -> BiometricAvailability.NONE_ENROLLED
    NO_HARDWARE,
    HARDWARE_UNAVAILABLE,
    SECURITY_UPDATE_REQUIRED,
    UNSUPPORTED,
    -> BiometricAvailability.UNAVAILABLE
  }
}

/**
 * Structured outcome returned by [BiometricPromptHelper.authenticate].
 */
sealed interface BiometricPromptResult {
  data class Succeeded(val cryptoObject: BiometricPrompt.CryptoObject? = null) : BiometricPromptResult
  data object FailedAttempt : BiometricPromptResult
  data class Cancelled(val byNegativeButton: Boolean) : BiometricPromptResult
  data class Lockout(val isPermanent: Boolean, val message: String) : BiometricPromptResult
  data class Error(val errorCode: Int, val message: String) : BiometricPromptResult
}

/**
 * Configuration for gating application access behind [BiometricPrompt].
 */
data class BiometricPromptConfig(
  val title: String,
  val subtitle: String? = null,
  val description: String? = null,
  val negativeButtonText: String = "Cancel",
  val allowDeviceCredentialFallback: Boolean = false,
  val requireStrongBiometricsOnly: Boolean = false,
  val confirmationRequired: Boolean = false,
)

/**
 * Handle for an active biometric authentication prompt allowing explicit cancellation.
 */
fun interface BiometricPromptSession {
  fun cancel()
}

/**
 * Production helper wrapping `androidx.biometric.BiometricPrompt` and `BiometricManager`
 * to gate application access behind strong/weak biometric or device-credential authentication.
 */
class BiometricPromptHelper(
  private val context: Context,
) {

  /**
   * Checks whether biometric authentication can be performed with the requested authenticator set.
   */
  fun getBiometricStatus(
    allowDeviceCredentialFallback: Boolean = false,
    requireStrongBiometricsOnly: Boolean = false,
  ): BiometricStatus {
    val manager = BiometricManager.from(context)
    val authenticators = resolveAuthenticators(
      allowDeviceCredentialFallback = allowDeviceCredentialFallback,
      requireStrongBiometricsOnly = requireStrongBiometricsOnly,
      sdkInt = Build.VERSION.SDK_INT,
    )
    return mapCanAuthenticateResult(manager.canAuthenticate(authenticators))
  }

  /**
   * Convenience check matching UI availability states.
   */
  fun checkAvailability(allowDeviceCredentialFallback: Boolean = false): BiometricAvailability {
    return getBiometricStatus(allowDeviceCredentialFallback = allowDeviceCredentialFallback)
      .toAvailability()
  }

  /**
   * Displays the system [BiometricPrompt] attached to [activity] and dispatches structured results.
   * Returns a [BiometricPromptSession] that can cancel an in-flight prompt.
   */
  fun authenticate(
    activity: FragmentActivity,
    config: BiometricPromptConfig,
    cryptoObject: BiometricPrompt.CryptoObject? = null,
    onResult: (BiometricPromptResult) -> Unit,
  ): BiometricPromptSession {
    val executor = ContextCompat.getMainExecutor(activity)
    val callback = object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
        onResult(BiometricPromptResult.Succeeded(result.cryptoObject))
      }

      override fun onAuthenticationFailed() {
        onResult(BiometricPromptResult.FailedAttempt)
      }

      override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
        onResult(classifyError(errorCode, errString.toString()))
      }
    }

    val prompt = BiometricPrompt(activity, executor, callback)
    val promptInfo = buildPromptInfo(config, cryptoObject != null)

    if (cryptoObject != null) {
      prompt.authenticate(promptInfo, cryptoObject)
    } else {
      prompt.authenticate(promptInfo)
    }

    return BiometricPromptSession { prompt.cancelAuthentication() }
  }

  /**
   * Builds an Intent that directs the user to Android's biometric enrollment settings screen.
   */
  fun createEnrollBiometricsIntent(): Intent {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
        putExtra(
          Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
          BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK,
        )
      }
    } else {
      Intent(Settings.ACTION_SECURITY_SETTINGS)
    }
  }

  private fun buildPromptInfo(
    config: BiometricPromptConfig,
    hasCryptoObject: Boolean,
  ): BiometricPrompt.PromptInfo {
    val useStrongOnly = config.requireStrongBiometricsOnly || hasCryptoObject
    val allowCredential = config.allowDeviceCredentialFallback && !hasCryptoObject
    val authenticators = resolveAuthenticators(
      allowDeviceCredentialFallback = allowCredential,
      requireStrongBiometricsOnly = useStrongOnly,
      sdkInt = Build.VERSION.SDK_INT,
    )

    val builder = BiometricPrompt.PromptInfo.Builder()
      .setTitle(config.title)
      .setConfirmationRequired(config.confirmationRequired)

    if (!config.subtitle.isNullOrBlank()) {
      builder.setSubtitle(config.subtitle)
    }
    if (!config.description.isNullOrBlank()) {
      builder.setDescription(config.description)
    }

    if (allowCredential && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
      @Suppress("DEPRECATION")
      builder.setDeviceCredentialAllowed(true)
    } else {
      builder.setAllowedAuthenticators(authenticators)
      if (!allowCredential) {
        builder.setNegativeButtonText(config.negativeButtonText.ifBlank { "Cancel" })
      }
    }

    return builder.build()
  }

  companion object {
    internal fun resolveAuthenticators(
      allowDeviceCredentialFallback: Boolean,
      requireStrongBiometricsOnly: Boolean,
      sdkInt: Int,
    ): Int {
      val biometricFlags = if (requireStrongBiometricsOnly) {
        BiometricManager.Authenticators.BIOMETRIC_STRONG
      } else {
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
          BiometricManager.Authenticators.BIOMETRIC_WEAK
      }

      return if (allowDeviceCredentialFallback && sdkInt >= Build.VERSION_CODES.R) {
        biometricFlags or BiometricManager.Authenticators.DEVICE_CREDENTIAL
      } else {
        biometricFlags
      }
    }

    internal fun mapCanAuthenticateResult(resultCode: Int): BiometricStatus {
      return when (resultCode) {
        BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NONE_ENROLLED
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.NO_HARDWARE
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus.HARDWARE_UNAVAILABLE
        BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED ->
          BiometricStatus.SECURITY_UPDATE_REQUIRED
        else -> BiometricStatus.UNSUPPORTED
      }
    }

    internal fun classifyError(errorCode: Int, message: String): BiometricPromptResult {
      return when (errorCode) {
        BiometricPrompt.ERROR_NEGATIVE_BUTTON ->
          BiometricPromptResult.Cancelled(byNegativeButton = true)
        BiometricPrompt.ERROR_USER_CANCELED,
        BiometricPrompt.ERROR_CANCELED,
        -> BiometricPromptResult.Cancelled(byNegativeButton = false)
        BiometricPrompt.ERROR_LOCKOUT ->
          BiometricPromptResult.Lockout(isPermanent = false, message = message)
        BiometricPrompt.ERROR_LOCKOUT_PERMANENT ->
          BiometricPromptResult.Lockout(isPermanent = true, message = message)
        else ->
          BiometricPromptResult.Error(errorCode = errorCode, message = message)
      }
    }
  }
}
