package com.example.presentation.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.crypto.Base32Codec
import com.example.crypto.OtpEngine
import com.example.domain.model.OtpAccountDraft
import com.example.domain.model.OtpAuthUriParser
import com.example.domain.model.OtpType
import com.example.presentation.components.CountdownRing
import com.example.presentation.components.QrCodeScannerView
import com.example.presentation.components.ServiceBrandIcon
import com.example.scanner.QrCodeAnalyzer
import com.example.scanner.QrCodeGenerator
import com.example.ui.theme.OtpCodeTextStyle
import com.example.ui.theme.SecurityEmerald
import com.example.ui.theme.SkyCyan
import kotlinx.coroutines.delay

@Composable
fun QrScannerScreen(
  onBack: () -> Unit,
  onEnterManually: () -> Unit,
  onSaveAccount: (OtpAccountDraft, () -> Unit, (String) -> Unit) -> Unit,
) {
  val context = LocalContext.current

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED,
    )
  }
  var torchEnabled by remember { mutableStateOf(false) }
  var autoSaveOnScan by remember { mutableStateOf(false) }
  var activeAnalyzer by remember { mutableStateOf<QrCodeAnalyzer?>(null) }
  var scannedDraft by remember { mutableStateOf<OtpAccountDraft?>(null) }
  var scanError by remember { mutableStateOf<String?>(null) }
  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

  fun handleScannedPayload(rawPayload: String) {
    OtpAuthUriParser.parse(rawPayload).fold(
      onSuccess = { draft ->
        scanError = null
        if (autoSaveOnScan) {
          onSaveAccount(
            draft,
            { onBack() },
            { err ->
              scanError = err
              scannedDraft = draft
            },
          )
        } else {
          scannedDraft = draft
        }
      },
      onFailure = { err ->
        scanError = err.message ?: "QR code is not a valid otpauth:// 2FA token"
      },
    )
  }

  LaunchedEffect(scannedDraft) {
    while (scannedDraft != null) {
      nowMillis = System.currentTimeMillis()
      delay(250L)
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasCameraPermission = granted
  }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      runCatching {
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val source = ImageDecoder.createSource(context.contentResolver, uri)
          ImageDecoder.decodeBitmap(source).copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        } else {
          @Suppress("DEPRECATION")
          MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
        val decoded = QrCodeGenerator.decodeQrFromBitmap(bitmap)
          ?: throw IllegalArgumentException("No QR code found in the selected image")
        decoded
      }.onSuccess { payload ->
        handleScannedPayload(payload)
      }.onFailure { err ->
        scanError = err.message ?: "Could not decode 2FA QR image"
      }
    }
  }

  LaunchedEffect(Unit) {
    if (!hasCameraPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF050811)),
  ) {
    if (hasCameraPermission) {
      QrCodeScannerView(
        isScanningActive = scannedDraft == null,
        torchEnabled = torchEnabled,
        onQrPayloadDetected = ::handleScannedPayload,
        onAnalyzerReady = { activeAnalyzer = it },
        onCameraError = { err -> scanError = err },
        modifier = Modifier.fillMaxSize(),
      )
    } else if (scannedDraft == null) {
      Column(
        modifier = Modifier
          .align(Alignment.Center)
          .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(
          imageVector = Icons.Rounded.QrCodeScanner,
          contentDescription = null,
          tint = SkyCyan,
          modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = "Camera access needed for QR scanning",
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Camera frames are analyzed strictly offline with ZXing and never stored or transmitted.",
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFF94A3B8),
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
          onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
          modifier = Modifier.testTag("request_camera_permission_button"),
        ) {
          Text("Grant camera permission")
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
        ) {
          Icon(Icons.Rounded.Image, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Import QR image instead")
        }
      }
    }

    // Top bar overlay
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Surface(
        shape = CircleShape,
        color = Color(0xAA0A101F),
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.testTag("scanner_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = Color.White,
          )
        }
      }

      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = "Scan 2FA QR Code",
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
        )
        if (hasCameraPermission && scannedDraft == null) {
          FilterChip(
            selected = autoSaveOnScan,
            onClick = { autoSaveOnScan = !autoSaveOnScan },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
              )
            },
            label = {
              Text(
                text = if (autoSaveOnScan) "Auto-save: ON" else "Review before save",
                style = MaterialTheme.typography.labelSmall,
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              containerColor = Color(0xAA0A101F),
              labelColor = Color(0xFFE2E8F0),
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            modifier = Modifier.testTag("scanner_autosave_chip"),
          )
        }
      }

      if (hasCameraPermission && scannedDraft == null) {
        Surface(
          shape = CircleShape,
          color = Color(0xAA0A101F),
        ) {
          IconButton(
            onClick = { torchEnabled = !torchEnabled },
            modifier = Modifier.testTag("scanner_torch_button"),
          ) {
            Icon(
              imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
              contentDescription = "Toggle flashlight",
              tint = if (torchEnabled) SkyCyan else Color.White,
            )
          }
        }
      } else {
        Spacer(modifier = Modifier.size(48.dp))
      }
    }

    // Bottom actions OR live auto-configured TOTP confirmation card
    val draft = scannedDraft
    if (draft != null) {
      val previewCode = remember(draft, nowMillis / 1000L) {
        val secretBytes = Base32Codec.decode(draft.base32Secret)
        try {
          if (draft.type == OtpType.TOTP) {
            OtpEngine.formatCode(
              OtpEngine.generateTotp(
                secret = secretBytes,
                epochSeconds = nowMillis / 1000L,
                periodSeconds = draft.period,
                digits = draft.digits,
                algorithm = draft.algorithm,
              ),
            )
          } else {
            OtpEngine.formatCode(
              OtpEngine.generateHotp(
                secret = secretBytes,
                counter = draft.counter,
                digits = draft.digits,
                algorithm = draft.algorithm,
              ),
            )
          }
        } finally {
          secretBytes.fill(0)
        }
      }

      Surface(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, SecurityEmerald.copy(alpha = 0.6f)),
      ) {
        Column(modifier = Modifier.padding(20.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = SecurityEmerald,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "${draft.type.name} automatically configured",
              style = MaterialTheme.typography.labelLarge,
              color = SecurityEmerald,
            )
          }
          Spacer(modifier = Modifier.height(14.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            ServiceBrandIcon(iconKey = draft.iconKey, issuer = draft.issuer, size = 44.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(text = draft.issuer, style = MaterialTheme.typography.titleMedium)
              Text(
                text = draft.accountName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (draft.type == OtpType.TOTP) {
              CountdownRing(
                remainingSeconds = OtpEngine.remainingSeconds(nowMillis, draft.period),
                progress = OtpEngine.remainingProgress(nowMillis, draft.period),
              )
            }
          }
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = previewCode,
            style = OtpCodeTextStyle,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${draft.algorithm.displayLabel} · ${draft.digits} digits · ${if (draft.type == OtpType.TOTP) "${draft.period}s period" else "Counter ${draft.counter}"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(18.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = {
                scannedDraft = null
                activeAnalyzer?.reset()
              },
              modifier = Modifier.weight(1f),
            ) {
              Text("Rescan")
            }
            Button(
              onClick = {
                onSaveAccount(
                  draft,
                  { onBack() },
                  { err -> scanError = err },
                )
              },
              modifier = Modifier
                .weight(1f)
                .testTag("scanner_confirm_save_button"),
            ) {
              Text("Save account")
            }
          }
        }
      }
    } else {
      Column(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (scanError != null) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = scanError!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
              )
              OutlinedButton(
                onClick = {
                  scanError = null
                  activeAnalyzer?.reset()
                },
              ) {
                Text("Retry")
              }
            }
          }
        }

        Text(
          text = "Point camera at a GitHub or standard otpauth:// QR code · Tap viewfinder to focus",
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFFCBD5E1),
          textAlign = TextAlign.Center,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("scanner_import_image_button"),
          ) {
            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("From Image")
          }
          Button(
            onClick = onEnterManually,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("scanner_manual_entry_button"),
          ) {
            Icon(Icons.Rounded.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Enter Key")
          }
        }
      }
    }
  }
}
