package com.fevro.browser.ui.components

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.fevro.browser.engine.BrowserEngineGuards
import kotlin.math.abs

/**
 * Full-bleed, bubble-free circular site icon matching the Modern Start Page aesthetic.
 * Renders razor-sharp full-circle brand marks for popular sites, or a direct circular
 * favicon / solid-gradient initial badge with zero outer padded container or halo.
 */
@Composable
fun CircularBrandSiteIcon(
    title: String,
    url: String,
    size: Dp = 54.dp,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val host = remember(url) {
        runCatching { Uri.parse(url).host?.lowercase()?.trim()?.trimEnd('.') }
            .getOrNull()
            .orEmpty()
            .removePrefix("www.")
            .removePrefix("m.")
    }
    val knownBrand = remember(host) { resolveKnownBrand(host) }

    if (knownBrand != null) {
        KnownBrandCircle(
            brand = knownBrand,
            size = size,
            isDarkTheme = isDarkTheme,
            contentDescription = title,
            modifier = modifier
        )
        return
    }

    val initial = remember(title, host) {
        (title.trim().firstOrNull() ?: host.firstOrNull() ?: 'W').uppercaseChar().toString()
    }
    val gradient = remember(url, host) {
        val palettes = listOf(
            Color(0xFF3B82F6) to Color(0xFF1D4ED8),
            Color(0xFF10B981) to Color(0xFF047857),
            Color(0xFF8B5CF6) to Color(0xFF6D28D9),
            Color(0xFFF59E0B) to Color(0xFFD97706),
            Color(0xFFEC4899) to Color(0xFFBE185D),
            Color(0xFF06B6D4) to Color(0xFF0E7490),
            Color(0xFFEF4444) to Color(0xFFB91C1C),
            Color(0xFF6366F1) to Color(0xFF4338CA)
        )
        palettes[abs((host.ifBlank { url }).hashCode()) % palettes.size]
    }
    val rawHost = remember(url) {
        runCatching { Uri.parse(url).host?.lowercase()?.trim()?.trimEnd('.') }.getOrNull().orEmpty()
    }
    val faviconUrl = remember(rawHost, url) {
        val isPublic = rawHost.contains('.') &&
            !BrowserEngineGuards.isPrivateOrLoopbackHost(rawHost) &&
            (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true))
        if (isPublic) "https://$rawHost/favicon.ico" else null
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(gradient.first, gradient.second)))
    ) {
        if (faviconUrl != null) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(faviconUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "$title icon",
                contentScale = ContentScale.Crop,
                loading = { SolidInitialText(initial = initial, size = size) },
                error = { SolidInitialText(initial = initial, size = size) },
                success = { state ->
                    Image(
                        painter = state.painter,
                        contentDescription = "$title icon",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            SolidInitialText(initial = initial, size = size)
        }
    }
}

@Composable
private fun SolidInitialText(initial: String, size: Dp) {
    val fontSize = (size.value * 0.42f).sp
    Text(
        text = initial,
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = fontSize,
            fontWeight = FontWeight.Bold
        ),
        color = Color.White
    )
}

private enum class KnownBrand {
    SPOTIFY,
    PINTEREST,
    AIRBNB,
    DUOLINGO,
    X,
    REDDIT,
    AMAZON,
    YOUTUBE,
    WIKIPEDIA,
    GOOGLE,
    GITHUB,
    INSTAGRAM,
    FACEBOOK,
    LINKEDIN,
    DUCKDUCKGO,
    BING,
    HACKERNEWS,
    STACKOVERFLOW,
    BAIDU,
    BILIBILI,
    ZHIHU,
    WEIBO,
    JD
}

