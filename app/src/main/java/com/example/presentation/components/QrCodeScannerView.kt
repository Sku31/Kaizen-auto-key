package com.example.presentation.components

import android.view.MotionEvent
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.scanner.QrCodeAnalyzer
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SkyCyan
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Reusable CameraX + ZXing QR code scanner Compose UI component.
 *
 * - Binds CameraX [Preview] + [ImageAnalysis] (`STRATEGY_KEEP_ONLY_LATEST`) to lifecycle.
 * - Supports torch control, tap-to-focus metering, animated scan reticle, and main-thread payload delivery.
 * - Cleans up camera bindings and background analysis threads automatically on disposal.
 */
@Composable
fun QrCodeScannerView(
  isScanningActive: Boolean,
  torchEnabled: Boolean,
  onQrPayloadDetected: (String) -> Unit,
  modifier: Modifier = Modifier,
  viewfinderSize: Dp = 256.dp,
  onAnalyzerReady: (QrCodeAnalyzer) -> Unit = {},
  onCameraError: (String) -> Unit = {},
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val currentOnQrPayloadDetected by rememberUpdatedState(onQrPayloadDetected)
  val currentOnCameraError by rememberUpdatedState(onCameraError)
  val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

  var boundCamera by remember { mutableStateOf<Camera?>(null) }
  var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

  val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
  val analyzer = remember {
    QrCodeAnalyzer { payload ->
      mainExecutor.execute {
        currentOnQrPayloadDetected(payload)
      }
    }
  }

  LaunchedEffect(analyzer) {
    onAnalyzerReady(analyzer)
  }

  LaunchedEffect(isScanningActive) {
    analyzer.setPaused(!isScanningActive)
  }

  LaunchedEffect(torchEnabled, boundCamera) {
    runCatching {
      boundCamera?.cameraControl?.enableTorch(torchEnabled)
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      runCatching { boundProvider?.unbindAll() }
      analysisExecutor.shutdown()
    }
  }

  val laserProgress by rememberInfiniteTransition(label = "qr_laser").animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1900, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "qr_laser_progress",
  )

  Box(
    modifier = modifier
      .fillMaxSize()
      .semantics { contentDescription = "Live QR code camera viewfinder" }
      .testTag("qr_code_scanner_view"),
  ) {
    AndroidView(
      factory = { ctx ->
        PreviewView(ctx).apply {
          scaleType = PreviewView.ScaleType.FILL_CENTER
          implementationMode = PreviewView.ImplementationMode.COMPATIBLE

          setOnTouchListener { view, event ->
            if (event.action == MotionEvent.ACTION_UP) {
              val meteringPoint = meteringPointFactory.createPoint(event.x, event.y)
              val action = FocusMeteringAction.Builder(meteringPoint)
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build()
              runCatching { boundCamera?.cameraControl?.startFocusAndMetering(action) }
              view.performClick()
            }
            true
          }

          val providerFuture = ProcessCameraProvider.getInstance(ctx)
          providerFuture.addListener(
            {
              runCatching {
                val provider = providerFuture.get()
                boundProvider = provider

                val preview = Preview.Builder().build().also {
                  it.surfaceProvider = surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                  .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                  .build()
                  .also { it.setAnalyzer(analysisExecutor, analyzer) }

                provider.unbindAll()
                boundCamera = provider.bindToLifecycle(
                  lifecycleOwner,
                  CameraSelector.DEFAULT_BACK_CAMERA,
                  preview,
                  analysis,
                )
              }.onFailure { err ->
                currentOnCameraError(err.message ?: "Unable to start device camera")
              }
            },
            mainExecutor,
          )
        }
      },
      modifier = Modifier.fillMaxSize(),
    )

    // Translucent dark scrim outside the scanning window
    Canvas(modifier = Modifier.fillMaxSize()) {
      val boxSizePx = viewfinderSize.toPx()
      val left = (size.width - boxSizePx) / 2f
      val top = (size.height - boxSizePx) / 2f
      val cutoutPath = Path().apply {
        addRoundRect(
          RoundRect(
            rect = Rect(Offset(left, top), Size(boxSizePx, boxSizePx)),
            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
          ),
        )
      }
      clipPath(cutoutPath, clipOp = ClipOp.Difference) {
        drawRect(color = Color(0x99050811))
      }
    }

    // Electric cyan corner brackets + animated scan laser
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.size(viewfinderSize)) {
        val stroke = 4.dp.toPx()
        val corner = 38.dp.toPx()

        // Top-left
        drawLine(SkyCyan, Offset(0f, 0f), Offset(corner, 0f), stroke, StrokeCap.Round)
        drawLine(SkyCyan, Offset(0f, 0f), Offset(0f, corner), stroke, StrokeCap.Round)
        // Top-right
        drawLine(SkyCyan, Offset(size.width, 0f), Offset(size.width - corner, 0f), stroke, StrokeCap.Round)
        drawLine(SkyCyan, Offset(size.width, 0f), Offset(size.width, corner), stroke, StrokeCap.Round)
        // Bottom-left
        drawLine(SkyCyan, Offset(0f, size.height), Offset(corner, size.height), stroke, StrokeCap.Round)
        drawLine(SkyCyan, Offset(0f, size.height), Offset(0f, size.height - corner), stroke, StrokeCap.Round)
        // Bottom-right
        drawLine(SkyCyan, Offset(size.width, size.height), Offset(size.width - corner, size.height), stroke, StrokeCap.Round)
        drawLine(SkyCyan, Offset(size.width, size.height), Offset(size.width, size.height - corner), stroke, StrokeCap.Round)

        if (isScanningActive) {
          val padding = 16.dp.toPx()
          val yPos = padding + (size.height - padding * 2f) * laserProgress
          drawLine(
            brush = Brush.horizontalGradient(
              colors = listOf(Color.Transparent, ElectricBlue, SkyCyan, ElectricBlue, Color.Transparent),
            ),
            start = Offset(padding, yPos),
            end = Offset(size.width - padding, yPos),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round,
          )
        }
      }
    }
  }
}
