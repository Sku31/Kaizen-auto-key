package com.example.scanner

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 100% offline CameraX ImageAnalysis.Analyzer powered by ZXing for QR code detection.
 * Supports both standard and inverted (dark-mode) QR codes and never logs decoded payloads.
 */
class QrCodeAnalyzer(
  private val onQrCodeScanned: (String) -> Unit,
) : ImageAnalysis.Analyzer {

  private val reader = MultiFormatReader().apply {
    setHints(createQrHints())
  }

  private val hasDecoded = AtomicBoolean(false)
  private val isPaused = AtomicBoolean(false)

  fun reset() {
    hasDecoded.set(false)
    isPaused.set(false)
  }

  fun setPaused(paused: Boolean) {
    isPaused.set(paused)
  }

  override fun analyze(image: ImageProxy) {
    if (isPaused.get() || hasDecoded.get()) {
      image.close()
      return
    }

    try {
      val yPlane = image.planes.firstOrNull() ?: return
      val buffer = yPlane.buffer
      val data = ByteArray(buffer.remaining())
      buffer.get(data)

      val width = image.width
      val height = image.height
      val rowStride = yPlane.rowStride

      val luminanceBytes = if (rowStride == width) {
        data
      } else {
        ByteArray(width * height).also { compact ->
          for (row in 0 until height) {
            val srcOffset = row * rowStride
            val copyLen = minOf(width, data.size - srcOffset)
            if (copyLen > 0) {
              System.arraycopy(data, srcOffset, compact, row * width, copyLen)
            }
          }
        }
      }

      val decodedText = decodeLuminance(luminanceBytes, width, height, reader)
      if (!decodedText.isNullOrBlank() && hasDecoded.compareAndSet(false, true)) {
        onQrCodeScanned(decodedText)
      }
    } catch (_: Exception) {
      // No QR code found in this frame; keep scanning silently.
    } finally {
      reader.reset()
      image.close()
    }
  }

  companion object {
    internal fun createQrHints(): Map<DecodeHintType, Any> = mapOf(
      DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
      DecodeHintType.TRY_HARDER to true,
      DecodeHintType.ALSO_INVERTED to true,
    )

    /**
     * Pure-JVM ZXing luminance decoder used by CameraX frames and unit tests.
     * Tries [HybridBinarizer] first, then falls back to [GlobalHistogramBinarizer] for backlit screens.
     */
    fun decodeLuminance(
      luminanceBytes: ByteArray,
      width: Int,
      height: Int,
      reader: MultiFormatReader = MultiFormatReader().apply { setHints(createQrHints()) },
    ): String? {
      if (width <= 0 || height <= 0 || luminanceBytes.size < width * height) return null
      val source = PlanarYUVLuminanceSource(
        luminanceBytes,
        width,
        height,
        0,
        0,
        width,
        height,
        false,
      )

      val hybridResult = runCatching {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
      }.getOrNull()
      if (!hybridResult.isNullOrBlank()) return hybridResult

      reader.reset()
      return runCatching {
        reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
      }.getOrNull()
    }
  }
}