private fun resolveKnownBrand(host: String): KnownBrand? = when {
    host.contains("spotify.") -> KnownBrand.SPOTIFY
    host.contains("pinterest.") -> KnownBrand.PINTEREST
    host.contains("airbnb.") -> KnownBrand.AIRBNB
    host.contains("duolingo.") -> KnownBrand.DUOLINGO
    host == "x.com" || host.endsWith(".x.com") || host.contains("twitter.com") -> KnownBrand.X
    host.contains("reddit.com") -> KnownBrand.REDDIT
    host.contains("amazon.") -> KnownBrand.AMAZON
    host.contains("youtube.com") || host.contains("youtu.be") -> KnownBrand.YOUTUBE
    host.contains("wikipedia.org") -> KnownBrand.WIKIPEDIA
    host == "google.com" || host.startsWith("google.") || host.contains(".google.") -> KnownBrand.GOOGLE
    host.contains("github.com") -> KnownBrand.GITHUB
    host.contains("instagram.com") -> KnownBrand.INSTAGRAM
    host.contains("facebook.com") -> KnownBrand.FACEBOOK
    host.contains("linkedin.com") -> KnownBrand.LINKEDIN
    host.contains("duckduckgo.com") -> KnownBrand.DUCKDUCKGO
    host.contains("bing.com") -> KnownBrand.BING
    host.contains("ycombinator.com") -> KnownBrand.HACKERNEWS
    host.contains("stackoverflow.com") -> KnownBrand.STACKOVERFLOW
    host.contains("baidu.com") -> KnownBrand.BAIDU
    host.contains("bilibili.com") -> KnownBrand.BILIBILI
    host.contains("zhihu.com") -> KnownBrand.ZHIHU
    host.contains("weibo.") -> KnownBrand.WEIBO
    host == "jd.com" || host.endsWith(".jd.com") -> KnownBrand.JD
    else -> null
}

@Composable
private fun KnownBrandCircle(
    brand: KnownBrand,
    size: Dp,
    isDarkTheme: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val isLightCircle = brand in setOf(
        KnownBrand.AMAZON,
        KnownBrand.WIKIPEDIA,
        KnownBrand.GOOGLE,
        KnownBrand.GITHUB
    )
    val isBlackCircle = brand == KnownBrand.X

    val borderModifier = when {
        isLightCircle && !isDarkTheme -> Modifier.border(0.75.dp, Color(0xFFE2E8F0), CircleShape)
        isBlackCircle && isDarkTheme -> Modifier.border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
        else -> Modifier
    }

    val bgBrush = when (brand) {
        KnownBrand.SPOTIFY -> Brush.linearGradient(listOf(Color(0xFF1ED760), Color(0xFF1DB954)))
        KnownBrand.PINTEREST -> Brush.linearGradient(listOf(Color(0xFFD50C22), Color(0xFFA8071A)))
        KnownBrand.AIRBNB -> Brush.linearGradient(listOf(Color(0xFFFF5A5F), Color(0xFFFF4658)))
        KnownBrand.DUOLINGO -> Brush.linearGradient(listOf(Color(0xFF65D900), Color(0xFF4BB500)))
        KnownBrand.X -> Brush.linearGradient(listOf(Color(0xFF0A0A0C), Color(0xFF000000)))
        KnownBrand.REDDIT -> Brush.linearGradient(listOf(Color(0xFFFF5414), Color(0xFFFF4500)))
        KnownBrand.AMAZON -> Brush.linearGradient(listOf(Color.White, Color.White))
        KnownBrand.YOUTUBE -> Brush.linearGradient(listOf(Color(0xFFFF0000), Color(0xFFE60000)))
        KnownBrand.WIKIPEDIA -> Brush.linearGradient(listOf(Color.White, Color.White))
        KnownBrand.GOOGLE -> Brush.linearGradient(listOf(Color.White, Color.White))
        KnownBrand.GITHUB -> Brush.linearGradient(listOf(Color.White, Color.White))
        KnownBrand.INSTAGRAM -> Brush.linearGradient(
            listOf(Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976), Color(0xFF962FBF), Color(0xFF4F5BD5))
        )
        KnownBrand.FACEBOOK -> Brush.linearGradient(listOf(Color(0xFF1877F2), Color(0xFF0E62D0)))
        KnownBrand.LINKEDIN -> Brush.linearGradient(listOf(Color(0xFF0A66C2), Color(0xFF004182)))
        KnownBrand.DUCKDUCKGO -> Brush.linearGradient(listOf(Color(0xFFEC6B3E), Color(0xFFDE5833)))
        KnownBrand.BING -> Brush.linearGradient(listOf(Color(0xFF00B4D8), Color(0xFF0077B6)))
        KnownBrand.HACKERNEWS -> Brush.linearGradient(listOf(Color(0xFFFF7A18), Color(0xFFFF5B00)))
        KnownBrand.STACKOVERFLOW -> Brush.linearGradient(listOf(Color(0xFFF48024), Color(0xFFDA670B)))
        KnownBrand.BAIDU -> Brush.linearGradient(listOf(Color(0xFF3385FF), Color(0xFF2932E1)))
        KnownBrand.BILIBILI -> Brush.linearGradient(listOf(Color(0xFFFB7299), Color(0xFFEA547F)))
        KnownBrand.ZHIHU -> Brush.linearGradient(listOf(Color(0xFF0066FF), Color(0xFF0052CC)))
        KnownBrand.WEIBO -> Brush.linearGradient(listOf(Color(0xFFE6162D), Color(0xFFC8102E)))
        KnownBrand.JD -> Brush.linearGradient(listOf(Color(0xFFE1251B), Color(0xFFC81623)))
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgBrush, CircleShape)
            .then(borderModifier)
    ) {
        when (brand) {
            KnownBrand.WIKIPEDIA -> Text(
                text = "W",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = (size.value * 0.56f).sp,
                color = Color(0xFF111827)
            )
            KnownBrand.FACEBOOK -> Text(
                text = "f",
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.62f).sp,
                color = Color.White
            )
            KnownBrand.LINKEDIN -> Text(
                text = "in",
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.44f).sp,
                color = Color.White
            )
            KnownBrand.HACKERNEWS -> Text(
                text = "Y",
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.52f).sp,
                color = Color.White
            )
            KnownBrand.PINTEREST -> Text(
                text = "P",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.58f).sp,
                color = Color.White
            )
            KnownBrand.ZHIHU -> Text(
                text = "知",
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.46f).sp,
                color = Color.White
            )
            KnownBrand.BAIDU -> Text(
                text = "百",
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.46f).sp,
                color = Color.White
            )
            KnownBrand.BILIBILI -> Text(
                text = "B",
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.50f).sp,
                color = Color.White
            )
            KnownBrand.WEIBO -> Text(
                text = "微",
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.44f).sp,
                color = Color.White
            )
            KnownBrand.JD -> Text(
                text = "JD",
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.40f).sp,
                color = Color.White
            )
            KnownBrand.AMAZON -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawAmazonMark()
            }
            KnownBrand.GOOGLE -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawGoogleG()
            }
            KnownBrand.YOUTUBE -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawYouTubeMark()
            }
            KnownBrand.X -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawXMark()
            }
            KnownBrand.REDDIT -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawRedditMark()
            }
            KnownBrand.GITHUB -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawGitHubMark()
            }
            KnownBrand.SPOTIFY -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawSpotifyWaves()
            }
            KnownBrand.AIRBNB -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawAirbnbMark()
            }
            KnownBrand.DUOLINGO -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawDuolingoOwl()
            }
            KnownBrand.INSTAGRAM -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawInstagramCamera()
            }
            KnownBrand.DUCKDUCKGO -> Text(
                text = "D",
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.48f).sp,
                color = Color.White
            )
            KnownBrand.BING -> Text(
                text = "b",
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.52f).sp,
                color = Color.White
            )
            KnownBrand.STACKOVERFLOW -> Text(
                text = "S",
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.48f).sp,
                color = Color.White
            )
        }
    }
}

