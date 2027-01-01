package com.sahachor.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
val obsidianPalette = AppPalette(Color(0xFF040B0A), Color(0xFF0B2620), Color(0xFF2CEBB0), Color(0xFF38D9FF))
val LocalPalette = staticCompositionLocalOf { obsidianPalette }

/** Deep obsidian-emerald dark look: emerald and cyan glow on near-black green, crisp off-white text. */
fun obsidianScheme(): ColorScheme = darkColorScheme(
    primary = Color(0xFF2CEBB0), onPrimary = Color(0xFF00271B),
    primaryContainer = Color(0x332CEBB0), onPrimaryContainer = Color(0xFFD5FFF1),
    secondary = Color(0xFF38D9FF), onSecondary = Color(0xFF00222B),
    secondaryContainer = Color(0x3338D9FF), onSecondaryContainer = Color(0xFFD3F6FF),
    tertiary = Color(0xFFE9F6F2), onTertiary = Color.Black,
    background = Color(0xFF040B0A), onBackground = Color(0xFFE9F6F2),
    surface = Color(0xFF0B1F1B), onSurface = Color(0xFFE9F6F2),
    surfaceVariant = Color(0x1FFFFFFF), onSurfaceVariant = Color(0xFFA9C2BB),
    outline = Color(0x662CEBB0), outlineVariant = Color(0x2EFFFFFF),
    error = Color(0xFFFF6B7A), onError = Color.Black,
    errorContainer = Color(0x33FF6B7A), onErrorContainer = Color(0xFFFFDAD9),
)

/** Crisper type: semi-bold titles, a little more air in body text. */
fun appTypography(): Typography {
    val d = Typography()
    return d.copy(
        titleLarge = d.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
        titleMedium = d.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
        titleSmall = d.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = d.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = d.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp),
        labelLarge = d.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

val appShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(30.dp),
)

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
    val shape = RoundedCornerShape(22.dp)
    val neon = isNeon()
    val fill = if (neon) Brush.verticalGradient(listOf(Color(0x24FFFFFF), Color(0x0AFFFFFF))) else Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3F6FB)))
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


/** A rounded pill tab / filter: a faint glass pill, and when selected an emerald-cyan glowing border and fill. */
@Composable
fun PillTab(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(50)
    val fill = if (selected) Brush.horizontalGradient(listOf(pal.glowA.copy(alpha = 0.26f), pal.glowB.copy(alpha = 0.16f))) else SolidColor(Color(0x14FFFFFF))
    val edge = if (selected) Brush.horizontalGradient(listOf(pal.glowA.copy(alpha = 0.95f), pal.glowB.copy(alpha = 0.75f))) else SolidColor(Color(0x33FFFFFF))
    Row(modifier.clip(shape).background(fill, shape).border(1.dp, edge, shape).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (selected) pal.glowA else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** The bottom navigation: a floating translucent glass dock, the open page glows. */
@Composable
fun GlassDock(selected: Int, onSelect: (Int) -> Unit) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(30.dp)
    val items = listOf("💬" to "চ্যাট", "🏠" to "হোম", "📄" to "ডকুমেন্ট", "🔒" to "ভল্ট", "⚙️" to "সেটিংস")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).clip(shape)
            .background(pal.bg0.copy(alpha = 0.78f), shape)
            .background(Brush.verticalGradient(listOf(Color(0x26FFFFFF), Color(0x0AFFFFFF))), shape)
            .border(1.dp, Brush.linearGradient(listOf(pal.glowA.copy(alpha = 0.55f), pal.glowB.copy(alpha = 0.35f))), shape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            val pill = RoundedCornerShape(24.dp)
            Column(
                Modifier.weight(1f).clip(pill)
                    .then(if (on) Modifier.background(Brush.verticalGradient(listOf(pal.glowA.copy(alpha = 0.30f), pal.glowA.copy(alpha = 0.08f))), pill).border(1.dp, pal.glowA.copy(alpha = 0.85f), pill) else Modifier)
                    .clickable { onSelect(i) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(icon, style = MaterialTheme.typography.titleMedium)
                Text(label, color = if (on) pal.glowA else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}
