package com.sahachor.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sahachor.app.R

/**
 * The AI's face: a glowing neon orb with the LIFE EASY bird in front. With bird.glb in assets the bird is a real 3D model
 * that flies while the agent works and stands still when idle; without it the flat logo is shown (bobbing while working).
 */
@Composable
fun AiAvatar(active: Boolean, modifier: Modifier = Modifier, size: Dp = 64.dp, allow3d: Boolean = true) {
    val pal = LocalPalette.current
    val t = rememberInfiniteTransition(label = "orb")
    val glow by t.animateFloat(0.5f, 1f, infiniteRepeatable(tween(if (active) 650 else 2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val bob by t.animateFloat(-3f, 3f, infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(Brush.radialGradient(listOf(pal.glowA.copy(alpha = 0.50f * glow), pal.glowB.copy(alpha = 0.20f * glow), Color.Transparent), center = Offset(this.size.width / 2f, this.size.height / 2f), radius = r), radius = r)
            drawCircle(pal.glowA.copy(alpha = 0.40f * glow), radius = r * 0.66f, style = Stroke(width = 2f))
        }
        val flat: @Composable () -> Unit = {
            Image(painterResource(R.drawable.life_easy_logo), contentDescription = null, modifier = Modifier.size(size * 0.62f).offset(y = if (active) bob.dp else 0.dp))
        }
        if (allow3d) GlbModel("models/bird.glb", active, Modifier.size(size * 0.9f), flat) else flat()
    }
}
