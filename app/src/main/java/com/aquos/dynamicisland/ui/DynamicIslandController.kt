package com.aquos.dynamicisland.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.aquos.dynamicisland.R
import com.aquos.dynamicisland.data.IslandPrefs
import com.aquos.dynamicisland.data.IslandStateBus
import kotlin.math.abs
import kotlin.math.roundToInt

class DynamicIslandController(
    private val context: Context,
    private val windowType: Int
) : IslandStateBus.Listener {

    private enum class IslandMode {
        HIDDEN,
        IDLE_PILL,
        COMPACT_ACTIVE,
        EXPANDED_MUSIC
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootContainer: FrameLayout? = null
    private var pillBackground: GradientDrawable? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isAttached = false

    // Compact Views
    private var compactLayer: FrameLayout? = null
    private var ivCompactArt: ImageView? = null
    private var ivCallIcon: ImageView? = null
    private var tvCallTimer: TextView? = null
    private var visualizerCompact: AudioVisualizerView? = null
    private var yellowDotCompact: PrivacyDotView? = null
    private var redDotCompact: PrivacyDotView? = null

    // Expanded Music Card Views
    private var expandedLayer: LinearLayout? = null
    private var ivExpandedArt: ImageView? = null
    private var tvTrackTitle: TextView? = null
    private var tvTrackArtist: TextView? = null
    private var visualizerExpanded: AudioVisualizerView? = null
    private var yellowDotExpanded: PrivacyDotView? = null
    private var redDotExpanded: PrivacyDotView? = null
    private var tvElapsed: TextView? = null
    private var tvTotal: TextView? = null
    private var progressMusic: ProgressBar? = null
    private var btnPrev: ImageButton? = null
    private var btnPlayPause: ImageButton? = null
    private var btnNext: ImageButton? = null

    private var currentMode: IslandMode = IslandMode.IDLE_PILL
    private var isExpandedByUser = false

    private var currentWidthPx = 0
    private var currentHeightPx = 0
    private var currentCornerPx = 0f
    private var sizeAnimator: ValueAnimator? = null

    private var touchDownY = 0f
    private var touchDownTime = 0L

    private val autoCollapseRunnable = Runnable {
        if (isExpandedByUser) {
            isExpandedByUser = false
            refreshState()
        }
    }

    private val tickerRunnable = object : Runnable {
        override fun run() {
            updateLiveTimersAndProgress()
            if (isAttached) {
                mainHandler.postDelayed(this, 1000L)
            }
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            checkVirtualDisplaysForScreenRecording()
        }

        override fun onDisplayRemoved(displayId: Int) {
            checkVirtualDisplaysForScreenRecording()
        }

        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                mainHandler.post { refreshState(immediateLayout = true) }
            }
        }
    }

    fun attach() {
        if (isAttached) return
        buildOverlayView()
        val lp = createWindowParams()
        layoutParams = lp
        try {
            windowManager.addView(rootContainer, lp)
            isAttached = true
            IslandStateBus.registerListener(this)
            displayManager.registerDisplayListener(displayListener, mainHandler)
            checkVirtualDisplaysForScreenRecording()
            refreshState(immediateLayout = true)
            mainHandler.post(tickerRunnable)
        } catch (_: Exception) {
            isAttached = false
        }
    }

    fun detach() {
        if (!isAttached) return
        mainHandler.removeCallbacksAndMessages(null)
        sizeAnimator?.cancel()
        IslandStateBus.unregisterListener(this)
        try {
            displayManager.unregisterDisplayListener(displayListener)
        } catch (_: Exception) {
        }
        try {
            rootContainer?.let { windowManager.removeView(it) }
        } catch (_: Exception) {
        }
        rootContainer = null
        isAttached = false
    }

    fun onConfigurationChanged(newConfig: Configuration) {
        mainHandler.post { refreshState(immediateLayout = true) }
    }

    override fun onIslandStateChanged() {
        mainHandler.post { refreshState(immediateLayout = false) }
    }

    private fun checkVirtualDisplaysForScreenRecording() {
        try {
            val displays = displayManager.displays
            var recordingDetected = false
            for (d in displays) {
                if (d.displayId != Display.DEFAULT_DISPLAY) {
                    val name = d.name?.lowercase() ?: ""
                    if (name.contains("record") ||
                        name.contains("capture") ||
                        name.contains("screen") ||
                        name.contains("projection") ||
                        name.contains("virtual")
                    ) {
                        recordingDetected = true
                        break
                    }
                }
            }
            IslandStateBus.updatePrivacyState { it.copy(isScreenRecordByDisplay = recordingDetected) }
        } catch (_: Exception) {
        }
    }

    private fun createWindowParams(): WindowManager.LayoutParams {
        val baseW = dpToPx(IslandPrefs.getPillWidthDp(context))
        val baseH = dpToPx(IslandPrefs.getPillHeightDp(context))
        currentWidthPx = baseW
        currentHeightPx = baseH
        currentCornerPx = baseH / 2f

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        return WindowManager.LayoutParams(
            baseW,
            baseH,
            windowType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            title = "AquosDynamicIsland"
        }
    }

    private fun buildOverlayView() {
        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.BLACK)
            setStroke(dpToPx(0.8f).coerceAtLeast(1), 0x26FFFFFF)
            cornerRadius = dpToPx(IslandPrefs.getPillHeightDp(context)) / 2f
        }
        pillBackground = pillBg

        val root = FrameLayout(context).apply {
            background = pillBg
            elevation = dpToPx(10f).toFloat()
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, currentCornerPx)
                }
            }
            isClickable = true
            setOnTouchListener { _, event -> handleTouch(event) }
        }
        rootContainer = root

        // ---------------- COMPACT LAYER ----------------
        val compact = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dpToPx(8), 0, dpToPx(10), 0)
        }
        compactLayer = compact

        val leftGroup = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.START or Gravity.CENTER_VERTICAL
            )
        }

        val artCompact = ImageView(context).apply {
            val size = dpToPx(23)
            layoutParams = LinearLayout.LayoutParams(size, size)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_music_note)
            background = GradientDrawable().apply {
                setColor(0xFF2C2C2E.toInt())
                cornerRadius = dpToPx(6f).toFloat()
            }
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dpToPx(6f).toFloat())
                }
            }
            visibility = View.GONE
        }
        ivCompactArt = artCompact

        val callIcon = ImageView(context).apply {
            val size = dpToPx(15)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = dpToPx(4)
            }
            setImageResource(R.drawable.ic_phone_call)
            visibility = View.GONE
        }
        ivCallIcon = callIcon

        val callTimer = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setTextColor(0xFF30D158.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            visibility = View.GONE
        }
        tvCallTimer = callTimer

        leftGroup.addView(artCompact)
        leftGroup.addView(callIcon)
        leftGroup.addView(callTimer)
        compact.addView(leftGroup)

        val rightGroup = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.END or Gravity.CENTER_VERTICAL
            )
        }

        val visCompact = AudioVisualizerView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(24), dpToPx(14)).apply {
                marginEnd = dpToPx(4)
            }
            visibility = View.GONE
        }
        visualizerCompact = visCompact

        val yDot = PrivacyDotView(context).apply {
            val s = dpToPx(9)
            layoutParams = LinearLayout.LayoutParams(s, s).apply { marginStart = dpToPx(2) }
            configure(0xFFFFCC00.toInt(), true)
            visibility = View.GONE
        }
        yellowDotCompact = yDot

        val rDot = PrivacyDotView(context).apply {
            val s = dpToPx(9)
            layoutParams = LinearLayout.LayoutParams(s, s).apply { marginStart = dpToPx(3) }
            configure(0xFFFF3B30.toInt(), true)
            visibility = View.GONE
        }
        redDotCompact = rDot

        rightGroup.addView(visCompact)
        rightGroup.addView(yDot)
        rightGroup.addView(rDot)
        compact.addView(rightGroup)
        root.addView(compact)

        // ---------------- EXPANDED MUSIC CARD LAYER ----------------
        val expanded = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dpToPx(20), dpToPx(18), dpToPx(20), dpToPx(14))
            visibility = View.GONE
            alpha = 0f
        }
        expandedLayer = expanded

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val artExpanded = ImageView(context).apply {
            val size = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(size, size)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_music_note)
            background = GradientDrawable().apply {
                setColor(0xFF2C2C2E.toInt())
                cornerRadius = dpToPx(14f).toFloat()
            }
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dpToPx(14f).toFloat())
                }
            }
            setOnClickListener { openActiveMusicApp() }
        }
        ivExpandedArt = artExpanded

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginStart = dpToPx(14)
                marginEnd = dpToPx(10)
            }
            setOnClickListener { openActiveMusicApp() }
        }

        val titleTv = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.MARQUEE
            marqueeRepeatLimit = -1
            isSelected = true
            text = "音樂播放中"
        }
        tvTrackTitle = titleTv

        val artistTv = TextView(context).apply {
            setTextColor(0xFFAEAEB2.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            text = ""
        }
        tvTrackArtist = artistTv

        textCol.addView(titleTv)
        textCol.addView(artistTv)

        val rightExpCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val dotExpCluster = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(6)
            }
        }

        val yDotExp = PrivacyDotView(context).apply {
            val s = dpToPx(10)
            layoutParams = LinearLayout.LayoutParams(s, s).apply { marginStart = dpToPx(3) }
            configure(0xFFFFCC00.toInt(), true)
            visibility = View.GONE
        }
        yellowDotExpanded = yDotExp

        val rDotExp = PrivacyDotView(context).apply {
            val s = dpToPx(10)
            layoutParams = LinearLayout.LayoutParams(s, s).apply { marginStart = dpToPx(4) }
            configure(0xFFFF3B30.toInt(), true)
            visibility = View.GONE
        }
        redDotExpanded = rDotExp
        dotExpCluster.addView(yDotExp)
        dotExpCluster.addView(rDotExp)

        val visExp = AudioVisualizerView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(30), dpToPx(18))
        }
        visualizerExpanded = visExp

        rightExpCol.addView(dotExpCluster)
        rightExpCol.addView(visExp)

        topRow.addView(artExpanded)
        topRow.addView(textCol)
        topRow.addView(rightExpCol)
        expanded.addView(topRow)

        val progressRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpToPx(14)
            }
        }

        val elapsedTv = TextView(context).apply {
            setTextColor(0xFFAEAEB2.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            text = "0:00"
        }
        tvElapsed = elapsedTv

        val prog = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(0, dpToPx(5), 1f).apply {
                marginStart = dpToPx(10)
                marginEnd = dpToPx(10)
            }
            max = 1000
            progress = 0
            progressDrawable = ContextCompat.getDrawable(context, R.drawable.bg_music_progress)
        }
        progressMusic = prog

        val totalTv = TextView(context).apply {
            setTextColor(0xFFAEAEB2.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            text = "0:00"
        }
        tvTotal = totalTv

        progressRow.addView(elapsedTv)
        progressRow.addView(prog)
        progressRow.addView(totalTv)
        expanded.addView(progressRow)

        val controlRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpToPx(10)
            }
        }

        fun makeMediaBtn(resId: Int, sizeDp: Int, action: () -> Unit): ImageButton {
            return ImageButton(context).apply {
                val px = dpToPx(sizeDp)
                layoutParams = LinearLayout.LayoutParams(px, px).apply {
                    marginStart = dpToPx(18)
                    marginEnd = dpToPx(18)
                }
                setImageResource(resId)
                background = null
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setOnClickListener {
                    resetAutoCollapseTimer()
                    action()
                }
            }
        }

        btnPrev = makeMediaBtn(R.drawable.ic_prev, 40) {
            IslandStateBus.getEffectiveMusicState().controller?.transportControls?.skipToPrevious()
        }
        btnPlayPause = makeMediaBtn(R.drawable.ic_pause, 46) {
            val state = IslandStateBus.getEffectiveMusicState()
            val tc = state.controller?.transportControls
            if (tc != null) {
                if (state.isPlaying) tc.pause() else tc.play()
            }
        }
        btnNext = makeMediaBtn(R.drawable.ic_next, 40) {
            IslandStateBus.getEffectiveMusicState().controller?.transportControls?.skipToNext()
        }

        controlRow.addView(btnPrev)
        controlRow.addView(btnPlayPause)
        controlRow.addView(btnNext)
        expanded.addView(controlRow)

        root.addView(expanded)
    }

    private fun handleTouch(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_OUTSIDE -> {
                if (isExpandedByUser) {
                    isExpandedByUser = false
                    mainHandler.removeCallbacks(autoCollapseRunnable)
                    refreshState()
                }
                return false
            }
            MotionEvent.ACTION_DOWN -> {
                touchDownY = event.rawY
                touchDownTime = SystemClock.uptimeMillis()
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dy = event.rawY - touchDownY
                val dt = SystemClock.uptimeMillis() - touchDownTime
                if (isExpandedByUser && dy < -dpToPx(24)) {
                    isExpandedByUser = false
                    mainHandler.removeCallbacks(autoCollapseRunnable)
                    refreshState()
                    return true
                }
                if (abs(dy) < dpToPx(18) && dt < 450) {
                    onIslandTapped()
                }
                return true
            }
        }
        return false
    }

    private fun onIslandTapped() {
        val music = IslandStateBus.getEffectiveMusicState()
        if (isExpandedByUser) {
            isExpandedByUser = false
            mainHandler.removeCallbacks(autoCollapseRunnable)
            refreshState()
        } else if (music.isActive) {
            isExpandedByUser = true
            resetAutoCollapseTimer()
            refreshState()
        } else {
            rootContainer?.animate()
                ?.scaleX(1.06f)
                ?.scaleY(1.06f)
                ?.setDuration(110)
                ?.withEndAction {
                    rootContainer?.animate()
                        ?.scaleX(1.0f)
                        ?.scaleY(1.0f)
                        ?.setDuration(180)
                        ?.setInterpolator(OvershootInterpolator(1.6f))
                        ?.start()
                }
                ?.start()
        }
    }

    private fun resetAutoCollapseTimer() {
        mainHandler.removeCallbacks(autoCollapseRunnable)
        mainHandler.postDelayed(autoCollapseRunnable, 7500L)
    }

    private fun openActiveMusicApp() {
        val music = IslandStateBus.getEffectiveMusicState()
        try {
            music.sessionActivity?.send()
            isExpandedByUser = false
            refreshState()
        } catch (_: Exception) {
        }
    }

    private fun refreshState(immediateLayout: Boolean = false) {
        if (!isAttached) return
        val root = rootContainer ?: return

        val enabled = IslandPrefs.isEnabled(context)
        val persistent = IslandPrefs.isPersistent(context)
        val landscapeAllowed = IslandPrefs.isLandscapeEnabled(context)
        val includeCameraRed = IslandPrefs.isCameraRedDotEnabled(context)

        val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        if (!enabled || (isLandscape && !landscapeAllowed)) {
            root.visibility = View.GONE
            currentMode = IslandMode.HIDDEN
            return
        }

        val music = IslandStateBus.getEffectiveMusicState()
        val showYellow = IslandStateBus.getEffectiveYellowDot()
        val showRed = IslandStateBus.getEffectiveRedDot(includeCameraRed)
        val hasAnyActivity = music.isActive || showYellow || showRed

        if (!hasAnyActivity) {
            isExpandedByUser = false
        }

        val targetMode = when {
            isExpandedByUser && music.isActive -> IslandMode.EXPANDED_MUSIC
            hasAnyActivity -> IslandMode.COMPACT_ACTIVE
            persistent -> IslandMode.IDLE_PILL
            else -> IslandMode.HIDDEN
        }

        currentMode = targetMode

        if (targetMode == IslandMode.HIDDEN) {
            root.visibility = View.GONE
            return
        }
        root.visibility = View.VISIBLE

        yellowDotCompact?.visibility = if (showYellow) View.VISIBLE else View.GONE
        redDotCompact?.visibility = if (showRed) View.VISIBLE else View.GONE
        yellowDotExpanded?.visibility = if (showYellow) View.VISIBLE else View.GONE
        redDotExpanded?.visibility = if (showRed) View.VISIBLE else View.GONE

        val showCallTimerOnLeft = showYellow && !music.isActive
        ivCallIcon?.visibility = if (showCallTimerOnLeft) View.VISIBLE else View.GONE
        tvCallTimer?.visibility = if (showCallTimerOnLeft) View.VISIBLE else View.GONE

        if (music.isActive) {
            ivCompactArt?.visibility = View.VISIBLE
            bindAlbumArt(ivCompactArt, music.albumArt)
            visualizerCompact?.visibility = View.VISIBLE
            visualizerCompact?.setAccentColor(music.accentColor)
            visualizerCompact?.setPlaying(music.isPlaying)
        } else {
            ivCompactArt?.visibility = View.GONE
            visualizerCompact?.visibility = View.GONE
            visualizerCompact?.setPlaying(false)
        }

        if (targetMode == IslandMode.EXPANDED_MUSIC) {
            bindAlbumArt(ivExpandedArt, music.albumArt)
            tvTrackTitle?.text = music.title.ifBlank { "音樂播放中" }
            tvTrackArtist?.text = music.artist.ifBlank { "正在播放" }
            visualizerExpanded?.setAccentColor(music.accentColor)
            visualizerExpanded?.setPlaying(music.isPlaying)
            btnPlayPause?.setImageResource(if (music.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
            updateLiveTimersAndProgress()
        } else {
            visualizerExpanded?.setPlaying(false)
        }

        val basePillW = dpToPx(IslandPrefs.getPillWidthDp(context))
        val basePillH = dpToPx(IslandPrefs.getPillHeightDp(context))

        val targetW: Int
        val targetH: Int
        val targetCorner: Float

        when (targetMode) {
            IslandMode.IDLE_PILL -> {
                targetW = basePillW
                targetH = basePillH
                targetCorner = basePillH / 2f
            }
            IslandMode.COMPACT_ACTIVE -> {
                val extraW = when {
                    music.isActive && (showYellow || showRed) -> dpToPx(112)
                    music.isActive -> dpToPx(96)
                    showCallTimerOnLeft -> dpToPx(64)
                    else -> dpToPx(24)
                }
                targetW = basePillW + extraW
                targetH = basePillH
                targetCorner = basePillH / 2f
            }
            IslandMode.EXPANDED_MUSIC -> {
                val screenW = getScreenWidthPx()
                targetW = minOf(dpToPx(358), screenW - dpToPx(24))
                targetH = dpToPx(176)
                targetCorner = dpToPx(42f).toFloat()
            }
            IslandMode.HIDDEN -> return
        }

        if (targetMode == IslandMode.EXPANDED_MUSIC) {
            compactLayer?.visibility = View.GONE
            expandedLayer?.visibility = View.VISIBLE
            expandedLayer?.animate()?.alpha(1f)?.setDuration(220)?.start()
        } else {
            expandedLayer?.visibility = View.GONE
            expandedLayer?.alpha = 0f
            compactLayer?.visibility = View.VISIBLE
        }

        animateGeometry(targetW, targetH, targetCorner, immediateLayout)
    }

    private fun animateGeometry(targetW: Int, targetH: Int, targetCorner: Float, immediate: Boolean) {
        sizeAnimator?.cancel()
        if (immediate || (currentWidthPx == targetW && currentHeightPx == targetH)) {
            currentWidthPx = targetW
            currentHeightPx = targetH
            currentCornerPx = targetCorner
            applyWindowLayout(targetW, targetH, targetCorner)
            return
        }

        val startW = currentWidthPx
        val startH = currentHeightPx
        val startC = currentCornerPx

        sizeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320L
            interpolator = OvershootInterpolator(1.05f)
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val w = (startW + (targetW - startW) * f).roundToInt().coerceAtLeast(dpToPx(40))
                val h = (startH + (targetH - startH) * f).roundToInt().coerceAtLeast(dpToPx(24))
                val c = (startC + (targetCorner - startC) * f).coerceAtLeast(h / 2f * 0.4f)
                currentWidthPx = w
                currentHeightPx = h
                currentCornerPx = c
                applyWindowLayout(w, h, c)
            }
            start()
        }
    }

    private fun applyWindowLayout(w: Int, h: Int, cornerPx: Float) {
        val root = rootContainer ?: return
        val lp = layoutParams ?: return
        if (!isAttached) return

        val (posX, posY) = computeExactAnchorPosition(w, h)
        lp.width = w
        lp.height = h
        lp.x = posX
        lp.y = posY

        pillBackground?.cornerRadius = cornerPx
        root.invalidateOutline()

        try {
            windowManager.updateViewLayout(root, lp)
        } catch (_: Exception) {
        }
    }

    private fun computeExactAnchorPosition(islandW: Int, islandH: Int): Pair<Int, Int> {
        val screenW = getScreenWidthPx()
        val screenH = getScreenHeightPx()
        val userOffsetX = IslandPrefs.getOffsetXPx(context)
        val userOffsetY = IslandPrefs.getOffsetYPx(context)
        val basePillH = dpToPx(IslandPrefs.getPillHeightDp(context))
        val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val cutoutRect = getDisplayCutoutRect()

        if (!isLandscape) {
            val anchorCenterX = cutoutRect?.centerX() ?: (screenW / 2)
            val anchorTopY = if (cutoutRect != null && cutoutRect.bottom > 0) {
                (cutoutRect.centerY() - basePillH / 2).coerceAtLeast(dpToPx(4))
            } else {
                dpToPx(11)
            }

            val finalX = (anchorCenterX - islandW / 2 + userOffsetX)
                .coerceIn(dpToPx(6), (screenW - islandW - dpToPx(6)).coerceAtLeast(0))
            val finalY = (anchorTopY + userOffsetY).coerceAtLeast(0)
            return Pair(finalX, finalY)
        } else {
            val followCutout = IslandPrefs.isLandscapeFollowCutout(context)
            if (followCutout && cutoutRect != null) {
                val rotation = getDisplayRotation()
                val x = when (rotation) {
                    Surface.ROTATION_90 -> {
                        (cutoutRect.left.coerceAtLeast(dpToPx(10)) + userOffsetX)
                            .coerceIn(dpToPx(8), (screenW - islandW - dpToPx(8)).coerceAtLeast(0))
                    }
                    Surface.ROTATION_270 -> {
                        (cutoutRect.right - islandW + userOffsetX)
                            .coerceIn(dpToPx(8), (screenW - islandW - dpToPx(8)).coerceAtLeast(0))
                    }
                    else -> (screenW - islandW) / 2 + userOffsetX
                }
                val y = (dpToPx(10) + userOffsetY).coerceIn(dpToPx(4), (screenH - islandH).coerceAtLeast(0))
                return Pair(x, y)
            } else {
                val finalX = ((screenW - islandW) / 2 + userOffsetX)
                    .coerceIn(dpToPx(12), (screenW - islandW - dpToPx(12)).coerceAtLeast(0))
                val finalY = (dpToPx(10) + userOffsetY).coerceAtLeast(dpToPx(4))
                return Pair(finalX, finalY)
            }
        }
    }

    private fun getDisplayCutoutRect(): Rect? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cutout = windowManager.currentWindowMetrics.windowInsets.displayCutout
                cutout?.boundingRects?.firstOrNull()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getScreenWidthPx(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds.width()
        } else {
            context.resources.displayMetrics.widthPixels
        }
    }

    private fun getScreenHeightPx(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds.height()
        } else {
            context.resources.displayMetrics.heightPixels
        }
    }

    private fun getDisplayRotation(): Int {
        return try {
            displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }

    private fun bindAlbumArt(imageView: ImageView?, bitmap: Bitmap?) {
        if (imageView == null) return
        if (bitmap != null) {
            imageView.setImageBitmap(bitmap)
            imageView.setPadding(0, 0, 0, 0)
        } else {
            imageView.setImageResource(R.drawable.ic_music_note)
            val pad = dpToPx(5)
            imageView.setPadding(pad, pad, pad, pad)
        }
    }

    private fun updateLiveTimersAndProgress() {
        val privacy = IslandStateBus.privacyState
        if (privacy.isInCall || IslandStateBus.testCallOverride) {
            val start = if (privacy.callStartTimeMs > 0L) privacy.callStartTimeMs else SystemClock.elapsedRealtime()
            val sec = ((SystemClock.elapsedRealtime() - start) / 1000L).coerceAtLeast(0L)
            tvCallTimer?.text = formatTime(sec * 1000L)
        }

        if (currentMode == IslandMode.EXPANDED_MUSIC) {
            val music = IslandStateBus.getEffectiveMusicState()
            val dur = music.durationMs.coerceAtLeast(1L)
            val pos = if (music.isPlaying && music.lastUpdateElapsedMs > 0L) {
                (music.positionMs + (SystemClock.elapsedRealtime() - music.lastUpdateElapsedMs)).coerceIn(0L, dur)
            } else {
                music.positionMs.coerceIn(0L, dur)
            }
            tvElapsed?.text = formatTime(pos)
            tvTotal?.text = formatTime(music.durationMs)
            progressMusic?.progress = ((pos * 1000L) / dur).toInt().coerceIn(0, 1000)
        }
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format("%d:%02d", min, sec)
    }

    private fun dpToPx(dp: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(), context.resources.displayMetrics).roundToInt()

    private fun dpToPx(dp: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, context.resources.displayMetrics).roundToInt()
}
