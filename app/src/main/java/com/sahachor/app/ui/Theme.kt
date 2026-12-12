package com.sahachor.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** The cyberpunk palette: near-black blue, neon cyan and magenta. All colours of the new look live here. */
object Neon {
    val bg0 = Color(0xFF05070F)
    val bg1 = Color(0xFF0B1022)
    val cyan = Color(0xFF00E5FF)
    val magenta = Color(0xFFFF2BD6)
    val lime = Color(0xFFB6FF3B)
}

/** The two glow colours and the dark backdrop of the current theme; screens read these instead of fixed colours. */
data class AppPalette(val bg0: Color, val bg1: Color, val glowA: Color, val glowB: Color)

val neonPalette = AppPalette(Neon.bg0, Neon.bg1, Neon.cyan, Neon.magenta)
val grovePalette = AppPalette(Color(0xFF050805), Color(0xFF0D140E), Color(0xFF2EE66B), Color(0xFFFF8A1F))
val LocalPalette = staticCompositionLocalOf { neonPalette }

/** Green and orange on black with white text. */
fun groveScheme(): ColorScheme = darkColorScheme(
    primary = Color(0xFF2EE66B), onPrimary = Color(0xFF03210E),
    primaryContainer = Color(0x332EE66B), onPrimaryContainer = Color(0xFFD8FFE5),
    secondary = Color(0xFFFF8A1F), onSecondary = Color.Black,
    secondaryContainer = Color(0x33FF8A1F), onSecondaryContainer = Color(0xFFFFE3C8),
    tertiary = Color.White, onTertiary = Color.Black,
    background = Color(0xFF050805), onBackground = Color(0xFFF4F8F4),
    surface = Color(0xFF0F150F), onSurface = Color(0xFFF4F8F4),
    surfaceVariant = Color(0x26FFFFFF), onSurfaceVariant = Color(0xFFC3CEC3),
    outline = Color(0x662EE66B), outlineVariant = Color(0x33FFFFFF),
    error = Color(0xFFFF6B6B), onError = Color.Black,
    errorContainer = Color(0x33FF6B6B), onErrorContainer = Color(0xFFFFDAD6),
)

fun neonScheme(): ColorScheme = darkColorScheme(
    primary = Neon.cyan, onPrimary = Color(0xFF00252B),
    primaryContainer = Color(0x3300E5FF), onPrimaryContainer = Color(0xFFD2F8FF),
    secondary = Neon.magenta, onSecondary = Color.Black,
    secondaryContainer = Color(0x33FF2BD6), onSecondaryContainer = Color(0xFFFFD9F8),
    tertiary = Neon.lime, onTertiary = Color.Black,
    background = Neon.bg0, onBackground = Color(0xFFE6F1FF),
    surface = Color(0xFF0E1428), onSurface = Color(0xFFE6F1FF),
    surfaceVariant = Color(0x26FFFFFF), onSurfaceVariant = Color(0xFFB8C7E0),
    outline = Color(0x6600E5FF), outlineVariant = Color(0x33FFFFFF),
    error = Color(0xFFFF5C7A), onError = Color.Black,
    errorContainer = Color(0x33FF5C7A), onErrorContainer = Color(0xFFFFD9E0),
)

@Composable
fun isNeon(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.2f

/** Frosted-glass card: translucent gradient fill and a thin neon edge (plain white card in the light theme). */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val neon = isNeon()
    val fill = if (neon) Brush.verticalGradient(listOf(Color(0x26FFFFFF), Color(0x0DFFFFFF))) else Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3F6FB)))
    val pal = LocalPalette.current
    val edge = if (neon) Brush.linearGradient(listOf(pal.glowA.copy(alpha = 0.55f), pal.glowB.copy(alpha = 0.35f))) else SolidColor(Color(0x1F000000))
    Column(modifier.clip(shape).background(fill, shape).border(1.dp, edge, shape), content = content)
}

/** App-wide backdrop: dark gradient with two soft neon glows in the corners. */
@Composable
fun AppBackground(content: @Composable BoxScope.() -> Unit) {
    val neon = isNeon()
    val pal = LocalPalette.current
    Box(Modifier.fillMaxSize().then(if (neon) Modifier.background(Brush.verticalGradient(listOf(pal.bg1, pal.bg0))) else Modifier)) {
        if (neon) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.85f
                drawCircle(Brush.radialGradient(listOf(pal.glowA.copy(alpha = 0.16f), Color.Transparent), center = Offset(size.width * 0.95f, size.height * 0.02f), radius = r), radius = r, center = Offset(size.width * 0.95f, size.height * 0.02f))
                drawCircle(Brush.radialGradient(listOf(pal.glowB.copy(alpha = 0.12f), Color.Transparent), center = Offset(size.width * 0.02f, size.height * 0.98f), radius = r), radius = r, center = Offset(size.width * 0.02f, size.height * 0.98f))
            }
        }
        content()
    }
}
