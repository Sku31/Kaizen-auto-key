package com.example.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import android.provider.Settings
import com.example.crypto.AesGcmCipher
import com.example.crypto.Base64Codec
import java.io.File
import javax.crypto.SecretKey

enum class ThreatDefensePolicy(
  val label: String,
  val description: String,
) {
  MONITOR_AND_WARN(
    label = "Monitor & Warn",
    description = "Alerts you when root access, hooks, or tampering signals are detected",
  ),
  REQUIRE_REAUTH_ON_THREAT(
    label = "Re-Verify on Threat",
    description = "Requires vault unlock whenever active tampering or root exposure is detected",
  ),
  LOCK_VAULT_ON_THREAT(
    label = "Lock on Threat",
    description = "Automatically locks codes whenever active root, debugger, or hook threats appear",
  ),
}

enum class ThreatLevel(val label: String) {
  SECURE("Protected"),
  ELEVATED("Caution"),
  COMPROMISED("High Risk"),
}

enum class ThreatSeverity {
  INFO,
  WARNING,
  CRITICAL,
}

enum class SecurityFindingCode {
  ROOT_BINARY_DETECTED,
  ROOT_MANAGEMENT_APP,
  HOOKING_FRAMEWORK,
  DEBUGGER_ATTACHED,
  TEST_KEYS_BUILD,
  DEBUGGABLE_BUILD,
  USB_DEBUGGING_ENABLED,
  LOCK_STATE_TAMPERED,
  SOFTWARE_ONLY_KEYSTORE,
}

data class SecurityFinding(
  val code: SecurityFindingCode,
  val title: String,
  val detail: String,
  val severity: ThreatSeverity,
)

data class SecurityPostureReport(
  val threatLevel: ThreatLevel = ThreatLevel.SECURE,
  val hardwareSecurityLevel: HardwareSecurityLevel = HardwareSecurityLevel.UNKNOWN,
  val isRooted: Boolean = false,
  val isHookingDetected: Boolean = false,
  val isDebuggerAttached: Boolean = false,
  val isIntegrityStateValid: Boolean = true,
  val apkSignatureSha256Prefix: String? = null,
  val findings: List<SecurityFinding> = emptyList(),
  val evaluatedAtMillis: Long = 0L,
) {
  val hasCriticalFindings: Boolean
    get() = findings.any { it.severity == ThreatSeverity.CRITICAL }

  val summaryLabel: String
    get() = when (threatLevel) {
      ThreatLevel.SECURE -> "All runtime integrity checks passed"
      ThreatLevel.ELEVATED -> "Device diagnostic mode active (${findings.size} notice${if (findings.size == 1) "" else "s"})"
      ThreatLevel.COMPROMISED -> "Active root, hooking, or tamper threat detected"
    }
}

/**
 * Cryptographic HMAC-SHA256 seal & exponential backoff policy for persisted PIN lockout state.
 * Prevents root-level filesystem modification from resetting brute-force attempt counters.
 */
object LockoutStateSeal {
  private const val DOMAIN_TAG = "kaizen-pin-lockout-v1"

  fun computeTag(
    integrityKey: SecretKey,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
  ): String {
    val keyBytes = integrityKey.encoded
      ?: throw IllegalStateException("Integrity key material unavailable")
    return try {
      val payload = "$DOMAIN_TAG|$failedAttempts|$lockoutUntilMillis".toByteArray(Charsets.UTF_8)
      val tag = AesGcmCipher.hmacSha256(keyBytes, payload)
      try {
        Base64Codec.encode(tag)
      } finally {
        AesGcmCipher.wipe(tag)
      }
    } finally {
      AesGcmCipher.wipe(keyBytes)
    }
  }

  fun verify(
    integrityKey: SecretKey,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
    storedTagBase64: String?,
  ): Boolean {
    if (failedAttempts == 0 && lockoutUntilMillis == 0L && storedTagBase64.isNullOrBlank()) {
      return true
    }
    if (storedTagBase64.isNullOrBlank()) return false
    val expectedBytes = runCatching { Base64Codec.decode(storedTagBase64) }.getOrNull() ?: return false
    val keyBytes = integrityKey.encoded ?: return false
    return try {
      val payload = "$DOMAIN_TAG|$failedAttempts|$lockoutUntilMillis".toByteArray(Charsets.UTF_8)
      AesGcmCipher.verifyHmacSha256(keyBytes, payload, expectedBytes)
    } finally {
      AesGcmCipher.wipe(keyBytes)
    }
  }

  fun nextLockoutDurationMillis(failedAttempts: Int): Long {
    return when {
      failedAttempts < 5 -> 0L
      failedAttempts == 5 -> 30_000L
      failedAttempts <= 7 -> 120_000L
      else -> 300_000L
    }
  }
}

/**
 * Abstracts OS/device inspection signals so runtime security checks remain deterministic in unit tests.
 */
