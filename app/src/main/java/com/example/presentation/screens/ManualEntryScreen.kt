package com.example.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.crypto.Base32Codec
import com.example.crypto.OtpEngine
import com.example.domain.model.AccountCategory
import com.example.domain.model.HashAlgorithm
import com.example.domain.model.OtpAccountDraft
import com.example.domain.model.OtpAuthUriParser
import com.example.domain.model.OtpType
import com.example.presentation.components.AvailableBrandIcons
import com.example.presentation.components.CountdownRing
import com.example.presentation.components.ServiceBrandIcon
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OtpCodeTextStyle
import com.example.ui.theme.SecurityEmerald
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualEntryScreen(
  prefilledUri: String?,
  onBack: () -> Unit,
  onSaveAccount: (OtpAccountDraft, () -> Unit, (String) -> Unit) -> Unit,
) {
  val clipboardManager = LocalClipboardManager.current

  var issuer by remember { mutableStateOf("") }
  var accountName by remember { mutableStateOf("") }
  var secretInput by remember { mutableStateOf("") }
  var secretVisible by remember { mutableStateOf(false) }
  var otpType by remember { mutableStateOf(OtpType.TOTP) }
  var algorithm by remember { mutableStateOf(HashAlgorithm.SHA1) }
  var digits by remember { mutableIntStateOf(6) }
  var periodText by remember { mutableStateOf("30") }
  var counterText by remember { mutableStateOf("0") }
  var category by remember { mutableStateOf(AccountCategory.DEVELOPER) }
  var iconKey by remember { mutableStateOf("github") }
  var errorText by remember { mutableStateOf<String?>(null) }
  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

  fun applyUri(uriString: String) {
    OtpAuthUriParser.parse(uriString).fold(
      onSuccess = { parsed ->
        issuer = parsed.issuer
        accountName = parsed.accountName
        secretInput = parsed.base32Secret
        otpType = parsed.type
        algorithm = parsed.algorithm
        digits = parsed.digits
        periodText = parsed.period.toString()
        counterText = parsed.counter.toString()
        category = parsed.category
        iconKey = parsed.iconKey
        errorText = null
      },
      onFailure = { err ->
        errorText = err.message ?: "Invalid otpauth:// URI"
      },
    )
  }

  LaunchedEffect(prefilledUri) {
    if (!prefilledUri.isNullOrBlank()) {
      applyUri(prefilledUri)
    }
  }

  LaunchedEffect(Unit) {
    while (true) {
      nowMillis = System.currentTimeMillis()
      delay(500L)
    }
  }

  val periodInt = periodText.toIntOrNull()?.coerceIn(1, 300) ?: 30
  val counterLong = counterText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
  val isSecretValid = remember(secretInput) {
    Base32Codec.isValid(secretInput)
  }

  val livePreviewCode = remember(secretInput, otpType, algorithm, digits, periodInt, counterLong, nowMillis / 1000L) {
    if (!isSecretValid) {
      null
    } else {
      runCatching {
        val secretBytes = Base32Codec.decode(secretInput)
        try {
          val raw = if (otpType == OtpType.TOTP) {
            OtpEngine.generateTotp(
              secret = secretBytes,
              epochSeconds = nowMillis / 1000L,
              periodSeconds = periodInt,
              digits = digits,
              algorithm = algorithm,
            )
          } else {
            OtpEngine.generateHotp(
              secret = secretBytes,
              counter = counterLong,
              digits = digits,
              algorithm = algorithm,
            )
          }
          OtpEngine.formatCode(raw)
        } finally {
          secretBytes.fill(0)
        }
      }.getOrNull()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Enter Setup Key") },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("manual_entry_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 600.dp)
          .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Quick paste otpauth:// URI button
        OutlinedButton(
          onClick = {
            val clip = clipboardManager.getText()?.text?.trim().orEmpty()
            if (clip.startsWith("otpauth://", ignoreCase = true)) {
              applyUri(clip)
            } else if (clip.isNotBlank()) {
              secretInput = Base32Codec.normalize(clip)
              errorText = null
            } else {
              errorText = "Clipboard is empty"
            }
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("paste_uri_or_secret_button"),
        ) {
          Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Paste otpauth:// URI or Base32 key")
        }

        // Live preview card when secret is valid
        if (livePreviewCode != null) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, SecurityEmerald.copy(alpha = 0.55f)),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              ServiceBrandIcon(
                iconKey = iconKey,
                issuer = issuer.ifBlank { "Account" },
                size = 42.dp,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = SecurityEmerald,
                    modifier = Modifier.size(15.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = "Live code preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = SecurityEmerald,
                  )
                }
                Text(
                  text = livePreviewCode,
                  style = OtpCodeTextStyle,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.testTag("manual_live_code_preview"),
                )
              }
              if (otpType == OtpType.TOTP) {
                CountdownRing(
                  remainingSeconds = OtpEngine.remainingSeconds(nowMillis, periodInt),
                  progress = OtpEngine.remainingProgress(nowMillis, periodInt),
                )
              }
            }
          }
        }

        OutlinedTextField(
          value = issuer,
          onValueChange = {
            issuer = it
            iconKey = OtpAuthUriParser.inferIconKey(it)
            category = OtpAuthUriParser.inferCategory(it)
          },
          label = { Text("Service / Issuer (e.g. GitHub, Google)") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("manual_issuer_input"),
        )

        OutlinedTextField(
          value = accountName,
          onValueChange = { accountName = it },
          label = { Text("Account / Email / Username") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("manual_account_name_input"),
        )

        OutlinedTextField(
          value = secretInput,
          onValueChange = {
            if (it.trim().startsWith("otpauth://", ignoreCase = true)) {
              applyUri(it)
            } else {
              secretInput = it
              errorText = null
            }
          },
          label = { Text("Base32 Setup Key") },
          placeholder = { Text("JBSW Y3DP EHPK 3PXP") },
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
          visualTransformation = if (secretVisible) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { secretVisible = !secretVisible }) {
              Icon(
                imageVector = if (secretVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (secretVisible) "Hide secret key" else "Show secret key",
              )
            }
          },
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
          supportingText = {
            Text(
              text = when {
                secretInput.isBlank() -> "Spaces and hyphens are ignored automatically"
                isSecretValid -> "Valid Base32 key"
                else -> "Key must use Base32 characters (A-Z, 2-7)"
              },
              color = when {
                secretInput.isBlank() -> MaterialTheme.colorScheme.onSurfaceVariant
                isSecretValid -> SecurityEmerald
                else -> MaterialTheme.colorScheme.error
              },
            )
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("manual_secret_input"),
        )

        // Protocol selector: TOTP / HOTP
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Protocol", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OtpType.entries.forEach { type ->
              FilterChip(
                selected = otpType == type,
                onClick = { otpType = type },
                label = { Text(if (type == OtpType.TOTP) "TOTP (Time-based)" else "HOTP (Counter-based)") },
                modifier = Modifier.testTag("type_chip_${type.name.lowercase()}"),
              )
            }
          }
        }

        // Digits selector: 6, 7, 8
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Code Digits", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(6, 7, 8).forEach { count ->
              FilterChip(
                selected = digits == count,
                onClick = { digits = count },
                label = { Text("$count digits") },
                modifier = Modifier.testTag("digits_chip_$count"),
              )
            }
          }
        }

        // Algorithm selector: SHA-1, SHA-256, SHA-512
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Hash Algorithm", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HashAlgorithm.entries.forEach { algo ->
              FilterChip(
                selected = algorithm == algo,
                onClick = { algorithm = algo },
                label = { Text(algo.displayLabel) },
                modifier = Modifier.testTag("algo_chip_${algo.name.lowercase()}"),
              )
            }
          }
        }

        // Period (TOTP) or Initial Counter (HOTP)
        if (otpType == OtpType.TOTP) {
          OutlinedTextField(
            value = periodText,
            onValueChange = { periodText = it.filter { ch -> ch.isDigit() }.take(3) },
            label = { Text("Period (seconds, default 30)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("manual_period_input"),
          )
        } else {
          OutlinedTextField(
            value = counterText,
            onValueChange = { counterText = it.filter { ch -> ch.isDigit() }.take(12) },
            label = { Text("Initial Counter (default 0)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("manual_counter_input"),
          )
        }

        // Category selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Category", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AccountCategory.entries.filter { it != AccountCategory.ALL }.forEach { cat ->
              FilterChip(
                selected = category == cat,
                onClick = { category = cat },
                label = { Text(cat.displayLabel) },
              )
            }
          }
        }

        // Brand icon picker
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Service Icon", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            AvailableBrandIcons.forEach { option ->
              val selected = iconKey == option.key
              Surface(
                modifier = Modifier
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { iconKey = option.key },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
              ) {
                Column(
                  modifier = Modifier.padding(8.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  ServiceBrandIcon(iconKey = option.key, issuer = option.label, size = 38.dp)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(option.label, style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        }

        if (errorText != null) {
          Text(
            text = errorText!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
          onClick = {
            if (!isSecretValid) {
              errorText = "Enter a valid Base32 setup key"
              return@Button
            }
            val parsedPeriod = periodText.toIntOrNull()
            if (otpType == OtpType.TOTP && (parsedPeriod == null || parsedPeriod !in 1..300)) {
              errorText = "TOTP period must be between 1 and 300 seconds"
              return@Button
            }
            val draft = OtpAccountDraft(
              issuer = issuer.trim().ifBlank { "Account" },
              accountName = accountName.trim().ifBlank { "default" },
              base32Secret = Base32Codec.normalize(secretInput),
              type = otpType,
              algorithm = algorithm,
              digits = digits,
              period = parsedPeriod ?: 30,
              counter = counterLong,
              category = category,
              iconKey = iconKey,
            )
            onSaveAccount(draft, { onBack() }, { err -> errorText = err })
          },
          enabled = isSecretValid,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("manual_save_button"),
        ) {
          Text("Save encrypted account", style = MaterialTheme.typography.labelLarge)
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }
}
