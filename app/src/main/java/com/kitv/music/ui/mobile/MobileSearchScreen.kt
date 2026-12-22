@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kitv.music.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitv.music.data.model.SonglistInfo
import com.kitv.music.data.model.SourceID
import com.kitv.music.data.model.Track
import com.kitv.music.source.catalog.AlbumInfo
import com.kitv.music.source.catalog.ArtistDetail
import com.kitv.music.source.catalog.ArtistInfo
import com.kitv.music.ui.appContainer
import com.kitv.music.ui.search.AllAlbumsOverlay
import com.kitv.music.ui.components.AlbumGroup
import com.kitv.music.ui.components.groupAlbums
import com.kitv.music.ui.playList
import com.kitv.music.ui.search.SearchTab
import com.kitv.music.ui.theme.AppColors
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 手机搜索：输入框 + 分类 tab + 歌曲/歌单/歌手结果；没搜时显示搜索历史和热搜词。
 * 搜索接口和电视版同一套（catalogs.searchAll / songlists.searchAll）。
 */
@Composable
fun MobileSearchScreen(
    onOpenSonglist: (SonglistInfo) -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    // 不显示平台来源：搜索不分平台筛，四个平台一起搜，源的选择全在后台自动做。
    // QQ风搜索页只有分类 tab（全部 / 单曲 / 专辑 / 歌单 / 歌手），没有平台筛选项。
    var tab by remember { mutableStateOf(SearchTab.ALL) }
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var songlists by remember { mutableStateOf<List<SonglistInfo>>(emptyList()) }
    var artists by remember { mutableStateOf<List<ArtistInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var hotColumns by remember { mutableStateOf<List<com.kitv.music.source.catalog.HotSearchColumn>>(emptyList()) }
    val history by appContainer.searchHistoryStore.items.collectAsState()

    LaunchedEffect(Unit) {
        hotColumns = runCatching { appContainer.hotSearch.fetchAll() }.getOrDefault(emptyList())
    }

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            loading = true
            searched = true
            appContainer.searchHistoryStore.record(q)
            val t = tab
            // 每个 tab 只拉自己要的那类结果，别混在一起；平台不筛，四个平台一起搜。
            val result = runCatching {
                coroutineScope {
                    val tracksJob = async {
                        if (t == SearchTab.ALL || t == SearchTab.SONGS || t == SearchTab.ALBUMS) {
                            appContainer.catalogs.searchAll(q)
                        } else emptyList()
                    }
                    val listsJob = async {
                        if (t == SearchTab.ALL || t == SearchTab.PLAYLISTS) {
                            appContainer.songlists.searchAll(q)
                        } else emptyList()
                    }
                    val artistsJob = async {
                        if (t == SearchTab.ALL || t == SearchTab.ARTISTS) {
                            appContainer.artists.searchArtists(q, null)
                        } else emptyList()
                    }
                    Triple(tracksJob.await(), listsJob.await(), artistsJob.await())
                }
            }.getOrDefault(Triple(emptyList<Track>(), emptyList<SonglistInfo>(), emptyList<ArtistInfo>()))
            tracks = result.first
            songlists = result.second
            artists = result.third
            loading = false
        }
    }

    LaunchedEffect(tab) {
        if (searched) runSearch()
    }

    val playingId = appContainer.playbackController.state.collectAsState().value.currentTrack?.id
    // 搜歌手 → 专辑：搜索结果里每首歌都带专辑名，按专辑聚合（见 AlbumGroups）。
    val albums = remember(tracks) { groupAlbums(tracks) }
    // 热搜：四个平台的热搜词合并去重，不显示平台名。
    val hotWords = remember(hotColumns) { hotColumns.flatMap { it.words }.distinct().take(20) }
    var openAlbum by remember { mutableStateOf<AlbumGroup?>(null) }
    var openAlbumInfo by remember { mutableStateOf<AlbumInfo?>(null) }
    var openArtist by remember { mutableStateOf<ArtistInfo?>(null) }
    LaunchedEffect(tracks) { openAlbum = null }
    LaunchedEffect(artists) { openArtist = null }

    Box(modifier.fillMaxSize()) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索歌曲、歌手、歌单", color = AppColors.TextMuted) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = AppColors.BrandPrimary) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Clear, contentDescription = "清空", modifier = Modifier.size(20.dp))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { runSearch() }),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        // 分类 tab（横着能滑）：全部 / 单曲 / 专辑 / 歌单 / 歌手。
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SearchTab.entries) { t ->
                PlatformChip(t.label, tab == t) { tab = t }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (loading) {
            Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.BrandPrimary)
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (!searched) {
                if (history.isNotEmpty()) {
                    item {
                        Text("最近搜索", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary, modifier = Modifier.padding(vertical = 6.dp))
                        FlowRow {
                            history.forEach { h ->
                                AssistChip(
                                    onClick = { query = h; runSearch() },
                                    label = { Text(h, fontSize = 13.sp) },
                                    modifier = Modifier.padding(end = 8.dp, bottom = 8.dp),
                                )
                            }
                        }
                    }
                }
                if (hotWords.isNotEmpty()) {
                    item {
                        Text("热搜", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary, modifier = Modifier.padding(vertical = 6.dp))
                        FlowRow {
                            hotWords.forEach { w ->
                                AssistChip(
                                    onClick = { query = w; runSearch() },
                                    label = { Text(w, fontSize = 13.sp) },
                                    modifier = Modifier.padding(end = 8.dp, bottom = 8.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                if (tracks.isEmpty() && songlists.isEmpty() && artists.isEmpty()) {
                    item {
                        Text("没搜到相关结果，换个关键词试试。", color = AppColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp))
                    }
                }
                // 「全部」单曲排最前直接显示歌名点播（Yang 2026-12-22：搜歌名整屏
                // 全是歌手、看不到单曲，根子是歌手区排在歌曲区前面且歌手列表很长）；
                // 后面再歌手/专辑/歌单分区，单曲没结果时自然只显示其它分区。
                if ((tab == SearchTab.ALL || tab == SearchTab.SONGS) && tracks.isNotEmpty()) {
                    item {
                        Text("单曲", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary, modifier = Modifier.padding(vertical = 6.dp))
                    }
                    items(tracks) { track ->
                        val idx = tracks.indexOf(track)
                        TrackRowMobile(
                            track = track,
                            isPlaying = track.id == playingId,
                            onClick = {
                                playList(tracks, idx)
                                onOpenPlayer()
                            },
                        )
                    }
                }
                if ((tab == SearchTab.ALL || tab == SearchTab.ARTISTS) && artists.isNotEmpty()) {
                    item {
                        Text("歌手", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary, modifier = Modifier.padding(vertical = 6.dp))
                    }
                    items(artists, key = { "${it.source.key}_${it.id}" }) { artist ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { openArtist = artist }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverImage(
                                artist.picURL,
                                modifier = Modifier.size(52.dp).clip(CircleShape),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(artist.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val stats = listOfNotNull(
                                    artist.songCount?.let { "${it} 首" },
                                    artist.albumCount?.let { "${it} 张专辑" },
                                ).joinToString(" · ")
                                // 不显示平台来源：没有统计数时不写平台名，留空。
                                if (stats.isNotEmpty()) {
                                    Text(stats, fontSize = 12.sp, color = AppColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = AppColors.TextMuted)
                        }
                    }
                }
                if ((tab == SearchTab.ALL || tab == SearchTab.ALBUMS) && albums.isNotEmpty()) {
                    item {
                        Text("专辑", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary, modifier = Modifier.padding(vertical = 6.dp))
                    }
                    items(albums) { album ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { openAlbum = album }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverImage(album.picURL, Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(album.name, fontSize = 15.sp, color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${album.singer} · ${album.tracks.size} 首", fontSize = 12.sp, color = AppColors.TextSecondary, maxLines = 1)
                            }
                        }
                    }
                }
                if ((tab == SearchTab.ALL || tab == SearchTab.PLAYLISTS) && songlists.isNotEmpty()) {
                    item {
                        Text("歌单", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary, modifier = Modifier.padding(vertical = 6.dp))
                    }
                    items(songlists) { info ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenSonglist(info) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverImage(info.picURL, Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(info.name, fontSize = 15.sp, color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val songlistSub = info.author.takeIf { it.isNotEmpty() }
                                if (songlistSub != null) {
                                    Text(songlistSub, fontSize = 12.sp, color = AppColors.TextSecondary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(96.dp)) }
        }
    }
    openAlbum?.let { album ->
        AlbumDetailView(
            album = album,
            playingId = playingId,
            onBack = { openAlbum = null },
            onOpenPlayer = onOpenPlayer,
        )
    }
    openArtist?.let { artist ->
        ArtistDetailView(
            artist = artist,
            playingId = playingId,
            onBack = { openArtist = null },
            onOpenPlayer = onOpenPlayer,
            onOpenAlbum = { info -> openAlbumInfo = info },
        )
    }
    openAlbumInfo?.let { info ->
        AlbumDetailView(
            info = info,
            playingId = playingId,
            onBack = { openAlbumInfo = null },
            onOpenPlayer = onOpenPlayer,
        )
    }
    }
}

/** 专辑详情：点专辑进来，列出这张专辑的歌，点歌直接播。 */
@Composable
fun AlbumDetailView(
    album: AlbumGroup,
    playingId: String?,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    AlbumDetailView(
        info = album.toAlbumInfo(),
        playingId = playingId,
        onBack = onBack,
        onOpenPlayer = onOpenPlayer,
    )
}

/** 搜索结果里的专辑转成详情接口要用的 AlbumInfo（QQ 用 albumMid，酷狗用 albumId）。 */
fun AlbumGroup.toAlbumInfo(): AlbumInfo {
    val first = tracks.firstOrNull()
    val detailKey = when (source) {
        SourceID.TX -> first?.extras?.get("albumMid") ?: first?.albumId ?: name
        else -> first?.albumId ?: name
    }
    return AlbumInfo(
        source = source,
        id = first?.albumId ?: name,
        name = name,
        singer = singer,
        picURL = picURL,
        songCount = tracks.size,
        detailKey = detailKey,
        fallbackTracks = tracks,
    )
}

/**
 * 专辑详情（按 AlbumInfo）：点开先拉完整曲目单（QQ / 酷狗走详情接口），拉到了就显示完整的，
 * 拉不到（酷我 / 网易）就显示搜索结果里聚合出来的那几首，不留空白。
 */
@Composable
fun AlbumDetailView(
    info: AlbumInfo,
    playingId: String?,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    androidx.activity.compose.BackHandler { onBack() }
    var fullTracks by remember { mutableStateOf<List<Track>?>(null) }
    LaunchedEffect(info) {
        fullTracks = runCatching { appContainer.artists.fetchAlbumDetail(info) }.getOrDefault(emptyList())
    }
    val tracks = fullTracks?.takeIf { it.isNotEmpty() } ?: info.fallbackTracks
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.BgDeep)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = AppColors.TextPrimary)
            }
            Column(Modifier.weight(1f)) {
                Text(info.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${info.singer} · ${tracks.size} 首", fontSize = 13.sp, color = AppColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (fullTracks == null) {
                    Text("正在加载完整曲目…", fontSize = 12.sp, color = AppColors.TextMuted)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (tracks.isEmpty()) {
            Text("这张专辑暂时拉不到曲目单", color = AppColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(tracks) { track ->
                    val idx = tracks.indexOf(track)
                    TrackRowMobile(
                        track = track,
                        isPlaying = track.id == playingId,
                        onClick = {
                            playList(tracks, idx)
                            onOpenPlayer()
                        },
                    )
                }
                item { Spacer(Modifier.height(96.dp)) }
            }
        }
    }
}

/**
 * 歌手页：头像 + 名字 + 统计，页签 热门 / 全部歌曲 / 专辑（Yang 2026-12-22：
 * 播放页点歌手只看到热门、没有全部歌曲）。默认停在「全部歌曲」：首屏是
 * fetchArtistDetail 给的第 0 页（热门+首屏歌去重），往下翻到底自动拉下一页
 * （fetchArtistSongsPage，每页 30 首，四源都支持翻页：酷狗 singer/song 直翻，
 * QQ/酷我/网易搜歌按歌手 id 过滤翻页），总数标歌手页显示的 songCount，
 * 已显示数实时对得上；拉完/拉不到更多时脚标明说已显示全部 N 首。
 * 「热门」是首屏前 30 首；专辑页签保留查看全部专辑浮层。
 * 底栏歌手名入口、搜索歌手、首页歌手都走这个页，进来就能看全部。
 */
@Composable
fun ArtistDetailView(
    artist: ArtistInfo,
    playingId: String?,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenAlbum: (AlbumInfo) -> Unit,
) {
    androidx.activity.compose.BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<ArtistDetail?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var showAllAlbums by remember { mutableStateOf(false) }
    // 0 热门 / 1 全部歌曲 / 2 专辑；默认全部歌曲。
    var artistTab by remember { mutableStateOf(1) }
    var songs by remember { mutableStateOf<List<Track>>(emptyList()) }
    var songsPage by remember { mutableStateOf(1) }
    var songsHasMore by remember { mutableStateOf(false) }
    var loadingSongs by remember { mutableStateOf(false) }
    LaunchedEffect(artist) {
        val d = runCatching { appContainer.artists.fetchArtistDetail(artist) }.getOrNull()
        detail = d
        songs = d?.hotSongs ?: emptyList()
        songsPage = d?.songsNextPage ?: 1
        songsHasMore = d?.songsHasMore ?: false
        loaded = true
    }
    fun loadMoreSongs() {
        if (loadingSongs || !songsHasMore) return
        loadingSongs = true
        val page = songsPage
        scope.launch {
            val r = runCatching {
                appContainer.artists.fetchArtistSongsPage(artist, page, detail?.artist?.picURL)
            }.getOrNull()
            if (r == null) {
                songsHasMore = false
            } else {
                val before = songs.size
                songs = (songs + r.items).distinctBy { it.id }
                // 一页拉回来全是已有的（搜歌翻页的源会重复）就停，别死循环拉。
                songsHasMore = if (songs.size == before) false else r.hasMore
                songsPage = page + 1
            }
            loadingSongs = false
        }
    }
    val songsListState = rememberLazyListState()
    val songsNearEnd by remember {
        derivedStateOf {
            val info = songsListState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(songsNearEnd, artistTab) {
        if (songsNearEnd && artistTab == 1) loadMoreSongs()
    }
    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.BgDeep)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = AppColors.TextPrimary)
            }
            CoverImage(
                detail?.artist?.picURL ?: artist.picURL,
                modifier = Modifier.size(64.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(artist.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val stats = listOfNotNull(
                    (detail?.artist?.songCount ?: artist.songCount)?.let { "${it} 首" },
                    (detail?.artist?.albumCount ?: artist.albumCount)?.let { "${it} 张专辑" },
                ).joinToString(" · ")
                if (stats.isNotEmpty()) {
                    Text(stats, fontSize = 13.sp, color = AppColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("热门", "全部歌曲", "专辑").forEachIndexed { idx, label ->
                PlatformChip(label, artistTab == idx) { artistTab = idx }
            }
        }
        Spacer(Modifier.height(6.dp))
        when {
            !loaded -> {
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.BrandPrimary)
                }
            }
            detail == null -> {
                Text("歌手信息拉不到，换个平台试试", color = AppColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp))
            }
            else -> {
                val d = detail!!
                when (artistTab) {
                    2 -> {
                        if (d.albums.isEmpty()) {
                            Text("这个歌手暂时没有专辑", color = AppColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp))
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                item {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                                        Text("专辑 (${d.artist.albumCount ?: d.albums.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
                                        Spacer(Modifier.weight(1f))
                                        Text(
                                            "查看全部 >",
                                            fontSize = 13.sp,
                                            color = AppColors.BrandPrimary,
                                            modifier = Modifier.clickable { showAllAlbums = true },
                                        )
                                    }
                                }
                                items(d.albums, key = { "${it.source.key}_${it.id}" }) { album ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenAlbum(album) }.padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CoverImage(album.picURL, Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(album.name, fontSize = 15.sp, color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${album.singer} · ${album.songCount?.let { "$it 首" } ?: ""}", fontSize = 12.sp, color = AppColors.TextSecondary, maxLines = 1)
                                        }
                                        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = AppColors.TextMuted)
                                    }
                                }
                                item { Spacer(Modifier.height(96.dp)) }
                            }
                        }
                    }
                    else -> {
                        val shown = if (artistTab == 0) songs.take(30) else songs
                        if (shown.isEmpty()) {
                            Text("这个歌手暂时没有可播的歌曲", color = AppColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp))
                        } else {
                            LazyColumn(state = songsListState, modifier = Modifier.fillMaxSize()) {
                                item {
                                    val total = d.artist.songCount ?: artist.songCount
                                    Text(
                                        if (artistTab == 0) "热门歌曲 (${shown.size})"
                                        else "全部歌曲 (${total ?: shown.size}) · 已显示 ${shown.size} 首",
                                        fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                        color = AppColors.TextPrimary,
                                        modifier = Modifier.padding(vertical = 6.dp),
                                    )
                                }
                                items(shown) { track ->
                                    val idx = shown.indexOf(track)
                                    TrackRowMobile(
                                        track = track,
                                        isPlaying = track.id == playingId,
                                        onClick = {
                                            playList(shown, idx)
                                            onOpenPlayer()
                                        },
                                    )
                                }
                                if (artistTab == 1) {
                                    item {
                                        Box(
                                            Modifier.fillMaxWidth().padding(vertical = 14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            when {
                                                loadingSongs -> Text("正在加载更多…", color = AppColors.TextMuted, fontSize = 13.sp)
                                                songsHasMore -> Text(
                                                    "加载更多",
                                                    color = AppColors.BrandPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.clickable { loadMoreSongs() }.padding(8.dp),
                                                )
                                                else -> Text("已显示全部 ${shown.size} 首", color = AppColors.TextMuted, fontSize = 13.sp)
                                            }
                                        }
                                    }
                                }
                                item { Spacer(Modifier.height(96.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
    // “查看全部专辑”浮层：点专辑走手机自己的专辑详情页（onOpenAlbum），关掉回这里。
    if (showAllAlbums) {
        val d = detail
        if (d != null) {
            AllAlbumsOverlay(
                artist = artist,
                initialAlbums = d.albums,
                initialNextPage = d.albumsNextPage,
                initialHasMore = d.albumsHasMore,
                allSongs = songs,
                totalCount = d.artist.albumCount,
                onBack = { showAllAlbums = false },
                onOpenPlayer = onOpenPlayer,
                onOpenAlbum = onOpenAlbum,
            )
        }
    }
    }
}

@Composable
private fun PlatformChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 13.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AppColors.BrandPrimary,
            selectedLabelColor = AppColors.OnAccent,
        ),
    )
}