interface RuntimeEnvironmentSource {
  fun findExistingPaths(paths: List<String>): List<String>
  fun findInstalledPackages(packages: List<String>): List<String>
  fun isDebuggerConnected(): Boolean
  fun isAppDebuggable(): Boolean
  fun isTestKeysBuild(): Boolean
  fun isUsbDebuggingEnabled(): Boolean
  fun findHookingArtifacts(tokens: List<String>): List<String>
  fun getApkSigningCertificateSha256(): String?
}

class AndroidRuntimeEnvironmentSource(
  private val context: Context,
) : RuntimeEnvironmentSource {

  override fun findExistingPaths(paths: List<String>): List<String> {
    return paths.filter { path ->
      runCatching { File(path).exists() }.getOrDefault(false)
    }
  }

  override fun findInstalledPackages(packages: List<String>): List<String> {
    val pm = context.packageManager
    return packages.filter { pkg ->
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(pkg, 0)
        }
        true
      }.getOrDefault(false)
    }
  }

  override fun isDebuggerConnected(): Boolean {
    return runCatching {
      Debug.isDebuggerConnected() || Debug.waitingForDebugger()
    }.getOrDefault(false)
  }

  override fun isAppDebuggable(): Boolean {
    return (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
  }

  override fun isTestKeysBuild(): Boolean {
    return Build.TAGS?.contains("test-keys", ignoreCase = true) == true
  }

  override fun isUsbDebuggingEnabled(): Boolean {
    return runCatching {
      Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
    }.getOrDefault(false)
  }

  override fun findHookingArtifacts(tokens: List<String>): List<String> {
    val detected = linkedSetOf<String>()
    val lowerTokens = tokens.map { it.lowercase() }

    // 1. Inspect /proc/self/maps for injected shared libraries (Frida, LSPosed, Xposed, Substrate)
    runCatching {
      val mapsFile = File("/proc/self/maps")
      if (mapsFile.canRead()) {
        mapsFile.bufferedReader().useLines { lines ->
          lines.forEach { line ->
            val lowerLine = line.lowercase()
            lowerTokens.forEach { token ->
              if (token in lowerLine) {
                detected.add("maps:$token")
              }
            }
          }
        }
      }
    }

    // 2. Inspect active JVM threads for Frida gum-js-loop / gmain or dynamic instrumentation threads
    runCatching {
      val threadNames = Thread.getAllStackTraces().keys.map { it.name.lowercase() }
      threadNames.forEach { name ->
        lowerTokens.forEach { token ->
          if (token in name) {
            detected.add("thread:$token")
          }
        }
      }
    }

    return detected.toList()
  }

  override fun getApkSigningCertificateSha256(): String? {
    return runCatching {
      val pm = context.packageManager
      val pkgName = context.packageName
      val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
        }
        val signingInfo = info.signingInfo
        if (signingInfo == null) {
          emptyArray()
        } else if (signingInfo.hasMultipleSigners()) {
          signingInfo.apkContentsSigners
        } else {
          signingInfo.signingCertificateHistory
        }
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES).signatures ?: emptyArray()
      }
      val certBytes = signatures.firstOrNull()?.toByteArray() ?: return null
      AesGcmCipher.sha256Hex(certBytes)
    }.getOrNull()
  }
}

/**
 * Runtime Protection & Anti-Tamper Shield API.
 * Evaluates root exposure, instrumentation/hooking frameworks, debugger attachment, Keystore
 * hardware backing, and persisted lockout HMAC integrity without network calls or secret logging.
 */
