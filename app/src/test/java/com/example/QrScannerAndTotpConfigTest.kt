package com.example

import com.example.crypto.Base32Codec
import com.example.crypto.OtpEngine
import com.example.domain.model.HashAlgorithm
import com.example.domain.model.OtpAuthUriParser
import com.example.domain.model.OtpType
import com.example.scanner.QrCodeAnalyzer
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrScannerAndTotpConfigTest {

  private fun renderLuminanceMatrix(
    content: String,
    size: Int = 280,
    invertedDarkMode: Boolean = false,
  ): ByteArray {
    val hints = mapOf(
      EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
      EncodeHintType.MARGIN to 4,
      EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    val blackByte = 20.toByte()
    val whiteByte = 235.toByte()
    val luminance = ByteArray(size * size)
    for (y in 0 until size) {
      val rowOffset = y * size
      for (x in 0 until size) {
        val isDarkModule = matrix.get(x, y)
        luminance[rowOffset + x] = if (invertedDarkMode) {
          if (isDarkModule) whiteByte else blackByte
        } else {
          if (isDarkModule) blackByte else whiteByte
        }
      }
    }
    return luminance
  }

  @Test
  fun `ZXing luminance decoder extracts GitHub TOTP URI and auto-configures RFC 6238 code`() {
    val githubUri =
      "otpauth://totp/GitHub:octocat?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&issuer=GitHub&algorithm=SHA1&digits=6&period=30"
    val luminance = renderLuminanceMatrix(githubUri, size = 280, invertedDarkMode = false)

    val decodedUri = QrCodeAnalyzer.decodeLuminance(luminance, 280, 280)
    assertEquals(githubUri, decodedUri)

    val draft = OtpAuthUriParser.parse(decodedUri!!).getOrThrow()
    assertEquals("GitHub", draft.issuer)
    assertEquals("octocat", draft.accountName)
    assertEquals(OtpType.TOTP, draft.type)
    assertEquals(HashAlgorithm.SHA1, draft.algorithm)
    assertEquals(6, draft.digits)
    assertEquals(30, draft.period)

    val secretBytes = Base32Codec.decode(draft.base32Secret)
    val code = OtpEngine.generateTotp(
      secret = secretBytes,
      epochSeconds = 59L,
      periodSeconds = draft.period,
      digits = draft.digits,
      algorithm = draft.algorithm,
    )
    assertEquals("287082", code)
  }

  @Test
  fun `ZXing luminance decoder handles inverted white-on-black dark mode QR codes`() {
    val sha256Uri =
      "otpauth://totp/Cloudflare:ops%40example.com?secret=JBSWY3DPEHPK3PXP&issuer=Cloudflare&algorithm=SHA256&digits=8&period=30"
    val invertedLuminance = renderLuminanceMatrix(sha256Uri, size = 300, invertedDarkMode = true)

    val decoded = QrCodeAnalyzer.decodeLuminance(invertedLuminance, 300, 300)
    assertEquals(sha256Uri, decoded)

    val draft = OtpAuthUriParser.parse(decoded!!).getOrThrow()
    assertEquals("Cloudflare", draft.issuer)
    assertEquals("ops@example.com", draft.accountName)
    assertEquals(HashAlgorithm.SHA256, draft.algorithm)
    assertEquals(8, draft.digits)
  }

  @Test
  fun `non-otpauth QR payload is rejected cleanly without crashing`() {
    val nonOtpUri = "https://github.com/login"
    val luminance = renderLuminanceMatrix(nonOtpUri, size = 240)
    val decoded = QrCodeAnalyzer.decodeLuminance(luminance, 240, 240)
    assertEquals(nonOtpUri, decoded)

    val parseResult = OtpAuthUriParser.parse(decoded!!)
    assertTrue(parseResult.isFailure)
  }

  @Test
  fun `empty or invalid luminance frame returns null safely`() {
    assertNull(QrCodeAnalyzer.decodeLuminance(ByteArray(0), 0, 0))
    assertNull(QrCodeAnalyzer.decodeLuminance(ByteArray(100), 10, 10))
  }
}
