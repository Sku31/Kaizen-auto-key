package com.example.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CountdownRing(
  remainingSeconds: Int,
  progress: Float,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
) {
  val targetColor = when {
    remainingSeconds <= 5 -> DangerCoral
    remainingSeconds <= 10 -> CautionAmber
    else -> MaterialTheme.colorScheme.primary
  }
  val ringColor by animateColorAsState(
    targetValue = targetColor,
    animationSpec = tween(durationMillis = 240),
    label = "countdown_ring_color",
  )
  val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

  Box(
    modifier = modifier
      .size(size)
      .semantics {
        contentDescription = "Expires in $remainingSeconds seconds"
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(size)) {
      val strokeWidth = 3.5.dp.toPx()
      val inset = strokeWidth / 2f
      val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
      val topLeft = Offset(inset, inset)

      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
      )

      drawArc(
        color = ringColor,
        startAngle = -90f,
        sweepAngle = 360f * progress.coerceIn(0f, 1f),
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
      )
    }

    Text(
      text = remainingSeconds.toString(),
      style = MaterialTheme.typography.labelMedium.copy(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
      ),
      color = ringColor,
    )
  }
}
