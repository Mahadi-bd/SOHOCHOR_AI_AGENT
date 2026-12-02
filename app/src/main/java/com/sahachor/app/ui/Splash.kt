package com.sahachor.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Opening screen: the bird flies for a moment, then the app appears. Tap to skip. */
@Composable
fun Splash(onDone: () -> Unit) {
    LaunchedEffect(Unit) { delay(2600); onDone() }
    Column(Modifier.fillMaxSize().clickable { onDone() }, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        AiAvatar(active = true, size = 240.dp)
        Spacer(Modifier.height(8.dp))
        Text("LIFE EASY", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text("সহচর", style = MaterialTheme.typography.titleMedium)
    }
}
