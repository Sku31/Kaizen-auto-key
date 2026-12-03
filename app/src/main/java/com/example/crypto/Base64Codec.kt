package com.example.crypto

/**
 * Pure-Kotlin RFC 4648 Base64 codec that works identically across Android API 24+ and JVM tests.
 */
object Base64Codec {
  private const val TABLE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
  private val REVERSE = IntArray(128) { -1 }.apply {
    TABLE.forEachIndexed { index, ch -> this[ch.code] = index }
  }

  fun encode(input: ByteArray): String {
    if (input.isEmpty()) return ""
    val out = StringBuilder(((input.size + 2) / 3) * 4)
    var i = 0
    while (i < input.size) {
      val b0 = input[i++].toInt() and 0xFF
      val hasB1 = i < input.size
      val b1 = if (hasB1) input[i++].toInt() and 0xFF else 0
      val hasB2 = i < input.size
      val b2 = if (hasB2) input[i++].toInt() and 0xFF else 0

      out.append(TABLE[b0 ushr 2])
      out.append(TABLE[((b0 and 0x03) shl 4) or (b1 ushr 4)])
      out.append(if (hasB1) TABLE[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
      out.append(if (hasB2) TABLE[b2 and 0x3F] else '=')
    }
    return out.toString()
  }

  fun decode(input: String): ByteArray {
    val clean = input.filter { !it.isWhitespace() }
    if (clean.isEmpty()) return ByteArray(0)
    require(clean.length % 4 == 0) { "Invalid Base64 length" }

    val padding = when {
      clean.endsWith("==") -> 2
      clean.endsWith("=") -> 1
      else -> 0
    }
    val outLen = (clean.length / 4) * 3 - padding
    val out = ByteArray(outLen)
    var outIdx = 0
    var i = 0
    while (i < clean.length) {
      val c0 = decodeChar(clean[i])
      val c1 = decodeChar(clean[i + 1])
      val c2 = if (clean[i + 2] == '=') 0 else decodeChar(clean[i + 2])
      val c3 = if (clean[i + 3] == '=') 0 else decodeChar(clean[i + 3])
      i += 4

      val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
      if (outIdx < outLen) out[outIdx++] = ((triple ushr 16) and 0xFF).toByte()
      if (outIdx < outLen) out[outIdx++] = ((triple ushr 8) and 0xFF).toByte()
      if (outIdx < outLen) out[outIdx++] = (triple and 0xFF).toByte()
    }
    return out
  }

  private fun decodeChar(ch: Char): Int {
    val code = ch.code
    val value = if (code in 0..127) REVERSE[code] else -1
    if (value < 0) throw IllegalArgumentException("Invalid Base64 character")
    return value
  }
}
