package com.glassmask.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.math.abs
import kotlin.math.roundToInt

class MaskOverlayService : Service() {

    companion object {
        const val ACTION_START = "com.glassmask.android.ACTION_START"
        const val ACTION_STOP = "com.glassmask.android.ACTION_STOP"
        const val ACTION_TOGGLE_PEEK = "com.glassmask.android.ACTION_TOGGLE_PEEK"
        const val ACTION_OPEN_SETTINGS = "com.glassmask.android.ACTION_OPEN_SETTINGS"
        const val ACTION_SYNC_CONFIG = "com.glassmask.android.ACTION_SYNC_CONFIG"

        private const val CHANNEL_ID = "glass_mask_channel"
        private const val NOTIF_ID = 1001

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private lateinit var windowManager: WindowManager
    private lateinit var config: MaskConfig
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoRestoreRunnable: Runnable? = null

    private var maskView: LiquidGlassMaskView? = null
    private var maskParams: WindowManager.LayoutParams? = null

    private var ballView: TextView? = null
    private var ballParams: WindowManager.LayoutParams? = null

    private var settingsView: FloatingSettingsView? = null

    private var isTransparentState = false
    private var lastBallTapTime = 0L

    private val density: Float
        get() = resources.displayMetrics.density

    private fun Int.dp(): Int = (this * density).roundToInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        config = MaskConfig.load(this)
        isRunning = true
        startForegroundSafe()
        createMaskOverlay()
        if (config.showFloatingBall) {
            createFloatingBall()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PEEK -> {
                toggleTransparentPassThrough()
            }
            ACTION_OPEN_SETTINGS -> {
                toggleSettingsPanel(forceOpen = true)
            }
            ACTION_SYNC_CONFIG -> {
                config = MaskConfig.load(this)
                applyConfigToOverlays()
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Automatically restore orientation-specific geometry when rotating to fullscreen video
        applyGeometryForCurrentOrientation()
        clampBallToScreen()
        if (settingsView != null) {
            removeSettingsPanel()
            showSettingsPanel()
        }
    }

    override fun onDestroy() {
        isRunning = false
        cancelAutoRestore()
        removeSettingsPanel()
        removeFloatingBall()
        removeMaskOverlay()
        super.onDestroy()
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleIntent = PendingIntent.getService(
            this, 1,
            Intent(this, MaskOverlayService::class.java).setAction(ACTION_TOGGLE_PEEK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val settingsIntent = PendingIntent.getService(
            this, 2,
            Intent(this, MaskOverlayService::class.java).setAction(ACTION_OPEN_SETTINGS),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 3,
            Intent(this, MaskOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_mask)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, if (isTransparentState) "恢复遮罩" else "一键透视", toggleIntent)
            .addAction(0, "调色板", settingsIntent)
            .addAction(0, "关闭", stopIntent)
            .build()
    }

    private fun refreshNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification())
    }

    private fun isLandscape(): Boolean {
        return resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    private fun getScreenSize(): Pair<Int, Int> {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(dm)
        return dm.widthPixels to dm.heightPixels
    }

    private fun createMaskOverlay() {
        val (sw, sh) = getScreenSize()
        val geom = getSavedOrDefaultGeometry(sw, sh)

        val view = LiquidGlassMaskView(this)
        view.updateConfig(config, showHandle = !config.isLocked)

        val params = WindowManager.LayoutParams(
            geom[2],
            geom[3],
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = geom[0]
            y = geom[1]
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        setupMaskTouchHandler(view, params)
        windowManager.addView(view, params)
        maskView = view
        maskParams = params
    }

    private fun getSavedOrDefaultGeometry(sw: Int, sh: Int): IntArray {
        val land = isLandscape()
        val savedX = if (land) config.landX else config.portX
        val savedY = if (land) config.landY else config.portY
        val savedW = if (land) config.landW else config.portW
        val savedH = if (land) config.landH else config.portH

        val defaultW = if (land) (sw * 0.62f).roundToInt() else (sw * 0.88f).roundToInt()
        val defaultH = if (land) 64.dp() else 72.dp()
        val w = (if (savedW > 0) savedW else defaultW).coerceIn(80.dp(), sw)
        val h = (if (savedH > 0) savedH else defaultH).coerceIn(36.dp(), sh)
        val x = (if (savedX >= 0) savedX else (sw - w) / 2).coerceIn(0, (sw - w).coerceAtLeast(0))
        val y = (if (savedY >= 0) savedY else (sh * 0.78f).roundToInt()).coerceIn(0, (sh - h).coerceAtLeast(0))
        return intArrayOf(x, y, w, h)
    }

    private fun saveCurrentGeometry() {
        val p = maskParams ?: return
        if (isLandscape()) {
            config.landX = p.x
            config.landY = p.y
            config.landW = p.width
            config.landH = p.height
        } else {
            config.portX = p.x
            config.portY = p.y
            config.portW = p.width
            config.portH = p.height
        }
        config.save(this)
    }

    private fun applyGeometryForCurrentOrientation() {
        val view = maskView ?: return
        val params = maskParams ?: return
        val (sw, sh) = getScreenSize()
        val geom = getSavedOrDefaultGeometry(sw, sh)
        params.x = geom[0]
        params.y = geom[1]
        params.width = geom[2]
        params.height = geom[3]
        windowManager.updateViewLayout(view, params)
    }

    private fun setupMaskTouchHandler(view: LiquidGlassMaskView, params: WindowManager.LayoutParams) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val resizeZonePx = 34.dp()
        val minW = 80.dp()
        val minH = 36.dp()

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var startW = 0
        var startH = 0
        var isResizing = false
        var isDragging = false
        var holdingPeek = false
        var longPressTriggered = false

        val longPressRunnable = Runnable {
            if (!isDragging && !isResizing && config.peekMode != MaskConfig.PEEK_HOLD) {
                longPressTriggered = true
                toggleSettingsPanel(forceOpen = true)
            }
        }

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    startW = params.width
                    startH = params.height
                    isDragging = false
                    longPressTriggered = false

                    val inCorner = !config.isLocked &&
                        event.x >= (view.width - resizeZonePx) &&
                        event.y >= (view.height - resizeZonePx)
                    isResizing = inCorner

                    if (!isResizing && config.peekMode == MaskConfig.PEEK_HOLD) {
                        holdingPeek = true
                        view.setPeeking(true, animate = true)
                    } else if (!isResizing) {
                        mainHandler.postDelayed(longPressRunnable, 550L)
                    }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).roundToInt()
                    val dy = (event.rawY - downRawY).roundToInt()

                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        mainHandler.removeCallbacks(longPressRunnable)
                        if (!config.isLocked) {
                            isDragging = true
                            if (holdingPeek) {
                                holdingPeek = false
                                view.setPeeking(false, animate = false)
                            }
                        }
                    }

                    if (isResizing) {
                        val (sw, sh) = getScreenSize()
                        params.width = (startW + dx).coerceIn(minW, sw - params.x)
                        params.height = (startH + dy).coerceIn(minH, sh - params.y)
                        windowManager.updateViewLayout(view, params)
                    } else if (isDragging && !config.isLocked) {
                        val (sw, sh) = getScreenSize()
                        params.x = (startX + dx).coerceIn(0, (sw - params.width).coerceAtLeast(0))
                        params.y = (startY + dy).coerceIn(0, (sh - params.height).coerceAtLeast(0))
                        windowManager.updateViewLayout(view, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (isResizing || isDragging) {
                        saveCurrentGeometry()
                    } else if (holdingPeek) {
                        holdingPeek = false
                        view.setPeeking(false, animate = true)
                    } else if (!longPressTriggered) {
                        when (config.peekMode) {
                            MaskConfig.PEEK_TOGGLE -> toggleTransparentPassThrough()
                            MaskConfig.PEEK_AUTO_3S -> startTemporaryPeek(3000L)
                        }
                    }
                    isResizing = false
                    isDragging = false
                    true
                }

                else -> false
            }
        }
    }

