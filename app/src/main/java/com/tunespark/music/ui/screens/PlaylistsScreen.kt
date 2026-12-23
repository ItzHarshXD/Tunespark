package com.tunespark.music.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.widget.Toast
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.stylusHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.*
import com.metrolist.innertube.models.response.*
import com.metrolist.innertube.pages.ArtistSection
import com.tunespark.music.AppScreen
import com.tunespark.music.DownloadManager
import com.tunespark.music.LibraryCache
import com.tunespark.music.LocalPlaylistManager
import com.tunespark.music.NetworkStatus
import com.tunespark.music.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.ktor.client.call.body

data class LibraryGridItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String? = null,
    val isLiked: Boolean = false,
    val rawItem: YTItem? = null,
    val authorName: String? = null,
    val authorAvatarUrl: String? = null,
    val isArtist: Boolean = false,
    // True for on-device playlists created in the app (never synced to YouTube Music).
    val isLocal: Boolean = false
)

enum class PlaylistsViewMode {
    LIBRARY_GRID,
    PLAYLIST_DETAIL,
    AUTHOR_DETAIL,
    ARTIST_DETAIL,
    ARTIST_ALL_SONGS
}

private fun String.toHighResArtistThumbnail(): String {
    return when {
        contains("googleusercontent.com") || contains("ggpht.com") -> {
            val wHRegex = "=[ws]\\d+(-h\\d+)?.*".toRegex()
            if (contains(wHRegex)) {
                replace(wHRegex, "=w1024-h1024")
            } else {
                val sRegex = "=s\\d+.*".toRegex()
                if (contains(sRegex)) {
                    replace(sRegex, "=w1024-h1024")
                } else {
                    "${this}=w1024-h1024"
                }
            }
        }
        contains("ytimg.com") -> {
            replace("/default.jpg", "/maxresdefault.jpg")
                .replace("/mqdefault.jpg", "/maxresdefault.jpg")
                .replace("/hqdefault.jpg", "/maxresdefault.jpg")
        }
        else -> this
    }
}

/** Converts a local on-device playlist into the grid model used by the author page. */
private fun LocalPlaylistManager.LocalPlaylist.toGridItem(
    accountInfo: AccountInfo?,
): LibraryGridItem = LibraryGridItem(
    id = id,
    title = name,
    subtitle = songCountText,
    thumbnailUrl = thumbnail,
    rawItem = null,
    authorName = accountInfo?.name?.takeIf { it.isNotBlank() } ?: "You",
    authorAvatarUrl = accountInfo?.thumbnailUrl,
    isArtist = false,
    isLocal = true
)

/**
 * Fetches the signed-in user's YouTube Music playlists from the library.
 * Extracted from the Library grid loader so the author/"Profile" page can reuse
 * exactly the same parsing and avatar fallbacks.
 */
