package com.kitv.music.data.store

import android.content.Context
import com.kitv.music.data.model.Quality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File

/** Lyric font-size preset for the full-screen player. [activeSp]/[inactiveSp]/[translationSp]
 *  are the rendered sizes for the current line / other lines / translation line. STANDARD matches
 *  the original hard-coded 22/15/12. */
@Serializable
enum class LyricSize(val label: String, val activeSp: Int, val inactiveSp: Int, val translationSp: Int) {
    STANDARD("标准", 22, 15, 12),
    LARGE("大", 30, 19, 15),
    MAX("最大", 40, 24, 18),
}

/** Color theme for the player's spinning vinyl disc. GREEN is the original look and the default;
 *  BLACK (a real record) was requested in #8. Palettes live in PlayerScreen. */
@Serializable
enum class VinylColor(val label: String) {
    GREEN("翠绿"),
    BLACK("经典黑"),
    RED("酒红"),
    BLUE("深蓝"),
    GOLD("琥珀金"),
}

/** 手机版外观主题（Yang 2026-12-21 夜视、2026-12-22 深蓝青）。
 *  QQ_LIGHT 是原来的 QQ 绿浅色；AMBER_NIGHT 整套深棕底+米白字+柔和琥珀金；
 *  DEEP_BLUE 整套深蓝底 #0F1B2D+青蓝 #25D1DA。电视版用下面 TvThemeStyle。 */
@Serializable
enum class MobileThemeStyle(val label: String) {
    QQ_LIGHT("QQ绿浅色"),
    AMBER_NIGHT("琥珀金夜视"),
    DEEP_BLUE("深蓝青"),
}

/** 电视版外观主题（Yang 2026-12-22：电视手机都要深蓝青）。
 *  AMBER 是原来的琥珀金整套；DEEP_BLUE 深蓝底+青蓝点缀，咖啡屋底图保留只换强调色。 */
@Serializable
enum class TvThemeStyle(val label: String) {
    AMBER("琥珀金"),
    DEEP_BLUE("深蓝青"),
}

/** 缓存自动清理间隔（Yang 2026-12-08 记下、2026-12-09 一起修）。默认一个月。 */
@Serializable
enum class CacheAutoClearInterval(val label: String, val days: Int) {
    WEEK("一周", 7),
    HALF_MONTH("15天", 15),
    MONTH("一个月", 30),
}

