package com.fevro.browser.ui.components

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Native touch-aware FrameLayout that intercepts:
 * 1. Downward pull-to-refresh gestures ONLY when the hosted WebView is at scrollY == 0.
 * 2. Edge-swipe back/forward navigation ONLY when a drag starts within 28dp of the left or right edge
 *    and swipeNavigateEnabled is active, preserving in-page horizontal carousels and pinch-to-zoom.
 */
private class PullToRefreshWebViewHost(context: Context) : FrameLayout(context) {
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val density = resources.displayMetrics.density
    private val triggerDistancePx = 92f * density
    private val maxPullPx = 156f * density
    private val edgeZonePx = 28f * density
    private val edgeSwipeTriggerPx = 76f * density

    var pullEnabled: Boolean = true
    var swipeNavigateEnabled: Boolean = true
    var isRefreshing: Boolean = false
    var onPullProgressChanged: (Float) -> Unit = {}
    var onRefreshTriggered: () -> Unit = {}
    var onEdgeSwipeProgressChanged: (direction: Int, progress: Float) -> Unit = { _, _ -> }
    var onSwipeBack: () -> Unit = {}
    var onSwipeForward: () -> Unit = {}

    private var startX = 0f
    private var startY = 0f
    private var isDraggingDown = false
    private var edgeSwipeDirection = 0 // -1 = back (left edge -> right), +1 = forward (right edge -> left)
    private var currentPullPx = 0f
    private var currentEdgeSwipePx = 0f

    private fun hostedWebView(): WebView? {
        return (0 until childCount).firstNotNullOfOrNull { getChildAt(it) as? WebView }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.pointerCount > 1) {
            if (isDraggingDown) resetPull(trigger = false)
            if (edgeSwipeDirection != 0) resetEdgeSwipe(trigger = false)
            return false
        }
        val wv = hostedWebView() ?: return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                isDraggingDown = false
                edgeSwipeDirection = 0
                currentPullPx = 0f
                currentEdgeSwipePx = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = ev.y - startY
                val dx = ev.x - startX
                if (pullEnabled && !isRefreshing) {
                    val atVeryTop = wv.scrollY <= 0 && !wv.canScrollVertically(-1)
                    if (atVeryTop && dy > touchSlop * 1.5f && dy > abs(dx) * 1.4f) {
                        isDraggingDown = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                }
                if (swipeNavigateEnabled && width > 0) {
                    val horizontalDominant = abs(dx) > touchSlop * 1.5f && abs(dx) > abs(dy) * 1.6f
                    if (horizontalDominant) {
                        if (startX <= edgeZonePx && dx > 0f && wv.canGoBack()) {
                            edgeSwipeDirection = -1
                            parent?.requestDisallowInterceptTouchEvent(true)
                            return true
                        }
                        if (startX >= (width - edgeZonePx) && dx < 0f && wv.canGoForward()) {
                            edgeSwipeDirection = 1
                            parent?.requestDisallowInterceptTouchEvent(true)
                            return true
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDraggingDown = false
                edgeSwipeDirection = 0
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isDraggingDown) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val rawDy = (event.y - startY).coerceAtLeast(0f)
                    currentPullPx = (rawDy * 0.52f).coerceIn(0f, maxPullPx)
                    val fraction = (currentPullPx / triggerDistancePx).coerceIn(0f, 1.25f)
                    onPullProgressChanged(fraction)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val shouldRefresh = currentPullPx >= triggerDistancePx
                    resetPull(trigger = shouldRefresh)
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    resetPull(trigger = false)
                    return true
                }
            }
            return true
        }

        if (edgeSwipeDirection != 0) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val rawDx = if (edgeSwipeDirection < 0) (event.x - startX) else (startX - event.x)
                    currentEdgeSwipePx = rawDx.coerceIn(0f, edgeSwipeTriggerPx * 1.4f)
                    val fraction = (currentEdgeSwipePx / edgeSwipeTriggerPx).coerceIn(0f, 1.2f)
                    onEdgeSwipeProgressChanged(edgeSwipeDirection, fraction)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val shouldTrigger = currentEdgeSwipePx >= edgeSwipeTriggerPx
                    resetEdgeSwipe(trigger = shouldTrigger)
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    resetEdgeSwipe(trigger = false)
                    return true
                }
            }
            return true
        }

        return super.onTouchEvent(event)
    }

    private fun resetPull(trigger: Boolean) {
        isDraggingDown = false
        currentPullPx = 0f
        onPullProgressChanged(0f)
        if (trigger) {
            onRefreshTriggered()
        }
    }

    private fun resetEdgeSwipe(trigger: Boolean) {
        val dir = edgeSwipeDirection
        edgeSwipeDirection = 0
        currentEdgeSwipePx = 0f
        onEdgeSwipeProgressChanged(0, 0f)
        if (trigger) {
            if (dir < 0) onSwipeBack() else if (dir > 0) onSwipeForward()
        }
    }
}

