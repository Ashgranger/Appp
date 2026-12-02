package com.example.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

enum class BrowserMediaSource {
    TTS,
    WEB_MEDIA
}

enum class BrowserMediaCommand {
    PLAY,
    PAUSE,
    TOGGLE_PLAY_PAUSE,
    NEXT,
    PREVIOUS,
    STOP
}

data class BrowserMediaState(
    val source: BrowserMediaSource = BrowserMediaSource.WEB_MEDIA,
    val tabId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val isPlaying: Boolean = false,
    val isActive: Boolean = false,
    val supportsSkip: Boolean = true
)

/**
 * Coordinates lock screen & notification media controls between Reader TTS,
 * background WebView HTML5 audio/video, and BrowserMediaPlaybackService.
 */
object BrowserMediaHub {
    @Volatile
    var currentState: BrowserMediaState = BrowserMediaState()
        private set

    @Volatile
    private var commandHandler: ((BrowserMediaSource, String, BrowserMediaCommand) -> Unit)? = null

    fun setCommandHandler(handler: (BrowserMediaSource, String, BrowserMediaCommand) -> Unit) {
        commandHandler = handler
    }

    fun dispatchCommand(command: BrowserMediaCommand) {
        val state = currentState
        if (!state.isActive) return
        commandHandler?.invoke(state.source, state.tabId, command)
    }

    fun updateMedia(
        context: Context,
        source: BrowserMediaSource,
        tabId: String,
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        supportsSkip: Boolean = true
    ) {
        val cleanTitle = title.trim().ifBlank {
            if (source == BrowserMediaSource.TTS) "Fevro Reader" else "Fevro Media"
        }
        val cleanSubtitle = subtitle.trim().ifBlank {
            if (source == BrowserMediaSource.TTS) "Read Aloud" else "Fevro Browser"
        }
        currentState = BrowserMediaState(
            source = source,
            tabId = tabId,
            title = cleanTitle,
            subtitle = cleanSubtitle,
            isPlaying = isPlaying,
            isActive = true,
            supportsSkip = supportsSkip
        )
        BrowserMediaPlaybackService.startOrUpdate(context.applicationContext)
    }

    fun stopMedia(context: Context, source: BrowserMediaSource? = null, tabId: String? = null) {
        val cur = currentState
        if (!cur.isActive) return
        if (source != null && cur.source != source) return
        if (tabId != null && cur.tabId.isNotBlank() && cur.tabId != tabId) return
        currentState = BrowserMediaState()
        BrowserMediaPlaybackService.stop(context.applicationContext)
    }
}

/**
 * Foreground Media Playback service providing lock screen controls, notification shade
 * media card (Notification.MediaStyle), and Bluetooth / hardware media button support
 * for both Reader Mode TTS and WebView background audio/video playback.
 */
class BrowserMediaPlaybackService : Service() {

