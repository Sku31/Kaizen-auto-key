package com.example.presentation.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.backup.EncryptedBackupManager
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.SecurityEmerald
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupCenterScreen(
  accountCount: Int,
  lastBackupTimestamp: Long,
  onCreateEncryptedBackup: suspend (String) -> Result<String>,
  onMarkBackupCompleted: () -> Unit,
  onRestoreBackup: (String, String, Boolean, (Result<Int>) -> Unit) -> Unit,
  onShowMessage: (String, Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var showExportDialog by remember { mutableStateOf(false) }
  var pendingExportJson by remember { mutableStateOf<String?>(null) }

  var pendingImportJson by remember { mutableStateOf<String?>(null) }
  var showImportDialog by remember { mutableStateOf(false) }

  val createDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri ->
    val payload = pendingExportJson
    pendingExportJson = null
    if (uri != null && payload != null) {
      scope.launch {
        runCatching {
          withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
              stream.write(payload.toByteArray(Charsets.UTF_8))
              stream.flush()
            } ?: error("Unable to open destination file")
          }
        }.onSuccess {
          onMarkBackupCompleted()
        }.onFailure { err ->
          onShowMessage(err.message ?: "Failed to save encrypted backup", true)
        }
      }
    }
  }

  val openDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      scope.launch {
        runCatching {
          withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
              it.readText()
            } ?: error("Unable to read selected backup file")
          }
        }.onSuccess { text ->
          pendingImportJson = text
          showImportDialog = true
        }.onFailure { err ->
          onShowMessage(err.message ?: "Could not read backup file", true)
        }
      }
    }
  }

  val lastBackupLabel = remember(lastBackupTimestamp) {
    if (lastBackupTimestamp <= 0L) {
      "No encrypted backup created yet"
    } else {
      val fmt = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
      "Last backup: ${fmt.format(Date(lastBackupTimestamp))}"
    }
  }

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
          text = "Backup Center",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Zero-knowledge password-protected encrypted export & restore",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      // Security Warning Banner
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.5f)),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = CautionAmber,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Encrypted export only — protect your passphrase",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
              text = "Kaizen never creates unencrypted backups. Every export uses PBKDF2-HMAC-SHA256 (310,000 iterations), AES-256-GCM authenticated encryption, and SHA-256 integrity checks. Store your passphrase safely offline.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Vault Backup Status Card
      Surface(
        modifier = Modifier.fillMaxWidth(),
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
          Surface(
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = SecurityEmerald,
              )
            }
          }
          Spacer(modifier = Modifier.width(14.dp))
          Column {
            Text(
              text = "$accountCount encrypted account${if (accountCount == 1) "" else "s"} in vault",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = lastBackupLabel,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Export Encrypted Backup Card
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("Export Encrypted Vault", style = MaterialTheme.typography.titleMedium)
          Text(
            text = "Creates a password-protected .kaizen.json file saved through Android's secure file picker with zero broad storage permissions.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(
            onClick = { showExportDialog = true },
            enabled = accountCount > 0,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("export_encrypted_backup_button"),
          ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Create Encrypted Backup")
          }
        }
      }

      // Restore Encrypted Backup Card
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("Restore Encrypted Vault", style = MaterialTheme.typography.titleMedium)
          Text(
            text = "Import a Kaizen encrypted backup file. Integrity hashes and AES-GCM authentication tags are verified before any account is added.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            onClick = {
              openDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("restore_encrypted_backup_button"),
          ) {
            Icon(Icons.Rounded.FileDownload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Import Encrypted Backup")
          }
        }
      }

      // QR Migration Note
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Rounded.QrCode2,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Single-Account QR Transfer",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
              text = "Need to move a single account to another device? Open the More menu (⋮) on any account card in your Vault and choose Transfer QR.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(24.dp))
    }
  }

  if (showExportDialog) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isEncrypting by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { if (!isEncrypting) showExportDialog = false },
      title = { Text("Encrypt Vault Backup") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Choose a strong passphrase (minimum ${EncryptedBackupManager.MIN_PASSWORD_LENGTH} characters). Anyone with both the file and passphrase can access your 2FA codes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = password,
            onValueChange = {
              password = it
              errorText = null
            },
            label = { Text("Backup passphrase") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("export_passphrase_input"),
          )
          OutlinedTextField(
            value = confirmPassword,
            onValueChange = {
              confirmPassword = it
              errorText = null
            },
            label = { Text("Confirm passphrase") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("export_passphrase_confirm_input"),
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
          enabled = !isEncrypting,
          onClick = {
            when {
              password.length < EncryptedBackupManager.MIN_PASSWORD_LENGTH ->
                errorText = "Passphrase must be at least ${EncryptedBackupManager.MIN_PASSWORD_LENGTH} characters"
              password != confirmPassword ->
                errorText = "Passphrases do not match"
              else -> {
                isEncrypting = true
                scope.launch {
                  val result = onCreateEncryptedBackup(password)
                  isEncrypting = false
                  result.fold(
                    onSuccess = { json ->
                      pendingExportJson = json
                      showExportDialog = false
                      val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                      createDocumentLauncher.launch("kaizen-vault-$stamp.kaizen.json")
                    },
                    onFailure = { err ->
                      errorText = err.message ?: "Encryption failed"
                    },
                  )
                }
              }
            }
          },
          modifier = Modifier.testTag("confirm_export_passphrase_button"),
        ) {
          Text(if (isEncrypting) "Encrypting..." else "Encrypt & Save")
        }
      },
      dismissButton = {
        TextButton(
          enabled = !isEncrypting,
          onClick = { showExportDialog = false },
        ) {
          Text("Cancel")
        }
      },
    )
  }

  if (showImportDialog && pendingImportJson != null) {
    var password by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isDecrypting by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = {
        if (!isDecrypting) {
          showImportDialog = false
          pendingImportJson = null
        }
      },
      title = { Text("Decrypt & Restore Vault") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Enter the passphrase used to encrypt this backup file.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = password,
            onValueChange = {
              password = it
              errorText = null
            },
            label = { Text("Backup passphrase") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("import_passphrase_input"),
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Checkbox(
              checked = replaceExisting,
              onCheckedChange = { replaceExisting = it },
            )
            Text(
              text = "Replace existing vault accounts",
              style = MaterialTheme.typography.bodySmall,
            )
          }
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
          enabled = !isDecrypting && password.isNotEmpty(),
          onClick = {
            val raw = pendingImportJson ?: return@Button
            isDecrypting = true
            onRestoreBackup(raw, password, replaceExisting) { result ->
              isDecrypting = false
              result.fold(
                onSuccess = {
                  showImportDialog = false
                  pendingImportJson = null
                },
                onFailure = { err ->
                  errorText = err.message ?: "Unable to decrypt backup"
                },
              )
            }
          },
          modifier = Modifier.testTag("confirm_import_passphrase_button"),
        ) {
          Text(if (isDecrypting) "Verifying..." else "Restore")
        }
      },
      dismissButton = {
        TextButton(
          enabled = !isDecrypting,
          onClick = {
            showImportDialog = false
            pendingImportJson = null
          },
        ) {
          Text("Cancel")
        }
      },
    )
  }
}