private suspend fun fetchLibraryPlaylists(
    context: Context,
    accountInfo: AccountInfo?,
): List<LibraryGridItem> {
    val list = mutableListOf<LibraryGridItem>()
    try {
        val playlistsResult = YouTube.library("FEmusic_liked_playlists")
        if (playlistsResult.isSuccess) {
            playlistsResult.getOrNull()?.items?.forEach { ytItem ->
                if (ytItem is PlaylistItem) {
                    val titleLower = ytItem.title.lowercase()
                    if (titleLower != "liked music" && titleLower != "episodes for later") {
                        val isOwned = ytItem.isEditable ||
                            (accountInfo?.name != null && ytItem.author?.name == accountInfo.name)
                        list.add(
                            LibraryGridItem(
                                id = ytItem.id,
                                title = ytItem.title,
                                subtitle = ytItem.songCountText ?: "Songs",
                                thumbnailUrl = ytItem.thumbnail,
                                rawItem = ytItem,
                                authorName = if (isOwned) {
                                    accountInfo?.name ?: ytItem.author?.name
                                } else {
                                    ytItem.author?.name
                                },
                                authorAvatarUrl = if (isOwned) {
                                    accountInfo?.thumbnailUrl ?: ytItem.authorAvatarUrl
                                } else {
                                    ytItem.authorAvatarUrl
                                },
                                isArtist = false
                            )
                        )
                    }
                }
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return list
}

/**
 * Fetches the signed-in user's subscribed / library artists. Shared by the
 * Library grid and the author/"Profile" page.
 */
private suspend fun fetchSubscribedArtists(): List<LibraryGridItem> {
    val list = mutableListOf<LibraryGridItem>()
    val seenArtistIds = mutableSetOf<String>()

    fun addArtist(id: String, title: String, thumb: String?, raw: ArtistItem?) {
        if (id.isNotBlank() && title.isNotBlank() && seenArtistIds.add(id)) {
            val highResThumb = thumb?.toHighResArtistThumbnail()
            list.add(
                LibraryGridItem(
                    id = id,
                    title = title,
                    subtitle = "Artist",
                    thumbnailUrl = highResThumb,
                    rawItem = raw ?: ArtistItem(
                        id = id,
                        title = title,
                        thumbnail = highResThumb,
                        shuffleEndpoint = null,
                        radioEndpoint = null
                    ),
                    isArtist = true
                )
            )
        }
    }

    // 1. Try YouTube.library("FEmusic_library_detail_artists")
    try {
        val artistsResult = YouTube.library("FEmusic_library_detail_artists")
        if (artistsResult.isSuccess) {
            artistsResult.getOrNull()?.items?.forEach { ytItem ->
                if (ytItem is ArtistItem) {
                    addArtist(ytItem.id, ytItem.title, ytItem.thumbnail, ytItem)
                }
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }

    // 2. Parse directly via InnerTube.browse to catch all renderers
    try {
        val innerTube = com.metrolist.innertube.InnerTube().apply {
            cookie = com.metrolist.innertube.YouTube.cookie
        }
        val response = innerTube.browse(
            client = com.metrolist.innertube.models.YouTubeClient.WEB_REMIX,
            browseId = "FEmusic_library_detail_artists",
            setLogin = true
        ).body<com.metrolist.innertube.models.response.BrowseResponse>()

        val sectionContents = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents
            ?: response.contents?.sectionListRenderer?.contents
            ?: response.contents?.twoColumnBrowseResultsRenderer?.secondaryContents?.sectionListRenderer?.contents
            ?: response.continuationContents?.sectionListContinuation?.contents

        sectionContents?.forEach { content ->
            content.gridRenderer?.items?.forEach { gridItem ->
                val renderer = gridItem.musicTwoRowItemRenderer
                if (renderer != null) {
                    val isArtist = renderer.isArtist || renderer.isUserChannel ||
                        renderer.navigationEndpoint.browseEndpoint?.browseEndpointContextSupportedConfigs?.browseEndpointContextMusicConfig?.pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
                        renderer.navigationEndpoint.browseEndpoint?.browseEndpointContextSupportedConfigs?.browseEndpointContextMusicConfig?.pageType == "MUSIC_PAGE_TYPE_LIBRARY_ARTIST" ||
                        renderer.navigationEndpoint.browseEndpoint?.browseEndpointContextSupportedConfigs?.browseEndpointContextMusicConfig?.pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL"

                    if (isArtist) {
                        val bId = renderer.navigationEndpoint.browseEndpoint?.browseId
                        val title = renderer.title.runs?.lastOrNull()?.text ?: renderer.title.runs?.firstOrNull()?.text ?: ""
                        val thumb = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl()
                        if (bId != null && title.isNotEmpty()) {
                            addArtist(bId, title, thumb, null)
                        }
                    }
                }
            }

            content.musicShelfRenderer?.contents?.forEach { shelfContent ->
                val renderer = shelfContent.musicResponsiveListItemRenderer
                if (renderer != null) {
                    val pageType = renderer.navigationEndpoint?.browseEndpoint?.browseEndpointContextSupportedConfigs?.browseEndpointContextMusicConfig?.pageType
                        ?: renderer.flexColumns.firstOrNull()?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.firstOrNull()
                            ?.navigationEndpoint?.browseEndpoint?.browseEndpointContextSupportedConfigs?.browseEndpointContextMusicConfig?.pageType

                    val isArtist = renderer.isArtist || renderer.isUserChannel ||
                        pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == "MUSIC_PAGE_TYPE_LIBRARY_ARTIST" || pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL"

                    val bId = renderer.navigationEndpoint?.browseEndpoint?.browseId
                        ?: renderer.flexColumns.firstOrNull()?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.firstOrNull()?.navigationEndpoint?.browseEndpoint?.browseId

                    if (isArtist && bId != null) {
                        val title = renderer.flexColumns.firstOrNull()?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.firstOrNull()?.text ?: ""
                        val thumb = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
                        if (title.isNotEmpty()) {
                            addArtist(bId, title, thumb, null)
                        }
                    }
                }
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }

    // 3. Fallback: if still empty, try "FEmusic_library_corpus_artists"
    if (list.isEmpty()) {
        try {
            val corpusResult = YouTube.library("FEmusic_library_corpus_artists")
            if (corpusResult.isSuccess) {
                corpusResult.getOrNull()?.items?.forEach { ytItem ->
                    if (ytItem is ArtistItem) {
                        addArtist(ytItem.id, ytItem.title, ytItem.thumbnail, ytItem)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    return list
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistsScreen(
    initialPlaylistId: String? = null,
    initialPlaylistName: String? = null,
    initialPlaylistThumbnail: String? = null,
    initialPlaylistSongCountText: String? = null,
    initialPlaylistIsLiked: Boolean = false,
    initialPlaylistRawItem: YTItem? = null,
    initialPlaylistAuthorName: String? = null,
    initialPlaylistAuthorAvatarUrl: String? = null,
    initialPlaylistSongs: List<SongItem> = emptyList(),
    initialArtistId: String? = null,
    initialArtistName: String? = null,
    initialArtistThumbnail: String? = null,
    initialArtistNavRequest: Int = 0,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onAddPlaylistToQueue: (String, List<SongItem>) -> Unit = { _, _ -> },
    onPlaySong: ((SongItem) -> Unit)? = null,
    onSongLongPress: (SongItem) -> Unit = {},
    // Invoked instead of onSongLongPress for songs inside a playlist the user owns;
    // carries (playlistId, playlistName, song) so the Quick Action sheet can offer
    // "Remove song". Null → plain onSongLongPress everywhere else.
    onPlaylistSongLongPress: ((String, String, SongItem) -> Unit)? = null,
    // Bumped by MainActivity after a successful in-playlist song removal.
    playlistContentVersion: Int = 0,
    // Bumped by the host whenever a download completes so the Downloads
    // playlist, offline footprint and per-row availability state refresh.
    downloadsVersion: Int = 0,
    onDownloadsChanged: () -> Unit = {},
    onPlayNextSong: (SongItem) -> Unit = {},
    onAddToQueueSong: (SongItem) -> Unit = {},
    onNavigate: (AppScreen) -> Unit,
    // When true, the playlist detail was opened via a deep link (e.g. tapping a Home
    // community playlist card) that also revealed the Library overlay. Closing the
    // detail then routes back HOME instead of stranding the user on the Library tab.
    playlistDetailExitsLibrary: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val backgroundColor = MaterialTheme.colorScheme.background
    val textColor = MaterialTheme.colorScheme.onBackground
    val primaryColor = MaterialTheme.colorScheme.primary

    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val view = LocalView.current

    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    var selectedTab by remember { mutableStateOf("Playlists") }

    var isRefreshing by remember { mutableStateOf(false) }
    var playlistsRefreshTrigger by remember { mutableStateOf(0) }

    val handleRefresh = {
        isRefreshing = true
        coroutineScope.launch {
            playlistsRefreshTrigger++
            delay(1500)
            isRefreshing = false
        }
    }

    // Sorting parameters persistence
    val sharedPrefs = remember { context.getSharedPreferences("tunespark_playlists_prefs", Context.MODE_PRIVATE) }
    var sortBy by remember {
        mutableStateOf(sharedPrefs.getString("sort_by", "Date added") ?: "Date added")
    }
    var sortAscending by remember {
        mutableStateOf(sharedPrefs.getBoolean("sort_ascending", false))
    } // False -> descending (↓), True -> ascending (↑)
    var sortMenuExpanded by remember { mutableStateOf(false) }

    // Library filter tab (All / Playlists / Artists)
    var libraryFilter by remember { mutableStateOf("All") }

    // Search parameters
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var activePlaylistId by remember { mutableStateOf(initialPlaylistId) }
    var activePlaylistName by remember { mutableStateOf(initialPlaylistName ?: "") }
    var activePlaylistThumbnail by remember { mutableStateOf(initialPlaylistThumbnail) }
    var activePlaylistSongCountText by remember { mutableStateOf(initialPlaylistSongCountText ?: "") }
    var activePlaylistIsLiked by remember { mutableStateOf(initialPlaylistIsLiked) }
    var activePlaylistRawItem by remember { mutableStateOf(initialPlaylistRawItem) }
    var activePlaylistAuthorName by remember { mutableStateOf(initialPlaylistAuthorName) }
    var activePlaylistAuthorAvatarUrl by remember { mutableStateOf(initialPlaylistAuthorAvatarUrl) }
    var activePlaylistAuthorId by remember {
        mutableStateOf((initialPlaylistRawItem as? PlaylistItem)?.author?.id)
    }
    // Whether the OPEN playlist's loaded page reported an editable (owned) header.
    // Null until a playlist page loads; authoritative once set (liked/albums never set it).
    var activePlaylistEditable by remember { mutableStateOf<Boolean?>(null) }
    // True when the open playlist is an on-device (local) playlist created in the app.
    var activePlaylistIsLocal by remember { mutableStateOf(false) }

    // True when the currently open playlist detail was opened from an artist page's
    // release shelf (Albums / Singles & EPs). Used so the detail layer sits *above*
    // the artist page instead of behind it, and so the slide animation goes forward.
    var activePlaylistOpenedFromArtist by remember { mutableStateOf(false) }
    // Screen header label for the open playlist/album detail.
    var activePlaylistHeader by remember { mutableStateOf("Playlist View") }
    // Release id currently being loaded + played straight from its shelf card.
    var loadingReleaseId by remember { mutableStateOf<String?>(null) }

    var playlistSongs by remember { mutableStateOf(initialPlaylistSongs) }
    var isSongsLoading by remember { mutableStateOf(false) }

    // Artist navigation state. Artist pages need live data, so an offline mount
    // never opens one (the grid/other entry points also block this).
    var activeArtistId by remember {
        mutableStateOf(if (NetworkStatus.isOnline(context)) initialArtistId else null)
    }
    var activeArtistName by remember { mutableStateOf(initialArtistName ?: "") }
    var activeArtistThumbnail by remember { mutableStateOf(initialArtistThumbnail) }
    var activeArtistSubscribers by remember { mutableStateOf<String?>(null) }
    var activeArtistRawItem by remember { mutableStateOf<ArtistItem?>(null) }
    var activeArtistRadioEndpoint by remember { mutableStateOf<WatchEndpoint?>(null) }
    var activeArtistMoreEndpoint by remember { mutableStateOf<BrowseEndpoint?>(null) }

    var artistTopSongs by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var isArtistSongsLoading by remember { mutableStateOf(false) }

    // Artist release shelves (Albums, Singles & EPs, etc.) from the artist page
    var artistSections by remember { mutableStateOf<List<ArtistSection>>(emptyList()) }

    // Hoisted scroll state for the Artist Profile View LazyColumn. Owning it at
    // this level — instead of `rememberLazyListState()` inside the mode branch —
    // keeps the artist page's exact scroll position when an album/release is
    // opened from a shelf (AnimatedContent swaps to PLAYLIST_DETAIL and *disposes*
    // the artist branch) and Back returns: the branch recomposes against the
    // same state object, so the user resumes where they left off.
    val artistDetailListState = rememberLazyListState()

    var isArtistAllSongsVisible by remember { mutableStateOf(false) }
    var artistAllSongs by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var isArtistAllSongsLoading by remember { mutableStateOf(false) }

    // Author / user page state (opened by tapping "By <author>" in a playlist detail).
    // `activeAuthorKey` is non-null while the page is on screen; it is independent
    // from the artist/playlist state so the page can sit underneath a playlist or
    // artist opened from it and be restored on Back.
    var activeAuthorKey by remember { mutableStateOf<String?>(null) }
    var activeAuthorId by remember { mutableStateOf<String?>(null) }
    var activeAuthorName by remember { mutableStateOf("") }
    var activeAuthorAvatarUrl by remember { mutableStateOf<String?>(null) }
    var activeAuthorIsSelf by remember { mutableStateOf(false) }
    var activeAuthorSubtitle by remember { mutableStateOf("User") }
    var authorPlaylists by remember { mutableStateOf<List<LibraryGridItem>>(emptyList()) }
    var authorArtists by remember { mutableStateOf<List<LibraryGridItem>>(emptyList()) }
    var isAuthorLoading by remember { mutableStateOf(false) }
    var authorLoadError by remember { mutableStateOf<String?>(null) }
    val authorDetailListState = rememberLazyListState()

    // Opens a release (Album / Single / EP) card from an artist page's release shelf.
    // Flagging `activePlaylistOpenedFromArtist` makes the detail layer count as *deeper*
    // than the artist page, so it renders on top of it (and slides in from the right).
    val openArtistRelease: (AlbumItem, String) -> Unit = { release, shelfTitle ->
        playSoundAndHaptic()
        activePlaylistHeader = shelfTitle
        activePlaylistOpenedFromArtist = true
        activePlaylistId = release.browseId
        activePlaylistName = release.title
        activePlaylistThumbnail = release.thumbnail
        activePlaylistSongCountText = release.year?.toString() ?: "Album"
        activePlaylistIsLiked = false
        activePlaylistIsLocal = false
        activePlaylistRawItem = release
        activePlaylistAuthorName = activeArtistName
        activePlaylistAuthorAvatarUrl = activeArtistThumbnail
        activePlaylistAuthorId = activeArtistId
    }

    // Plays a release straight from its shelf card (album/single play badge) without
    // opening the detail screen: fetches the tracklist, then starts playback + Radio.
    val playArtistRelease: (AlbumItem) -> Unit = { release ->
        if (loadingReleaseId == null) {
            loadingReleaseId = release.id
            coroutineScope.launch {
                val tracks = withContext(Dispatchers.IO) {
                    YouTube.albumSongs(release.playlistId, release).getOrNull().orEmpty()
                }
                loadingReleaseId = null
                if (tracks.isNotEmpty()) {
                    onPlayPlaylist(release.title, tracks, 0)
                    onNavigate(AppScreen.RADIO)
                } else {
                    Toast.makeText(context, "Couldn't load '${release.title}'", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Closes the open playlist detail. When the detail was opened via a deep link that
    // also revealed the Library overlay (playlistDetailExitsLibrary), route back HOME
    // so the user isn't stranded on the Library tab; otherwise just clear the detail.
    val exitPlaylistDetail: () -> Unit = {
        if (playlistDetailExitsLibrary) {
            onNavigate(AppScreen.HOME)
        } else {
            activePlaylistId = null
            playlistSongs = emptyList()
            activePlaylistIsLocal = false
            activePlaylistOpenedFromArtist = false
            activePlaylistHeader = "Playlist View"
            activePlaylistAuthorId = null
        }
    }

    val closeArtistDetail: () -> Unit = {
        activeArtistId = null
        artistTopSongs = emptyList()
        artistAllSongs = emptyList()
        artistSections = emptyList()
        isArtistAllSongsVisible = false
        activeArtistSubscribers = null
        activeArtistRawItem = null
        activeArtistRadioEndpoint = null
        activeArtistMoreEndpoint = null
    }

    val closeAuthorDetail: () -> Unit = {
        activeAuthorKey = null
        activeAuthorId = null
        activeAuthorName = ""
        activeAuthorAvatarUrl = null
        activeAuthorIsSelf = false
        activeAuthorSubtitle = "User"
        authorPlaylists = emptyList()
        authorArtists = emptyList()
        isAuthorLoading = false
        authorLoadError = null
    }

    // Opens the author's profile page. The page itself is loaded reactively from
    // `activeAuthorKey`; for the signed-in user it shows all owned/local playlists
    // and subscribed artists, and for public channels it shows their channel page.
    val openAuthorDetail: (String, String?, String?, Boolean) -> Unit = { name, avatar, authorId, isSelf ->
        when {
            !isSelf && !NetworkStatus.isOnline(context) -> {
                Toast.makeText(context, "Author pages need an internet connection", Toast.LENGTH_SHORT).show()
            }
            !isSelf && authorId.isNullOrBlank() -> {
                Toast.makeText(context, "Couldn't open this author", Toast.LENGTH_SHORT).show()
            }
            else -> {
                // The author page replaces the open playlist detail as the top-level page.
                activePlaylistId = null
                playlistSongs = emptyList()
                activePlaylistIsLocal = false
                activePlaylistOpenedFromArtist = false
                activePlaylistHeader = "Playlist View"
                activePlaylistAuthorId = null
                closeArtistDetail()
                isSearchActive = false
                searchQuery = ""
                activeAuthorId = authorId
                activeAuthorName = name
                activeAuthorAvatarUrl = avatar
                activeAuthorIsSelf = isSelf
                activeAuthorSubtitle = if (isSelf) "Profile" else "User"
                authorPlaylists = emptyList()
                authorArtists = emptyList()
                isAuthorLoading = true
                authorLoadError = null
                activeAuthorKey = if (isSelf) "self" else "author:$authorId"
            }
        }
    }

    val openAuthorPlaylist: (LibraryGridItem) -> Unit = { item ->
        playSoundAndHaptic()
        activePlaylistHeader = "Playlist View"
        activePlaylistOpenedFromArtist = false
        activePlaylistId = item.id
        activePlaylistName = item.title
        activePlaylistThumbnail = item.thumbnailUrl
        activePlaylistSongCountText = item.subtitle
        activePlaylistIsLiked = item.isLiked
        activePlaylistIsLocal = item.isLocal
        activePlaylistEditable = null
        activePlaylistRawItem = item.rawItem
        activePlaylistAuthorName = item.authorName ?: activeAuthorName
        activePlaylistAuthorAvatarUrl = item.authorAvatarUrl ?: activeAuthorAvatarUrl
        activePlaylistAuthorId = (item.rawItem as? PlaylistItem)?.author?.id
            ?: if (activeAuthorIsSelf) null else activeAuthorId
    }

    val openAuthorArtist: (LibraryGridItem) -> Unit = { item ->
        if (!NetworkStatus.isOnline(context)) {
            Toast.makeText(context, "Artist pages need an internet connection", Toast.LENGTH_SHORT).show()
        } else {
            playSoundAndHaptic()
            activePlaylistId = null
            playlistSongs = emptyList()
            activePlaylistIsLocal = false
            activePlaylistOpenedFromArtist = false
            activePlaylistHeader = "Playlist View"
            isArtistAllSongsVisible = false
            activeArtistSubscribers = if (item.subtitle != "Artist") item.subtitle else null
            activeArtistRawItem = item.rawItem as? ArtistItem
            activeArtistRadioEndpoint = null
            activeArtistMoreEndpoint = null
            activeArtistThumbnail = item.thumbnailUrl?.toHighResArtistThumbnail()
            activeArtistName = item.title
            activeArtistId = item.id
        }
    }

    BackHandler {
        playSoundAndHaptic()
        if (isSearchActive) {
            isSearchActive = false
            searchQuery = ""
        } else if (isArtistAllSongsVisible) {
            isArtistAllSongsVisible = false
        } else if (activePlaylistId != null) {
            exitPlaylistDetail()
        } else if (activeArtistId != null) {
            closeArtistDetail()
        } else if (activeAuthorKey != null) {
            closeAuthorDetail()
        } else {
            onNavigate(AppScreen.HOME)
        }
    }

    var gridItems by remember { mutableStateOf<List<LibraryGridItem>>(emptyList()) }
    var isLoadingGrid by remember { mutableStateOf(false) }

    val isUserSignedIn = SessionManager.isUserSignedIn(context)

    // ── Offline footprint ────────────────────────────────────────────────────
    // The Library keeps rendering its last-known playlists/artists while the
    // device is offline and greys out songs that were never downloaded.
    var isOnline by remember { mutableStateOf(NetworkStatus.isOnline(context)) }
    DisposableEffect(context) {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isOnline = true
            }

            override fun onLost(network: Network) {
                isOnline = NetworkStatus.isOnline(context)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                isOnline = networkCapabilities
                    .hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        try {
            connectivityManager?.registerDefaultNetworkCallback(callback)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        onDispose {
            try {
                connectivityManager?.unregisterNetworkCallback(callback)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Ids (bare) of songs that can play without a network connection.
    val downloadedSongIds = remember(downloadsVersion) {
        DownloadManager.downloadedSongIds(context)
    }

    // ── Custom playlist creation + rename state ──────────────────────────────
    // True while a brand-new playlist is being created (drives the grey "+" box
    // spinner and disables the create dialog's confirm button).
    var isCreatingPlaylist by remember { mutableStateOf(false) }

    // "Create playlist" popup — shared composable (also used by the Quick Action
    // sheet's picker). Lets the user pick a name AND choose whether the playlist is
    // a local playlist (on-device, never synced) or a YouTube Music playlist.
    var showCreateDialog by remember { mutableStateOf(false) }

    // "Save playlist" popup — shared composable used by the playlist detail overflow
    // menu. Lets the user save the open playlist as a local playlist (works signed
    // out) or to their YouTube Music account (needs sign-in).
    var showSaveDialog by remember { mutableStateOf(false) }
    var isSavingSave by remember { mutableStateOf(false) }

    // True once the open playlist has been saved from the overflow menu this session
    // (hides the "Save to library" row). Keyed on the playlist so it resets per item.
    var isLocallySaved by remember(activePlaylistId) { mutableStateOf(false) }

    // Rename dialog state for the currently open playlist detail.
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var isRenamingPlaylist by remember { mutableStateOf(false) }

    // Delete confirmation dialog state for the open playlist detail.
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var isDeletingPlaylist by remember { mutableStateOf(false) }

    val openCreateDialog: () -> Unit = {
        playSoundAndHaptic()
        showCreateDialog = true
    }

    // Creates the playlist (local or YouTube-synced, per the popup) and opens its
    // detail view, then refreshes the library grid so it shows up there too.
    val createPlaylist: (String, Boolean) -> Unit = { rawName, asLocal ->
        playSoundAndHaptic()
        if (!isCreatingPlaylist) {
            val name = rawName.trim().ifBlank { "New playlist" }
            isCreatingPlaylist = true
            coroutineScope.launch {
                try {
                    if (asLocal) {
                        // On-device playlist — works signed in or out, never synced.
                        val created = withContext(Dispatchers.IO) {
                            LocalPlaylistManager.createPlaylist(context, name)
                        }
                        withContext(Dispatchers.Main) {
                            activePlaylistHeader = "Playlist View"
                            activePlaylistOpenedFromArtist = false
                            activePlaylistId = created.id
                            activePlaylistName = created.name
                            activePlaylistThumbnail = null
                            activePlaylistSongCountText = "0 songs"
                            activePlaylistIsLiked = false
                            activePlaylistIsLocal = true
                            activePlaylistRawItem = null
                            activePlaylistAuthorName = "You"
                            activePlaylistAuthorAvatarUrl = SessionManager.getCachedAccountInfo(context)?.thumbnailUrl
                            activePlaylistAuthorId = null
                            activePlaylistEditable = null
                            playlistSongs = emptyList()
                            isCreatingPlaylist = false
                            showCreateDialog = false
                            playlistsRefreshTrigger++
                        }
                    } else {
                        // YouTube Music playlist — created on the real account.
                        val newPlaylistId = withContext(Dispatchers.IO) {
                            YouTube.createPlaylist(name).removePrefix("VL")
                        }
                        if (newPlaylistId.isBlank()) throw IllegalStateException("Empty playlist id")
                        val accountInfo = SessionManager.getCachedAccountInfo(context)
                        withContext(Dispatchers.Main) {
                            activePlaylistHeader = "Playlist View"
                            activePlaylistOpenedFromArtist = false
                            activePlaylistId = newPlaylistId
                            activePlaylistName = name
                            activePlaylistThumbnail = null
                            activePlaylistSongCountText = "0 songs"
                            activePlaylistIsLiked = false
                            activePlaylistIsLocal = false
                            activePlaylistRawItem = null
                            activePlaylistAuthorName = accountInfo?.name
                            activePlaylistAuthorAvatarUrl = accountInfo?.thumbnailUrl
                            activePlaylistAuthorId = null
                            activePlaylistEditable = null
                            playlistSongs = emptyList()
                            isCreatingPlaylist = false
                            showCreateDialog = false
                            playlistsRefreshTrigger++
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    withContext(Dispatchers.Main) {
                        isCreatingPlaylist = false
                        Toast.makeText(context, "Couldn't create playlist", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    LaunchedEffect(selectedTab, playlistsRefreshTrigger, isUserSignedIn, isOnline) {
        isLoadingGrid = true
        coroutineScope.launch(Dispatchers.IO) {
            try {
                // On-device playlists are always available — signed in OR signed out.
                // They are never synced to YouTube Music, but they persist across
                // sign-in/sign-out so the library keeps its local lists.
                val gridAccountInfo = SessionManager.getCachedAccountInfo(context)
                val localPlaylists = LocalPlaylistManager.getPlaylists(context).map { local ->
                    local.toGridItem(gridAccountInfo)
                }

                // Offline: rebuild the grid from the last-known account footprint.
                // Artists and playlists stay visible so the Library keeps its shape;
                // their songs only play when they were downloaded.
                if (!NetworkStatus.isOnline(context)) {
                    val cachedItems = if (isUserSignedIn) {
                        LibraryCache.loadGrid(context).map { cached ->
                            LibraryGridItem(
                                id = cached.id,
                                title = cached.title,
                                subtitle = cached.subtitle,
                                thumbnailUrl = cached.thumbnailUrl,
                                isLiked = cached.isLiked,
                                rawItem = null,
                                authorName = cached.authorName,
                                authorAvatarUrl = cached.authorAvatarUrl,
                                isArtist = cached.isArtist
                            )
                        }
                    } else {
                        emptyList()
                    }
                    val cachedLiked = cachedItems.firstOrNull { it.isLiked }
                    val cachedRest = cachedItems.filterNot { it.isLiked }
                    val offlineItems = buildList {
                        cachedLiked?.let { add(it) }
                        addAll(localPlaylists)
                        addAll(cachedRest)
                    }
                    withContext(Dispatchers.Main) {
                        isLoadingGrid = false
                        gridItems = offlineItems
                    }
                    return@launch
                }

                // Fetch playlists and subscribed artists concurrently (signed in only)
                val playlistsDeferred = async {
                    fetchLibraryPlaylists(context, gridAccountInfo)
                }

                val artistsDeferred = async {
                    fetchSubscribedArtists()
                }

                val fetchedItems = mutableListOf<LibraryGridItem>()

                if (isUserSignedIn) {
                    val fetchedPlaylists = playlistsDeferred.await()
                    val fetchedArtists = artistsDeferred.await()

                    // Liked songs playlist (account-backed)
                    fetchedItems.add(
                        LibraryGridItem(
                            id = "LM",
                            title = "Liked",
                            subtitle = "Your liked songs",
                            isLiked = true,
                            isArtist = false
                        )
                    )

                    // On-device playlists sit right next to the Liked box.
                    fetchedItems.addAll(localPlaylists)

                    // Interleave playlists and subscribed artists so artists appear among/between playlists
                    val pIter = fetchedPlaylists.iterator()
                    val aIter = fetchedArtists.iterator()
                    while (pIter.hasNext() || aIter.hasNext()) {
                        if (pIter.hasNext()) fetchedItems.add(pIter.next())
                        if (pIter.hasNext()) fetchedItems.add(pIter.next())
                        if (aIter.hasNext()) fetchedItems.add(aIter.next())
                    }
                } else {
                    // Signed out: the library is fully local — just the on-device playlists.
                    // (The "+" create box is always rendered by the grid itself.)
                    fetchedItems.addAll(localPlaylists)
                }

                withContext(Dispatchers.Main) {
                    isLoadingGrid = false
                    gridItems = fetchedItems
                }
                // Persist the account-backed footprint for offline Library use.
                if (isUserSignedIn) {
                    LibraryCache.saveGrid(
                        context,
                        fetchedItems.map { item ->
                            LibraryCache.CachedLibraryItem(
                                id = item.id,
                                title = item.title,
                                subtitle = item.subtitle,
                                thumbnailUrl = item.thumbnailUrl,
                                isLiked = item.isLiked,
                                authorName = item.authorName,
                                authorAvatarUrl = item.authorAvatarUrl,
                                isArtist = item.isArtist,
                                isLocal = item.isLocal
                            )
                        }
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    isLoadingGrid = false
                    gridItems = emptyList()
                }
            }
        }
    }

    LaunchedEffect(activePlaylistId, playlistsRefreshTrigger, isOnline, downloadsVersion) {
        val playlistId = activePlaylistId ?: return@LaunchedEffect
        val isDownloadsPlaylist = DownloadManager.isDownloadsPlaylist(playlistId)

        // If we already have the songs from the initial playlist, don't clear or
        // reload them. Downloads always reload because its contents follow the
        // download store.
        if (!isDownloadsPlaylist &&
            playlistsRefreshTrigger == 0 &&
            playlistId == initialPlaylistId &&
            playlistSongs.isNotEmpty()
        ) {
            return@LaunchedEffect
        }

        isSongsLoading = true
        if (!isDownloadsPlaylist) playlistSongs = emptyList()
        activePlaylistEditable = null

        coroutineScope.launch(Dispatchers.IO) {
            try {
                var tracks = emptyList<SongItem>()
                val rawItem = activePlaylistRawItem
                val online = NetworkStatus.isOnline(context)
                val cachedAccount = SessionManager.getCachedAccountInfo(context)
                // Only account-backed playlist tracklists are cached; local
                // playlists and downloads already persist themselves.
                var shouldCache = false

                if (isDownloadsPlaylist) {
                    // Auto-generated playlist backed entirely by local files.
                    tracks = DownloadManager.getDownloadedSongs(context).map { it.song }
                    withContext(Dispatchers.Main) {
                        activePlaylistName = "Downloads"
                        activePlaylistSongCountText = DownloadManager.songCountText(context)
                        activePlaylistThumbnail = DownloadManager.firstThumbnail(context)
                        activePlaylistAuthorName = "You"
                        activePlaylistAuthorAvatarUrl = cachedAccount?.thumbnailUrl
                        activePlaylistAuthorId = null
                        activePlaylistEditable = false
                        activePlaylistIsLocal = false
                    }
                } else if (LocalPlaylistManager.isLocalPlaylistId(playlistId)) {
                    // On-device playlist — read straight from local storage.
                    val local = LocalPlaylistManager.getPlaylist(context, playlistId)
                    tracks = local?.songs.orEmpty()
                    withContext(Dispatchers.Main) {
                        local?.let { list ->
                            activePlaylistName = list.name
                            activePlaylistSongCountText = list.songCountText
                            list.thumbnail?.let { activePlaylistThumbnail = it }
                        }
                        if (activePlaylistAuthorName.isNullOrBlank() || activePlaylistAuthorName == "TuneSpark") {
                            activePlaylistAuthorName = "You"
                        }
                        if (activePlaylistAuthorAvatarUrl.isNullOrBlank()) {
                            activePlaylistAuthorAvatarUrl = cachedAccount?.thumbnailUrl
                        }
                        activePlaylistAuthorId = null
                    }
                } else if (!online) {
                    // Offline: fall back to the last-known tracklist. Songs that
                    // were never downloaded are greyed out by the UI.
                    val cached = LibraryCache.loadPlaylist(context, playlistId)
                    tracks = cached?.songs.orEmpty()
                    withContext(Dispatchers.Main) {
                        cached?.let { list ->
                            list.name?.let { activePlaylistName = it }
                            list.thumbnail?.let { activePlaylistThumbnail = it }
                            activePlaylistSongCountText =
                                list.songCountText ?: "${tracks.size} songs"
                            list.authorName?.let { activePlaylistAuthorName = it }
                            list.authorAvatarUrl?.let { activePlaylistAuthorAvatarUrl = it }
                            activePlaylistEditable = list.editable
                        }
                        if (activePlaylistAuthorAvatarUrl.isNullOrBlank() && cachedAccount != null) {
                            val name = activePlaylistAuthorName
                            if (name == null || name == "You" || name == cachedAccount.name) {
                                activePlaylistAuthorAvatarUrl = cachedAccount.thumbnailUrl
                            }
                        }
                    }
                } else if (activePlaylistIsLiked || playlistId == "LM") {
                    val playlistResult = YouTube.playlist("LM")
                    if (playlistResult.isSuccess) {
                        val playlistPage = playlistResult.getOrNull()
                        tracks = playlistPage?.songs.orEmpty()
                        withContext(Dispatchers.Main) {
                            activePlaylistAuthorName = cachedAccount?.name ?: activePlaylistAuthorName ?: "You"
                            activePlaylistAuthorAvatarUrl = cachedAccount?.thumbnailUrl
                                ?: playlistPage?.playlist?.authorAvatarUrl
                                ?: activePlaylistAuthorAvatarUrl
                            activePlaylistAuthorId = null
                            activePlaylistEditable = false
                        }
                        com.tunespark.music.LikedSongManager.setLikedSongs(context, tracks.map { it.id })
                        shouldCache = true
                    }
                } else if (rawItem is PlaylistItem || playlistId.startsWith("PL") || playlistId.startsWith("RD")) {
                    val playlistResult = YouTube.playlist(playlistId)
                    if (playlistResult.isSuccess) {
                        val playlistPage = playlistResult.getOrNull()
                        tracks = playlistPage?.songs.orEmpty()
                        playlistPage?.playlist?.let { playlistMeta ->
                            withContext(Dispatchers.Main) {
                                if (playlistMeta.thumbnail != null) activePlaylistThumbnail = playlistMeta.thumbnail
                                activePlaylistSongCountText = playlistMeta.songCountText ?: "${tracks.size} songs"
                                playlistMeta.author?.name?.takeIf { it.isNotBlank() }?.let {
                                    activePlaylistAuthorName = it
                                }
                                playlistMeta.author?.id?.takeIf { it.isNotBlank() }?.let {
                                    activePlaylistAuthorId = it
                                }
                                playlistMeta.authorAvatarUrl?.takeIf { it.isNotBlank() }?.let {
                                    activePlaylistAuthorAvatarUrl = it
                                }
                                if (activePlaylistAuthorAvatarUrl.isNullOrBlank() && cachedAccount != null) {
                                    val name = activePlaylistAuthorName
                                    if (name == null || name == "You" || name == cachedAccount.name) {
                                        activePlaylistAuthorAvatarUrl = cachedAccount.thumbnailUrl
                                    }
                                }
                                activePlaylistEditable = playlistMeta.isEditable
                            }
                        }
                        shouldCache = true
                    }
                } else if (rawItem is AlbumItem) {
                    val albumResult = YouTube.albumSongs(rawItem.playlistId, rawItem)
                    if (albumResult.isSuccess) {
                        tracks = albumResult.getOrNull().orEmpty()
                        shouldCache = true
                    }
                } else if (rawItem is ArtistItem) {
                    val searchResult = YouTube.search(activePlaylistName, YouTube.SearchFilter.FILTER_SONG)
                    if (searchResult.isSuccess) tracks = searchResult.getOrNull()?.items?.filterIsInstance<SongItem>().orEmpty()
                } else {
                    // Fallback for any other playlist id (e.g. a playlist just created from
                    // the "+" box in the library grid): load it through the standard path.
                    val playlistResult = YouTube.playlist(playlistId)
                    if (playlistResult.isSuccess) {
                        val playlistPage = playlistResult.getOrNull()
                        tracks = playlistPage?.songs.orEmpty()
                        playlistPage?.playlist?.let { playlistMeta ->
                            withContext(Dispatchers.Main) {
                                if (playlistMeta.thumbnail != null) activePlaylistThumbnail = playlistMeta.thumbnail
                                activePlaylistSongCountText = playlistMeta.songCountText ?: "${tracks.size} songs"
                                playlistMeta.author?.name?.takeIf { it.isNotBlank() }?.let {
                                    activePlaylistAuthorName = it
                                }
                                playlistMeta.author?.id?.takeIf { it.isNotBlank() }?.let {
                                    activePlaylistAuthorId = it
                                }
                                playlistMeta.authorAvatarUrl?.takeIf { it.isNotBlank() }?.let {
                                    activePlaylistAuthorAvatarUrl = it
                                }
                                if (activePlaylistAuthorAvatarUrl.isNullOrBlank() && cachedAccount != null) {
                                    val name = activePlaylistAuthorName
                                    if (name == null || name == "You" || name == cachedAccount.name) {
                                        activePlaylistAuthorAvatarUrl = cachedAccount.thumbnailUrl
                                    }
                                }
                                activePlaylistEditable = playlistMeta.isEditable
                            }
                        }
                        shouldCache = true
                    }
                }

                withContext(Dispatchers.Main) {
                    playlistSongs = tracks
                    isSongsLoading = false
                    if (shouldCache && tracks.isNotEmpty()) {
                        LibraryCache.savePlaylist(
                            context = context,
                            playlistId = playlistId,
                            songs = tracks,
                            name = activePlaylistName,
                            thumbnail = activePlaylistThumbnail,
                            songCountText = activePlaylistSongCountText,
                            authorName = activePlaylistAuthorName,
                            authorAvatarUrl = activePlaylistAuthorAvatarUrl,
                            editable = activePlaylistEditable
                        )
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    playlistSongs = emptyList()
                    isSongsLoading = false
                }
            }
        }
    }

    // Reset the hoisted artist-view scroll state only when a DIFFERENT artist
    // opens. Re-entering the SAME artist (Back from its album, refreshes,
    // library closed + reopened mid-screen) keeps the position.
    LaunchedEffect(activeArtistId) {
        artistDetailListState.scrollToItem(0)
    }

    // Artist pages need live InnerTube data. If connectivity drops (or an
    // artist request somehow arrives offline), close the artist page instead
    // of leaving a broken, empty view on screen.
    LaunchedEffect(isOnline) {
        if (!isOnline && activeArtistId != null) {
            activeArtistId = null
            artistTopSongs = emptyList()
            artistAllSongs = emptyList()
            artistSections = emptyList()
            isArtistAllSongsVisible = false
            Toast.makeText(context, "Artist pages need an internet connection", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(activeArtistId, playlistsRefreshTrigger, isOnline) {
        val artistId = activeArtistId ?: return@LaunchedEffect
        // Artist pages need live data; they are never opened offline.
        if (!NetworkStatus.isOnline(context)) return@LaunchedEffect
        isArtistSongsLoading = true
        artistTopSongs = emptyList()
        artistAllSongs = emptyList()
        artistSections = emptyList()
        isArtistAllSongsVisible = false

        coroutineScope.launch(Dispatchers.IO) {
            try {
                var topSongs = emptyList<SongItem>()
                var moreEndpoint: BrowseEndpoint? = null
                var subText: String? = null
                var radioEndpoint: WatchEndpoint? = null
                var highResThumb: String? = null
                var fetchedSections = emptyList<ArtistSection>()

                val artistResult = YouTube.artist(artistId)
                if (artistResult.isSuccess) {
                    val page = artistResult.getOrNull()
                    if (page != null) {
                        subText = page.subscriberCountText
                        radioEndpoint = page.artist.radioEndpoint
                        if (!page.artist.thumbnail.isNullOrEmpty()) {
                            highResThumb = page.artist.thumbnail?.toHighResArtistThumbnail()
                        }
                        val songSection = page.sections.firstOrNull { s ->
                            s.items.any { it is SongItem } || s.title.contains("song", ignoreCase = true)
                        }
                        if (songSection != null) {
                            topSongs = songSection.items.filterIsInstance<SongItem>()
                            moreEndpoint = songSection.moreEndpoint
                        }
                        // Capture release shelves (Albums, Singles & EPs, etc.)
                        // shown below the top-songs list, just like YouTube Music.
                        fetchedSections = page.sections.filter { section ->
                            section.items.any { it is AlbumItem }
                        }
                    }
                }

                if (topSongs.isEmpty()) {
                    val searchResult = YouTube.search(activeArtistName, YouTube.SearchFilter.FILTER_SONG)
                    if (searchResult.isSuccess) {
                        topSongs = searchResult.getOrNull()?.items?.filterIsInstance<SongItem>().orEmpty()
                    }
                }

                withContext(Dispatchers.Main) {
                    artistTopSongs = topSongs.take(10)
                    artistSections = fetchedSections
                    activeArtistMoreEndpoint = moreEndpoint
                    if (!highResThumb.isNullOrEmpty()) activeArtistThumbnail = highResThumb
                    if (subText != null) activeArtistSubscribers = subText
                    if (radioEndpoint != null) activeArtistRadioEndpoint = radioEndpoint
                    isArtistSongsLoading = false
                }
            } catch (e: Exception) {
                e.printStackTrace()
                try {
                    val searchResult = YouTube.search(activeArtistName, YouTube.SearchFilter.FILTER_SONG)
                    val fallbackSongs = if (searchResult.isSuccess) {
                        searchResult.getOrNull()?.items?.filterIsInstance<SongItem>().orEmpty()
                    } else emptyList()
                    withContext(Dispatchers.Main) {
                        artistTopSongs = fallbackSongs.take(10)
                        isArtistSongsLoading = false
                    }
                } catch (ex: Exception) {
                    ex.printStackTrace()
                    withContext(Dispatchers.Main) {
                        artistTopSongs = emptyList()
                        isArtistSongsLoading = false
                    }
                }
            }
        }
    }

    LaunchedEffect(isArtistAllSongsVisible, activeArtistId) {
        if (isArtistAllSongsVisible && activeArtistId != null && artistAllSongs.isEmpty()) {
            isArtistAllSongsLoading = true
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    var allSongs = emptyList<SongItem>()
                    val moreEndpoint = activeArtistMoreEndpoint

                    if (moreEndpoint != null) {
                        val itemsResult = YouTube.artistItems(moreEndpoint)
                        if (itemsResult.isSuccess) {
                            val page = itemsResult.getOrNull()
                            allSongs = page?.items?.filterIsInstance<SongItem>().orEmpty()

                            // Page through every continuation so artists with more
                            // than one shelf page (~100 songs) show their full catalog.
                            var continuation = page?.continuation
                            val seenContinuations = mutableSetOf<String>()
                            var requestCount = 0
                            while (continuation != null && requestCount < 50) {
                                if (!seenContinuations.add(continuation)) break
                                requestCount++
                                val continuationPage =
                                    YouTube.artistItemsContinuation(continuation).getOrNull() ?: break
                                val songs = continuationPage.items.filterIsInstance<SongItem>()
                                if (songs.isEmpty()) break
                                allSongs = allSongs + songs
                                continuation = continuationPage.continuation
                            }
                        }
                    }

                    if (allSongs.isEmpty()) {
                        val searchResult = YouTube.search(activeArtistName, YouTube.SearchFilter.FILTER_SONG)
                        if (searchResult.isSuccess) {
                            allSongs = searchResult.getOrNull()?.items?.filterIsInstance<SongItem>().orEmpty()
                        }
                    }

                    val merged = (artistTopSongs + allSongs).distinctBy { it.id }

                    withContext(Dispatchers.Main) {
                        artistAllSongs = merged
                        isArtistAllSongsLoading = false
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    withContext(Dispatchers.Main) {
                        artistAllSongs = artistTopSongs
                        isArtistAllSongsLoading = false
                    }
                }
            }
        }
    }


    // Reset the author-page scroll only when a different author page opens.
    LaunchedEffect(activeAuthorKey) {
        if (activeAuthorKey != null) authorDetailListState.scrollToItem(0)
    }

    // Public author pages need live InnerTube data; the signed-in user's own
    // profile page can still be built from local/cached library data offline.
    LaunchedEffect(isOnline) {
        if (!isOnline && activeAuthorKey != null && !activeAuthorIsSelf) {
            closeAuthorDetail()
            Toast.makeText(context, "Author pages need an internet connection", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(activeAuthorKey, playlistsRefreshTrigger, isOnline) {
        val authorKey = activeAuthorKey ?: return@LaunchedEffect
        val isSelfPage = activeAuthorIsSelf
        val authorBrowseId = activeAuthorId
        val signedIn = isUserSignedIn
        isAuthorLoading = true
        authorLoadError = null

        coroutineScope.launch(Dispatchers.IO) {
            val accountInfo = SessionManager.getCachedAccountInfo(context)
            try {
                if (isSelfPage) {
                    val localPlaylists = LocalPlaylistManager.getPlaylists(context)
                        .map { it.toGridItem(accountInfo) }
                    val online = NetworkStatus.isOnline(context)

                    if (online) {
                        val playlistsDeferred = async { fetchLibraryPlaylists(context, accountInfo) }
                        val artistsDeferred = async { fetchSubscribedArtists() }
                        val accountPlaylists = playlistsDeferred.await()
                        val artists = artistsDeferred.await()
                        val downloads = LibraryGridItem(
                            id = DownloadManager.DOWNLOADS_PLAYLIST_ID,
                            title = "Downloads",
                            subtitle = DownloadManager.songCountText(context),
                            thumbnailUrl = DownloadManager.firstThumbnail(context),
                            authorName = accountInfo?.name?.takeIf { it.isNotBlank() } ?: "You",
                            authorAvatarUrl = accountInfo?.thumbnailUrl,
                            isArtist = false
                        )
                        val liked = LibraryGridItem(
                            id = "LM",
                            title = "Liked",
                            subtitle = "Your liked songs",
                            isLiked = true,
                            isArtist = false,
                            authorName = accountInfo?.name?.takeIf { it.isNotBlank() } ?: "You",
                            authorAvatarUrl = accountInfo?.thumbnailUrl
                        )
                        withContext(Dispatchers.Main) {
                            if (activeAuthorKey == authorKey) {
                                activeAuthorName = accountInfo?.name?.takeIf { it.isNotBlank() }
                                    ?: activeAuthorName.ifBlank { "You" }
                                activeAuthorAvatarUrl = accountInfo?.thumbnailUrl
                                    ?: activeAuthorAvatarUrl
                                activeAuthorSubtitle = "Profile"
                                authorPlaylists = buildList {
                                    add(downloads)
                                    if (signedIn) add(liked)
                                    addAll(localPlaylists)
                                    addAll(accountPlaylists)
                                }
                                authorArtists = artists
                                isAuthorLoading = false
                            }
                        }
                    } else {
                        val cached = LibraryCache.loadGrid(context)
                        val cachedPlaylists = cached
                            .filterNot { it.isArtist }
                            .map { item ->
                                val isOwn = item.isLiked || item.authorName == null ||
                                    item.authorName == accountInfo?.name || item.authorName == "You"
                                LibraryGridItem(
                                    id = item.id,
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    thumbnailUrl = item.thumbnailUrl,
                                    isLiked = item.isLiked,
                                    rawItem = null,
                                    authorName = if (isOwn) {
                                        accountInfo?.name?.takeIf { it.isNotBlank() } ?: "You"
                                    } else {
                                        item.authorName
                                    },
                                    authorAvatarUrl = if (isOwn) {
                                        accountInfo?.thumbnailUrl ?: item.authorAvatarUrl
                                    } else {
                                        item.authorAvatarUrl
                                    },
                                    isArtist = false
                                )
                            }
                        val cachedArtists = cached
                            .filter { it.isArtist }
                            .map { item ->
                                LibraryGridItem(
                                    id = item.id,
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    thumbnailUrl = item.thumbnailUrl,
                                    rawItem = ArtistItem(
                                        id = item.id,
                                        title = item.title,
                                        thumbnail = item.thumbnailUrl,
                                        shuffleEndpoint = null,
                                        radioEndpoint = null
                                    ),
                                    isArtist = true
                                )
                            }
                        withContext(Dispatchers.Main) {
                            if (activeAuthorKey == authorKey) {
                                activeAuthorName = accountInfo?.name?.takeIf { it.isNotBlank() }
                                    ?: activeAuthorName.ifBlank { "You" }
                                activeAuthorAvatarUrl = accountInfo?.thumbnailUrl
                                    ?: activeAuthorAvatarUrl
                                activeAuthorSubtitle = "Profile"
                                val downloads = LibraryGridItem(
                                    id = DownloadManager.DOWNLOADS_PLAYLIST_ID,
                                    title = "Downloads",
                                    subtitle = DownloadManager.songCountText(context),
                                    thumbnailUrl = DownloadManager.firstThumbnail(context),
                                    authorName = accountInfo?.name?.takeIf { it.isNotBlank() } ?: "You",
                                    authorAvatarUrl = accountInfo?.thumbnailUrl,
                                    isArtist = false
                                )
                                authorPlaylists = buildList {
                                    add(downloads)
                                    addAll(localPlaylists)
                                    addAll(cachedPlaylists)
                                }
                                authorArtists = cachedArtists
                                isAuthorLoading = false
                            }
                        }
                    }
                } else {
                    val browseId = authorBrowseId
                    if (browseId.isNullOrBlank()) {
                        withContext(Dispatchers.Main) {
                            if (activeAuthorKey == authorKey) {
                                authorPlaylists = emptyList()
                                authorArtists = emptyList()
                                authorLoadError = "Couldn't open this author"
                                isAuthorLoading = false
                            }
                        }
                        return@launch
                    }

                    val page = YouTube.artist(browseId).getOrNull()
                    if (page == null) {
                        withContext(Dispatchers.Main) {
                            if (activeAuthorKey == authorKey) {
                                authorPlaylists = emptyList()
                                authorArtists = emptyList()
                                authorLoadError = "Couldn't load this author's page"
                                isAuthorLoading = false
                            }
                        }
                        return@launch
                    }

                    val authorTitle = page.artist.title
                    val authorThumb = page.artist.thumbnail
                    val playlists = mutableListOf<LibraryGridItem>()
                    val artists = mutableListOf<LibraryGridItem>()
                    val seenPlaylistIds = mutableSetOf<String>()
                    val seenArtistIds = mutableSetOf<String>()

                    page.sections.forEach { section ->
                        section.items.forEach { item ->
                            when (item) {
                                is PlaylistItem -> {
                                    if (item.id.isNotBlank() && seenPlaylistIds.add(item.id)) {
                                        val enriched = item.copy(
                                            author = item.author?.let { existing ->
                                                existing.copy(
                                                    name = authorTitle.ifBlank { existing.name },
                                                    id = browseId
                                                )
                                            },
                                            authorAvatarUrl = item.authorAvatarUrl ?: authorThumb
                                        )
                                        playlists.add(
                                            LibraryGridItem(
                                                id = item.id,
                                                title = item.title,
                                                subtitle = item.songCountText ?: "Playlist",
                                                thumbnailUrl = item.thumbnail,
                                                rawItem = enriched,
                                                authorName = authorTitle.takeIf { it.isNotBlank() },
                                                authorAvatarUrl = authorThumb,
                                                isArtist = false
                                            )
                                        )
                                    }
                                }

                                is ArtistItem -> {
                                    if (item.id.isNotBlank() && item.id != browseId &&
                                        seenArtistIds.add(item.id)
                                    ) {
                                        val highResThumb = item.thumbnail?.toHighResArtistThumbnail()
                                        artists.add(
                                            LibraryGridItem(
                                                id = item.id,
                                                title = item.title,
                                                subtitle = "Artist",
                                                thumbnailUrl = highResThumb,
                                                rawItem = item.copy(thumbnail = highResThumb),
                                                isArtist = true
                                            )
                                        )
                                    }
                                }

                                else -> Unit
                            }
                        }
                    }

                    withContext(Dispatchers.Main) {
                        if (activeAuthorKey == authorKey) {
                            if (authorTitle.isNotBlank()) activeAuthorName = authorTitle
                            if (!authorThumb.isNullOrBlank()) {
                                activeAuthorAvatarUrl = authorThumb.toHighResArtistThumbnail()
                            }
                            activeAuthorSubtitle = page.subscriberCountText
                                ?.takeIf { it.isNotBlank() } ?: "User"
                            authorPlaylists = playlists
                            authorArtists = artists
                            isAuthorLoading = false
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    if (activeAuthorKey == authorKey) {
                        authorPlaylists = emptyList()
                        authorArtists = emptyList()
                        authorLoadError = "Couldn't load this author's page"
                        isAuthorLoading = false
                    }
                }
            }
        }
    }

    // Applies artist navigation requests raised while this screen is already
    // composed — e.g. the Quick Action sheet's "Go to artist" opened on top of
    // the live library overlay (initialArtistId alone only applies on mount).
    LaunchedEffect(initialArtistNavRequest) {
        val targetId = initialArtistId ?: return@LaunchedEffect
        if (initialArtistNavRequest == 0 || activeArtistId == targetId) return@LaunchedEffect
        if (!NetworkStatus.isOnline(context)) return@LaunchedEffect

        // Close whatever is currently open and show the requested artist.
        activePlaylistId = null
        playlistSongs = emptyList()
        activePlaylistIsLocal = false
        activePlaylistOpenedFromArtist = false
        activePlaylistHeader = "Playlist View"
        isSearchActive = false
        searchQuery = ""
        closeAuthorDetail()
        activeArtistId = null
        artistTopSongs = emptyList()
        artistAllSongs = emptyList()
        artistSections = emptyList()
        isArtistAllSongsVisible = false
        activeArtistSubscribers = null
        activeArtistRawItem = null
        activeArtistRadioEndpoint = null
        activeArtistMoreEndpoint = null
        activeArtistName = initialArtistName ?: activeArtistName
        activeArtistThumbnail = initialArtistThumbnail
        activeArtistId = targetId
    }

    // Reload the open playlist after MainActivity reports a successful song removal.
    LaunchedEffect(playlistContentVersion) {
        if (playlistContentVersion > 0) playlistsRefreshTrigger++
    }

    // Generated, non-editable Downloads playlist. It is derived from the live
    // DownloadManager state so it never needs to be stored in the grid cache.
    val gridItemsWithDownloads = remember(gridItems, downloadsVersion) {
        val gridAccount = SessionManager.getCachedAccountInfo(context)
        val downloadsItem = LibraryGridItem(
            id = DownloadManager.DOWNLOADS_PLAYLIST_ID,
            title = "Downloads",
            subtitle = DownloadManager.songCountText(context),
            thumbnailUrl = DownloadManager.firstThumbnail(context),
            authorName = "You",
            authorAvatarUrl = gridAccount?.thumbnailUrl,
            isArtist = false,
            isLocal = false
        )
        val likedItem = gridItems.firstOrNull { it.isLiked }
        val rest = gridItems.filterNot { it.isLiked }
        buildList {
            // Downloads is always first — even ahead of Liked.
            add(downloadsItem)
            likedItem?.let { add(it) }
            addAll(rest)
        }
    }

    // Filter and sorting derived states
    val filteredGridItems = remember(gridItemsWithDownloads, searchQuery) {
        if (searchQuery.isBlank()) gridItemsWithDownloads
        else gridItemsWithDownloads.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
            it.subtitle.contains(searchQuery, ignoreCase = true)
        }
    }

    val sortedGridItems = remember(filteredGridItems, sortBy, sortAscending) {
        // Downloads and Liked are both pinned: Downloads first, then Liked.
        // Everything else follows the selected sort order.
        val downloadsItem = filteredGridItems.firstOrNull {
            it.id == DownloadManager.DOWNLOADS_PLAYLIST_ID
        }
        val likedItem = filteredGridItems.firstOrNull { it.isLiked }
        val restOfItems = filteredGridItems.filter {
            !it.isLiked && it.id != DownloadManager.DOWNLOADS_PLAYLIST_ID
        }

        val sortedRest = when (sortBy) {
            "Name" -> restOfItems.sortedBy { it.title.lowercase() }
            "Date updated" -> restOfItems.sortedBy { it.id }
            else -> restOfItems // Date added (original list order)
        }

        buildList {
            downloadsItem?.let { add(it) }
            likedItem?.let { add(it) }
            addAll(if (sortAscending) sortedRest else sortedRest.reversed())
        }
    }

    // Library tab filter (All / Playlists / Artists)
    val tabFilteredGridItems = remember(sortedGridItems, libraryFilter) {
        when (libraryFilter) {
            "Playlists" -> sortedGridItems.filter { !it.isArtist }
            "Artists" -> sortedGridItems.filter { it.isArtist }
            else -> sortedGridItems
        }
    }

    val filteredSongs = remember(playlistSongs, searchQuery) {
        if (searchQuery.isBlank()) playlistSongs
        else playlistSongs.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
            it.artists.any { artist -> artist.name.contains(searchQuery, ignoreCase = true) }
        }
    }

    val sortedSongs = remember(filteredSongs, sortBy, sortAscending, activePlaylistId, activePlaylistIsLiked, activePlaylistRawItem) {
        val sorted = when (sortBy) {
            "Name" -> filteredSongs.sortedBy { it.title.lowercase() }
            "Date updated" -> filteredSongs.sortedBy { it.id }
            else -> filteredSongs // Date added (as fetched)
        }
        val isLikedPlaylist = activePlaylistId == "LM" || activePlaylistIsLiked
        val isAlbumRelease = activePlaylistRawItem is AlbumItem
        when {
            // Album / single / EP tracklists are positional — never reorder them, so the
            // release plays back in its official track order when opened from a shelf.
            isAlbumRelease && sortBy == "Date added" -> sorted
            isLikedPlaylist && sortBy == "Date added" -> if (sortAscending) sorted.reversed() else sorted
            else -> if (sortAscending) sorted else sorted.reversed()
        }
    }

    // Navigation depth per view mode. A playlist/album detail opened from an artist
    // page's release shelf is one level *deeper* than the artist page, which is what
    // makes it render on top of the artist page instead of behind it.
    val modeDepth: (PlaylistsViewMode) -> Int = { m ->
        when (m) {
            PlaylistsViewMode.LIBRARY_GRID -> 0
            PlaylistsViewMode.AUTHOR_DETAIL -> 1
            PlaylistsViewMode.PLAYLIST_DETAIL ->
                if (activePlaylistOpenedFromArtist || activeAuthorKey != null) 2 else 1
            PlaylistsViewMode.ARTIST_DETAIL -> if (activeAuthorKey != null) 2 else 1
            PlaylistsViewMode.ARTIST_ALL_SONGS -> if (activeAuthorKey != null) 3 else 2
        }
    }

    val currentMode = when {
        isArtistAllSongsVisible && activeArtistId != null -> PlaylistsViewMode.ARTIST_ALL_SONGS
        // A release opened from an artist shelf must win over the artist page beneath it,
        // otherwise the artist page keeps the foreground and the album opens "behind" it.
        activePlaylistId != null -> PlaylistsViewMode.PLAYLIST_DETAIL
        activeArtistId != null -> PlaylistsViewMode.ARTIST_DETAIL
        activeAuthorKey != null -> PlaylistsViewMode.AUTHOR_DETAIL
        else -> PlaylistsViewMode.LIBRARY_GRID
    }

    AnimatedContent(
        targetState = currentMode,
        transitionSpec = {
            if (modeDepth(targetState) > modeDepth(initialState)) {
                slideInHorizontally(animationSpec = tween(300)) { width -> width } togetherWith
                        slideOutHorizontally(animationSpec = tween(300)) { width -> -width }
            } else {
                slideInHorizontally(animationSpec = tween(300)) { width -> -width } togetherWith
                        slideOutHorizontally(animationSpec = tween(300)) { width -> width }
            }
        },
        label = "ScreenTransition",
        modifier = modifier.fillMaxSize()
    ) { mode ->
        when (mode) {
            PlaylistsViewMode.ARTIST_ALL_SONGS -> {
                ArtistAllSongsScreen(
                    artistName = activeArtistName,
                    songs = artistAllSongs,
                    isLoading = isArtistAllSongsLoading,
                    onBack = {
                        playSoundAndHaptic()
                        isArtistAllSongsVisible = false
                    },
                    onPlaySong = { song ->
                        playSoundAndHaptic()
                        if (onPlaySong != null) {
                            onPlaySong(song)
                        } else {
                            val idx = artistAllSongs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                            onPlayPlaylist(activeArtistName, artistAllSongs, idx)
                        }
                        onNavigate(AppScreen.RADIO)
                    },
                    onSongLongPress = onSongLongPress,
                    onPlayNextSong = onPlayNextSong,
                    onAddToQueueSong = onAddToQueueSong
                )
            }

            PlaylistsViewMode.ARTIST_DETAIL -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    playSoundAndHaptic()
                                    activeArtistId = null
                                    artistTopSongs = emptyList()
                                    artistAllSongs = emptyList()
                                    artistSections = emptyList()
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(textColor, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowBack,
                                    contentDescription = "Back",
                                    tint = backgroundColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Text(
                                text = "Artist View",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = textColor
                            )
                        }

                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = { handleRefresh() },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(
                                state = artistDetailListState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                contentPadding = PaddingValues(bottom = 96.dp)
                            ) {
                                item {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(180.dp)
                                                .clip(CircleShape)
                                                .background(textColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!activeArtistThumbnail.isNullOrEmpty()) {
                                                AsyncImage(
                                                    model = activeArtistThumbnail,
                                                    contentDescription = activeArtistName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.AccountCircle,
                                                    contentDescription = "Artist",
                                                    tint = backgroundColor,
                                                    modifier = Modifier.size(80.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(16.dp))

                                        Text(
                                            text = activeArtistName,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = textColor,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        )

                                        Text(
                                            text = activeArtistSubscribers ?: "Artist",
                                            fontSize = 14.sp,
                                            color = Color.Gray,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
                                        )

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    playSoundAndHaptic()
                                                    if (artistTopSongs.isNotEmpty()) {
                                                        onPlayPlaylist(activeArtistName, artistTopSongs, 0)
                                                        onNavigate(AppScreen.RADIO)
                                                    }
                                                },
                                                shape = RoundedCornerShape(30.dp),
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = textColor,
                                                    contentColor = backgroundColor
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(60.dp)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Play", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }

                                            Button(
                                                onClick = {
                                                    playSoundAndHaptic()
                                                    if (artistTopSongs.isNotEmpty()) {
                                                        if (onPlaySong != null) {
                                                            onPlaySong(artistTopSongs.first())
                                                        } else {
                                                            onPlayPlaylist(activeArtistName, artistTopSongs, 0)
                                                        }
                                                        onNavigate(AppScreen.RADIO)
                                                    }
                                                },
                                                shape = RoundedCornerShape(30.dp),
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color.Gray.copy(alpha = 0.2f),
                                                    contentColor = textColor
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(60.dp)
                                            ) {
                                                Icon(Icons.Default.Radio, contentDescription = "Start radio", modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Start radio", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(24.dp))

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Top songs",
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = textColor
                                            )

                                            val isDarkTheme = MaterialTheme.colorScheme.background == Color.Black
                                            val showAllBgColor = if (isDarkTheme) Color(0xFF16161A) else Color(0xFFF2F2F5)
                                            val showAllTextColor = if (isDarkTheme) Color.White else Color.Black
                                            val showAllBorderColor = if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)

                                            Box(
                                                modifier = Modifier
                                                    .shadow(elevation = 6.dp, shape = CircleShape)
                                                    .clip(CircleShape)
                                                    .background(showAllBgColor)
                                                    .border(1.dp, showAllBorderColor, CircleShape)
                                                    .clickable {
                                                        playSoundAndHaptic()
                                                        isArtistAllSongsVisible = true
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "Show all",
                                                    color = showAllTextColor,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                if (isArtistSongsLoading) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(180.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(color = textColor)
                                        }
                                    }
                                } else if (artistTopSongs.isEmpty()) {
                                    item {
                                        Text(
                                            text = "No songs found for this artist.",
                                            color = Color.Gray,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 24.dp)
                                        )
                                    }
                                } else {
                                    itemsIndexed(artistTopSongs.take(10)) { index, song ->
                                        SwipeQueueContainer(
                                            onPlayNext = { onPlayNextSong(song) },
                                            onAddToQueue = { onAddToQueueSong(song) }
                                        ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .combinedClickable(
                                                    onClick = {
                                                        playSoundAndHaptic()
                                                        onPlayPlaylist(activeArtistName, artistTopSongs, index)
                                                        onNavigate(AppScreen.RADIO)
                                                    },
                                                    onLongClick = {
                                                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                        onSongLongPress(song)
                                                    }
                                                )
                                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color.Gray.copy(alpha = 0.2f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (!song.thumbnail.isNullOrEmpty()) {
                                                    AsyncImage(
                                                        model = song.thumbnail,
                                                        contentDescription = song.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Text("🎵", fontSize = 18.sp)
                                                }
                                            }

                                            Spacer(modifier = Modifier.width(16.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = song.title,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Normal,
                                                    color = textColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = song.artists.joinToString(", ") { it.name },
                                                    fontSize = 13.sp,
                                                    color = Color.Gray,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(6.dp))

                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                        onSongLongPress(song)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "More options",
                                                    tint = textColor.copy(alpha = 0.55f),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        }
                                    }
                                }

                                // Release shelves (Albums, Singles & EPs, etc.) below Top songs
                                artistSections.forEach { section ->
                                    val releaseItems = section.items.filterIsInstance<AlbumItem>()
                                    if (releaseItems.isNotEmpty()) {
                                        item(key = "artist_section_${section.title}") {
                                            Text(
                                                text = section.title,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = textColor,
                                                modifier = Modifier.padding(top = 24.dp, bottom = 12.dp)
                                            )
                                        }
                                        item(key = "artist_section_row_${section.title}") {
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                items(releaseItems, key = { it.browseId }) { release ->
                                                    val isReleaseLoading = loadingReleaseId == release.id
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier
                                                            .width(124.dp)
                                                            .clickable { openArtistRelease(release, section.title) }
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(124.dp)
                                                                .clip(RoundedCornerShape(16.dp))
                                                                .background(Color.Gray.copy(alpha = 0.2f))
                                                        ) {
                                                            AsyncImage(
                                                                model = release.thumbnail,
                                                                contentDescription = release.title,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize()
                                                            )

                                                            // Quick play badge — starts the release directly
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .padding(6.dp)
                                                                    .size(34.dp)
                                                                    .shadow(elevation = 6.dp, shape = CircleShape)
                                                                    .clip(CircleShape)
                                                                    .background(Color(0xFFFF0000))
                                                                    .clickable(enabled = loadingReleaseId == null) {
                                                                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                                                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                                        playArtistRelease(release)
                                                                    },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                if (isReleaseLoading) {
                                                                    CircularProgressIndicator(
                                                                        color = Color.White,
                                                                        strokeWidth = 2.dp,
                                                                        modifier = Modifier.size(18.dp)
                                                                    )
                                                                } else {
                                                                    Icon(
                                                                        imageVector = Icons.Default.PlayArrow,
                                                                        contentDescription = "Play ${release.title}",
                                                                        tint = Color.White,
                                                                        modifier = Modifier.size(20.dp)
                                                                    )
                                                                }
                                                            }
                                                        }

                                                        Spacer(modifier = Modifier.height(6.dp))

                                                        Text(
                                                            text = release.title,
                                                            color = textColor,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = 13.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            textAlign = TextAlign.Center
                                                        )
                                                        Text(
                                                            text = release.year?.toString() ?: "Album",
                                                            color = Color.Gray,
                                                            fontSize = 11.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            textAlign = TextAlign.Center
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            PlaylistsViewMode.AUTHOR_DETAIL -> {
                AuthorDetailContent(
                    authorName = activeAuthorName,
                    authorSubtitle = activeAuthorSubtitle,
                    avatarUrl = activeAuthorAvatarUrl,
                    isSelf = activeAuthorIsSelf,
                    playlists = authorPlaylists,
                    artists = authorArtists,
                    isLoading = isAuthorLoading,
                    errorMessage = authorLoadError,
                    listState = authorDetailListState,
                    isRefreshing = isRefreshing,
                    onRefresh = { handleRefresh() },
                    onBack = {
                        playSoundAndHaptic()
                        closeAuthorDetail()
                    },
                    onPlaylistClick = openAuthorPlaylist,
                    onArtistClick = openAuthorArtist
                )
            }

            PlaylistsViewMode.PLAYLIST_DETAIL -> {
                // Ownership of the open playlist: drives the per-song "Remove song"
                // quick action (owned playlists only — created in-app or the user's own).
                // The loaded page's editable header is authoritative when present.
                val cachedAccountName = remember(context) { SessionManager.getCachedAccountInfo(context)?.name }
                val isDownloadsPlaylist = DownloadManager.isDownloadsPlaylist(activePlaylistId)
                val isUserOwnedPlaylist = !isDownloadsPlaylist &&
                    (activePlaylistIsLocal ||
                    (isOnline &&
                    activePlaylistId != null &&
                    activePlaylistId != "LM" &&
                    !activePlaylistIsLiked &&
                    (when (val raw = activePlaylistRawItem) {
                        is AlbumItem -> false
                        is ArtistItem -> false
                        else -> activePlaylistEditable == true ||
                            (activePlaylistEditable == null &&
                                (raw == null || (raw as? PlaylistItem)?.let { p ->
                                    p.isEditable || p.author?.name == cachedAccountName
                                } == true))
                    })))

                // Bulk playlist download progress (drives the ⋮ menu label).
                var isDownloadingPlaylist by remember(activePlaylistId) { mutableStateOf(false) }
                var playlistDownloadProgress by remember(activePlaylistId) {
                    mutableStateOf<String?>(null)
                }

                // Offline: only downloaded songs are playable. Every other row is
                // greyed out (and cannot start playback), which keeps the
                // last-known tracklist visible as a Library footprint.
                val unavailableOfflineIds = remember(sortedSongs, isOnline, downloadedSongIds) {
                    if (isOnline) emptySet()
                    else sortedSongs
                        .map { it.id.substringBefore('#') }
                        .filterNot { it in downloadedSongIds }
                        .toSet()
                }
                val playableSongs = remember(sortedSongs, isOnline, downloadedSongIds) {
                    if (isOnline) sortedSongs
                    else sortedSongs.filter { it.id.substringBefore('#') in downloadedSongIds }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                    ) {
                        if (isSearchActive) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        playSoundAndHaptic()
                                        isSearchActive = false
                                        searchQuery = ""
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(textColor, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowBack,
                                        contentDescription = "Back",
                                        tint = backgroundColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                TextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search songs...", color = textColor.copy(alpha = 0.5f)) },
                                    singleLine = true,
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = textColor,
                                        unfocusedIndicatorColor = textColor.copy(alpha = 0.5f),
                                        focusedTextColor = textColor,
                                        unfocusedTextColor = textColor
                                    ),
                                    shape = RoundedCornerShape(30.dp),
                                    modifier = Modifier.weight(1f).height(60.dp)
                                )

                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            playSoundAndHaptic()
                                            searchQuery = ""
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Clear",
                                            tint = textColor
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        playSoundAndHaptic()
                                        exitPlaylistDetail()
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(textColor, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowBack,
                                        contentDescription = "Back",
                                        tint = backgroundColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Text(
                                    text = activePlaylistHeader,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = textColor
                                )

                                Spacer(modifier = Modifier.weight(1f))

                                IconButton(
                                    onClick = {
                                        playSoundAndHaptic()
                                        isSearchActive = true
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search",
                                        tint = textColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = { handleRefresh() },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                contentPadding = PaddingValues(bottom = 96.dp)
                            ) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(180.dp)
                                            .clip(RoundedCornerShape(32.dp))
                                            .background(
                                                color = when {
                                                    activePlaylistIsLiked -> Color(0xFFFF0000)
                                                    isDownloadsPlaylist -> Color(0xFF6E6E73)
                                                    else -> textColor
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isDownloadsPlaylist) {
                                            // Same stable grey Downloads cover as the grid.
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = "Downloads",
                                                tint = Color.White,
                                                modifier = Modifier.size(76.dp)
                                            )
                                        } else if (activePlaylistIsLiked) {
                                            Icon(
                                                imageVector = Icons.Default.Favorite,
                                                contentDescription = "Heart",
                                                tint = Color.White,
                                                modifier = Modifier.size(76.dp)
                                            )
                                        } else if (!activePlaylistThumbnail.isNullOrEmpty()) {
                                            AsyncImage(
                                                model = activePlaylistThumbnail,
                                                contentDescription = activePlaylistName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    // Whether the open detail is a real playlist the user may
                                    // rename (not the auto "Liked" playlist, not albums).
                                    val canRenamePlaylist = activePlaylistId != null &&
                                        activePlaylistId != "LM" &&
                                        !activePlaylistIsLiked &&
                                        !isDownloadsPlaylist &&
                                        activePlaylistRawItem !is AlbumItem &&
                                        (activePlaylistIsLocal || (isOnline && activePlaylistRawItem !is ArtistItem))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    ) {
                                        Text(
                                            text = activePlaylistName,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = textColor,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .clickable(enabled = canRenamePlaylist) {
                                                    playSoundAndHaptic()
                                                    renameDraft = activePlaylistName
                                                    showRenameDialog = true
                                                }
                                        )

                                        if (canRenamePlaylist) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "Rename playlist",
                                                tint = Color.Gray,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clickable {
                                                        playSoundAndHaptic()
                                                        renameDraft = activePlaylistName
                                                        showRenameDialog = true
                                                    }
                                            )
                                        }
                                    }

                                    val accountInfo = remember(context) { SessionManager.getCachedAccountInfo(context) }
                                    val isLikedPlaylist = activePlaylistIsLiked || activePlaylistId == "LM"
                                    val isOwnAuthor = isLikedPlaylist ||
                                        activePlaylistIsLocal ||
                                        isDownloadsPlaylist ||
                                        activePlaylistEditable == true ||
                                        activePlaylistAuthorName == "You" ||
                                        (accountInfo?.name != null && activePlaylistAuthorName == accountInfo.name)
                                    val authorName = if (isLikedPlaylist) accountInfo?.name ?: "You" else activePlaylistAuthorName ?: "TuneSpark"
                                    val authorAvatarUrl = if (isOwnAuthor) {
                                        accountInfo?.thumbnailUrl ?: activePlaylistAuthorAvatarUrl
                                    } else {
                                        activePlaylistAuthorAvatarUrl
                                    }
                                    val profileAuthorName = if (isOwnAuthor) {
                                        accountInfo?.name?.takeIf { it.isNotBlank() } ?: "You"
                                    } else {
                                        authorName
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .padding(top = 4.dp, bottom = 20.dp)
                                            .clip(RoundedCornerShape(30.dp))
                                            .clickable {
                                                playSoundAndHaptic()
                                                openAuthorDetail(
                                                    profileAuthorName,
                                                    authorAvatarUrl,
                                                    if (isOwnAuthor) null else activePlaylistAuthorId,
                                                    isOwnAuthor
                                                )
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Gray.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!authorAvatarUrl.isNullOrEmpty()) {
                                                AsyncImage(
                                                    model = authorAvatarUrl,
                                                    contentDescription = "Author Avatar",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Text(
                                                    text = if (authorName.isNotEmpty()) authorName.take(1).uppercase() else "T",
                                                    color = textColor,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Text(
                                            text = "By $authorName • ${sortedSongs.size} songs",
                                            fontSize = 14.sp,
                                            color = Color.Gray,
                                            textAlign = TextAlign.Center
                                        )

                                        Spacer(modifier = Modifier.width(2.dp))

                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = "Open $authorName's profile",
                                            tint = Color.Gray,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    // Local playlists get a small "Local playlist" tag in
                                    // the detail view (kept out of the grid to save space).
                                    if (activePlaylistIsLocal) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(Color.Gray.copy(alpha = 0.15f))
                                                .border(1.dp, textColor.copy(alpha = 0.15f), CircleShape)
                                                .padding(horizontal = 12.dp, vertical = 5.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.QueueMusic,
                                                    contentDescription = null,
                                                    tint = textColor.copy(alpha = 0.7f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Local playlist",
                                                    color = textColor.copy(alpha = 0.7f),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))
                                    }

                                    // The generated Downloads playlist is never editable;
                                    // a small tag makes that clear.
                                    if (isDownloadsPlaylist) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(Color.Gray.copy(alpha = 0.15f))
                                                .border(1.dp, textColor.copy(alpha = 0.15f), CircleShape)
                                                .padding(horizontal = 12.dp, vertical = 5.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.Download,
                                                    contentDescription = null,
                                                    tint = textColor.copy(alpha = 0.7f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Downloaded songs",
                                                    color = textColor.copy(alpha = 0.7f),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                    ) {
                                        val isSaved = remember(activePlaylistId, gridItemsWithDownloads) {
                                            activePlaylistId == "LM" || activePlaylistIsLiked ||
                                                activePlaylistId == DownloadManager.DOWNLOADS_PLAYLIST_ID ||
                                                gridItemsWithDownloads.any { it.id == activePlaylistId }
                                        }
                                        val showSaveOption = activePlaylistId != null &&
                                            activePlaylistId != "LM" &&
                                            !isDownloadsPlaylist &&
                                            !isSaved &&
                                            !isLocallySaved

                                        Button(
                                            onClick = {
                                                playSoundAndHaptic()
                                                if (playableSongs.isNotEmpty()) {
                                                    onPlayPlaylist(activePlaylistName, playableSongs, 0)
                                                    onNavigate(AppScreen.RADIO)
                                                } else if (!isOnline) {
                                                    Toast.makeText(
                                                        context,
                                                        "No downloaded songs in this playlist",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            shape = RoundedCornerShape(30.dp),
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = textColor,
                                                contentColor = backgroundColor
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(60.dp)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Play", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }

                                        Button(
                                            onClick = {
                                                playSoundAndHaptic()
                                                if (playableSongs.isNotEmpty()) {
                                                    val shuffled = playableSongs.shuffled()
                                                    onPlayPlaylist(activePlaylistName, shuffled, 0)
                                                    onNavigate(AppScreen.RADIO)
                                                } else if (!isOnline) {
                                                    Toast.makeText(
                                                        context,
                                                        "No downloaded songs in this playlist",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            shape = RoundedCornerShape(30.dp),
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.Gray.copy(alpha = 0.2f),
                                                contentColor = textColor
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(60.dp)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = "Shuffle", modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Shuffle", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }

                                        val currentActiveId = activePlaylistId
                                        // The generated Downloads playlist has no
                                        // editable/manage actions, so it has no ⋮ menu.
                                        if (currentActiveId != null && !isDownloadsPlaylist) {
                                            var menuExpanded by remember { mutableStateOf(false) }
                                            Box {
                                                IconButton(
                                                    onClick = {
                                                        playSoundAndHaptic()
                                                        menuExpanded = true
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Gray.copy(alpha = 0.2f))
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.MoreVert,
                                                        contentDescription = "More options",
                                                        tint = textColor,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }

                                                DropdownMenu(
                                                    expanded = menuExpanded,
                                                    onDismissRequest = { menuExpanded = false },
                                                    modifier = Modifier
                                                        .background(backgroundColor)
                                                        .border(1.dp, textColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                                ) {
                                                    if (showSaveOption) {
                                                        DropdownMenuItem(
                                                            text = { Text("Save to library", color = textColor) },
                                                            leadingIcon = { Icon(Icons.Default.PlaylistAdd, contentDescription = "Save", tint = textColor) },
                                                            onClick = {
                                                                playSoundAndHaptic()
                                                                menuExpanded = false
                                                                showSaveDialog = true
                                                            }
                                                        )
                                                    } else if (!activePlaylistIsLocal && !isDownloadsPlaylist) {
                                                        // (Local playlists are never saved to the account,
                                                        // so the "Already saved" row is skipped for them.)
                                                        DropdownMenuItem(
                                                            text = { Text("Already saved", color = textColor.copy(alpha = 0.5f)) },
                                                            leadingIcon = { Icon(Icons.Default.Favorite, contentDescription = "Saved", tint = textColor.copy(alpha = 0.5f)) },
                                                            enabled = false,
                                                            onClick = {}
                                                        )
                                                    }

                                                    // Rename — only for real playlists the user owns
                                                    // (never Liked, Downloads, albums, or artist views).
                                                    if (canRenamePlaylist) {
                                                        DropdownMenuItem(
                                                            text = { Text("Rename", color = textColor) },
                                                            leadingIcon = {
                                                                Icon(
                                                                    Icons.Default.Edit,
                                                                    contentDescription = "Rename playlist",
                                                                    tint = textColor
                                                                )
                                                            },
                                                            onClick = {
                                                                playSoundAndHaptic()
                                                                menuExpanded = false
                                                                renameDraft = activePlaylistName
                                                                showRenameDialog = true
                                                            }
                                                        )
                                                    }

                                                    // Share — public YouTube playlists share a link; local,
                                                    // Liked, and generated views share their song list as text.
                                                    DropdownMenuItem(
                                                        text = { Text("Share", color = textColor) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.Share,
                                                                contentDescription = "Share playlist",
                                                                tint = textColor
                                                            )
                                                        },
                                                        onClick = {
                                                            playSoundAndHaptic()
                                                            menuExpanded = false
                                                            val name = activePlaylistName.ifBlank { "Playlist" }
                                                            val pid = activePlaylistId
                                                            val isLocalPlaylist = activePlaylistIsLocal ||
                                                                (pid != null && LocalPlaylistManager.isLocalPlaylistId(pid))
                                                            val canShareLink = pid != null &&
                                                                !isLocalPlaylist &&
                                                                !isLikedPlaylist &&
                                                                activePlaylistRawItem !is ArtistItem
                                                            val shareText = if (canShareLink) {
                                                                "$name\nhttps://music.youtube.com/playlist?list=$pid"
                                                            } else {
                                                                buildString {
                                                                    append(name)
                                                                    sortedSongs.forEach { song ->
                                                                        append("\n• ")
                                                                        append(song.title)
                                                                        val artists = song.artists.joinToString(", ") { it.name }
                                                                        if (artists.isNotBlank()) append(" - $artists")
                                                                    }
                                                                }
                                                            }
                                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                                type = "text/plain"
                                                                putExtra(Intent.EXTRA_SUBJECT, name)
                                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                                            }
                                                            context.startActivity(
                                                                Intent.createChooser(sendIntent, "Share playlist")
                                                            )
                                                        }
                                                    )

                                                    // Add to queue — appends every playable song in the
                                                    // playlist to the current queue.
                                                    DropdownMenuItem(
                                                        text = { Text("Add to queue", color = textColor) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.QueueMusic,
                                                                contentDescription = "Add playlist to queue",
                                                                tint = textColor
                                                            )
                                                        },
                                                        enabled = playableSongs.isNotEmpty(),
                                                        onClick = {
                                                            playSoundAndHaptic()
                                                            menuExpanded = false
                                                            onAddPlaylistToQueue(activePlaylistName, playableSongs)
                                                        }
                                                    )

                                                    // Download every song in this playlist to the device.
                                                    // The generated Downloads playlist is already local,
                                                    // so it never offers this action.
                                                    if (!isDownloadsPlaylist) {
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    text = if (isDownloadingPlaylist) {
                                                                        "Downloading ${playlistDownloadProgress ?: ""}…"
                                                                    } else {
                                                                        "Download"
                                                                    },
                                                                    color = textColor
                                                                )
                                                            },
                                                            leadingIcon = {
                                                                Icon(
                                                                    Icons.Default.Download,
                                                                    contentDescription = "Download playlist",
                                                                    tint = textColor
                                                                )
                                                            },
                                                            enabled = !isDownloadingPlaylist && sortedSongs.isNotEmpty(),
                                                            onClick = {
                                                                playSoundAndHaptic()
                                                                menuExpanded = false
                                                                if (!NetworkStatus.isOnline(context)) {
                                                                    Toast.makeText(
                                                                        context,
                                                                        "Connect to the internet to download",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                    return@DropdownMenuItem
                                                                }
                                                                val songsToDownload = sortedSongs
                                                                val total = songsToDownload.size
                                                                isDownloadingPlaylist = true
                                                                playlistDownloadProgress = "0/$total"
                                                                coroutineScope.launch {
                                                                    val success = DownloadManager.downloadSongs(
                                                                        context,
                                                                        songsToDownload
                                                                    ) { completed, count ->
                                                                        playlistDownloadProgress = "$completed/$count"
                                                                    }
                                                                    isDownloadingPlaylist = false
                                                                    playlistDownloadProgress = null
                                                                    if (success > 0) onDownloadsChanged()
                                                                    Toast.makeText(
                                                                        context,
                                                                        if (success > 0) {
                                                                            "Downloaded $success of $total songs"
                                                                        } else {
                                                                            "Couldn't download songs"
                                                                        },
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                }
                                                            }
                                                        )
                                                    }

                                                    // Delete playlist — only for real playlists (never the
                                                    // auto "Liked" playlist, albums, or artist views).
                                                    // The server rejects playlists the user doesn't own.
                                                    val canDeletePlaylist = canRenamePlaylist &&
                                                        activePlaylistRawItem !is ArtistItem

                                                    if (canDeletePlaylist) {
                                                        DropdownMenuItem(
                                                            text = { Text("Delete playlist", color = Color(0xFFFF0000)) },
                                                            leadingIcon = {
                                                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFFF0000))
                                                            },
                                                            onClick = {
                                                                playSoundAndHaptic()
                                                                menuExpanded = false
                                                                showDeleteConfirmDialog = true
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(20.dp))
                                }
                            }

                            if (isSongsLoading) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = textColor)
                                    }
                                }
                            } else if (sortedSongs.isEmpty()) {
                                item {
                                    Text(
                                        text = "No songs found in this playlist.",
                                        color = Color.Gray,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 24.dp)
                                    )
                                }
                            } else {
                                items(sortedSongs) { song ->
                                    val isUnavailableOffline =
                                        song.id.substringBefore('#') in unavailableOfflineIds
                                    val playIndex = playableSongs.indexOfFirst { it.id == song.id }
                                    // Owned playlists get the playlist-aware variant so the
                                    // Quick Action sheet can offer "Remove song" for this list.
                                    val songQuickActions: (SongItem) -> Unit = { s ->
                                        val ownedPlaylistId = activePlaylistId
                                        if (isUserOwnedPlaylist && ownedPlaylistId != null && onPlaylistSongLongPress != null) {
                                            onPlaylistSongLongPress(ownedPlaylistId, activePlaylistName, s)
                                        } else {
                                            onSongLongPress(s)
                                        }
                                    }
                                    SwipeQueueContainer(
                                        onPlayNext = {
                                            if (!isUnavailableOffline) onPlayNextSong(song)
                                        },
                                        onAddToQueue = {
                                            if (!isUnavailableOffline) onAddToQueueSong(song)
                                        }
                                    ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(if (isUnavailableOffline) 0.4f else 1f)
                                            .combinedClickable(
                                                enabled = !isUnavailableOffline,
                                                onClick = {
                                                    playSoundAndHaptic()
                                                    if (playIndex >= 0) {
                                                        onPlayPlaylist(activePlaylistName, playableSongs, playIndex)
                                                        onNavigate(AppScreen.RADIO)
                                                    }
                                                },
                                                onLongClick = {
                                                    audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                    songQuickActions(song)
                                                }
                                            )
                                            .padding(vertical = 10.dp, horizontal = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color.Gray.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!song.thumbnail.isNullOrEmpty()) {
                                                AsyncImage(
                                                    model = song.thumbnail,
                                                    contentDescription = song.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Text("🎵", fontSize = 18.sp)
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(16.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.title,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Normal,
                                                color = textColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = song.artists.joinToString(", ") { it.name },
                                                fontSize = 13.sp,
                                                color = Color.Gray,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(6.dp))

                                        // Minimal three-dot quick action button
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = !isUnavailableOffline) {
                                                    audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                    songQuickActions(song)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.MoreVert,
                                                contentDescription = "More options",
                                                tint = textColor.copy(alpha = 0.55f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }

            PlaylistsViewMode.LIBRARY_GRID -> {
                // ── GRID VIEW (available signed in AND signed out) ────────────────
                Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(backgroundColor)
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 0.dp)
                    ) {
                        if (isSearchActive) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        playSoundAndHaptic()
                                        isSearchActive = false
                                        searchQuery = ""
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(textColor, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowBack,
                                        contentDescription = "Back",
                                        tint = backgroundColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                TextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search playlists...", color = textColor.copy(alpha = 0.5f)) },
                                    singleLine = true,
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = textColor,
                                        unfocusedIndicatorColor = textColor.copy(alpha = 0.5f),
                                        focusedTextColor = textColor,
                                        unfocusedTextColor = textColor
                                    ),
                                    shape = RoundedCornerShape(30.dp),
                                    modifier = Modifier.weight(1f).height(60.dp)
                                )

                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            playSoundAndHaptic()
                                            searchQuery = ""
                                        }
                                    ) {
                                        Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear", tint = textColor)
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.clickable {
                                                playSoundAndHaptic()
                                                sortMenuExpanded = true
                                            }
                                        ) {
                                            Text(text = sortBy, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (sortAscending) "↑" else "↓",
                                            color = textColor,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clickable {
                                                    playSoundAndHaptic()
                                                    val newVal = !sortAscending
                                                    sortAscending = newVal
                                                    sharedPrefs.edit().putBoolean("sort_ascending", newVal).apply()
                                                }
                                                .padding(horizontal = 4.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = sortMenuExpanded,
                                        onDismissRequest = { sortMenuExpanded = false },
                                        modifier = Modifier.background(backgroundColor).border(1.dp, textColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                    ) {
                                        listOf("Date added", "Name", "Date updated").forEach { param ->
                                            DropdownMenuItem(
                                                text = { Text(param, color = textColor, fontWeight = if (sortBy == param) FontWeight.Bold else FontWeight.Normal) },
                                                onClick = {
                                                    playSoundAndHaptic()
                                                    sortBy = param
                                                    sharedPrefs.edit().putString("sort_by", param).apply()
                                                    sortMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        playSoundAndHaptic()
                                        isSearchActive = true
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Search, contentDescription = "Search", tint = textColor, modifier = Modifier.size(24.dp))
                                }
                            }
                        }

                        // Library filter pills (All / Playlists / Artists — Artists needs an account)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val isPillDarkTheme = backgroundColor == Color.Black
                            val libraryTabs = if (isUserSignedIn) listOf("All", "Playlists", "Artists") else listOf("All", "Playlists")
                            libraryTabs.forEach { tab ->
                                val isSelected = libraryFilter == tab
                                Box(
                                    modifier = Modifier
                                        // Shadow only when selected: unselected pills used to keep
                                        // the shadow behind a translucent background, which made it
                                        // look like it was "leaking" around the pill on the light theme.
                                        .then(if (isSelected) Modifier.shadow(elevation = 4.dp, shape = CircleShape) else Modifier)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) Color(0xFFFF0000)
                                            else if (isPillDarkTheme) Color(0xFF16161A) else Color(0xFFF2F2F5)
                                        )
                                        .border(
                                            1.dp,
                                            if (isSelected) Color(0xFFFF0000) else textColor.copy(alpha = 0.2f),
                                            CircleShape
                                        )
                                        .clickable {
                                            playSoundAndHaptic()
                                            libraryFilter = tab
                                        }
                                        .padding(horizontal = 18.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = tab,
                                        color = if (isSelected) Color.White else textColor,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }

                        if (isLoadingGrid && gridItems.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = textColor)
                            }
                        } else {
                            PullToRefreshBox(
                                isRefreshing = isRefreshing,
                                onRefresh = { handleRefresh() },
                                modifier = Modifier.weight(1f)
                            ) {
                                // The grid always renders — signed in, signed out, empty or
                                // not — so the "+" create box is never out of reach.
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    verticalArrangement = Arrangement.spacedBy(24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 96.dp)
                                ) {
                                    // The create box always leads — signed in OR signed out.
                                        if (libraryFilter != "Artists" && searchQuery.isBlank()) {
                                            item(key = "new_playlist_box") {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { openCreateDialog() }
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .aspectRatio(1f)
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(28.dp))
                                                            .background(Color.Gray.copy(alpha = 0.3f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (isCreatingPlaylist) {
                                                            CircularProgressIndicator(
                                                                color = textColor,
                                                                strokeWidth = 3.dp,
                                                                modifier = Modifier.size(36.dp)
                                                            )
                                                        } else {
                                                            Icon(
                                                                imageVector = Icons.Default.Add,
                                                                contentDescription = "New playlist",
                                                                tint = textColor,
                                                                modifier = Modifier.size(44.dp)
                                                            )
                                                        }
                                                    }

                                                    Spacer(modifier = Modifier.height(6.dp))

                                                    Text(text = "New playlist", color = textColor, fontWeight = FontWeight.Medium, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                                    Text(text = "Create playlist", color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                                }
                                            }
                                        }

                                        items(tabFilteredGridItems) { item ->
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        playSoundAndHaptic()
                                                        if (item.isArtist) {
                                                            if (!isOnline) {
                                                                Toast.makeText(
                                                                    context,
                                                                    "Artist pages need an internet connection",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            } else {
                                                                activeArtistId = item.id
                                                                activeArtistName = item.title
                                                                activeArtistThumbnail = item.thumbnailUrl?.toHighResArtistThumbnail()
                                                                activeArtistSubscribers = if (item.subtitle != "Artist") item.subtitle else null
                                                                activeArtistRawItem = item.rawItem as? ArtistItem
                                                            }
                                                        } else {
                                                            activePlaylistId = item.id
                                                            activePlaylistName = item.title
                                                            activePlaylistThumbnail = item.thumbnailUrl
                                                            activePlaylistSongCountText = item.subtitle
                                                            activePlaylistIsLiked = item.isLiked
                                                            activePlaylistIsLocal = item.isLocal
                                                            activePlaylistEditable = null
                                                            activePlaylistRawItem = item.rawItem
                                                            activePlaylistAuthorName = item.authorName
                                                            activePlaylistAuthorAvatarUrl = item.authorAvatarUrl
                                                            activePlaylistAuthorId = (item.rawItem as? PlaylistItem)?.author?.id
                                                            activePlaylistOpenedFromArtist = false
                                                            activePlaylistHeader = "Playlist View"
                                                        }
                                                    }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .aspectRatio(1f)
                                                        .fillMaxWidth()
                                                        .clip(if (item.isArtist) CircleShape else RoundedCornerShape(28.dp))
                                                        .background(
                                                            color = when {
                                                                item.isLiked -> Color(0xFFFF0000)
                                                                item.id == DownloadManager.DOWNLOADS_PLAYLIST_ID -> Color(0xFF6E6E73)
                                                                else -> textColor
                                                            }
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (item.id == DownloadManager.DOWNLOADS_PLAYLIST_ID) {
                                                        // Stable grey Downloads cover — never a
                                                        // changing song thumbnail.
                                                        Icon(
                                                            imageVector = Icons.Default.Download,
                                                            contentDescription = "Downloads",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(44.dp)
                                                        )
                                                    } else if (item.isLiked) {
                                                        Icon(imageVector = Icons.Default.Favorite, contentDescription = "Heart", tint = Color.White, modifier = Modifier.size(44.dp))
                                                    } else if (!item.thumbnailUrl.isNullOrEmpty()) {
                                                        AsyncImage(model = item.thumbnailUrl, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                                    } else if (item.isArtist) {
                                                        Icon(imageVector = Icons.Default.AccountCircle, contentDescription = "Artist", tint = backgroundColor, modifier = Modifier.size(44.dp))
                                                    } else if (item.isLocal) {
                                                        // On-device playlist: musical-note placeholder in a soft gray box.
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .background(Color.Gray.copy(alpha = 0.3f)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(imageVector = Icons.Default.QueueMusic, contentDescription = "Local playlist", tint = textColor, modifier = Modifier.size(44.dp))
                                                        }
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(6.dp))

                                                Text(text = item.title, color = textColor, fontWeight = FontWeight.Medium, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                                Text(text = item.subtitle, color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                            }
                                        }
                                        // Hint when the library (signed in or signed out) is empty.
                                        if (tabFilteredGridItems.isEmpty()) {
                                            item(span = { GridItemSpan(maxLineSpan) }) {
                                                Text(
                                                    text = "No playlists yet — tap the + box above to create your first one.",
                                                    color = Color.Gray,
                                                    fontSize = 14.sp,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 28.dp, bottom = 8.dp)
                                                )
                                            }
                                        }
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Create playlist popup: pick a name AND where the playlist lives ──────
    // Shared with the Quick Action sheet's "Add to playlist" picker.
    CreatePlaylistDialog(
        show = showCreateDialog,
        isSignedIn = isUserSignedIn,
        isCreating = isCreatingPlaylist,
        onDismiss = { showCreateDialog = false },
        onCreate = { name, asLocal -> createPlaylist(name, asLocal) }
    )

    // ── Save playlist popup: save the open playlist locally or to the account ──
    SavePlaylistDialog(
        show = showSaveDialog,
        playlistName = activePlaylistName,
        isSignedIn = isUserSignedIn,
        isSaving = isSavingSave,
        onDismiss = { showSaveDialog = false },
        onSave = { asLocal ->
            showSaveDialog = false
            isSavingSave = true
            coroutineScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    if (asLocal) {
                        runCatching {
                            LocalPlaylistManager.savePlaylistSnapshot(context, activePlaylistName, playlistSongs)
                        }.isSuccess
                    } else {
                        // Albums / singles / EPs are saved through their release
                        // playlist id, plain playlists through their own id.
                        val targetId = (activePlaylistRawItem as? AlbumItem)?.playlistId ?: activePlaylistId
                        targetId != null && YouTube.likePlaylist(targetId, true).isSuccess
                    }
                }
                isSavingSave = false
                if (ok) isLocallySaved = true
                Toast.makeText(
                    context,
                    if (ok) {
                        if (asLocal) "Saved '$activePlaylistName' as a local playlist"
                        else "Saved '$activePlaylistName' to library!"
                    } else "Failed to save playlist.",
                    Toast.LENGTH_SHORT
                ).show()
                if (ok && asLocal) playlistsRefreshTrigger++
            }
        }
    )

    // ── Rename playlist dialog (tapping the playlist name in the detail view) ──
    if (showRenameDialog) {
        // Elevated surface (rounded + hairline border + distinct fill) so the popup
        // contrasts against the app background in BOTH themes — in dark it used to
        // be the exact same pure-black color as the background.
        val isDialogDark = backgroundColor == Color.Black
        AlertDialog(
            onDismissRequest = { if (!isRenamingPlaylist) showRenameDialog = false },
            modifier = Modifier.border(
                1.dp,
                if (isDialogDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f),
                RoundedCornerShape(28.dp)
            ),
            shape = RoundedCornerShape(28.dp),
            containerColor = if (isDialogDark) Color(0xFF1E1E22) else Color(0xFFF2F2F5),
            title = { Text(text = "Rename playlist", color = textColor, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    placeholder = { Text("Playlist name", color = Color.Gray) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFFF0000),
                        unfocusedBorderColor = textColor.copy(alpha = 0.4f),
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        cursorColor = Color(0xFFFF0000)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isRenamingPlaylist,
                    onClick = {
                        playSoundAndHaptic()
                        val pid = activePlaylistId
                        val newName = renameDraft.trim()
                        if (pid == null || pid == "LM" || newName.isEmpty()) return@TextButton
                        isRenamingPlaylist = true
                        coroutineScope.launch {
                            // Local playlists are renamed on-device; YouTube playlists on the account.
                            val renamed = withContext(Dispatchers.IO) {
                                if (LocalPlaylistManager.isLocalPlaylistId(pid)) {
                                    LocalPlaylistManager.renamePlaylist(context, pid, newName)
                                } else {
                                    YouTube.renamePlaylist(pid, newName).isSuccess
                                }
                            }
                            withContext(Dispatchers.Main) {
                                isRenamingPlaylist = false
                                if (renamed) {
                                    showRenameDialog = false
                                    activePlaylistName = newName
                                    // Keep the library grid cell in sync without a refetch.
                                    gridItems = gridItems.map { gridItem ->
                                        if (gridItem.id == pid) gridItem.copy(title = newName) else gridItem
                                    }
                                    Toast.makeText(context, "Playlist renamed", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Couldn't rename playlist", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                ) {
                    Text(text = "Save", color = Color(0xFFFF0000), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!isRenamingPlaylist) showRenameDialog = false }) {
                    Text(text = "Cancel", color = textColor)
                }
            }
        )
    }

    // ── Delete playlist confirmation dialog (⋮ menu → "Delete playlist") ──
    if (showDeleteConfirmDialog) {
        val isDialogDark = backgroundColor == Color.Black
        AlertDialog(
            onDismissRequest = { if (!isDeletingPlaylist) showDeleteConfirmDialog = false },
            modifier = Modifier.border(
                1.dp,
                if (isDialogDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f),
                RoundedCornerShape(28.dp)
            ),
            shape = RoundedCornerShape(28.dp),
            containerColor = if (isDialogDark) Color(0xFF1E1E22) else Color(0xFFF2F2F5),
            title = { Text(text = "Delete playlist?", color = textColor, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (activePlaylistIsLocal) {
                        "\"${activePlaylistName}\" will be permanently deleted from this device. This can't be undone."
                    } else {
                        "\"${activePlaylistName}\" will be permanently deleted from your YouTube Music account. This can't be undone."
                    },
                    color = Color.Gray,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isDeletingPlaylist,
                    onClick = {
                        playSoundAndHaptic()
                        val pid = activePlaylistId ?: return@TextButton
                        isDeletingPlaylist = true
                        coroutineScope.launch {
                            // Local playlists are removed from the device; YouTube playlists from the account.
                            val deleted = withContext(Dispatchers.IO) {
                                if (LocalPlaylistManager.isLocalPlaylistId(pid)) {
                                    LocalPlaylistManager.deletePlaylist(context, pid)
                                } else {
                                    YouTube.deletePlaylist(pid).isSuccess
                                }
                            }
                            withContext(Dispatchers.Main) {
                                isDeletingPlaylist = false
                                if (deleted) {
                                    showDeleteConfirmDialog = false
                                    activePlaylistId = null
                                    playlistSongs = emptyList()
                                    activePlaylistIsLocal = false
                                    activePlaylistOpenedFromArtist = false
                                    activePlaylistHeader = "Playlist View"
                                    Toast.makeText(context, "Playlist deleted", Toast.LENGTH_SHORT).show()
                                    // Refresh the library grid so the deleted playlist disappears.
                                    playlistsRefreshTrigger++
                                } else {
                                    Toast.makeText(context, "Couldn't delete playlist", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                ) {
                    Text(text = "Delete", color = Color(0xFFFF0000), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!isDeletingPlaylist) showDeleteConfirmDialog = false }) {
                    Text(text = "Cancel", color = textColor)
                }
            }
        )
    }
}

/**
 * Author / user profile page opened from the "By <author>" row in a playlist
 * detail. Shows every playlist and artist available for that author; both card
 * types reuse the app's existing playlist-detail and artist-profile screens.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AuthorDetailContent(
    authorName: String,
    authorSubtitle: String,
    avatarUrl: String?,
    isSelf: Boolean,
    playlists: List<LibraryGridItem>,
    artists: List<LibraryGridItem>,
    isLoading: Boolean,
    errorMessage: String?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onPlaylistClick: (LibraryGridItem) -> Unit,
    onArtistClick: (LibraryGridItem) -> Unit,
) {
    val backgroundColor = MaterialTheme.colorScheme.background
    val textColor = MaterialTheme.colorScheme.onBackground

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(44.dp)
                        .background(textColor, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = backgroundColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Text(
                    text = if (isSelf) "Profile" else "Author View",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor
                )
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    item(key = "author_header") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(modifier = Modifier.height(8.dp))

                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(Color.Gray.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!avatarUrl.isNullOrEmpty()) {
                                    AsyncImage(
                                        model = avatarUrl,
                                        contentDescription = "Author Avatar",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else if (authorName.isNotBlank()) {
                                    Text(
                                        text = authorName.take(1).uppercase(),
                                        color = textColor,
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = "Author",
                                        tint = textColor,
                                        modifier = Modifier.size(56.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = authorName.ifBlank { if (isSelf) "You" else "Author" },
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = textColor,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (authorSubtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = authorSubtitle,
                                    fontSize = 13.sp,
                                    color = Color.Gray,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))
                        }
                    }

                    if (isLoading) {
                        item(key = "author_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = textColor)
                            }
                        }
                    } else if (errorMessage != null) {
                        item(key = "author_error") {
                            Text(
                                text = errorMessage,
                                color = Color.Gray,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 24.dp, start = 16.dp, end = 16.dp)
                            )
                        }
                    } else {
                        item(key = "playlists_header") {
                            Text(
                                text = "Playlists",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = textColor,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        }

                        if (playlists.isEmpty()) {
                            item(key = "playlists_empty") {
                                Text(
                                    text = if (isSelf) "No playlists yet." else "No public playlists yet.",
                                    color = Color.Gray,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(bottom = 20.dp)
                                )
                            }
                        } else {
                            items(playlists.chunked(2)) { rowItems ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        AuthorPlaylistCard(
                                            item = item,
                                            textColor = textColor,
                                            onClick = { onPlaylistClick(item) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(2 - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        // Subscribed artists are only available on the signed-in
                        // user's own profile; other authors simply skip this section.
                        if (isSelf || artists.isNotEmpty()) {
                            item(key = "artists_header") {
                                Text(
                                    text = "Artists",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                                )
                            }

                            if (artists.isEmpty()) {
                                item(key = "artists_empty") {
                                    Text(
                                        text = "No subscribed artists yet.",
                                        color = Color.Gray,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(bottom = 20.dp)
                                    )
                                }
                            } else {
                                items(artists.chunked(3)) { rowItems ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        rowItems.forEach { item ->
                                            AuthorArtistCard(
                                                item = item,
                                                textColor = textColor,
                                                onClick = { onArtistClick(item) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(3 - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthorPlaylistCard(
    item: LibraryGridItem,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Gray.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            when {
                item.id == DownloadManager.DOWNLOADS_PLAYLIST_ID -> {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = item.title,
                        tint = textColor,
                        modifier = Modifier.size(42.dp)
                    )
                }

                item.isLiked -> {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = item.title,
                        tint = Color(0xFFFF0000),
                        modifier = Modifier.size(42.dp)
                    )
                }

                !item.thumbnailUrl.isNullOrEmpty() -> {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                else -> {
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = item.title,
                        tint = textColor,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = item.title,
            color = textColor,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = item.subtitle,
            color = Color.Gray,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AuthorArtistCard(
    item: LibraryGridItem,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(Color.Gray.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            if (!item.thumbnailUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = item.title,
                    tint = textColor,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = item.title,
            color = textColor,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Artist",
            color = Color.Gray,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
