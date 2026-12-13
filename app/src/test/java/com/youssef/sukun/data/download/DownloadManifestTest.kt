package com.youssef.sukun.data.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The list of downloads has to survive a restart and a half-written row, because it is the
 * only record of files that are already on the device.
 */
class DownloadManifestTest {

    private fun record(
        key: String = "hoppers|1",
        state: DownloadState = DownloadState.DONE,
        done: Long = 100L,
        total: Long = 100L
    ) = DownloadRecord(
        key = key,
        showTitle = "Hoppers",
        episodeNumber = 1,
        episodeTitle = "الحلقة 1",
        poster = "https://image.tmdb.org/t/p/w500/x.jpg",
        url = "https://example.test/ep1.mp4",
        fileName = "hoppers-1.mp4",
        bytesTotal = total,
        bytesDone = done,
        state = state,
        error = "",
        rangeSupported = true,
        updatedAt = 1_700_000_000_000L
    )

    @Test
    fun aRecordSurvivesTheRoundTrip() {
        val restored = DownloadManifest.fromJson(DownloadManifest.toJson(listOf(record())))
        assertEquals(1, restored.size)
        assertEquals("hoppers|1", restored[0].key)
        assertEquals("Hoppers", restored[0].showTitle)
        assertEquals(DownloadState.DONE, restored[0].state)
        assertEquals(100L, restored[0].bytesDone)
        assertTrue(restored[0].rangeSupported)
    }

    @Test
    fun aBrokenRowIsDroppedAndTheRestSurvive() {
        val good = DownloadManifest.toJson(listOf(record()))
        val broken = "[{\"show\":\"no key or file\"}," + good.removePrefix("[")
        val restored = DownloadManifest.fromJson(broken)
        assertEquals(1, restored.size)
        assertEquals("hoppers|1", restored[0].key)
    }

    @Test
    fun aManifestThatIsNotJsonIsAnEmptyListNotACrash() {
        assertTrue(DownloadManifest.fromJson("").isEmpty())
        assertTrue(DownloadManifest.fromJson("not json at all").isEmpty())
    }

    @Test
    fun theKeyAndTheFileNameAreStableAndDistinct() {
        val one = DownloadRecord.keyFor("Hoppers", 1)
        val two = DownloadRecord.keyFor("Hoppers", 2)
        assertNotEquals(one, two)
        assertEquals(one, DownloadRecord.keyFor("hoppers", 1))
        assertNotEquals(
            DownloadRecord.fileNameFor("Hoppers", 1),
            DownloadRecord.fileNameFor("Hoppers", 2)
        )
    }

    @Test
    fun progressNeverGoesPastWhole() {
        assertEquals(1f, record(done = 300L, total = 100L).fraction, 0.0001f)
        assertEquals(0f, record(done = 0L, total = 0L).fraction, 0.0001f)
    }
}
