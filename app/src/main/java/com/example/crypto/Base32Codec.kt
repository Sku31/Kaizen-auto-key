package com.example.crypto

/**
 * RFC 4648 Base32 codec for OTP shared secrets.
 * Never logs or exposes raw secret values in error messages.
 */
object Base32Codec {
  private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
  private val DECODE_TABLE = IntArray(128) { -1 }.apply {
    ALPHABET.forEachIndexed { index, ch ->
      this[ch.code] = index
      this[ch.lowercaseChar().code] = index
    }
  }

  /**
   * Normalizes a user-supplied Base32 string by removing whitespace/hyphens and uppercasing.
   */
  fun normalize(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      if (ch.isWhitespace() || ch == '-') continue
      sb.append(ch.uppercaseChar())
    }
    return sb.toString()
  }

  /**
   * Validates whether [input] is a syntactically valid non-empty Base32 secret that decodes
   * to at least [minBytes] bytes (default 1 byte; standard OTP keys are typically >= 10 bytes).
   */
  fun isValid(input: String, minBytes: Int = 1): Boolean {
    return runCatching { decode(input).size >= minBytes }.getOrDefault(false)
  }

  /**
   * Decodes an RFC 4648 Base32 string into raw secret bytes.
   * Throws [IllegalArgumentException] without echoing the secret if invalid.
   */
  fun decode(input: String): ByteArray {
    val cleaned = normalize(input).trimEnd('=')
    if (cleaned.isEmpty()) {
      throw IllegalArgumentException("Base32 secret must not be empty")
    }

    val out = ByteArray((cleaned.length * 5) / 8)
    var buffer = 0
    var bitsLeft = 0
    var outIndex = 0

    for (ch in cleaned) {
      val code = ch.code
      val value = if (code in 0..127) DECODE_TABLE[code] else -1
      if (value < 0) {
        throw IllegalArgumentException("Base32 secret contains invalid characters")
      }
      buffer = (buffer shl 5) or value
      bitsLeft += 5
      if (bitsLeft >= 8) {
        bitsLeft -= 8
        if (outIndex < out.size) {
          out[outIndex++] = ((buffer ushr bitsLeft) and 0xFF).toByte()
        }
      }
    }

    if (outIndex == 0) {
      throw IllegalArgumentException("Base32 secret is too short to decode")
    }
    return if (outIndex == out.size) out else out.copyOf(outIndex)
  }

  /**
   * Encodes raw bytes into RFC 4648 Base32 (without padding, matching standard otpauth URIs).
   */
  fun encode(data: ByteArray): String {
    if (data.isEmpty()) return ""
    val sb = StringBuilder(((data.size * 8) + 4) / 5)
    var buffer = 0
    var bitsLeft = 0

    for (byte in data) {
      buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
      bitsLeft += 8
      while (bitsLeft >= 5) {
        bitsLeft -= 5
        sb.append(ALPHABET[(buffer ushr bitsLeft) and 0x1F])
      }
    }
    if (bitsLeft > 0) {
      sb.append(ALPHABET[(buffer shl (5 - bitsLeft)) and 0x1F])
    }
    return sb.toString()
  }
}
