package com.aquos.dynamicisland.data

import android.app.PendingIntent
import android.graphics.Bitmap
import android.media.session.MediaController
import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArraySet

data class MusicState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val albumArt: Bitmap? = null,
    val accentColor: Int = 0xFF30D158.toInt(),
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val lastUpdateElapsedMs: Long = 0L,
    val packageName: String = "",
    val sessionActivity: PendingIntent? = null,
    val controller: MediaController? = null
)

data class PrivacyIndicatorState(
    val isCallByAudio: Boolean = false,
    val isCallByNotification: Boolean = false,
    val callStartTimeMs: Long = 0L,
    val isRecordingVideo: Boolean = false,
    val isScreenRecordByDisplay: Boolean = false,
    val isScreenRecordByNotification: Boolean = false,
    val isCameraActive: Boolean = false
) {
    val isInCall: Boolean
        get() = isCallByAudio || isCallByNotification

    val isScreenRecording: Boolean
        get() = isScreenRecordByDisplay || isScreenRecordByNotification

    val showYellowDot: Boolean
        get() = isInCall
}

object IslandStateBus {

    interface Listener {
        fun onIslandStateChanged()
    }

    private val listeners = CopyOnWriteArraySet<Listener>()

    @Volatile
    var musicState: MusicState = MusicState()
        private set

    @Volatile
    var privacyState: PrivacyIndicatorState = PrivacyIndicatorState()
        private set

    @Volatile
    var testCallOverride: Boolean = false
        private set

    @Volatile
    var testRecordOverride: Boolean = false
        private set

    @Volatile
    var testMusicOverride: Boolean = false
        private set

    @Volatile
    var isAccessibilityOverlayActive: Boolean = false

    fun registerListener(listener: Listener) {
        listeners.add(listener)
    }

    fun unregisterListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun updateMusicState(state: MusicState) {
        musicState = state
        notifyChanged()
    }

    fun updatePrivacyState(transform: (PrivacyIndicatorState) -> PrivacyIndicatorState) {
        val prev = privacyState
        val rawNext = transform(prev)
        val startTime = when {
            rawNext.isInCall && prev.callStartTimeMs == 0L -> SystemClock.elapsedRealtime()
            !rawNext.isInCall -> 0L
            else -> prev.callStartTimeMs
        }
        val next = rawNext.copy(callStartTimeMs = startTime)
        if (next != prev) {
            privacyState = next
            notifyChanged()
        }
    }

    fun toggleTestCall(): Boolean {
        testCallOverride = !testCallOverride
        notifyChanged()
        return testCallOverride
    }

    fun toggleTestRecord(): Boolean {
        testRecordOverride = !testRecordOverride
        notifyChanged()
        return testRecordOverride
    }

    fun toggleTestMusic(): Boolean {
        testMusicOverride = !testMusicOverride
        notifyChanged()
        return testMusicOverride
    }

    fun notifyConfigChanged() {
        notifyChanged()
    }

    fun getEffectiveMusicState(): MusicState {
        if (testMusicOverride && !musicState.isActive) {
            return MusicState(
                isActive = true,
                isPlaying = true,
                title = "夜に駆ける (預覽音樂)",
                artist = "YOASOBI · AQUOS R9",
                albumArt = null,
                accentColor = 0xFFFF2D55.toInt(),
                durationMs = 258_000L,
                positionMs = 84_000L,
                lastUpdateElapsedMs = SystemClock.elapsedRealtime(),
                packageName = "com.aquos.dynamicisland"
            )
        }
        return musicState
    }

    fun getEffectiveYellowDot(): Boolean = privacyState.showYellowDot || testCallOverride

    fun getEffectiveRedDot(includeCamera: Boolean): Boolean {
        val realRed = privacyState.isRecordingVideo ||
            privacyState.isScreenRecording ||
            (includeCamera && privacyState.isCameraActive)
        return realRed || testRecordOverride
    }

    private fun notifyChanged() {
        for (l in listeners) {
            l.onIslandStateChanged()
        }
    }
}
