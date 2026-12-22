package com.kitv.music.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

// 电视整套琥珀金夜视（Yang 2026-12-21）：深棕底、米白字、柔和琥珀金焦点/选中。
// scheme 在组合里按 AppColors token 现建，token 换值这里跟着换。
@Composable
fun WalkmanTvTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = AppColors.AccentGreen,
        onPrimary = AppColors.OnAccent,
        secondary = AppColors.AccentGreen,
        onSecondary = AppColors.OnAccent,
        background = AppColors.BgDeep,
        onBackground = AppColors.TextPrimary,
        surface = AppColors.BgPanel,
        onSurface = AppColors.TextPrimary,
        surfaceVariant = AppColors.CardElevated,
        onSurfaceVariant = AppColors.TextSecondary,
        border = AppColors.FocusBorder,
        primaryContainer = AppColors.GreenSoft,
        onPrimaryContainer = AppColors.TextPrimary,
        secondaryContainer = AppColors.GreenSoft,
        onSecondaryContainer = AppColors.TextPrimary,
        tertiary = AppColors.BrandBright,
        onTertiary = AppColors.OnAccent,
        tertiaryContainer = AppColors.GreenSoft,
        onTertiaryContainer = AppColors.TextPrimary,
        surfaceTint = AppColors.BrandPrimary,
        inverseSurface = AppColors.TextPrimary,
        inverseOnSurface = AppColors.BgDeep,
        inversePrimary = AppColors.BrandBright,
        error = AppColors.Danger,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = WalkmanTypography,
        content = content,
    )
}

/** Spacing / radius tokens (mirrors DS.Spacing / DS.Radius). */
object Dimens {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    val radiusSmall = 8.dp
    val radiusMedium = 12.dp
    val radiusLarge = 18.dp
    val radiusXLarge = 28.dp
}

private val WalkmanTypography = Typography().let { base ->
    base.copy(
        displayMedium = base.displayMedium.copy(fontSize = 32.sp),
        titleLarge = base.titleLarge.copy(fontSize = 22.sp),
        bodyLarge = base.bodyLarge.copy(fontSize = 16.sp),
        bodyMedium = base.bodyMedium.copy(fontSize = 13.sp),
    )
}
