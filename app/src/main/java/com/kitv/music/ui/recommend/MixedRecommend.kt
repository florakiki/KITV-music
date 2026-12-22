package com.kitv.music.ui.recommend

import com.kitv.music.data.model.BoardInfo
import com.kitv.music.data.model.SourceID
import com.kitv.music.source.catalog.Boards
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * 推荐页混排海报行（Yang 2026-12-20 定版，照 QQ音乐推荐页）：
 * 原来「每日30首」「猜你喜欢」各占一整行歌曲卡，看着全是同一种卡；
 * 现在合并成一排横滑海报，每张类型不同，点海报进对应页面。
 *
 * 这里只放两端共用的「种类定义」：榜单类卡片对应各源哪个榜、封面怎么实时拉。
 * 卡片本身的画法手机 / 电视各一份（触屏 vs 遥控焦点），数据都来自现有接口：
 * 猜你喜欢 / 每日30首是已拉到的曲目，榜单类点进去现拉曲目、封面进页面时
 * 拉各源榜单列表的当前封面，热门歌单 / 歌手 / 专辑用当前推荐数据。
 * 某个种类在已勾选音源里没有对应数据就不出这张卡，不拿重复卡填数。
 */
enum class MixedKind {
    GUESS, DAILY30, NEW, PLAYLIST, RISING, SINGERS, HOT, ALBUM,
    NETWORK, CHINESE, WESTERN, GUOFENG, FILM, RAP, DJ, KOREAN, JAPANESE, CLASSIC,
}

/** 榜单类海报：标题 / 副标题写死的是「种类名」，内容和封面都是源上实时数据。 */
data class MixedBoard(
    val kind: MixedKind,
    val title: String,
    val subtitle: String,
    /** 各源对应的榜单 id；没有的源就不在这个 map 里。 */
    val bangids: Map<SourceID, String>,
    /** 封面拉不到时的渐变底色（ARGB），每张不同。 */
    val colorStart: Long,
    val colorEnd: Long,
)

/** 榜单类海报清单，顺序即混排顺序里榜单卡的相对顺序（与非榜单卡交错排在各端）。 */
val mixedBoards: List<MixedBoard> = listOf(
    MixedBoard(
        MixedKind.NEW, "新歌推荐", "最新上架",
        mapOf(SourceID.TX to "27", SourceID.WY to "3779629", SourceID.KW to "17"),
        0xFF4A5D7E, 0xFF3E4A6B,
    ),
    MixedBoard(
        MixedKind.RISING, "飙升榜", "上升最快",
        mapOf(SourceID.TX to "62", SourceID.WY to "19723756", SourceID.KW to "93", SourceID.KG to "6666"),
        0xFFB05A4A, 0xFFC47A52,
    ),
    MixedBoard(
        MixedKind.HOT, "热歌榜", "大家都在听",
        mapOf(SourceID.TX to "26", SourceID.WY to "3778678", SourceID.KW to "16", SourceID.KG to "8888"),
        0xFF5E4A7A, 0xFF43355C,
    ),
    MixedBoard(
        MixedKind.NETWORK, "网络热歌", "短视频神曲",
        mapOf(SourceID.TX to "28", SourceID.KG to "52144", SourceID.KW to "158"),
        0xFF3E6B7A, 0xFF2F5563,
    ),
    MixedBoard(
        MixedKind.CHINESE, "华语榜", "华语流行",
        mapOf(SourceID.TX to "5", SourceID.KG to "31308", SourceID.KW to "104"),
        0xFFB07A3A, 0xFFC9A24A,
    ),
    MixedBoard(
        MixedKind.WESTERN, "欧美榜", "欧美金曲",
        mapOf(SourceID.TX to "3", SourceID.KG to "33166", SourceID.KW to "22"),
        0xFF232526, 0xFF414345,
    ),
    MixedBoard(
        MixedKind.GUOFENG, "国风热歌", "国风古韵",
        mapOf(SourceID.TX to "65", SourceID.KG to "33161", SourceID.KW to "278"),
        0xFF33524A, 0xFF4A6B52,
    ),
    MixedBoard(
        MixedKind.FILM, "影视金曲", "影视原声",
        mapOf(SourceID.TX to "29", SourceID.KG to "33163", SourceID.KW to "64"),
        0xFF603813, 0xFFB29F94,
    ),
    MixedBoard(
        MixedKind.RAP, "说唱榜", "说唱先锋",
        mapOf(SourceID.TX to "58", SourceID.KG to "44412"),
        0xFF0F2027, 0xFF2C5364,
    ),
    MixedBoard(
        MixedKind.DJ, "DJ热歌", "电音舞曲",
        mapOf(SourceID.TX to "63", SourceID.KG to "33160", SourceID.KW to "242"),
        0xFF8A4A5E, 0xFF4A4A7A,
    ),
    MixedBoard(
        MixedKind.KOREAN, "韩语榜", "K-POP",
        mapOf(SourceID.TX to "16", SourceID.KG to "31311", SourceID.KW to "184"),
        0xFFA87A7E, 0xFF8A6B74,
    ),
    MixedBoard(
        MixedKind.JAPANESE, "日语榜", "J-POP",
        mapOf(SourceID.TX to "17", SourceID.KG to "31312", SourceID.KW to "183"),
        0xFF5E7A8A, 0xFF4A6478,
    ),
    MixedBoard(
        MixedKind.CLASSIC, "经典怀旧", "老歌金曲",
        mapOf(SourceID.KW to "26"),
        0xFF8E6E53, 0xFFC9A227,
    ),
)

