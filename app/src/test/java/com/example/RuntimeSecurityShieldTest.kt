package com.example

import com.example.domain.model.AccountCategory
import com.example.domain.model.OtpAuthUriParser
import com.example.security.HardwareSecurityLevel
import com.example.security.InMemoryVaultKeyProvider
import com.example.security.RuntimeEnvironmentSource
import com.example.security.RuntimeSecurityShield
import com.example.security.SecurityFindingCode
import com.example.security.ThreatLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeRuntimeEnvironmentSource(
  private val existingPaths: List<String> = emptyList(),
  private val installedPackages: List<String> = emptyList(),
  private val debuggerConnected: Boolean = false,
  private val appDebuggable: Boolean = false,
  private val testKeysBuild: Boolean = false,
  private val usbDebuggingEnabled: Boolean = false,
  private val hookingArtifacts: List<String> = emptyList(),
  private val signingCertSha256: String? = "abcdef1234567890abcdef1234567890",
) : RuntimeEnvironmentSource {
  override fun findExistingPaths(paths: List<String>): List<String> =
    paths.filter { it in existingPaths }

  override fun findInstalledPackages(packages: List<String>): List<String> =
    packages.filter { it in installedPackages }

  override fun isDebuggerConnected(): Boolean = debuggerConnected
  override fun isAppDebuggable(): Boolean = appDebuggable
  override fun isTestKeysBuild(): Boolean = testKeysBuild
  override fun isUsbDebuggingEnabled(): Boolean = usbDebuggingEnabled
  override fun findHookingArtifacts(tokens: List<String>): List<String> = hookingArtifacts
  override fun getApkSigningCertificateSha256(): String? = signingCertSha256
}

class RuntimeSecurityShieldTest {

  @Test
  fun `clean hardware backed device reports SECURE posture`() {
    val shield = RuntimeSecurityShield(
      environmentSource = FakeRuntimeEnvironmentSource(),
      keyProvider = InMemoryVaultKeyProvider(reportedSecurityLevel = HardwareSecurityLevel.STRONGBOX),
    )

    val report = shield.evaluatePosture(nowMillis = 12345L)

    assertEquals(ThreatLevel.SECURE, report.threatLevel)
    assertEquals(HardwareSecurityLevel.STRONGBOX, report.hardwareSecurityLevel)
    assertFalse(report.isRooted)
    assertFalse(report.isHookingDetected)
    assertFalse(report.isDebuggerAttached)
    assertTrue(report.isIntegrityStateValid)
    assertEquals("abcd:ef12:3456:7890", report.apkSignatureSha256Prefix)
    assertTrue(report.findings.isEmpty())
  }

  @Test
  fun `detects su root binary and Magisk package as COMPROMISED`() {
    val shield = RuntimeSecurityShield(
      environmentSource = FakeRuntimeEnvironmentSource(
        existingPaths = listOf("/system/xbin/su"),
        installedPackages = listOf("com.topjohnwu.magisk"),
      ),
      keyProvider = InMemoryVaultKeyProvider(reportedSecurityLevel = HardwareSecurityLevel.TRUSTED_ENVIRONMENT),
    )

    val report = shield.evaluatePosture()

    assertEquals(ThreatLevel.COMPROMISED, report.threatLevel)
    assertTrue(report.isRooted)
    assertTrue(report.findings.any { it.code == SecurityFindingCode.ROOT_BINARY_DETECTED })
    assertTrue(report.findings.any { it.code == SecurityFindingCode.ROOT_MANAGEMENT_APP })
  }

  @Test
  fun `detects Frida hooking artifacts and active debugger as COMPROMISED`() {
    val shield = RuntimeSecurityShield(
      environmentSource = FakeRuntimeEnvironmentSource(
        hookingArtifacts = listOf("maps:frida", "thread:gum-js-loop"),
        debuggerConnected = true,
      ),
      keyProvider = InMemoryVaultKeyProvider(reportedSecurityLevel = HardwareSecurityLevel.TRUSTED_ENVIRONMENT),
    )

    val report = shield.evaluatePosture()

    assertEquals(ThreatLevel.COMPROMISED, report.threatLevel)
    assertTrue(report.isHookingDetected)
    assertTrue(report.isDebuggerAttached)
    assertTrue(report.findings.any { it.code == SecurityFindingCode.HOOKING_FRAMEWORK })
    assertTrue(report.findings.any { it.code == SecurityFindingCode.DEBUGGER_ATTACHED })
  }

  @Test
  fun `flags tampered lockout integrity seal as COMPROMISED`() {
    val shield = RuntimeSecurityShield(
      environmentSource = FakeRuntimeEnvironmentSource(),
      keyProvider = InMemoryVaultKeyProvider(reportedSecurityLevel = HardwareSecurityLevel.TRUSTED_ENVIRONMENT),
    )

    val report = shield.evaluatePosture(integrityTamperDetected = true)

    assertEquals(ThreatLevel.COMPROMISED, report.threatLevel)
    assertFalse(report.isIntegrityStateValid)
    assertTrue(report.findings.any { it.code == SecurityFindingCode.LOCK_STATE_TAMPERED })
  }

  @Test
  fun `parses WhatsApp, Signal, and Telegram 2FA provisioning URIs cleanly`() {
    val whatsappUri =
      "otpauth://totp/WhatsApp:+15550192834?secret=JBSWY3DPEHPK3PXP&issuer=WhatsApp&algorithm=SHA1&digits=6&period=30"
    val parsedWhatsapp = OtpAuthUriParser.parse(whatsappUri).getOrThrow()
    assertEquals("WhatsApp", parsedWhatsapp.issuer)
    assertEquals("+15550192834", parsedWhatsapp.accountName)
    assertEquals("whatsapp", parsedWhatsapp.iconKey)
    assertEquals(AccountCategory.PERSONAL, parsedWhatsapp.category)

    val signalUri =
      "otpauth://totp/Signal:alice@example.com?secret=JBSWY3DPEHPK3PXP&issuer=Signal"
    assertEquals("signal", OtpAuthUriParser.parse(signalUri).getOrThrow().iconKey)

    val telegramUri =
      "otpauth://totp/Telegram:@alice?secret=JBSWY3DPEHPK3PXP&issuer=Telegram"
    assertEquals("telegram", OtpAuthUriParser.parse(telegramUri).getOrThrow().iconKey)
  }
}
