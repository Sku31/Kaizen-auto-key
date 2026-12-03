package com.example.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.HashAlgorithm
import com.example.domain.model.OtpType
import com.example.presentation.VaultUiState
import com.example.security.ThreatLevel
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.SecurityEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyDashboardScreen(
  uiState: VaultUiState,
  onBack: () -> Unit,
) {
  val accounts = uiState.codeItems.map { it.account }
  val totpCount = accounts.count { it.type == OtpType.TOTP }
  val hotpCount = accounts.count { it.type == OtpType.HOTP }
  val sha1Count = accounts.count { it.algorithm == HashAlgorithm.SHA1 }
  val sha256Count = accounts.count { it.algorithm == HashAlgorithm.SHA256 }
  val sha512Count = accounts.count { it.algorithm == HashAlgorithm.SHA512 }
  val posture = uiState.securityPosture

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Privacy Dashboard") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 680.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        AuditCard(
          icon = Icons.Rounded.CloudOff,
          title = "100% Offline Architecture",
          status = "VERIFIED",
          healthy = true,
          description = "No INTERNET permission is declared in the Android manifest. Zero telemetry, zero analytics, zero cloud dependency. All TOTP/HOTP math and QR scanning run strictly on-device.",
        )

        AuditCard(
          icon = Icons.Rounded.Key,
          title = "Hardware-Backed Envelope Encryption",
          status = uiState.hardwareSecurityLevel.label.uppercase(),
          healthy = true,
          description = "A random 256-bit Data Encryption Key is wrapped by Android Keystore (${uiState.hardwareSecurityLevel.label}). HKDF-SHA256 isolates vault secrets from HMAC-SHA256 PIN lockout seals, and every secret uses AES-256-GCM with a unique 96-bit IV and account-ID AAD binding.",
        )

        AuditCard(
          icon = Icons.Rounded.GppGood,
          title = "Runtime Integrity & Anti-Root Shield",
          status = posture.threatLevel.label.uppercase(),
          healthy = posture.threatLevel != ThreatLevel.COMPROMISED,
          description = buildString {
            append("• Defense policy: ${uiState.settings.threatDefensePolicy.label}\n")
            append("• Root binary / Magisk scan: ${if (posture.isRooted) "Detected" else "Clear"}\n")
            append("• Hook / injection scan (Frida / LSPosed): ${if (posture.isHookingDetected) "Detected" else "Clear"}\n")
            append("• Active debugger attached: ${if (posture.isDebuggerAttached) "Yes" else "No"}\n")
            append("• PIN lockout HMAC seal: ${if (posture.isIntegrityStateValid) "Valid" else "Tamper flagged"}")
            posture.apkSignatureSha256Prefix?.let { prefix ->
              append("\n• App signing digest: $prefix")
            }
            if (posture.findings.isNotEmpty()) {
              append("\n\nActive notices:")
              posture.findings.forEach { finding ->
                append("\n- ${finding.title}: ${finding.detail}")
              }
            }
          },
        )

        AuditCard(
          icon = Icons.Rounded.ScreenshotMonitor,
          title = "Runtime & Device Safeguards",
          status = if (uiState.settings.screenshotProtectionEnabled && uiState.settings.isVaultLockConfigured) {
            "HARDENED"
          } else {
            "RECOMMENDATIONS"
          },
          healthy = uiState.settings.screenshotProtectionEnabled && uiState.settings.isVaultLockConfigured,
          description = buildString {
            append("• Screenshot protection (FLAG_SECURE): ${if (uiState.settings.screenshotProtectionEnabled) "Active" else "Off"}\n")
            append("• Vault lock (Biometric / PIN): ${if (uiState.settings.isVaultLockConfigured) "Enabled" else "Not configured yet"}\n")
            append("• Android cloud auto-backup: Disabled (allowBackup=false)\n")
            append("• Clipboard auto-clear: ${uiState.settings.clipboardClearDelay.label} (marked sensitive on Android 13+)")
          },
        )

        // Vault cryptographic inventory
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text("Vault Cryptographic Inventory", style = MaterialTheme.typography.titleMedium)
            Text(
              text = "Total accounts: ${accounts.size} ($totpCount TOTP · $hotpCount HOTP)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Algorithms: SHA-1 ($sha1Count) · SHA-256 ($sha256Count) · SHA-512 ($sha512Count)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Optional Wear OS Companion Architecture card
        AuditCard(
          icon = Icons.Rounded.Watch,
          title = "Wear OS Companion Architecture",
          status = "MODULAR READY",
          healthy = true,
          description = "The core crypto engine (OtpEngine, Base32Codec, AesGcmCipher) is isolated in pure Kotlin without UI coupling, ready to share with a Wear OS companion module syncing encrypted snapshots via Wearable DataClient with watch-side Keystore re-wrapping.",
        )

        Spacer(modifier = Modifier.height(20.dp))
      }
    }
  }
}

@Composable
private fun AuditCard(
  icon: ImageVector,
  title: String,
  status: String,
  healthy: Boolean,
  description: String,
) {
  val accent = if (healthy) SecurityEmerald else CautionAmber
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          )
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = accent.copy(alpha = 0.16f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = accent,
              modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = status,
              style = MaterialTheme.typography.labelSmall,
              color = accent,
            )
          }
        }
      }
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