@Serializable
data class Settings(
    val preferredQuality: Quality = Quality.FLAC24,
    val fallbackEnabled: Boolean = true,
    /** Audio offload (DSP direct path / HDMI passthrough). Bit-perfect Hi-Res on good HALs,
     *  but some vendor HALs (小米/鸿蒙/坚果 etc.) crash natively in the offload path — the
     *  settings toggle lets affected users turn it off. Default OFF: a native crash in the
     *  offload path kills the whole process with no callback, so the safe default is the
     *  normal PCM path (offload can still be switched on in settings). Only affects fresh
     *  installs — existing users keep whatever value they already stored. */
    val audioOffloadEnabled: Boolean = false,
    /** 强制软件解码（音频）。部分电视、盒子的硬件解码器会闪退或没声音，开启后只用系统软件解码器，
     *  同时关闭硬件直通。默认关闭。 */
    val forceSoftwareDecoding: Boolean = false,
    /** 内置音量增益（第四十轮，1.0.10）：+3dB（×1.4125），带防破音软限幅。默认开；
     *  关了就是纯直通、不加增益。硬件直通开着时增益被绕过、不生效。 */
    val gainEnabled: Boolean = true,
    /** 车载歌词（Yang 2026-12-22）：默认开。开时当前歌词行写进媒体元数据专辑字段，
     *  奔驰等蓝牙车机第三行一句句显示歌词；关时恢复专辑名。旧 settings.json
     *  没这个字段时 kotlinx 用默认值 true，没存过设置的用户默认开。 */
    val carLyricsEnabled: Boolean = true,
    val showLyricTranslation: Boolean = true,
    val lyricSize: LyricSize = LyricSize.LARGE,
    val vinylColor: VinylColor = VinylColor.GREEN,
    /** Player screen: hide progress bar + transport after a few idle seconds; any D-pad / OK key
     *  brings them back. On by default (1.0.15, Yang 2026-11-30). */
    val autoHidePlayerControls: Boolean = true,
    /** 1.0.16 迁移标记：1.0.15 把 autoHidePlayerControls / lyricSize 的默认值改了
     *  （关→开、标准→大），但已装用户 settings.json 里还存着旧默认值，升上来还是
     *  旧值、看着像没改。loadAll() 里第一次加载时把这两项从旧默认值迁到新默认值，
     *  只跑一次；跑完置 true 存盘，之后用户自己再改就不再动了。 */
    val defaultsMigrated1016: Boolean = false,
    /** 显示调试信息: app-wide switch for diagnostic UI (off by default). Currently: the player's
     *  status line (正在获取播放地址 / 播放失败已跳过 / 已换音源 …). Gate future debug UI on it too. */
    val showDebugInfo: Boolean = false,
    /** 缓存多久自动清一次。到了时间打开 App 就自动清一次。 */
    val cacheAutoClearInterval: CacheAutoClearInterval = CacheAutoClearInterval.MONTH,
    /** 上次清理缓存的时间（epoch 毫秒）。0 = 还没记过，第一次只记时间不清缓存。 */
    val lastCacheClearTime: Long = 0L,
    /** Absolute path of the chosen download root (a writable storage volume). null ⇒ default
     *  app-scoped Music dir on primary storage. See DownloadStore.availableRoots(). */
    val customDownloadDir: String? = null,
    /** A user-picked SAF folder (content tree Uri) to download into. When non-null it takes
     *  precedence over [customDownloadDir] — files are exported into this folder so they live in
     *  a browsable location (e.g. a USB drive folder). null ⇒ use the File-based volume root. */
    val customDownloadTreeUri: String? = null,
    /** Max simultaneous download transfers (batch or otherwise). Clamped to 1..8 on apply. */
    val maxConcurrentDownloads: Int = 3,
    /** Batch "下载全部": when a track is already downloaded but at a different quality than the
     *  chosen target, re-download it to match (true) vs. always skip already-downloaded (false). */
    val redownloadOnQualityChange: Boolean = true,
    /** Sources that feed the discover (home) page. Spec docs/discover-page-spec-android-tv.md §2:
     *  fixed 4 in order kw → wy → kg → tx, default all enabled. */
    /** 手机版外观主题，设置里切换、记住重启不丢。默认 QQ 绿浅色（原来的样子）。 */
    val mobileTheme: MobileThemeStyle = MobileThemeStyle.QQ_LIGHT,
    /** 电视版外观主题，设置里切换、记住重启不丢。默认琥珀金（原来的样子）。 */
    val tvTheme: TvThemeStyle = TvThemeStyle.AMBER,
    val homeSources: Set<com.kitv.music.data.model.SourceID> = setOf(
        com.kitv.music.data.model.SourceID.KW,
        com.kitv.music.data.model.SourceID.WY,
        com.kitv.music.data.model.SourceID.KG,
        com.kitv.music.data.model.SourceID.TX,
    ),
)

/** App preferences persisted as JSON. */
class SettingsStore(context: Context) {
    private val store = JsonStore(
        File(context.filesDir, "settings.json"),
        Settings.serializer(),
        Settings(),
    )

    // 首帧就必须是存的主题（Yang 2026-12-22 主题闪烁：首页先琥珀金再跳深蓝青）。
    // 根子：这里原来先给默认值 Settings()（电视琥珀金/手机 QQ绿），loadAll 异步
    // 读盘回来才换成存的值；MainActivity 虽然同步瞄了 settings.json 定首帧
    // palette，但 setContent 里 LaunchedEffect(settings) 拿到的第一份还是默认
    // 值，立刻把 palette 顶回琥珀金，loadAll 完成才跳回深蓝青——就是那一闪。
    // 修法：构造时同步读盘（settings.json 很小，JsonStore.load 本来就是同步的），
    // StateFlow 第一份就是存的设置，首帧、系统栏、LaunchedEffect 全是同一套色。
    // loadAll 照常跑（默认值迁移），主题字段不变、不会再跳。
    private val _settings = MutableStateFlow(store.load())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    suspend fun loadAll() {
        val loaded = withContext(Dispatchers.IO) { store.load() }
        var current = loaded
        if (!current.defaultsMigrated1016) {
            // 1.0.16：只把“还存着旧默认值”的两项迁到新默认值（关→开、标准→大）；
            // 用户自己改过的值（比如歌词已是最大、自动隐藏已经是开）原样不动。
            // 只跑一次，跑完置标记存盘——之后用户再把自动隐藏关掉也不会被翻回来。
            current = current.copy(
                autoHidePlayerControls = if (!current.autoHidePlayerControls) true else current.autoHidePlayerControls,
                lyricSize = if (current.lyricSize == LyricSize.STANDARD) LyricSize.LARGE else current.lyricSize,
                defaultsMigrated1016 = true,
            )
        }
        if (current != loaded) {
            withContext(Dispatchers.IO) { store.save(current) }
        }
        _settings.value = current
    }

    suspend fun update(transform: (Settings) -> Settings) {
        _settings.value = transform(_settings.value)
        withContext(Dispatchers.IO) { store.save(_settings.value) }
    }
}
