package com.example.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.OtpCodeItem
import com.example.domain.model.OtpType
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.OtpCodeTextStyle
import com.example.ui.theme.OtpNextCodeTextStyle

@Composable
fun AccountCard(
  item: OtpCodeItem,
  isReorderMode: Boolean,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onCopyClick: () -> Unit,
  onHotpIncrement: () -> Unit,
  onEditClick: () -> Unit,
  onShowQrClick: () -> Unit,
  onDeleteRequest: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  val urgentBorderColor by animateColorAsState(
    targetValue = when {
      item.account.type == OtpType.TOTP && item.remainingSeconds <= 5 -> DangerCoral.copy(alpha = 0.55f)
      item.account.type == OtpType.TOTP && item.remainingSeconds <= 10 -> CautionAmber.copy(alpha = 0.4f)
      else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    },
    animationSpec = tween(220),
    label = "card_border_color",
  )

  val codeColor by animateColorAsState(
    targetValue = when {
      item.account.type == OtpType.TOTP && item.remainingSeconds <= 5 -> DangerCoral
      else -> MaterialTheme.colorScheme.onSurface
    },
    animationSpec = tween(220),
    label = "code_text_color",
  )

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(20.dp))
      .clickable(enabled = !isReorderMode, onClick = onCopyClick)
      .testTag("account_card_${item.account.id}"),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, urgentBorderColor),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
      // Top row: Service icon, Issuer + Username, Countdown Ring / HOTP button + Overflow menu
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ServiceBrandIcon(
          iconKey = item.account.iconKey,
          issuer = item.account.issuer,
          size = 42.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = item.account.issuer,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (item.account.type == OtpType.HOTP) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
              ) {
                Text(
                  text = "HOTP #${item.account.counter}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
          Text(
            text = item.account.accountName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (isReorderMode) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = onMoveUp,
              enabled = canMoveUp,
              modifier = Modifier.testTag("move_up_${item.account.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ArrowUpward,
                contentDescription = "Move account up",
              )
            }
            IconButton(
              onClick = onMoveDown,
              enabled = canMoveDown,
              modifier = Modifier.testTag("move_down_${item.account.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = "Move account down",
              )
            }
          }
        } else {
          if (item.account.type == OtpType.TOTP) {
            CountdownRing(
              remainingSeconds = item.remainingSeconds,
              progress = item.progress,
              size = 38.dp,
            )
          } else {
            IconButton(
              onClick = onHotpIncrement,
              modifier = Modifier.testTag("hotp_next_${item.account.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Generate next HOTP code",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }

          Box {
            IconButton(
              onClick = { menuExpanded = true },
              modifier = Modifier.testTag("more_options_${item.account.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More options for ${item.account.issuer}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            DropdownMenu(
              expanded = menuExpanded,
              onDismissRequest = { menuExpanded = false },
            ) {
              DropdownMenuItem(
                text = { Text("Copy code") },
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                onClick = {
                  menuExpanded = false
                  onCopyClick()
                },
              )
              DropdownMenuItem(
                text = { Text("Edit account") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                  menuExpanded = false
                  onEditClick()
                },
              )
              DropdownMenuItem(
                text = { Text("Transfer QR") },
                leadingIcon = { Icon(Icons.Rounded.QrCode2, contentDescription = null) },
                onClick = {
                  menuExpanded = false
                  onShowQrClick()
                },
              )
              HorizontalDivider()
              DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                  Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                  )
                },
                onClick = {
                  menuExpanded = false
                  onDeleteRequest()
                },
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Bottom row: Large readable OTP code + expires subtitle on left; Next preview + Copy button on right
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = item.formattedCode,
            style = OtpCodeTextStyle,
            color = codeColor,
            modifier = Modifier.testTag("otp_code_${item.account.id}"),
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = if (item.account.type == OtpType.TOTP) {
              "Expires in ${item.remainingSeconds} seconds · ${item.account.algorithm.displayLabel}"
            } else {
              "Counter-based · ${item.account.algorithm.displayLabel}"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (item.nextFormattedCode != null) {
            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = "Next",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = item.nextFormattedCode,
                style = OtpNextCodeTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
          ) {
            IconButton(
              onClick = onCopyClick,
              modifier = Modifier
                .size(48.dp)
                .testTag("copy_code_${item.account.id}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy ${item.account.issuer} code",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
  }
}
