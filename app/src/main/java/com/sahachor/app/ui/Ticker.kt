package com.sahachor.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp

/**
 * A news-style strip: new updates run from the right edge to the left. It is a normal row of the layout (it pushes the
 * screen down instead of covering it), tapping it opens the updates, and the cross dismisses it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewsTicker(titles: List<String>, onOpen: () -> Unit, onClose: () -> Unit) {
    val text = remember(titles) {
        val one = titles.joinToString("     •     ")
        listOf(one, one, one).joinToString("     •     ") // repeated so even one short headline keeps running
    }
    Row(
        Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Neon.cyan.copy(alpha = 0.20f), Neon.magenta.copy(alpha = 0.14f)))).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🔔", Modifier.padding(start = 10.dp, end = 6.dp))
        Text(
            text,
            Modifier.weight(1f).clickable { onOpen() }.basicMarquee(iterations = Int.MAX_VALUE, velocity = 45.dp),
            maxLines = 1, softWrap = false, style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onClose) { Text("✕") }
    }
}
