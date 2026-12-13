package com.aquos.dynamicisland

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.aquos.dynamicisland.data.IslandPrefs
import com.aquos.dynamicisland.data.IslandStateBus
import com.aquos.dynamicisland.service.DynamicIslandAccessibilityService
import com.aquos.dynamicisland.service.DynamicIslandOverlayService
import com.aquos.dynamicisland.service.IslandNotificationListenerService
import com.google.android.material.switchmaterial.SwitchMaterial

class MainActivity : AppCompatActivity() {

    private lateinit var tvDeviceInfo: TextView
    private lateinit var tvCutoutInfo: TextView
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var tvNotificationStatus: TextView
    private lateinit var tvOverlayStatus: TextView

    private lateinit var switchMasterEnable: SwitchMaterial
    private lateinit var switchPersistent: SwitchMaterial
    private lateinit var switchLandscapeSupport: SwitchMaterial
    private lateinit var switchLandscapeFollowCutout: SwitchMaterial
    private lateinit var switchCameraRedDot: SwitchMaterial

    private lateinit var tvYOffsetLabel: TextView
    private lateinit var seekYOffset: SeekBar
    private lateinit var tvXOffsetLabel: TextView
    private lateinit var seekXOffset: SeekBar
    private lateinit var tvWidthLabel: TextView
    private lateinit var seekPillWidth: SeekBar
    private lateinit var tvHeightLabel: TextView
    private lateinit var seekPillHeight: SeekBar

