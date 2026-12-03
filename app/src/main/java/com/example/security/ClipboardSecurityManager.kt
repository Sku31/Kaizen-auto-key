package com.example.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Copies OTP codes marked as sensitive (hiding them from Android 13+ clipboard previews)
 * and automatically clears the clipboard after a configurable delay.
 */
class ClipboardSecurityManager(
  private val context: Context,
  private val scope: CoroutineScope,
) {
  private var clearJob: Job? = null
  @Volatile
  private var lastCopiedCode: String? = null

  fun copyOtpCode(
    code: String,
    clearAfterSeconds: Int,
    onCleared: () -> Unit = {},
  ) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText("Kaizen OTP", code)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      clip.description.extras = PersistableBundle().apply {
        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
      }
    }
    clipboard.setPrimaryClip(clip)
    lastCopiedCode = code

    clearJob?.cancel()
    if (clearAfterSeconds > 0) {
      clearJob = scope.launch {
        delay(clearAfterSeconds * 1000L)
        clearIfUnchanged(clipboard, code)
        onCleared()
      }
    }
  }

  private fun clearIfUnchanged(clipboard: ClipboardManager, expectedCode: String) {
    val currentText = runCatching {
      clipboard.primaryClip?.getItemAt(0)?.text?.toString()
    }.getOrNull()
    if (currentText == expectedCode || lastCopiedCode == expectedCode) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching { clipboard.clearPrimaryClip() }
      } else {
        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
      }
      lastCopiedCode = null
    }
  }
}
