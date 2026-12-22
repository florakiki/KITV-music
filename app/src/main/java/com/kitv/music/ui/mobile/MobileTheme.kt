package com.kitv.music.ui.mobile

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.kitv.music.ui.theme.AppColors

/**
 * 手机版主题：普通 material3（不是 tv-material3，手机上要触屏组件）。
 * 三套：QQ绿浅色（原样）/ 琥珀金夜视（深棕底米白字）/ 深蓝青（深蓝底青蓝点缀），整套跟随。
 * scheme 在组合里按 AppColors token 现建，设置里切主题立刻整套换掉。
 * 弹窗/菜单等 Material 默认组件靠这里的 surface/onSurface，夜视下不会漏白底。
 */
@Composable
fun MobileTheme(content: @Composable () -> Unit) {
    val night = AppColors.isDark
    val scheme = if (night) {
        darkColorScheme(
            primary = AppColors.BrandPrimary,
            onPrimary = AppColors.OnAccent,
            secondary = AppColors.BrandPrimary,
            onSecondary = AppColors.OnAccent,
            background = AppColors.BgDeep,
            onBackground = AppColors.TextPrimary,
            surface = AppColors.BgPanel,
            onSurface = AppColors.TextPrimary,
            primaryContainer = AppColors.GreenSoft,
            onPrimaryContainer = AppColors.TextPrimary,
            secondaryContainer = AppColors.GreenSoft,
            onSecondaryContainer = AppColors.TextPrimary,
            tertiary = AppColors.BrandBright,
            onTertiary = AppColors.OnAccent,
            tertiaryContainer = AppColors.GreenSoft,
            onTertiaryContainer = AppColors.TextPrimary,
            surfaceVariant = AppColors.CardElevated,
            onSurfaceVariant = AppColors.TextSecondary,
            surfaceTint = AppColors.BrandPrimary,
            inverseSurface = AppColors.TextPrimary,
            inverseOnSurface = AppColors.BgDeep,
            inversePrimary = AppColors.BrandBright,
            surfaceContainerLowest = AppColors.BgDeep,
            surfaceContainerLow = AppColors.BgPanel,
            surfaceContainer = AppColors.Card,
            surfaceContainerHigh = AppColors.CardElevated,
            surfaceContainerHighest = AppColors.CardElevated,
            outlineVariant = AppColors.Line,
            outline = AppColors.Line,
            error = AppColors.Danger,
        )
    } else {
        lightColorScheme(
            primary = AppColors.BrandPrimary,
            onPrimary = AppColors.OnAccent,
            secondary = AppColors.BrandPrimary,
            onSecondary = AppColors.OnAccent,
            background = AppColors.BgDeep,
            onBackground = AppColors.TextPrimary,
            surface = AppColors.BgPanel,
            onSurface = AppColors.TextPrimary,
            primaryContainer = AppColors.GreenSoft,
            onPrimaryContainer = AppColors.TextPrimary,
            secondaryContainer = AppColors.GreenSoft,
            onSecondaryContainer = AppColors.TextPrimary,
            tertiary = AppColors.BrandBright,
            onTertiary = AppColors.OnAccent,
            tertiaryContainer = AppColors.GreenSoft,
            onTertiaryContainer = AppColors.TextPrimary,
            surfaceVariant = AppColors.CardElevated,
            onSurfaceVariant = AppColors.TextSecondary,
            surfaceTint = AppColors.BrandPrimary,
            inverseSurface = AppColors.TextPrimary,
            inverseOnSurface = AppColors.BgDeep,
            inversePrimary = AppColors.BrandBright,
            surfaceContainerLowest = AppColors.BgDeep,
            surfaceContainerLow = AppColors.BgPanel,
            surfaceContainer = AppColors.Card,
            surfaceContainerHigh = AppColors.CardElevated,
            surfaceContainerHighest = AppColors.CardElevated,
            outlineVariant = AppColors.Line,
            outline = AppColors.Line,
            error = AppColors.Danger,
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
