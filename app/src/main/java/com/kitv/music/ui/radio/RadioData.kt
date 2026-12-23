package com.kitv.music.ui.radio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.kitv.music.data.model.SourceID
import com.kitv.music.data.model.Track
import com.kitv.music.ui.appContainer
import com.kitv.music.ui.fetchOr
import com.kitv.music.ui.playList
import com.kitv.music.ui.recommend.buildGuessYouLike
import com.kitv.music.ui.recommend.mixedBoards
import com.kitv.music.ui.recommend.MixedKind
import com.kitv.music.ui.recommend.pickMixedBoard
import kotlinx.coroutines.launch

/**
 * 电台（Yang 2026-12-23 定，照 QQ音乐电台页）：继续听 + 猜你想听四行 +
 * 沉浸电台 FM 卡，手机电视同一套数据链，点卡直接拉真实歌单连播，
 * 不进歌单页、不编在线人数。
 */
enum class RadioKind { PERSONAL, CLASSIC, NICHE, LOVE, FM }

data class RadioChannel(
    val id: String,
    val title: String,
    val tag: String,
    val kind: RadioKind,
    /** FM / 小众类按关键词搜歌单，拉不到换下一个兜底。 */
    val keywords: List<String> = emptyList(),
)

val radioGuessChannels: List<RadioChannel> = listOf(
    RadioChannel("personal", "私人推荐", "按你的收藏和常听歌手推", RadioKind.PERSONAL),
    RadioChannel("classic", "经典熟悉", "老歌金曲", RadioKind.CLASSIC),
    RadioChannel("niche", "小众宝藏", "冷门好歌", RadioKind.NICHE, listOf("小众宝藏", "冷门好歌", "宝藏歌曲")),
    RadioChannel("love", "我喜欢的", "你的收藏", RadioKind.LOVE),
)

val radioFmChannels: List<RadioChannel> = listOf(
    RadioChannel("fm_study", "一起学习", "FM · Study", RadioKind.FM, listOf("学习专注", "学习音乐", "专注")),
    RadioChannel("fm_drive", "开车必听", "FM · Drive", RadioKind.FM, listOf("开车必听", "驾驶", "车载音乐")),
    RadioChannel("fm_sleep", "一起睡觉大觉", "FM · Sleep", RadioKind.FM, listOf("助眠", "睡眠音乐", "晚安")),
    RadioChannel("fm_slow", "0.8倍速", "FM · Slow", RadioKind.FM, listOf("慢歌", "慢速", "舒缓")),
    RadioChannel("fm_cantonese", "港风劲曲", "FM · Cantonese", RadioKind.FM, listOf("粤语金曲", "港风", "粤语")),
    RadioChannel("fm_jay", "JAY迷们", "FM · Jay", RadioKind.FM, listOf("周杰伦", "JAY")),
    RadioChannel("fm_drunk", "微醺酒馆", "FM · Drunk", RadioKind.FM, listOf("微醺", "酒馆", "爵士")),
    RadioChannel("fm_kpop", "K-POP来了", "FM · K-POP", RadioKind.FM, listOf("K-POP", "韩语热歌", "韩国流行")),
    RadioChannel("fm_happy", "通勤HAPPY", "FM · Happy", RadioKind.FM, listOf("通勤", "上班路上", "开心")),
    RadioChannel("fm_running", "跑出个未来", "FM · RUNNING", RadioKind.FM, listOf("跑步", "运动健身", "燃")),
    RadioChannel("fm_dreamcore", "梦核空间", "FM · Dreamcore", RadioKind.FM, listOf("梦核", "氛围音乐", "空灵")),
    RadioChannel("fm_walk", "City Walk", "FM · Walk", RadioKind.FM, listOf("City Walk", "城市漫步", "散步")),
    RadioChannel("fm_acg", "二次元激推", "FM · ACG", RadioKind.FM, listOf("二次元", "动漫歌曲", "ACG")),
    RadioChannel("fm_chill", "抽象Chill", "FM · CHILL", RadioKind.FM, listOf("Chill", "放松", "慵懒")),
    RadioChannel("fm_night", "深夜emo", "FM · Night", RadioKind.FM, listOf("深夜emo", "深夜", "伤感")),
)

// 每次点卡轮换计数（Yang 2026-12-23：实时拉但别一直这些歌）：
// 同一频道每点一次计数 +1，关键词起点、候选歌单、私人推荐歌手窗口都跟着轮换。
private val radioClickCounts = mutableMapOf<String, Int>()
private fun nextRadioRound(id: String): Int {
    val n = (radioClickCounts[id] ?: 0) + 1
    radioClickCounts[id] = n
    return n
}

