package app.wraith.client.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import java.io.File

// TextureView participates in normal view composition, keeping the controls above the video.
private class FilmView(context: Context, private val file: File, private val failed: () -> Unit) :
    TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var ratio = 0f
    private var active = false
    init { surfaceTextureListener = this }

    fun start() {
        active = true
        surfaceTexture?.let { play(it) }
    }

    fun stop() {
        active = false
        release()
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = play(texture)

    private fun play(texture: SurfaceTexture) {
        if (!active || player != null) return
        try {
            surface = Surface(texture)
            val mp = MediaPlayer()
            player = mp
            mp.setSurface(surface)
            mp.setDataSource(file.absolutePath)
            mp.setVolume(0f, 0f)
            mp.isLooping = true
            mp.setOnVideoSizeChangedListener { _, w, h ->
                if (w > 0 && h > 0) { ratio = w.toFloat() / h; crop() }
            }
            mp.setOnPreparedListener {
                if (player === it) try { it.start() } catch (_: IllegalStateException) { fail() }
            }
            mp.setOnErrorListener { p, _, _ -> if (player === p) fail(); true }
            mp.prepareAsync()
        } catch (_: Exception) { fail() }
    }

    private fun crop() {
        if (ratio <= 0 || width <= 0 || height <= 0) return
        val k = ratio * height / width
        setTransform(Matrix().apply { setScale(maxOf(1f, k), maxOf(1f, 1f / k), width / 2f, height / 2f) })
    }

    private fun fail() { release(); failed() }
    private fun release() {
        player?.release()
        player = null
        surface?.release()
        surface = null
    }
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = crop()
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { release(); return true }
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}

@Composable
internal fun VideoBackground(m: AppModel, dim: Float) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        key(m.videoVersion) {
            var view by remember { mutableStateOf<FilmView?>(null) }
            AndroidView(
                factory = { ctx -> FilmView(ctx, m.videoFile, m::videoFailed).also { view = it } },
                modifier = Modifier.fillMaxSize(),
                onRelease = { it.stop() },
                update = {}
            )
            val film = view
            if (film != null) {
                LifecycleStartEffect(film) {
                    film.start()
                    onStopOrDispose { film.stop() }
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim.coerceIn(0f, 1f))))
    }
}
