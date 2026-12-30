package com.sahachor.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.view.Choreographer
import android.view.MotionEvent
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.filament.Engine
import com.google.android.filament.IndirectLight
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.android.TextureHelper
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import com.sahachor.app.hero.FaceTexture
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.sin

/**
 * The LIFE EASY / Sahachor hologram scene (assets/models/hologram.glb) drawn live with Google's Filament renderer on a see-through surface.
 * One finger turns it, two fingers zoom, and it turns slowly by itself when nobody touches it. The model's own 10 second loop plays seamlessly.
 * It draws about 30 frames a second and only while the screen is visible, so it stays light on the battery.
 */
class HologramHost(ctx: Context, face: Bitmap?) {
    val view = TextureView(ctx)
    private var viewer: ModelViewer? = null
    private var ibl: IndirectLight? = null
    private var faceTexture: Texture? = null
    private val choreographer = Choreographer.getInstance()
    private var running = false
    private var startNs = 0L
    private var lastRenderNs = 0L
    private var lastTouchNs = 0L
    private var angle = 0f
    var autoRotate = true
    var ready = false
        private set

    init {
        Utils.init()
        view.isOpaque = false
        val manipulator = Manipulator.Builder()
            .targetPosition(0f, 0.1f, 0f).orbitHomePosition(0f, 0.25f, 3.7f)
            .orbitSpeed(0.004f, 0.004f).zoomSpeed(0.03f).build(Manipulator.Mode.ORBIT)
        val v = ModelViewer(view, Engine.create(), manipulator = manipulator)
        v.view.blendMode = com.google.android.filament.View.BlendMode.TRANSLUCENT
        v.scene.skybox = null
        v.renderer.clearOptions = v.renderer.clearOptions.apply { clear = true }
        ibl = IndirectLight.Builder().irradiance(1, floatArrayOf(0.8f, 0.9f, 1.0f)).intensity(32_000f).build(v.engine)
        v.scene.indirectLight = ibl
        val bytes = ctx.assets.open("models/hologram.glb").use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size) // the native loader wants a direct buffer
        buffer.put(bytes)
        buffer.rewind()
        v.loadModelGlb(buffer)
        view.setOnTouchListener { vw, e ->
            lastTouchNs = System.nanoTime()
            if (e.actionMasked == MotionEvent.ACTION_DOWN) vw.parent?.requestDisallowInterceptTouchEvent(true)
            v.onTouch(vw, e)
        }
        viewer = v
        if (face != null) runCatching { applyFace(v, face) } // a failed photo must never stop the scene
        ready = true
    }

    private fun applyFace(v: ModelViewer, photo: Bitmap) {
        val n = 256
        val scaled = Bitmap.createScaledBitmap(photo, n, n, true)
        val pixels = IntArray(n * n)
        scaled.getPixels(pixels, 0, n, 0, 0, n, n)
        val map = Bitmap.createBitmap(FaceTexture.build(pixels, n), FaceTexture.W, FaceTexture.H, Bitmap.Config.ARGB_8888)
        val tex = Texture.Builder().width(FaceTexture.W).height(FaceTexture.H).levels(1)
            .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.SRGB8_A8).build(v.engine)
        TextureHelper.setBitmap(v.engine, tex, 0, map)
        val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE)
        val mi = faceMaterial(v) ?: return
        mi.setParameter("baseColorMap", tex, sampler)
        mi.setParameter("emissiveMap", tex, sampler)
        faceTexture = tex
    }

    /** The material instance called "Face" (the head sphere), found through the renderables of the loaded model. */
    private fun faceMaterial(v: ModelViewer): com.google.android.filament.MaterialInstance? {
        val rm = v.engine.renderableManager
        for (e in v.asset?.entities ?: return null) {
            val ri = rm.getInstance(e)
            if (ri == 0) continue
            for (p in 0 until rm.getPrimitiveCount(ri)) {
                val mi = rm.getMaterialInstanceAt(ri, p)
                if (mi.name == "Face") return mi
            }
        }
        return null
    }

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val v = viewer ?: return
            if (!running) return
            choreographer.postFrameCallback(this)
            if (frameTimeNanos - lastRenderNs < 30_000_000L) return // about 30 frames a second
            val dt = if (lastRenderNs == 0L) 0f else (frameTimeNanos - lastRenderNs) / 1e9f
            lastRenderNs = frameTimeNanos
            if (startNs == 0L) startNs = frameTimeNanos
            v.animator?.apply {
                if (animationCount > 0) {
                    val len = getAnimationDuration(0).coerceAtLeast(0.1f)
                    applyAnimation(0, (((frameTimeNanos - startNs) / 1e9) % len).toFloat())
                    updateBoneMatrices()
                }
            }
            if (autoRotate && System.nanoTime() - lastTouchNs > 3_000_000_000L) angle = (angle + 14f * dt) % 360f
            turn(v)
            v.render(frameTimeNanos)
        }
    }

    private fun turn(v: ModelViewer) {
        val root = v.asset?.root ?: return
        val tm = v.engine.transformManager
        val inst = tm.getInstance(root)
        if (inst == 0) return
        val r = Math.toRadians(angle.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        tm.setTransform(inst, floatArrayOf(c, 0f, -s, 0f, 0f, 1f, 0f, 0f, s, 0f, c, 0f, 0f, 0f, 0f, 1f))
    }

    fun setRunning(on: Boolean) {
        if (on == running) return
        running = on
        if (on) { lastRenderNs = 0L; choreographer.postFrameCallback(frame) } else choreographer.removeFrameCallback(frame)
    }

    fun destroy() {
        setRunning(false)
        try { viewer?.destroyModel() } catch (e: Throwable) { /* already released */ }
        try { faceTexture?.let { viewer?.engine?.destroyTexture(it) } } catch (e: Throwable) { /* ignore */ }
        try { ibl?.let { viewer?.engine?.destroyIndirectLight(it) } } catch (e: Throwable) { /* ignore */ }
        viewer = null
    }
}

/**
 * Shows the hologram scene. Calls onFailure() when the phone cannot create it (the caller then shows the light version).
 * active = the scene is on screen and should be drawn.
 */
@Composable
fun HologramScene(face: Bitmap?, faceVersion: Int, autoRotate: Boolean, active: Boolean, modifier: Modifier, onFailure: () -> Unit) {
    val ctx = LocalContext.current
    val made = remember(faceVersion) { runCatching { HologramHost(ctx, face) } }
    val host = made.getOrNull()
    if (host == null || !host.ready) {
        LaunchedEffect(faceVersion) { onFailure() }
        return
    }
    val owner = LocalLifecycleOwner.current
    var resumed by remember(host) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner, host, active) {
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) { resumed = true; host.setRunning(active) }
            else if (e == Lifecycle.Event.ON_PAUSE) { resumed = false; host.setRunning(false) }
        }
        owner.lifecycle.addObserver(observer)
        host.setRunning(active && resumed)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(host) { onDispose { host.destroy() } }
    LaunchedEffect(autoRotate, host) { host.autoRotate = autoRotate }
    AndroidView(factory = { host.view }, modifier = modifier)
}
