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
        val first = clients.first()
        assertEquals("VISIONOS", first.clientName)
        assertEquals("0.1", first.clientVersion)
        assertEquals("MOBILE", first.platform)
        assertEquals("VISION_OS", first.osName)
        assertTrue(first.useMusicPlayerEndpoint)

        val visionOsCount = clients.takeWhile { it.clientName == "VISIONOS" }.size
        assertTrue(visionOsCount >= 2)

        val producerIndex = clients.indexOfFirst { it.clientName == "IOS_PRODUCER" }
        val legacyIndex = clients.indexOfFirst { it.clientName == "ANDROID_VR" }
        assertTrue(producerIndex > visionOsCount - 1)
        assertTrue(producerIndex < legacyIndex)
        assertTrue(clients.indexOfFirst { it.clientName == "IOS" } > legacyIndex)
    }

    @Test
    fun sanitizesVisitorDataBeforeSendingIt() {
        assertEquals("CgtExampleVisitor", StreamUrlResolver.sanitizeVisitorData(" Cgt\nExample\tVisitor "))
        assertNull(StreamUrlResolver.sanitizeVisitorData("   "))
        assertNull(StreamUrlResolver.sanitizeVisitorData("bad\u0000value"))
    }
}
