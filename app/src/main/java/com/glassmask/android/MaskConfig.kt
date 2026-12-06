package com.glassmask.android

import android.content.Context
import android.graphics.Color

data class MaskPreset(
    val name: String,
    val opacityPercent: Int,
    val frostPercent: Int,
    val tintColor: Int,
    val tintAlphaPercent: Int,
    val highlightPercent: Int,
    val cornerRadiusDp: Int
)

data class MaskConfig(
    var opacityPercent: Int = 82,
    var frostPercent: Int = 72,
    var tintColor: Int = Color.rgb(218, 236, 255),
    var tintAlphaPercent: Int = 40,
    var highlightPercent: Int = 75,
    var cornerRadiusDp: Int = 20,
    var peekMode: Int = PEEK_HOLD,
    var isLocked: Boolean = false,
    var showFloatingBall: Boolean = true,
    var portX: Int = -1,
    var portY: Int = -1,
    var portW: Int = -1,
    var portH: Int = -1,
    var landX: Int = -1,
    var landY: Int = -1,
    var landW: Int = -1,
    var landH: Int = -1,
    var ballX: Int = -1,
    var ballY: Int = -1
) {
    companion object {
        const val PEEK_HOLD = 0        // 按住变全透明，松手恢复
        const val PEEK_TOGGLE = 1      // 单击切换透明/遮罩（透明时点击穿透）
        const val PEEK_AUTO_3S = 2     // 单击透明3秒后自动恢复

        private const val PREFS_NAME = "glass_mask_prefs"

        val PRESETS = listOf(
            MaskPreset(
                name = "液态冰晶",
                opacityPercent = 82,
                frostPercent = 72,
                tintColor = Color.rgb(220, 238, 255),
                tintAlphaPercent = 40,
                highlightPercent = 78,
                cornerRadiusDp = 20
            ),
            MaskPreset(
                name = "深色液态",
                opacityPercent = 88,
                frostPercent = 68,
                tintColor = Color.rgb(24, 32, 46),
                tintAlphaPercent = 74,
                highlightPercent = 65,
                cornerRadiusDp = 20
            ),
            MaskPreset(
                name = "极光冰蓝",
                opacityPercent = 84,
                frostPercent = 70,
                tintColor = Color.rgb(125, 211, 252),
                tintAlphaPercent = 48,
                highlightPercent = 82,
                cornerRadiusDp = 24
            ),
            MaskPreset(
                name = "暖雾琥珀",
                opacityPercent = 85,
                frostPercent = 74,
                tintColor = Color.rgb(253, 230, 188),
                tintAlphaPercent = 52,
                highlightPercent = 70,
                cornerRadiusDp = 18
            ),
            MaskPreset(
                name = "纯黑重遮",
                opacityPercent = 96,
                frostPercent = 20,
                tintColor = Color.rgb(15, 18, 24),
                tintAlphaPercent = 92,
                highlightPercent = 30,
                cornerRadiusDp = 14
            )
        )

        val PALETTE_COLORS = intArrayOf(
            Color.rgb(255, 255, 255),
            Color.rgb(220, 238, 255),
            Color.rgb(125, 211, 252),
            Color.rgb(147, 197, 253),
            Color.rgb(196, 181, 253),
            Color.rgb(249, 168, 212),
            Color.rgb(253, 230, 188),
            Color.rgb(167, 243, 208),
            Color.rgb(100, 116, 139),
            Color.rgb(51, 65, 85),
            Color.rgb(24, 32, 46),
            Color.rgb(10, 12, 16)
        )

        fun load(context: Context): MaskConfig {
            val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return MaskConfig(
                opacityPercent = sp.getInt("opacityPercent", 82).coerceIn(10, 100),
                frostPercent = sp.getInt("frostPercent", 72).coerceIn(0, 100),
                tintColor = sp.getInt("tintColor", Color.rgb(218, 236, 255)),
                tintAlphaPercent = sp.getInt("tintAlphaPercent", 40).coerceIn(0, 95),
                highlightPercent = sp.getInt("highlightPercent", 75).coerceIn(0, 100),
                cornerRadiusDp = sp.getInt("cornerRadiusDp", 20).coerceIn(0, 40),
                peekMode = sp.getInt("peekMode", PEEK_HOLD).coerceIn(0, 2),
                isLocked = sp.getBoolean("isLocked", false),
                showFloatingBall = sp.getBoolean("showFloatingBall", true),
                portX = sp.getInt("portX", -1),
                portY = sp.getInt("portY", -1),
                portW = sp.getInt("portW", -1),
                portH = sp.getInt("portH", -1),
                landX = sp.getInt("landX", -1),
                landY = sp.getInt("landY", -1),
                landW = sp.getInt("landW", -1),
                landH = sp.getInt("landH", -1),
                ballX = sp.getInt("ballX", -1),
                ballY = sp.getInt("ballY", -1)
            )
        }
    }

    fun applyPreset(preset: MaskPreset) {
        opacityPercent = preset.opacityPercent
        frostPercent = preset.frostPercent
        tintColor = preset.tintColor
        tintAlphaPercent = preset.tintAlphaPercent
        highlightPercent = preset.highlightPercent
        cornerRadiusDp = preset.cornerRadiusDp
    }

    fun save(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt("opacityPercent", opacityPercent)
            .putInt("frostPercent", frostPercent)
            .putInt("tintColor", tintColor)
            .putInt("tintAlphaPercent", tintAlphaPercent)
            .putInt("highlightPercent", highlightPercent)
            .putInt("cornerRadiusDp", cornerRadiusDp)
            .putInt("peekMode", peekMode)
            .putBoolean("isLocked", isLocked)
            .putBoolean("showFloatingBall", showFloatingBall)
            .putInt("portX", portX)
            .putInt("portY", portY)
            .putInt("portW", portW)
            .putInt("portH", portH)
            .putInt("landX", landX)
            .putInt("landY", landY)
            .putInt("landW", landW)
            .putInt("landH", landH)
            .putInt("ballX", ballX)
            .putInt("ballY", ballY)
            .apply()
    }
}
