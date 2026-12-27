package com.fevro.browser.engine

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.fevro.browser.MainActivity
import java.security.MessageDigest
import java.util.Locale

/**
 * Creates pinned launcher shortcuts for websites so users can jump straight back to
 * favorite sites inside Fevro from their Home Screen.
 */
object HomeScreenShortcutHelper {

    enum class PinResult {
        REQUESTED,
        UNSUPPORTED,
        INVALID_URL
    }

    fun isSafeWebUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        val host = runCatching { Uri.parse(trimmed).host }.getOrNull()
        return !host.isNullOrBlank()
    }

    fun buildShortcutId(normalizedUrl: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalizedUrl.toByteArray(Charsets.UTF_8))
        return "web_" + digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun pinWebsiteToHomeScreen(
        context: Context,
        rawUrl: String,
        rawTitle: String,
        faviconBitmap: Bitmap? = null
    ): PinResult {
        val trimmedUrl = rawUrl.trim()
        if (!isSafeWebUrl(trimmedUrl)) return PinResult.INVALID_URL
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return PinResult.UNSUPPORTED
        }

        val parsed = Uri.parse(trimmedUrl)
        val fallbackHost = parsed.host?.removePrefix("www.").orEmpty().ifBlank { "Website" }
        val shortLabel = rawTitle.trim().ifBlank { fallbackHost }.take(25)
        val longLabel = rawTitle.trim().ifBlank { fallbackHost }.take(60)

        val launchIntent = Intent(Intent.ACTION_VIEW, parsed, context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val iconBitmap = faviconBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
            ?: createMonogramIconBitmap(fallbackHost)

        val shortcut = ShortcutInfoCompat.Builder(context, buildShortcutId(trimmedUrl))
            .setShortLabel(shortLabel)
            .setLongLabel(longLabel)
            .setIcon(IconCompat.createWithBitmap(iconBitmap))
            .setIntent(launchIntent)
            .build()

        return if (ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)) {
            PinResult.REQUESTED
        } else {
            PinResult.UNSUPPORTED
        }
    }

    private fun createMonogramIconBitmap(host: String): Bitmap {
        val sizePx = 192
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val palette = intArrayOf(
            Color.rgb(37, 99, 235),
            Color.rgb(16, 185, 129),
            Color.rgb(124, 58, 237),
            Color.rgb(217, 119, 6),
            Color.rgb(225, 29, 72),
            Color.rgb(13, 148, 136)
        )
        val color = palette[(host.lowercase(Locale.US).hashCode() and Int.MAX_VALUE) % palette.size]

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        canvas.drawRoundRect(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), 44f, 44f, bgPaint)

        val letter = host.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "W"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            textSize = 96f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val baseline = (sizePx / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(letter, sizePx / 2f, baseline, textPaint)
        return bitmap
    }
}
