package com.fevro.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fevro.browser.viewmodel.AutoScrollState
import java.util.Locale

@Composable
fun AutoScrollFloatingBar(
    state: AutoScrollState,
    onTogglePause: () -> Unit,
    onSlower: () -> Unit,
    onFaster: () -> Unit,
    onToggleDirection: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = modifier.testTag("auto_scroll_floating_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onTogglePause,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("auto_scroll_play_pause")
            ) {
                Icon(
                    imageVector = if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = if (state.isPaused) "Resume auto-scroll" else "Pause auto-scroll",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onSlower,
                modifier = Modifier
                    .size(32.dp)
                    .testTag("auto_scroll_slower")
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Slower", modifier = Modifier.size(16.dp))
            }
            Text(
                text = formatAutoScrollSpeed(state.speedMultiplier),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            IconButton(
                onClick = onFaster,
                modifier = Modifier
                    .size(32.dp)
                    .testTag("auto_scroll_faster")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Faster", modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = onToggleDirection,
                modifier = Modifier
                    .size(32.dp)
                    .testTag("auto_scroll_direction")
            ) {
                Icon(
                    imageVector = if (state.reverse) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                    contentDescription = "Flip scroll direction",
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onStop,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("auto_scroll_stop")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Stop auto-scroll", modifier = Modifier.size(17.dp))
            }
        }
    }
}

fun formatAutoScrollSpeed(speed: Float): String {
    return if (speed % 1f == 0f) {
        "${speed.toInt()}x"
    } else {
        String.format(Locale.US, "%.1fx", speed)
    }
}
