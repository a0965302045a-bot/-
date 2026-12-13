package com.aquos.dynamicisland.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.aquos.dynamicisland.MainActivity
import com.aquos.dynamicisland.R
import com.aquos.dynamicisland.data.IslandStateBus
import com.aquos.dynamicisland.ui.DynamicIslandController

class DynamicIslandOverlayService : Service() {

    private var islandController: DynamicIslandController? = null
    private var privacyMonitor: PrivacyMonitor? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        if (!IslandStateBus.isAccessibilityOverlayActive && Settings.canDrawOverlays(this)) {
            islandController = DynamicIslandController(
                context = this,
                windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            ).also { it.attach() }
            privacyMonitor = PrivacyMonitor(this).also { it.start() }
        } else {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (IslandStateBus.isAccessibilityOverlayActive) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        islandController?.onConfigurationChanged(newConfig)
    }

    override fun onDestroy() {
        super.onDestroy()
        privacyMonitor?.stop()
        privacyMonitor = null
        islandController?.detach()
        islandController = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundNotification() {
        val channelId = "aquos_dynamic_island_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(channelId) == null) {
            val ch = NotificationChannel(
                channelId,
                "動態島運行中",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }

        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle("動態島 R9 運行中")
            .setContentText("點擊開啟設定或微調鏡頭對齊位置")
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1001, notification)
        }
    }

    companion object {
        fun start(context: Context) {
            if (IslandStateBus.isAccessibilityOverlayActive) return
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, DynamicIslandOverlayService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DynamicIslandOverlayService::class.java))
        }
    }
}
