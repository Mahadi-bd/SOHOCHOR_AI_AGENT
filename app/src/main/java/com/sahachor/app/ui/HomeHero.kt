package com.sahachor.app.ui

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
import androidx.compose.foundation.layout.Column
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
 * The top of the home screen: the LIFE EASY hologram video plays in a loop (or, when chosen in Settings, a hologram portrait of the user's
 * own photo). Three chips show today's tasks, new updates and cash in hand and open them.
 */
@Composable
fun HomeHero(vm: MainViewModel, open: Boolean, onToggle: () -> Unit, onOpenHome: (Int) -> Unit) {
    val ctx = LocalContext.current
    val pal = LocalPalette.current
    val mode by vm.settings.heroMode.collectAsState()
    val faceVersion by vm.settings.faceVersion.collectAsState()
    val tasks by vm.tasks.collectAsState()
    val unseen by vm.unseenWatchItems.collectAsState()
    val cash by vm.cashNow.collectAsState()
    val face by produceState(Pair(false, null as Bitmap?), faceVersion) { value = Pair(true, withContext(Dispatchers.IO) { CharacterStore.load(ctx) }) }
    var failed by remember(mode) { mutableStateOf(false) }
    val videoH = (LocalConfiguration.current.screenWidthDp * 9f / 16f).dp // the video is 16:9, shown at the full width
    val chipsH = 50.dp
    val full = videoH + chipsH
    val shown by animateDpAsState(if (open) full else 0.dp, tween(280), label = "heroHeight")
    if (mode == "off") return

    Box(Modifier.fillMaxWidth().height(shown).clipToBounds()) {
        Column(Modifier.fillMaxWidth().height(full).background(Color(0xFF03101E))) {
            Box(Modifier.fillMaxWidth().height(videoH)) {
                if (mode == "video" && !failed) LoopVideo(active = shown > 12.dp, modifier = Modifier.fillMaxSize(), onFailure = { failed = true })
                else if (face.first) HoloPortrait(face.second, Modifier.fillMaxSize())
            }
            // the chips sit below the picture so they never cover it
            Row(Modifier.fillMaxWidth().height(chipsH).background(pal.bg0).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroChip("📋 কাজ: ${tasks.count { !it.done }}") { onOpenHome(1) }
                    HeroChip("🔔 আপডেট: ${unseen.size}") { onOpenHome(0) }
                    HeroChip("💰 নগদ ${Money.format(cash ?: 0L)}") { onOpenHome(3) }
                }
                Box(Modifier.padding(start = 8.dp).clip(CircleShape).background(Color(0x22FFFFFF)).clickable { onToggle() }.padding(horizontal = 14.dp, vertical = 6.dp)) { Text("▴", color = Color.White) }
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
