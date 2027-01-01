package com.tunespark.music.ui.screens

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Vibrator
import android.os.VibrationEffect
import android.os.Build
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.tunespark.music.AppScreen
import com.tunespark.music.cast.CastManager
import com.tunespark.music.lyrics.LyricsProviderRegistry
import com.tunespark.music.provider.AudioProviderIds
import com.tunespark.music.provider.SongLinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.outlined.Info
import android.widget.Toast
import com.metrolist.innertube.models.Album
import com.metrolist.innertube.models.Artist
import com.metrolist.innertube.models.SongItem
import com.tunespark.music.DownloadManager
import com.tunespark.music.LikedSongManager
import com.tunespark.music.NetworkStatus
import com.tunespark.music.provider.StreamMetadata
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.gestures.awaitFirstDown
import android.view.SoundEffectConstants
import android.view.HapticFeedbackConstants
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.animation.core.animateDpAsState
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LyricLine(val timestampMs: Long, val text: String)

/**
 * Briefing article metadata extracted from a commentary MediaItem.
 * Shown as an "Open Article" card while the briefing commentary plays.
 */
data class BriefingArticleUi(
    val url: String,
    val title: String,
    val source: String,
    val thumbnail: String
)

fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(java.util.Locale.US, "%d.%02d", minutes, seconds)
}

fun cleanYouTubeTitle(title: String): String {
    val cleanupPatterns = listOf(
        Regex("""\s*\(.*?((?i)official|video|audio|lyrics|lyric|visualizer|hd|hq|4k|remaster|remix|live|acoustic|version|edit|extended|radio|clean|explicit).*?\)"""),
        Regex("""\s*\[.*?((?i)official|video|audio|lyrics|lyric|visualizer|hd|hq|4k|remaster|remix|live|acoustic|version|edit|extended|radio|clean|explicit).*?\]"""),
        Regex("""\s*【.*?】"""),
        Regex("""\s*\|.*$"""),
        Regex("""\s*-\s*((?i)official|video|audio|lyrics|lyric|visualizer).*$"""),
        Regex("""\s*\((?i)feat\..*?\)"""),
        Regex("""\s*\((?i)ft\..*?\)"""),
        Regex("""\s*(?i)feat\..*$"""),
        Regex("""\s*(?i)ft\..*$""")
    )
    var cleaned = title.trim()
    for (pattern in cleanupPatterns) {
        cleaned = cleaned.replace(pattern, "")
    }
    return cleaned.trim()
}

fun parseLyricsToLines(rawLyrics: String): List<LyricLine> {
    val lines = rawLyrics.lines()
    val cleanLines = mutableListOf<LyricLine>()
    val timestampRegex = Regex("""^\[(\d{2}):(\d{2})(?:\.(\d{2,3}))?]""")
    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue
        if (trimmed.startsWith("[ti:") || trimmed.startsWith("[ar:") ||
            trimmed.startsWith("[al:") || trimmed.startsWith("[by:") ||
            trimmed.startsWith("[length:") || trimmed.startsWith("[re:") ||
            trimmed.startsWith("[ve:")) {
            continue
        }
        val matched = timestampRegex.find(trimmed)
        if (matched != null) {
            val min = matched.groupValues[1].toLongOrNull() ?: 0L
            val sec = matched.groupValues[2].toLongOrNull() ?: 0L
            val hundredthsOrMs = matched.groupValues.getOrNull(3)?.takeIf { it.isNotEmpty() }
            val ms = when (hundredthsOrMs?.length) {
                2 -> hundredthsOrMs.toLong() * 10
                3 -> hundredthsOrMs.toLong()
                else -> 0L
            }
            val timestampMs = min * 60 * 1000 + sec * 1000 + ms
            val lyricPart = trimmed.substring(matched.range.last + 1).trim()
            if (lyricPart.isNotEmpty()) {
                cleanLines.add(LyricLine(timestampMs, lyricPart))
            }
        } else {
            cleanLines.add(LyricLine(-1L, trimmed))
        }
    }
    return cleanLines
}

/**
 * Eases the list so [index] settles around [viewportFraction] of the way down
 * the viewport. The chase loop re-measures the live item offset on every frame,
 * so it stays perfectly smooth even while the focused line is growing.
 */
private suspend fun LazyListState.animateScrollToLyric(
    index: Int,
    viewportFraction: Float = 0.28f
) {
    if (index < 0 || index >= layoutInfo.totalItemsCount) return

    val targetOffset = (layoutInfo.viewportSize.height * viewportFraction)
        .roundToInt()
        .coerceAtLeast(0)
    val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }

    if (visibleItem == null) {
        // Far away (initial load or a seek tap): jump without animating, then
        // nudge the line down so it does not sit flush against the top edge.
        scrollToItem(index)
        if (targetOffset > 0) scrollBy(-targetOffset.toFloat())
        return
    }

    scroll {
        var lastValue = 0f
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 560,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
            )
        ) { currentValue, _ ->
            val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            if (item != null) {
                val remainingDelta = item.offset - targetOffset
                val denominator = 1f - lastValue
                val stepFraction = if (denominator > 0.001f) {
                    (currentValue - lastValue) / denominator
                } else {
                    1f
                }
                scrollBy(remainingDelta * stepFraction)
                lastValue = currentValue
            }
        }
    }
}

/**
 * Builds a karaoke-style annotated string: words are revealed as the track
 * plays. Word timings are interpolated from the line's start/end because the
 * providers expose line-level LRC timing; the interpolation is weighted by word
 * length so longer words stay lit a little longer. Only colours change, never
 * glyph metrics, so the line can never re-wrap mid-transition.
 */
private fun buildKaraokeText(
    text: String,
    wordRanges: List<IntRange>,
    progress: Float,
    textColor: Color,
    accentColor: Color,
    lineAlpha: Float
): AnnotatedString {
    if (wordRanges.isEmpty()) return AnnotatedString(text)

    val weights = wordRanges.map { (it.last - it.first + 2).toFloat() }
    val total = weights.sum().coerceAtLeast(1f)
    val sungChars = progress.coerceIn(0f, 1f) * total

    return buildAnnotatedString {
        append(text)
        var consumed = 0f
        wordRanges.forEachIndexed { i, range ->
            val weight = weights[i]
            val wordProgress = ((sungChars - consumed) / weight).coerceIn(0f, 1f)
            val alpha = lineAlpha * (0.55f + 0.45f * wordProgress)
            addStyle(
                SpanStyle(
                    color = lerp(textColor, accentColor, wordProgress).copy(alpha = alpha)
                ),
                range.first,
                range.last + 1
            )
            consumed += weight
        }
    }
}

/**
 * One line of lyrics.
 *
 * Layout is deliberately static: emphasis is applied with
 * [Modifier.graphicsLayer] (scale + translation) instead of font-size or width
 * changes, so words never re-wrap while a line grows. Lines below the active
 * one lift up with a small staggered delay, and the active line's words
 * highlight karaoke-style.
 */
/**
 * Single-line title/artist text that scrolls horizontally (marquee) whenever
 * the string is wider than the available space, matching the behaviour of
 * other music players. When it fits it stays still and keeps [textAlign].
 */
@Composable
private fun MarqueeText(
    text: String,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
    lineHeight: TextUnit = TextUnit.Unspecified
) {
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        lineHeight = lineHeight,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier.basicMarquee(
            iterations = Int.MAX_VALUE,
            initialDelayMillis = 1200,
            spacing = MarqueeSpacing(48.dp),
            velocity = 40.dp
        )
    )
}

@Composable
private fun LyricLineRow(
    text: String,
    index: Int,
    activeLyricIndex: Int,
    isPlaceholder: Boolean,
    textColor: Color,
    accentColor: Color,
    lineStartMs: Long,
    lineEndMs: Long,
    currentPositionMs: Long,
    seekTimestamp: Long?,
    onSeek: (Long) -> Unit
) {
    if (isPlaceholder) {
        Text(
            text = text,
            color = textColor.copy(alpha = 0.55f),
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 35.sp,
            letterSpacing = (-0.3).sp,
            textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.None
                )
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        )
        return
    }

    val isActive = index == activeLyricIndex
    val isFocused = isActive

    // Lines below the active one sit slightly lower and animate upwards with a
    // cascading delay as the focus moves down the song.
    val distanceBelow = (index - activeLyricIndex).coerceAtLeast(0)
    val cascadeDelay = distanceBelow.coerceAtMost(4) * 40

    // Every line other than the one currently being sung uses the same dimmed
    // opacity. There is deliberately no distance-based gradient here — the
    // active line alone carries full brightness.
    val targetAlpha = if (isActive) 1f else 0.45f

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(
            durationMillis = 440,
            delayMillis = cascadeDelay,
            easing = FastOutSlowInEasing
        ),
        label = "LyricAlpha"
    )

    val focus by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "LyricFocus"
    )

    val lift by animateDpAsState(
        targetValue = if (distanceBelow > 0) {
            (distanceBelow.coerceAtMost(4) * 1.5f).dp
        } else {
            0.dp
        },
        animationSpec = tween(
            durationMillis = 480,
            delayMillis = cascadeDelay,
            easing = FastOutSlowInEasing
        ),
        label = "LyricCascade"
    )

    val wordSyncEnabled = isActive && lineStartMs >= 0 && lineEndMs > lineStartMs
    val wordProgress = if (wordSyncEnabled) {
        ((currentPositionMs - lineStartMs).toFloat() / (lineEndMs - lineStartMs))
            .coerceIn(0f, 1f)
    } else {
        0f
    }
    val wordRanges = remember(text) {
        Regex("\\S+").findAll(text).map { it.range }.toList()
    }
    val displayText = remember(
        text,
        wordRanges,
        wordSyncEnabled,
        wordProgress,
        animatedAlpha,
        textColor,
        accentColor
    ) {
        if (wordSyncEnabled) {
            buildKaraokeText(
                text,
                wordRanges,
                wordProgress,
                textColor,
                accentColor,
                animatedAlpha
            )
        } else {
            AnnotatedString(text)
        }
    }

    // No leading rail/indent: every line starts at the left edge of the lyrics
    // column so the full width is available for the text. The active line is
    // still distinguished by brightness, weight and its subtle scale-up.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = lift.toPx() }
            // Keeps a little headroom on the right for the active line's 6%
            // scale-up so long lines never run into the screen edge.
            .padding(top = 2.dp, end = 18.dp, bottom = 2.dp)
    ) {
        Text(
            text = displayText,
            color = textColor.copy(alpha = animatedAlpha),
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 36.sp,
            letterSpacing = (-0.35).sp,
            style = LocalTextStyle.current.copy(
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.None
                )
            ),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val scale = 1f + 0.06f * focus
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    translationY = -1.dp.toPx() * focus
                }
                .then(
                    if (seekTimestamp != null) {
                        Modifier.clickable { onSeek(seekTimestamp) }
                    } else {
                        Modifier
                    }
                )
        )
    }
}

@Composable
fun DropIndicatorLine(
    isHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(
                color = if (isHighlighted) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(3.dp)
            )
    )
}

/** Builds a [SongItem] from the currently playing queue item so the Radio
 *  screen's three-dot menu can reuse the app-wide quick actions (share,
 *  download, add to playlist, info). Queue items only carry display metadata,
 *  which is everything those actions need. */
private fun mediaItemToSongItem(item: MediaItem?): SongItem? {
    if (item == null) return null
    val id = item.mediaId.substringBefore('#').trim()
    if (id.isBlank() || id.startsWith("commentary_")) return null
    val metadata = item.mediaMetadata
    val title = metadata.title?.toString()?.trim()
        ?.takeIf { it.isNotBlank() && it != "No Track Loaded" } ?: return null
    val artists = metadata.artist?.toString()
        ?.split(", ")
        ?.filter { it.isNotBlank() }
        ?.map { Artist(name = it, id = null) }
        .orEmpty()
    val albumName = StreamMetadata.album(metadata)?.takeIf { it.isNotBlank() }
    return SongItem(
        id = id,
        title = title,
        artists = artists,
        album = albumName?.let { Album(name = it, id = "") },
        duration = StreamMetadata.durationSeconds(metadata),
        thumbnail = metadata.artworkUri?.toString() ?: ""
    )
}

/**
 * Wraps a queue row with a horizontal swipe-to-remove gesture. The row follows
 * the finger and reveals a red "Remove" hint behind it; releasing past the
 * distance threshold — or throwing it quickly — animates the row off-screen and
 * invokes [onRemove]. The gesture is disabled whenever [swipeEnabled] is false,
 * which the Up Next list ties to the long-press reorder state so the two
 * gestures never compete.
 */