    private var mediaSession: MediaSession? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var isForegroundStarted = false

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (BrowserMediaHub.currentState.isPlaying) {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PAUSE)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ensureNotificationChannel()
        initMediaSession()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PLAY)
            ACTION_PAUSE -> BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PAUSE)
            ACTION_TOGGLE -> BrowserMediaHub.dispatchCommand(BrowserMediaCommand.TOGGLE_PLAY_PAUSE)
            ACTION_NEXT -> BrowserMediaHub.dispatchCommand(BrowserMediaCommand.NEXT)
            ACTION_PREV -> BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PREVIOUS)
            ACTION_STOP -> {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.STOP)
                stopPlaybackService()
                return START_NOT_STICKY
            }
            else -> {
                val state = BrowserMediaHub.currentState
                if (!state.isActive) {
                    stopPlaybackService()
                    return START_NOT_STICKY
                }
                syncSessionAndNotification(state)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        abandonAudioFocus()
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        isForegroundStarted = false
        super.onDestroy()
    }

    private fun initMediaSession() {
        val session = MediaSession(this, "FevroBrowserMediaSession")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PLAY)
            }

            override fun onPause() {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PAUSE)
            }

            override fun onSkipToNext() {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.NEXT)
            }

            override fun onSkipToPrevious() {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.PREVIOUS)
            }

            override fun onStop() {
                BrowserMediaHub.dispatchCommand(BrowserMediaCommand.STOP)
                stopPlaybackService()
            }
        })
        session.isActive = true
        mediaSession = session
    }

    private fun syncSessionAndNotification(state: BrowserMediaState) {
        if (state.isPlaying) {
            requestAudioFocus()
        }

        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or
            if (state.supportsSkip) {
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
            } else 0L

        val playbackState = PlaybackState.Builder()
            .setActions(actions)
            .setState(
                if (state.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                if (state.isPlaying) 1.0f else 0.0f
            )
            .build()

        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, state.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, state.subtitle)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, state.title)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, state.subtitle)
            .build()

        mediaSession?.setPlaybackState(playbackState)
        mediaSession?.setMetadata(metadata)
        mediaSession?.isActive = true

        val notification = buildMediaNotification(state)

        if (state.isPlaying) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                isForegroundStarted = true
            } catch (_: Exception) {
                // Graceful fallback on Android 12+ if foreground start is restricted
                postRegularNotificationIfAllowed(notification)
            }
        } else {
            if (isForegroundStarted) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_DETACH)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(false)
                }
                isForegroundStarted = false
            }
            postRegularNotificationIfAllowed(notification)
        }
    }

    private fun postRegularNotificationIfAllowed(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, notification)
    }

    private fun buildMediaNotification(state: BrowserMediaState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        builder
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(state.title)
            .setContentText(state.subtitle)
            .setSubText(if (state.source == BrowserMediaSource.TTS) "Reader Audio" else "Web Audio")
            .setContentIntent(contentPendingIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)

        val compactIndices = mutableListOf<Int>()
        var actionIndex = 0

        if (state.supportsSkip) {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_previous,
                    "Previous",
                    serviceActionPendingIntent(ACTION_PREV, 101)
                ).build()
            )
            compactIndices.add(actionIndex++)
        }

        if (state.isPlaying) {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_pause,
                    "Pause",
                    serviceActionPendingIntent(ACTION_PAUSE, 102)
                ).build()
            )
        } else {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_play,
                    "Play",
                    serviceActionPendingIntent(ACTION_PLAY, 103)
                ).build()
            )
        }
        compactIndices.add(actionIndex++)

        if (state.supportsSkip) {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_next,
                    "Next",
                    serviceActionPendingIntent(ACTION_NEXT, 104)
                ).build()
            )
            compactIndices.add(actionIndex++)
        }

        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                serviceActionPendingIntent(ACTION_STOP, 105)
            ).build()
        )
        if (compactIndices.size < 3) {
            compactIndices.add(actionIndex)
        }

        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(*compactIndices.take(3).toIntArray())
        mediaSession?.sessionToken?.let { token ->
            mediaStyle.setMediaSession(token)
        }
        builder.style = mediaStyle

        return builder.build()
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, BrowserMediaPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Media & Read Aloud Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lock screen and notification playback controls for web audio and Reader Mode TTS"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(audioFocusChangeListener)
        }
    }

    private fun stopPlaybackService() {
        abandonAudioFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID)
        isForegroundStarted = false
        stopSelf()
    }

    companion object {
        private const val CHANNEL_ID = "fevro_media_playback_channel"
        private const val NOTIFICATION_ID = 4201

        private const val ACTION_PLAY = "com.example.media.ACTION_PLAY"
        private const val ACTION_PAUSE = "com.example.media.ACTION_PAUSE"
        private const val ACTION_TOGGLE = "com.example.media.ACTION_TOGGLE"
        private const val ACTION_NEXT = "com.example.media.ACTION_NEXT"
        private const val ACTION_PREV = "com.example.media.ACTION_PREV"
        private const val ACTION_STOP = "com.example.media.ACTION_STOP"

        fun startOrUpdate(context: Context) {
            val intent = Intent(context, BrowserMediaPlaybackService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && BrowserMediaHub.currentState.isPlaying) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure {
                runCatching { context.startService(intent) }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, BrowserMediaPlaybackService::class.java))
            }
        }
    }
}
