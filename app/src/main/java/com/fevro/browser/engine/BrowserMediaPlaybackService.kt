package com.fevro.browser.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.fevro.browser.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BrowserMediaSource {
    WEB_MEDIA,
    TTS
}

enum class BrowserMediaCommand {
    PLAY,
    PAUSE,
    TOGGLE_PLAY_PAUSE,
    NEXT,
    PREVIOUS,
    SEEK_FORWARD,
    SEEK_BACKWARD,
    STOP
}

data class BrowserMediaState(
    val source: BrowserMediaSource = BrowserMediaSource.WEB_MEDIA,
    val tabId: String = "",
    val title: String = "Playing media",
    val subtitle: String = "Fevro Browser",
    val isPlaying: Boolean = false,
    val supportsSkip: Boolean = true,
    val isIncognito: Boolean = false
)

/**
 * In-process bridge linking background media playback notifications & PiP RemoteActions
 * back to the active WebView or Reader TTS engine.
 */
object BrowserMediaHub {
    private val _stateFlow = MutableStateFlow(BrowserMediaState())
    val stateFlow: StateFlow<BrowserMediaState> = _stateFlow.asStateFlow()

    @Volatile
    var currentState: BrowserMediaState = BrowserMediaState()
        private set

    @Volatile
    private var commandHandler: ((source: BrowserMediaSource, tabId: String, command: BrowserMediaCommand) -> Unit)? = null

    fun setCommandHandler(
        handler: (source: BrowserMediaSource, tabId: String, command: BrowserMediaCommand) -> Unit
    ) {
        commandHandler = handler
    }

