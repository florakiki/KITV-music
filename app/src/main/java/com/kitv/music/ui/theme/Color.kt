package com.kitv.music.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * 三套配色共用同一批 token 名，靠 [AppColors.palette] 切换：
 *  - [AppPalette.LIGHT_QQ]：手机版 QQ 音乐风浅色（浅白底、白卡片、QQ 绿），原样不动。
 *  - [AppPalette.AMBER_NIGHT]：琥珀金夜视（Yang 2026-12-21 定）：电视整套 + 手机夜视整套。
 *    深棕底、米白字、柔和琥珀金强调（#D9A441，比原 #E8B341 压一档，不艳不刺眼；
 *    焦点框用略亮一档 #E3B45C，温和不扎眼）。
 *  - [AppPalette.DEEP_BLUE]：深蓝青（Yang 2026-12-22 定，电视手机都要）：深蓝底
 *    #0F1B2D + 青蓝 #25D1DA 点缀，Amazon Music 那种色，焦点框略亮一档 #5FE3EA。
 * token 是带 getter 的 val，读的时候按当前 palette 取值；palette 是 Compose state，
 * 切换时读过 token 的界面自动重组，设置里切主题立刻整套换掉、不用重启。
 * 电视版按设置选琥珀金/深蓝青；手机版按设置选 QQ绿/琥珀金夜视/深蓝青。
 */
enum class AppPalette { LIGHT_QQ, AMBER_NIGHT, DEEP_BLUE }

object AppColors {
    var palette by mutableStateOf(AppPalette.AMBER_NIGHT)
    /** 深色套（夜视/深蓝青）：状态栏图标、弹窗 scheme 按这个走。 */
    val isDark: Boolean get() = palette != AppPalette.LIGHT_QQ
    private fun c(light: Long, amber: Long, blue: Long): Color = Color(
        when (palette) {
            AppPalette.LIGHT_QQ -> light
            AppPalette.AMBER_NIGHT -> amber
            AppPalette.DEEP_BLUE -> blue
        },
    )

    val BgDeep: Color get() = c(0xFFF4F6F4, 0xFF1B130C, 0xFF0F1B2D)
    val BgPanel: Color get() = c(0xFFFFFFFF, 0xFF261B11, 0xFF16263C)
    val Card: Color get() = c(0xFFFFFFFF, 0xFF2B2014, 0xFF1A2C44)
    val CardElevated: Color get() = c(0xFFF7F9F7, 0xFF37291A, 0xFF223854)

    // Brand：浅色 QQ 绿 / 夜视柔和琥珀金 / 深蓝青青蓝。UI 绑语义 token，别直接绑这里。
    val BrandPrimary: Color get() = c(0xFF00C168, 0xFFD9A441, 0xFF25D1DA)
    val BrandBright: Color get() = c(0xFF00A656, 0xFFE3B45C, 0xFF5FE3EA)

    // 历史别名（名字带 Green，取值跟 palette 走，夜视下是琥珀金）。
    val AccentGreen: Color get() = BrandPrimary
    val AccentGreenDim: Color get() = BrandPrimary.copy(alpha = 0.35f)
    val NeonGreen: Color get() = BrandPrimary

    // Interaction state
    val Selected: Color get() = BrandPrimary
    val Focus: Color get() = BrandBright
    val Progress: Color get() = BrandPrimary.copy(alpha = 0.92f)
    val WaveformGhost: Color get() = BrandPrimary.copy(alpha = 0.40f)
    val WaveformAmber: Color get() = c(0xFFE8B341, 0xFFD9A441, 0xFF25D1DA)

    // Functional（收藏爱心/报错红保留，夜视下柔一档）
    val Danger: Color get() = c(0xFFEF5A6F, 0xFFE06575, 0xFFF0717F)
    val Warning: Color get() = c(0xFFE8B341, 0xFFD9A441, 0xFFE8B341)
    val Info: Color get() = c(0xFF61AFEF, 0xFF7FA8C9, 0xFF7DD3FC)

    val TextPrimary: Color get() = c(0xFF1A1D1B, 0xFFF3EAD9, 0xFFF2F7FA)
    val TextSecondary: Color get() = c(0xFF5A635D, 0xFFC9BBA3, 0xFFB9CBDB)
    val TextMuted: Color get() = c(0xFF8A938C, 0xFF9C8F7A, 0xFF8299AD)

    val NavActiveBg: Color get() = c(0xFFE6F8EE, 0xFF3A2A16, 0xFF14404D)
    val NavInactiveBg: Color get() = c(0xFFECEFEC, 0xFF2B2014, 0xFF1A2C44)

    val FocusBorder: Color get() = Focus
    val FocusFill: Color get() = BrandPrimary.copy(alpha = 0.14f)

    val LyricActive: Color get() = BrandBright
    val LyricIdle: Color get() = c(0xFF55645A, 0xFF9C8F7A, 0xFF8299AD)

    // 浅色绿软底 / 夜视琥珀软底（占位图、选中指示、头像底等）
    val GreenSoft: Color get() = c(0xFFE6F8EE, 0xFF332612, 0xFF14384A)
    val GreenMid: Color get() = c(0xFFBFEEDA, 0xFF4A371C, 0xFF1D5066)
    val Line: Color get() = c(0xFFE6EAE6, 0xFF3D2E1D, 0xFF27435F)
    val Yellow: Color get() = c(0xFFFFE45C, 0xFFE8C877, 0xFFFFE45C)

    /** 强调色底上的字/图标：浅色绿底用白字，琥珀/青蓝底用深色字（白字压浅强调色看不清）。 */
    val OnAccent: Color get() = c(0xFFFFFFFF, 0xFF241708, 0xFF062A30)

    // Source tints — 平台标识色，夜视下压柔，别在深底上扎眼
    val SourceKw: Color get() = c(0xFFF26D4D, 0xFFE07A5F, 0xFFE07A5F)
    val SourceKg: Color get() = c(0xFF1AB0F0, 0xFF5FA8C9, 0xFF4FC3E8)
    val SourceTx: Color get() = c(0xFF33CC8C, 0xFF8FAE94, 0xFF5FD3A5)
    val SourceWy: Color get() = c(0xFFF24552, 0xFFD96A6A, 0xFFE06A7A)
    val SourceMg: Color get() = c(0xFFF28A1A, 0xFFD98E4A, 0xFFE8A04A)
    val SourceLocal: Color get() = c(0xFF8E8E93, 0xFFA79B8A, 0xFF9DB4C6)

    // Quality badge tints
    val QualityHires: Color get() = c(0xFFD99E21, 0xFFD9A441, 0xFFE8C877)
    val QualityLossless: Color get() = c(0xFF664DD9, 0xFF9A8AC9, 0xFF9A8AC9)
    val QualityHq: Color get() = c(0xFF1A8C6B, 0xFF8FAE94, 0xFF5FD3A5)
    val QualitySq: Color get() = c(0xFF8E8E93, 0xFFA79B8A, 0xFF9DB4C6)
}