/** 非榜单卡的渐变底色（封面拉不到时用），与榜单卡同理每张不同。 */
fun mixedKindColors(kind: MixedKind): Pair<Long, Long> = when (kind) {
    MixedKind.GUESS -> 0xFF8A5E2AL to 0xFF6B4520L
    MixedKind.DAILY30 -> 0xFFB06A3AL to 0xFF8A4A2AL
    MixedKind.PLAYLIST -> 0xFF3E6B5EL to 0xFF2F5247L
    MixedKind.SINGERS -> 0xFF5E4A6BL to 0xFF47536BL
    MixedKind.ALBUM -> 0xFF7A4A6BL to 0xFF5C3552L
    else -> mixedBoards.firstOrNull { it.kind == kind }
        ?.let { it.colorStart to it.colorEnd }
        ?: (0xFF8A5E2AL to 0xFF6B4520L)
}

/**
 * 给一张榜单海报挑实际走的源：只在已勾选音源里挑，优先 QQ（榜单接口最稳），
 * 其次网易 / 酷我 / 酷狗。勾选的源里没有这个榜就返回 null，这张卡不出。
 */
fun pickMixedBoard(board: MixedBoard, homeSources: Set<SourceID>): BoardInfo? {
    for (src in listOf(SourceID.TX, SourceID.WY, SourceID.KW, SourceID.KG)) {
        if (src !in homeSources) continue
        val bangid = board.bangids[src] ?: continue
        return BoardInfo("${src.key}__$bangid", src, bangid, board.title)
    }
    return null
}

/**
 * 实时拉榜单海报封面：进推荐页时把已勾选各源的榜单列表并行拉一遍，
 * 取每个榜当前封面（key = "源key_榜id"）。拉不到的源不报错，
 * 卡片退回渐变底 + 标题，不空白；调用方保留上次的 map 做兜底。
 */
suspend fun fetchMixedBoardCovers(
    boards: Boards,
    homeSources: Set<SourceID>,
): Map<String, String> = coroutineScope {
    val srcs = SourceID.homePageOrder.filter { it in homeSources }
    val perSource = srcs.map { src ->
        async {
            val list = runCatching { boards.serviceFor(src)?.fetchBoards() }
                .getOrNull().orEmpty()
            list.mapNotNull { b ->
                b.picURL?.takeIf { it.isNotBlank() }?.let { "${src.key}_${b.bangid}" to it }
            }
        }
    }.awaitAll()
    perSource.flatten().toMap()
}
