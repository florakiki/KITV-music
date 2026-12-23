package com.kitv.music.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitv.music.ui.appContainer
import com.kitv.music.ui.radio.RadioChannel
import com.kitv.music.ui.radio.RadioKind
import com.kitv.music.ui.radio.radioFmChannels
import com.kitv.music.ui.radio.radioGuessChannels
import com.kitv.music.ui.radio.rememberRadioClick
import com.kitv.music.ui.theme.AppColors

/**
 * 手机电台页（Yang 2026-12-23 定，照 QQ音乐电台截图）：继续听 + 猜你想听四行 +
 * 沉浸电台两列 FM 卡，点任何卡/行直接拉真实歌单连播进播放页，不进歌单页。
 * 三套主题走 AppColors token 整套跟随；平板按宽度加列。
 */
@Composable
fun MobileRadioScreen(onOpenPlayer: () -> Unit, modifier: Modifier = Modifier) {
    val history by appContainer.libraryStore.history.collectAsState()
    val (radio, scope) = rememberRadioClick(onOpenPlayer)
    val continueTrack = history.tracks.firstOrNull()

    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = ((maxWidth - 32.dp) / 170.dp).toInt().coerceIn(2, 5)
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Radio, contentDescription = null, tint = AppColors.BrandPrimary, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("电台", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
                }
            }
            if (continueTrack != null) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(AppColors.Card)
                            .clickable { radio.playContinue(history.tracks, 0) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("继续听", fontSize = 13.sp, color = AppColors.TextMuted)
                            Text(
                                "${continueTrack.name} · ${continueTrack.singer}",
                                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(AppColors.BrandPrimary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "继续播放", tint = AppColors.OnAccent, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
            item { SectionTitle("猜你想听") }
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppColors.Card)
                        .padding(vertical = 6.dp),
                ) {
                    radioGuessChannels.forEach { ch ->
                        GuessRow(ch, loading = radio.loadingId == ch.id) { radio.play(scope, ch) }
                    }
                }
            }
            item { SectionTitle("沉浸电台") }
            val rows = radioFmChannels.chunked(columns)
            items(rows.size) { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows[r].forEach { ch ->
                        FmCard(ch, loading = radio.loadingId == ch.id, modifier = Modifier.weight(1f)) {
                            radio.play(scope, ch)
                        }
                    }
                    repeat(columns - rows[r].size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (radio.error != null) {
                item {
                    Text(
                        radio.error!!, fontSize = 14.sp, color = AppColors.Danger,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
}

@Composable
private fun GuessRow(channel: RadioChannel, loading: Boolean, onClick: () -> Unit) {
    val icon: ImageVector = when (channel.kind) {
        RadioKind.LOVE -> Icons.Filled.Favorite
        else -> Icons.Filled.Radio
    }
    val highlight = channel.kind == RadioKind.PERSONAL
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (highlight) AppColors.BrandPrimary else AppColors.TextSecondary,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                channel.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                color = if (highlight) AppColors.BrandPrimary else AppColors.TextPrimary,
            )
            Text(channel.tag, fontSize = 12.sp, color = AppColors.TextMuted)
        }
        if (loading) {
            CircularProgressIndicator(color = AppColors.BrandPrimary, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Filled.PlayArrow, contentDescription = "播放", tint = AppColors.BrandPrimary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun FmCard(channel: RadioChannel, loading: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(AppColors.Card)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(AppColors.GreenSoft)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(channel.tag, fontSize = 12.sp, color = AppColors.BrandPrimary, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            channel.title, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(color = AppColors.BrandPrimary, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(6.dp))
                Text("正在拉歌…", fontSize = 13.sp, color = AppColors.TextMuted)
            } else {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = AppColors.BrandPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("点开连播", fontSize = 13.sp, color = AppColors.TextMuted)
            }
        }
    }
}
