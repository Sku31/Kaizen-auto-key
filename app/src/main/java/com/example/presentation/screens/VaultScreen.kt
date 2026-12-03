package com.example.presentation.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.AccountCategory
import com.example.domain.model.OtpAccount
import com.example.domain.model.OtpCodeItem
import com.example.presentation.VaultUiState
import com.example.presentation.components.AccountCard
import com.example.scanner.QrCodeGenerator
import com.example.security.ThreatLevel
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.SecurityEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
  uiState: VaultUiState,
  onSearchQueryChanged: (String) -> Unit,
  onCategorySelected: (AccountCategory) -> Unit,
  onToggleReorderMode: () -> Unit,
  onMoveAccount: (String, Int) -> Unit,
  onCopyCode: (OtpCodeItem) -> Unit,
  onHotpIncrement: (String) -> Unit,
  onLockNow: () -> Unit,
  onOpenAddSheet: () -> Unit,
  onNavigateScanQr: () -> Unit,
  onNavigateManualEntry: () -> Unit,
  onNavigateEditAccount: (String) -> Unit,
  onNavigateBackupCenter: () -> Unit,
  onNavigateSecurityCenter: () -> Unit = {},
  onDeleteAccount: (String) -> Unit,
  onRequestExportUri: suspend (String) -> String?,
  modifier: Modifier = Modifier,
) {
  var accountToDelete by remember { mutableStateOf<OtpAccount?>(null) }
  var qrExportAccount by remember { mutableStateOf<OtpAccount?>(null) }
  var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var reminderDismissed by remember { mutableStateOf(false) }

  LaunchedEffect(qrExportAccount) {
    val target = qrExportAccount
    qrBitmap = if (target != null) {
      val uri = onRequestExportUri(target.id)
      uri?.let { QrCodeGenerator.generateQrBitmap(it, sizePx = 560) }
    } else {
      null
    }
  }

  val filteredItems = uiState.filteredItems

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 680.dp)
        .fillMaxSize()
        .padding(horizontal = 16.dp),
    ) {
      // Top Dashboard Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF020A15),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
          ) {
            Image(
              painter = painterResource(id = R.drawable.kaizen_logo_icon),
              contentDescription = "Kaizen Authenticator logo",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "KAIZEN AUTHENTICATOR",
                style = MaterialTheme.typography.titleMedium.copy(
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 0.9.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
              )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Security dashboard",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = SecurityEmerald,
                    modifier = Modifier.size(12.dp),
                  )
                  Text(
                    text = "Offline · AES-256",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                  )
                }
              }
            }
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          if (uiState.codeItems.size > 1) {
            IconButton(
              onClick = onToggleReorderMode,
              modifier = Modifier.testTag("toggle_reorder_button"),
            ) {
              Icon(
                imageVector = if (uiState.isReorderMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                contentDescription = if (uiState.isReorderMode) "Done reordering" else "Reorder accounts",
                tint = if (uiState.isReorderMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          if (uiState.settings.isVaultLockConfigured) {
            IconButton(
              onClick = onLockNow,
              modifier = Modifier.testTag("lock_vault_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Lock vault now",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      if (uiState.codeItems.isNotEmpty()) {
        // Search Input
        OutlinedTextField(
          value = uiState.searchQuery,
          onValueChange = onSearchQueryChanged,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_search_input"),
          placeholder = {
            Text(
              text = "Search accounts or issuers",
              style = MaterialTheme.typography.bodyMedium,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          trailingIcon = {
            if (uiState.searchQuery.isNotEmpty()) {
              IconButton(onClick = { onSearchQueryChanged("") }) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Clear search",
                )
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
          ),
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Category filter chips
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AccountCategory.entries.forEach { category ->
            val selected = uiState.selectedCategory == category
            FilterChip(
              selected = selected,
              onClick = { onCategorySelected(category) },
              label = { Text(category.displayLabel, style = MaterialTheme.typography.labelMedium) },
              shape = RoundedCornerShape(12.dp),
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
              modifier = Modifier.testTag("category_chip_${category.name.lowercase()}"),
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
      }

      // Critical Runtime Shield banner (only when active root/hooking/tampering threat is detected)
      AnimatedVisibility(visible = uiState.securityPosture.threatLevel == ThreatLevel.COMPROMISED) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .testTag("runtime_threat_banner"),
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Shield,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Runtime Shield Alert",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = uiState.securityPosture.findings.firstOrNull()?.title
                  ?: "Active root, hook, or tamper signal detected.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            TextButton(onClick = onNavigateSecurityCenter) {
              Text("Review")
            }
          }
        }
      }

      // Backup reminder banner when due
      AnimatedVisibility(visible = uiState.isBackupReminderDue && !reminderDismissed) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.45f)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = null,
              tint = CautionAmber,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Encrypted backup recommended",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Export a password-protected vault copy to avoid losing 2FA access.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            TextButton(onClick = onNavigateBackupCenter) {
              Text("Backup")
            }
            IconButton(onClick = { reminderDismissed = true }) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Dismiss backup reminder",
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      if (uiState.codeItems.isEmpty()) {
        EmptyVaultOnboarding(
          onScanQr = onNavigateScanQr,
          onManualEntry = onNavigateManualEntry,
          modifier = Modifier.weight(1f),
        )
      } else if (filteredItems.isEmpty()) {
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(44.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "No matching accounts",
              style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Try another keyword or switch category filters.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .testTag("vault_accounts_list"),
          contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          itemsIndexed(
            items = filteredItems,
            key = { _, item -> item.account.id },
          ) { index, item ->
            AccountCard(
              item = item,
              isReorderMode = uiState.isReorderMode,
              canMoveUp = index > 0,
              canMoveDown = index < filteredItems.lastIndex,
              onCopyClick = { onCopyCode(item) },
              onHotpIncrement = { onHotpIncrement(item.account.id) },
              onEditClick = { onNavigateEditAccount(item.account.id) },
              onShowQrClick = { qrExportAccount = item.account },
              onDeleteRequest = { accountToDelete = item.account },
              onMoveUp = { onMoveAccount(item.account.id, -1) },
              onMoveDown = { onMoveAccount(item.account.id, 1) },
            )
          }
        }
      }
    }

    // Floating Add Account Action
    ExtendedFloatingActionButton(
      onClick = onOpenAddSheet,
      icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
      text = { Text("Add account", style = MaterialTheme.typography.labelLarge) },
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 18.dp, bottom = 18.dp)
        .testTag("add_account_fab"),
    )
  }

  // Delete confirmation dialog
  accountToDelete?.let { account ->
    AlertDialog(
      onDismissRequest = { accountToDelete = null },
      title = { Text("Delete ${account.issuer}?") },
      text = {
        Text(
          "This permanently removes the 2FA secret for ${account.accountName} from this device. Make sure you have recovery codes or another authenticator configured before deleting.",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteAccount(account.id)
            accountToDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_delete_account_button"),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { accountToDelete = null }) {
          Text("Cancel")
        }
      },
    )
  }

  // Single-account QR transfer dialog
  qrExportAccount?.let { account ->
    AlertDialog(
      onDismissRequest = { qrExportAccount = null },
      title = { Text("Transfer ${account.issuer}") },
      text = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "Scan this QR code with another trusted authenticator. Keep this screen private.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(14.dp))
          qrBitmap?.let { bmp ->
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = Color.White,
              modifier = Modifier.padding(4.dp),
            ) {
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "OTP transfer QR code for ${account.issuer}",
                modifier = Modifier
                  .size(220.dp)
                  .padding(10.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = account.accountName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      confirmButton = {
        TextButton(onClick = { qrExportAccount = null }) {
          Text("Done")
        }
      },
    )
  }
}

@Composable
private fun EmptyVaultOnboarding(
  onScanQr: () -> Unit,
  onManualEntry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .background(
              Brush.verticalGradient(
                listOf(
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  Color.Transparent,
                ),
              ),
            )
            .padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Image(
            painter = painterResource(id = R.drawable.kaizen_brand_banner),
            contentDescription = "Kaizen Secure Auth",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxWidth()
              .height(176.dp)
              .clip(RoundedCornerShape(16.dp)),
          )
          Spacer(modifier = Modifier.height(16.dp))
          Text(
            text = "Set up your first account",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Scan a 2FA QR code from GitHub, Google, AWS, or enter a Base32 setup key. Secrets are encrypted with Android Keystore and never leave your device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(20.dp))

          Button(
            onClick = onScanQr,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp)
              .testTag("empty_scan_qr_button"),
          ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
            Spacer(modifier = Modifier.width(10.dp))
            Text("Scan a QR code", style = MaterialTheme.typography.labelLarge)
          }

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedButton(
            onClick = onManualEntry,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp)
              .testTag("empty_manual_entry_button"),
          ) {
            Icon(Icons.Rounded.Keyboard, contentDescription = null)
            Spacer(modifier = Modifier.width(10.dp))
            Text("Enter a setup key", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }

    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Surface(
            modifier = Modifier.size(40.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Code,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "GitHub, WhatsApp & Messaging 2FA Ready",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Scan any GitHub, WhatsApp, Signal, Google, or cloud authenticator QR code. Secrets stay hardware-encrypted offline and protected by the Runtime Shield.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
