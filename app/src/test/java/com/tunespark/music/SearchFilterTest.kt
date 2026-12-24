package com.tunespark.music

import com.metrolist.innertube.YouTube
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFilterTest {

    @Test
    fun allSearchFiltersAreDistinctAndNonEmpty() {
        val filters = listOf(
            YouTube.SearchFilter.FILTER_SONG,
            YouTube.SearchFilter.FILTER_VIDEO,
            YouTube.SearchFilter.FILTER_ALBUM,
            YouTube.SearchFilter.FILTER_ARTIST,
            YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST,
            YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST,
            YouTube.SearchFilter.FILTER_PODCAST,
            YouTube.SearchFilter.FILTER_EPISODE,
            YouTube.SearchFilter.FILTER_PROFILE,
        )
        assertTrue(filters.all { it.value.isNotBlank() })
        assertTrue(filters.map { it.value }.toSet().size == filters.size)
    }

    @Test
    fun episodeFilterDoesNotSelectProfiles() {
        assertNotEquals(
            YouTube.SearchFilter.FILTER_PROFILE.value,
            YouTube.SearchFilter.FILTER_EPISODE.value,
        )
        assertTrue(YouTube.SearchFilter.FILTER_EPISODE.value.startsWith("EgWKAQJI"))
    }
}