/**
 * Hosts a WebView with reliable native pull-to-refresh and edge-swipe back/forward gestures.
 * Page-load progress is rendered solely by the active omnibox bar to avoid
 * duplicate top and bottom progress indicators.
 */
@Composable
fun WebViewViewportWithRefreshAndProgress(
    webView: WebView,
    isLoading: Boolean,
    @Suppress("UNUSED_PARAMETER") loadProgress: Int,
    pullToRefreshEnabled: Boolean,
    onRefresh: () -> Unit,
    swipeNavigateEnabled: Boolean = true,
    onSwipeBack: () -> Unit = {},
    onSwipeForward: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var pullFraction by remember { mutableFloatStateOf(0f) }
    var triggeredRefresh by remember(webView) { mutableStateOf(false) }
    var edgeSwipeDir by remember { mutableIntStateOf(0) }
    var edgeSwipeFraction by remember { mutableFloatStateOf(0f) }

    if (!isLoading && triggeredRefresh) {
        triggeredRefresh = false
    }

    val density = LocalDensity.current
    val maxIndicatorOffsetPx = with(density) { 56.dp.toPx() }
    val showPullIndicator = pullFraction > 0.04f || (triggeredRefresh && isLoading)
    val indicatorOffsetY = if (triggeredRefresh && isLoading) {
        with(density) { 18.dp.toPx() }.roundToInt()
    } else {
        (pullFraction.coerceIn(0f, 1.15f) * maxIndicatorOffsetPx - with(density) { 20.dp.toPx() }).roundToInt()
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PullToRefreshWebViewHost(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { host ->
                host.pullEnabled = pullToRefreshEnabled
                host.swipeNavigateEnabled = swipeNavigateEnabled
                host.isRefreshing = triggeredRefresh && isLoading
                host.onPullProgressChanged = { pullFraction = it }
                host.onRefreshTriggered = {
                    triggeredRefresh = true
                    onRefresh()
                }
                host.onEdgeSwipeProgressChanged = { dir, fraction ->
                    edgeSwipeDir = dir
                    edgeSwipeFraction = fraction
                }
                host.onSwipeBack = onSwipeBack
                host.onSwipeForward = onSwipeForward
                if (host.childCount != 1 || host.getChildAt(0) !== webView) {
                    host.removeAllViews()
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    host.addView(
                        webView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("webview_host")
        )

        // Smooth Material 3 Pull-to-Refresh floating indicator pill
        if (showPullIndicator) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, indicatorOffsetY) }
                    .size(40.dp)
                    .alpha(if (triggeredRefresh && isLoading) 1f else pullFraction.coerceIn(0.25f, 1f))
                    .testTag("webview_pull_refresh_indicator")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (triggeredRefresh && isLoading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Pull to refresh",
                            tint = if (pullFraction >= 1f) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(pullFraction * 270f)
                        )
                    }
                }
            }
        }

        // Edge-swipe Back / Forward visual indicator
        if (edgeSwipeDir != 0 && edgeSwipeFraction > 0.08f) {
            val isBack = edgeSwipeDir < 0
            val slidePx = (edgeSwipeFraction.coerceIn(0f, 1.1f) * with(density) { 40.dp.toPx() }).roundToInt()
            Surface(
                shape = CircleShape,
                color = if (edgeSwipeFraction >= 1f) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(if (isBack) Alignment.CenterStart else Alignment.CenterEnd)
                    .offset { IntOffset(if (isBack) slidePx - 24 else 24 - slidePx, 0) }
                    .size(42.dp)
                    .alpha(edgeSwipeFraction.coerceIn(0.3f, 1f))
                    .testTag(if (isBack) "webview_edge_swipe_back" else "webview_edge_swipe_forward")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isBack) Icons.AutoMirrored.Rounded.ArrowBack else Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = if (isBack) "Swipe back" else "Swipe forward",
                        tint = if (edgeSwipeFraction >= 1f) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
