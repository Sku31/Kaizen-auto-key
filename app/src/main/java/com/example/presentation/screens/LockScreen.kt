package com.example.presentation.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.security.PinManager
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.KaizenObsidian
import com.example.ui.theme.SkyCyan

@Composable
fun LockScreen(
  biometricEnabled: Boolean,
  pinEnabled: Boolean,
  onTriggerBiometric: () -> Unit,
  onVerifyPin: (String, (Boolean, String?) -> Unit) -> Unit,
  modifier: Modifier = Modifier,
  biometricErrorMessage: String? = null,
  securityWarningMessage: String? = null,
) {
  var enteredPin by remember { mutableStateOf("") }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(biometricEnabled) {
    if (biometricEnabled) {
      onTriggerBiometric()
    }
  }

  val pulse = rememberInfiniteTransition(label = "lock_pulse").animateFloat(
    initialValue = 0.85f,
    targetValue = 1.15f,
    animationSpec = infiniteRepeatable(
      animation = tween(1800),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "lock_pulse_value",
  )

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(KaizenObsidian, Color(0xFF0A1428), KaizenObsidian),
        ),
      )
      .safeDrawingPadding(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 420.dp)
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Animated security halo
      Box(
        modifier = Modifier.size(112.dp),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val center = Offset(size.width / 2f, size.height / 2f)
          val baseRadius = size.minDimension * 0.34f
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(SkyCyan.copy(alpha = 0.28f), Color.Transparent),
              center = center,
              radius = baseRadius * 1.55f * pulse.value,
            ),
            radius = baseRadius * 1.55f * pulse.value,
            center = center,
          )
          drawCircle(
            color = ElectricBlue.copy(alpha = 0.35f),
            radius = baseRadius * 1.15f * pulse.value,
            center = center,
            style = Stroke(width = 1.5.dp.toPx()),
          )
        }
        Surface(
          modifier = Modifier.size(72.dp),
          shape = CircleShape,
          color = Color(0xFF020A15),
          border = BorderStroke(1.5.dp, SkyCyan.copy(alpha = 0.6f)),
        ) {
          Image(
            painter = painterResource(id = R.drawable.kaizen_logo_icon),
            contentDescription = "Kaizen Vault locked",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Text(
        text = "SECURE ACCESS",
        style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 2.4.sp),
        color = Color(0xFFF8FAFC),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Kaizen Authenticator Vault is encrypted and locked",
        style = MaterialTheme.typography.bodyMedium,
        color = Color(0xFF94A3B8),
        textAlign = TextAlign.Center,
      )

      if (!securityWarningMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
          modifier = Modifier.testTag("lock_security_warning"),
        ) {
          Text(
            text = securityWarningMessage,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFFCA5A5),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      if (pinEnabled) {
        Spacer(modifier = Modifier.height(24.dp))

        // Masked PIN indicators
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.testTag("pin_dots_row"),
        ) {
          val dotCount = maxOf(6, enteredPin.length)
          repeat(dotCount) { index ->
            val filled = index < enteredPin.length
            Surface(
              modifier = Modifier.size(14.dp),
              shape = CircleShape,
              color = if (filled) SkyCyan else Color.Transparent,
              border = BorderStroke(
                1.5.dp,
                if (filled) SkyCyan else Color(0xFF475569),
              ),
            ) {}
          }
        }

        if (errorMessage != null) {
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = errorMessage!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("pin_error_text"),
          )
        } else {
          Spacer(modifier = Modifier.height(28.dp))
        }

        // Clean numeric PIN pad
        val rows = listOf(
          listOf("1", "2", "3"),
          listOf("4", "5", "6"),
          listOf("7", "8", "9"),
        )
        Column(
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
              row.forEach { digit ->
                PinKeyButton(
                  label = digit,
                  onClick = {
                    if (enteredPin.length < PinManager.MAX_PIN_LENGTH) {
                      errorMessage = null
                      enteredPin += digit
                    }
                  },
                )
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Surface(
              modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .clickable(enabled = enteredPin.isNotEmpty()) {
                  if (enteredPin.isNotEmpty()) {
                    enteredPin = enteredPin.dropLast(1)
                    errorMessage = null
                  }
                }
                .testTag("pin_backspace"),
              shape = CircleShape,
              color = Color(0xFF10192D),
              border = BorderStroke(1.dp, Color(0xFF233250)),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.Backspace,
                  contentDescription = "Delete digit",
                  tint = Color(0xFFCBD5E1),
                )
              }
            }

            PinKeyButton(
              label = "0",
              onClick = {
                if (enteredPin.length < PinManager.MAX_PIN_LENGTH) {
                  errorMessage = null
                  enteredPin += "0"
                }
              },
            )

            Surface(
              modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .clickable(enabled = enteredPin.length >= PinManager.MIN_PIN_LENGTH) {
                  val candidate = enteredPin
                  onVerifyPin(candidate) { ok, err ->
                    if (!ok) {
                      enteredPin = ""
                      errorMessage = err ?: "Incorrect PIN"
                    }
                  }
                }
                .testTag("pin_submit"),
              shape = CircleShape,
              color = if (enteredPin.length >= PinManager.MIN_PIN_LENGTH) ElectricBlue else Color(0xFF10192D),
              border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = "Unlock with PIN",
                  tint = Color.White,
                )
              }
            }
          }
        }
      }

      if (biometricEnabled) {
        if (!biometricErrorMessage.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = biometricErrorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("biometric_error_text"),
          )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Button(
          onClick = onTriggerBiometric,
          shape = RoundedCornerShape(16.dp),
          colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("biometric_unlock_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Fingerprint,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = "Unlock with Biometrics",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

@Composable
private fun PinKeyButton(
  label: String,
  onClick: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .size(68.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
      .testTag("pin_key_$label"),
    shape = CircleShape,
    color = Color(0xFF10192D),
    border = BorderStroke(1.dp, Color(0xFF233250)),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        color = Color(0xFFF8FAFC),
      )
    }
  }
}
