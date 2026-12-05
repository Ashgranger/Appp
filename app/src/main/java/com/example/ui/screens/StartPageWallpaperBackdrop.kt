package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.example.data.StartPageWallpaper
import java.io.File

internal fun wallpaperGradientColors(wallpaper: StartPageWallpaper): List<Color> = when (wallpaper) {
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

@Composable
internal fun StartPageWallpaperBackdrop(
    wallpaper: StartPageWallpaper,
    customUri: String,
    dimAlpha: Float,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        if (wallpaper == StartPageWallpaper.CUSTOM && customUri.isNotBlank()) {
            val model: Any = if (customUri.startsWith("/")) File(customUri) else Uri.parse(customUri)
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val colors = wallpaperGradientColors(wallpaper)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(colors = colors))
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(colors.last().copy(alpha = 0.42f), Color.Transparent),
                                center = Offset(size.width * 0.82f, size.height * 0.16f),
                                radius = size.maxDimension * 0.58f
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(colors.first().copy(alpha = 0.35f), Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.85f),
                                radius = size.maxDimension * 0.62f
                            )
                        )
                    }
            )
        }

        if (dimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha.coerceIn(0f, 0.85f)))
            )
        }
    }
}

/**
 * Copies the user's selected Photo Picker image into app-private storage so the custom
 * Start Page wallpaper persists across app restarts without requiring any storage permissions.
 */
private const val MAX_WALLPAPER_BYTES = 15L * 1024L * 1024L

internal fun persistPickedWallpaper(context: Context, sourceUri: Uri): String? {
    return runCatching {
        val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
        val dest = File(dir, "start_page_wallpaper_${System.currentTimeMillis()}.jpg")
        // Clean up older custom wallpaper files
        dir.listFiles()?.forEach { old -> if (old.isFile) old.delete() }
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
        if (copied && dest.exists() && dest.length() > 0L) dest.absolutePath else {
            dest.delete()
            null
        }
    }.getOrNull()
}
