package com.tunespark.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamUrlResolverTest {

    @Test
    fun mapsKnownMimeTypesToCodecNames() {
        assertEquals("Opus", StreamUrlResolver.codecOf("audio/webm; codecs=opus"))
        assertEquals("AAC", StreamUrlResolver.codecOf("audio/mp4; codecs=mp4a.40.2"))
        assertEquals("MP3", StreamUrlResolver.codecOf("audio/mpeg"))
        assertEquals("Vorbis", StreamUrlResolver.codecOf("audio/ogg; codecs=vorbis"))
    }

    @Test
    fun unknownMimeTypeFallsBackToItsSubtype() {
        assertEquals("flac", StreamUrlResolver.codecOf("audio/flac"))
        assertNull(StreamUrlResolver.codecOf("audio/"))
    }

    @Test
    fun prefersTokenExemptVisionOsClientsBeforeLegacyClients() {
        val clients = StreamUrlResolver.clients
        assertEquals("VISIONOS", clients.first().clientName)
        val visionOsCount = clients.takeWhile { it.clientName == "VISIONOS" }.size
        assertTrue(visionOsCount >= 2)
        assertTrue(clients.indexOfFirst { it.clientName == "IOS" } > visionOsCount)
        assertTrue(clients.indexOfFirst { it.clientName == "ANDROID_VR" } > visionOsCount)
    }
}
