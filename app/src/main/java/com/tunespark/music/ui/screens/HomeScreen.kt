package com.tunespark.music.ui.screens

import android.content.Context
import androidx.media3.common.Player
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tunespark.music.AppScreen
import com.tunespark.music.WeatherInfo
import com.tunespark.music.WeatherService
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Sensors
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import android.media.AudioManager
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.innertube.models.YTItem
import com.metrolist.innertube.pages.HomePage
import com.tunespark.music.LocalPlaylistManager
import com.tunespark.music.R
import com.tunespark.music.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll

data class CommunityPlaylistData(
    val playlist: PlaylistItem,
    val songs: List<SongItem>
)

/**
 * Unified playlist model for the Home "From your library" section.
 * Merges on-device playlists (works signed out) with signed-in account
 * playlists so both kinds render identically in the shelf.
 */
data class HomeLibraryPlaylist(
    val id: String,
    val name: String,
    val thumbnail: String?,
    val songCountText: String,
    val isLocal: Boolean,
    /** Preloaded songs (local playlists carry them in memory; account playlists resolve on tap). */
    val songs: List<SongItem>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    currentSongTitle: String,
    currentSongArtist: String,
    currentSongArtwork: String?,
    isPlaying: Boolean,
    onPlayPauseToggle: () -> Unit,
    isShuffling: Boolean,
    onNavigate: (AppScreen) -> Unit,
    onShufflePlay: () -> Unit,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {},
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onPlaylistClick: (CommunityPlaylistData) -> Unit,
    onArtistClick: (ArtistItem) -> Unit = {},
    onRefresh: () -> Unit,
    
    // Hoisted HomeScreen states passed from MainActivity.kt
    speedDialSongs: List<SongItem>,
    isSpeedDialLoading: Boolean,
    communityPlaylists: List<CommunityPlaylistData>,
    isCommunityLoading: Boolean,
    homeYTMusicShelves: List<HomePage.Section>,
    isHomeYTMusicShelvesLoading: Boolean,
    libraryPlaylists: List<HomeLibraryPlaylist>,
    isLibraryLoading: Boolean,
    recentsSongs: List<SongItem>,
    isRecentsLoading: Boolean,
    quickPicksSongs: List<SongItem>,
    isQuickPicksLoading: Boolean,
    // Gates the launcher-style swipe-to-Discover gesture. No Discover UI remains
    // on the Home screen itself — the full Discover screen is slid in live by
    // MainActivity's swipe stage as the user drags.
    isDiscoverEnabled: Boolean,
    onDiscoverSwipeStart: () -> Unit = {},
    onDiscoverSwipeDrag: (Float) -> Unit = {},
    onDiscoverSwipeSettle: (Float) -> Unit = {},

    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }

    var weatherInfo by remember { mutableStateOf<WeatherInfo?>(null) }
    var isWeatherLoading by remember { mutableStateOf(false) }
    var weatherError by remember { mutableStateOf<String?>(null) }
    var timeString by remember { mutableStateOf("12:00") }

    var isRefreshing by remember { mutableStateOf(false) }
    var weatherRefreshTrigger by remember { mutableStateOf(0) }
    val coroutineScope = rememberCoroutineScope()

    val handleRefresh = {
        isRefreshing = true
        coroutineScope.launch {
            onRefresh()
            weatherRefreshTrigger++
            delay(1500)
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val cal = java.util.Calendar.getInstance()
            val hourVal = cal.get(java.util.Calendar.HOUR)
            val hour = if (hourVal == 0) 12 else hourVal
            val minute = String.format("%02d", cal.get(java.util.Calendar.MINUTE))
            timeString = "$hour:$minute"
            delay(1000)
        }
    }

    val sharedPrefs = remember {
        context.getSharedPreferences(
            "tunespark_location_prefs",
            Context.MODE_PRIVATE
        )
    }
    val locationEnabled = sharedPrefs.getBoolean("location_enabled", false)

    LaunchedEffect(weatherRefreshTrigger) {
        if (!locationEnabled) {
            weatherInfo = null
            return@LaunchedEffect
        }
        val locationDisplay = sharedPrefs.getString(
            "location_display",
            "San Francisco, CA (37.7749, -122.4194)"
        ) ?: "San Francisco, CA (37.7749, -122.4194)"

        isWeatherLoading = true
        weatherError = null
        try {
            val info = withContext(Dispatchers.IO) {
                WeatherService.fetchWeather(locationDisplay)
            }
            weatherInfo = info
            if (info == null) weatherError = "Failed to fetch weather data"
        } catch (e: Exception) {
            weatherError = "Error loading weather"
        } finally {
            isWeatherLoading = false
        }
    }

    val backgroundColor = MaterialTheme.colorScheme.background
    val textColor = MaterialTheme.colorScheme.onBackground
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val isTrackLoaded = currentSongTitle != "No Track Loaded"

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = backgroundColor,
        contentWindowInsets = WindowInsets(0.dp)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Launcher-style swipe: dragging the Home screen from left to
                // right slides the full Discover screen in, tracking the finger
                // 1:1 (the stage lives in MainActivity). Gated on the Discover
                // feed setting — when it is OFF no swipe is registered at all.
                // Built on the default (main) pointer pass, so children keep
                // priority: the Speed Dial pager, carousel LazyRows and the
                // vertical scroll consume their own drags and are unaffected.
                // Commit vs. fall-back is decided on release from the drag
                // position and fling velocity.
                .pointerInput(isDiscoverEnabled) {
                    if (!isDiscoverEnabled) return@pointerInput
                    var lastTimeMillis = 0L
                    var velocityX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            lastTimeMillis = 0L
                            velocityX = 0f
                            onDiscoverSwipeStart()
                        },
                        onDragCancel = { onDiscoverSwipeSettle(0f) },
                        onDragEnd = {
                            onDiscoverSwipeSettle(velocityX)
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        val timeMillis = change.uptimeMillis
                        if (lastTimeMillis != 0L) {
                            val deltaSeconds = (timeMillis - lastTimeMillis).coerceAtLeast(1L) / 1000f
                            // Exponentially-smoothed fling velocity estimate (px/s).
                            velocityX = 0.8f * velocityX + 0.2f * (dragAmount / deltaSeconds)
                        }
                        lastTimeMillis = timeMillis
                        onDiscoverSwipeDrag(dragAmount)
                    }
                }
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp, bottom = 0.dp)
            ) {
                // Scrollable container for everything except BottomDock
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { handleRefresh() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Minimal app logo instead of the text wordmark
                            Image(
                                painter = painterResource(id = R.drawable.tunespark_logo),
                                contentDescription = "Tunespark logo",
                                modifier = Modifier.size(45.dp)
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val isDarkTheme = MaterialTheme.colorScheme.background == Color.Black
                                val weatherBgColor = if (isDarkTheme) Color(0xFF16161A) else Color(0xFFF2F2F5)
                                val weatherTextColor = if (isDarkTheme) Color.White else Color.Black
                                val weatherBorderColor = if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)

                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .shadow(elevation = 6.dp, shape = CircleShape)
                                        .clip(CircleShape)
                                        .background(weatherBgColor)
                                        .border(1.dp, weatherBorderColor, CircleShape)
                                        .clickable {
                                            playSoundAndHaptic()
                                            onNavigate(AppScreen.ACCOUNT)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    // Signed-in users see their profile photo; signed-out see the account icon
                                    val accountInfo = remember { SessionManager.getCachedAccountInfo(context) }
                                    if (SessionManager.isUserSignedIn(context) && !accountInfo?.thumbnailUrl.isNullOrEmpty()) {
                                        AsyncImage(
                                            model = accountInfo?.thumbnailUrl,
                                            contentDescription = "Profile",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.AccountCircle,
                                            contentDescription = "Account",
                                            tint = weatherTextColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .shadow(elevation = 6.dp, shape = CircleShape)
                                        .clip(CircleShape)
                                        .background(weatherBgColor)
                                        .border(1.dp, weatherBorderColor, CircleShape)
                                        .clickable {
                                            playSoundAndHaptic()
                                            onNavigate(AppScreen.SETTINGS)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = "Settings",
                                        tint = weatherTextColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        val showTimeWeather = SessionManager.getShowTimeWeather(context)

                        if (showTimeWeather) {
                            Spacer(modifier = Modifier.height(16.dp))

                            // Hero block - Time and Weather aligned horizontally and left-aligned
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Start
                            ) {
                                Text(
                                    text = timeString,
                                    fontSize = 64.sp,
                                    lineHeight = 72.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-2).sp,
                                    color = textColor,
                                    textAlign = TextAlign.Start
                                )

                                if (locationEnabled) {
                                    Spacer(modifier = Modifier.width(16.dp))

                                    val isDarkTheme = MaterialTheme.colorScheme.background == Color.Black
                                    val offWhiteColor = Color(0xFFF2F2F5)
                                    val offBlackColor = Color(0xFF16161A)
                                    val weatherBgColor = if (isDarkTheme) offBlackColor else offWhiteColor
                                    val weatherTextColor = if (isDarkTheme) Color.White else Color.Black
                                    Surface(
                                        shape = RoundedCornerShape(30.dp),
                                        color = weatherBgColor,
                                        contentColor = weatherTextColor,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier.border(
                                            width = 1.dp,
                                            color = if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                                            shape = RoundedCornerShape(30.dp)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .height(60.dp)
                                                .padding(horizontal = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = weatherInfo?.emoji ?: "☁️",
                                                fontSize = 28.sp
                                            )

                                            Spacer(modifier = Modifier.width(8.dp))

                                            Column {
                                                Text(
                                                    text = "${weatherInfo?.temperature?.toInt() ?: 35}°",
                                                    fontSize = 20.sp,
                                                    color = weatherTextColor,
                                                    fontWeight = FontWeight.Bold
                                                )

                                                Text(
                                                    text = weatherInfo?.description ?: "Cloudy",
                                                    fontSize = 12.sp,
                                                    color = weatherTextColor.copy(alpha = 0.60f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))
                        } else {
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        IdleContent(
                            textColor = textColor,
                            primaryColor = primaryColor,
                            onPrimaryColor = onPrimaryColor,
                            speedDialSongs = speedDialSongs,
                            isSpeedDialLoading = isSpeedDialLoading,
                            communityPlaylists = communityPlaylists,
                            isCommunityLoading = isCommunityLoading,
                            homeYTMusicShelves = homeYTMusicShelves,
                            isHomeYTMusicShelvesLoading = isHomeYTMusicShelvesLoading,
                            libraryPlaylists = libraryPlaylists,
                            isLibraryLoading = isLibraryLoading,
                            recentsSongs = recentsSongs,
                            isRecentsLoading = isRecentsLoading,
                            quickPicksSongs = quickPicksSongs,
                            isQuickPicksLoading = isQuickPicksLoading,
                            onShowAllClick = {
                                playSoundAndHaptic()
                                onNavigate(AppScreen.RECENTS)
                            },
                            onPlaySong = { song ->
                                playSoundAndHaptic()
                                onPlaySong(song)
                                onNavigate(AppScreen.RADIO)
                            },
                            onSongLongPress = onSongLongPress,
                            onStartRadio = {
                                playSoundAndHaptic()
                                onNavigate(AppScreen.RADIO)
                                onShufflePlay()
                            },
                            onPlayPlaylist = { name, songs, index ->
                                playSoundAndHaptic()
                                onPlayPlaylist(name, songs, index)
                                onNavigate(AppScreen.RADIO)
                            },
                            onPlaylistClick = { data ->
                                playSoundAndHaptic()
                                onPlaylistClick(data)
                            },
                            onArtistClick = onArtistClick
                        )
                        Spacer(modifier = Modifier.height(96.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun IdleContent(
    textColor: Color,
    primaryColor: Color,
    onPrimaryColor: Color,
    speedDialSongs: List<SongItem>,
    isSpeedDialLoading: Boolean,
    communityPlaylists: List<CommunityPlaylistData>,
    isCommunityLoading: Boolean,
    homeYTMusicShelves: List<HomePage.Section>,
    isHomeYTMusicShelvesLoading: Boolean,
    libraryPlaylists: List<HomeLibraryPlaylist>,
    isLibraryLoading: Boolean,
    recentsSongs: List<SongItem>,
    isRecentsLoading: Boolean,
    quickPicksSongs: List<SongItem>,
    isQuickPicksLoading: Boolean,
    onShowAllClick: () -> Unit,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {},
    onStartRadio: () -> Unit,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onPlaylistClick: (CommunityPlaylistData) -> Unit,
    onArtistClick: (ArtistItem) -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        RecentsView(
            songs = recentsSongs,
            isLoading = isRecentsLoading,
            textColor = textColor,
            primaryColor = primaryColor,
            onPlaySong = onPlaySong,
            onSongLongPress = onSongLongPress,
            onShowAllClick = onShowAllClick
        )

        Spacer(modifier = Modifier.height(40.dp))

        QuickPicksView(
            songs = quickPicksSongs,
            isLoading = isQuickPicksLoading,
            textColor = textColor,
            primaryColor = primaryColor,
            onPlayPlaylist = onPlayPlaylist,
            onSongLongPress = onSongLongPress
        )

        Spacer(modifier = Modifier.height(40.dp))

        SpeedDialView(
            songs = speedDialSongs,
            isLoading = isSpeedDialLoading,
            textColor = textColor,
            primaryColor = primaryColor,
            onPlaySong = onPlaySong,
            onSongLongPress = onSongLongPress
        )

        // YouTube Music–style personalized shelves returned by the :innertube
        // module's existing YouTube.home() feed (Mixed for you, Similar to
        // <artist>, Featured playlists for you, Albums & singles, etc.).
        // New releases, Listen together, and shelves already covered by
        // dedicated Home sections are filtered out in the MainActivity loader.
        if (isHomeYTMusicShelvesLoading || homeYTMusicShelves.isNotEmpty()) {
            Spacer(modifier = Modifier.height(40.dp))

            HomeYTMusicShelvesView(
                shelves = homeYTMusicShelves,
                isLoading = isHomeYTMusicShelvesLoading,
                textColor = textColor,
                onPlaySong = onPlaySong,
                onSongLongPress = onSongLongPress,
                onPlayPlaylist = onPlayPlaylist,
                onPlaylistClick = onPlaylistClick,
                onArtistClick = onArtistClick
            )
        }

        // "From your library" — the user's own playlists (on-device + account
        // synced). Only rendered when the user has 3 or more playlists, so a
        // brand-new library never shows a near-empty shelf.
        if (libraryPlaylists.size >= 3) {
            Spacer(modifier = Modifier.height(40.dp))

            FromYourLibraryView(
                playlists = libraryPlaylists,
                isLoading = isLibraryLoading,
                textColor = textColor,
                primaryColor = primaryColor,
                onPlayPlaylist = onPlayPlaylist
            )
        }

        // "From the community" sits at the very bottom of the Home screen.
        Spacer(modifier = Modifier.height(40.dp))

        CommunityPlaylistsView(
            playlists = communityPlaylists,
            isLoading = isCommunityLoading,
            textColor = textColor,
            primaryColor = primaryColor,
            onPlayPlaylist = onPlayPlaylist,
            onPlaySong = onPlaySong,
            onSongLongPress = onSongLongPress,
            onPlaylistClick = onPlaylistClick
        )

        Spacer(modifier = Modifier.height(40.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SpeedDialView(
    songs: List<SongItem>,
    isLoading: Boolean,
    textColor: Color,
    primaryColor: Color,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {}
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }
    val longPressAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Speed dial",
            color = primaryColor,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (isLoading || songs.isEmpty()) {
            SpeedDialSkeleton()
        } else {
            val pages = remember(songs) { songs.chunked(9) }
            val pagerState = rememberPagerState(pageCount = { pages.size })

            HorizontalPager(
                state = pagerState,
                pageSpacing = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(350.dp)
            ) { pageIndex ->
                val pageSongs = pages[pageIndex]
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // Cap the tile size so the 3x3 grid also fits in landscape orientation
                    // and on tablets, where the available width is much larger than the
                    // fixed pager height (portrait: width/3 is naturally the limiting factor).
                    val cellSize = minOf((maxWidth - 20.dp) / 3, 110.dp)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (rowIndex in 0..2) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                for (colIndex in 0..2) {
                                    val songIndex = rowIndex * 3 + colIndex
                                    if (songIndex < pageSongs.size) {
                                        val song = pageSongs[songIndex]
                                        Box(
                                            modifier = Modifier
                                                .size(cellSize)
                                                .clip(RoundedCornerShape(12.dp))
                                            .combinedClickable(
                                                onClick = {
                                                    playSoundAndHaptic()
                                                    onPlaySong(song)
                                                },
                                                onLongClick = {
                                                    longPressAndHaptic()
                                                    onSongLongPress(song)
                                                }
                                            )
                                    ) {
                                        AsyncImage(
                                            model = song.thumbnail,
                                            contentDescription = song.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )

                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                                                        startY = 50f
                                                    )
                                                )
                                        )

                                        Text(
                                            text = song.title,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(8.dp)
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.size(cellSize))
                                }
                            }
                        }
                    }
                }
                }
            }

            // Pager Dots Indicator
            if (pages.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pages.size) { index ->
                        val isSelected = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(if (isSelected) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) primaryColor else textColor.copy(alpha = 0.35f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SpeedDialSkeleton() {
    val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(3) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(110.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Gray.copy(alpha = alpha))
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayingContent(
    currentSongTitle: String,
    currentSongArtist: String,
    onPlayPauseToggle: () -> Unit,
    isPlaying: Boolean,
    primaryColor: Color,
    onPrimaryColor: Color
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(primaryColor)
                .clickable { onPlayPauseToggle() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isPlaying) "⏸" else "▶",
                fontSize = 30.sp,
                color = onPrimaryColor
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        EqualizerWaveform()
        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = { onPlayPauseToggle() },
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryColor,
                contentColor = onPrimaryColor
            ),
            shape = RoundedCornerShape(30.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
        ) {
            Text("Stop Radio", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun TileSongContent(
    title: String?,
    artist: String?,
    artwork: String?,
    onPrimaryColor: Color,
    progressFraction: Float = 0f,
    onPlayPauseClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val displayTitle = title ?: ""
    val displayArtist = artist ?: ""
    val coroutineScope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        coroutineScope.launch {
                            scale.animateTo(
                                targetValue = 0.88f,
                                animationSpec = tween(durationMillis = 80, easing = FastOutSlowInEasing)
                            )
                            scale.animateTo(
                                targetValue = 1.15f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                            scale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                        onPlayPauseClick()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 2.dp.toPx()
                drawCircle(
                    color = onPrimaryColor.copy(alpha = 0.15f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth)
                )
                drawArc(
                    color = Color(0xFFFF0000), // Premium Red Accent Progress Outline
                    startAngle = -90f,
                    sweepAngle = 360f * progressFraction,
                    useCenter = false,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                )
            }

            if (!artwork.isNullOrEmpty()) {
                AsyncImage(
                    model = artwork,
                    contentDescription = "Artwork",
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.DarkGray),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎵", fontSize = 14.sp)
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                color = onPrimaryColor,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = displayArtist,
                color = onPrimaryColor.copy(alpha = 0.65f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BottomDock(
    isTrackLoaded: Boolean,
    currentSongTitle: String,
    currentSongArtist: String,
    currentSongArtwork: String?,
    primaryColor: Color,
    onPrimaryColor: Color,
    onNavigate: (AppScreen) -> Unit,
    currentScreen: AppScreen = AppScreen.HOME,
    // Interactive gestures parameters
    nextSongTitle: String? = null,
    nextSongArtist: String? = null,
    nextSongArtwork: String? = null,
    prevSongTitle: String? = null,
    prevSongArtist: String? = null,
    prevSongArtwork: String? = null,
    onNextSong: () -> Unit = {},
    onPreviousSong: () -> Unit = {},
    onDismiss: () -> Unit = {},
    fullPlayerProgress: Animatable<Float, *>,
    onOpenFullPlayer: () -> Unit = {},
    searchProgress: Animatable<Float, *>,
    onOpenSearch: () -> Unit = {},
    libraryProgress: Animatable<Float, *>,
    onOpenLibrary: () -> Unit = {},
    exoPlayer: Player,
    // Reports the now-playing tile's on-screen bounds so the full player can
    // grow out of it (and compress back into it) instead of sliding in from the
    // bottom edge of the screen.
    onTileBoundsChanged: (Rect) -> Unit = {},
    // Same for the Search / Library buttons, which anchor those overlays.
    onSearchBoundsChanged: (Rect) -> Unit = {},
    onLibraryBoundsChanged: (Rect) -> Unit = {}
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val scope = rememberCoroutineScope()

    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }

    val isDark = MaterialTheme.colorScheme.background == Color.Black
    val dockBgColor = if (isDark) Color(0xFF141414) else Color(0xFFF2F2F5)
    val dockContentColor = if (isDark) Color.White else Color.Black

    var currentPosition by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }

    LaunchedEffect(exoPlayer, isTrackLoaded) {
        if (isTrackLoaded) {
            while (true) {
                currentPosition = exoPlayer.currentPosition
                val d = exoPlayer.duration
                duration = if (d < 0) 0L else d
                delay(500)
            }
        }
    }

    val progressFraction = remember(currentPosition, duration) {
        if (duration > 0) currentPosition.toFloat() / duration.toFloat() else 0f
    }

    // Animation states
    val contentOffsetX = remember { Animatable(0f) }
    val tileOffsetY = remember { Animatable(0f) }
    var tileWidthPx by remember { mutableStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
    ) {
        val maxWidth = maxWidth
        val density = LocalDensity.current.density
        val screenHeightPx = with(LocalDensity.current) { 800.dp.toPx() } // Fallback or standard height drag scale

        // Calculate dynamic layouts driven by spring
        val searchWidth by animateDpAsState(
            targetValue = if (isTrackLoaded) 60.dp else (maxWidth - 12.dp) / 2,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        )
        val libraryWidth by animateDpAsState(
            targetValue = if (isTrackLoaded) 60.dp else (maxWidth - 12.dp) / 2,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        )
        val tileWidth by animateDpAsState(
            targetValue = if (isTrackLoaded) maxWidth - 144.dp else 0.dp,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        )

        val spacing1 = 12.dp
        val spacing2 = 12.dp

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Search Button
            Box(
                modifier = Modifier
                    .shadow(elevation = 6.dp, shape = CircleShape)
                    .width(searchWidth)
                    .height(60.dp)
                    .clip(CircleShape)
                    .background(dockBgColor)
                    .border(
                        width = 1.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                        shape = CircleShape
                    )
                    .pointerInput(isTrackLoaded) {
                        val thresholdPx = 15f * density
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown()
                                var startTime = System.currentTimeMillis()
                                var accumulatedDy = 0f
                                var gestureDirection: String? = null

                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    if (change.pressed) {
                                        val deltaY = change.position.y - change.previousPosition.y

                                        if (gestureDirection == null) {
                                            accumulatedDy += deltaY
                                            if (kotlin.math.abs(accumulatedDy) >= thresholdPx) {
                                                gestureDirection = "vertical"
                                                change.consume()
                                            }
                                        } else {
                                            change.consume()
                                            // vertical drag
                                            if (deltaY < 0) { // dragging up
                                                val progressDelta = -deltaY / screenHeightPx
                                                val newProgress = (searchProgress.value + progressDelta).coerceIn(0f, 1f)
                                                scope.launch {
                                                    searchProgress.snapTo(newProgress)
                                                }
                                            } else if (deltaY > 0 && searchProgress.value > 0f) { // dragging down
                                                val progressDelta = -deltaY / screenHeightPx
                                                val newProgress = (searchProgress.value + progressDelta).coerceIn(0f, 1f)
                                                scope.launch {
                                                    searchProgress.snapTo(newProgress)
                                                }
                                            }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })

                                // Touch released
                                if (gestureDirection == "vertical") {
                                    val swipeDuration = System.currentTimeMillis() - startTime
                                    val isFlingUp = swipeDuration < 250 && (-accumulatedDy) > 30f * density
                                    if (searchProgress.value > 0.15f || isFlingUp) {
                                        scope.launch {
                                            searchProgress.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                            )
                                            onOpenSearch()
                                        }
                                    } else {
                                        scope.launch {
                                            searchProgress.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                            )
                                        }
                                    }
                                } else {
                                    // Tap gesture
                                    playSoundAndHaptic()
                                    scope.launch {
                                        searchProgress.animateTo(
                                            targetValue = 1f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                        )
                                        onOpenSearch()
                                    }
                                }
                            }
                        }
                    }
                    .onGloballyPositioned { coords ->
                        onSearchBoundsChanged(coords.boundsInRoot())
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = dockContentColor,
                        modifier = Modifier.size(if (isTrackLoaded) 24.dp else 20.dp)
                    )
                    AnimatedVisibility(
                        visible = !isTrackLoaded,
                        enter = fadeIn() + expandHorizontally(),
                        exit = fadeOut() + shrinkHorizontally()
                    ) {
                        Row {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Search",
                                color = dockContentColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(spacing1))

            // 2. Now Playing Tile (middle)
            if (tileWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationY = tileOffsetY.value
                        }
                        .shadow(elevation = 6.dp, shape = RoundedCornerShape(30.dp))
                        .width(tileWidth)
                        .height(60.dp)
                        .clip(RoundedCornerShape(30.dp))
                        .background(dockBgColor)
                        .border(
                            width = 1.dp,
                            color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                            shape = RoundedCornerShape(30.dp)
                        )
                        .onGloballyPositioned { coords ->
                            tileWidthPx = coords.size.width.toFloat()
                            // Only publish the tile rect once its width has settled.
                            // While the dock is still animating in from zero width
                            // (e.g. the first track after launch) the player opens
                            // from the derived dock-sized fallback instead of a
                            // half-grown sliver.
                            val settledWidthPx = (maxWidth - 144.dp).value * density
                            if (kotlin.math.abs(coords.size.width - settledWidthPx) <= density * 2f) {
                                onTileBoundsChanged(coords.boundsInRoot())
                            }
                        }
                        .pointerInput(isTrackLoaded, tileWidthPx) {
                            val thresholdPx = 15f * density
                            awaitPointerEventScope {
                                while (true) {
                                    val down = awaitFirstDown()
                                    var startTime = System.currentTimeMillis()
                                    var accumulatedDx = 0f
                                    var accumulatedDy = 0f
                                    var gestureDirection: String? = null

                                    do {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull() ?: break
                                        if (change.pressed) {
                                            val position = change.position
                                            val prevPosition = change.previousPosition
                                            val deltaX = position.x - prevPosition.x
                                            val deltaY = position.y - prevPosition.y

                                            if (gestureDirection == null) {
                                                accumulatedDx += deltaX
                                                accumulatedDy += deltaY
                                                val distSq = accumulatedDx * accumulatedDx + accumulatedDy * accumulatedDy
                                                if (distSq >= thresholdPx * thresholdPx) {
                                                    if (kotlin.math.abs(accumulatedDx) > kotlin.math.abs(accumulatedDy)) {
                                                        gestureDirection = "horizontal"
                                                    } else {
                                                        gestureDirection = "vertical"
                                                    }
                                                    change.consume()
                                                }
                                            } else {
                                                change.consume()
                                                if (gestureDirection == "horizontal") {
                                                    val newOffset = contentOffsetX.value + deltaX
                                                    scope.launch {
                                                        contentOffsetX.snapTo(newOffset)
                                                    }
                                                } else {
                                                    if (deltaY > 0) {
                                                        if (fullPlayerProgress.value > 0f) {
                                                            val progressDelta = -deltaY / screenHeightPx
                                                            val newProgress = (fullPlayerProgress.value + progressDelta).coerceIn(0f, 1f)
                                                            scope.launch {
                                                                fullPlayerProgress.snapTo(newProgress)
                                                            }
                                                        } else if (tileOffsetY.value >= 0f) {
                                                            val newTileOffset = tileOffsetY.value + deltaY
                                                            scope.launch {
                                                                tileOffsetY.snapTo(newTileOffset)
                                                            }
                                                        }
                                                    } else if (deltaY < 0 && tileOffsetY.value == 0f) {
                                                        val progressDelta = -deltaY / screenHeightPx
                                                        val newProgress = (fullPlayerProgress.value + progressDelta).coerceIn(0f, 1f)
                                                        scope.launch {
                                                            fullPlayerProgress.snapTo(newProgress)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })

                                    // Touch released
                                    if (gestureDirection == "horizontal") {
                                        val threshold = 0.4f * tileWidthPx
                                        val currentOffset = contentOffsetX.value
                                        if (currentOffset < -threshold && nextSongTitle != null) {
                                            scope.launch {
                                                contentOffsetX.animateTo(
                                                    targetValue = -tileWidthPx,
                                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                                )
                                                onNextSong()
                                                contentOffsetX.snapTo(0f)
                                            }
                                        } else if (currentOffset > threshold && prevSongTitle != null) {
                                            scope.launch {
                                                contentOffsetX.animateTo(
                                                    targetValue = tileWidthPx,
                                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                                )
                                                onPreviousSong()
                                                contentOffsetX.snapTo(0f)
                                            }
                                        } else {
                                            scope.launch {
                                                contentOffsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                                )
                                            }
                                        }
                                    } else if (gestureDirection == "vertical") {
                                        if (tileOffsetY.value > 0f) {
                                            val dismissThreshold = 30f * density
                                            if (tileOffsetY.value > dismissThreshold) {
                                                scope.launch {
                                                    tileOffsetY.animateTo(
                                                        targetValue = 150f * density,
                                                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                                    )
                                                    onDismiss()
                                                    tileOffsetY.snapTo(0f)
                                                }
                                            } else {
                                                scope.launch {
                                                    tileOffsetY.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                                    )
                                                }
                                            }
                                        } else if (fullPlayerProgress.value > 0f) {
                                            val swipeDuration = System.currentTimeMillis() - startTime
                                            val isFlingUp = swipeDuration < 250 && (-accumulatedDy) > 30f * density
                                            if (fullPlayerProgress.value > 0.15f || isFlingUp) {
                                                scope.launch {
                                                    fullPlayerProgress.animateTo(
                                                        targetValue = 1f,
                                                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                                    )
                                                    onOpenFullPlayer()
                                                }
                                            } else {
                                                scope.launch {
                                                    fullPlayerProgress.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        // Tap gesture
                                        scope.launch {
                                            fullPlayerProgress.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                            )
                                            onOpenFullPlayer()
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    // ViewPager-like sliding inner content
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = contentOffsetX.value
                                }
                        ) {
                            TileSongContent(
                                title = currentSongTitle,
                                artist = currentSongArtist,
                                artwork = currentSongArtwork,
                                onPrimaryColor = dockContentColor,
                                progressFraction = progressFraction,
                                onPlayPauseClick = {
                                    playSoundAndHaptic()
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                            )
                        }

                        if (nextSongTitle != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        translationX = contentOffsetX.value + tileWidthPx
                                    }
                            ) {
                                TileSongContent(
                                    title = nextSongTitle,
                                    artist = nextSongArtist,
                                    artwork = nextSongArtwork,
                                    onPrimaryColor = dockContentColor
                                )
                            }
                        }

                        if (prevSongTitle != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        translationX = contentOffsetX.value - tileWidthPx
                                    }
                            ) {
                                TileSongContent(
                                    title = prevSongTitle,
                                    artist = prevSongArtist,
                                    artwork = prevSongArtwork,
                                    onPrimaryColor = dockContentColor
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(if (isTrackLoaded) spacing2 else 0.dp))

            // 3. Library Button
            Box(
                modifier = Modifier
                    .shadow(elevation = 6.dp, shape = CircleShape)
                    .width(libraryWidth)
                    .height(60.dp)
                    .clip(CircleShape)
                    .background(dockBgColor)
                    .border(
                        width = 1.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                        shape = CircleShape
                    )
                    .pointerInput(isTrackLoaded) {
                        val thresholdPx = 15f * density
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown()
                                var startTime = System.currentTimeMillis()
                                var accumulatedDy = 0f
                                var gestureDirection: String? = null

                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    if (change.pressed) {
                                        val deltaY = change.position.y - change.previousPosition.y

                                        if (gestureDirection == null) {
                                            accumulatedDy += deltaY
                                            if (kotlin.math.abs(accumulatedDy) >= thresholdPx) {
                                                gestureDirection = "vertical"
                                                change.consume()
                                            }
                                        } else {
                                            change.consume()
                                            // vertical drag
                                            if (deltaY < 0) { // dragging up
                                                val progressDelta = -deltaY / screenHeightPx
                                                val newProgress = (libraryProgress.value + progressDelta).coerceIn(0f, 1f)
                                                scope.launch {
                                                    libraryProgress.snapTo(newProgress)
                                                }
                                            } else if (deltaY > 0 && libraryProgress.value > 0f) { // dragging down
                                                val progressDelta = -deltaY / screenHeightPx
                                                val newProgress = (libraryProgress.value + progressDelta).coerceIn(0f, 1f)
                                                scope.launch {
                                                    libraryProgress.snapTo(newProgress)
                                                }
                                            }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })

                                // Touch released
                                if (gestureDirection == "vertical") {
                                    val swipeDuration = System.currentTimeMillis() - startTime
                                    val isFlingUp = swipeDuration < 250 && (-accumulatedDy) > 30f * density
                                    if (libraryProgress.value > 0.15f || isFlingUp) {
                                        scope.launch {
                                            libraryProgress.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                            )
                                            onOpenLibrary()
                                        }
                                    } else {
                                        scope.launch {
                                            libraryProgress.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                            )
                                        }
                                    }
                                } else {
                                    // Tap gesture
                                    playSoundAndHaptic()
                                    scope.launch {
                                        libraryProgress.animateTo(
                                            targetValue = 1f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                        )
                                        onOpenLibrary()
                                    }
                                }
                            }
                        }
                    }
                    .onGloballyPositioned { coords ->
                        onLibraryBoundsChanged(coords.boundsInRoot())
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = if (currentScreen == AppScreen.PLAYLISTS || libraryProgress.value > 0.5f) Icons.Filled.LibraryMusic else Icons.Outlined.LibraryMusic,
                        contentDescription = "Library",
                        tint = dockContentColor,
                        modifier = Modifier.size(if (isTrackLoaded) 24.dp else 20.dp)
                    )
                    AnimatedVisibility(
                        visible = !isTrackLoaded,
                        enter = fadeIn() + expandHorizontally(),
                        exit = fadeOut() + shrinkHorizontally()
                    ) {
                        Row {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Library",
                                color = dockContentColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EqualizerWaveform() {
    val dotHeights = listOf(
        1, 1, 2, 1, 3, 1, 4, 1, 5, 1, 3, 1, 2, 1, 2, 1, 2, 1, 5, 1, 4, 1, 2, 1, 3, 1, 2, 1, 1
    )
    val primaryColor = MaterialTheme.colorScheme.primary

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.padding(vertical = 12.dp)
    ) {
        dotHeights.forEach { height ->
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                repeat(height) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(primaryColor)
                    )
                }
            }
        }
    }
}

@Composable
fun CommunityPlaylistsView(
    playlists: List<CommunityPlaylistData>,
    isLoading: Boolean,
    textColor: Color,
    primaryColor: Color,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {},
    onPlaylistClick: (CommunityPlaylistData) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "From the community",
            color = primaryColor,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (isLoading || playlists.isEmpty()) {
            CommunityPlaylistSkeleton()
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(end = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(playlists) { data ->
                    CommunityPlaylistCard(
                        data = data,
                        textColor = textColor,
                        primaryColor = primaryColor,
                        onPlayPlaylist = onPlayPlaylist,
                        onPlaySong = onPlaySong,
                        onSongLongPress = onSongLongPress,
                        onPlaylistClick = onPlaylistClick
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CommunityPlaylistCard(
    data: CommunityPlaylistData,
    textColor: Color,
    primaryColor: Color,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {},
    onPlaylistClick: (CommunityPlaylistData) -> Unit
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }
    val longPressAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }

    val coroutineScope = rememberCoroutineScope()
    val playlist = data.playlist
    val songs = data.songs

    var showSaveDialog by remember { mutableStateOf(false) }
    var isSavingPlaylist by remember { mutableStateOf(false) }

    val isDark = MaterialTheme.colorScheme.background == Color.Black
    val cardBg = if (isDark) Color(0xFF141414) else Color(0xFFF7F7F7)
    val cardBorderColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)

    Card(
        modifier = Modifier
            .width(310.dp)
            .border(1.dp, cardBorderColor, RoundedCornerShape(24.dp))
            .clickable {
                playSoundAndHaptic()
                onPlaylistClick(data)
            },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header: 2x2 Collage and Title/Subtitle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Collage Artwork Box
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Gray.copy(alpha = 0.1f))
                ) {
                    val collageThumbs = songs.take(4).map { it.thumbnail }
                    if (collageThumbs.size >= 4) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(modifier = Modifier.weight(1f)) {
                                AsyncImage(
                                    model = collageThumbs[0],
                                    contentDescription = null,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    contentScale = ContentScale.Crop
                                )
                                AsyncImage(
                                    model = collageThumbs[1],
                                    contentDescription = null,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Row(modifier = Modifier.weight(1f)) {
                                AsyncImage(
                                    model = collageThumbs[2],
                                    contentDescription = null,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    contentScale = ContentScale.Crop
                                )
                                AsyncImage(
                                    model = collageThumbs[3],
                                    contentDescription = null,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    } else {
                        // Fallback to single thumbnail
                        AsyncImage(
                            model = playlist.thumbnail ?: songs.firstOrNull()?.thumbnail,
                            contentDescription = playlist.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = playlist.title,
                        color = textColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = playlist.songCountText ?: "${songs.size} songs",
                        color = textColor.copy(alpha = 0.55f),
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Playlist songs list (up to 3 tracks)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                songs.take(3).forEach { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    playSoundAndHaptic()
                                    onPlaySong(song)
                                },
                                onLongClick = {
                                    longPressAndHaptic()
                                    onSongLongPress(song)
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = song.thumbnail,
                            contentDescription = song.title,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = song.title,
                                color = textColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.artists.joinToString(", ") { it.name },
                                color = textColor.copy(alpha = 0.5f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Centered Controls row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Play Button
                IconButton(
                    onClick = {
                        playSoundAndHaptic()
                        onPlayPlaylist(playlist.title, songs, 0)
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(primaryColor)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play Playlist",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Shuffle Button (Shuffle and play)
                IconButton(
                    onClick = {
                        playSoundAndHaptic()
                        if (songs.isNotEmpty()) {
                            onPlayPlaylist(playlist.title, songs.shuffled(), 0)
                        }
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(44.dp)
                        .border(1.dp, textColor.copy(alpha = 0.35f), CircleShape)
                        .clip(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Shuffle and Play",
                        tint = textColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Save to library Button
                IconButton(
                    onClick = {
                        playSoundAndHaptic()
                        if (SessionManager.isUserSignedIn(context)) {
                            showSaveDialog = true
                        } else {
                            coroutineScope.launch {
                                isSavingPlaylist = true
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching {
                                        LocalPlaylistManager.savePlaylistSnapshot(context, playlist.title, songs)
                                    }.isSuccess
                                }
                                isSavingPlaylist = false
                                Toast.makeText(
                                    context,
                                    if (ok) "Saved '${playlist.title}' as a local playlist"
                                    else "Failed to save playlist.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(44.dp)
                        .border(1.dp, textColor.copy(alpha = 0.35f), CircleShape)
                        .clip(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlaylistAdd,
                        contentDescription = "Save Playlist to Library",
                        tint = textColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        SavePlaylistDialog(
            show = showSaveDialog,
            playlistName = playlist.title,
            isSignedIn = true,
            isSaving = isSavingPlaylist,
            onDismiss = { showSaveDialog = false },
            onSave = { asLocal ->
                showSaveDialog = false
                coroutineScope.launch {
                    isSavingPlaylist = true
                    val ok = withContext(Dispatchers.IO) {
                        if (asLocal) {
                            runCatching {
                                LocalPlaylistManager.savePlaylistSnapshot(context, playlist.title, songs)
                            }.isSuccess
                        } else {
                            YouTube.likePlaylist(playlist.id, true).isSuccess
                        }
                    }
                    isSavingPlaylist = false
                    Toast.makeText(
                        context,
                        if (ok) {
                            if (asLocal) "Saved '${playlist.title}' as a local playlist"
                            else "Saved '${playlist.title}' to your library!"
                        } else "Failed to save playlist.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }
}

@Composable
fun CommunityPlaylistSkeleton() {
    val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        repeat(2) {
            Card(
                modifier = Modifier
                    .width(310.dp)
                    .border(
                        1.dp,
                        Color.Gray.copy(alpha = 0.15f),
                        RoundedCornerShape(24.dp)
                    ),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Gray.copy(alpha = 0.05f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    // Header skeleton
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Gray.copy(alpha = alpha))
                        )

                        Spacer(modifier = Modifier.width(16.dp))

                        Column {
                            Box(
                                modifier = Modifier
                                    .width(120.dp)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Gray.copy(alpha = alpha))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .width(80.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Gray.copy(alpha = alpha))
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 3 song rows skeleton
                    repeat(3) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Gray.copy(alpha = alpha))
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Column {
                                Box(
                                    modifier = Modifier
                                        .width(140.dp)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Gray.copy(alpha = alpha))
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .width(90.dp)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Gray.copy(alpha = alpha))
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Controls skeleton
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.Gray.copy(alpha = alpha))
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CommunityPlaylistDetailView(
    data: CommunityPlaylistData,
    onBack: () -> Unit,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {},
    onNavigate: (AppScreen) -> Unit,
    textColor: Color,
    backgroundColor: Color,
    primaryColor: Color,
    modifier: Modifier = Modifier
) {
    val playlist = data.playlist
    val songs = data.songs

    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val view = androidx.compose.ui.platform.LocalView.current

    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }
    val longPressAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        playSoundAndHaptic()
                        onBack()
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
                    text = "Playlist View",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Artwork Collage/Single
                        Box(
                            modifier = Modifier
                                .size(180.dp)
                                .clip(RoundedCornerShape(32.dp))
                                .background(textColor.copy(alpha = 0.05f)),
                            contentAlignment = Alignment.Center
                        ) {
                            val collageThumbs = songs.take(4).map { it.thumbnail }
                            if (collageThumbs.size >= 4) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Row(modifier = Modifier.weight(1f)) {
                                        AsyncImage(
                                            model = collageThumbs[0],
                                            contentDescription = null,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            contentScale = ContentScale.Crop
                                        )
                                        AsyncImage(
                                            model = collageThumbs[1],
                                            contentDescription = null,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    Row(modifier = Modifier.weight(1f)) {
                                        AsyncImage(
                                            model = collageThumbs[2],
                                            contentDescription = null,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            contentScale = ContentScale.Crop
                                        )
                                        AsyncImage(
                                            model = collageThumbs[3],
                                            contentDescription = null,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            } else {
                                AsyncImage(
                                    model = playlist.thumbnail ?: songs.firstOrNull()?.thumbnail,
                                    contentDescription = playlist.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = playlist.title,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium,
                            color = textColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        val authorName = playlist.author?.name ?: "Community Curator"
                        Text(
                            text = "By $authorName • ${songs.size} songs",
                            fontSize = 14.sp,
                            color = Color.Gray,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
                        )

                        // Action Buttons (Play / Shuffle)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Button(
                                onClick = {
                                    playSoundAndHaptic()
                                    if (songs.isNotEmpty()) {
                                        onPlayPlaylist(playlist.title, songs, 0)
                                        onNavigate(AppScreen.RADIO)
                                    }
                                },
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = textColor,
                                    contentColor = backgroundColor
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Play", fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    playSoundAndHaptic()
                                    if (songs.isNotEmpty()) {
                                        val shuffled = songs.shuffled()
                                        onPlayPlaylist(playlist.title, shuffled, 0)
                                        onNavigate(AppScreen.RADIO)
                                    }
                                },
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.Gray.copy(alpha = 0.2f),
                                    contentColor = textColor
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Shuffle", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Shuffle", fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                itemsIndexed(songs) { index, song ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    playSoundAndHaptic()
                                    onPlayPlaylist(playlist.title, songs, index)
                                    onNavigate(AppScreen.RADIO)
                                },
                                onLongClick = {
                                    longPressAndHaptic()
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
                    }
                }
            }
        }
    }
}

@Composable
fun QuickPicksView(
    songs: List<SongItem>,
    isLoading: Boolean,
    textColor: Color,
    primaryColor: Color,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Quick picks",
                color = textColor,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            if (songs.isNotEmpty() && !isLoading) {
                val isDarkTheme = MaterialTheme.colorScheme.background == Color.Black
                val weatherBgColor = if (isDarkTheme) Color(0xFF16161A) else Color(0xFFF2F2F5)
                val weatherTextColor = if (isDarkTheme) Color.White else Color.Black
                val weatherBorderColor = if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)

                Box(
                    modifier = Modifier
                        .shadow(elevation = 6.dp, shape = CircleShape)
                        .clip(CircleShape)
                        .background(weatherBgColor)
                        .border(1.dp, weatherBorderColor, CircleShape)
                        .clickable { onPlayPlaylist("Quick Picks", songs, 0) }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Play all",
                        color = weatherTextColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (isLoading || songs.isEmpty()) {
            QuickPicksSkeleton()
        } else {
            val pagerState = rememberPagerState(pageCount = { songs.size })

            // Auto-scroll every 10 seconds
            LaunchedEffect(songs) {
                if (songs.isNotEmpty()) {
                    while (true) {
                        delay(10000)
                        val nextPage = (pagerState.currentPage + 1) % songs.size
                        pagerState.animateScrollToPage(
                            page = nextPage,
                            animationSpec = tween(durationMillis = 2000, easing = LinearOutSlowInEasing)
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(end = 48.dp),
                pageSpacing = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) { index ->
                val song = songs[index]
                val isSnapped = pagerState.currentPage == index

                // Very very slow, subtle zoom micro-animation (1.05f max scale, 4000ms animation duration)
                val zoomScale by animateFloatAsState(
                    targetValue = if (isSnapped) 1.05f else 1.00f,
                    animationSpec = tween(durationMillis = 4000, easing = LinearOutSlowInEasing),
                    label = "zoomScale"
                )

                QuickPicksCard(
                    song = song,
                    textColor = textColor,
                    primaryColor = primaryColor,
                    scale = zoomScale,
                    onClick = { onPlayPlaylist("Quick Picks", songs, index) },
                    onLongClick = { onSongLongPress(song) }
                )
            }
        }
    }
}

private fun String.toHighResThumbnail(): String {
    return when {
        contains("googleusercontent.com") -> {
            var url = this
            val wHRegex = "=[ws]\\d+-h\\d+.*".toRegex()
            if (url.contains(wHRegex)) {
                url = url.replace(wHRegex, "=w544-h544")
            } else {
                val sRegex = "=s\\d+.*".toRegex()
                if (url.contains(sRegex)) {
                    url = url.replace(sRegex, "=w544-h544")
                }
            }
            url
        }
        contains("ytimg.com") -> {
            if (contains("/default.jpg")) {
                replace("/default.jpg", "/hqdefault.jpg")
            } else {
                this
            }
        }
        else -> this
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickPicksCard(
    song: SongItem,
    textColor: Color,
    primaryColor: Color,
    scale: Float = 1.0f,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }
    val longPressAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }

    Box(
        modifier = Modifier
            .width(260.dp)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(
                onClick = {
                    playSoundAndHaptic()
                    onClick()
                },
                onLongClick = {
                    longPressAndHaptic()
                    onLongClick()
                }
            )
    ) {
        AsyncImage(
            model = song.thumbnail?.toHighResThumbnail(),
            contentDescription = song.title,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            contentScale = ContentScale.Crop
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.85f),
                            Color.Black.copy(alpha = 0.3f),
                            Color.Transparent
                        ),
                        endY = 300f
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
        ) {
            Text(
                text = song.title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = song.artists.joinToString(", ") { it.name },
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun QuickPicksSkeleton() {
    val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        repeat(2) {
            Box(
                modifier = Modifier
                    .width(260.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Gray.copy(alpha = alpha))
            )
        }
    }
}

@Composable
fun RecentsView(
    songs: List<SongItem>,
    isLoading: Boolean,
    textColor: Color,
    primaryColor: Color,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {},
    onShowAllClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recents",
                color = textColor,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            val isDarkTheme = MaterialTheme.colorScheme.background == Color.Black
            val weatherBgColor = if (isDarkTheme) Color(0xFF16161A) else Color(0xFFF2F2F5)
            val weatherTextColor = if (isDarkTheme) Color.White else Color.Black
            val weatherBorderColor = if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)

            Box(
                modifier = Modifier
                    .shadow(elevation = 6.dp, shape = CircleShape)
                    .clip(CircleShape)
                    .background(weatherBgColor)
                    .border(1.dp, weatherBorderColor, CircleShape)
                    .clickable { onShowAllClick() }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Show all",
                    color = weatherTextColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (isLoading) {
            RecentsSkeleton()
        } else if (songs.isEmpty()) {
            Text(
                text = "No recently listened songs.",
                color = textColor.copy(alpha = 0.4f),
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(end = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(songs.take(10)) { song ->
                    RecentsCard(
                        song = song,
                        textColor = textColor,
                        onPlaySong = onPlaySong,
                        onSongLongPress = onSongLongPress
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentsCard(
    song: SongItem,
    textColor: Color,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {}
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }
    val longPressAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }

    Column(
        modifier = Modifier
            .width(120.dp)
            .combinedClickable(
                onClick = {
                    playSoundAndHaptic()
                    onPlaySong(song)
                },
                onLongClick = {
                    longPressAndHaptic()
                    onSongLongPress(song)
                }
            )
    ) {
        AsyncImage(
            model = song.thumbnail,
            contentDescription = song.title,
            modifier = Modifier
                .size(120.dp)
                .clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Crop
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = song.title,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = "Song • ${song.artists.joinToString(", ") { it.name }}",
            color = textColor.copy(alpha = 0.55f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun RecentsSkeleton() {
    val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        repeat(3) {
            Column(modifier = Modifier.width(120.dp)) {
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Gray.copy(alpha = alpha))
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Gray.copy(alpha = alpha))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(11.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Gray.copy(alpha = alpha))
                )
            }
        }
    }
}

@Composable
fun RecentsHistoryDetailView(
    songs: List<SongItem>,
    onBack: () -> Unit,
    onPlaySong: (SongItem) -> Unit,
    textColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val view = androidx.compose.ui.platform.LocalView.current

    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        playSoundAndHaptic()
                        onBack()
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
                    text = "Listening History",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
            }

            if (songs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No listening history found.",
                        color = textColor.copy(alpha = 0.55f),
                        fontSize = 16.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(songs) { index, song ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    playSoundAndHaptic()
                                    onPlaySong(song)
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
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
                                    Text("🎵", fontSize = 24.sp)
                                }
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Song • ${song.artists.joinToString(", ") { it.name }}",
                                    fontSize = 13.sp,
                                    color = textColor.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Home YouTube Music shelves — personalized shelves returned by YouTube
// Music's own home feed (Mixed for you, Similar to <artist>, Featured
// playlists for you, Albums & singles, Charts, etc.) via the :innertube
// module's existing `YouTube.home()` API (no module changes).
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun HomeYTMusicShelvesView(
    shelves: List<HomePage.Section>,
    isLoading: Boolean,
    textColor: Color,
    onPlaySong: (SongItem) -> Unit,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onPlaylistClick: (CommunityPlaylistData) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {},
    onArtistClick: (ArtistItem) -> Unit = {}
) {
    if (isLoading && shelves.isEmpty()) {
        HomeShelfSkeleton()
        return
    }

    shelves.forEachIndexed { index, shelf ->
        if (index > 0) Spacer(modifier = Modifier.height(40.dp))

        HomeYTMusicShelf(
            shelf = shelf,
            textColor = textColor,
            onPlaySong = onPlaySong,
            onSongLongPress = onSongLongPress,
            onPlayPlaylist = onPlayPlaylist,
            onPlaylistClick = onPlaylistClick,
            onArtistClick = onArtistClick
        )
    }
}

@Composable
private fun HomeYTMusicShelf(
    shelf: HomePage.Section,
    textColor: Color,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onPlaylistClick: (CommunityPlaylistData) -> Unit,
    onArtistClick: (ArtistItem) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        val label = shelf.label
        Text(
            text = shelf.title,
            color = textColor,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(
                bottom = if (label.isNullOrBlank()) 12.dp else 2.dp
            )
        )

        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                color = textColor.copy(alpha = 0.55f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(end = 16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(shelf.items.take(12)) { item ->
                HomeYTMusicItemCard(
                    item = item,
                    textColor = textColor,
                    onPlaySong = onPlaySong,
                    onSongLongPress = onSongLongPress,
                    onPlayPlaylist = onPlayPlaylist,
                    onPlaylistClick = onPlaylistClick,
                    onArtistClick = onArtistClick
                )
            }
        }
    }
}

@Composable
private fun HomeYTMusicItemCard(
    item: YTItem,
    textColor: Color,
    onPlaySong: (SongItem) -> Unit,
    onSongLongPress: (SongItem) -> Unit,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onPlaylistClick: (CommunityPlaylistData) -> Unit,
    onArtistClick: (ArtistItem) -> Unit
) {
    when (item) {
        is SongItem -> RecentsCard(
            song = item,
            textColor = textColor,
            onPlaySong = onPlaySong,
            onSongLongPress = onSongLongPress
        )

        is AlbumItem -> HomeShelfAlbumCard(
            album = item,
            textColor = textColor,
            onPlayPlaylist = onPlayPlaylist,
            onSongLongPress = onSongLongPress
        )

        is PlaylistItem -> HomeShelfPlaylistCard(
            playlist = item,
            textColor = textColor,
            onPlaylistClick = onPlaylistClick,
            onSongLongPress = onSongLongPress
        )

        is ArtistItem -> HomeShelfArtistCard(
            artist = item,
            textColor = textColor,
            onArtistClick = onArtistClick
        )

        else -> Unit
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeShelfAlbumCard(
    album: AlbumItem,
    textColor: Color,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {}
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }
    val longPressAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }
    val coroutineScope = rememberCoroutineScope()
    var isLoadingRelease by remember { mutableStateOf(false) }
    // Resolved tracklist cache — populated on the first tap/long-press so the
    // Quick Action View opens instantly on subsequent long-presses.
    var cachedSongs by remember { mutableStateOf<List<SongItem>?>(null) }

    val resolveAlbumSongs: () -> Unit = {
        coroutineScope.launch {
            val songs = withContext(Dispatchers.IO) {
                runCatching { YouTube.albumSongs(album.playlistId, album).getOrNull() }
                    .getOrNull().orEmpty()
            }
            cachedSongs = songs
            isLoadingRelease = false
            if (songs.isNotEmpty()) {
                onPlayPlaylist(album.title, songs, 0)
            } else {
                Toast.makeText(context, "Couldn't load \"${album.title}\"", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val playAlbum = {
        if (!isLoadingRelease) {
            playSoundAndHaptic()
            val existing = cachedSongs
            if (!existing.isNullOrEmpty()) {
                onPlayPlaylist(album.title, existing, 0)
            } else {
                isLoadingRelease = true
                resolveAlbumSongs()
            }
        }
    }

    // Long-press opens the Quick Action View for the release's first song —
    // the same panel every other song row on Home uses. The tracklist is
    // resolved (and cached) on demand; the first fetch shows the panel as
    // soon as it arrives.
    val openQuickActions = {
        longPressAndHaptic()
        val existing = cachedSongs
        if (!existing.isNullOrEmpty()) {
            onSongLongPress(existing.first())
        } else if (!isLoadingRelease) {
            isLoadingRelease = true
            coroutineScope.launch {
                val songs = withContext(Dispatchers.IO) {
                    runCatching { YouTube.albumSongs(album.playlistId, album).getOrNull() }
                        .getOrNull().orEmpty()
                }
                cachedSongs = songs
                isLoadingRelease = false
                if (songs.isNotEmpty()) {
                    onSongLongPress(songs.first())
                } else {
                    Toast.makeText(context, "Couldn't load \"${album.title}\"", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .width(124.dp)
            .combinedClickable(
                onClick = { playAlbum() },
                onLongClick = { openQuickActions() }
            )
    ) {
        AsyncImage(
            model = album.thumbnail.toHighResThumbnail(),
            contentDescription = album.title,
            modifier = Modifier
                .size(124.dp)
                .clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Crop
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = album.title,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = buildString {
                append(album.artists.orEmpty().joinToString(", ") { it.name })
                album.year?.let {
                    if (isNotEmpty()) append(" • ")
                    append(it)
                }
            }.ifBlank { "Album" },
            color = textColor.copy(alpha = 0.55f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun HomeShelfSkeleton() {
    val infiniteTransition = rememberInfiniteTransition(label = "homeShelfShimmer")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .width(180.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Gray.copy(alpha = alpha))
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            repeat(3) {
                Column(modifier = Modifier.width(124.dp)) {
                    Box(
                        modifier = Modifier
                            .size(124.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Gray.copy(alpha = alpha))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Gray.copy(alpha = alpha))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.5f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Gray.copy(alpha = alpha))
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeShelfPlaylistCard(
    playlist: PlaylistItem,
    textColor: Color,
    onPlaylistClick: (CommunityPlaylistData) -> Unit,
    onSongLongPress: (SongItem) -> Unit = {}
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }
    val longPressAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }
    val coroutineScope = rememberCoroutineScope()
    var isLoadingPlaylist by remember(playlist.id) { mutableStateOf(false) }
    var cachedSongs by remember(playlist.id) { mutableStateOf<List<SongItem>?>(null) }
    var cachedPlaylist by remember(playlist.id) { mutableStateOf<PlaylistItem?>(null) }

    // Resolves the playlist's tracklist once (and caches it) so both the
    // playlist-detail tap and the Quick Action long-press open instantly
    // afterwards. Mirrors the other Home card loaders.
    val resolvePlaylist: (onLoaded: (PlaylistItem, List<SongItem>) -> Unit) -> Unit = { onLoaded ->
        val existing = cachedSongs
        if (existing != null) {
            onLoaded(cachedPlaylist ?: playlist, existing)
        } else if (!isLoadingPlaylist) {
            isLoadingPlaylist = true
            coroutineScope.launch {
                val page = withContext(Dispatchers.IO) {
                    runCatching { YouTube.playlist(playlist.id).getOrNull() }.getOrNull()
                }
                val songs = page?.songs.orEmpty()
                isLoadingPlaylist = false
                if (songs.isNotEmpty()) {
                    cachedSongs = songs
                    cachedPlaylist = page?.playlist ?: playlist
                    onLoaded(page?.playlist ?: playlist, songs)
                } else {
                    Toast.makeText(context, "Couldn't load \"${playlist.title}\"", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val openPlaylist = {
        if (!isLoadingPlaylist) {
            playSoundAndHaptic()
            resolvePlaylist { resolved, songs ->
                onPlaylistClick(CommunityPlaylistData(resolved, songs))
            }
        }
    }

    val openQuickActions = {
        if (!isLoadingPlaylist) {
            longPressAndHaptic()
            resolvePlaylist { _, songs ->
                songs.firstOrNull()?.let { onSongLongPress(it) }
            }
        }
    }

    Column(
        modifier = Modifier
            .width(124.dp)
            .combinedClickable(
                onClick = { openPlaylist() },
                onLongClick = { openQuickActions() }
            )
    ) {
        val thumbnail = playlist.thumbnail
        if (!thumbnail.isNullOrBlank()) {
            AsyncImage(
                model = thumbnail.toHighResThumbnail(),
                contentDescription = playlist.title,
                modifier = Modifier
                    .size(124.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Gray.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.QueueMusic,
                    contentDescription = playlist.title,
                    tint = textColor.copy(alpha = 0.6f),
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = playlist.title,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = listOfNotNull(
                playlist.author?.name?.takeIf { it.isNotBlank() },
                playlist.songCountText?.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { "Playlist" },
            color = textColor.copy(alpha = 0.55f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun HomeShelfArtistCard(
    artist: ArtistItem,
    textColor: Color,
    onArtistClick: (ArtistItem) -> Unit
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }

    Column(
        modifier = Modifier
            .width(124.dp)
            .clickable {
                playSoundAndHaptic()
                onArtistClick(artist)
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val thumbnail = artist.thumbnail
        if (!thumbnail.isNullOrBlank()) {
            AsyncImage(
                model = thumbnail.toHighResThumbnail(),
                contentDescription = artist.title,
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape)
                    .background(Color.Gray.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = artist.title,
                    tint = textColor,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = artist.title,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = "Artist",
            color = textColor.copy(alpha = 0.55f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Home "From your library" section — the user's own playlists (on-device
// local playlists + signed-in account playlists merged). Only rendered when
// the user has 3 or more playlists in total.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun FromYourLibraryView(
    playlists: List<HomeLibraryPlaylist>,
    isLoading: Boolean,
    textColor: Color,
    primaryColor: Color,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "From your library",
            color = textColor,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (isLoading && playlists.isEmpty()) {
            FromYourLibrarySkeleton()
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(end = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(playlists.take(10)) { playlist ->
                    LibraryPlaylistCard(
                        playlist = playlist,
                        textColor = textColor,
                        primaryColor = primaryColor,
                        onPlayPlaylist = onPlayPlaylist
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryPlaylistCard(
    playlist: HomeLibraryPlaylist,
    textColor: Color,
    primaryColor: Color,
    onPlayPlaylist: (String, List<SongItem>, Int) -> Unit
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playSoundAndHaptic = {
        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1.0f)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }
    val coroutineScope = rememberCoroutineScope()
    var isLoadingPlaylist by remember { mutableStateOf(false) }

    val playThisPlaylist = {
        if (!isLoadingPlaylist) {
            playSoundAndHaptic()
            if (playlist.isLocal) {
                // Local playlists already carry their songs in memory.
                if (playlist.songs.isNotEmpty()) {
                    onPlayPlaylist(playlist.name, playlist.songs, 0)
                } else {
                    Toast.makeText(context, "\"${playlist.name}\" is empty", Toast.LENGTH_SHORT).show()
                }
            } else {
                // Account playlists resolve their tracklist on tap.
                isLoadingPlaylist = true
                coroutineScope.launch {
                    val songs = withContext(Dispatchers.IO) {
                        runCatching { YouTube.playlist(playlist.id).getOrNull() }
                            .getOrNull()?.songs.orEmpty()
                    }
                    isLoadingPlaylist = false
                    if (songs.isNotEmpty()) {
                        onPlayPlaylist(playlist.name, songs, 0)
                    } else {
                        Toast.makeText(context, "Couldn't load \"${playlist.name}\"", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .width(124.dp)
            .combinedClickable(
                onClick = { playThisPlaylist() }
            )
    ) {
        Box(
            modifier = Modifier.size(124.dp)
        ) {
            if (!playlist.thumbnail.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.thumbnail.toHighResThumbnail(),
                    contentDescription = playlist.name,
                    modifier = Modifier
                        .size(124.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                // Grey artwork placeholder with a musical-note icon (matches
                // the local playlist cells in the Library grid).
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Gray.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = playlist.name,
                        tint = textColor.copy(alpha = 0.6f),
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = playlist.name,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = if (playlist.isLocal) "${playlist.songCountText} • Local playlist"
            else playlist.songCountText.ifBlank { "Playlist" },
            color = textColor.copy(alpha = 0.55f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun FromYourLibrarySkeleton() {
    val infiniteTransition = rememberInfiniteTransition(label = "libraryShimmer")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        repeat(3) {
            Column(modifier = Modifier.width(124.dp)) {
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Gray.copy(alpha = alpha))
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Gray.copy(alpha = alpha))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(11.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Gray.copy(alpha = alpha))
                )
            }
        }
    }
}