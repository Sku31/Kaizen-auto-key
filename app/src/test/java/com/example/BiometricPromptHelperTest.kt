package com.example

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import com.example.security.BiometricAvailability
import com.example.security.BiometricPromptHelper
import com.example.security.BiometricPromptResult
import com.example.security.BiometricStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiometricPromptHelperTest {

  @Test
  fun `mapCanAuthenticateResult translates all Android BiometricManager codes accurately`() {
    assertEquals(
      BiometricStatus.AVAILABLE,
      BiometricPromptHelper.mapCanAuthenticateResult(BiometricManager.BIOMETRIC_SUCCESS),
    )
    assertEquals(
      BiometricStatus.NONE_ENROLLED,
      BiometricPromptHelper.mapCanAuthenticateResult(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED),
    )
    assertEquals(
      BiometricStatus.NO_HARDWARE,
      BiometricPromptHelper.mapCanAuthenticateResult(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE),
    )
    assertEquals(
      BiometricStatus.HARDWARE_UNAVAILABLE,
      BiometricPromptHelper.mapCanAuthenticateResult(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE),
    )
    assertEquals(
      BiometricStatus.SECURITY_UPDATE_REQUIRED,
      BiometricPromptHelper.mapCanAuthenticateResult(BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED),
    )
    assertEquals(
      BiometricAvailability.AVAILABLE,
      BiometricStatus.AVAILABLE.toAvailability(),
    )
    assertEquals(
      BiometricAvailability.NONE_ENROLLED,
      BiometricStatus.NONE_ENROLLED.toAvailability(),
    )
    assertEquals(
      BiometricAvailability.UNAVAILABLE,
      BiometricStatus.NO_HARDWARE.toAvailability(),
    )
  }

  @Test
  fun `resolveAuthenticators respects strong-only and API 30+ device credential rules`() {
    val strongAndWeak = BiometricPromptHelper.resolveAuthenticators(
      allowDeviceCredentialFallback = false,
      requireStrongBiometricsOnly = false,
      sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
    )
    assertEquals(
      BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK,
      strongAndWeak,
    )

    val strongWithCredentialApi30 = BiometricPromptHelper.resolveAuthenticators(
      allowDeviceCredentialFallback = true,
      requireStrongBiometricsOnly = true,
      sdkInt = Build.VERSION_CODES.R,
    )
    assertEquals(
      BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
      strongWithCredentialApi30,
    )

    // Pre-API 30 must not include DEVICE_CREDENTIAL bit in allowedAuthenticators
    val preApi30 = BiometricPromptHelper.resolveAuthenticators(
      allowDeviceCredentialFallback = true,
      requireStrongBiometricsOnly = false,
      sdkInt = Build.VERSION_CODES.Q,
    )
    assertEquals(
      BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK,
      preApi30,
    )
  }

  @Test
  fun `classifyError distinguishes user cancel, negative button, lockouts, and generic errors`() {
    val negativeCancel = BiometricPromptHelper.classifyError(
      BiometricPrompt.ERROR_NEGATIVE_BUTTON,
      "Use PIN",
    ) as BiometricPromptResult.Cancelled
    assertTrue(negativeCancel.byNegativeButton)

    val userCancel = BiometricPromptHelper.classifyError(
      BiometricPrompt.ERROR_USER_CANCELED,
      "Cancelled",
    ) as BiometricPromptResult.Cancelled
    assertFalse(userCancel.byNegativeButton)

    val tempLockout = BiometricPromptHelper.classifyError(
      BiometricPrompt.ERROR_LOCKOUT,
      "Too many attempts",
    ) as BiometricPromptResult.Lockout
    assertFalse(tempLockout.isPermanent)

    val permLockout = BiometricPromptHelper.classifyError(
      BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
      "Biometrics disabled",
    ) as BiometricPromptResult.Lockout
    assertTrue(permLockout.isPermanent)

    val genericError = BiometricPromptHelper.classifyError(
      BiometricPrompt.ERROR_HW_NOT_PRESENT,
      "No sensor",
    ) as BiometricPromptResult.Error
    assertEquals(BiometricPrompt.ERROR_HW_NOT_PRESENT, genericError.errorCode)
  }
}
