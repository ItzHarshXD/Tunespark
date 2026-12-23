package com.tunespark.music

import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.YouTubeClient
import com.tunespark.music.provider.AudioProvider
import com.tunespark.music.provider.AudioSourceSelector
import com.tunespark.music.provider.ResolvedStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.LinkedHashMap

object StreamUrlResolver {
    // Cache for playback tracking URLs mapping videoId -> videostatsPlaybackUrl
    val playbackTrackingCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(100, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                return size > 100
            }
        }
    )

    // YouTube may block or omit stream URLs for some client profiles. Try several
    // InnerTube clients and use the first playable audio stream we can resolve.
    //
    // Order matters: tokenless VISIONOS 0.1 is the current upstream
    // (Metrolist / InnerTubeX) audio fallback and is exempt from YouTube's GVS
    // proof-of-origin requirement, so its direct URLs serve the whole track.
    // VISIONOS 1.02 and its variants stay behind it as alternates, followed by
    // IOS_PRODUCER, the tokenless progressive (itag 18) last resort. ANDROID_VR
    // and IOS have required GVS since August 2026 — their URLs only serve
    // roughly the first ~1 MB and then answer HTTP 403, which used to reach
    // ExoPlayer and surface as "Playback error, skipping song...". Keep the
    // token-exempt clients first and the older clients only as fallbacks.
    internal val clients = listOf(
        YouTubeClient.VISIONOS_0_1,
        YouTubeClient.VISIONOS,
        YouTubeClient.VISIONOS_APP,
        YouTubeClient.VISIONOS_1_04,
        YouTubeClient.IOS_PRODUCER,
        YouTubeClient.TVHTML5_SIMPLY_EMBEDDED_PLAYER,
        YouTubeClient.TVHTML5,
        YouTubeClient.ANDROID_VR_1_43_32,
        YouTubeClient.ANDROID_VR_1_61_48,
        YouTubeClient.ANDROID_NO_SDK,
        YouTubeClient.WEB_REMIX,
        YouTubeClient.IOS,
        YouTubeClient.WEB,
        YouTubeClient.MOBILE
    )

    private val visitorDataMutex = Mutex()

    /**
     * Joins line-wrapped visitor data and rejects values that cannot safely be
     * sent as an HTTP header or put in the player context. Mirrors upstream
     * InnerTubeX's `sanitizeVisitorData`.
     */
    internal fun sanitizeVisitorData(value: String?): String? =
        value
            ?.filterNot(Char::isWhitespace)
            ?.takeIf { candidate -> candidate.isNotEmpty() && candidate.all { it in '!'..'~' } }

    private suspend fun fetchVisitorData(): String? =
        sanitizeVisitorData(
            runCatching { YouTube.visitorData().getOrNull() }.getOrNull()
        )

    private suspend fun updateVisitorData(value: String?) {
        val sanitized = sanitizeVisitorData(value) ?: return
        visitorDataMutex.withLock {
            if (YouTube.visitorData != sanitized) {
                YouTube.visitorData = sanitized
            }
        }
    }

    /**
     * visionOS stream requests need a visitor identity to clear YouTube's bot
     * check. The app never populated `YouTube.visitorData` eagerly, so make
     * sure one exists before the first player call. Failures are harmless and
     * let the client loop continue; the player response itself also carries a
     * visitor identity that the loop can adopt and retry with.
     */
    private suspend fun ensureVisitorData() {
        if (!YouTube.visitorData.isNullOrBlank()) return
        visitorDataMutex.withLock {
            if (!YouTube.visitorData.isNullOrBlank()) return
            val fetched = fetchVisitorData() ?: return
            YouTube.visitorData = fetched
        }
    }

    /**
     * Forces a new `sw.js_data` fetch, used when a player call rejects the
     * current visitor identity as a bot check. Returns the new value or null
     * when fetching failed.
     */
    private suspend fun refreshVisitorData(): String? {
        val fetched = fetchVisitorData() ?: return null
        visitorDataMutex.withLock {
            YouTube.visitorData = fetched
        }
        return fetched
    }

    private fun indicatesVisitorRejection(status: String, reason: String?): Boolean {
        if (status == "LOGIN_REQUIRED") return true
        if (status != "UNPLAYABLE") return false
        val message = reason?.lowercase().orEmpty()
        return "bot" in message || "sign in" in message
    }

    /**
     * Resolves the best source for a song.
     *
     * YouTube Music is always resolved first. When the user has enabled the
     * JioSaavn source and a confident match exists, [AudioSourceSelector]
     * compares the verified renditions and may choose JioSaavn instead.
     *
     * The returned [ResolvedStream] carries the provider, codec and the
     * bitrate of the rendition that will actually play — never a requested
     * quality.
     */
    suspend fun resolveStream(
        songId: String,
        title: String?,
        artist: String?,
        album: String?,
        durationSeconds: Int?,
        jioSaavnEnabled: Boolean,
        forceAlternate: Boolean = false,
        explicit: Boolean = false,
        failedProvider: AudioProvider? = null,
    ): ResolvedStream? = withContext(Dispatchers.IO) {
        AudioSourceSelector.resolve(
            songId = songId,
            title = title,
            artist = artist,
            album = album,
            durationSeconds = durationSeconds,
            jioSaavnEnabled = jioSaavnEnabled,
            forceAlternate = forceAlternate,
            explicit = explicit,
            failedProvider = failedProvider,
        )
    }

    /**
     * Backwards-compatible YouTube-only entry point used by older call sites.
     * New code should call [resolveStream] so JioSaavn can be considered.
     */
    suspend fun resolveStreamUrl(videoId: String): String? =
        resolveYouTubeStream(videoId)?.url

    /**
     * Resolves a direct YouTube Music stream and reports its real codec and
     * bitrate from the selected InnerTube format.
     */
    suspend fun resolveYouTubeStream(videoId: String): ResolvedStream? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null

        ensureVisitorData()

        var resolved: ResolvedStream? = null
        for (client in clients) {
            if (resolved != null) break
            try {
                var attempts = 0
                while (attempts < 2 && resolved == null) {
                    val visitorBefore = YouTube.visitorData
                    val result = YouTube.player(videoId = videoId, client = client)
                    val response = result.getOrNull()
                    if (response == null) {
                        result.exceptionOrNull()?.printStackTrace()
                        break
                    }

                    val status = response.playabilityStatus.status
                    val responseVisitor = sanitizeVisitorData(response.responseContext.visitorData)

                    if (status == "OK") {
                        if (responseVisitor != null) updateVisitorData(responseVisitor)

                        val formats = (response.streamingData?.adaptiveFormats ?: emptyList()) +
                                (response.streamingData?.formats ?: emptyList())

                        // Prefer genuine audio-only formats, but accept any direct
                        // URL as a last resort so playback survives client changes
                        // (e.g. IOS_PRODUCER's progressive itag 18 muxed stream).
                        val audioFormats = formats.filter { it.isAudio && !it.url.isNullOrBlank() }
                        val candidates = audioFormats.ifEmpty {
                            formats.filter { !it.url.isNullOrBlank() }
                        }

                        // Prefer the original (non-auto-dubbed) audio track, then
                        // the highest actual bitrate the client offered.
                        val format = candidates
                            .filter { it.isOriginal }
                            .ifEmpty { candidates }
                            .maxByOrNull { it.averageBitrate ?: it.bitrate }

                        val url = format?.url
                        if (url != null) {
                            resolved = ResolvedStream(
                                url = url,
                                provider = AudioProvider.YOUTUBE_MUSIC,
                                codec = codecOf(format.mimeType),
                                bitrateKbps = ((format.averageBitrate ?: format.bitrate) / 1000)
                                    .takeIf { it > 0 },
                            )
                            val trackingUrl = response.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                            if (trackingUrl != null) {
                                playbackTrackingCache[videoId] = trackingUrl
                            }
                        }
                        break
                    }

                    // A rejected/stale visitor produces UNPLAYABLE or LOGIN_REQUIRED
                    // together with a fresh visitor in responseContext (or none when
                    // the session needs a new sw.js_data fetch). Adopt it and retry
                    // this client once before falling through to the next one.
                    if (attempts == 0) {
                        val refreshed = when {
                            responseVisitor != null && responseVisitor != visitorBefore -> responseVisitor
                            indicatesVisitorRejection(status, response.playabilityStatus.reason) ->
                                refreshVisitorData()
                            else -> null
                        }
                        if (refreshed != null && refreshed != visitorBefore) {
                            updateVisitorData(refreshed)
                            attempts++
                            continue
                        }
                    }
                    break
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        resolved
    }

    /** Maps an InnerTube mime type to a human-readable codec name. */
    internal fun codecOf(mimeType: String): String? {
        val lower = mimeType.lowercase()
        return when {
            lower.contains("opus") -> "Opus"
            lower.contains("mp4a") || lower.contains("aac") || lower.contains("audio/mp4") -> "AAC"
            lower.contains("mp3") || lower.contains("mpeg") -> "MP3"
            lower.contains("vorbis") -> "Vorbis"
            else -> mimeType.substringAfter("audio/", "")
                .substringBefore(";")
                .trim()
                .takeIf { it.isNotBlank() }
        }
    }
}