@Composable
private fun SwipeToRemoveQueueRow(
    mediaId: String,
    swipeEnabled: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val thresholdPx = remember(density, configuration.screenWidthDp) {
        with(density) {
            maxOf(96.dp.toPx(), configuration.screenWidthDp.dp.toPx() * 0.30f)
        }
    }
    val flingVelocityPxPerSecond = remember(density) { with(density) { 700.dp.toPx() } }
    val minFlingDistancePx = remember(density) { with(density) { 28.dp.toPx() } }
    val maxDragPx = remember(density, configuration.screenWidthDp) {
        with(density) { (configuration.screenWidthDp.dp.toPx() * 0.55f).coerceAtLeast(180.dp.toPx()) }
    }
    val exitPx = remember(density, configuration.screenWidthDp) {
        with(density) { configuration.screenWidthDp.dp.toPx() }
    }
    val offsetX = remember(mediaId) { Animatable(0f) }
    var isRemoving by remember(mediaId) { mutableStateOf(false) }
    val swipeColor = Color(0xFFFF3B30)

    Box(modifier = modifier) {
        // Background reveal behind the row.
        Row(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    // Stay fully transparent at rest so queue rows keep their
                    // original background; the red reveal only appears while
                    // the row is being swiped.
                    alpha = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(12.dp))
                .background(swipeColor.copy(alpha = 0.14f))
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            QueueRemoveHint(
                positiveDrag = true,
                offsetProvider = { offsetX.value },
                thresholdPx = thresholdPx,
                color = swipeColor
            )
            QueueRemoveHint(
                positiveDrag = false,
                offsetProvider = { offsetX.value },
                thresholdPx = thresholdPx,
                color = swipeColor
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
                .pointerInput(mediaId, swipeEnabled, isRemoving) {
                    if (!swipeEnabled || isRemoving) return@pointerInput
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = { velocityTracker.resetTracking() },
                        onDragCancel = {
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        },
                        onDragEnd = {
                            val velocityX = velocityTracker.calculateVelocity().x
                            val currentOffset = offsetX.value
                            val absOffset = abs(currentOffset)
                            val shouldRemove = !isRemoving && (
                                absOffset >= thresholdPx ||
                                    (abs(velocityX) >= flingVelocityPxPerSecond &&
                                        absOffset >= minFlingDistancePx)
                                )
                            if (shouldRemove) {
                                isRemoving = true
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                val direction = when {
                                    absOffset >= minFlingDistancePx ->
                                        if (currentOffset >= 0f) 1f else -1f
                                    velocityX >= 0f -> 1f
                                    else -> -1f
                                }
                                scope.launch {
                                    offsetX.animateTo(
                                        targetValue = direction * exitPx,
                                        animationSpec = tween(
                                            durationMillis = 180,
                                            easing = LinearOutSlowInEasing
                                        )
                                    )
                                    onRemove()
                                }
                            } else {
                                scope.launch {
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            }
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val target = (offsetX.value + dragAmount).coerceIn(-maxDragPx, maxDragPx)
                        scope.launch { offsetX.snapTo(target) }
                    }
                }
        ) {
            content()
        }
    }
}

@Composable
private fun QueueRemoveHint(
    positiveDrag: Boolean,
    offsetProvider: () -> Float,
    thresholdPx: Float,
    color: Color
) {
    Row(
        modifier = Modifier.graphicsLayer {
            val drag = offsetProvider()
            val active = if (positiveDrag) drag > 0f else drag < 0f
            alpha = if (active) (abs(drag) / thresholdPx).coerceIn(0f, 1f) else 0f
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = "Remove from queue",
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Remove",
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Shared row renderer for the Up Next queue (portrait and landscape). Wires the
 * tap-to-play action, vertical drag-reorder transform, swipe-to-remove gesture
 * and the per-song three-dot button that opens Quick Action View.
 */
@Composable
private fun QueueSongRow(
    item: MediaItem,
    isCurrent: Boolean,
    isCommentary: Boolean,
    isDragged: Boolean,
    swipeEnabled: Boolean,
    dragOffsetProvider: () -> Float,
    textColor: Color,
    secondaryColor: Color,
    commentaryTitleColor: Color? = null,
    onSelect: () -> Unit,
    onQuickAction: ((SongItem, String) -> Unit)?,
    onRemove: () -> Unit
) {
    val title = item.mediaMetadata.title?.toString() ?: "Unknown Song"
    val artist = item.mediaMetadata.artist?.toString() ?: "Unknown Artist"
    val artworkUri = item.mediaMetadata.artworkUri
    val songItem = remember(item) { mediaItemToSongItem(item) }

    SwipeToRemoveQueueRow(
        mediaId = item.mediaId,
        swipeEnabled = swipeEnabled,
        onRemove = onRemove,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(if (isDragged) 10f else 1f)
                .graphicsLayer {
                    if (isDragged) {
                        translationY = dragOffsetProvider()
                        scaleX = 1.05f
                        scaleY = 1.05f
                        shadowElevation = 8.dp.toPx()
                    }
                }
                .clip(RoundedCornerShape(12.dp))
                .background(
                    when {
                        isCurrent -> secondaryColor
                        isDragged -> secondaryColor.copy(alpha = 0.15f)
                        else -> Color.Transparent
                    }
                )
                .clickable(enabled = swipeEnabled && !isDragged) { onSelect() }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(secondaryColor)
            ) {
                if (artworkUri != null) {
                    AsyncImage(
                        model = artworkUri.toString(),
                        contentDescription = "Queue Artwork",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else if (isCommentary) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✨", fontSize = 20.sp)
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🎵", fontSize = 20.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                    color = if (isCommentary && commentaryTitleColor != null) commentaryTitleColor else textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = artist,
                    fontSize = 12.sp,
                    color = textColor.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onQuickAction != null && songItem != null) {
                IconButton(
                    onClick = { onQuickAction(songItem, item.mediaId) },
                    enabled = swipeEnabled && !isDragged,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More actions for $title",
                        tint = textColor.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun RadioTabBar(
    activeTab: String,
    onTabSelected: (String) -> Unit,
    currentVideoId: String?,
    currentSongTitle: String,
    currentSongArtist: String,
    currentSong: SongItem?,
    isSignedIn: Boolean,
    isCasting: Boolean,
    onCastClick: () -> Unit,
    onQuickAction: (SongItem, QuickActionDialog) -> Unit = { _, _ -> },
    downloadsVersion: Int = 0,
    onDownloadsChanged: () -> Unit = {},
    primaryColor: Color,
    onPrimaryColor: Color,
    secondaryColor: Color,
    onSecondaryColor: Color,
    textColor: Color,
    view: android.view.View,
    audioManager: AudioManager,
    context: Context,
    scope: kotlinx.coroutines.CoroutineScope,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // Tall enough for the largest (44 dp) action tier so nothing clips.
            .height(44.dp)
    ) {
        // Fit all five actions on any phone width: gaps, pill padding and
        // button sizes tighten on narrower layouts instead of clipping.
        val compact = maxWidth < 330.dp
        val ultraCompact = maxWidth < 280.dp
        val actionGap = when {
            ultraCompact -> 4.dp
            compact -> 6.dp
            else -> 8.dp
        }
        val actionSize = when {
            ultraCompact -> 36.dp
            compact -> 40.dp
            else -> 44.dp
        }
        val actionIconSize = when {
            ultraCompact -> 18.dp
            compact -> 20.dp
            else -> 22.dp
        }
        val pillPadding = when {
            ultraCompact -> 10.dp
            compact -> 12.dp
            else -> 16.dp
        }
        val pillFontSize = when {
            ultraCompact -> 11.sp
            compact -> 12.sp
            else -> 13.sp
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(actionGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Single evenly spaced, left-aligned action row:
            // Lyrics, Up Next, Like, Cast and Share.
            // Lyrics Pill
            Box(
                modifier = Modifier
                    .height(actionSize)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (activeTab == "lyrics") primaryColor else secondaryColor)
                    .clickable {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        val newTab = if (activeTab == "lyrics") "none" else "lyrics"
                        onTabSelected(newTab)
                    }
                    .padding(horizontal = pillPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Lyrics",
                    color = if (activeTab == "lyrics") onPrimaryColor else onSecondaryColor,
                    fontSize = pillFontSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            // Up Next Pill
            Box(
                modifier = Modifier
                    .height(actionSize)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (activeTab == "queue") primaryColor else secondaryColor)
                    .clickable {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        val newTab = if (activeTab == "queue") "none" else "queue"
                        onTabSelected(newTab)
                    }
                    .padding(horizontal = pillPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Up Next",
                    color = if (activeTab == "queue") onPrimaryColor else onSecondaryColor,
                    fontSize = pillFontSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            val isLiked = currentVideoId != null && LikedSongManager.isLiked(currentVideoId)

            // Like Button
            Box(
                modifier = Modifier
                    .size(actionSize)
                    .clip(CircleShape)
                    .background(secondaryColor)
                    .clickable {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        if (!isSignedIn) {
                            Toast.makeText(context, "Sign in to like songs", Toast.LENGTH_SHORT).show()
                        } else if (currentVideoId != null && AudioProviderIds.isJioSaavnId(currentVideoId)) {
                            Toast.makeText(context, "JioSaavn tracks can't be liked in YouTube Music", Toast.LENGTH_SHORT).show()
                        } else if (currentVideoId != null) {
                            scope.launch {
                                LikedSongManager.toggleLike(currentVideoId, context)
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike" else "Like",
                    tint = if (isLiked) Color(0xFFFF0000) else if (!isSignedIn || currentVideoId == null) textColor.copy(alpha = 0.35f) else onSecondaryColor,
                    modifier = Modifier.size(actionIconSize)
                )
            }

            // Cast Button
            Box(
                modifier = Modifier
                    .size(actionSize)
                    .clip(CircleShape)
                    .background(secondaryColor)
                    .clickable {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onCastClick()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCasting) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    contentDescription = if (isCasting) "Casting" else "Cast",
                    tint = if (isCasting) Color(0xFFFF0000) else onSecondaryColor,
                    modifier = Modifier.size(actionIconSize)
                )
            }

            // More menu: Share, Download, Add to playlist and Info. The old
            // standalone Share button became this three-dot menu so the radio
            // screen exposes the same actions as everywhere else in the app.
            var menuExpanded by remember { mutableStateOf(false) }
            var downloadsTick by remember { mutableIntStateOf(0) }
            var isDownloading by remember { mutableStateOf(false) }
            var isRemovingDownload by remember { mutableStateOf(false) }
            var showRemoveDownloadDialog by remember { mutableStateOf(false) }
            val isDownloaded = remember(currentSong?.id, downloadsVersion, downloadsTick) {
                currentSong?.let { DownloadManager.isDownloaded(context, it.id) } == true
            }

            fun shareCurrentSong() {
                val song = currentSong ?: return
                val artist = song.artists.joinToString(", ") { it.name }
                val shareUrl = SongLinks.shareUrl(song.id, song.title, artist)
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "${song.title} - $artist")
                    putExtra(Intent.EXTRA_TEXT, shareUrl)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share song"))
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(actionSize)
                        .clip(CircleShape)
                        .background(secondaryColor)
                        .clickable(enabled = currentVideoId != null) {
                            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            menuExpanded = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = if (currentVideoId == null) textColor.copy(alpha = 0.35f) else onSecondaryColor,
                        modifier = Modifier.size(actionIconSize)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        enabled = currentSong != null,
                        onClick = {
                            menuExpanded = false
                            shareCurrentSong()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                when {
                                    isDownloading -> "Downloading…"
                                    isDownloaded -> "Downloaded"
                                    else -> "Download"
                                }
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                contentDescription = null
                            )
                        },
                        enabled = currentSong != null && !isDownloading && !isRemovingDownload,
                        onClick = {
                            menuExpanded = false
                            val song = currentSong ?: return@DropdownMenuItem
                            if (isDownloaded) {
                                // Already downloaded — offer removal through a
                                // confirmation instead of disabling the action.
                                showRemoveDownloadDialog = true
                                return@DropdownMenuItem
                            }
                            if (!NetworkStatus.isOnline(context)) {
                                Toast.makeText(context, "Connect to the internet to download", Toast.LENGTH_SHORT).show()
                                return@DropdownMenuItem
                            }
                            isDownloading = true
                            scope.launch {
                                val ok = DownloadManager.downloadSong(context, song)
                                isDownloading = false
                                downloadsTick++
                                if (ok) {
                                    onDownloadsChanged()
                                    Toast.makeText(context, "Downloaded '${song.title}'", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Couldn't download '${song.title}'", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to playlist") },
                        leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null) },
                        enabled = currentSong != null,
                        onClick = {
                            menuExpanded = false
                            val song = currentSong ?: return@DropdownMenuItem
                            onQuickAction(song, QuickActionDialog.ADD_TO_PLAYLIST)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Info") },
                        leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                        enabled = currentSong != null,
                        onClick = {
                            menuExpanded = false
                            val song = currentSong ?: return@DropdownMenuItem
                            onQuickAction(song, QuickActionDialog.INFO)
                        }
                    )
                }

                if (showRemoveDownloadDialog) {
                    val songToRemove = currentSong
                    AlertDialog(
                        onDismissRequest = { showRemoveDownloadDialog = false },
                        title = { Text("Remove download?") },
                        text = {
                            Text(
                                "'${songToRemove?.title ?: "This song"}' will be deleted from this device. You can download it again when you're online."
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showRemoveDownloadDialog = false
                                    if (songToRemove == null) return@TextButton
                                    isRemovingDownload = true
                                    scope.launch {
                                        // deleteSong already hops to Dispatchers.IO.
                                        DownloadManager.deleteSong(context, songToRemove.id)
                                        isRemovingDownload = false
                                        downloadsTick++
                                        onDownloadsChanged()
                                        Toast.makeText(context, "Removed download", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Text("Remove", color = Color(0xFFFF0000))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showRemoveDownloadDialog = false }) {
                                Text("Cancel")
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun RadioScreen(
    exoPlayer: Player,
    playQueue: List<MediaItem>,
    currentTrackIndex: Int,
    currentSongTitle: String,
    currentSongArtist: String,
    currentSongArtwork: String?,
    nowPlayingSourceLine: String? = null,
    isPlaying: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    statusMessage: String,
    hasPreviousTrack: Boolean,
    hasNextTrack: Boolean,
    onNavigate: (AppScreen) -> Unit,
    onStopRadio: () -> Unit,
    lyricsLines: List<LyricLine>,
    isLyricsLoading: Boolean,
    lyricsProviderId: String? = null,
    lyricsProviderOverride: String? = null,
    onLyricsProviderSelected: (String?) -> Unit = {},
    onOpenQuickActionForSong: (SongItem, QuickActionDialog) -> Unit = { _, _ -> },
    onOpenQuickActionForQueueSong: (SongItem, String) -> Unit = { _, _ -> },
    onArtistClick: (String, String) -> Unit = { _, _ -> },
    downloadsVersion: Int = 0,
    onDownloadsChanged: () -> Unit = {},
    fullPlayerProgress: Animatable<Float, *>? = null,
    modifier: Modifier = Modifier
) {
    var isAodMode by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    // Full-screen player (portrait): hides the top controls, pulls the song
    // header to the top and swaps the action strip above the progress slider so
    // lyrics/up-next fill the screen. Kept here so the transition animation and
    // back-gesture handling stay in sync with the player layout.
    var isFullPlayerMode by remember { mutableStateOf(false) }
    val fullscreenTransition = animateFloatAsState(
        targetValue = if (isFullPlayerMode) 1f else 0f,
        animationSpec = tween(
            durationMillis = 380,
            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
        ),
        label = "FullPlayerTransition"
    )

    BackHandler {
        if (isAodMode) {
            isAodMode = false
        } else if (isFullPlayerMode) {
            isFullPlayerMode = false
        } else {
            onNavigate(AppScreen.HOME)
        }
    }

    val context = LocalContext.current
    val activityWindow = remember(context) {
        var ctx = context
        var window: android.view.Window? = null
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) {
                window = ctx.window
                break
            }
            ctx = ctx.baseContext
        }
        window
    }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // Full-screen mode is a portrait layout concept; drop back to the normal
    // layout when the device is rotated to landscape.
    LaunchedEffect(isLandscape) {
        if (isLandscape) isFullPlayerMode = false
    }
    val nowPlayingScrollState = rememberScrollState()
    val keepScreenOnSetting = remember(context) { com.tunespark.music.SessionManager.getKeepScreenOn(context) }
    val isCommentaryEnabled = remember(context) { com.tunespark.music.SessionManager.isCommentaryEnabled(context) }
    val isMusicContextChecked = remember(context) { "Music Context" in com.tunespark.music.SessionManager.getSelectedCommentary(context) }

    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    var currentTouchY by remember { mutableStateOf(0f) }
    var hoverIndex by remember { mutableStateOf(-1) }
    val localDensity = LocalDensity.current
    val itemHeightPx = with(localDensity) { 76.dp.toPx() }
    val queueListState = rememberLazyListState()
    val listState = rememberLazyListState()

    var localQueue by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    LaunchedEffect(playQueue, draggedId) {
        if (draggedId == null) {
            localQueue = playQueue
        }
    }

    val vibrator = remember(context) { context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator }
    val triggerVibration: (Long) -> Unit = { durationMs ->
        try {
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(durationMs)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    val updateHoverIndex = {
        val layoutInfo = queueListState.layoutInfo
        val draggedItemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == draggedId }
        if (draggedItemInfo != null) {
            val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
            val minOffset = -draggedItemInfo.offset.toFloat()
            val maxOffset = (viewportHeight - draggedItemInfo.size - draggedItemInfo.offset).toFloat()
            dragOffset = dragOffset.coerceIn(minOffset, maxOffset)
        }

        val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
        if (viewportHeight > 0) {
            val clampedTouchY = currentTouchY.coerceIn(0f, viewportHeight.toFloat())

            var bestTarget = -1
            var minDiff = Float.MAX_VALUE

            for (itemInfo in layoutInfo.visibleItemsInfo) {
                val idx = itemInfo.index

                // Distance to top of this item
                val distTop = kotlin.math.abs(itemInfo.offset - clampedTouchY)
                if (distTop < minDiff) {
                    minDiff = distTop
                    bestTarget = idx
                }

                // Distance to bottom of this item
                val distBottom = kotlin.math.abs((itemInfo.offset + itemInfo.size) - clampedTouchY)
                if (distBottom < minDiff) {
                    minDiff = distBottom
                    bestTarget = idx + 1
                }
            }

            if (bestTarget != -1) {
                val newHover = bestTarget.coerceIn(0, localQueue.size)
                if (newHover != hoverIndex) {
                    hoverIndex = newHover
                    triggerVibration(25) // sharp physical click vibration on hover line shift
                }
            }
        }
    }

    LaunchedEffect(draggedId) {
        if (draggedId != null) {
            while (true) {
                val layoutInfo = queueListState.layoutInfo
                val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
                if (viewportHeight > 0) {
                    val scrollThreshold = itemHeightPx * 0.75f
                    // Edge auto-scroll speed scales with the row height so moving a
                    // song to a slot beyond the current screenful is quick instead of
                    // creeping (was a fixed ~24px/16ms cap regardless of density).
                    val maxEdgeScrollPx = itemHeightPx * 0.14f
                    var scrollAmount = 0f

                    if (currentTouchY < scrollThreshold) {
                        val ratio = ((scrollThreshold - currentTouchY) / scrollThreshold).coerceIn(0f, 2f)
                        scrollAmount = -maxEdgeScrollPx * ratio
                    } else if (currentTouchY > viewportHeight - scrollThreshold) {
                        val ratio = ((currentTouchY - (viewportHeight - scrollThreshold)) / scrollThreshold).coerceIn(0f, 2f)
                        scrollAmount = maxEdgeScrollPx * ratio
                    }

                    if (scrollAmount != 0f) {
                        val canScrollUp = queueListState.canScrollBackward
                        val canScrollDown = queueListState.canScrollForward
                        if ((scrollAmount < 0f && canScrollUp) || (scrollAmount > 0f && canScrollDown)) {
                            queueListState.scrollBy(scrollAmount)
                            dragOffset += scrollAmount
                            updateHoverIndex()
                        }
                    }
                }
                delay(16)
            }
        }
    }

    // AOD is meant to behave like a bedside/always-on display, so it must not
    // inherit the system screen timeout. Keep the window awake whenever AOD is
    // showing, regardless of the user's "Keep screen on" preference (that
    // setting still governs normal playback).
    val shouldKeepScreenOn = keepScreenOnSetting || isAodMode

    DisposableEffect(shouldKeepScreenOn) {
        var window: android.view.Window? = null
        var ctx = context
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) {
                window = ctx.window
                break
            }
            ctx = ctx.baseContext
        }

        if (window != null && shouldKeepScreenOn) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        onDispose {
            if (window != null && shouldKeepScreenOn) {
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // AOD (always-on display) hides the status and navigation bars so only the
    // clock, disc and song title remain on a pure-black screen. Bars come back
    // as soon as AOD is dismissed or the player is left.
    LaunchedEffect(isAodMode, activityWindow) {
        val window = activityWindow ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (isAodMode) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(activityWindow) {
        onDispose {
            activityWindow?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    var currentPosition by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var activeTab by remember(context) { mutableStateOf(com.tunespark.music.SessionManager.getRadioLayoutState(context)) }

    // Full-screen mode lives inside the lyrics / up-next panel. Returning to
    // the disc view (thumbnail tap, tab-bar toggle, etc.) exits it so the top
    // controls and disc layout come back together.
    LaunchedEffect(activeTab) {
        if (activeTab == "none") isFullPlayerMode = false
    }

    val rotation = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            val degreesPerMs = 360f / 16000f // smooth rotation, 1 rotation per 16 seconds (slower and more relaxing)
            var lastTime = withFrameMillis { it }
            while (true) {
                val frameTime = withFrameMillis { it }
                val elapsed = frameTime - lastTime
                lastTime = frameTime
                val delta = elapsed * degreesPerMs
                val nextRotation = (rotation.value + delta) % 360f
                rotation.snapTo(nextRotation)
            }
        }
    }

    val swipeThresholdPx = remember(localDensity) { with(localDensity) { 80.dp.toPx() } }
    val swipeLimitPx = remember(localDensity) { with(localDensity) { 360.dp.toPx() } }
    val swipeOffsetX = remember { Animatable(0f) }
    var isSwiping by remember { mutableStateOf(false) }

    LaunchedEffect(currentTrackIndex) {
        if (!isSwiping) {
            swipeOffsetX.snapTo(swipeLimitPx / 2f)
            swipeOffsetX.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current

    val playPauseExtraWidth = remember { Animatable(0f) }
    val skipExtraWidth = remember { Animatable(0f) }
    val artworkScale = remember { Animatable(1f) }
    var isStopExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(isStopExpanded) {
        if (isStopExpanded) {
            delay(4000)
            isStopExpanded = false
        }
    }

    LaunchedEffect(exoPlayer, currentTrackIndex, activeTab) {
        // Poll faster while lyrics are visible so karaoke word highlighting
        // lands close to the actual vocal. Other tabs keep the cheaper cadence.
        val interval = if (activeTab == "lyrics") 100L else 250L
        while (true) {
            currentPosition = exoPlayer.currentPosition
            val d = exoPlayer.duration
            duration = if (d == C.TIME_UNSET || d < 0) 0L else d
            delay(interval)
        }
    }

    val activeLyricIndex = remember(lyricsLines, currentPosition) {
        val syncedLines = lyricsLines.filter { it.timestampMs >= 0 }
        if (syncedLines.isEmpty()) {
            -1
        } else {
            var bestIndex = -1
            for (i in lyricsLines.indices) {
                val line = lyricsLines[i]
                if (line.timestampMs in 0..currentPosition) {
                    bestIndex = i
                }
            }
            bestIndex
        }
    }

    // Detect if the current media item is a briefing commentary. The briefing
    // article metadata is stored in the MediaItem's MediaMetadata fields:
    //   subtitle    -> article URL
    //   albumTitle  -> article headline
    //   albumArtist -> article source
    //   artworkUri  -> article thumbnail
    val briefingArticle = remember(exoPlayer, currentTrackIndex) {
        val item = exoPlayer.currentMediaItem ?: return@remember null
        if (!item.mediaId.startsWith("commentary_")) return@remember null
        val url = item.mediaMetadata.subtitle?.toString()?.takeIf { it.isNotBlank() } ?: return@remember null
        val title = item.mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() } ?: return@remember null
        val source = item.mediaMetadata.albumArtist?.toString()?.takeIf { it.isNotBlank() } ?: ""
        val thumbnail = item.mediaMetadata.artworkUri?.toString() ?: ""
        BriefingArticleUi(
            url = url,
            title = title,
            source = source,
            thumbnail = thumbnail
        )
    }

    val currentSongItem = remember(currentTrackIndex, playQueue, exoPlayer.currentMediaItem) {
        playQueue.getOrNull(currentTrackIndex) ?: exoPlayer.currentMediaItem
    }
    val currentVideoId = remember(currentSongItem) {
        currentSongItem?.mediaId
            ?.substringBefore('#')
            ?.takeIf { !it.startsWith("commentary_") && it.isNotBlank() }
    }
    val currentRadioSong = remember(currentSongItem) { mediaItemToSongItem(currentSongItem) }
    val isSignedIn = remember(context) { com.tunespark.music.SessionManager.isUserSignedIn(context) }

    val isDarkTheme = MaterialTheme.colorScheme.background == Color.Black
    val weatherBgColor = if (isDarkTheme) Color(0xFF16161A) else Color(0xFFF2F2F5)
    val weatherTextColor = if (isDarkTheme) Color.White else Color.Black
    val weatherBorderColor = if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)

    val backgroundColor = MaterialTheme.colorScheme.background
    val textColor = MaterialTheme.colorScheme.onBackground
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val onSecondaryColor = MaterialTheme.colorScheme.onSecondary

    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    // Tapping the song-info area (artwork / title / artist) while Lyrics or Up
    // Next is open collapses the panel and returns to the full artwork view.
    val collapseLyricsOrQueue = {
        if (activeTab != "none") {
            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            isFullPlayerMode = false
            activeTab = "none"
            com.tunespark.music.SessionManager.saveRadioLayoutState(context, "none")
        }
    }

    // Opens the currently playing track's artist page. Queue metadata usually
    // carries no artist browse id, so pass the parsed first artist name and let
    // the host resolve it (same path as Quick Action's "Go to artist").
    val openCurrentArtist: () -> Unit = {
        val artist = currentRadioSong?.artists?.firstOrNull { it.name.isNotBlank() }
        val artistName = artist?.name?.takeIf { it.isNotBlank() }
            ?: currentSongArtist.substringBefore(",").trim()
        if (artistName.isNotBlank()) {
            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onArtistClick(artist?.id.orEmpty(), artistName)
        }
    }

    // Removes a single queue occurrence by its unique mediaId so repeated songs
    // only lose the row the user swiped / removed from Quick Action.
    val removeQueueItem: (String) -> Unit = { mediaId ->
        var index = -1
        for (i in 0 until exoPlayer.mediaItemCount) {
            if (exoPlayer.getMediaItemAt(i).mediaId == mediaId) {
                index = i
                break
            }
        }
        if (index != -1) {
            exoPlayer.removeMediaItem(index)
        }
        localQueue = localQueue.filterNot { it.mediaId == mediaId }
    }

    // Stable seek callback so the lyrics rows do not recompose on every
    // position tick just because a new lambda was allocated.
    val onSeekLyric: (Long) -> Unit = remember(exoPlayer, audioManager, view) {
        { timestamp ->
            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            exoPlayer.seekTo(timestamp)
            currentPosition = timestamp
        }
    }

    val dragModifier = if (fullPlayerProgress != null) {
        Modifier.pointerInput(activeTab, listState, queueListState) {
            val thresholdPx = 15f * density
            val screenHeightPx = size.height.toFloat()
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown()
                    val startY = down.position.y

                    val isListAtTop = if (activeTab == "lyrics") {
                        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                    } else {
                        queueListState.firstVisibleItemIndex == 0 && queueListState.firstVisibleItemScrollOffset == 0
                    }

                    val listTopBoundaryPx = 280f * density
                    val touchStartedInListArea = startY >= listTopBoundaryPx
                    val touchStartedOnTopButtons = startY <= 80f * density

                    val shouldAllowDrag = when {
                        touchStartedOnTopButtons -> false
                        touchStartedInListArea -> isListAtTop
                        else -> true
                    }

                    if (shouldAllowDrag) {
                        var accumulatedDy = 0f
                        val startTime = System.currentTimeMillis()
                        var gestureDirection: String? = null

                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (change.pressed) {
                                val deltaY = change.position.y - change.previousPosition.y

                                if (gestureDirection == null) {
                                    accumulatedDy += deltaY
                                    if (kotlin.math.abs(accumulatedDy) >= thresholdPx) {
                                        if (accumulatedDy > 0) {
                                            gestureDirection = "vertical"
                                            change.consume()
                                        } else {
                                            break
                                        }
                                    }
                                } else {
                                    change.consume()
                                    val progressDelta = -deltaY / screenHeightPx
                                    val newProgress = (fullPlayerProgress.value + progressDelta).coerceIn(0f, 1f)
                                    scope.launch {
                                        fullPlayerProgress.snapTo(newProgress)
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (gestureDirection == "vertical") {
                            val swipeDuration = System.currentTimeMillis() - startTime
                            val isFlingDown = swipeDuration < 250 && accumulatedDy > 30f * density
                            val dragPassedThreshold = fullPlayerProgress.value < 0.85f

                            if (dragPassedThreshold || isFlingDown) {
                                scope.launch {
                                    fullPlayerProgress.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                    onNavigate(AppScreen.HOME)
                                }
                            } else {
                                scope.launch {
                                    fullPlayerProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    // Drag reference for the compact header. The header row is only ~64 dp tall,
    // so using the pointer node's own size here made a tiny flick collapse the
    // whole player (the gesture read as wildly oversensitive). The window height
    // is the same reference the full-screen drag uses, and a mild resistance
    // keeps the header slightly calmer than dragging the body.
    val headerDragHeightPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenHeightDp.dp.toPx()
    }.coerceAtLeast(1f)

    // Downward swipe on the song-info header (artwork / title / artist) while
    // Lyrics or Up Next is open. Those rows are clickable to collapse the tab,
    // and `clickable` consumes the down event, so the root `dragModifier` above
    // never sees the gesture. This detector is attached *inside* the clickable
    // modifier: the down is claimed from the root drag (which requires an
    // unconsumed down) while `clickable` still accepts it, so a tap collapses
    // the tab and a downward drag minimizes the player with the same settle
    // rules as the rest of the screen.
    val headerSwipeModifier = if (fullPlayerProgress != null) {
        Modifier.pointerInput(activeTab, headerDragHeightPx) {
            val thresholdPx = 12f * density
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val startTime = System.currentTimeMillis()
                    var accumulatedDy = 0f
                    var tracking = false
                    var dragging = false

                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.pressed) {
                            val deltaY = change.position.y - change.previousPosition.y
                            if (!tracking) {
                                accumulatedDy += deltaY
                                if (kotlin.math.abs(accumulatedDy) >= thresholdPx) {
                                    if (accumulatedDy > 0f) {
                                        tracking = true
                                        dragging = true
                                        change.consume()
                                    } else {
                                        // Upward: leave the gesture alone.
                                        break
                                    }
                                }
                            } else {
                                change.consume()
                                // 0.85 = slightly damped compared to the body drag.
                                val progressDelta = -deltaY / headerDragHeightPx * 0.85f
                                val newProgress =
                                    (fullPlayerProgress.value + progressDelta).coerceIn(0f, 1f)
                                scope.launch { fullPlayerProgress.snapTo(newProgress) }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (dragging) {
                        val swipeDuration = System.currentTimeMillis() - startTime
                        val isFlingDown = swipeDuration < 250 && accumulatedDy > 30f * density
                        val dragPassedThreshold = fullPlayerProgress.value < 0.85f
                        if (dragPassedThreshold || isFlingDown) {
                            scope.launch {
                                fullPlayerProgress.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                                onNavigate(AppScreen.HOME)
                            }
                        } else {
                            scope.launch {
                                fullPlayerProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    val LyricsView = @Composable { contentModifier: Modifier ->
        Column(modifier = contentModifier) {
        LyricsProviderIndicator(
            providerId = lyricsProviderOverride ?: lyricsProviderId,
            isLoading = isLyricsLoading,
            textColor = textColor,
            audioManager = audioManager,
            view = view,
            onProviderSelected = onLyricsProviderSelected
        )
        if (isLyricsLoading) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = primaryColor)
            }
        } else {
            var isAutoScrolling by remember { mutableStateOf(false) }
            var userHasScrolledAway by remember { mutableStateOf(false) }

            val activeInSight by remember(activeLyricIndex) {
                derivedStateOf {
                    if (activeLyricIndex < 0 || lyricsLines.isEmpty()) {
                        true
                    } else {
                        listState.layoutInfo.visibleItemsInfo.any { it.index == activeLyricIndex }
                    }
                }
            }

            LaunchedEffect(activeInSight, listState.isScrollInProgress) {
                if (activeInSight) {
                    userHasScrolledAway = false
                } else if (listState.isScrollInProgress && !isAutoScrolling) {
                    userHasScrolledAway = true
                }
            }

            val isPlaybackDone = remember(exoPlayer.playbackState, isPlaying, currentPosition, duration) {
                exoPlayer.playbackState == Player.STATE_ENDED || (!isPlaying && currentPosition >= duration - 1000 && duration > 0)
            }

            LaunchedEffect(isPlaybackDone) {
                if (isPlaybackDone) {
                    listState.animateScrollToItem(0)
                }
            }

            LaunchedEffect(lyricsLines) {
                // New song / refreshed source: start from the top again.
                if (lyricsLines.isNotEmpty()) {
                    userHasScrolledAway = false
                    listState.scrollToItem(0)
                }
            }

            LaunchedEffect(activeLyricIndex) {
                if (!userHasScrolledAway && activeLyricIndex in lyricsLines.indices) {
                    isAutoScrolling = true
                    try {
                        listState.animateScrollToLyric(activeLyricIndex)
                    } finally {
                        isAutoScrolling = false
                    }
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 24.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(lyricsLines) { index, line ->
                        val isPlaceholder = lyricsLines.size == 1 &&
                                (line.text.startsWith("No lyrics") ||
                                        line.text.startsWith("Could not") ||
                                        line.text.startsWith("No track"))

                        val lineStart = line.timestampMs
                        val nextStart = lyricsLines.getOrNull(index + 1)?.timestampMs ?: -1L
                        val estimatedWordSpan = (line.text.length * 90L).coerceIn(1800L, 8000L)
                        val lineEnd = when {
                            lineStart < 0 -> 0L
                            nextStart > lineStart -> minOf(nextStart, lineStart + estimatedWordSpan)
                            else -> lineStart + estimatedWordSpan
                        }

                        LyricLineRow(
                            text = line.text,
                            index = index,
                            activeLyricIndex = activeLyricIndex,
                            isPlaceholder = isPlaceholder,
                            textColor = textColor,
                            accentColor = primaryColor,
                            lineStartMs = lineStart,
                            lineEndMs = lineEnd,
                            currentPositionMs = if (index == activeLyricIndex) currentPosition else 0L,
                            seekTimestamp = if (!isPlaceholder && line.timestampMs >= 0) {
                                line.timestampMs
                            } else {
                                null
                            },
                            onSeek = onSeekLyric
                        )
                    }

                    if (lyricsLines.size > 1) {
                        item {
                            Spacer(modifier = Modifier.fillParentMaxHeight(0.85f))
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = userHasScrolledAway && activeLyricIndex >= 0,
                    enter = fadeIn(tween(220)) +
                            slideInVertically(
                                tween(300, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
                            ) { it / 3 } +
                            scaleIn(
                                tween(300, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
                                initialScale = 0.9f
                            ),
                    exit = fadeOut(tween(160)) +
                            slideOutVertically(tween(200)) { it / 3 } +
                            scaleOut(tween(200), targetScale = 0.9f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp)
                ) {
                    Button(
                        onClick = {
                            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            userHasScrolledAway = false
                            scope.launch {
                                if (activeLyricIndex in lyricsLines.indices) {
                                    isAutoScrolling = true
                                    try {
                                        listState.animateScrollToLyric(activeLyricIndex)
                                    } finally {
                                        isAutoScrolling = false
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryColor,
                            contentColor = onPrimaryColor
                        ),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 8.dp,
                            pressedElevation = 2.dp
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Sync",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
        }
    }

    val QueueView = @Composable { contentModifier: Modifier ->
        LazyColumn(
            state = queueListState,
            userScrollEnabled = draggedId == null,
            modifier = contentModifier
                .pointerInput(localQueue) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startOffset ->
                            val layoutInfo = queueListState.layoutInfo
                            val clickedItem = layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                startOffset.y >= item.offset && startOffset.y <= (item.offset + item.size)
                            }
                            if (clickedItem != null) {
                                draggedId = clickedItem.key as? String
                                currentTouchY = startOffset.y
                                dragOffset = 0f
                                val originalIdx = localQueue.indexOfFirst { it.mediaId == draggedId }
                                if (originalIdx != -1) {
                                    hoverIndex = originalIdx
                                    triggerVibration(120) // hardware-level long-press physical grab vibration
                                }
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragOffset += dragAmount.y
                            currentTouchY = change.position.y
                            updateHoverIndex()
                        },
                        onDragEnd = {
                            val originalIdx = playQueue.indexOfFirst { it.mediaId == draggedId }
                            if (originalIdx != -1 && hoverIndex != -1) {
                                val targetIdx = if (hoverIndex < originalIdx) {
                                    hoverIndex
                                } else if (hoverIndex > originalIdx) {
                                    hoverIndex - 1
                                } else {
                                    originalIdx
                                }
                                if (targetIdx != originalIdx) {
                                    exoPlayer.moveMediaItem(originalIdx, targetIdx)
                                }
                            }
                            draggedId = null
                            hoverIndex = -1
                            dragOffset = 0f
                            currentTouchY = 0f
                        },
                        onDragCancel = {
                            val originalIdx = playQueue.indexOfFirst { it.mediaId == draggedId }
                            if (originalIdx != -1 && hoverIndex != -1) {
                                val targetIdx = if (hoverIndex < originalIdx) {
                                    hoverIndex
                                } else if (hoverIndex > originalIdx) {
                                    hoverIndex - 1
                                } else {
                                    originalIdx
                                }
                                if (targetIdx != originalIdx) {
                                    exoPlayer.moveMediaItem(originalIdx, targetIdx)
                                }
                            }
                            draggedId = null
                            hoverIndex = -1
                            dragOffset = 0f
                            currentTouchY = 0f
                        }
                    )
                },
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(localQueue, key = { index, item -> item.mediaId }) { index, item ->
                val isCurrent = item.mediaId == (playQueue.getOrNull(currentTrackIndex)?.mediaId ?: "")
                val isCommentary = item.mediaId.startsWith("commentary_")
                val isDragged = item.mediaId == draggedId

                Column(modifier = Modifier.fillMaxWidth()) {
                    // Highlightable line before the item
                    DropIndicatorLine(isHighlighted = draggedId != null && hoverIndex == index)

                    QueueSongRow(
                        item = item,
                        isCurrent = isCurrent,
                        isCommentary = isCommentary,
                        isDragged = isDragged,
                        swipeEnabled = draggedId == null,
                        dragOffsetProvider = { dragOffset },
                        textColor = textColor,
                        secondaryColor = secondaryColor,
                        onSelect = { exoPlayer.seekToDefaultPosition(index) },
                        onQuickAction = onOpenQuickActionForQueueSong,
                        onRemove = { removeQueueItem(item.mediaId) }
                    )

                    if (index == localQueue.size - 1) {
                        DropIndicatorLine(isHighlighted = draggedId != null && hoverIndex == localQueue.size)
                    }
                }
            }
        }
    }

    val TopBarView = @Composable {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 0.dp)
        ) {
            val parentWidth = maxWidth

            // Back Button (Left Aligned)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(weatherBgColor)
                    .border(1.dp, weatherBorderColor, CircleShape)
                    .clickable {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onNavigate(AppScreen.HOME) // Always takes user to HOME
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = weatherTextColor,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Play/Pause & Skip buttons (Center Aligned, Hides when stop button expands)
            androidx.compose.animation.AnimatedVisibility(
                visible = !isStopExpanded,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .width(240.dp)
                ) {
                    // Left half (Play/Pause)
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(119.dp)
                            .align(Alignment.CenterStart)
                    ) {
                        val playPauseShape = RoundedCornerShape(
                            topStart = 28.dp,
                            bottomStart = 28.dp,
                            topEnd = 8.dp,
                            bottomEnd = 8.dp
                        )
                        Box(
                            modifier = Modifier
                                .height(56.dp)
                                .width(80.dp + playPauseExtraWidth.value.coerceAtLeast(0f).dp)
                                .align(Alignment.CenterEnd)
                                .clip(playPauseShape)
                                .background(weatherBgColor)
                                .border(1.dp, weatherBorderColor, playPauseShape)
                                .clickable {
                                    audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    scope.launch {
                                        playPauseExtraWidth.snapTo(0f)
                                        playPauseExtraWidth.animateTo(
                                            targetValue = 10f, // Premium subtle peak elongation
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioLowBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                        playPauseExtraWidth.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                    if (isPlaying) {
                                        exoPlayer.pause()
                                    } else {
                                        exoPlayer.play()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = weatherTextColor,
                                modifier = Modifier.size(26.dp) // Adjusted visual balance
                            )
                        }
                    }

                    // Right half (Skip)
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(119.dp)
                            .align(Alignment.CenterEnd)
                    ) {
                        val skipShape = RoundedCornerShape(
                            topStart = 8.dp,
                            bottomStart = 8.dp,
                            topEnd = 28.dp,
                            bottomEnd = 28.dp
                        )
                        Box(
                            modifier = Modifier
                                .height(56.dp)
                                .width(80.dp + skipExtraWidth.value.coerceAtLeast(0f).dp)
                                .align(Alignment.CenterStart)
                                .clip(skipShape)
                                .background(weatherBgColor)
                                .border(1.dp, weatherBorderColor, skipShape)
                                .clickable {
                                    audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    scope.launch {
                                        skipExtraWidth.snapTo(0f)
                                        skipExtraWidth.animateTo(
                                            targetValue = 10f, // Premium subtle peak elongation
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioLowBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                        skipExtraWidth.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                    if (exoPlayer.hasNextMediaItem()) {
                                        exoPlayer.seekToNext()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Skip Next",
                                tint = weatherTextColor,
                                modifier = Modifier.size(26.dp) // Matched size for perfect balance
                            )
                        }
                    }
                }
            }

            // Stop Button (Right Aligned, Expands on first click)
            val stopButtonWidth by animateDpAsState(
                targetValue = if (isStopExpanded) parentWidth - 68.dp else 56.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "StopButtonWidth"
            )

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(56.dp)
                    .width(stopButtonWidth)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFFFF0000))
                    .clickable {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        if (!isStopExpanded) {
                            isStopExpanded = true
                        } else {
                            onStopRadio()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Stop",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isStopExpanded,
                        enter = fadeIn() + expandHorizontally(),
                        exit = fadeOut() + shrinkHorizontally()
                    ) {
                        Row {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Stop",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    // Full-screen stage: the inner box keeps the player's normal 24 dp side
    // padding, while the AOD layer at the bottom can draw edge to edge.
    Box(modifier = modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isAodMode) Modifier else dragModifier)
            .background(backgroundColor)
            .padding(horizontal = 24.dp, vertical = 0.dp)
    ) {
        // Transparent overlay to catch clicks anywhere outside the top bar when the Stop button is expanded
        if (isStopExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 68.dp) // Starts below top bar (12.dp top padding + 56.dp height)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        isStopExpanded = false
                    }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            // 1. Top Bar — slides/collapses away in full-screen player mode.
            if (!isLandscape) {
                AnimatedVisibility(
                    visible = !isFullPlayerMode,
                    enter = fadeIn(tween(240)) + expandVertically(
                        animationSpec = tween(
                            durationMillis = 340,
                            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                        ),
                        expandFrom = Alignment.Top
                    ),
                    exit = fadeOut(tween(150)) + shrinkVertically(
                        animationSpec = tween(
                            durationMillis = 320,
                            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                        ),
                        shrinkTowards = Alignment.Top
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 0.dp)
                ) {
                    val parentWidth = maxWidth

                    // Back Button (Left Aligned)
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(weatherBgColor)
                            .border(1.dp, weatherBorderColor, CircleShape)
                            .clickable {
                                audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                onNavigate(AppScreen.HOME) // Always takes user to HOME
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = weatherTextColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Play/Pause & Skip buttons (Center Aligned, Hides when stop button expands)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isStopExpanded,
                        enter = fadeIn() + scaleIn(initialScale = 0.8f),
                        exit = fadeOut() + scaleOut(targetScale = 0.8f),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Box(
                            modifier = Modifier
                                .height(56.dp)
                                .width(240.dp)
                        ) {
                            // Left half (Play/Pause)
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(119.dp)
                                    .align(Alignment.CenterStart)
                            ) {
                                val playPauseShape = RoundedCornerShape(
                                    topStart = 28.dp,
                                    bottomStart = 28.dp,
                                    topEnd = 8.dp,
                                    bottomEnd = 8.dp
                                )
                                Box(
                                    modifier = Modifier
                                        .height(56.dp)
                                        .width(80.dp + playPauseExtraWidth.value.coerceAtLeast(0f).dp)
                                        .align(Alignment.CenterEnd)
                                        .clip(playPauseShape)
                                        .background(weatherBgColor)
                                        .border(1.dp, weatherBorderColor, playPauseShape)
                                        .clickable {
                                            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            scope.launch {
                                                playPauseExtraWidth.snapTo(0f)
                                                playPauseExtraWidth.animateTo(
                                                    targetValue = 10f, // Premium subtle peak elongation
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                                playPauseExtraWidth.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            }
                                            if (isPlaying) {
                                                exoPlayer.pause()
                                            } else {
                                                exoPlayer.play()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = weatherTextColor,
                                        modifier = Modifier.size(26.dp) // Adjusted visual balance
                                    )
                                }
                            }

                            // Right half (Skip)
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(119.dp)
                                    .align(Alignment.CenterEnd)
                            ) {
                                val skipShape = RoundedCornerShape(
                                    topStart = 8.dp,
                                    bottomStart = 8.dp,
                                    topEnd = 28.dp,
                                    bottomEnd = 28.dp
                                )
                                Box(
                                    modifier = Modifier
                                        .height(56.dp)
                                        .width(80.dp + skipExtraWidth.value.coerceAtLeast(0f).dp)
                                        .align(Alignment.CenterStart)
                                        .clip(skipShape)
                                        .background(weatherBgColor)
                                        .border(1.dp, weatherBorderColor, skipShape)
                                        .clickable {
                                            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            scope.launch {
                                                skipExtraWidth.snapTo(0f)
                                                skipExtraWidth.animateTo(
                                                    targetValue = 10f, // Premium subtle peak elongation
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                                skipExtraWidth.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            }
                                            if (exoPlayer.hasNextMediaItem()) {
                                                exoPlayer.seekToNext()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = "Skip Next",
                                        tint = weatherTextColor,
                                        modifier = Modifier.size(26.dp) // Matched size for perfect balance
                                    )
                                }
                            }
                        }
                    }

                    // Stop Button (Right Aligned, Expands on first click)
                    val stopButtonWidth by animateDpAsState(
                        targetValue = if (isStopExpanded) parentWidth - 68.dp else 56.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "StopButtonWidth"
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .height(56.dp)
                            .width(stopButtonWidth)
                            .clip(RoundedCornerShape(28.dp))
                            .background(Color(0xFFFF0000))
                            .clickable {
                                audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                if (!isStopExpanded) {
                                    isStopExpanded = true
                                } else {
                                    onStopRadio()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Stop",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                            androidx.compose.animation.AnimatedVisibility(
                                visible = isStopExpanded,
                                enter = fadeIn() + expandHorizontally(),
                                exit = fadeOut() + shrinkHorizontally()
                            ) {
                                Row {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Stop",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left half: Rotating vinyl disc and title/artist content under it
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (briefingArticle != null) {
                                BriefingArticleCard(
                                    article = briefingArticle,
                                    textColor = textColor,
                                    primaryColor = primaryColor,
                                    onPrimaryColor = onPrimaryColor,
                                    secondaryColor = secondaryColor,
                                    onOpenArticle = {
                                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(briefingArticle.url))
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            // Vinyl Disc
                            Box(
                                modifier = Modifier
                                    .size(180.dp)
                                    .pointerInput(hasNextTrack, hasPreviousTrack, swipeThresholdPx, swipeLimitPx) {
                                        detectHorizontalDragGestures(
                                            onDragStart = { isSwiping = true },
                                            onDragEnd = {
                                                scope.launch {
                                                    if (swipeOffsetX.value < -swipeThresholdPx && hasNextTrack) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                        swipeOffsetX.animateTo(-swipeLimitPx, tween(200, easing = LinearOutSlowInEasing))
                                                        exoPlayer.seekToNext()
                                                        swipeOffsetX.snapTo(swipeLimitPx)
                                                        swipeOffsetX.animateTo(0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
                                                    } else if (swipeOffsetX.value > swipeThresholdPx && hasPreviousTrack) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                        swipeOffsetX.animateTo(swipeLimitPx, tween(200, easing = LinearOutSlowInEasing))
                                                        exoPlayer.seekToPrevious()
                                                        swipeOffsetX.snapTo(-swipeLimitPx)
                                                        swipeOffsetX.animateTo(0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
                                                    } else {
                                                        swipeOffsetX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                                                    }
                                                    isSwiping = false
                                                }
                                            },
                                            onDragCancel = {
                                                scope.launch {
                                                    swipeOffsetX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                                                    isSwiping = false
                                                }
                                            },
                                            onHorizontalDrag = { change, dragAmount ->
                                                change.consume()
                                                scope.launch { swipeOffsetX.snapTo(swipeOffsetX.value + dragAmount) }
                                            }
                                        )
                                    }
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            if (activeTab != "none") {
                                                collapseLyricsOrQueue()
                                            } else {
                                                audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                scope.launch {
                                                    artworkScale.animateTo(0.88f, tween(80, easing = LinearEasing))
                                                    artworkScale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
                                                }
                                                if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                            }
                                        },
                                        onLongClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            isStopExpanded = false
                                            isAodMode = true
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            translationX = swipeOffsetX.value
                                            rotationZ = rotation.value
                                        }
                                        .clip(CircleShape)
                                        .background(Color(0xFF181818)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(modifier = Modifier.size(155.dp).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape))
                                    Box(modifier = Modifier.size(125.dp).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape))
                                    val overlayAlpha by animateFloatAsState(
                                        targetValue = if (artworkScale.value < 0.95f) 0.3f else 0f,
                                        label = "ArtworkTapOverlay"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(80.dp)
                                            .graphicsLayer {
                                                scaleX = artworkScale.value
                                                scaleY = artworkScale.value
                                            }
                                            .clip(CircleShape)
                                            .background(secondaryColor)
                                    ) {
                                        if (!currentSongArtwork.isNullOrEmpty()) {
                                            AsyncImage(
                                                model = currentSongArtwork,
                                                contentDescription = "Vinyl Artwork",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Text("🎵", fontSize = 24.sp)
                                            }
                                        }
                                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = overlayAlpha)))
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Song Title and Artist under it
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clickable(
                                        enabled = activeTab != "none",
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { collapseLyricsOrQueue() }
                                    .then(headerSwipeModifier)
                            ) {
                                MarqueeText(
                                    text = currentSongTitle,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                MarqueeText(
                                    text = if (currentSongArtist.isNotEmpty()) currentSongArtist else "TuneSpark",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = textColor.copy(alpha = 0.6f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = currentSongArtist.isNotBlank()) {
                                            openCurrentArtist()
                                        }
                                )

                                if (!nowPlayingSourceLine.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = nowPlayingSourceLine,
                                        fontSize = 11.sp,
                                        color = textColor.copy(alpha = 0.42f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (isCommentaryEnabled && isMusicContextChecked) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(secondaryColor)
                                            .clickable {
                                                val viewLocal = view
                                                val audioManagerLocal = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
                                                audioManagerLocal?.playSoundEffect(android.media.AudioManager.FX_KEY_CLICK, 1f)
                                                viewLocal.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

                                                val plainTextLyrics = lyricsLines.joinToString("\n") { it.text }
                                                com.tunespark.music.PlaybackService.instance?.generateAndQueueMusicContextForCurrentSong(plainTextLyrics)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = "Generate Commentary",
                                            tint = textColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Right half: Other content & buttons
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.TopStart
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.Start,
                            verticalArrangement = Arrangement.Top
                        ) {
                            if (activeTab == "none") {
                                // Top Buttons on the right half side of the screen
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp, bottom = 16.dp)
                                ) {
                                    val parentWidth = maxWidth

                                    // Back Button (Left Aligned)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(weatherBgColor)
                                            .border(1.dp, weatherBorderColor, CircleShape)
                                            .clickable {
                                                audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                onNavigate(AppScreen.HOME) // Always takes user to HOME
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowBack,
                                            contentDescription = "Back",
                                            tint = weatherTextColor,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    // Play/Pause & Skip buttons (Center Aligned, Hides when stop button expands)
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = !isStopExpanded,
                                        enter = fadeIn() + scaleIn(initialScale = 0.8f),
                                        exit = fadeOut() + scaleOut(targetScale = 0.8f),
                                        modifier = Modifier.align(Alignment.Center)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .height(56.dp)
                                                .width(240.dp)
                                        ) {
                                            // Left half (Play/Pause)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .width(119.dp)
                                                    .align(Alignment.CenterStart)
                                            ) {
                                                val playPauseShape = RoundedCornerShape(
                                                    topStart = 28.dp,
                                                    bottomStart = 28.dp,
                                                    topEnd = 8.dp,
                                                    bottomEnd = 8.dp
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .height(56.dp)
                                                        .width(80.dp + playPauseExtraWidth.value.coerceAtLeast(0f).dp)
                                                        .align(Alignment.CenterEnd)
                                                        .clip(playPauseShape)
                                                        .background(weatherBgColor)
                                                        .border(1.dp, weatherBorderColor, playPauseShape)
                                                        .clickable {
                                                            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                            scope.launch {
                                                                playPauseExtraWidth.snapTo(0f)
                                                                playPauseExtraWidth.animateTo(
                                                                    targetValue = 10f, // Premium subtle peak elongation
                                                                    animationSpec = spring(
                                                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                                                        stiffness = Spring.StiffnessMedium
                                                                    )
                                                                )
                                                                playPauseExtraWidth.animateTo(
                                                                    targetValue = 0f,
                                                                    animationSpec = spring(
                                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                                        stiffness = Spring.StiffnessMediumLow
                                                                    )
                                                                )
                                                            }
                                                            if (isPlaying) {
                                                                exoPlayer.pause()
                                                            } else {
                                                                exoPlayer.play()
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                                        tint = weatherTextColor,
                                                        modifier = Modifier.size(26.dp) // Adjusted visual balance
                                                    )
                                                }
                                            }

                                            // Right half (Skip)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .width(119.dp)
                                                    .align(Alignment.CenterEnd)
                                            ) {
                                                val skipShape = RoundedCornerShape(
                                                    topStart = 8.dp,
                                                    bottomStart = 8.dp,
                                                    topEnd = 28.dp,
                                                    bottomEnd = 28.dp
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .height(56.dp)
                                                        .width(80.dp + skipExtraWidth.value.coerceAtLeast(0f).dp)
                                                        .align(Alignment.CenterStart)
                                                        .clip(skipShape)
                                                        .background(weatherBgColor)
                                                        .border(1.dp, weatherBorderColor, skipShape)
                                                        .clickable {
                                                            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                            scope.launch {
                                                                skipExtraWidth.snapTo(0f)
                                                                skipExtraWidth.animateTo(
                                                                    targetValue = 10f, // Premium subtle peak elongation
                                                                    animationSpec = spring(
                                                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                                                        stiffness = Spring.StiffnessMedium
                                                                    )
                                                                )
                                                                skipExtraWidth.animateTo(
                                                                    targetValue = 0f,
                                                                    animationSpec = spring(
                                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                                        stiffness = Spring.StiffnessMediumLow
                                                                    )
                                                                )
                                                            }
                                                            if (exoPlayer.hasNextMediaItem()) {
                                                                exoPlayer.seekToNext()
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.SkipNext,
                                                        contentDescription = "Skip Next",
                                                        tint = weatherTextColor,
                                                        modifier = Modifier.size(26.dp) // Matched size for perfect balance
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Stop Button (Right Aligned, Expands on first click)
                                    val stopButtonWidth by animateDpAsState(
                                        targetValue = if (isStopExpanded) parentWidth - 68.dp else 56.dp,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        ),
                                        label = "StopButtonWidth"
                                    )

                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .height(56.dp)
                                            .width(stopButtonWidth)
                                            .clip(RoundedCornerShape(28.dp))
                                            .background(Color(0xFFFF0000))
                                            .clickable {
                                                audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                if (!isStopExpanded) {
                                                    isStopExpanded = true
                                                } else {
                                                    onStopRadio()
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Stop",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            androidx.compose.animation.AnimatedVisibility(
                                                visible = isStopExpanded,
                                                enter = fadeIn() + expandHorizontally(),
                                                exit = fadeOut() + shrinkHorizontally()
                                            ) {
                                                Row {
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = "Stop",
                                                        color = Color.White,
                                                        fontSize = 18.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Music Progress Slider and Times
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Slider(
                                        value = currentPosition.toFloat().coerceIn(0f, if (duration > 0) duration.toFloat() else 1f),
                                        onValueChange = { newValue ->
                                            currentPosition = newValue.toLong()
                                            exoPlayer.seekTo(currentPosition)
                                        },
                                        valueRange = 0f..(if (duration > 0) duration.toFloat() else 1f),
                                        colors = SliderDefaults.colors(
                                            activeTrackColor = primaryColor,
                                            inactiveTrackColor = secondaryColor,
                                            thumbColor = primaryColor
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = formatDuration(currentPosition),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = textColor.copy(alpha = 0.6f)
                                        )
                                        Text(
                                            text = formatDuration(duration),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = textColor.copy(alpha = 0.6f)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(24.dp))

                                // Tab Selector with Like & Share
                                RadioTabBar(
                                    activeTab = activeTab,
                                    onTabSelected = { newTab ->
                                        activeTab = newTab
                                        com.tunespark.music.SessionManager.saveRadioLayoutState(context, newTab)
                                    },
                                    currentVideoId = currentVideoId,
                                    currentSongTitle = currentSongTitle,
                                    currentSongArtist = currentSongArtist,
                                    currentSong = currentRadioSong,
                                    onQuickAction = onOpenQuickActionForSong,
                                    downloadsVersion = downloadsVersion,
                                    onDownloadsChanged = onDownloadsChanged,
                                    isSignedIn = isSignedIn,
                                    isCasting = CastManager.isCasting,
                                    onCastClick = { showCastDialog = true },
                                    primaryColor = primaryColor,
                                    onPrimaryColor = onPrimaryColor,
                                    secondaryColor = secondaryColor,
                                    onSecondaryColor = onSecondaryColor,
                                    textColor = textColor,
                                    view = view,
                                    audioManager = audioManager,
                                    context = context,
                                    scope = scope
                                )
                            } else {
                                // lyrics or queue is expanded.
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.Start,
                                    verticalArrangement = Arrangement.Top
                                ) {
                                    // Tab Selector visible at the top so user can switch or close with Like & Share
                                    RadioTabBar(
                                        activeTab = activeTab,
                                        onTabSelected = { newTab ->
                                            activeTab = newTab
                                            com.tunespark.music.SessionManager.saveRadioLayoutState(context, newTab)
                                        },
                                        currentVideoId = currentVideoId,
                                        currentSongTitle = currentSongTitle,
                                        currentSongArtist = currentSongArtist,
                                        currentSong = currentRadioSong,
                                        onQuickAction = onOpenQuickActionForSong,
                                        downloadsVersion = downloadsVersion,
                                        onDownloadsChanged = onDownloadsChanged,
                                        isSignedIn = isSignedIn,
                                        isCasting = CastManager.isCasting,
                                        onCastClick = { showCastDialog = true },
                                        primaryColor = primaryColor,
                                        onPrimaryColor = onPrimaryColor,
                                        secondaryColor = secondaryColor,
                                        onSecondaryColor = onSecondaryColor,
                                        textColor = textColor,
                                        view = view,
                                        audioManager = audioManager,
                                        context = context,
                                        scope = scope,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    if (activeTab == "lyrics") {
                                        LyricsView(Modifier.fillMaxWidth().weight(1f))
                                    } else {
                                        QueueView(Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Disc view ⇄ Lyrics / Up Next: a soft crossfade with a gentle
                // scale and directional slide keeps the player feeling like one
                // continuous surface as the panel opens or folds back to the disc.
                AnimatedContent(
                    targetState = activeTab == "none",
                    transitionSpec = {
                        val enteringDisc = targetState
                        val enter = fadeIn(
                            tween(
                                durationMillis = 280,
                                delayMillis = 30,
                                easing = LinearOutSlowInEasing
                            )
                        ) + scaleIn(
                            animationSpec = tween(
                                durationMillis = 380,
                                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                            ),
                            initialScale = 0.94f
                        ) + slideInVertically(
                            animationSpec = tween(
                                durationMillis = 380,
                                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                            )
                        ) { fullHeight -> if (enteringDisc) -(fullHeight / 14) else (fullHeight / 14) }
                        val exit = fadeOut(
                            tween(durationMillis = 200, easing = LinearOutSlowInEasing)
                        ) + scaleOut(
                            animationSpec = tween(
                                durationMillis = 300,
                                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                            ),
                            targetScale = 0.97f
                        ) + slideOutVertically(
                            animationSpec = tween(
                                durationMillis = 300,
                                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                            )
                        ) { fullHeight -> if (enteringDisc) (fullHeight / 14) else -(fullHeight / 14) }
                        enter togetherWith exit
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    label = "PlayerViewTransition"
                ) { showDiscView ->
                if (showDiscView) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top
                ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (briefingArticle != null) {
                        BriefingArticleCard(
                            article = briefingArticle,
                            textColor = textColor,
                            primaryColor = primaryColor,
                            onPrimaryColor = onPrimaryColor,
                            secondaryColor = secondaryColor,
                            onOpenArticle = {
                                audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(briefingArticle.url))
                                context.startActivity(intent)
                            }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Stationary (Unrotated) wrapper Box to catch clean screen gestures and clicks
                    Box(
                        modifier = Modifier
                            .size(240.dp)
                            .pointerInput(hasNextTrack, hasPreviousTrack, swipeThresholdPx, swipeLimitPx) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        isSwiping = true
                                    },
                                    onDragEnd = {
                                        scope.launch {
                                            if (swipeOffsetX.value < -swipeThresholdPx && hasNextTrack) {
                                                // Swipe Left -> Next song
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                swipeOffsetX.animateTo(
                                                    targetValue = -swipeLimitPx,
                                                    animationSpec = tween(durationMillis = 200, easing = LinearOutSlowInEasing)
                                                )
                                                exoPlayer.seekToNext()
                                                swipeOffsetX.snapTo(swipeLimitPx)
                                                swipeOffsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            } else if (swipeOffsetX.value > swipeThresholdPx && hasPreviousTrack) {
                                                // Swipe Right -> Previous song
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                swipeOffsetX.animateTo(
                                                    targetValue = swipeLimitPx,
                                                    animationSpec = tween(durationMillis = 200, easing = LinearOutSlowInEasing)
                                                )
                                                exoPlayer.seekToPrevious()
                                                swipeOffsetX.snapTo(-swipeLimitPx)
                                                swipeOffsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            } else {
                                                // Bounce back
                                                swipeOffsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                            isSwiping = false
                                        }
                                    },
                                    onDragCancel = {
                                        scope.launch {
                                            swipeOffsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                            isSwiping = false
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        scope.launch {
                                            swipeOffsetX.snapTo(swipeOffsetX.value + dragAmount)
                                        }
                                    }
                                )
                            }
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    scope.launch {
                                        artworkScale.animateTo(
                                            targetValue = 0.88f,
                                            animationSpec = tween(durationMillis = 80, easing = LinearEasing)
                                        )
                                        artworkScale.animateTo(
                                            targetValue = 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                    if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                },
                                onLongClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    isStopExpanded = false
                                    isAodMode = true
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        // Sliding and Rotating Vinyl Disc body
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = swipeOffsetX.value
                                    rotationZ = rotation.value
                                }
                                .clip(CircleShape)
                                .background(Color(0xFF181818)), // Vinyl body
                            contentAlignment = Alignment.Center
                        ) {
                            // Concentric grooves
                            Box(
                                modifier = Modifier
                                    .size(210.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .size(170.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                            )

                            // Song Artwork
                            val overlayAlpha by animateFloatAsState(
                                targetValue = if (artworkScale.value < 0.95f) 0.3f else 0f,
                                animationSpec = tween(durationMillis = 100),
                                label = "ArtworkTapOverlay"
                            )
                            Box(
                                modifier = Modifier
                                    .size(110.dp)
                                    .graphicsLayer {
                                        scaleX = artworkScale.value
                                        scaleY = artworkScale.value
                                    }
                                    .clip(CircleShape)
                                    .background(secondaryColor)
                            ) {
                                if (!currentSongArtwork.isNullOrEmpty()) {
                                    AsyncImage(
                                        model = currentSongArtwork,
                                        contentDescription = "Vinyl Artwork",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("🎵", fontSize = 32.sp)
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = overlayAlpha))
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // Center-aligned title and artist
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        MarqueeText(
                            text = currentSongTitle,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            lineHeight = 28.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        MarqueeText(
                            text = if (currentSongArtist.isNotEmpty()) currentSongArtist else "TuneSpark",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Normal,
                            color = textColor.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = currentSongArtist.isNotBlank()) {
                                    openCurrentArtist()
                                }
                        )

                        if (!nowPlayingSourceLine.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = nowPlayingSourceLine,
                                fontSize = 12.sp,
                                color = textColor.copy(alpha = 0.42f),
                                textAlign = TextAlign.Center
                            )
                        }

                        if (isCommentaryEnabled && isMusicContextChecked) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(secondaryColor)
                                    .clickable {
                                        val viewLocal = view
                                        val audioManagerLocal = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
                                        audioManagerLocal?.playSoundEffect(android.media.AudioManager.FX_KEY_CLICK, 1f)
                                        viewLocal.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

                                        val plainTextLyrics = lyricsLines.joinToString("\n") { it.text }
                                        com.tunespark.music.PlaybackService.instance?.generateAndQueueMusicContextForCurrentSong(plainTextLyrics)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Generate Commentary",
                                    tint = textColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Music Progress Slider and Times
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Slider(
                        value = currentPosition.toFloat().coerceIn(0f, if (duration > 0) duration.toFloat() else 1f),
                        onValueChange = { newValue ->
                            currentPosition = newValue.toLong()
                            exoPlayer.seekTo(currentPosition)
                        },
                        valueRange = 0f..(if (duration > 0) duration.toFloat() else 1f),
                        colors = SliderDefaults.colors(
                            activeTrackColor = primaryColor,
                            inactiveTrackColor = secondaryColor,
                            thumbColor = primaryColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatDuration(currentPosition),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = textColor.copy(alpha = 0.6f)
                        )
                        Text(
                            text = formatDuration(duration),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = textColor.copy(alpha = 0.6f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Tab Selector with Like & Share
                RadioTabBar(
                    activeTab = activeTab,
                    onTabSelected = { newTab ->
                        activeTab = newTab
                        com.tunespark.music.SessionManager.saveRadioLayoutState(context, newTab)
                    },
                    currentVideoId = currentVideoId,
                    currentSongTitle = currentSongTitle,
                    currentSongArtist = currentSongArtist,
                    currentSong = currentRadioSong,
                    onQuickAction = onOpenQuickActionForSong,
                    downloadsVersion = downloadsVersion,
                    onDownloadsChanged = onDownloadsChanged,
                    isSignedIn = isSignedIn,
                    isCasting = CastManager.isCasting,
                    onCastClick = { showCastDialog = true },
                    primaryColor = primaryColor,
                    onPrimaryColor = onPrimaryColor,
                    secondaryColor = secondaryColor,
                    onSecondaryColor = onSecondaryColor,
                    textColor = textColor,
                    view = view,
                    audioManager = audioManager,
                    context = context,
                    scope = scope,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                } // closes outer disc view Column
                } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top
                ) {
                val headerTopPadding by animateDpAsState(
                    targetValue = if (isFullPlayerMode) 8.dp else 20.dp,
                    animationSpec = tween(
                        durationMillis = 380,
                        easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                    ),
                    label = "PlayerHeaderTopPadding"
                )
                Spacer(modifier = Modifier.height(headerTopPadding))

                // 3. Current Song Details Row — replaced by the article card when a
                // briefing commentary is playing. The slider, tabs, and content
                // area below remain visible as usual.
                if (briefingArticle != null) {
                    BriefingArticleCard(
                        article = briefingArticle,
                        textColor = textColor,
                        primaryColor = primaryColor,
                        onPrimaryColor = onPrimaryColor,
                        secondaryColor = secondaryColor,
                        onOpenArticle = {
                            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(briefingArticle.url))
                            context.startActivity(intent)
                        }
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 0.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { collapseLyricsOrQueue() }
                            .then(headerSwipeModifier),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(secondaryColor)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { collapseLyricsOrQueue() }
                        ) {
                            if (!currentSongArtwork.isNullOrEmpty()) {
                                AsyncImage(
                                    model = currentSongArtwork,
                                    contentDescription = "Artwork",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("🎵", fontSize = 24.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            MarqueeText(
                                text = currentSongTitle,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = textColor,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            MarqueeText(
                                text = if (currentSongArtist.isNotEmpty()) currentSongArtist else "TuneSpark",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal,
                                color = textColor.copy(alpha = 0.6f),
                                textAlign = TextAlign.Start,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = currentSongArtist.isNotBlank()) {
                                        openCurrentArtist()
                                    }
                            )
                            if (!nowPlayingSourceLine.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = nowPlayingSourceLine,
                                    fontSize = 11.sp,
                                    color = textColor.copy(alpha = 0.42f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (isCommentaryEnabled && isMusicContextChecked) {
                            Spacer(modifier = Modifier.width(12.dp))
                            IconButton(
                                onClick = {
                                    val viewLocal = view
                                    val audioManagerLocal = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
                                    audioManagerLocal?.playSoundEffect(android.media.AudioManager.FX_KEY_CLICK, 1f)
                                    viewLocal.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

                                    val plainTextLyrics = lyricsLines.joinToString("\n") { it.text }
                                    com.tunespark.music.PlaybackService.instance?.generateAndQueueMusicContextForCurrentSong(plainTextLyrics)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(secondaryColor)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Generate Commentary",
                                    tint = textColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedSliderTabSwap(
                    progress = { fullscreenTransition.value },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    normalTopPadding = 16.dp,
                    normalGap = 16.dp,
                    fullTopPadding = 0.dp,
                    fullGap = 0.dp,
                    slider = {
                        // 3.5. Music Progress Slider and Times
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Slider(
                                value = currentPosition.toFloat().coerceIn(0f, if (duration > 0) duration.toFloat() else 1f),
                                onValueChange = { newValue ->
                                    currentPosition = newValue.toLong()
                                    exoPlayer.seekTo(currentPosition)
                                },
                                valueRange = 0f..(if (duration > 0) duration.toFloat() else 1f),
                                colors = SliderDefaults.colors(
                                    activeTrackColor = primaryColor,
                                    inactiveTrackColor = secondaryColor,
                                    thumbColor = primaryColor
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatDuration(currentPosition),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = textColor.copy(alpha = 0.6f)
                                )
                                Text(
                                    text = formatDuration(duration),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = textColor.copy(alpha = 0.6f)
                                )
                            }
                        }
                    },
                    tabBar = {
                        // 4. Tab Selector with Like & Share
                        RadioTabBar(
                            activeTab = activeTab,
                            onTabSelected = { newTab ->
                                activeTab = newTab
                                com.tunespark.music.SessionManager.saveRadioLayoutState(context, newTab)
                            },
                            currentVideoId = currentVideoId,
                            currentSongTitle = currentSongTitle,
                            currentSongArtist = currentSongArtist,
                            currentSong = currentRadioSong,
                            onQuickAction = onOpenQuickActionForSong,
                            downloadsVersion = downloadsVersion,
                            onDownloadsChanged = onDownloadsChanged,
                            isSignedIn = isSignedIn,
                            isCasting = CastManager.isCasting,
                            onCastClick = { showCastDialog = true },
                            primaryColor = primaryColor,
                            onPrimaryColor = onPrimaryColor,
                            secondaryColor = secondaryColor,
                            onSecondaryColor = onSecondaryColor,
                            textColor = textColor,
                            view = view,
                            audioManager = audioManager,
                            context = context,
                            scope = scope,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    },
                    content = {
                        Column(modifier = Modifier.fillMaxSize()) {
                // 5. Content Area (Lyrics or Queue)
                if (activeTab == "lyrics") {
                    LyricsProviderIndicator(
                        providerId = lyricsProviderOverride ?: lyricsProviderId,
                        isLoading = isLyricsLoading,
                        textColor = textColor,
                        audioManager = audioManager,
                        view = view,
                        onProviderSelected = onLyricsProviderSelected
                    )
                    if (isLyricsLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = primaryColor)
                        }
                    } else {
                        var isAutoScrolling by remember { mutableStateOf(false) }
                        var userHasScrolledAway by remember { mutableStateOf(false) }

                        val activeInSight by remember(activeLyricIndex) {
                            derivedStateOf {
                                if (activeLyricIndex < 0 || lyricsLines.isEmpty()) {
                                    true
                                } else {
                                    listState.layoutInfo.visibleItemsInfo.any { it.index == activeLyricIndex }
                                }
                            }
                        }

                        LaunchedEffect(activeInSight, listState.isScrollInProgress) {
                            if (activeInSight) {
                                userHasScrolledAway = false
                            } else if (listState.isScrollInProgress && !isAutoScrolling) {
                                userHasScrolledAway = true
                            }
                        }

                        val isPlaybackDone = remember(exoPlayer.playbackState, isPlaying, currentPosition, duration) {
                            exoPlayer.playbackState == Player.STATE_ENDED || (!isPlaying && currentPosition >= duration - 1000 && duration > 0)
                        }

                        LaunchedEffect(isPlaybackDone) {
                            if (isPlaybackDone) {
                                listState.animateScrollToItem(0)
                            }
                        }

                        LaunchedEffect(lyricsLines) {
                            // New song / refreshed source: start from the top again.
                            if (lyricsLines.isNotEmpty()) {
                                userHasScrolledAway = false
                                listState.scrollToItem(0)
                            }
                        }

                        LaunchedEffect(activeLyricIndex) {
                            if (!userHasScrolledAway && activeLyricIndex in lyricsLines.indices) {
                                isAutoScrolling = true
                                try {
                                    listState.animateScrollToLyric(activeLyricIndex)
                                } finally {
                                    isAutoScrolling = false
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    top = 24.dp,
                                    bottom = if (!isLandscape) 88.dp else 8.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(22.dp)
                            ) {
                                itemsIndexed(lyricsLines) { index, line ->
                                    val isPlaceholder = lyricsLines.size == 1 &&
                                            (line.text.startsWith("No lyrics") ||
                                                    line.text.startsWith("Could not") ||
                                                    line.text.startsWith("No track"))

                                    val lineStart = line.timestampMs
                                    val nextStart = lyricsLines.getOrNull(index + 1)?.timestampMs ?: -1L
                                    val estimatedWordSpan = (line.text.length * 90L).coerceIn(1800L, 8000L)
                                    val lineEnd = when {
                                        lineStart < 0 -> 0L
                                        nextStart > lineStart -> minOf(nextStart, lineStart + estimatedWordSpan)
                                        else -> lineStart + estimatedWordSpan
                                    }

                                    LyricLineRow(
                                        text = line.text,
                                        index = index,
                                        activeLyricIndex = activeLyricIndex,
                                        isPlaceholder = isPlaceholder,
                                        textColor = textColor,
                                        accentColor = primaryColor,
                                        lineStartMs = lineStart,
                                        lineEndMs = lineEnd,
                                        currentPositionMs = if (index == activeLyricIndex) currentPosition else 0L,
                                        seekTimestamp = if (!isPlaceholder && line.timestampMs >= 0) {
                                            line.timestampMs
                                        } else {
                                            null
                                        },
                                        onSeek = onSeekLyric
                                    )
                                }

                                if (lyricsLines.size > 1) {
                                    item {
                                        Spacer(modifier = Modifier.fillParentMaxHeight(0.85f))
                                    }
                                }
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = userHasScrolledAway && activeLyricIndex >= 0,
                                enter = fadeIn(tween(220)) +
                                        slideInVertically(
                                            tween(300, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
                                        ) { it / 3 } +
                                        scaleIn(
                                            tween(300, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
                                            initialScale = 0.9f
                                        ),
                                exit = fadeOut(tween(160)) +
                                        slideOutVertically(tween(200)) { it / 3 } +
                                        scaleOut(tween(200), targetScale = 0.9f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 24.dp)
                            ) {
                                Button(
                                    onClick = {
                                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        userHasScrolledAway = false
                                        scope.launch {
                                            if (activeLyricIndex in lyricsLines.indices) {
                                                isAutoScrolling = true
                                                try {
                                                    listState.animateScrollToLyric(activeLyricIndex)
                                                } finally {
                                                    isAutoScrolling = false
                                                }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = primaryColor,
                                        contentColor = onPrimaryColor
                                    ),
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    elevation = ButtonDefaults.buttonElevation(
                                        defaultElevation = 8.dp,
                                        pressedElevation = 2.dp
                                    )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Sync",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = queueListState,
                        userScrollEnabled = draggedId == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 8.dp)
                            .pointerInput(localQueue) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { startOffset ->
                                        val layoutInfo = queueListState.layoutInfo
                                        val clickedItem = layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                            startOffset.y >= item.offset && startOffset.y <= (item.offset + item.size)
                                        }
                                        if (clickedItem != null) {
                                            draggedId = clickedItem.key as? String
                                            currentTouchY = startOffset.y
                                            dragOffset = 0f
                                            val originalIdx = localQueue.indexOfFirst { it.mediaId == draggedId }
                                            if (originalIdx != -1) {
                                                hoverIndex = originalIdx
                                                triggerVibration(120) // hardware-level long-press physical grab vibration
                                            }
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffset += dragAmount.y
                                        currentTouchY = change.position.y
                                        updateHoverIndex()
                                    },
                                    onDragEnd = {
                                        val originalIdx = playQueue.indexOfFirst { it.mediaId == draggedId }
                                        if (originalIdx != -1 && hoverIndex != -1) {
                                            val targetIdx = if (hoverIndex < originalIdx) {
                                                hoverIndex
                                            } else if (hoverIndex > originalIdx) {
                                                hoverIndex - 1
                                            } else {
                                                originalIdx
                                            }
                                            if (targetIdx != originalIdx) {
                                                exoPlayer.moveMediaItem(originalIdx, targetIdx)
                                            }
                                        }
                                        draggedId = null
                                        hoverIndex = -1
                                        dragOffset = 0f
                                        currentTouchY = 0f
                                    },
                                    onDragCancel = {
                                        val originalIdx = playQueue.indexOfFirst { it.mediaId == draggedId }
                                        if (originalIdx != -1 && hoverIndex != -1) {
                                            val targetIdx = if (hoverIndex < originalIdx) {
                                                hoverIndex
                                            } else if (hoverIndex > originalIdx) {
                                                hoverIndex - 1
                                            } else {
                                                originalIdx
                                            }
                                            if (targetIdx != originalIdx) {
                                                exoPlayer.moveMediaItem(originalIdx, targetIdx)
                                            }
                                        }
                                        draggedId = null
                                        hoverIndex = -1
                                        dragOffset = 0f
                                        currentTouchY = 0f
                                    }
                                )
                            },
                        contentPadding = PaddingValues(
                            bottom = if (!isLandscape) 88.dp else 0.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(localQueue, key = { index, item -> item.mediaId }) { index, item ->
                            val isCurrent = item.mediaId == (playQueue.getOrNull(currentTrackIndex)?.mediaId ?: "")
                            val isCommentary = item.mediaId.startsWith("commentary_")
                            val isDragged = item.mediaId == draggedId

                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Highlightable line before the item
                                DropIndicatorLine(isHighlighted = draggedId != null && hoverIndex == index)

                                QueueSongRow(
                                    item = item,
                                    isCurrent = isCurrent,
                                    isCommentary = isCommentary,
                                    isDragged = isDragged,
                                    swipeEnabled = draggedId == null,
                                    dragOffsetProvider = { dragOffset },
                                    textColor = textColor,
                                    secondaryColor = secondaryColor,
                                    commentaryTitleColor = Color(0xFF5856D6),
                                    onSelect = { exoPlayer.seekToDefaultPosition(index) },
                                    onQuickAction = onOpenQuickActionForQueueSong,
                                    onRemove = { removeQueueItem(item.mediaId) }
                                )

                                if (index == localQueue.size - 1) {
                                    DropIndicatorLine(isHighlighted = draggedId != null && hoverIndex == localQueue.size)
                                }
                            }
                        }
                    }
                }
                        }
                    }
                )
                } // closes tabbed view Column
                } // closes else of if (showDiscView)
                } // closes AnimatedContent content lambda
            } // closes portrait/landscape else
        }
    }

        // Full-screen toggle overlay: bottom-right over the lyrics / up-next
        // panel only (never shown on the disc view). Mirrors the top-left back
        // button's 56 dp circular surface, border and 24 dp icon.
        AnimatedVisibility(
            visible = !isLandscape && activeTab != "none",
            enter = fadeIn(tween(200)) + scaleIn(
                animationSpec = tween(
                    durationMillis = 280,
                    easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                ),
                initialScale = 0.7f
            ),
            exit = fadeOut(tween(150)) + scaleOut(
                animationSpec = tween(durationMillis = 200),
                targetScale = 0.7f
            ),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(weatherBgColor)
                    .border(1.dp, weatherBorderColor, CircleShape)
                    .clickable {
                        audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        isStopExpanded = false
                        isFullPlayerMode = !isFullPlayerMode
                    },
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = isFullPlayerMode,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.7f)) togetherWith
                            (fadeOut(tween(150)) + scaleOut(targetScale = 0.7f))
                    },
                    label = "FullscreenButtonIcon"
                ) { fullscreen ->
                    Icon(
                        imageVector = if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = if (fullscreen) "Exit full screen" else "Full screen",
                        tint = weatherTextColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // AOD layer: pure-black full-screen canvas with only the clock, disc and
        // song title. It fades in above the player so the transition is seamless.
        androidx.compose.animation.AnimatedVisibility(
            visible = isAodMode,
            enter = fadeIn(tween(320)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.fillMaxSize()
        ) {
            AodOverlay(
                songTitle = currentSongTitle,
                songArtwork = currentSongArtwork,
                isPlaying = isPlaying,
                hasNextTrack = hasNextTrack,
                hasPreviousTrack = hasPreviousTrack,
                rotation = rotation,
                swipeOffsetX = swipeOffsetX,
                artworkScale = artworkScale,
                onSwipingChanged = { isSwiping = it },
                exoPlayer = exoPlayer,
                onExit = { isAodMode = false }
            )
        }

        // Cast device picker (opened from the Radio tab bar's cast button).
        CastDeviceDialog(
            show = showCastDialog,
            onDismiss = { showCastDialog = false }
        )
    }
}

/**
 * Shared vertical stack for the progress slider and the Lyrics / Up Next /
 * action strip. In normal mode the slider sits above the strip; in full-screen
 * player mode the slider fades out and is removed from the layout while the
 * strip glides up to sit directly under the song header and the content below
 * expands into the freed space. Everything is measured/placed in one pass from
 * a single animated [progress] value (0 = normal, 1 = full-screen), so the
 * motion tracks at native frame rate without per-frame recomposition.
 */
@Composable
private fun AnimatedSliderTabSwap(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    normalTopPadding: Dp = 16.dp,
    normalGap: Dp = 16.dp,
    fullTopPadding: Dp = 0.dp,
    fullGap: Dp = 0.dp,
    slider: @Composable () -> Unit,
    tabBar: @Composable () -> Unit,
    content: (@Composable () -> Unit)? = null
) {
    Layout(
        modifier = modifier,
        content = {
            slider()
            tabBar()
            if (content != null) {
                content()
            }
        }
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val p = progress().coerceIn(0f, 1f)

        val sliderPlaceable = measurables[0].measure(Constraints(maxWidth = width))
        val tabPlaceable = measurables[1].measure(Constraints(maxWidth = width))

        val nTop = normalTopPadding.roundToPx()
        val nGap = normalGap.roundToPx()
        val fTop = fullTopPadding.roundToPx()
        val fGap = fullGap.roundToPx()
        val sliderH = sliderPlaceable.height
        val tabH = tabPlaceable.height

        // Normal: slider -> gap -> strip -> content.
        // Full-screen: strip -> content (the slider is omitted entirely).
        val normalSliderY = nTop
        val normalTabY = nTop + sliderH + nGap
        val fullTabY = fTop

        val tabY = (normalTabY + (fullTabY - normalTabY) * p).roundToInt()
        val sliderBottom = normalSliderY + sliderH

        // The slider fades out as the strip rises into its lane and only fades
        // back in once the strip has dropped fully below it again. That keeps
        // the two from ever visibly overlapping in either direction.
        val sliderAlpha = ((tabY - sliderBottom).toFloat() / nGap.coerceAtLeast(1).toFloat())
            .coerceIn(0f, 1f)
        val contentTop = tabY + tabH + (fGap * p).roundToInt()

        val hasContent = content != null && measurables.size > 2
        val boundedHeight = hasContent && constraints.hasBoundedHeight
        val layoutHeight = if (boundedHeight) {
            constraints.maxHeight
        } else {
            maxOf(normalTabY + tabH, fullTabY + tabH + fGap)
        }
        val contentHeight = if (boundedHeight) {
            (constraints.maxHeight - contentTop).coerceAtLeast(0)
        } else {
            0
        }
        val contentPlaceable = if (hasContent) {
            if (boundedHeight) {
                measurables[2].measure(
                    Constraints(
                        minWidth = width,
                        maxWidth = width,
                        minHeight = contentHeight,
                        maxHeight = contentHeight
                    )
                )
            } else {
                measurables[2].measure(Constraints(maxWidth = width))
            }
        } else {
            null
        }

        layout(width, layoutHeight) {
            if (sliderAlpha > 0.001f) {
                sliderPlaceable.placeWithLayer(0, normalSliderY) {
                    alpha = sliderAlpha
                }
            }
            tabPlaceable.placeRelative(0, tabY)
            contentPlaceable?.placeRelative(0, contentTop)
        }
    }
}

@Composable
private fun AodOverlay(
    songTitle: String,
    songArtwork: String?,
    isPlaying: Boolean,
    hasNextTrack: Boolean,
    hasPreviousTrack: Boolean,
    rotation: Animatable<Float, AnimationVector1D>,
    swipeOffsetX: Animatable<Float, AnimationVector1D>,
    artworkScale: Animatable<Float, AnimationVector1D>,
    onSwipingChanged: (Boolean) -> Unit,
    exoPlayer: Player,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 80.dp.toPx() } }
    val swipeLimitPx = remember(density) { with(density) { 360.dp.toPx() } }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            // The clock only shows hours and minutes, so wake at the next
            // minute boundary instead of every second (AOD should be frugal).
            delay(60_000L - (now % 60_000L))
        }
    }
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    val timeFormatter = remember(is24Hour) {
        SimpleDateFormat(if (is24Hour) "HH:mm" else "h:mm", Locale.getDefault())
    }
    val amPmFormatter = remember { SimpleDateFormat("a", Locale.getDefault()) }
    val timeText = remember(now, timeFormatter) { timeFormatter.format(Date(now)) }
    val amPmText = remember(now, is24Hour) {
        if (is24Hour) "" else amPmFormatter.format(Date(now))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onExit()
            }
    ) {
        val discSize = if (isLandscape) {
            minOf(maxWidth * 0.34f, maxHeight * 0.52f, 280.dp)
        } else {
            minOf(maxWidth * 0.72f, maxHeight * 0.42f, 300.dp)
        }
        val gap = if (isLandscape) 26.dp else minOf(64.dp, maxHeight * 0.10f)
        val timeFontSize = if (isLandscape) 44.sp else 68.sp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Clock — the largest element, sitting above the disc.
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = timeText,
                    color = Color.White,
                    fontSize = timeFontSize,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-1).sp
                )
                if (amPmText.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = amPmText,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = if (isLandscape) 15.sp else 20.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = if (isLandscape) 8.dp else 12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(gap))

            // The disc keeps every gesture from the main player: tap to
            // play/pause, swipe for previous/next, long-press to leave AOD.
            Box(
                modifier = Modifier
                    .size(discSize)
                    .pointerInput(hasNextTrack, hasPreviousTrack, swipeThresholdPx, swipeLimitPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { onSwipingChanged(true) },
                            onDragEnd = {
                                scope.launch {
                                    if (swipeOffsetX.value < -swipeThresholdPx && hasNextTrack) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        swipeOffsetX.animateTo(
                                            -swipeLimitPx,
                                            tween(200, easing = LinearOutSlowInEasing)
                                        )
                                        exoPlayer.seekToNext()
                                        swipeOffsetX.snapTo(swipeLimitPx)
                                        swipeOffsetX.animateTo(
                                            0f,
                                            spring(
                                                Spring.DampingRatioNoBouncy,
                                                Spring.StiffnessMediumLow
                                            )
                                        )
                                    } else if (swipeOffsetX.value > swipeThresholdPx && hasPreviousTrack) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        swipeOffsetX.animateTo(
                                            swipeLimitPx,
                                            tween(200, easing = LinearOutSlowInEasing)
                                        )
                                        exoPlayer.seekToPrevious()
                                        swipeOffsetX.snapTo(-swipeLimitPx)
                                        swipeOffsetX.animateTo(
                                            0f,
                                            spring(
                                                Spring.DampingRatioNoBouncy,
                                                Spring.StiffnessMediumLow
                                            )
                                        )
                                    } else {
                                        swipeOffsetX.animateTo(
                                            0f,
                                            spring(
                                                Spring.DampingRatioMediumBouncy,
                                                Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                    onSwipingChanged(false)
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        0f,
                                        spring(
                                            Spring.DampingRatioMediumBouncy,
                                            Spring.StiffnessMedium
                                        )
                                    )
                                    onSwipingChanged(false)
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch { swipeOffsetX.snapTo(swipeOffsetX.value + dragAmount) }
                            }
                        )
                    }
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            scope.launch {
                                artworkScale.animateTo(0.88f, tween(80, easing = LinearEasing))
                                artworkScale.animateTo(
                                    1f,
                                    spring(
                                        Spring.DampingRatioMediumBouncy,
                                        Spring.StiffnessMediumLow
                                    )
                                )
                            }
                            if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        onLongClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            onExit()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = swipeOffsetX.value
                            rotationZ = rotation.value
                        }
                        .clip(CircleShape)
                        .background(Color(0xFF181818)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.875f)
                            .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.708f)
                            .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                    )

                    val overlayAlpha by animateFloatAsState(
                        targetValue = if (artworkScale.value < 0.95f) 0.3f else 0f,
                        animationSpec = tween(durationMillis = 100),
                        label = "AodArtworkTapOverlay"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.458f)
                            .graphicsLayer {
                                scaleX = artworkScale.value
                                scaleY = artworkScale.value
                            }
                            .clip(CircleShape)
                            .background(Color(0xFF232327))
                    ) {
                        if (!songArtwork.isNullOrEmpty()) {
                            AsyncImage(
                                model = songArtwork,
                                contentDescription = "Vinyl Artwork",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🎵", fontSize = 32.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = overlayAlpha))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(gap))

            // Only the song title stays on screen with the clock and disc.
            Text(
                text = songTitle,
                color = Color.White,
                fontSize = if (isLandscape) 20.sp else 26.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun BriefingArticleCard(
    article: BriefingArticleUi,
    textColor: Color,
    primaryColor: Color,
    onPrimaryColor: Color,
    secondaryColor: Color,
    onOpenArticle: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Compact horizontal card that takes the place of the song details row
    // (64dp thumbnail + title/artist subtitle + "Open Article" affordance).
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(secondaryColor)
            .clickable(onClick = onOpenArticle)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Article thumbnail
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Gray.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            if (article.thumbnail.isNotEmpty()) {
                AsyncImage(
                    model = article.thumbnail,
                    contentDescription = article.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text("📰", fontSize = 24.sp)
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Headline + Source
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = article.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = article.source.ifEmpty { "News Briefing" },
                fontSize = 13.sp,
                color = textColor.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // "Open Article" tap target
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(primaryColor)
                .clickable(onClick = onOpenArticle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ArrowBack,
                contentDescription = "Open Article",
                tint = onPrimaryColor,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        rotationZ = 180f // point right
                    }
            )
        }
    }
}
/**
 * Small, tap-to-change indicator shown above the lyrics. It displays which
 * provider supplied the current lyrics and opens a menu that applies an
 * on-the-spot choice for this track only.
 */
@Composable
private fun LyricsProviderIndicator(
    providerId: String?,
    isLoading: Boolean,
    textColor: Color,
    audioManager: AudioManager,
    view: android.view.View,
    onProviderSelected: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val info = providerId?.let { LyricsProviderRegistry.info(it) }
    val label = when {
        isLoading -> "Searching lyrics…"
        info != null -> "Lyrics · ${info.displayName}"
        else -> "Lyrics source"
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                    audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    expanded = true
                }
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                color = textColor.copy(alpha = 0.6f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = "Change lyrics source",
                tint = textColor.copy(alpha = 0.55f),
                modifier = Modifier.size(14.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("Auto (priority order)", fontSize = 14.sp) },
                onClick = {
                    expanded = false
                    onProviderSelected(null)
                }
            )
            LyricsProviderRegistry.all.forEach { provider ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = provider.displayName,
                            fontSize = 14.sp,
                            fontWeight = if (provider.id == providerId) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        expanded = false
                        onProviderSelected(provider.id)
                    }
                )
            }
        }
    }
}