private fun DrawScope.drawYouTubeMark() {
    val w = size.width
    val h = size.height
    val boxW = w * 0.58f
    val boxH = h * 0.41f
    val left = (w - boxW) / 2f
    val top = (h - boxH) / 2f
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(boxH * 0.28f, boxH * 0.28f)
    )
    val cx = w / 2f
    val cy = h / 2f
    val play = Path().apply {
        moveTo(cx - boxW * 0.13f, cy - boxH * 0.22f)
        lineTo(cx + boxW * 0.20f, cy)
        lineTo(cx - boxW * 0.13f, cy + boxH * 0.22f)
        close()
    }
    drawPath(play, color = Color(0xFFFF0000))
}

private fun DrawScope.drawXMark() {
    val w = size.width
    val h = size.height
    val stroke = w * 0.055f
    val padX = w * 0.27f
    val padY = h * 0.25f
    // Thick diagonal top-right to bottom-left
    drawLine(
        color = Color.White,
        start = Offset(w - padX, padY),
        end = Offset(padX, h - padY),
        strokeWidth = stroke * 1.15f,
        cap = StrokeCap.Square
    )
    // Outlined ribbon diagonal top-left to bottom-right
    val ribbon = Path().apply {
        moveTo(padX - stroke * 0.4f, padY)
        lineTo(padX + stroke * 1.55f, padY)
        lineTo(w - padX + stroke * 0.4f, h - padY)
        lineTo(w - padX - stroke * 1.55f, h - padY)
        close()
    }
    drawPath(ribbon, color = Color.Black)
    drawPath(ribbon, color = Color.White, style = Stroke(width = stroke * 0.85f, join = StrokeJoin.Miter))
}

