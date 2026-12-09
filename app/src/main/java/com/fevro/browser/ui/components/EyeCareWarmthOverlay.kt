package com.fevro.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag

/**
 * Lightweight, non-touch-intercepting warm amber blue-light filter overlay.
 * Softens harsh screen glare during night reading and web browsing without blocking gestures.
 */
@Composable
fun EyeCareWarmthOverlay(
    enabled: Boolean,
    warmthPercent: Int,
    modifier: Modifier = Modifier
) {
    val clamped = warmthPercent.coerceIn(10, 60)
    // Scale 10%..60% setting smoothly to a comfortable 0.06..0.34 translucent warm amber tint
    val overlayAlpha = (clamped / 100f) * 0.56f
    AnimatedVisibility(
        visible = enabled,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFF9838).copy(alpha = overlayAlpha))
                .testTag("eye_care_warmth_overlay")
        )
    }
}