    private fun startTemporaryPeek(durationMs: Long) {
        cancelAutoRestore()
        setTransparentPassThrough(true)
        val r = Runnable {
            setTransparentPassThrough(false)
        }
        autoRestoreRunnable = r
        mainHandler.postDelayed(r, durationMs)
    }

    private fun cancelAutoRestore() {
        autoRestoreRunnable?.let { mainHandler.removeCallbacks(it) }
        autoRestoreRunnable = null
    }

    private fun toggleTransparentPassThrough() {
        cancelAutoRestore()
        setTransparentPassThrough(!isTransparentState)
    }

    private fun setTransparentPassThrough(transparent: Boolean) {
        isTransparentState = transparent
        val view = maskView ?: return
        val params = maskParams ?: return

        view.setPeeking(transparent, animate = true)
        if (transparent) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        windowManager.updateViewLayout(view, params)
        updateBallAppearance()
        refreshNotification()
    }

    private fun createFloatingBall() {
        if (ballView != null) return
        val (sw, sh) = getScreenSize()
        val size = 44.dp()
        val bx = if (config.ballX >= 0) config.ballX.coerceIn(0, sw - size) else sw - size - 12.dp()
        val by = if (config.ballY >= 0) config.ballY.coerceIn(0, sh - size) else (sh * 0.42f).roundToInt()

        val ball = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }

        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = bx
            y = by
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        var longPressed = false

