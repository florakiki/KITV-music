package com.kitv.music.ui.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kitv.music.data.model.Track
import com.kitv.music.ui.appContainer
import com.kitv.music.ui.components.groupAlbums
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * 海报/封面兜底（Yang 2026-12-22：播放页没显示海报）。
 * 根子：酷我源歌曲 picURL 恒为空（搜索/歌单/歌手页三处建 Track 都写 null），
 * 这类歌进夜视播放页底图只能退深棕渐变，列表行也全是音符占位。
 * 兜底链：歌曲自带封面 → 按「歌手+专辑名」跨源搜专辑封面（同专辑同歌手才认）
 * → 按「歌手+歌名」搜同名歌封面 → 歌手图 → 真找不到才退占位/渐变。
 * 结果按「歌手|专辑」缓存，同一张专辑的歌共用一次搜索；找不到的记 10 分钟
 * 负缓存防反复搜；并发限 3，列表一屏占位行不会把接口打爆。
 */
object PosterResolver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = ConcurrentHashMap<String, String>()
    private val negativeUntil = ConcurrentHashMap<String, Long>()
    private val inFlight = ConcurrentHashMap<String, Deferred<String?>>()
    private val gate = Semaphore(3)

    suspend fun resolve(track: Track): String? {
        track.picURL?.takeIf { it.isNotBlank() }?.let { return upscale(it) }
        val singer = primarySinger(track.singer)
        if (singer.isEmpty()) return null
        val album = validAlbum(track.albumName)
        val key = if (album != null) "$singer|$album" else "$singer|${track.name}"
        cache[key]?.let { return it }
        val neg = negativeUntil[key]
        if (neg != null && System.currentTimeMillis() < neg) return null
        val deferred = inFlight.getOrPut(key) {
            scope.async {
                gate.withPermit {
                    runCatching { doResolve(track, singer, album) }.getOrNull()
                }
            }
        }
        val url = try {
            deferred.await()
        } finally {
            inFlight.remove(key, deferred)
        }
        if (url != null) cache[key] = url
        else negativeUntil[key] = System.currentTimeMillis() + 10 * 60 * 1000L
        return url
    }

    private suspend fun doResolve(track: Track, singer: String, album: String?): String? {
        // 1) 专辑封面：跨源搜「歌手 专辑名」，只认专辑名对上且歌手对得上的。
        if (album != null) {
            val results = runCatching {
                appContainer.catalogs.searchAll("$singer $album")
            }.getOrDefault(emptyList())
            groupAlbums(results)
                .filter { it.name.trim().equals(album, ignoreCase = true) && singerMatches(it.singer, singer) }
                .firstNotNullOfOrNull { it.picURL?.takeIf { u -> u.isNotBlank() } }
                ?.let { return upscale(it) }
            results
                .filter {
                    it.albumName?.trim().equals(album, ignoreCase = true) &&
                        singerMatches(it.singer, singer)
                }
                .firstNotNullOfOrNull { it.picURL?.takeIf { u -> u.isNotBlank() } }
                ?.let { return upscale(it) }
        }
        // 2) 同名歌封面：搜「歌手 歌名」，歌名歌手都对上才认（优先专辑也对上的）。
        val bySong = runCatching {
            appContainer.catalogs.searchAll("$singer ${track.name}")
        }.getOrDefault(emptyList())
            .filter {
                it.name.trim().equals(track.name.trim(), ignoreCase = true) &&
                    singerMatches(it.singer, singer) &&
                    !it.picURL.isNullOrBlank()
            }
            .sortedByDescending {
                album != null && it.albumName?.trim().equals(album, ignoreCase = true)
            }
        bySong.firstOrNull()?.picURL?.let { return upscale(it) }
        // 3) 歌手图：名字完全对上才认。
        val artistPic = runCatching {
            appContainer.artists.searchArtists(singer, null)
        }.getOrDefault(emptyList())
            .filter { it.name.trim().equals(singer, ignoreCase = true) }
            .firstNotNullOfOrNull { it.picURL?.takeIf { u -> u.isNotBlank() } }
        return artistPic?.let { upscale(it) }
    }

    private fun singerMatches(candidate: String, singer: String): Boolean {
        val c = primarySinger(candidate)
        return c.equals(singer, ignoreCase = true) ||
            candidate.contains(singer, ignoreCase = true) ||
            singer.contains(c, ignoreCase = true)
    }

    private fun primarySinger(raw: String): String {
        val name = raw.split(
            Regex("""\s*/\s*|、|，|,|\s+feat\.?\s+|\s+ft\.?\s+""", RegexOption.IGNORE_CASE),
        ).firstOrNull()?.trim().orEmpty()
        return if (name == "未知歌手" || name == "未知") "" else name
    }

    private fun validAlbum(raw: String?): String? {
        val name = raw?.trim().orEmpty()
        return name.takeIf { it.isNotEmpty() && it != "未知专辑" && it != "未知" }
    }

    /**
     * 已知图床把小图换大图，播放页海报不糊；认不出的原样用。
     * 2026-12-22 在 M 上实测各家 800 都能打开且真是 800×800：
     * QQ T002R800x800、网易 param=800y800、酷狗 imge/singerimg 路径里
     * /240/ 换 /800/、酷我 kwcdn albumcover /500/（/700/）换 /800/。
     */
    fun upscale(url: String): String = when {
        url.contains("y.gtimg.cn") ->
            url.replace(Regex("T002R\\d+x\\d+"), "T002R800x800")
        url.contains("music.126.net") ->
            if (url.contains("param=")) url.replace(Regex("param=[^&]*"), "param=800y800")
            else url + if (url.contains("?")) "&param=800y800" else "?param=800y800"
        url.contains("kugou.com") && url.contains("/240/") ->
            url.replace("/240/", "/800/")
        url.contains("kwcdn.kuwo.cn") && url.contains("/albumcover/") ->
            url.replace(Regex("/albumcover/\\d+/"), "/albumcover/800/")
        else -> url
    }
}

/**
 * 当前歌曲的海报地址：自带封面直接用，没有就异步兜底找（见 [PosterResolver]）。
 * 切歌按 id 重新解析；找到前返回 null，调用方显示占位/渐变，找到后自动换上。
 */
@Composable
fun rememberPosterUrl(track: Track?, large: Boolean = false): String? {
    var url by remember(track?.id, track?.picURL, large) {
        // 自带封面也要走 upscale（以前直接用原图，QQ 300/酷狗 240 进海报会糊）。
        mutableStateOf(
            track?.picURL?.takeIf { it.isNotBlank() }
                ?.let { if (large) PosterResolver.upscale(it) else it },
        )
    }
    LaunchedEffect(track?.id, track?.picURL) {
        val current = track ?: return@LaunchedEffect
        if (current.picURL.isNullOrBlank()) {
            url = PosterResolver.resolve(current)
        }
    }
    return url
}
