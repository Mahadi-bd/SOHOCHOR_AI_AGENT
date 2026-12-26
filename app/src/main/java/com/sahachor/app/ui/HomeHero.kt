package com.sahachor.app.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sahachor.app.finance.Money
import com.sahachor.app.hero.CharacterStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The top of the home screen: the LIFE EASY hologram scene (live 3D, turn it with a finger, pinch to zoom) or, on weak phones and when
 * chosen in Settings, a light animated hologram portrait. The user's own face can replace the character's face (Settings).
 * Three chips show today's tasks, new updates and cash in hand and open them.
 */
@Composable
fun HomeHero(vm: MainViewModel, open: Boolean, onToggle: () -> Unit, onOpenHome: (Int) -> Unit) {
    val ctx = LocalContext.current
    val pal = LocalPalette.current
    val mode by vm.settings.heroMode.collectAsState()
    val auto by vm.settings.heroAutoRotate.collectAsState()
    val faceVersion by vm.settings.faceVersion.collectAsState()
    val tasks by vm.tasks.collectAsState()
    val unseen by vm.unseenWatchItems.collectAsState()
    val cash by vm.cashNow.collectAsState()
    val lowRam = remember { (ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true }
    val face by produceState(Pair(false, null as Bitmap?), faceVersion) { value = Pair(true, withContext(Dispatchers.IO) { CharacterStore.load(ctx) }) }
    var failed by remember(faceVersion, mode) { mutableStateOf(false) }
    val full = (LocalConfiguration.current.screenHeightDp * 0.36f).coerceIn(230f, 340f).dp
    val shown by animateDpAsState(if (open) full else 0.dp, tween(280), label = "heroHeight")
    if (mode == "off") return
    val live = mode == "3d" && !lowRam && !failed

    Box(Modifier.fillMaxWidth().height(shown).clipToBounds()) {
        Box(Modifier.fillMaxWidth().height(full).background(Brush.verticalGradient(listOf(pal.bg1, pal.bg0)))) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Brush.radialGradient(listOf(pal.glowA.copy(alpha = 0.22f), Color.Transparent), center = Offset(size.width * 0.5f, size.height * 0.55f), radius = size.minDimension * 0.75f), radius = size.minDimension * 0.75f, center = Offset(size.width * 0.5f, size.height * 0.55f))
            }
            if (face.first) {
                if (live) HologramScene(face.second, faceVersion, auto, active = shown > 12.dp, modifier = Modifier.fillMaxSize(), onFailure = { failed = true })
                else HoloPortrait(face.second, Modifier.fillMaxSize())
            }
            Row(Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                RawText("LIFE EASY", style = MaterialTheme.typography.labelLarge.copy(color = pal.glowA))
                RawText("  ·  Sahachor", style = MaterialTheme.typography.labelMedium.copy(color = Color(0xB3FFFFFF)))
            }
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Color(0x33000000)).clickable { onToggle() }.padding(horizontal = 12.dp, vertical = 4.dp)) { Text("▴", color = Color.White) }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp).background(Brush.verticalGradient(listOf(Color.Transparent, pal.bg0))))
            Row(Modifier.align(Alignment.BottomCenter).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroChip("📋 কাজ: ${tasks.count { !it.done }}") { onOpenHome(1) }
                HeroChip("🔔 আপডেট: ${unseen.size}") { onOpenHome(0) }
                HeroChip("💰 নগদ ${Money.format(cash ?: 0L)}") { onOpenHome(3) }
            }
        }
    }
}

@Composable
private fun HeroChip(text: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(50)
    Box(Modifier.clip(shape).background(Color(0x55000000)).border(1.dp, pal.glowA.copy(alpha = 0.6f), shape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

private val holoMatrix = ColorMatrix(floatArrayOf(
    0.131f, 0.256f, 0.050f, 0f, 0f,
    0.355f, 0.698f, 0.135f, 0f, 0f,
    0.374f, 0.734f, 0.143f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
))

/** The light hologram: glowing rings, a scan line and the user's photo in cyan. No 3D, so it costs almost nothing. */
@Composable
fun HoloPortrait(photo: Bitmap?, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val t = rememberInfiniteTransition(label = "holo")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "spin")
    val sweep by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3400, easing = LinearEasing)), label = "sweep")
    val pulse by t.animateFloat(0.6f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.46f)
            val r = size.minDimension * 0.30f
            drawCircle(Brush.radialGradient(listOf(pal.glowA.copy(alpha = 0.40f * pulse), Color.Transparent), center = c, radius = r * 2.1f), radius = r * 2.1f, center = c)
            rotate(spin, pivot = c) { drawCircle(pal.glowA.copy(alpha = 0.75f), radius = r * 1.3f, center = c, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(26f, 16f)))) }
            rotate(-spin * 1.4f, pivot = c) { drawCircle(pal.glowB.copy(alpha = 0.6f), radius = r * 1.55f, center = c, style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 22f)))) }
            drawOval(pal.glowA.copy(alpha = 0.22f), topLeft = Offset(c.x - r * 1.25f, c.y + r * 1.45f), size = Size(r * 2.5f, r * 0.55f))
        }
        if (photo != null) {
            Image(
                photo.asImageBitmap(), null, contentScale = ContentScale.Crop, colorFilter = ColorFilter.colorMatrix(holoMatrix),
                modifier = Modifier.padding(bottom = 22.dp).fillMaxHeight(0.52f).aspectRatio(1f).clip(CircleShape).border(2.dp, pal.glowA, CircleShape),
            )
        } else {
            AiAvatar(active = true, size = 132.dp, allow3d = false)
        }
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height * sweep
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, pal.glowA.copy(alpha = 0.20f), Color.Transparent), startY = y - 50f, endY = y + 50f), topLeft = Offset(0f, y - 50f), size = Size(size.width, 100f))
        }
    }
}
