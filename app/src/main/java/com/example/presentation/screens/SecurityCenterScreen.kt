package com.example.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ContentPasteOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.ClipboardClearDelay
import com.example.domain.model.SecuritySettings
import com.example.domain.model.ThemeMode
import com.example.security.BiometricAvailability
import com.example.security.HardwareSecurityLevel
import com.example.security.PinManager
import com.example.security.SecurityPostureReport
import com.example.security.ThreatDefensePolicy
import com.example.security.ThreatLevel
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.SecurityEmerald
import kotlin.math.roundToLong

@Composable
fun SecurityCenterScreen(
  settings: SecuritySettings,
  biometricAvailability: BiometricAvailability,
  isHardwareKeystoreBacked: Boolean,
  hardwareSecurityLevel: HardwareSecurityLevel = HardwareSecurityLevel.UNKNOWN,
  securityPosture: SecurityPostureReport = SecurityPostureReport(),
  onToggleBiometric: (Boolean) -> Unit,
  onSavePin: (String, () -> Unit, (String) -> Unit) -> Unit,
  onDisablePin: () -> Unit,
  onSelectAutoLock: (AutoLockTimeout) -> Unit,
  onToggleScreenshotProtection: (Boolean) -> Unit,
  onSelectClipboardDelay: (ClipboardClearDelay) -> Unit,
  onToggleShowNextCode: (Boolean) -> Unit,
  onChangeClockDrift: (Long) -> Unit,
  onSelectTheme: (ThemeMode) -> Unit,
  onSelectThreatDefensePolicy: (ThreatDefensePolicy) -> Unit = {},
  onRunIntegrityScan: () -> Unit = {},
  onOpenPrivacyDashboard: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showPinDialog by remember { mutableStateOf(false) }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 680.dp)
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column {
        Text(
          text = "Security",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Vault encryption, biometric lock, and device safeguards",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      // Vault Encryption Section
      SectionHeader("VAULT")
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, SecurityEmerald.copy(alpha = 0.45f)),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.EnhancedEncryption,
                contentDescription = null,
                tint = SecurityEmerald,
              )
            }
          }
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Vault Encrypted (${hardwareSecurityLevel.label})",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = if (isHardwareKeystoreBacked) {
                "Hardware Keystore + HKDF-SHA256 domain key separation protect all GitHub, WhatsApp, and cloud 2FA secrets at rest."
              } else {
                "AES-256-GCM authenticated encryption with HKDF-SHA256 domain isolation protects all stored secrets."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Runtime Shield & Anti-Bypass Section
      SectionHeader("RUNTIME SHIELD & ANTI-BYPASS")
      val shieldAccent = when (securityPosture.threatLevel) {
        ThreatLevel.SECURE -> SecurityEmerald
        ThreatLevel.ELEVATED -> CautionAmber
        ThreatLevel.COMPROMISED -> MaterialTheme.colorScheme.error
      }
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, shieldAccent.copy(alpha = 0.55f)),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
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
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = shieldAccent,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = "Anti-Root & Hook Shield",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text = securityPosture.summaryLabel,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = shieldAccent.copy(alpha = 0.16f),
            ) {
              Text(
                text = securityPosture.threatLevel.label,
                style = MaterialTheme.typography.labelSmall,
                color = shieldAccent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }

          Text(
            text = "Detects su/Magisk root binaries, Frida/Xposed/LSPosed hooks, active debuggers, and HMAC-protected PIN lockout tampering.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ThreatDefensePolicy.entries.forEach { policy ->
              FilterChip(
                selected = settings.threatDefensePolicy == policy,
                onClick = { onSelectThreatDefensePolicy(policy) },
                label = { Text(policy.label) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("shield_policy_${policy.name.lowercase()}"),
              )
            }
          }

          OutlinedButton(
            onClick = onRunIntegrityScan,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("run_integrity_scan_button"),
          ) {
            Text("Run Integrity Scan")
          }
        }
      }

      // Authentication Section
      SectionHeader("AUTHENTICATION")
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          SecurityToggleRow(
            icon = Icons.Rounded.Fingerprint,
            title = "Biometric unlock",
            subtitle = when (biometricAvailability) {
              BiometricAvailability.AVAILABLE -> "Use fingerprint or face unlock to access your vault"
              BiometricAvailability.NONE_ENROLLED -> "No biometrics enrolled in Android device settings"
              BiometricAvailability.UNAVAILABLE -> "Biometric hardware unavailable on this device"
            },
            checked = settings.biometricEnabled,
            onCheckedChange = onToggleBiometric,
            testTag = "switch_biometric_unlock",
          )

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { showPinDialog = true }
              .padding(horizontal = 16.dp, vertical = 14.dp)
              .testTag("pin_protection_row"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Pin,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Vault PIN protection",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
              Text(
                text = if (settings.pinEnabled) {
                  "PIN enabled (PBKDF2-SHA256). Tap to change or remove."
                } else {
                  "Add an optional 4-8 digit PIN fallback for unlocking"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = if (settings.pinEnabled) "Active" else "Set PIN",
              style = MaterialTheme.typography.labelMedium,
              color = if (settings.pinEnabled) SecurityEmerald else MaterialTheme.colorScheme.primary,
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          // Auto-lock pill selector
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.LockClock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = "Auto-lock after",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AutoLockTimeout.entries.forEach { option ->
                FilterChip(
                  selected = settings.autoLockTimeout == option,
                  onClick = { onSelectAutoLock(option) },
                  label = { Text(option.label) },
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.testTag("autolock_${option.name.lowercase()}"),
                )
              }
            }
          }
        }
      }

      // Device & Code Protections
      SectionHeader("DEVICE PROTECTION")
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          SecurityToggleRow(
            icon = Icons.Rounded.ScreenshotMonitor,
            title = "Prevent screenshots",
            subtitle = "Applies FLAG_SECURE to block screenshots, screen recording, and screen mirroring",
            checked = settings.screenshotProtectionEnabled,
            onCheckedChange = onToggleScreenshotProtection,
            testTag = "switch_flag_secure",
          )

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          SecurityToggleRow(
            icon = Icons.Rounded.Visibility,
            title = "Show upcoming code",
            subtitle = "Preview the next TOTP verification code on account cards",
            checked = settings.showNextCode,
            onCheckedChange = onToggleShowNextCode,
            testTag = "switch_show_next_code",
          )

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.ContentPasteOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = "Clear clipboard automatically",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ClipboardClearDelay.entries.forEach { delayOption ->
                FilterChip(
                  selected = settings.clipboardClearDelay == delayOption,
                  onClick = { onSelectClipboardDelay(delayOption) },
                  label = { Text(delayOption.label) },
                  shape = RoundedCornerShape(12.dp),
                )
              }
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          // Clock drift compensation
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.AccessTime,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = "Clock drift adjustment",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
              }
              Text(
                text = "${if (settings.clockDriftSeconds > 0) "+" else ""}${settings.clockDriftSeconds}s",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Slider(
              value = settings.clockDriftSeconds.toFloat(),
              onValueChange = { onChangeClockDrift(it.roundToLong()) },
              valueRange = -60f..60f,
              steps = 23,
            )
          }
        }
      }

      // Appearance
      SectionHeader("APPEARANCE")
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.DarkMode,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "Theme",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
              FilterChip(
                selected = settings.themeMode == mode,
                onClick = { onSelectTheme(mode) },
                label = { Text(mode.label) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("theme_${mode.name.lowercase()}"),
              )
            }
          }
        }
      }

      // Privacy Dashboard entry
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(20.dp))
          .clickable(onClick = onOpenPrivacyDashboard)
          .testTag("open_privacy_dashboard_button"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.PrivacyTip,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Privacy & Security Audit",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
              text = "Inspect offline guarantees, permissions, and Wear OS companion architecture",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(24.dp))
    }
  }

  if (showPinDialog) {
    PinConfigurationDialog(
      pinAlreadyEnabled = settings.pinEnabled,
      onDismiss = { showPinDialog = false },
      onSavePin = { pin, onDone, onError ->
        onSavePin(pin, {
          showPinDialog = false
          onDone()
        }, onError)
      },
      onDisablePin = {
        onDisablePin()
        showPinDialog = false
      },
    )
  }
}