    private lateinit var btnTestCall: Button
    private lateinit var btnTestRecord: Button
    private lateinit var btnTestMusic: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        setupListeners()
        loadInitialValues()
        requestPostNotificationsIfNeeded()
        detectDeviceAndCutoutInfo()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStatuses()
        if (!isAccessibilityEnabled() && Settings.canDrawOverlays(this) && IslandPrefs.isEnabled(this)) {
            DynamicIslandOverlayService.start(this)
        }
    }

    private fun bindViews() {
        tvDeviceInfo = findViewById(R.id.tvDeviceInfo)
        tvCutoutInfo = findViewById(R.id.tvCutoutInfo)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        tvNotificationStatus = findViewById(R.id.tvNotificationStatus)
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)

        switchMasterEnable = findViewById(R.id.switchMasterEnable)
        switchPersistent = findViewById(R.id.switchPersistent)
        switchLandscapeSupport = findViewById(R.id.switchLandscapeSupport)
        switchLandscapeFollowCutout = findViewById(R.id.switchLandscapeFollowCutout)
        switchCameraRedDot = findViewById(R.id.switchCameraRedDot)

        tvYOffsetLabel = findViewById(R.id.tvYOffsetLabel)
        seekYOffset = findViewById(R.id.seekYOffset)
        tvXOffsetLabel = findViewById(R.id.tvXOffsetLabel)
        seekXOffset = findViewById(R.id.seekXOffset)
        tvWidthLabel = findViewById(R.id.tvWidthLabel)
        seekPillWidth = findViewById(R.id.seekPillWidth)
        tvHeightLabel = findViewById(R.id.tvHeightLabel)
        seekPillHeight = findViewById(R.id.seekPillHeight)

        btnTestCall = findViewById(R.id.btnTestCall)
        btnTestRecord = findViewById(R.id.btnTestRecord)
        btnTestMusic = findViewById(R.id.btnTestMusic)
    }

    private fun setupListeners() {
        findViewById<Button>(R.id.btnAccessibility).setOnClickListener {
            Toast.makeText(this, "請在「已下載的應用程式」中開啟「動態島 R9」", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnNotificationAccess).setOnClickListener {
            Toast.makeText(this, "請勾選「動態島 R9」以啟用音樂與狀態上島", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        findViewById<Button>(R.id.btnOverlayPermission).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        switchMasterEnable.setOnCheckedChangeListener { _, isChecked ->
            IslandPrefs.setEnabled(this, isChecked)
            if (isChecked && !isAccessibilityEnabled() && Settings.canDrawOverlays(this)) {
                DynamicIslandOverlayService.start(this)
            }
            IslandStateBus.notifyConfigChanged()
        }

        switchPersistent.setOnCheckedChangeListener { _, isChecked ->
            IslandPrefs.setPersistent(this, isChecked)
            IslandStateBus.notifyConfigChanged()
        }

        switchLandscapeSupport.setOnCheckedChangeListener { _, isChecked ->
            IslandPrefs.setLandscapeEnabled(this, isChecked)
            IslandStateBus.notifyConfigChanged()
        }

        switchLandscapeFollowCutout.setOnCheckedChangeListener { _, isChecked ->
            IslandPrefs.setLandscapeFollowCutout(this, isChecked)
            IslandStateBus.notifyConfigChanged()
        }

        switchCameraRedDot.setOnCheckedChangeListener { _, isChecked ->
            IslandPrefs.setCameraRedDotEnabled(this, isChecked)
            IslandStateBus.notifyConfigChanged()
        }

        seekYOffset.setOnSeekBarChangeListener(simpleSeekListener { p ->
            val offset = p - 60
            IslandPrefs.setOffsetYPx(this, offset)
            tvYOffsetLabel.text = "垂直位置微調 (Y)：$offset px"
            IslandStateBus.notifyConfigChanged()
        })

        seekXOffset.setOnSeekBarChangeListener(simpleSeekListener { p ->
            val offset = p - 60
            IslandPrefs.setOffsetXPx(this, offset)
            tvXOffsetLabel.text = "水平位置微調 (X)：$offset px"
            IslandStateBus.notifyConfigChanged()
        })

        seekPillWidth.setOnSeekBarChangeListener(simpleSeekListener { p ->
            val dp = 100 + p
            IslandPrefs.setPillWidthDp(this, dp)
            tvWidthLabel.text = "膠囊長度 (iPhone 預設 128 dp)：$dp dp"
            IslandStateBus.notifyConfigChanged()
        })

        seekPillHeight.setOnSeekBarChangeListener(simpleSeekListener { p ->
            val dp = 28 + p
            IslandPrefs.setPillHeightDp(this, dp)
            tvHeightLabel.text = "膠囊高度 (iPhone 預設 37 dp)：$dp dp"
            IslandStateBus.notifyConfigChanged()
        })

        findViewById<Button>(R.id.btnResetCalibration).setOnClickListener {
            IslandPrefs.resetCalibration(this)
            loadInitialValues()
            IslandStateBus.notifyConfigChanged()
            Toast.makeText(this, "已恢復 AQUOS R9 + iPhone 原生比例 (128×37dp)", Toast.LENGTH_SHORT).show()
        }

        btnTestCall.setOnClickListener {
            val active = IslandStateBus.toggleTestCall()
            btnTestCall.text = if (active) "關閉通話黃點" else "模擬通話(黃點)"
        }

        btnTestRecord.setOnClickListener {
            val active = IslandStateBus.toggleTestRecord()
            btnTestRecord.text = if (active) "關閉錄影紅點" else "模擬錄影(紅點)"
        }

        btnTestMusic.setOnClickListener {
            val active = IslandStateBus.toggleTestMusic()
            btnTestMusic.text = if (active) "關閉模擬音樂" else "模擬音樂播放上島（點擊動態島可展開控制）"
        }
    }

    private fun loadInitialValues() {
        switchMasterEnable.isChecked = IslandPrefs.isEnabled(this)
        switchPersistent.isChecked = IslandPrefs.isPersistent(this)
        switchLandscapeSupport.isChecked = IslandPrefs.isLandscapeEnabled(this)
        switchLandscapeFollowCutout.isChecked = IslandPrefs.isLandscapeFollowCutout(this)
        switchCameraRedDot.isChecked = IslandPrefs.isCameraRedDotEnabled(this)

        val yOff = IslandPrefs.getOffsetYPx(this)
        seekYOffset.progress = (yOff + 60).coerceIn(0, 120)
        tvYOffsetLabel.text = "垂直位置微調 (Y)：$yOff px"

        val xOff = IslandPrefs.getOffsetXPx(this)
        seekXOffset.progress = (xOff + 60).coerceIn(0, 120)
        tvXOffsetLabel.text = "水平位置微調 (X)：$xOff px"

        val wDp = IslandPrefs.getPillWidthDp(this)
        seekPillWidth.progress = (wDp - 100).coerceIn(0, 80)
        tvWidthLabel.text = "膠囊長度 (iPhone 預設 128 dp)：$wDp dp"

        val hDp = IslandPrefs.getPillHeightDp(this)
        seekPillHeight.progress = (hDp - 28).coerceIn(0, 24)
        tvHeightLabel.text = "膠囊高度 (iPhone 預設 37 dp)：$hDp dp"
    }

    private fun updatePermissionStatuses() {
        val accOk = isAccessibilityEnabled()
        val notifOk = isNotificationListenerEnabled()
        val overlayOk = Settings.canDrawOverlays(this)

        tvAccessibilityStatus.text = if (accOk) {
            "1. 無障礙核心（全屏/鏡頭置頂）：已啟用 ✓"
        } else {
            "1. 無障礙核心（全屏/鏡頭置頂）：未開啟"
        }
        tvAccessibilityStatus.setTextColor(
            ContextCompat.getColor(this, if (accOk) R.color.accent_green else R.color.text_primary)
        )

        tvNotificationStatus.text = if (notifOk) {
            "2. 通知存取（音樂/通話/錄影）：已啟用 ✓"
        } else {
            "2. 通知存取（音樂/通話/錄影）：未開啟"
        }
        tvNotificationStatus.setTextColor(
            ContextCompat.getColor(this, if (notifOk) R.color.accent_green else R.color.text_primary)
        )

        tvOverlayStatus.text = if (overlayOk) {
            "3. 懸浮窗備用權限（選填）：已啟用 ✓"
        } else {
            "3. 懸浮窗備用權限（選填）：未開啟"
        }
    }

    private fun detectDeviceAndCutoutInfo() {
        val model = "${Build.MANUFACTURER} ${Build.MODEL}"
        tvDeviceInfo.text = "偵測機型：$model · iPhone 原生膠囊比例 (128×37dp)"

        window.decorView.post {
            val cutout = window.decorView.rootWindowInsets?.displayCutout
            val rect = cutout?.boundingRects?.firstOrNull()
            if (rect != null) {
                tvCutoutInfo.text = "已自動對準挖孔鏡頭座標：中心(${rect.centerX()}, ${rect.centerY()}) · 寬${rect.width()}×高${rect.height()}px"
            } else {
                tvCutoutInfo.text = "已套用 AQUOS R9 置中挖孔預設對齊，可使用下方滑桿即時微調"
            }
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, DynamicIslandAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val expected = ComponentName(this, IslandNotificationListenerService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    101
                )
            }
        }
    }

    private fun simpleSeekListener(onChange: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
            if (fromUser) onChange(progress)
        }
        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }
}
