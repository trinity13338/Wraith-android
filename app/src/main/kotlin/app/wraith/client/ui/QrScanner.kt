package app.wraith.client.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.wraith.client.ImportParser
import app.wraith.client.L
import app.wraith.client.qrCameraDecoder
import app.wraith.client.readQrImage
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.CameraPreview
import com.journeyapps.barcodescanner.Size
import com.journeyapps.barcodescanner.camera.CenterCropStrategy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun QrScanner(activity: Activity, onClose: () -> Unit, onResult: (String) -> Unit) {
    val hasCamera = remember { activity.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val hasFlash = remember { activity.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) }
    var allowed by remember { mutableStateOf(false) }
    var openSettings by rememberSaveable { mutableStateOf(false) }
    var cameraFailed by remember { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var torch by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        openSettings = !granted && !activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        picking = false
        photo = uri
    }
    LifecycleResumeEffect(activity) {
        allowed = activity.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose { torch = false }
    }

    fun accept(raw: String?): Boolean {
        if (picking) return false
        val text = raw.orEmpty().trim { it.isWhitespace() || it == '\uFEFF' }
        if (ImportParser.readable(text)) {
            onResult(text)
            return true
        }
        error = L.t("Не удалось прочитать QR-код. Попробуйте другое фото или другой код.", "Could not read the QR code. Try another image or code.")
        return false
    }
    LaunchedEffect(photo) {
        val uri = photo ?: return@LaunchedEffect
        try {
            accept(withContext(Dispatchers.IO) { readQrImage(activity.contentResolver, uri) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = L.t("Не удалось открыть фото. Выберите изображение до 8 МБ.", "Could not open the image. Choose a picture up to 8 MB.")
        } finally {
            photo = null
        }
    }

    val busy = picking || photo != null
    val camera = hasCamera && allowed && !cameraFailed && !busy
    Dialog(onDismissRequest = onClose, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, securePolicy = SecureFlagPolicy.SecureOn
    )) {
        WithoutLiquidGlassBackdrop {
            Column(Modifier.fillMaxSize().background(W.bg).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(Ic.Close, L.t("Закрыть", "Close"), onClick = onClose)
                    Text(L.t("Сканировать QR-код", "Scan QR code"), Modifier.weight(1f).padding(horizontal = 12.dp), color = W.text, style = MaterialTheme.typography.titleMedium)
                    if (camera && hasFlash) IconBtn(Ic.Bolt, if (torch) L.t("Выключить фонарик", "Turn flash off") else L.t("Включить фонарик", "Turn flash on"),
                        tint = if (torch) W.onAccent else W.text, background = if (torch) W.accent else W.glass) { torch = !torch }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        busy -> CircularProgressIndicator(color = W.accent)
                        camera -> QrCamera(torch, onError = { cameraFailed = true; torch = false }, onRead = ::accept)
                        else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(when {
                                !hasCamera -> L.t("Выберите изображение с QR-кодом.", "Choose an image with a QR code.")
                                cameraFailed -> L.t("Камера недоступна. Закройте другие приложения, использующие камеру.", "Camera unavailable. Close other apps that use the camera.")
                                else -> L.t("Для сканирования нужен доступ к камере. Можно выбрать фото без этого разрешения.", "Allow camera access to scan a code, or pick a photo without granting access.")
                            }, color = W.muted, textAlign = TextAlign.Center)
                            if (hasCamera) Pill(when {
                                allowed -> L.t("Повторить", "Retry")
                                openSettings -> L.t("Открыть настройки", "Open settings")
                                else -> L.t("Включить камеру", "Enable camera")
                            }, Ic.Qr, filled = true) {
                                cameraFailed = false
                                error = null
                                if (!allowed) {
                                    if (openSettings) activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}")))
                                    else permission.launch(Manifest.permission.CAMERA)
                                }
                            }
                        }
                    }
                }
                val hint = error ?: if (camera) L.t("Поместите QR-код сервера или подписки целиком в рамку.", "Fit the entire server or subscription QR code inside the frame.") else null
                if (hint != null) Text(hint, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = if (error == null) W.muted else W.bad, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Pill(L.t("Выбрать фото", "Choose photo"), Ic.Image, modifier = Modifier.padding(vertical = 12.dp), enabled = !busy) {
                    error = null
                    picking = true
                    try { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    catch (_: Exception) {
                        picking = false
                        error = L.t("Не удалось открыть галерею.", "Could not open the photo picker.")
                    }
                }
            }
        }
    }
}

@Composable
private fun QrCamera(torch: Boolean, onError: () -> Unit, onRead: (String?) -> Boolean) {
    val context = LocalContext.current
    val preview = remember(context) {
        BarcodeView(context).apply {
            keepScreenOn = true
            isUseTextureView = true
            marginFraction = 0.02
            cameraSettings.isContinuousFocusEnabled = true
            // Avoid a low-resolution preview on short displays when the QR contains a long config.
            previewScalingStrategy = object : CenterCropStrategy() {
                override fun getScore(size: Size, desired: Size): Float {
                    val target = desired.width.coerceIn(960, 1080)
                    return super.getScore(size, Size(target, target))
                }
            }
            setDecoderFactory { qrCameraDecoder() }
            addStateListener(object : CameraPreview.StateListener {
                override fun cameraError(error: Exception) = onError()
                override fun previewSized() {}
                override fun previewStarted() {}
                override fun previewStopped() {}
                override fun cameraClosed() {}
            })
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        // Keep the preview square in landscape too. Leave more space around the guide for detection.
        AndroidView(modifier = Modifier.size(side), factory = { preview }, update = { it.setTorch(torch) })
        Box(Modifier.size(side * 0.86f).border(2.dp, Color.White, RoundedCornerShape(18.dp)))
    }
    LifecycleResumeEffect(preview) {
        preview.decodeContinuous { result -> if (onRead(result.text)) preview.stopDecoding() }
        preview.resume()
        onPauseOrDispose { preview.stopDecoding(); preview.pause() }
    }
}
