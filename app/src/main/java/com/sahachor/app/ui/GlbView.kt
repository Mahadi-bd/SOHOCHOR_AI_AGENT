package com.sahachor.app.ui

import android.content.Context
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer

fun assetExists(ctx: Context, path: String): Boolean = try { ctx.assets.open(path).close(); true } catch (e: Exception) { false }

/**
 * Draws one .glb model with Google's Filament renderer on a see-through surface.
 * animating = true plays the model's own animation (the bird's wings); false stops it and the model stands still like a photo.
 * Nothing is drawn continuously while idle, so it costs no battery.
 */
class GlbHost(ctx: Context, assetPath: String) {
    val view = TextureView(ctx)
    private var viewer: ModelViewer? = null
    private val choreographer = Choreographer.getInstance()
    private var running = false
    private var animating = false
    private var startNs = 0L
    private var idleFrames = 0
    var ready = false
        private set

    init {
        Utils.init()
        view.isOpaque = false
        val v = ModelViewer(view)
        v.view.blendMode = com.google.android.filament.View.BlendMode.TRANSLUCENT
        v.scene.skybox = null
        v.renderer.clearOptions = v.renderer.clearOptions.apply { clear = true }
        val bytes = ctx.assets.open(assetPath).use { it.readBytes() }
        v.loadModelGlb(ByteBuffer.wrap(bytes))
        v.transformToUnitCube()
        viewer = v
        ready = true
    }

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val v = viewer
            if (!running || v == null) return
            if (animating) {
                if (startNs == 0L) startNs = frameTimeNanos
                v.animator?.apply {
                    if (animationCount > 0) {
                        applyAnimation(0, ((frameTimeNanos - startNs) / 1_000_000_000.0).toFloat())
                        updateBoneMatrices()
                    }
                }
                idleFrames = 0
            } else {
                idleFrames++
            }
            v.render(frameTimeNanos)
            if (animating || idleFrames < 30) choreographer.postFrameCallback(this) // a few still frames, then stop drawing
        }
    }

    fun resume() { running = true; idleFrames = 0; choreographer.postFrameCallback(frame) }
    fun pause() { running = false; choreographer.removeFrameCallback(frame) }

    fun setAnimating(on: Boolean) {
        animating = on
        if (on) startNs = 0L // restart the flapping from the beginning
        if (running) { idleFrames = 0; choreographer.removeFrameCallback(frame); choreographer.postFrameCallback(frame) }
    }

    fun destroy() {
        pause()
        try { viewer?.destroyModel() } catch (e: Throwable) { /* already released */ }
        viewer = null
    }
}

/** Shows the model if the file is in assets and the phone can render it; otherwise calls fallback(). */
@Composable
fun GlbModel(assetPath: String, animating: Boolean, modifier: Modifier, fallback: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val host = remember(assetPath) { if (assetExists(ctx, assetPath)) runCatching { GlbHost(ctx, assetPath) }.getOrNull() else null }
    if (host == null || !host.ready) { fallback(); return }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, host) {
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) host.resume() else if (e == Lifecycle.Event.ON_PAUSE) host.pause()
        }
        owner.lifecycle.addObserver(observer)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) host.resume()
        onDispose { owner.lifecycle.removeObserver(observer); host.destroy() }
    }
    LaunchedEffect(animating, host) { host.setAnimating(animating) }
    AndroidView(factory = { host.view }, modifier = modifier)
}