    fun updateMedia(
        context: Context,
        source: BrowserMediaSource,
        tabId: String,
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        supportsSkip: Boolean = true,
        isIncognito: Boolean = false,
        showNotification: Boolean = true
    ) {
        val safeTitle = if (isIncognito) "Private media" else title.ifBlank { "Playing media" }
        val safeSubtitle = if (isIncognito) "Incognito tab" else subtitle.ifBlank { "Fevro Browser" }
        val next = BrowserMediaState(
            source = source,
            tabId = tabId,
            title = safeTitle,
            subtitle = safeSubtitle,
            isPlaying = isPlaying,
            supportsSkip = supportsSkip,
            isIncognito = isIncognito
        )
        currentState = next
        _stateFlow.value = next
        if (!showNotification) {
            runCatching {
                context.stopService(Intent(context, BrowserMediaPlaybackService::class.java))
            }
            return
        }
        runCatching {
            val intent = Intent(context, BrowserMediaPlaybackService::class.java).apply {
                action = BrowserMediaPlaybackService.ACTION_UPDATE
                putExtra(BrowserMediaPlaybackService.EXTRA_SOURCE, source.name)
                putExtra(BrowserMediaPlaybackService.EXTRA_TAB_ID, tabId)
                putExtra(BrowserMediaPlaybackService.EXTRA_TITLE, next.title)
                putExtra(BrowserMediaPlaybackService.EXTRA_SUBTITLE, next.subtitle)
                putExtra(BrowserMediaPlaybackService.EXTRA_IS_PLAYING, isPlaying)
                putExtra(BrowserMediaPlaybackService.EXTRA_SUPPORTS_SKIP, supportsSkip)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    fun dismissNotification(context: Context, source: BrowserMediaSource? = null) {
        if (source != null && currentState.source != source) return
        runCatching {
            context.stopService(Intent(context, BrowserMediaPlaybackService::class.java))
        }
    }

    fun stopMedia(
        context: Context,
        source: BrowserMediaSource? = null,
        tabId: String? = null
    ) {
        val cur = currentState
        if (source != null && cur.source != source) return
        if (!tabId.isNullOrBlank() && cur.tabId.isNotBlank() && cur.tabId != tabId) return
        currentState = BrowserMediaState()
        _stateFlow.value = BrowserMediaState()
        runCatching {
            context.stopService(Intent(context, BrowserMediaPlaybackService::class.java))
        }
    }

    fun dispatchCommand(command: BrowserMediaCommand) {
        val cur = currentState
        if (cur.tabId.isNotBlank()) {
            commandHandler?.invoke(cur.source, cur.tabId, command)
        }
    }
}

/**
 * Foreground media playback service with a native MediaSession and partial WakeLock so YouTube,
 * music sites, HTML5 video/audio, and Reader TTS continue playing smoothly with lock-screen &
 * Bluetooth headset controls when switching tabs, pressing Home, or locking the screen.
 */
class BrowserMediaPlaybackService : Service() {

    private var mediaSession: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        initMediaSession()
    }

    override fun onDestroy() {
        releaseWakeLock()
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val currentState = BrowserMediaHub.currentState
        updateMediaSession(currentState)
        updateWakeLock(currentState.isPlaying && currentState.tabId.isNotBlank())
        // Always satisfy the foreground service contract before any branch stops the service.
        promoteToForeground(buildNotification(currentState))

        when (intent?.action) {
            ACTION_UPDATE -> {
                if (currentState.tabId.isBlank()) {
                    stopServiceCleanly()
                }
            }
            ACTION_TOGGLE -> {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.TOGGLE_PLAY_PAUSE)
            }
            ACTION_PLAY -> {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PLAY)
            }
            ACTION_PAUSE -> {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PAUSE)
            }
            ACTION_NEXT -> {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.NEXT)
            }
            ACTION_PREV -> {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PREVIOUS)
            }
            ACTION_SEEK_FORWARD -> {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.SEEK_FORWARD)
            }
            ACTION_SEEK_BACKWARD -> {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.SEEK_BACKWARD)
            }
            ACTION_STOP -> {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.STOP)
                BrowserMediaHub.stopMedia(this)
                stopServiceCleanly()
            }
            else -> {
                if (currentState.tabId.isBlank()) {
                    stopServiceCleanly()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun initMediaSession() {
        runCatching {
            val session = MediaSession(this, "FevroBrowserMedia")
            session.setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PLAY)
                }

                override fun onPause() {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PAUSE)
                }

                override fun onStop() {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.STOP)
                    BrowserMediaHub.stopMedia(this@BrowserMediaPlaybackService)
                    stopServiceCleanly()
                }

                override fun onSkipToNext() {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.SEEK_FORWARD)
                }

                override fun onSkipToPrevious() {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.SEEK_BACKWARD)
                }

                override fun onFastForward() {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.SEEK_FORWARD)
                }

                override fun onRewind() {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.SEEK_BACKWARD)
                }
            })
            session.isActive = true
            mediaSession = session
        }
    }

    private fun updateMediaSession(state: BrowserMediaState) {
        val session = mediaSession ?: return
        runCatching {
            val metadata = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, if (state.isIncognito) "Private media" else state.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, if (state.isIncognito) "Incognito tab" else state.subtitle)
                .build()
            session.setMetadata(metadata)

            val actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_STOP or
                if (state.supportsSkip) {
                    PlaybackState.ACTION_FAST_FORWARD or
                        PlaybackState.ACTION_REWIND or
                        PlaybackState.ACTION_SKIP_TO_NEXT or
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS
                } else 0L

            val pbState = when {
                state.tabId.isBlank() -> PlaybackState.STATE_STOPPED
                state.isPlaying -> PlaybackState.STATE_PLAYING
                else -> PlaybackState.STATE_PAUSED
            }
            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(pbState, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (state.isPlaying) 1f else 0f)
                    .build()
            )
            session.isActive = state.tabId.isNotBlank()
        }
    }

    private fun updateWakeLock(shouldHold: Boolean) {
        if (shouldHold) {
            runCatching {
                val wl = wakeLock ?: (getSystemService(Context.POWER_SERVICE) as? PowerManager)
                    ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fevro:media_playback")
                    ?.apply { setReferenceCounted(false) }
                    ?.also { wakeLock = it }
                if (wl != null && !wl.isHeld) {
                    // Timed safety cap (4h) so CPU wake lock can never leak indefinitely
                    wl.acquire(4L * 60L * 60L * 1000L)
                }
            }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun stopServiceCleanly() {
        releaseWakeLock()
        runCatching { mediaSession?.isActive = false }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun promoteToForeground(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun buildNotification(state: BrowserMediaState): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        } ?: Intent()
        val openPending = PendingIntent.getActivity(
            this,
            100,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevPending = servicePendingIntent(ACTION_SEEK_BACKWARD, 101)
        val togglePending = servicePendingIntent(ACTION_TOGGLE, 102)
        val nextPending = servicePendingIntent(ACTION_SEEK_FORWARD, 103)
        val stopPending = servicePendingIntent(ACTION_STOP, 104)

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setPriority(Notification.PRIORITY_LOW)
        }

        builder
            .setSmallIcon(R.drawable.fevro_browser_icon)
            .setContentTitle(if (state.isIncognito) "Private media" else state.title)
            .setContentText(
                if (state.isIncognito) {
                    if (state.isPlaying) "Incognito tab • Playing" else "Incognito tab • Paused"
                } else {
                    if (state.isPlaying) "${state.subtitle} • Playing" else "${state.subtitle} • Paused"
                }
            )
            .setContentIntent(openPending)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(
                if (state.isIncognito) Notification.VISIBILITY_SECRET else Notification.VISIBILITY_PUBLIC
            )

        val compactActions = mutableListOf<Int>()
        var idx = 0
        if (state.supportsSkip) {
            @Suppress("DEPRECATION")
            builder.addAction(android.R.drawable.ic_media_rew, "-10s", prevPending)
            compactActions.add(idx++)
        }
        @Suppress("DEPRECATION")
        builder.addAction(
            if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (state.isPlaying) "Pause" else "Play",
            togglePending
        )
        compactActions.add(idx++)
        if (state.supportsSkip) {
            @Suppress("DEPRECATION")
            builder.addAction(android.R.drawable.ic_media_ff, "+10s", nextPending)
            compactActions.add(idx++)
        }
        @Suppress("DEPRECATION")
        builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)

        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(*compactActions.toIntArray())
        mediaSession?.sessionToken?.let { mediaStyle.setMediaSession(it) }
        builder.setStyle(mediaStyle)

        return builder.build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, BrowserMediaPlaybackService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Media Playback",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Background audio and video playback controls for web pages"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "fevro_media_playback_channel"
        private const val NOTIFICATION_ID = 4202
        const val ACTION_UPDATE = "com.fevro.browser.media.UPDATE"
        const val ACTION_PLAY = "com.fevro.browser.media.PLAY"
        const val ACTION_PAUSE = "com.fevro.browser.media.PAUSE"
        const val ACTION_TOGGLE = "com.fevro.browser.media.TOGGLE"
        const val ACTION_NEXT = "com.fevro.browser.media.NEXT"
        const val ACTION_PREV = "com.fevro.browser.media.PREV"
        const val ACTION_SEEK_FORWARD = "com.fevro.browser.media.SEEK_FORWARD"
        const val ACTION_SEEK_BACKWARD = "com.fevro.browser.media.SEEK_BACKWARD"
        const val ACTION_STOP = "com.fevro.browser.media.STOP"
        const val EXTRA_SOURCE = "extra_source"
        const val EXTRA_TAB_ID = "extra_tab_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_SUPPORTS_SKIP = "extra_supports_skip"
    }
}
