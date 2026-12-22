package com.fevro.browser.ui.screens

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.fevro.browser.data.StartPageWallpaper
import com.fevro.browser.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal fun wallpaperGradientColors(
    wallpaper: StartPageWallpaper,
    isDarkTheme: Boolean = true
): List<Color> = if (isDarkTheme) {
    when (wallpaper) {
        StartPageWallpaper.NONE -> listOf(Color(0xFF0F172A), Color(0xFF1E293B))
        StartPageWallpaper.AURORA -> listOf(Color(0xFF0B1120), Color(0xFF134E4A), Color(0xFF1D4ED8))
        StartPageWallpaper.MIDNIGHT -> listOf(Color(0xFF090D1F), Color(0xFF1E1B4B), Color(0xFF312E81))
        StartPageWallpaper.SUNSET -> listOf(
            Color(0xFF190E27),
            Color(0xFF6D1B4B),
            Color(0xFFC83A4B),
            Color(0xFFEA6B35),
            Color(0xFFF59E0B)
        )
        StartPageWallpaper.EMERALD -> listOf(Color(0xFF051A14), Color(0xFF065F46), Color(0xFF0D9488))
        StartPageWallpaper.OCEAN -> listOf(Color(0xFF082F49), Color(0xFF0369A1), Color(0xFF06B6D4))
        StartPageWallpaper.CUSTOM -> listOf(Color(0xFF111827), Color(0xFF1F2937))
    }
} else {
    when (wallpaper) {
        StartPageWallpaper.NONE -> listOf(Color(0xFFF6F8FC), Color(0xFFFFFFFF))
        StartPageWallpaper.AURORA -> listOf(
            Color(0xFFF0FDFA),
            Color(0xFFCCFBF1),
            Color(0xFFE0F2FE),
            Color(0xFFEDE9FE)
        )
        StartPageWallpaper.MIDNIGHT -> listOf(
            Color(0xFFF8FAFC),
            Color(0xFFEEF2FF),
            Color(0xFFE0E7FF)
        )
        StartPageWallpaper.SUNSET -> listOf(
            Color(0xFFFFFBF5),
            Color(0xFFFFEDD5),
            Color(0xFFFCE7F3),
            Color(0xFFFEF3C7)
        )
        StartPageWallpaper.EMERALD -> listOf(
            Color(0xFFF0FDF4),
            Color(0xFFDCFCE7),
            Color(0xFFCCFBF1)
        )
        StartPageWallpaper.OCEAN -> listOf(
            Color(0xFFF0F9FF),
            Color(0xFFE0F2FE),
            Color(0xFFCFFAFE)
        )
        StartPageWallpaper.CUSTOM -> listOf(Color(0xFFF1F5F9), Color(0xFFE2E8F0))
    }
}

@Composable
internal fun StartPageWallpaperBackdrop(
    wallpaper: StartPageWallpaper,
    customUri: String,
    dimAlpha: Float,
    modifier: Modifier = Modifier,
    blurRadiusDp: Int = 0,
    isDarkTheme: Boolean = LocalIsDarkTheme.current
) {
    val safeBlurDp = blurRadiusDp.coerceIn(0, 24)
    val blurModifier = if (safeBlurDp > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(radius = safeBlurDp.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
    } else {
        Modifier
    }
    Box(modifier = modifier) {
        if (wallpaper == StartPageWallpaper.CUSTOM && customUri.isNotBlank()) {
            val model: Any = if (customUri.startsWith("/")) File(customUri) else Uri.parse(customUri)
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            )
        } else {
            val colors = wallpaperGradientColors(wallpaper, isDarkTheme = isDarkTheme)
            val glowAlphaTop = if (isDarkTheme) 0.42f else 0.55f
            val glowAlphaBottom = if (isDarkTheme) 0.35f else 0.42f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
                    .background(Brush.linearGradient(colors = colors))
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(colors.last().copy(alpha = glowAlphaTop), Color.Transparent),
                                center = Offset(size.width * 0.82f, size.height * 0.16f),
                                radius = size.maxDimension * 0.58f
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(colors.first().copy(alpha = glowAlphaBottom), Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.85f),
                                radius = size.maxDimension * 0.62f
                            )
                        )
                    }
            )
        }

        val fallbackBlurScrim = if (safeBlurDp > 0 && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            (safeBlurDp / 24f) * 0.18f
        } else {
            0f
        }

        if (isDarkTheme) {
            val effectiveDim = (dimAlpha + fallbackBlurScrim).coerceIn(0f, 0.88f)
            if (effectiveDim > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = effectiveDim))
                )
            }
        } else {
            val baseFrost = if (wallpaper == StartPageWallpaper.CUSTOM && customUri.isNotBlank()) {
                dimAlpha.coerceIn(0.24f, 0.82f)
            } else {
                (dimAlpha * 0.65f).coerceIn(0f, 0.68f)
            }
            val effectiveFrost = (baseFrost + fallbackBlurScrim).coerceIn(0f, 0.85f)
            if (effectiveFrost > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = effectiveFrost))
                )
            }
        }
    }
}

/**
 * Copies the user's selected Photo Picker image into app-private storage so the custom
 * Start Page wallpaper persists across app restarts without requiring any storage permissions.
 */
private const val MAX_WALLPAPER_BYTES = 15L * 1024L * 1024L

internal suspend fun persistPickedWallpaper(context: Context, sourceUri: Uri): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
            val dest = File(dir, "start_page_wallpaper_${System.currentTimeMillis()}.jpg")
            var totalBytes = 0L
            val copied = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                dest.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        if (totalBytes > MAX_WALLPAPER_BYTES) {
                            dest.delete()
                            return@runCatching null
                        }
                        output.write(buffer, 0, read)
                    }
                    true
                }
            } ?: false
            if (copied && dest.exists() && dest.length() > 0L) {
                // Only clean up older wallpapers AFTER the new copy succeeded
                dir.listFiles()?.forEach { old ->
                    if (old.isFile && old.absolutePath != dest.absolutePath) {
                        old.delete()
                    }
                }
                dest.absolutePath
            } else {
                dest.delete()
                null
            }
        }.getOrNull()
    }
