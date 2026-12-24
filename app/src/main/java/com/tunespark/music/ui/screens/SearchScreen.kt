package com.tunespark.music.ui.screens

import android.content.Context
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.EpisodeItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.PodcastItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.YTItem
import com.metrolist.innertube.pages.BrowseResult
import com.tunespark.music.AppScreen
import com.tunespark.music.ExploreFeed
import com.tunespark.music.SessionManager
import com.tunespark.music.provider.JioSaavnSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The result kinds exposed by YouTube Music search. Each non-Top tab sends the
 * matching InnerTube search filter; Top keeps the classic combined Artists +
 * Songs view. Every filter comes from YouTube Music's own search chip params.
 */
private enum class SearchResultTab(
    val label: String,
    val filter: YouTube.SearchFilter?,
) {
    TOP("Top", null),
    SONGS("Songs", YouTube.SearchFilter.FILTER_SONG),
    ARTISTS("Artists", YouTube.SearchFilter.FILTER_ARTIST),
    ALBUMS("Albums", YouTube.SearchFilter.FILTER_ALBUM),
    PLAYLISTS("Playlists", YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST),
    COMMUNITY("Public Playlists", YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST),
    VIDEOS("Videos", YouTube.SearchFilter.FILTER_VIDEO),
    PODCASTS("Podcasts", YouTube.SearchFilter.FILTER_PODCAST),
    EPISODES("Episodes", YouTube.SearchFilter.FILTER_EPISODE),
    PROFILES("Profiles", YouTube.SearchFilter.FILTER_PROFILE);
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    searchQuery: String,
    searchResults: List<SongItem>,
    isSearching: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onTriggerSearch: () -> Unit,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {},
    onPlayNextSong: (SongItem) -> Unit = {},
    onAddToQueueSong: (SongItem) -> Unit = {},
    onArtistClick: (ArtistItem) -> Unit = {},
    // Opens a playlist / album tapped inside Explore in the app's dedicated
    // playlist screen (the Library overlay, deep-linked on top of Search).
    onOpenExploreItem: (rawItem: YTItem, id: String, name: String, thumbnail: String?, subtitle: String?) -> Unit =
        { _, _, _, _, _ -> },
    isUserSignedIn: Boolean = false,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val view = LocalView.current
    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    // Backing TextFieldValue so the caret can always sit at the END of the text —
    // on re-entering the screen with a restored query, on ↗ arrow fills, suggestion
    // taps and clears. (A plain String value would reset the caret to position 0.)
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(searchQuery, TextRange(searchQuery.length)))
    }

    // NOTE: the field is deliberately NOT auto-focused any more — entering Search
    // shows the Explore feed with the keyboard closed; tapping the bar opens it.

    // ── Explore (YouTube Music "Moods & genres") state ────────────────────────
    var exploreEntries by remember { mutableStateOf<List<ExploreFeed.ExploreEntry>>(emptyList()) }
    var exploreBanners by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isExploreLoading by remember { mutableStateOf(true) }
    var exploreRetry by remember { mutableStateOf(0) }
    // The mood / genre whose page is currently open (null → the Explore grid).
    var activeExploreGenre by remember { mutableStateOf<ExploreFeed.ExploreEntry?>(null) }
    var exploreGenrePage by remember { mutableStateOf<BrowseResult?>(null) }
    var isExploreGenreLoading by remember { mutableStateOf(false) }
    var exploreGenreRetry by remember { mutableStateOf(0) }

    // Hoisted scroll state: survives AnimatedContent swaps, playlist deep-links and
    // the Library overlay sliding over this screen — so every Back lands exactly
    // where the user left off.
    val exploreGridState = rememberLazyGridState()
    val exploreGenreListState = rememberLazyListState()

    BackHandler {
        if (activeExploreGenre != null) {
            // Back out of a mood / genre page onto the Explore grid (position kept).
            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            activeExploreGenre = null
        } else {
            onNavigate(AppScreen.HOME)
        }
    }

    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var localResults by remember { mutableStateOf<List<SongItem>>(searchResults) }
    var artistResults by remember { mutableStateOf<List<ArtistItem>>(emptyList()) }
    var localIsSearching by remember { mutableStateOf(false) }
    // True once the user commits a search (keyboard search button or tapping a
    // suggestion row). While committed, the 3 live recommendations are hidden —
    // only real results are shown. Typing again resets it.
    var isSearchCommitted by remember { mutableStateOf(false) }

    // ── Search result tabs (one per InnerTube filter) ────────────────────────
    var selectedTab by remember { mutableStateOf(SearchResultTab.TOP) }
    // The debounced query whose results the tab cache belongs to. Empty while a
    // new query is being debounced, which also cancels stale tab fetches.
    var activeQuery by remember { mutableStateOf("") }
    var tabResults by remember { mutableStateOf<Map<SearchResultTab, List<YTItem>>>(emptyMap()) }
    var loadingTabs by remember { mutableStateOf<Set<SearchResultTab>>(emptySet()) }
    var failedTabs by remember { mutableStateOf<Set<SearchResultTab>>(emptySet()) }
    var tabRetry by remember { mutableStateOf(0) }

    LaunchedEffect(searchQuery) {
        val q = searchQuery
        if (q.isBlank()) {
            suggestions = emptyList()
            localResults = emptyList()
            artistResults = emptyList()
            tabResults = emptyMap()
            loadingTabs = emptySet()
            failedTabs = emptySet()
            activeQuery = ""
            selectedTab = SearchResultTab.TOP
            localIsSearching = false
            onSearchQueryChange("")
            return@LaunchedEffect
        }

        // Invalidate the previous query immediately so stale results can never
        // sit under a new query or feed the previous tab's in-flight request.
        activeQuery = ""
        suggestions = emptyList()
        localResults = emptyList()
        artistResults = emptyList()
        tabResults = emptyMap()
        loadingTabs = emptySet()
        failedTabs = emptySet()
        localIsSearching = true

        delay(300)
        activeQuery = q

        try {
            // Suggestions + Top's songs and artists are fetched CONCURRENTLY so
            // the slower artist results no longer lag behind the songs.
            coroutineScope {
                val suggestionDeferred = async(Dispatchers.IO) {
                    YouTube.searchSuggestions(q)
                }
                val songsDeferred = async(Dispatchers.IO) {
                    YouTube.search(
                        query = q,
                        filter = YouTube.SearchFilter.FILTER_SONG
                    )
                }
                val artistsDeferred = async(Dispatchers.IO) {
                    YouTube.search(
                        query = q,
                        filter = YouTube.SearchFilter.FILTER_ARTIST
                    )
                }

                val suggestionRes = suggestionDeferred.await()
                val resultsRes = songsDeferred.await()
                val artistRes = artistsDeferred.await()

                if (suggestionRes.isSuccess) {
                    suggestions = suggestionRes.getOrNull()?.queries.orEmpty()
                }

                if (resultsRes.isSuccess) {
                    val items = resultsRes.getOrNull()?.items.orEmpty()
                    localResults = items.filterIsInstance<SongItem>()
                }

                // Fallback-only JioSaavn: YouTube Music stays the primary catalogue,
                // and JioSaavn rows are shown only when it returned no songs at all.
                if (localResults.isEmpty() && SessionManager.isJioSaavnEnabled(context)) {
                    val saavnResults = withContext(Dispatchers.IO) {
                        runCatching { JioSaavnSource.search(q) }.getOrDefault(emptyList())
                    }
                    if (localResults.isEmpty()) {
                        localResults = saavnResults
                    }
                }

                // Artist results: shown above the songs so users can navigate straight
                // to an artist profile from the search screen.
                if (artistRes.isSuccess) {
                    artistResults = artistRes.getOrNull()?.items?.filterIsInstance<ArtistItem>().orEmpty()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            if (activeQuery == q) {
                localIsSearching = false
            }
        }
    }

    // Lazily loads the selected non-Top tab for the debounced query. Results are
    // cached per tab until the query changes, so switching back is instant.
    LaunchedEffect(activeQuery, selectedTab, tabRetry) {
        val q = activeQuery
        val tab = selectedTab
        val filter = tab.filter
        if (q.isBlank() || filter == null) return@LaunchedEffect
        if (tab in failedTabs) return@LaunchedEffect
        if (tabResults.containsKey(tab) || tab in loadingTabs) return@LaunchedEffect

        loadingTabs = loadingTabs + tab
        try {
            val result = withContext(Dispatchers.IO) {
                YouTube.search(query = q, filter = filter)
            }
            if (activeQuery != q) return@LaunchedEffect
            if (result.isSuccess) {
                var items: List<YTItem> = result.getOrNull()?.items.orEmpty()
                if (tab == SearchResultTab.SONGS) {
                    val songs = items.filterIsInstance<SongItem>()
                    if (songs.isEmpty() && SessionManager.isJioSaavnEnabled(context)) {
                        val saavnResults = withContext(Dispatchers.IO) {
                            runCatching { JioSaavnSource.search(q) }.getOrDefault(emptyList())
                        }
                        if (saavnResults.isNotEmpty()) items = saavnResults
                    }
                }
                tabResults = tabResults + (tab to items)
            } else {
                failedTabs = failedTabs + tab
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            if (activeQuery == q) {
                failedTabs = failedTabs + tab
            }
        } finally {
            if (activeQuery == q || activeQuery.isBlank()) {
                loadingTabs = loadingTabs - tab
            }
        }
    }

    val backgroundColor = MaterialTheme.colorScheme.background
    val textColor = MaterialTheme.colorScheme.onBackground

    // Backing TextFieldValue so the cursor can be placed at the end of the text
    // whenever the query is filled programmatically (e.g. via the ↗ arrow).
    LaunchedEffect(searchQuery) {
        if (searchQuery != textFieldValue.text) {
            // External change (arrow fill, suggestion tap, clear): move cursor to end.
            textFieldValue = TextFieldValue(searchQuery, TextRange(searchQuery.length))
        }
    }

    // ── Explore loaders & handlers ────────────────────────────────────────────

    // Offline-first: the persisted catalogue + banner urls render the grid instantly
    // (the images themselves come from Coil's disk cache). The network is only used
    // when there is no snapshot yet, the user explicitly retried, the snapshot went
    // stale (12h) or some tiles never got a banner — and the grid keeps showing the
    // previous data while that background refresh runs.
    LaunchedEffect(exploreRetry) {
        val isRetry = exploreRetry > 0
        val persisted = if (isRetry) null else ExploreFeed.loadPersisted(context)
        if (persisted != null) {
            exploreEntries = persisted
            exploreBanners = ExploreFeed.cachedBanners()
            isExploreLoading = false
        }

        val needsRefresh = isRetry || persisted == null ||
            ExploreFeed.isStale(context) ||
            persisted.any { it.bannerUrl == null }
        if (needsRefresh) {
            if (persisted == null) isExploreLoading = true
            val entries = ExploreFeed.loadEntries(context, forceRefresh = true)
            // A failed refresh must never wipe an already-visible grid.
            val effective = entries.ifEmpty { persisted.orEmpty() }
            if (effective.isNotEmpty()) {
                exploreEntries = effective
                exploreBanners = ExploreFeed.cachedBanners()
            }
            isExploreLoading = false

            ExploreFeed.prefetchBanners(context, effective) { key, url ->
                exploreBanners = exploreBanners + (key to url)
            }
        }
    }

    // Opens a mood / genre page — instantly when the banner prefetch already cached
    // that page, otherwise after the browse call below lands.
    val openExploreGenre: (ExploreFeed.ExploreEntry) -> Unit = { entry ->
        activeExploreGenre = entry
        exploreGenrePage = ExploreFeed.cachedPage(entry.browseId, entry.params)
        isExploreGenreLoading = exploreGenrePage == null
    }

    // Loads the open mood / genre page (skipped when it is already cached).
    LaunchedEffect(activeExploreGenre?.key, exploreGenreRetry) {
        val entry = activeExploreGenre ?: return@LaunchedEffect
        if (exploreGenrePage != null) return@LaunchedEffect
        isExploreGenreLoading = true
        exploreGenrePage = ExploreFeed.loadGenrePage(entry.browseId, entry.params)
        isExploreGenreLoading = false
    }

    // A freshly opened mood / genre starts at the top; re-entering the SAME one
    // (e.g. returning from a playlist detail) keeps its exact position.
    LaunchedEffect(activeExploreGenre?.key) {
        if (activeExploreGenre != null) exploreGenreListState.scrollToItem(0)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .padding(top = 16.dp, start = 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Everything under (or instead of) the search bar: the **Explore** feed
        // (YouTube Music moods & genres) while there is no active query, and the
        // live suggestions / artists / songs list the moment the user types or
        // commits a search.
        val showExplore = searchQuery.isEmpty() && !isSearchCommitted
        // A mood / genre page is a full-screen Explore view — the search bar is
        // hidden while one is open; Back returns to the grid with the bar.
        val isExploreGenreOpen = showExplore && activeExploreGenre != null

        if (!isExploreGenreOpen) {
        OutlinedTextField(
            value = textFieldValue,
            onValueChange = {
                textFieldValue = it
                onSearchQueryChange(it.text)
                isSearchCommitted = false
            },
            placeholder = {
                Text(
                    "Search songs, artists, albums...",
                    color = Color.Gray
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = "Search Icon",
                    tint = textColor
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            isSearchCommitted = false
                            onSearchQueryChange("")
                            focusRequester.requestFocus()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = textColor
                        )
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    isSearchCommitted = true
                }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = textColor,
                unfocusedTextColor = textColor,
                focusedBorderColor = textColor,
                unfocusedBorderColor = textColor,
                focusedContainerColor = backgroundColor,
                unfocusedContainerColor = backgroundColor,
                cursorColor = textColor
            ),
            shape = RoundedCornerShape(30.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { focusState ->
                    // Whenever the field gains focus with text already in it, put the
                    // caret at the END instead of letting it jump to the start.
                    if (focusState.isFocused &&
                        textFieldValue.text.isNotEmpty() &&
                        textFieldValue.selection.start != textFieldValue.text.length
                    ) {
                        textFieldValue = textFieldValue.copy(
                            selection = TextRange(textFieldValue.text.length)
                        )
                    }
                }
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Result-kind tabs sit directly below the search bar (hidden on the
        // Explore grid and on Explore mood / genre pages).
        if (!showExplore && searchQuery.isNotBlank()) {
            SearchResultTabPills(
                selectedTab = selectedTab,
                onTabSelected = { tab -> selectedTab = tab }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        }

        if (showExplore) {
            AnimatedContent(
                targetState = activeExploreGenre,
                transitionSpec = {
                    if (targetState != null) {
                        (slideInHorizontally(tween(280)) { width -> width } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(280)) { width -> -width } + fadeOut(tween(140)))
                    } else {
                        (slideInHorizontally(tween(280)) { width -> -width } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(280)) { width -> width } + fadeOut(tween(140)))
                    }
                },
                label = "ExploreTransition",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { genre ->
                if (genre == null) {
                    ExploreGridView(
                        entries = exploreEntries.map { entry ->
                            entry.copy(
                                bannerUrl = exploreBanners[entry.key] ?: entry.bannerUrl
                            )
                        },
                        isLoading = isExploreLoading,
                        gridState = exploreGridState,
                        onGenreClick = openExploreGenre,
                        onRetry = { exploreRetry++ },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    ExploreGenreView(
                        entry = genre,
                        page = exploreGenrePage,
                        isLoading = isExploreGenreLoading,
                        listState = exploreGenreListState,
                        onBack = { activeExploreGenre = null },
                        onPlaySong = onPlaySong,
                        onSongLongPress = onSongLongPress,
                        onPlayNextSong = onPlayNextSong,
                        onAddToQueueSong = onAddToQueueSong,
                        onOpenItem = onOpenExploreItem,
                        onOpenArtist = onArtistClick,
                        onRetry = {
                            exploreGenrePage = null
                            ExploreFeed.invalidatePage(genre.browseId, genre.params)
                            exploreGenreRetry++
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
        // While a live search is in flight, greyed-out skeletons occupy the Artists
        // and Songs sections so the layout never shifts. Without this, the Songs
        // list sat at the top for a split second until the slower artist results
        // arrived and pushed it down — causing accidental taps on artists.
        val showSearchSkeletons = localIsSearching && !isSearchCommitted
        val skeletonColor = textColor.copy(alpha = 0.10f)

        val activeTab = selectedTab
        val activeItems = tabResults[activeTab].orEmpty()
        val activeTabFailed = activeTab != SearchResultTab.TOP && activeTab in failedTabs
        val activeTabLoading = activeTab != SearchResultTab.TOP && (
            (searchQuery.isNotBlank() && activeQuery != searchQuery) ||
                activeTab in loadingTabs ||
                (!tabResults.containsKey(activeTab) && activeTab !in failedTabs)
            )
        // Songs, videos and episodes all render as playable song rows; albums,
        // playlists, artists, podcasts and profiles render as shelf-style rows.
        val activeSongs = activeItems.mapNotNull { item ->
            when (item) {
                is SongItem -> item
                is EpisodeItem -> item.asSongItem()
                else -> null
            }
        }
        val activeTiles = activeItems.filterNot { it is SongItem || it is EpisodeItem }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (activeTab) {
            SearchResultTab.TOP -> {
            if (searchQuery.isNotEmpty() && !isSearchCommitted && suggestions.isNotEmpty()) {
                items(suggestions.take(3)) { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                focusManager.clearFocus()
                                isSearchCommitted = true
                                onSearchQueryChange(suggestion)
                            }
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Suggestion",
                                tint = textColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = suggestion,
                                color = textColor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // The ↗ arrow fills the suggestion into the search box (re-running
                        // the search with suggestions still visible, cursor at end of the
                        // filled text) — it never commits the search.
                        Text(
                            text = "↗",
                            color = textColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Normal,
                            modifier = Modifier
                                .clickable {
                                    audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onSearchQueryChange(suggestion)
                                    focusRequester.requestFocus()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            if (artistResults.isNotEmpty()) {
                item {
                    Text(
                        text = "Artists",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp)
                    )
                }
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        items(artistResults) { artist ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(96.dp)
                                    .clickable {
                                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onArtistClick(artist)
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (artist.thumbnail != null) {
                                        AsyncImage(
                                            model = artist.thumbnail,
                                            contentDescription = artist.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.AccountCircle,
                                            contentDescription = "Artist",
                                            tint = textColor.copy(alpha = 0.6f),
                                            modifier = Modifier.size(40.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = artist.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                }
            } else if (showSearchSkeletons) {
                // Greyed-out artist placeholders keep the section's space reserved
                // so the Songs list below never jumps up and steals a tap.
                item {
                    Text(
                        text = "Artists",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textColor.copy(alpha = 0.4f),
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp)
                    )
                }
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        items(4) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(96.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(CircleShape)
                                        .background(skeletonColor)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .height(10.dp)
                                        .width(64.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(skeletonColor)
                                )
                            }
                        }
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            if (localResults.isNotEmpty()) {
                item {
                    Text(
                        text = "Songs",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp)
                    )
                }
                items(localResults) { song ->
                    SwipeQueueContainer(
                        onPlayNext = { onPlayNextSong(song) },
                        onAddToQueue = { onAddToQueueSong(song) }
                    ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    onPlaySong(song)
                                },
                                onLongClick = {
                                    audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    onSongLongPress(song)
                                }
                            )
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = song.thumbnail,
                            contentDescription = "Artwork",
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.secondary),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = song.title,
                                fontWeight = FontWeight.Normal,
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = song.artists.joinToString(", ") { it.name },
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor.copy(alpha = 0.6f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        // Minimal three-dot quick action button (opens the same
                        // quick action view as a long press) — no background/border.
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
            } else if (showSearchSkeletons) {
                // Greyed-out song placeholders reserve the list's space so the rows
                // never jump around (or get mis-tapped) while the search loads.
                item {
                    Text(
                        text = "Songs",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textColor.copy(alpha = 0.4f),
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp)
                    )
                }
                items(6) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(skeletonColor)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.6f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(skeletonColor)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.4f)
                                    .height(11.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(skeletonColor)
                            )
                        }
                    }
                }
            } else if (!localIsSearching && searchQuery.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillParentMaxHeight()
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Explore millions of tracks. Type a query above!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else if (!localIsSearching && searchQuery.isNotEmpty() && artistResults.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No results found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            }
            else -> {
                if (activeTabLoading) {
                    items(6) {
                        SearchTabSkeletonRow(
                            skeletonColor = skeletonColor,
                            circular = activeTab == SearchResultTab.ARTISTS ||
                                activeTab == SearchResultTab.PROFILES
                        )
                    }
                } else if (activeTabFailed) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Couldn't load ${activeTab.label.lowercase()}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.Gray,
                                textAlign = TextAlign.Center
                            )
                            TextButton(
                                onClick = {
                                    failedTabs = failedTabs - activeTab
                                    tabRetry++
                                }
                            ) {
                                Text(
                                    text = "Retry",
                                    color = textColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                } else if (activeItems.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No ${activeTab.label.lowercase()} found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.Gray,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    if (activeSongs.isNotEmpty()) {
                        items(activeSongs, key = { "result_song_${it.id}" }) { song ->
                            SearchSongResultRow(
                                song = song,
                                onPlay = onPlaySong,
                                onLongPress = onSongLongPress,
                                onPlayNext = onPlayNextSong,
                                onAddToQueue = onAddToQueueSong
                            )
                        }
                    }
                    if (activeTiles.isNotEmpty()) {
                        items(activeTiles, key = { "result_item_${it.id}" }) { item ->
                            SearchYTItemResultRow(
                                item = item,
                                onArtistClick = onArtistClick,
                                onOpenItem = onOpenExploreItem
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

/** Horizontally-scrolling result-kind pills directly under the search bar. */
@Composable
private fun SearchResultTabPills(
    selectedTab: SearchResultTab,
    onTabSelected: (SearchResultTab) -> Unit
) {
    val textColor = MaterialTheme.colorScheme.onBackground
    val backgroundColor = MaterialTheme.colorScheme.background
    val context = LocalContext.current
    val view = LocalView.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val isDarkTheme = backgroundColor == Color.Black

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        items(SearchResultTab.values()) { tab ->
            val isSelected = tab == selectedTab
            Box(
                modifier = Modifier
                    .then(if (isSelected) Modifier.shadow(4.dp, CircleShape) else Modifier)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) Color(0xFFFF0000)
                        else if (isDarkTheme) Color(0xFF16161A)
                        else Color(0xFFF2F2F5)
                    )
                    .border(
                        1.dp,
                        if (isSelected) Color(0xFFFF0000) else textColor.copy(alpha = 0.2f),
                        CircleShape
                    )
                    .clickable {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onTabSelected(tab)
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = tab.label,
                    color = if (isSelected) Color.White else textColor,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

/** Greyed-out row reserving space while a non-Top search tab is loading. */
@Composable
private fun SearchTabSkeletonRow(
    skeletonColor: Color,
    circular: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(if (circular) CircleShape else RoundedCornerShape(8.dp))
                .background(skeletonColor)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(skeletonColor)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.4f)
                    .height(11.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(skeletonColor)
            )
        }
    }
}

/** Playable song / video / episode row used by the Songs, Videos and Episodes tabs. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchSongResultRow(
    song: SongItem,
    onPlay: (SongItem) -> Unit,
    onLongPress: (SongItem) -> Unit,
    onPlayNext: (SongItem) -> Unit,
    onAddToQueue: (SongItem) -> Unit
) {
    val textColor = MaterialTheme.colorScheme.onBackground
    val context = LocalContext.current
    val view = LocalView.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val subtitle = song.artists.joinToString(", ") { it.name }
        .ifBlank { song.album?.name.orEmpty() }

    SwipeQueueContainer(
        onPlayNext = { onPlayNext(song) },
        onAddToQueue = { onAddToQueue(song) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { onPlay(song) },
                    onLongClick = {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onLongPress(song)
                    }
                )
                .padding(vertical = 6.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = song.thumbnail,
                contentDescription = "Artwork",
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondary),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    fontWeight = FontWeight.Normal,
                    style = MaterialTheme.typography.bodyLarge,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor.copy(alpha = 0.6f),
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
                        onLongPress(song)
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

/**
 * Non-song search result row: albums, playlists, artists, podcasts and
 * profiles. Tapping routes to the app's existing artist / playlist / album
 * deep-link handlers.
 */
@Composable
private fun SearchYTItemResultRow(
    item: YTItem,
    onArtistClick: (ArtistItem) -> Unit,
    onOpenItem: (rawItem: YTItem, id: String, name: String, thumbnail: String?, subtitle: String?) -> Unit
) {
    val textColor = MaterialTheme.colorScheme.onBackground
    val context = LocalContext.current
    val view = LocalView.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val isArtist = item is ArtistItem
    val subtitle = when (item) {
        is AlbumItem -> listOfNotNull(
            item.artists?.joinToString(", ") { it.name }?.takeIf { it.isNotBlank() },
            item.year?.toString()
        ).joinToString(" • ").ifBlank { "Album" }

        is PlaylistItem -> listOfNotNull(
            item.author?.name?.takeIf { it.isNotBlank() },
            item.songCountText
        ).joinToString(" • ").ifBlank { "Playlist" }

        is ArtistItem -> if (item.isProfile) "Profile" else "Artist"

        is PodcastItem -> listOfNotNull(
            item.author?.name?.takeIf { it.isNotBlank() },
            item.episodeCountText
        ).joinToString(" • ").ifBlank { "Podcast" }

        else -> ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                when (item) {
                    is ArtistItem -> onArtistClick(item)
                    is AlbumItem -> onOpenItem(
                        item,
                        item.browseId,
                        item.title,
                        item.thumbnail,
                        item.year?.toString() ?: "Album"
                    )

                    is PlaylistItem -> onOpenItem(
                        item,
                        item.id.removePrefix("VL"),
                        item.title,
                        item.thumbnail,
                        item.songCountText ?: item.author?.name ?: "Playlist"
                    )

                    is PodcastItem -> onOpenItem(
                        item,
                        item.playEndpoint?.playlistId ?: item.id.removePrefix("VL"),
                        item.title,
                        item.thumbnail,
                        item.episodeCountText ?: item.author?.name ?: "Podcast"
                    )

                    else -> onOpenItem(
                        item,
                        item.id.removePrefix("VL"),
                        item.title,
                        item.thumbnail,
                        subtitle.ifBlank { null }
                    )
                }
            }
            .padding(vertical = 6.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(if (isArtist) CircleShape else RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.secondary),
            contentAlignment = Alignment.Center
        ) {
            if (item.thumbnail != null) {
                AsyncImage(
                    model = item.thumbnail,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else if (isArtist) {
                Icon(
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = item.title,
                    tint = textColor.copy(alpha = 0.6f),
                    modifier = Modifier.size(40.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontWeight = FontWeight.Normal,
                style = MaterialTheme.typography.bodyLarge,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}