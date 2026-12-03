package com.example.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class BrandBadgeOption(
  val key: String,
  val label: String,
  val bgStart: Color,
  val bgEnd: Color,
  val contentColor: Color,
  val icon: ImageVector? = null,
  val monogram: String? = null,
)

val AvailableBrandIcons: List<BrandBadgeOption> = listOf(
  BrandBadgeOption("github", "GitHub", Color(0xFF1F2937), Color(0xFF0F172A), Color(0xFFF8FAFC), Icons.Rounded.Code),
  BrandBadgeOption("whatsapp", "WhatsApp", Color(0xFF22C55E), Color(0xFF15803D), Color(0xFFFFFFFF), Icons.AutoMirrored.Rounded.Chat),
  BrandBadgeOption("google", "Google", Color(0xFF2563EB), Color(0xFF1D4ED8), Color(0xFFFFFFFF), monogram = "G"),
  BrandBadgeOption("microsoft", "Microsoft", Color(0xFF0284C7), Color(0xFF0369A1), Color(0xFFFFFFFF), Icons.Rounded.Work),
  BrandBadgeOption("aws", "AWS", Color(0xFFF59E0B), Color(0xFFD97706), Color(0xFF0A101F), Icons.Rounded.Cloud),
  BrandBadgeOption("signal", "Signal", Color(0xFF2563EB), Color(0xFF1E40AF), Color(0xFFFFFFFF), Icons.Rounded.Lock),
  BrandBadgeOption("telegram", "Telegram", Color(0xFF0EA5E9), Color(0xFF0369A1), Color(0xFFFFFFFF), Icons.AutoMirrored.Rounded.Send),
  BrandBadgeOption("gitlab", "GitLab", Color(0xFFEA580C), Color(0xFFC2410C), Color(0xFFFFFFFF), Icons.Rounded.Terminal),
  BrandBadgeOption("proton", "Proton", Color(0xFF6D28D9), Color(0xFF4C1D95), Color(0xFFFFFFFF), Icons.Rounded.Shield),
  BrandBadgeOption("cloudflare", "Cloudflare", Color(0xFFF97316), Color(0xFFEA580C), Color(0xFFFFFFFF), Icons.Rounded.Dns),
  BrandBadgeOption("discord", "Discord", Color(0xFF4F46E5), Color(0xFF3730A3), Color(0xFFFFFFFF), Icons.Rounded.Forum),
  BrandBadgeOption("fastmail", "Mail", Color(0xFF0EA5E9), Color(0xFF0284C7), Color(0xFFFFFFFF), Icons.Rounded.AlternateEmail),
  BrandBadgeOption("stripe", "Finance", Color(0xFF059669), Color(0xFF047857), Color(0xFFFFFFFF), Icons.Rounded.AccountBalance),
  BrandBadgeOption("bitwarden", "Vault", Color(0xFF1D4ED8), Color(0xFF1E3A8A), Color(0xFFFFFFFF), Icons.Rounded.Security),
  BrandBadgeOption("shield", "Key", Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF38BDF8), Icons.Rounded.Key),
)

@Composable
fun ServiceBrandIcon(
  iconKey: String,
  issuer: String,
  modifier: Modifier = Modifier,
  size: Dp = 42.dp,
) {
  val match = AvailableBrandIcons.firstOrNull { it.key.equals(iconKey, ignoreCase = true) }
    ?: AvailableBrandIcons.firstOrNull { issuer.lowercase().contains(it.key) }

  val shape = RoundedCornerShape(12.dp)
  if (match != null) {
    Box(
      modifier = modifier
        .size(size)
        .clip(shape)
        .background(Brush.linearGradient(listOf(match.bgStart, match.bgEnd)))
        .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
      contentAlignment = Alignment.Center,
    ) {
      if (match.icon != null) {
        Icon(
          imageVector = match.icon,
          contentDescription = issuer,
          tint = match.contentColor,
          modifier = Modifier.size(size * 0.54f),
        )
      } else {
        Text(
          text = match.monogram ?: issuer.take(1).uppercase(),
          style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.44f).sp,
          ),
          color = match.contentColor,
        )
      }
    }
  } else {
    val letter = issuer.trim().firstOrNull()?.uppercase() ?: "K"
    Box(
      modifier = modifier
        .size(size)
        .clip(shape)
        .background(MaterialTheme.colorScheme.primaryContainer)
        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), shape),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = letter,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}
