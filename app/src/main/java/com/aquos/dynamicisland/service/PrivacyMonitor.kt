package com.aquos.dynamicisland.service

import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.aquos.dynamicisland.data.IslandStateBus
import java.util.concurrent.ConcurrentHashMap

class PrivacyMonitor(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val handler = Handler(Looper.getMainLooper())

    private val unavailableCameras = ConcurrentHashMap.newKeySet<String>()
    private var isStarted = false
    private var isAudioRecordingMic = false
    private var isCamcorderMicActive = false
    private var isVoiceCommMicActive = false

    private val audioPollRunnable = object : Runnable {
        override fun run() {
            evaluateAudioCallState()
            if (isStarted) {
                handler.postDelayed(this, 1200L)
            }
        }
    }

    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
            val list = configs.orEmpty()
            isAudioRecordingMic = list.isNotEmpty()
            isCamcorderMicActive = list.any { cfg ->
                val src = cfg.clientAudioSource
                src == MediaRecorder.AudioSource.CAMCORDER ||
                    src == MediaRecorder.AudioSource.UNPROCESSED
            }
            isVoiceCommMicActive = list.any { cfg ->
                val src = cfg.clientAudioSource
                src == MediaRecorder.AudioSource.VOICE_COMMUNICATION ||
                    src == MediaRecorder.AudioSource.VOICE_CALL
            }
            evaluateAudioCallState()
            evaluateCameraRecordingState()
        }
    }

    private val cameraCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) {
            unavailableCameras.remove(cameraId)
            evaluateCameraRecordingState()
        }

        override fun onCameraUnavailable(cameraId: String) {
            unavailableCameras.add(cameraId)
            evaluateCameraRecordingState()
        }
    }

    fun start() {
        if (isStarted) return
        isStarted = true
        try {
            audioManager.registerAudioRecordingCallback(recordingCallback, handler)
        } catch (_: Exception) {
        }
        try {
            cameraManager.registerAvailabilityCallback(cameraCallback, handler)
        } catch (_: Exception) {
        }
        handler.post(audioPollRunnable)
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        handler.removeCallbacks(audioPollRunnable)
        try {
            audioManager.unregisterAudioRecordingCallback(recordingCallback)
        } catch (_: Exception) {
        }
        try {
            cameraManager.unregisterAvailabilityCallback(cameraCallback)
        } catch (_: Exception) {
        }
    }

    private fun evaluateAudioCallState() {
        val mode = try {
            audioManager.mode
        } catch (_: Exception) {
            AudioManager.MODE_NORMAL
        }

        val inTelecomOrVoipCall = mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mode == AudioManager.MODE_CALL_SCREENING) ||
            isVoiceCommMicActive

        IslandStateBus.updatePrivacyState { current ->
            current.copy(isCallByAudio = inTelecomOrVoipCall)
        }
    }

    private fun evaluateCameraRecordingState() {
        val cameraInUse = unavailableCameras.isNotEmpty()
        val videoRecording = cameraInUse && (isAudioRecordingMic || isCamcorderMicActive)

        IslandStateBus.updatePrivacyState { current ->
            current.copy(
                isCameraActive = cameraInUse,
                isRecordingVideo = videoRecording
            )
        }
    }
}