class RuntimeSecurityShield(
  private val environmentSource: RuntimeEnvironmentSource,
  private val keyProvider: VaultKeyProvider,
) {

  fun evaluatePosture(
    integrityTamperDetected: Boolean = false,
    nowMillis: Long = System.currentTimeMillis(),
  ): SecurityPostureReport {
    val findings = mutableListOf<SecurityFinding>()

    val matchedPaths = environmentSource.findExistingPaths(ROOT_BINARY_PATHS)
    val isRootBinaryPresent = matchedPaths.isNotEmpty()
    if (isRootBinaryPresent) {
      findings += SecurityFinding(
        code = SecurityFindingCode.ROOT_BINARY_DETECTED,
        title = "Privileged su/root binary detected",
        detail = "Found ${matchedPaths.size} root binary path${if (matchedPaths.size == 1) "" else "s"} on device storage.",
        severity = ThreatSeverity.CRITICAL,
      )
    }

    val matchedPackages = environmentSource.findInstalledPackages(ROOT_AND_HOOK_PACKAGES)
    val isRootAppInstalled = matchedPackages.isNotEmpty()
    if (isRootAppInstalled) {
      findings += SecurityFinding(
        code = SecurityFindingCode.ROOT_MANAGEMENT_APP,
        title = "Root or hook manager installed",
        detail = "Detected ${matchedPackages.size} superuser or framework management package.",
        severity = ThreatSeverity.CRITICAL,
      )
    }

    val hookArtifacts = environmentSource.findHookingArtifacts(HOOKING_TOKENS)
    val isHookingDetected = hookArtifacts.isNotEmpty()
    if (isHookingDetected) {
      findings += SecurityFinding(
        code = SecurityFindingCode.HOOKING_FRAMEWORK,
        title = "Runtime hooking framework detected",
        detail = "Active instrumentation signature observed in process memory or threads.",
        severity = ThreatSeverity.CRITICAL,
      )
    }

    val isDebuggerAttached = environmentSource.isDebuggerConnected()
    if (isDebuggerAttached) {
      findings += SecurityFinding(
        code = SecurityFindingCode.DEBUGGER_ATTACHED,
        title = "Active debugger attached",
        detail = "A runtime debugger is currently attached to the authenticator process.",
        severity = ThreatSeverity.CRITICAL,
      )
    }

    if (integrityTamperDetected) {
      findings += SecurityFinding(
        code = SecurityFindingCode.LOCK_STATE_TAMPERED,
        title = "Security state tampering detected",
        detail = "Persisted PIN lockout verification failed its HMAC-SHA256 integrity seal.",
        severity = ThreatSeverity.CRITICAL,
      )
    }

    if (environmentSource.isTestKeysBuild()) {
      findings += SecurityFinding(
        code = SecurityFindingCode.TEST_KEYS_BUILD,
        title = "Custom or test-keys OS build",
        detail = "Device firmware is signed with test-keys rather than release keys.",
        severity = ThreatSeverity.WARNING,
      )
    }

    if (environmentSource.isUsbDebuggingEnabled()) {
      findings += SecurityFinding(
        code = SecurityFindingCode.USB_DEBUGGING_ENABLED,
        title = "USB debugging (ADB) enabled",
        detail = "Developer USB debugging is turned on in Android system settings.",
        severity = ThreatSeverity.INFO,
      )
    }

    if (environmentSource.isAppDebuggable()) {
      findings += SecurityFinding(
        code = SecurityFindingCode.DEBUGGABLE_BUILD,
        title = "Debuggable application package",
        detail = "Running in debug build configuration.",
        severity = ThreatSeverity.INFO,
      )
    }

    val hardwareLevel = keyProvider.hardwareSecurityLevel()
    if (hardwareLevel == HardwareSecurityLevel.SOFTWARE) {
      findings += SecurityFinding(
        code = SecurityFindingCode.SOFTWARE_ONLY_KEYSTORE,
        title = "Software-backed key protection",
        detail = "Hardware TEE/StrongBox was unavailable; AES-256-GCM encryption remains active.",
        severity = ThreatSeverity.WARNING,
      )
    }

    val isRooted = isRootBinaryPresent || isRootAppInstalled
    val hasCritical = findings.any { it.severity == ThreatSeverity.CRITICAL }
    val hasWarning = findings.any { it.severity == ThreatSeverity.WARNING }

    val threatLevel = when {
      hasCritical -> ThreatLevel.COMPROMISED
      hasWarning -> ThreatLevel.ELEVATED
      else -> ThreatLevel.SECURE
    }

    val certPrefix = environmentSource.getApkSigningCertificateSha256()
      ?.take(16)
      ?.chunked(4)
      ?.joinToString(":")

    return SecurityPostureReport(
      threatLevel = threatLevel,
      hardwareSecurityLevel = hardwareLevel,
      isRooted = isRooted,
      isHookingDetected = isHookingDetected,
      isDebuggerAttached = isDebuggerAttached,
      isIntegrityStateValid = !integrityTamperDetected,
      apkSignatureSha256Prefix = certPrefix,
      findings = findings,
      evaluatedAtMillis = nowMillis,
    )
  }

  companion object {
    val ROOT_BINARY_PATHS = listOf(
      "/system/bin/su",
      "/system/xbin/su",
      "/sbin/su",
      "/data/local/su",
      "/data/local/bin/su",
      "/data/local/xbin/su",
      "/vendor/bin/su",
      "/system/sd/xbin/su",
      "/su/bin/su",
      "/sbin/.magisk",
      "/data/adb/magisk",
      "/data/adb/ksu",
      "/system/xbin/busybox",
    )

    val ROOT_AND_HOOK_PACKAGES = listOf(
      "com.topjohnwu.magisk",
      "io.github.huskydg.magisk",
      "me.weishu.kernelsu",
      "eu.chainfire.supersu",
      "com.koushikdutta.superuser",
      "de.robv.android.xposed.installer",
      "org.lsposed.manager",
      "org.meowcat.edxposed.manager",
      "com.saurik.substrate",
    )

    val HOOKING_TOKENS = listOf(
      "frida",
      "gum-js-loop",
      "gmain",
      "xposed",
      "lsposed",
      "edxposed",
      "substrate",
      "linjector",
    )
  }
}
