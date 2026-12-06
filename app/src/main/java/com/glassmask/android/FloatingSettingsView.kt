package com.glassmask.android

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Floating dark-glass settings & color palette panel displayed over any app
 * so users can drag sliders and preview the liquid glass mask in real time.
 */
class FloatingSettingsView(
    context: Context,
    private val config: MaskConfig,
    private val onConfigChanged: (MaskConfig) -> Unit,
    private val onResetPosition: () -> Unit,
    private val onHideMask: () -> Unit,
    private val onClose: () -> Unit
) : LinearLayout(context) {

    private val dp = resources.displayMetrics.density
    private fun Int.dp(): Int = (this * dp).roundToInt()

    private lateinit var opacityLabel: TextView
    private lateinit var opacitySeek: SeekBar
    private lateinit var frostLabel: TextView
    private lateinit var frostSeek: SeekBar
    private lateinit var tintAlphaLabel: TextView
    private lateinit var tintAlphaSeek: SeekBar
    private lateinit var highlightLabel: TextView
    private lateinit var highlightSeek: SeekBar
    private lateinit var radiusLabel: TextView
    private lateinit var radiusSeek: SeekBar
    private lateinit var hueSeek: SeekBar
    private lateinit var satSeek: SeekBar
    private lateinit var colorPreviewDot: View
    private lateinit var lockSwitch: Switch
    private lateinit var ballSwitch: Switch
    private val modeButtons = mutableListOf<TextView>()

    private var updatingUi = false

    init {
        orientation = VERTICAL
        setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
        background = GradientDrawable().apply {
            setColor(Color.argb(238, 17, 24, 39))
            cornerRadius = 22.dp().toFloat()
            setStroke(1.dp(), Color.argb(90, 148, 163, 184))
        }

        // Title bar
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val title = TextView(context).apply {
            text = "液态玻璃遮罩 — 调色板与设置"
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(context).apply {
            text = "完成"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(12.dp(), 6.dp(), 4.dp(), 6.dp())
            setOnClickListener { onClose() }
        }
        header.addView(title)
        header.addView(closeBtn)
        addView(header)

        // Scrollable content body
        val scroll = ScrollView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = 10.dp()
            }
            isVerticalScrollBarEnabled = true
        }
        val body = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        // 1. Presets
        body.addView(sectionTitle("一键液态预设"))
        val presetScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 10.dp()
            }
        }
        val presetRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        MaskConfig.PRESETS.forEach { preset ->
            val chip = TextView(context).apply {
                text = preset.name
                setTextColor(Color.WHITE)
                textSize = 12f
                setPadding(12.dp(), 7.dp(), 12.dp(), 7.dp())
                background = roundedBg(Color.argb(210, 30, 41, 59), 14.dp(), Color.argb(110, 148, 163, 184))
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = 8.dp()
                }
                setOnClickListener {
                    config.applyPreset(preset)
                    syncFromConfig()
                    onConfigChanged(config)
                }
            }
            presetRow.addView(chip)
        }
        presetScroll.addView(presetRow)
        body.addView(presetScroll)

        // 2. Color Palette + HSV sliders
        val colorHeader = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 6.dp()
            }
        }
        colorHeader.addView(sectionTitle("玻璃调色板").apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        })
        colorPreviewDot = View(context).apply {
            layoutParams = LayoutParams(22.dp(), 22.dp())
        }
        colorHeader.addView(colorPreviewDot)
        body.addView(colorHeader)

        val swatchScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 8.dp()
            }
        }
        val swatchRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        MaskConfig.PALETTE_COLORS.forEach { c ->
            val dot = View(context).apply {
                background = roundedBg(c, 15.dp(), Color.argb(160, 255, 255, 255))
                layoutParams = LayoutParams(30.dp(), 30.dp()).apply {
                    marginEnd = 8.dp()
                }
                setOnClickListener {
                    config.tintColor = c
                    syncColorControls()
                    onConfigChanged(config)
                }
            }
            swatchRow.addView(dot)
        }
        swatchScroll.addView(swatchRow)
        body.addView(swatchScroll)

        // Custom Hue & Saturation fine tuning
        body.addView(smallLabel("自定义色相 (Hue)"))
        hueSeek = SeekBar(context).apply {
            max = 360
            setOnSeekBarChangeListener(simpleSeekListener { updateColorFromHsv() })
        }
        body.addView(hueSeek)

        body.addView(smallLabel("色彩饱和度 (Saturation)"))
        satSeek = SeekBar(context).apply {
            max = 100
            setOnSeekBarChangeListener(simpleSeekListener { updateColorFromHsv() })
        }
        body.addView(satSeek)

        // 3. Core sliders
        body.addView(sectionTitle("液态质感与透明度（实时预览）").apply {
            setPadding(0, 8.dp(), 0, 4.dp())
        })

        opacityLabel = smallLabel("")
        opacitySeek = SeekBar(context).apply {
            max = 90 // 10..100
            setOnSeekBarChangeListener(simpleSeekListener { progress ->
                config.opacityPercent = progress + 10
                updateLabels()
                onConfigChanged(config)
            })
        }
        body.addView(opacityLabel)
        body.addView(opacitySeek)

        frostLabel = smallLabel("")
        frostSeek = SeekBar(context).apply {
            max = 100
            setOnSeekBarChangeListener(simpleSeekListener { progress ->
                config.frostPercent = progress
                updateLabels()
                onConfigChanged(config)
            })
        }
        body.addView(frostLabel)
        body.addView(frostSeek)

        tintAlphaLabel = smallLabel("")
        tintAlphaSeek = SeekBar(context).apply {
            max = 95
            setOnSeekBarChangeListener(simpleSeekListener { progress ->
                config.tintAlphaPercent = progress
                updateLabels()
                onConfigChanged(config)
            })
        }
        body.addView(tintAlphaLabel)
        body.addView(tintAlphaSeek)

        highlightLabel = smallLabel("")
        highlightSeek = SeekBar(context).apply {
            max = 100
            setOnSeekBarChangeListener(simpleSeekListener { progress ->
                config.highlightPercent = progress
                updateLabels()
                onConfigChanged(config)
            })
        }
        body.addView(highlightLabel)
        body.addView(highlightSeek)

        radiusLabel = smallLabel("")
        radiusSeek = SeekBar(context).apply {
            max = 40
            setOnSeekBarChangeListener(simpleSeekListener { progress ->
                config.cornerRadiusDp = progress
                updateLabels()
                onConfigChanged(config)
            })
        }
        body.addView(radiusLabel)
        body.addView(radiusSeek)

        // 4. Peek interaction mode
        body.addView(sectionTitle("透视查看字幕方式").apply {
            setPadding(0, 10.dp(), 0, 6.dp())
        })
        val modeRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 10.dp()
            }
        }
        val modeTitles = listOf("按住透视", "单击切换", "透视3秒")
        modeTitles.forEachIndexed { index, textLabel ->
            val btn = TextView(context).apply {
                text = textLabel
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(6.dp(), 8.dp(), 6.dp(), 8.dp())
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (index > 0) marginStart = 6.dp()
                }
                setOnClickListener {
                    config.peekMode = index
                    updateModeButtons()
                    onConfigChanged(config)
                }
            }
            modeButtons.add(btn)
            modeRow.addView(btn)
        }
        body.addView(modeRow)

        // 5. Switches
        lockSwitch = Switch(context).apply {
            text = "锁定位置与大小（防误触拖动）"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 13f
            setPadding(0, 6.dp(), 0, 6.dp())
            setOnCheckedChangeListener { _, checked ->
                if (!updatingUi) {
                    config.isLocked = checked
                    onConfigChanged(config)
                }
            }
        }
        body.addView(lockSwitch)

        ballSwitch = Switch(context).apply {
            text = "显示悬浮快捷开关球（一键透视/设置）"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 13f
            setPadding(0, 6.dp(), 0, 10.dp())
            setOnCheckedChangeListener { _, checked ->
                if (!updatingUi) {
                    config.showFloatingBall = checked
                    onConfigChanged(config)
                }
            }
        }
        body.addView(ballSwitch)

        // 6. Action buttons
        val actionRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val resetBtn = Button(context).apply {
            text = "重置位置"
            textSize = 12f
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#334155"), 12.dp(), Color.TRANSPARENT)
            layoutParams = LayoutParams(0, 38.dp(), 1f).apply { marginEnd = 8.dp() }
            setOnClickListener { onResetPosition() }
        }
        val hideBtn = Button(context).apply {
            text = "停止遮罩"
            textSize = 12f
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#B91C1C"), 12.dp(), Color.TRANSPARENT)
            layoutParams = LayoutParams(0, 38.dp(), 1f)
            setOnClickListener { onHideMask() }
        }
        actionRow.addView(resetBtn)
        actionRow.addView(hideBtn)
        body.addView(actionRow)

        scroll.addView(body)
        addView(scroll)

        syncFromConfig()
    }

    private fun syncFromConfig() {
        updatingUi = true
        opacitySeek.progress = (config.opacityPercent - 10).coerceIn(0, 90)
        frostSeek.progress = config.frostPercent.coerceIn(0, 100)
        tintAlphaSeek.progress = config.tintAlphaPercent.coerceIn(0, 95)
        highlightSeek.progress = config.highlightPercent.coerceIn(0, 100)
        radiusSeek.progress = config.cornerRadiusDp.coerceIn(0, 40)
        lockSwitch.isChecked = config.isLocked
        ballSwitch.isChecked = config.showFloatingBall
        syncColorControls()
        updateLabels()
        updateModeButtons()
        updatingUi = false
    }

    private fun syncColorControls() {
        val prev = updatingUi
        updatingUi = true
        val hsv = FloatArray(3)
        Color.colorToHSV(config.tintColor, hsv)
        hueSeek.progress = hsv[0].roundToInt().coerceIn(0, 360)
        satSeek.progress = (hsv[1] * 100f).roundToInt().coerceIn(0, 100)
        colorPreviewDot.background = roundedBg(config.tintColor, 11.dp(), Color.WHITE)
        updatingUi = prev
    }

    private fun updateColorFromHsv() {
        val hsv = FloatArray(3)
        Color.colorToHSV(config.tintColor, hsv)
        val brightness = if (hsv[2] < 0.25f) 0.85f else hsv[2]
        config.tintColor = Color.HSVToColor(floatArrayOf(hueSeek.progress.toFloat(), satSeek.progress / 100f, brightness))
        colorPreviewDot.background = roundedBg(config.tintColor, 11.dp(), Color.WHITE)
        onConfigChanged(config)
    }

    private fun updateLabels() {
        opacityLabel.text = "整体不透明度：${config.opacityPercent}%"
        frostLabel.text = "磨砂雾化强度：${config.frostPercent}%"
        tintAlphaLabel.text = "玻璃染色浓度：${config.tintAlphaPercent}%"
        highlightLabel.text = "液态高光与边缘折射：${config.highlightPercent}%"
        radiusLabel.text = "圆角弧度：${config.cornerRadiusDp} dp"
    }

    private fun updateModeButtons() {
        modeButtons.forEachIndexed { idx, btn ->
            val selected = idx == config.peekMode
            btn.setTextColor(if (selected) Color.parseColor("#082F49") else Color.parseColor("#E2E8F0"))
            btn.background = roundedBg(
                if (selected) Color.parseColor("#38BDF8") else Color.parseColor("#1E293B"),
                12.dp(),
                if (selected) Color.parseColor("#7DD3FC") else Color.argb(90, 148, 163, 184)
            )
        }
    }

    private fun sectionTitle(textStr: String): TextView = TextView(context).apply {
        text = textStr
        setTextColor(Color.parseColor("#94A3B8"))
        textSize = 12f
        setTypeface(null, Typeface.BOLD)
        setPadding(0, 2.dp(), 0, 4.dp())
    }

    private fun smallLabel(textStr: String): TextView = TextView(context).apply {
        text = textStr
        setTextColor(Color.parseColor("#E2E8F0"))
        textSize = 12.5f
        setPadding(0, 4.dp(), 0, 0)
    }

    private fun roundedBg(fillColor: Int, radiusPx: Int, strokeColor: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = radiusPx.toFloat()
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(1.dp(), strokeColor)
            }
        }
    }

    private fun simpleSeekListener(onChange: (Int) -> Unit): SeekBar.OnSeekBarChangeListener {
        return object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!updatingUi && fromUser) {
                    onChange(progress)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        }
    }
}