/** 拉一个电台频道的曲目：全部真实数据，拉不到回空（界面提示重试）。 */
suspend fun fetchRadioTracks(channel: RadioChannel): List<Track> {
    val round = nextRadioRound(channel.id)
    val settings = appContainer.settingsStore.settings.value
    val history = appContainer.libraryStore.history.value.tracks
    val loved = appContainer.libraryStore.love.value.tracks
    return when (channel.kind) {
        RadioKind.PERSONAL -> fetchOr(emptyList()) {
            buildGuessYouLike(appContainer.catalogs, appContainer.boards, settings.homeSources, history, loved, rotateSeed = round)
        }
        RadioKind.LOVE -> loved.shuffled()
        RadioKind.CLASSIC -> {
            val board = mixedBoards.firstOrNull { it.kind == MixedKind.CLASSIC }
                ?.let { pickMixedBoard(it, settings.homeSources) }
            val fromBoard = if (board != null) fetchOr(emptyList()) {
                appContainer.boards.serviceFor(board.source)?.fetchTracks(board.bangid, 1).orEmpty()
            } else emptyList()
            fromBoard.shuffled().take(60).ifEmpty { fetchByKeywords(listOf("经典老歌", "怀旧金曲", "老歌"), round) }
        }
        RadioKind.NICHE, RadioKind.FM -> fetchByKeywords(channel.keywords, round)
    }
}

/** 按关键词搜歌单取详情连播；歌单拉不到退回按关键词搜歌。 */
private suspend fun fetchByKeywords(keywords: List<String>, round: Int = 0): List<Track> {
    // 关键词轮换起点：每次点同一张卡先搜的词不一样，候选歌单自然换一批。
    val ordered = if (keywords.isEmpty()) keywords
        else keywords.drop(round % keywords.size) + keywords.take(round % keywords.size)
    for (kw in ordered) {
        val lists = fetchOr(emptyList()) { appContainer.songlists.searchAll(kw, 1) }
        // 曲目多的歌单里随机挑顺序（Yang 2026-12-23：别每次同一张）：先按曲目数
        // 取前 8 张够播的候选，再打乱逐个试详情，每次点大概率换一张歌单。
        val candidates = lists.sortedByDescending { it.trackCount ?: 0 }.take(8).shuffled()
        for (info in candidates) {
            val tracks = fetchOr(emptyList()) {
                appContainer.songlists.serviceFor(info.source)?.fetchDetail(info)?.tracks.orEmpty()
            }
            if (tracks.size >= 8) return tracks.shuffled().take(60)
        }
    }
    for (kw in ordered) {
        val tracks = fetchOr(emptyList()) { appContainer.catalogs.searchAll(kw, 1 + round % 3) }
        if (tracks.isNotEmpty()) return tracks.shuffled().take(60)
    }
    return emptyList()
}

/**
 * 电台点卡直接播的状态机（手机电视共用）：点卡 → 拉曲目 → 连播进播放页。
 * 拉不到设 error 提示，点同一张卡就是重试；拉取中同一频道不重复点。
 */
class RadioClickState(private val onOpenPlayer: () -> Unit) {
    var loadingId by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun play(scope: kotlinx.coroutines.CoroutineScope, channel: RadioChannel) {
        if (loadingId != null) return
        loadingId = channel.id
        error = null
        scope.launch {
            val tracks = fetchOr(emptyList()) { fetchRadioTracks(channel) }
            loadingId = null
            if (tracks.isEmpty()) {
                error = if (channel.kind == RadioKind.LOVE) "收藏还是空的，先收藏几首歌再来听"
                else "「${channel.title}」没拉到歌，点一下重试"
            } else {
                playList(tracks, 0)
                onOpenPlayer()
            }
        }
    }

    /** 继续听：直接播历史列表（或当前队列），不联网。 */
    fun playContinue(tracks: List<Track>, index: Int) {
        if (tracks.isEmpty()) return
        playList(tracks, index)
        onOpenPlayer()
    }
}

@Composable
fun rememberRadioClick(onOpenPlayer: () -> Unit): Pair<RadioClickState, kotlinx.coroutines.CoroutineScope> {
    val scope = rememberCoroutineScope()
    val state = remember(onOpenPlayer) { RadioClickState(onOpenPlayer) }
    return state to scope
}
