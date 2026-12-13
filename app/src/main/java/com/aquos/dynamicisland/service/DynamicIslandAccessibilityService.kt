package com.aquos.dynamicisland.service

import android.accessibilityservice.AccessibilityService
import android.content.res.Configuration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.aquos.dynamicisland.data.IslandStateBus
import com.aquos.dynamicisland.ui.DynamicIslandController

class DynamicIslandAccessibilityService : AccessibilityService() {

    private var islandController: DynamicIslandController? = null
    private var privacyMonitor: PrivacyMonitor? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        IslandStateBus.isAccessibilityOverlayActive = true
        DynamicIslandOverlayService.stop(this)

        islandController = DynamicIslandController(
            context = this,
            windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        ).also { it.attach() }

        privacyMonitor = PrivacyMonitor(this).also { it.start() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    }

    override fun onInterrupt() {
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        islandController?.onConfigurationChanged(newConfig)
    }

    override fun onDestroy() {
        super.onDestroy()
        IslandStateBus.isAccessibilityOverlayActive = false
        privacyMonitor?.stop()
        privacyMonitor = null
        islandController?.detach()
        islandController = null
    }
}