        val longPressJob = Runnable {
            if (!dragged) {
                longPressed = true
                toggleSettingsPanel()
            }
        }

        ball.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragged = false
                    longPressed = false
                    mainHandler.postDelayed(longPressJob, 450L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).roundToInt()
                    val dy = (event.rawY - downY).roundToInt()
                    if (!dragged && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragged = true
                        mainHandler.removeCallbacks(longPressJob)
                    }
                    if (dragged) {
                        val (curSw, curSh) = getScreenSize()
                        params.x = (startX + dx).coerceIn(0, curSw - size)
                        params.y = (startY + dy).coerceIn(0, curSh - size)
                        windowManager.updateViewLayout(ball, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressJob)
                    if (dragged) {
                        config.ballX = params.x
                        config.ballY = params.y
                        config.save(this)
                    } else if (!longPressed) {
                        val now = System.currentTimeMillis()
                        if (now - lastBallTapTime < 280L) {
                            // Double tap toggles lock
                            lastBallTapTime = 0L
                            config.isLocked = !config.isLocked
                            config.save(this)
                            applyConfigToOverlays()
                        } else {
                            lastBallTapTime = now
                            toggleTransparentPassThrough()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(ball, params)
        ballView = ball
        ballParams = params
        updateBallAppearance()
    }

    private fun updateBallAppearance() {
        val ball = ballView ?: return
        ball.text = when {
            isTransparentState -> "显"
            config.isLocked -> "锁"
            else -> "透"
        }
        val bgColor = when {
            isTransparentState -> Color.argb(190, 56, 189, 248)
            config.isLocked -> Color.argb(185, 245, 158, 11)
            else -> Color.argb(175, 15, 23, 42)
        }
        ball.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bgColor)
            setStroke(1.5f.let { (it * density).roundToInt() }, Color.argb(180, 255, 255, 255))
        }
    }

    private fun clampBallToScreen() {
        val ball = ballView ?: return
        val params = ballParams ?: return
        val (sw, sh) = getScreenSize()
        params.x = params.x.coerceIn(0, (sw - params.width).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (sh - params.height).coerceAtLeast(0))
        windowManager.updateViewLayout(ball, params)
    }

    private fun toggleSettingsPanel(forceOpen: Boolean = false) {
        if (settingsView != null) {
            if (!forceOpen) removeSettingsPanel()
            return
        }
        showSettingsPanel()
    }

    private fun showSettingsPanel() {
        if (settingsView != null) return
        val (sw, sh) = getScreenSize()
        val panelWidth = if (isLandscape()) (sw * 0.56f).roundToInt() else (sw * 0.92f).roundToInt()
        val panelMaxHeight = (sh * 0.56f).roundToInt()

        val panel = FloatingSettingsView(
            context = this,
            config = config,
            onConfigChanged = { updated ->
                updated.save(this)
                applyConfigToOverlays()
            },
            onResetPosition = {
                if (isLandscape()) {
                    config.landX = -1; config.landY = -1; config.landW = -1; config.landH = -1
                } else {
                    config.portX = -1; config.portY = -1; config.portW = -1; config.portH = -1
                }
                config.save(this)
                applyGeometryForCurrentOrientation()
            },
            onHideMask = {
                removeSettingsPanel()
                stopSelf()
            },
            onClose = {
                removeSettingsPanel()
            }
        )

        val params = WindowManager.LayoutParams(
            panelWidth,
            panelMaxHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 32.dp()
        }

        windowManager.addView(panel, params)
        settingsView = panel
    }

    private fun applyConfigToOverlays() {
        maskView?.updateConfig(config, showHandle = !config.isLocked)
        if (config.showFloatingBall && ballView == null) {
            createFloatingBall()
        } else if (!config.showFloatingBall && ballView != null) {
            removeFloatingBall()
        }
        updateBallAppearance()
    }

    private fun removeSettingsPanel() {
        settingsView?.let {
            runCatching { windowManager.removeView(it) }
        }
        settingsView = null
    }

    private fun removeFloatingBall() {
        ballView?.let {
            runCatching { windowManager.removeView(it) }
        }
        ballView = null
        ballParams = null
    }

    private fun removeMaskOverlay() {
        maskView?.let {
            runCatching { windowManager.removeView(it) }
        }
        maskView = null
        maskParams = null
    }
}