private fun DrawScope.drawGoogleG() {
    val w = size.width
    val h = size.height
    val r = w * 0.28f
    val stroke = w * 0.135f
    val topLeft = Offset(w / 2f - r, h / 2f - r)
    val arcSize = Size(r * 2f, r * 2f)

    // Red top
    drawArc(Color(0xFFEA4335), startAngle = 215f, sweepAngle = 105f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
    // Yellow left
    drawArc(Color(0xFFFBBC05), startAngle = 140f, sweepAngle = 80f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
    // Green bottom
    drawArc(Color(0xFF34A853), startAngle = 40f, sweepAngle = 105f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
    // Blue right
    drawArc(Color(0xFF4285F4), startAngle = -10f, sweepAngle = 55f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
    // Blue horizontal bar
    drawLine(
        color = Color(0xFF4285F4),
        start = Offset(w * 0.50f, h * 0.50f),
        end = Offset(w * 0.50f + r + stroke * 0.45f, h * 0.50f),
        strokeWidth = stroke,
        cap = StrokeCap.Butt
    )
}

private fun DrawScope.drawRedditMark() {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h * 0.55f
    // Antenna
    drawLine(Color.White, Offset(cx, cy - h * 0.17f), Offset(cx + w * 0.04f, cy - h * 0.30f), strokeWidth = w * 0.042f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(cx + w * 0.04f, cy - h * 0.30f), Offset(cx + w * 0.17f, cy - h * 0.27f), strokeWidth = w * 0.042f, cap = StrokeCap.Round)
    drawCircle(Color.White, radius = w * 0.055f, center = Offset(cx + w * 0.20f, cy - h * 0.26f))
    // Ears
    drawCircle(Color.White, radius = w * 0.075f, center = Offset(cx - w * 0.25f, cy - h * 0.04f))
    drawCircle(Color.White, radius = w * 0.075f, center = Offset(cx + w * 0.25f, cy - h * 0.04f))
    // Head oval
    drawOval(
        color = Color.White,
        topLeft = Offset(cx - w * 0.25f, cy - h * 0.18f),
        size = Size(w * 0.50f, h * 0.36f)
    )
    // Eyes
    drawCircle(Color(0xFFFF4500), radius = w * 0.048f, center = Offset(cx - w * 0.10f, cy - h * 0.02f))
    drawCircle(Color(0xFFFF4500), radius = w * 0.048f, center = Offset(cx + w * 0.10f, cy - h * 0.02f))
    // Smile
    drawArc(
        color = Color(0xFFFF4500),
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(cx - w * 0.11f, cy + h * 0.01f),
        size = Size(w * 0.22f, h * 0.11f),
        style = Stroke(width = w * 0.036f, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawAmazonMark() {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h * 0.44f
    // Stylized bold dark 'a'
    drawCircle(
        color = Color(0xFF111827),
        radius = w * 0.145f,
        center = Offset(cx - w * 0.01f, cy),
        style = Stroke(width = w * 0.088f)
    )
    drawLine(
        color = Color(0xFF111827),
        start = Offset(cx + w * 0.135f, cy - h * 0.16f),
        end = Offset(cx + w * 0.135f, cy + h * 0.16f),
        strokeWidth = w * 0.088f,
        cap = StrokeCap.Round
    )
    // Orange Amazon smile curve
    val smile = Path().apply {
        moveTo(w * 0.22f, h * 0.65f)
        quadraticTo(w * 0.48f, h * 0.80f, w * 0.74f, h * 0.66f)
    }
    drawPath(smile, color = Color(0xFFFF9900), style = Stroke(width = w * 0.055f, cap = StrokeCap.Round))
    val tip = Path().apply {
        moveTo(w * 0.68f, h * 0.62f)
        lineTo(w * 0.78f, h * 0.64f)
        lineTo(w * 0.74f, h * 0.74f)
    }
    drawPath(tip, color = Color(0xFFFF9900), style = Stroke(width = w * 0.042f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawGitHubMark() {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    // Outer dark circle silhouette with white cat cutout inside
    drawCircle(color = Color(0xFF181717), radius = w * 0.36f, center = Offset(cx, cy))
    // White cat head
    drawOval(Color.White, topLeft = Offset(cx - w * 0.21f, cy - h * 0.15f), size = Size(w * 0.42f, h * 0.32f))
    // Cat ears
    val leftEar = Path().apply {
        moveTo(cx - w * 0.18f, cy - h * 0.07f)
        lineTo(cx - w * 0.18f, cy - h * 0.23f)
        lineTo(cx - w * 0.06f, cy - h * 0.14f)
        close()
    }
    val rightEar = Path().apply {
        moveTo(cx + w * 0.18f, cy - h * 0.07f)
        lineTo(cx + w * 0.18f, cy - h * 0.23f)
        lineTo(cx + w * 0.06f, cy - h * 0.14f)
        close()
    }
    drawPath(leftEar, color = Color.White)
    drawPath(rightEar, color = Color.White)
    // Torso
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(cx - w * 0.11f, cy + h * 0.14f),
        size = Size(w * 0.22f, h * 0.24f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )
}

private fun DrawScope.drawSpotifyWaves() {
    val w = size.width
    val h = size.height
    val strokeW = w * 0.078f
    listOf(
        Triple(0.24f, 0.36f, 0.76f),
        Triple(0.40f, 0.49f, 0.71f),
        Triple(0.56f, 0.62f, 0.66f)
    ).forEach { (l, y, r) ->
        val p = Path().apply {
            moveTo(w * l, h * (y + 0.05f))
            quadraticTo(w * 0.50f, h * (y - 0.10f), w * r, h * (y + 0.08f))
        }
        drawPath(p, color = Color(0xFF0A0A0C), style = Stroke(width = strokeW, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawAirbnbMark() {
    val w = size.width
    val h = size.height
    val p = Path().apply {
        moveTo(w * 0.50f, h * 0.22f)
        cubicTo(w * 0.36f, h * 0.44f, w * 0.26f, h * 0.60f, w * 0.30f, h * 0.71f)
        cubicTo(w * 0.33f, h * 0.79f, w * 0.44f, h * 0.79f, w * 0.50f, h * 0.71f)
        cubicTo(w * 0.56f, h * 0.79f, w * 0.67f, h * 0.79f, w * 0.70f, h * 0.71f)
        cubicTo(w * 0.74f, h * 0.60f, w * 0.64f, h * 0.44f, w * 0.50f, h * 0.22f)
        close()
    }
    drawPath(p, color = Color.White, style = Stroke(width = w * 0.068f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawDuolingoOwl() {
    val w = size.width
    val h = size.height
    val cy = h * 0.50f
    // Big white eyes
    drawCircle(Color.White, radius = w * 0.18f, center = Offset(w * 0.32f, cy - h * 0.02f))
    drawCircle(Color.White, radius = w * 0.18f, center = Offset(w * 0.68f, cy - h * 0.02f))
    // Dark pupils
    drawCircle(Color(0xFF1F2937), radius = w * 0.085f, center = Offset(w * 0.34f, cy - h * 0.02f))
    drawCircle(Color(0xFF1F2937), radius = w * 0.085f, center = Offset(w * 0.66f, cy - h * 0.02f))
    // Beak
    val beak = Path().apply {
        moveTo(w * 0.42f, cy + h * 0.08f)
        lineTo(w * 0.58f, cy + h * 0.08f)
        lineTo(w * 0.50f, cy + h * 0.22f)
        close()
    }
    drawPath(beak, color = Color(0xFFFFB000))
}

private fun DrawScope.drawInstagramCamera() {
    val w = size.width
    val h = size.height
    val rectSize = w * 0.50f
    val left = (w - rectSize) / 2f
    val top = (h - rectSize) / 2f
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(left, top),
        size = Size(rectSize, rectSize),
        cornerRadius = CornerRadius(rectSize * 0.28f, rectSize * 0.28f),
        style = Stroke(width = w * 0.062f)
    )
    drawCircle(
        color = Color.White,
        radius = rectSize * 0.24f,
        center = Offset(w / 2f, h / 2f),
        style = Stroke(width = w * 0.062f)
    )
    drawCircle(
        color = Color.White,
        radius = w * 0.036f,
        center = Offset(left + rectSize * 0.78f, top + rectSize * 0.22f)
    )
}
