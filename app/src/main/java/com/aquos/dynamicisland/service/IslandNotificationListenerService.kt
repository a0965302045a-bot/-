package com.aquos.dynamicisland.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aquos.dynamicisland.data.IslandStateBus
import com.aquos.dynamicisland.data.MusicState

class IslandNotificationListenerService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val activeSessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            bindBestMediaController(controllers.orEmpty())
        }

    private val mediaCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushMusicState(activeController)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushMusicState(activeController)
        }

        override fun onSessionDestroyed() {
            refreshActiveMediaSessions()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val component = ComponentName(this, IslandNotificationListenerService::class.java)
        try {
            mediaSessionManager?.addOnActiveSessionsChangedListener(activeSessionsListener, component)
            refreshActiveMediaSessions()
        } catch (_: Exception) {
        }
        scanActiveNotificationsForCallAndRecord()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        cleanupMedia()
    }

    override fun onDestroy() {
        super.onDestroy()
        cleanupMedia()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshActiveMediaSessions()
        scanActiveNotificationsForCallAndRecord()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshActiveMediaSessions()
        scanActiveNotificationsForCallAndRecord()
    }

    private fun cleanupMedia() {
        try {
            activeController?.unregisterCallback(mediaCallback)
        } catch (_: Exception) {
        }
        activeController = null
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener)
        } catch (_: Exception) {
        }
    }

    private fun refreshActiveMediaSessions() {
        val component = ComponentName(this, IslandNotificationListenerService::class.java)
        try {
            val controllers = mediaSessionManager?.getActiveSessions(component).orEmpty()
            bindBestMediaController(controllers)
        } catch (_: Exception) {
        }
    }

    private fun bindBestMediaController(controllers: List<MediaController>) {
        val best = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING ||
                it.playbackState?.state == PlaybackState.STATE_BUFFERING
        } ?: controllers.firstOrNull {
            val st = it.playbackState?.state
            (st == PlaybackState.STATE_PAUSED) &&
                !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank()
        }

        if (best?.sessionToken != activeController?.sessionToken) {
            try {
                activeController?.unregisterCallback(mediaCallback)
            } catch (_: Exception) {
            }
            activeController = best
            try {
                activeController?.registerCallback(mediaCallback)
            } catch (_: Exception) {
            }
        }
        pushMusicState(activeController)
    }

    private fun pushMusicState(controller: MediaController?) {
        if (controller == null) {
            IslandStateBus.updateMusicState(MusicState(isActive = false))
            return
        }

        val pb = controller.playbackState
        val stateCode = pb?.state ?: PlaybackState.STATE_NONE
        val isPlaying = stateCode == PlaybackState.STATE_PLAYING || stateCode == PlaybackState.STATE_BUFFERING
        val isActive = isPlaying || stateCode == PlaybackState.STATE_PAUSED

        if (!isActive) {
            IslandStateBus.updateMusicState(MusicState(isActive = false))
            return
        }

        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: "音樂播放中"
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val art: Bitmap? = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val position = pb?.position ?: 0L
        val accent = extractAccentColor(art)

        IslandStateBus.updateMusicState(
            MusicState(
                isActive = true,
                isPlaying = isPlaying,
                title = title,
                artist = artist,
                albumArt = art,
                accentColor = accent,
                durationMs = duration,
                positionMs = position,
                lastUpdateElapsedMs = SystemClock.elapsedRealtime(),
                packageName = controller.packageName ?: "",
                sessionActivity = controller.sessionActivity,
                controller = controller
            )
        )
    }

    private fun scanActiveNotificationsForCallAndRecord() {
        val list = try {
            activeNotifications?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        var hasCallNotif = false
        var hasRecordNotif = false

        for (sbn in list) {
            val n = sbn.notification ?: continue
            val extras = n.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase() ?: ""
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.lowercase() ?: ""
            val pkg = sbn.packageName.lowercase()
            val combined = "$title $text $pkg"

            if (n.category == Notification.CATEGORY_CALL ||
                (sbn.isOngoing && (
                    combined.contains("通話中") ||
                        combined.contains("ongoing call") ||
                        combined.contains("voice call") ||
                        combined.contains("來電") ||
                        combined.contains("語音通話") ||
                        combined.contains("視訊通話")
                    ))
            ) {
                hasCallNotif = true
            }

            if (sbn.isOngoing && (
                    combined.contains("螢幕錄影") ||
                        combined.contains("螢幕錄製") ||
                        combined.contains("正在錄製") ||
                        combined.contains("正在錄影") ||
                        combined.contains("錄屏") ||
                        combined.contains("screen record") ||
                        combined.contains("recording screen") ||
                        combined.contains("screenrecorder")
                    )
            ) {
                hasRecordNotif = true
            }
        }

        IslandStateBus.updatePrivacyState { current ->
            current.copy(
                isCallByNotification = hasCallNotif,
                isScreenRecordByNotification = hasRecordNotif
            )
        }
    }

    private fun extractAccentColor(bitmap: Bitmap?): Int {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
            return 0xFF30D158.toInt()
        }
        return try {
            val small = Bitmap.createScaledBitmap(bitmap, 8, 8, true)
            var bestColor = 0xFF30D158.toInt()
            var bestScore = -1f
            val hsv = FloatArray(3)
            for (x in 0 until small.width) {
                for (y in 0 until small.height) {
                    val c = small.getPixel(x, y)
                    Color.colorToHSV(c, hsv)
                    val score = hsv[1] * 0.7f + hsv[2] * 0.3f
                    if (hsv[2] > 0.35f && score > bestScore) {
                        bestScore = score
                        bestColor = c
                    }
                }
            }
            bestColor
        } catch (_: Exception) {
            0xFF30D158.toInt()
        }
    }
}
