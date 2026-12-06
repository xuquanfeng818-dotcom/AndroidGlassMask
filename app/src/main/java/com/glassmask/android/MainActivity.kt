package com.glassmask.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var config: MaskConfig
    private lateinit var previewMask: LiquidGlassMaskView
    private lateinit var permStatusText: TextView
    private lateinit var toggleServiceBtn: Button

    private val dp: Float
        get() = resources.displayMetrics.density

    private fun Int.dp(): Int = (this * dp).roundToInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        config = MaskConfig.load(this)
        buildUi()
        requestNotificationPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        config = MaskConfig.load(this)
        previewMask.updateConfig(config, showHandle = true)
        refreshStatus()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    100
                )
            }
        }
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F172A"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp(), 28.dp(), 20.dp(), 28.dp())
        }

        // Title
        root.addView(TextView(this).apply {
            text = "液态玻璃遮罩"
            setTextColor(Color.WHITE)
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "适配哔哩哔哩、YouTube 等全屏视频的安卓悬浮字幕遮罩"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13.5f
            setPadding(0, 6.dp(), 0, 18.dp())
        })

        // Interactive Demo Preview Card
        val previewCard = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                136.dp()
            ).apply { bottomMargin = 16.dp() }
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#1E3A8A"), Color.parseColor("#0F766E"), Color.parseColor("#312E81"))
            ).apply {
                cornerRadius = 20.dp().toFloat()
            }
        }

        val sampleSubtitles = TextView(this).apply {
            text = "Practice listening without peeking at subtitles\n按住下方液态玻璃块，体验瞬间全透明透视"
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            setLineSpacing(4.dp().toFloat(), 1f)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        previewCard.addView(sampleSubtitles)

        previewMask = LiquidGlassMaskView(this).apply {
            updateConfig(config, showHandle = true)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                68.dp(),
                Gravity.BOTTOM
            ).apply {
                setMargins(18.dp(), 0, 18.dp(), 16.dp())
            }
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { setPeeking(true); true }
                    android.view.MotionEvent.ACTION_UP,
                    android.view.MotionEvent.ACTION_CANCEL -> { setPeeking(false); true }
                    else -> false
                }
            }
        }
        previewCard.addView(previewMask)
        root.addView(previewCard)

        // Permission status banner
        permStatusText = TextView(this).apply {
            textSize = 13f
            setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16.dp() }
            setOnClickListener { openOverlayPermissionSettings() }
        }
        root.addView(permStatusText)

        // Primary Start / Stop Button
        toggleServiceBtn = Button(this).apply {
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#082F49"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                52.dp()
            ).apply { bottomMargin = 12.dp() }
            setOnClickListener { onToggleServiceClicked() }
        }
        root.addView(toggleServiceBtn)

        // Open Floating Palette Button
        val settingsBtn = Button(this).apply {
            text = "打开悬浮调色板与质感设置"
            textSize = 14.5f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = 16.dp().toFloat()
                setStroke(1.dp(), Color.parseColor("#475569"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                48.dp()
            ).apply { bottomMargin = 20.dp() }
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    openOverlayPermissionSettings()
                    return@setOnClickListener
                }
                startOverlayService(MaskOverlayService.ACTION_OPEN_SETTINGS)
            }
        }
        root.addView(settingsBtn)

        // Usage guide card
        val guideCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = 16.dp().toFloat()
            }
        }
        guideCard.addView(TextView(this).apply {
            text = "手机端快捷手势说明"
            setTextColor(Color.WHITE)
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, 8.dp())
        })
        val tips = listOf(
            "• 自由移动与缩放：拖动遮罩主体可移动位置，拖动右下角斜线手柄可自由调整宽高；横屏与竖屏位置会自动分别记忆。",
            "• 瞬间全透明透视：默认“按住透视”（手指按住遮罩变全透明，松手恢复）；也可在设置中切换为“单击切换”或“单击透视 3 秒自动恢复”。",
            "• 悬浮快捷球（替代 Alt+Q）：单击小球一键切换全透明穿透/恢复遮罩；双击锁定防误触；长按直接在视频上方唤出调色板。",
            "• 控制中心开关：下拉手机快捷开关栏，编辑添加“液态遮罩”磁贴即可随时一键启停。"
        )
        tips.forEach { tip ->
            guideCard.addView(TextView(this).apply {
                text = tip
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 12.8f
                setLineSpacing(3.dp().toFloat(), 1f)
                setPadding(0, 0, 0, 6.dp())
            })
        }
        root.addView(guideCard)

        scroll.addView(root)
        setContentView(scroll)
        refreshStatus()
    }

    private fun refreshStatus() {
        val granted = Settings.canDrawOverlays(this)
        if (granted) {
            permStatusText.text = "✓ 悬浮窗权限已就绪（可在哔哩哔哩等任意 App 上层显示）"
            permStatusText.setTextColor(Color.parseColor("#86EFAC"))
            permStatusText.background = GradientDrawable().apply {
                setColor(Color.argb(45, 34, 197, 94))
                cornerRadius = 14.dp().toFloat()
                setStroke(1.dp(), Color.argb(90, 74, 222, 128))
            }
        } else {
            permStatusText.text = "! 需要授予“显示在其他应用的上层”权限（点此前往开启）"
            permStatusText.setTextColor(Color.parseColor("#FDE68A"))
            permStatusText.background = GradientDrawable().apply {
                setColor(Color.argb(45, 245, 158, 11))
                cornerRadius = 14.dp().toFloat()
                setStroke(1.dp(), Color.argb(110, 251, 191, 36))
            }
        }

        val running = MaskOverlayService.isRunning
        toggleServiceBtn.text = if (running) "关闭悬浮遮罩" else "启动悬浮遮罩"
        toggleServiceBtn.setTextColor(if (running) Color.WHITE else Color.parseColor("#082F49"))
        toggleServiceBtn.background = GradientDrawable().apply {
            setColor(if (running) Color.parseColor("#DC2626") else Color.parseColor("#38BDF8"))
            cornerRadius = 16.dp().toFloat()
        }
    }

    private fun onToggleServiceClicked() {
        if (!Settings.canDrawOverlays(this)) {
            openOverlayPermissionSettings()
            return
        }
        if (MaskOverlayService.isRunning) {
            startService(Intent(this, MaskOverlayService::class.java).setAction(MaskOverlayService.ACTION_STOP))
            toggleServiceBtn.postDelayed({ refreshStatus() }, 250L)
        } else {
            startOverlayService(MaskOverlayService.ACTION_START)
            toggleServiceBtn.postDelayed({ refreshStatus() }, 250L)
        }
    }

    private fun startOverlayService(action: String) {
        val intent = Intent(this, MaskOverlayService::class.java).setAction(action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun openOverlayPermissionSettings() {
        Toast.makeText(this, "请在列表中找到「液态玻璃遮罩」并开启悬浮窗权限", Toast.LENGTH_LONG).show()
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }
}
