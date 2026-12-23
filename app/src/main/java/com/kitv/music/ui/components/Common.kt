package com.kitv.music.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.CircularProgressIndicator
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.kitv.music.data.model.Quality
import com.kitv.music.data.model.SourceID
import com.kitv.music.ui.theme.AppColors
import coil.compose.AsyncImage


/**
 * 焦点滚动边距（Yang 2026-12-23）：默认 bringIntoView 只保证焦点卡本身完整露出，
 * 卡片上面的区段标题（如「精选推荐」）和下面的标题/播放量不在范围内，向下再向上
 * 回顶时标题被顶出屏幕、最后一行底部信息被切。把请求矩形上下各扩一截，
 * 滚动时标题和底部信息跟着完整露出，上下留边距，不居中顶掉标题。
 * 上扩 120px 够区段标题；下扩 260px 够卡下标题+播放量+底部边距，最后一行完整露出。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.focusScrollMargin(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused, size) {
        if (focused && size != IntSize.Zero) {
            delay(80)
            if (focused) runCatching {
                requester.bringIntoView(
                    Rect(0f, -120f, size.width.toFloat(), size.height + 260f),
                )
            }
        }
    }
    return this
        .bringIntoViewRequester(requester)
        .onSizeChanged { size = it }
        .onFocusChanged { focused = it.hasFocus }
}

/** A focusable surface with green border + scale on focus — base for cards and rows.
 *  Pass [onLongClick] to wire long-press OK (tv-material Surface picks it up natively). */
@Composable
fun TvFocusable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    container: Color = AppColors.Card,
    focusedContainer: Color = AppColors.CardElevated,
    focusedBorderColor: Color = AppColors.AccentGreen,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.focusScrollMargin(),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            focusedContainerColor = focusedContainer,
            pressedContainerColor = focusedContainer,
            contentColor = AppColors.TextPrimary,
            focusedContentColor = AppColors.TextPrimary,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, focusedBorderColor), shape = shape),
        ),
        content = { content() },
    )
}

/** Album/cover artwork via Coil with a music-note placeholder. */
@Composable
fun Artwork(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    Box(modifier = modifier.clip(shape).background(AppColors.GreenSoft), contentAlignment = Alignment.Center) {
        if (url.isNullOrEmpty()) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(28.dp))
        } else {
            AsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
fun SourceChip(source: SourceID, modifier: Modifier = Modifier) {
    val tint = source.tint()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(source.displayName, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun QualityBadge(qualities: List<Quality>, modifier: Modifier = Modifier) {
    val (label, tint) = when {
        qualities.contains(Quality.FLAC24) -> "Hi-Res" to AppColors.QualityHires
        qualities.contains(Quality.FLAC) -> "SQ" to AppColors.QualityLossless
        qualities.contains(Quality.K320) -> "HQ" to AppColors.QualityHq
        else -> return
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(tint.copy(alpha = 0.18f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = AppColors.AccentGreen)
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = AppColors.TextSecondary, fontSize = 15.sp)
    }
}

fun SourceID.tint(): Color = when (this) {
    SourceID.KW -> AppColors.SourceKw
    SourceID.KG -> AppColors.SourceKg
    SourceID.TX -> AppColors.SourceTx
    SourceID.WY -> AppColors.SourceWy
    SourceID.MG -> AppColors.SourceMg
    SourceID.LOCAL -> AppColors.SourceLocal
}

/**
 * Lazy-list keys must be unique, or Compose crashes ("Key … was already used") the moment the
 * duplicate scrolls into view — and platform search/list APIs (酷狗 especially) do return the same
 * song twice. Keeps the natural key for the first occurrence and suffixes repeats, so lists whose
 * click handlers depend on the index (play queue = list order) can keep every row.
 */
fun uniqueKeys(keys: List<String>): List<String> {
    val seen = HashMap<String, Int>()
    return keys.map { k ->
        val n = (seen[k] ?: 0) + 1
        seen[k] = n
        if (n == 1) k else "$k#$n"
    }
}