@Composable
private fun SectionHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 4.dp),
  )
}

@Composable
private fun SecurityToggleRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(22.dp),
    )
    Spacer(modifier = Modifier.width(14.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun PinConfigurationDialog(
  pinAlreadyEnabled: Boolean,
  onDismiss: () -> Unit,
  onSavePin: (String, () -> Unit, (String) -> Unit) -> Unit,
  onDisablePin: () -> Unit,
) {
  var pin by remember { mutableStateOf("") }
  var confirmPin by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (pinAlreadyEnabled) "Manage Vault PIN" else "Create Vault PIN") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Enter a 4 to 8 digit numeric PIN. It is salted and hashed with PBKDF2-SHA256.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = pin,
          onValueChange = {
            pin = it.filter { ch -> ch.isDigit() }.take(PinManager.MAX_PIN_LENGTH)
            errorText = null
          },
          label = { Text("New PIN") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("dialog_pin_input"),
        )
        OutlinedTextField(
          value = confirmPin,
          onValueChange = {
            confirmPin = it.filter { ch -> ch.isDigit() }.take(PinManager.MAX_PIN_LENGTH)
            errorText = null
          },
          label = { Text("Confirm PIN") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("dialog_pin_confirm_input"),
        )
        if (errorText != null) {
          Text(
            text = errorText!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          when {
            pin.length < PinManager.MIN_PIN_LENGTH -> errorText = "PIN must be at least 4 digits"
            pin != confirmPin -> errorText = "PINs do not match"
            else -> onSavePin(pin, {}, { err -> errorText = err })
          }
        },
        modifier = Modifier.testTag("dialog_save_pin_button"),
      ) {
        Text("Save PIN")
      }
    },
    dismissButton = {
      Row {
        if (pinAlreadyEnabled) {
          TextButton(onClick = onDisablePin) {
            Text("Remove PIN", color = MaterialTheme.colorScheme.error)
          }
        }
        TextButton(onClick = onDismiss) {
          Text("Cancel")
        }
      }
    },
  )
}
