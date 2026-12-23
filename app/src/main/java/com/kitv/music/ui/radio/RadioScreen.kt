package com.kitv.music.ui.radio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.kitv.music.ui.appContainer
import com.kitv.music.ui.components.TvFocusable
import com.kitv.music.ui.theme.AppColors

/**
 * 电视电台页（Yang 2026-12-23 定）：继续听 + 猜你想听四卡 + 沉浸电台 FM 卡网格，
 * 遥控方向键走、确认直接拉真实歌单连播进播放页。琥珀金/深蓝青走 token 跟随。
 */
@Composable
fun RadioScreen(onOpenPlayer: () -> Unit, modifier: Modifier = Modifier) {
    val history by appContainer.libraryStore.history.collectAsState()
    val (radio, scope) = rememberRadioClick(onOpenPlayer)
    val continueTrack = history.tracks.firstOrNull()

    // 四边留边（Yang 2026-12-23：全部页向下再向上最上面没显示全）：contentPadding
    // 上下留边，标题和它下面可聚焦的行合并成同一个 item——焦点上移滚进视野时
    // 标题跟着一起完整显示，不再只滚行、标题被切、直接跳顶栏。
    LazyColumn(
        modifier.fillMaxSize().padding(horizontal = 6.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Radio, contentDescription = null, tint = AppColors.BrandPrimary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text("电台", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
                if (radio.error != null) {
                    Spacer(Modifier.width(20.dp))
                    Text(radio.error!!, fontSize = 16.sp, color = AppColors.Danger)
                }
            }
            if (continueTrack != null) {
                TvFocusable(onClick = { radio.playContinue(history.tracks, 0) }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("继续听", fontSize = 14.sp, color = AppColors.TextMuted)
                            Text(
                                "${continueTrack.name} · ${continueTrack.singer}",
                                fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                                color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(AppColors.BrandPrimary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "继续播放", tint = AppColors.OnAccent, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
          }
        }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("猜你想听", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                radioGuessChannels.forEach { ch ->
                    GuessCard(ch, loading = radio.loadingId == ch.id, modifier = Modifier.weight(1f)) {
                        radio.play(scope, ch)
                    }
                }
            }
          }
        }
        val rows = radioFmChannels.chunked(5)
        items(rows.size) { r ->
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (r == 0) Text("沉浸电台", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                rows[r].forEach { ch ->
                    FmCardTv(ch, loading = radio.loadingId == ch.id, modifier = Modifier.weight(1f)) {
                        radio.play(scope, ch)
                    }
                }
                repeat(5 - rows[r].size) { Spacer(Modifier.weight(1f)) }
            }
          }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun GuessCard(channel: RadioChannel, loading: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val highlight = channel.kind == RadioKind.PERSONAL
    TvFocusable(onClick = onClick, modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (channel.kind == RadioKind.LOVE) Icons.Filled.Favorite else Icons.Filled.Radio,
                    contentDescription = null,
                    tint = if (highlight) AppColors.BrandPrimary else AppColors.TextSecondary,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.weight(1f))
                if (loading) {
                    CircularProgressIndicator(color = AppColors.BrandPrimary, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "播放", tint = AppColors.BrandPrimary, modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                channel.title, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = if (highlight) AppColors.BrandPrimary else AppColors.TextPrimary,
            )
            Text(channel.tag, fontSize = 13.sp, color = AppColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FmCardTv(channel: RadioChannel, loading: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvFocusable(onClick = onClick, modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(AppColors.GreenSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(channel.tag, fontSize = 13.sp, color = AppColors.BrandPrimary, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                channel.title, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (loading) {
                    CircularProgressIndicator(color = AppColors.BrandPrimary, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("正在拉歌…", fontSize = 14.sp, color = AppColors.TextMuted)
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = AppColors.BrandPrimary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("点开连播", fontSize = 14.sp, color = AppColors.TextMuted)
                }
            }
        }
    }
}
