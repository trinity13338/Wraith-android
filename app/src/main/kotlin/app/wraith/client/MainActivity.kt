package app.wraith.client

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.wraith.client.ui.ACCENTS
import app.wraith.client.ui.AppModel
import app.wraith.client.ui.Backdrop
import app.wraith.client.ui.FloatingNav
import app.wraith.client.ui.HomeScreen
import app.wraith.client.ui.Host
import app.wraith.client.ui.Ic
import app.wraith.client.ui.LocalGlassPrism
import app.wraith.client.ui.LocalLiquidGlassBackdrop
import app.wraith.client.ui.NavItem
import app.wraith.client.ui.Overlays
import app.wraith.client.ui.PURPOSE_RESTORE
import app.wraith.client.ui.QrScanner
import app.wraith.client.ui.ServersScreen
import app.wraith.client.ui.SettingsScreen
import app.wraith.client.ui.StatsScreen
import app.wraith.client.ui.WraithTheme
import app.wraith.client.ui.liquidGlassSource
import app.wraith.client.ui.palette
import app.wraith.client.ui.W
import app.wraith.client.ui.rememberGlassAllowed
import app.wraith.client.ui.rememberLiquidGlassBackdrop
import java.io.File

class MainActivity : ComponentActivity(), Host {
    private val model: AppModel by viewModels()
    private var documentPurpose = 0
    private var exportData = ""
    private var scanning by mutableStateOf(false)
    private var refreshListening = false
    private val displayManager by lazy { getSystemService(DisplayManager::class.java) }
    private val refreshListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == currentDisplay()?.displayId) preferDisplayRefreshRate()
        }
    }

    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) CoreRouter.start(this) else model.toast(L.t("Разрешение VPN не выдано", "VPN permission not granted"))
    }
    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) model.importFile(uri, documentPurpose == PURPOSE_RESTORE) }
    private val createDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) model.task(L.t("Сохраняем…", "Saving…")) { contentResolver.openOutputStream(uri)!!.use { it.write(exportData.toByteArray()) }; exportData = ""; L.t("Сохранено", "Saved") }
    }
    private val videoPick = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) model.setVideo(uri) }
    private val photoPick = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) model.setPhoto(uri) }
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        preferDisplayRefreshRate()
        model.host = this
        scanning = savedInstanceState?.getBoolean("scanning") == true
        setContent {
            App(model) {
                if (scanning) QrScanner(this, onClose = { scanning = false }) { text ->
                    // A scan only fills the review sheet. The user must still press Add.
                    model.importText = text
                    scanning = false
                }
            }
        }
        if (model.storeError == null) {
            if (savedInstanceState == null) { model.onOpen(); model.handleIntent(intent) }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("scanning", scanning)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); model.handleIntent(intent) }
    private var warmed = false
    override fun onStart() { super.onStart(); warmed = XrayWarmService.Link.open(applicationContext) }
    override fun onStop() {
        if (warmed) try { applicationContext.unbindService(XrayWarmService.Link) } catch (_: IllegalArgumentException) {}
        warmed = false
        super.onStop()
    }
    override fun onResume() {
        super.onResume()
        preferDisplayRefreshRate()
        startRefreshListener()
        if (model.storeError == null) model.resumeUpdate()
    }
    override fun onPause() { stopRefreshListener(); super.onPause() }
    override fun onDestroy() {
        stopRefreshListener()
        if (model.host === this) model.host = null
        super.onDestroy()
    }

    private fun startRefreshListener() {
        if (refreshListening) return
        displayManager.registerDisplayListener(refreshListener, Handler(Looper.getMainLooper()))
        refreshListening = true
    }

    private fun stopRefreshListener() {
        if (!refreshListening) return
        displayManager.unregisterDisplayListener(refreshListener)
        refreshListening = false
    }

    @Suppress("DEPRECATION")
    private fun currentDisplay() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay

    /**
     * Ask the window scheduler for the fastest mode the current display supports. Android 15
     * defaults Views to its 60 Hz "Normal" frame-rate vote, so on API 35+ we also opt out of
     * adaptive-refresh power balancing, hand the decor view the display's maximum rate, and
     * re-apply that on resume and whenever the display/mode changes.
     */
    @Suppress("DEPRECATION")
    private fun preferDisplayRefreshRate() {
        val current = currentDisplay()
        val rate = current?.supportedModes?.maxOfOrNull { it.refreshRate } ?: return
        val attributes = window.attributes
        if (attributes.preferredRefreshRate != rate) {
            attributes.preferredRefreshRate = rate
            window.attributes = attributes
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.isFrameRatePowerSavingsBalanced = false
            val root = window.decorView
            if (root.requestedFrameRate != rate) root.requestedFrameRate = rate
        }
    }

    // ---- Host ------------------------------------------------------------------------------------
    override fun requestVpn(intent: Intent) = vpnPermission.launch(intent)
    override fun scanQr() { scanning = true }
    override fun openDocument(purpose: Int) { documentPurpose = purpose; openDoc.launch(arrayOf("*/*")) }
    override fun export(name: String, data: String) { exportData = data; createDoc.launch(name) }
    override fun pickVideo() = videoPick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    override fun pickPhoto() = photoPick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    override fun open(intent: Intent) { try { startActivity(intent) } catch (e: Exception) { model.error(e) } }
    override fun install(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        open(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun App(m: AppModel, scanner: @Composable () -> Unit) {
    if (m.storeError != null) {
        WraithTheme(palette(ACCENTS.getValue("sakura"), true)) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(L.t("Не удалось открыть зашифрованное хранилище. Данные сохранены; не очищайте приложение.", "Could not open the encrypted storage. Your data is kept; do not clear the app."), color = Color.White)
            }
        }
        return
    }
    val rev by m.revision.collectAsState()
    val status by Tunnel.status.collectAsState()
    val settings = remember(rev) { m.store.settings() }
    val accentKey = settings.optString("accent", "system")
    val accent = when (accentKey) {
        "photo" -> m.photoAccent ?: ACCENTS.getValue("sakura")
        "system" -> if (Build.VERSION.SDK_INT >= 31) Color(m.ctx.getColor(android.R.color.system_accent1_200)) else ACCENTS.getValue("sakura")
        else -> ACCENTS[accentKey] ?: ACCENTS.getValue("sakura")
    }
    WraithTheme(palette(accent, settings.optBoolean("amoled"))) {
        BackHandler(m.inSettings || m.tab != 0 || m.pages.isNotEmpty()) { m.back() }
        val backgroundMode = m.backgroundMode(settings)
        val weatherVideo = backgroundMode in setOf("rain", "snow") &&
            settings.optString("weatherWallpaper") == "video"
        // Controls inside a screen float above the wallpaper. The navigation and messages float
        // above the whole page, so what scrolls under them is refracted too.
        val wallpaper = rememberLiquidGlassBackdrop()
        val page = rememberLiquidGlassBackdrop()
        // A TextureView video is not part of the Compose graphics layer: no glass over it.
        val glassActive = rememberGlassAllowed() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            backgroundMode != "video" && !weatherVideo
        val moving = backgroundMode in setOf("matrix", "space", "rain", "snow") && (backgroundMode == "space" || status.state == Tunnel.CONNECTED)
        CompositionLocalProvider(LocalGlassPrism provides moving) { Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(if (glassActive) Modifier.liquidGlassSource(page) else Modifier)) {
                val dim = settings.optDouble("bgDim", 0.35).toFloat()
                val blur = settings.optDouble("bgBlur", 0.0).toFloat()
                Box(Modifier.fillMaxSize().then(if (glassActive) Modifier.liquidGlassSource(wallpaper) else Modifier)) {
                    when (backgroundMode) {
                        "space" -> app.wraith.client.ui.Space(status.state == Tunnel.CONNECTED)
                        "matrix" -> {
                            Box(Modifier.fillMaxSize().background(Color.Black))
                            app.wraith.client.ui.MatrixRain(accent, status.state == Tunnel.CONNECTED)
                        }
                        "video" -> app.wraith.client.ui.VideoBackground(m, dim)
                        "rain", "snow" -> {
                            Box(Modifier.fillMaxSize().background(Color.Black))
                            when (settings.optString("weatherWallpaper")) {
                                "photo" -> m.photo?.let { app.wraith.client.ui.PhotoBackdrop(it, blur, dim) }
                                "video" -> if (m.hasVideo) app.wraith.client.ui.VideoBackground(m, dim)
                            }
                            if (status.state == Tunnel.CONNECTED) app.wraith.client.ui.Precipitation(snow = backgroundMode == "snow")
                        }
                        else -> Backdrop(m.photo.takeIf { backgroundMode == "photo" }, blur, dim, status.state)
                    }
                    // Lists and settings put headings straight on the wallpaper: calm it down there.
                    val veil by animateFloatAsState(if (m.inSettings || m.tab != 0) 0.25f else 0f, tween(260), label = "veil")
                    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = veil)) })
                }
                CompositionLocalProvider(LocalLiquidGlassBackdrop provides wallpaper.takeIf { glassActive }) {
                    val screen = if (m.inSettings) 10 + m.pages.size else m.tab
                    AnimatedContent(screen, transitionSpec = {
                        val forward = targetState > initialState
                        (fadeIn(tween(260)) + slideInHorizontally(tween(320)) { w -> if (forward) w / 8 else -w / 8 }) togetherWith
                            (fadeOut(tween(180)) + slideOutHorizontally(tween(320)) { w -> if (forward) -w / 10 else w / 10 })
                    }, label = "screen") { s ->
                        when {
                            s >= 10 -> SettingsScreen(m)
                            s == 1 -> ServersScreen(m)
                            s == 2 -> StatsScreen(m)
                            else -> HomeScreen(m)
                        }
                    }
                }
            }
            CompositionLocalProvider(LocalLiquidGlassBackdrop provides page.takeIf { glassActive }) {
                // Scroll edge effect: the page dissolves into the background under the floating bar.
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(140.dp).background(Brush.verticalGradient(0f to Color.Transparent, 1f to W.bg.copy(alpha = 0.8f))))
                Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp)) {
                    FloatingNav(
                        listOf(NavItem(Ic.Home, L.t("Главная", "Home")), NavItem(Ic.Globe, L.t("Серверы", "Servers")), NavItem(Ic.Bars, L.t("Статистика", "Stats"))),
                        m.tab, m.inSettings, { m.inSettings = false; m.pages.clear(); m.tab = it }, { if (m.inSettings) { m.pages.clear() } else m.openSettings() })
                }
                Overlays(m)
                scanner()
            }
        } }
    }
}
