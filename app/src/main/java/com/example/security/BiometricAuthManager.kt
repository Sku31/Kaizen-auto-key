package com.example.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricAvailability {
  AVAILABLE,
  NONE_ENROLLED,
  UNAVAILABLE,
}

sealed interface BiometricAuthResult {
  data object Success : BiometricAuthResult
  data class Error(val message: String, val isUserCancelled: Boolean) : BiometricAuthResult
}

/**
 * BiometricPrompt integration supporting Strong/Weak biometrics with clean fallback messaging.
 */
class BiometricAuthManager(private val context: Context) {

  fun checkAvailability(): BiometricAvailability {
    val manager = BiometricManager.from(context)
    val result = manager.canAuthenticate(
      BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK,
    )
    return when (result) {
      BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
      BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NONE_ENROLLED
      else -> BiometricAvailability.UNAVAILABLE
    }
  }

  fun authenticate(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    negativeButtonText: String,
    onResult: (BiometricAuthResult) -> Unit,
  ) {
    val executor = ContextCompat.getMainExecutor(activity)
    val callback = object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
        onResult(BiometricAuthResult.Success)
      }

      override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
        val cancelled = errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
          errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
          errorCode == BiometricPrompt.ERROR_CANCELED
        onResult(BiometricAuthResult.Error(errString.toString(), cancelled))
      }

      override fun onAuthenticationFailed() {
        // BiometricPrompt keeps the sheet open for retry; no terminal callback needed.
      }
    }

    val prompt = BiometricPrompt(activity, executor, callback)
    val promptInfo = BiometricPrompt.PromptInfo.Builder()
      .setTitle(title)
      .setSubtitle(subtitle)
      .setNegativeButtonText(negativeButtonText)
      .setAllowedAuthenticators(
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
          BiometricManager.Authenticators.BIOMETRIC_WEAK,
      )
      .build()

    prompt.authenticate(promptInfo)
  }
}
