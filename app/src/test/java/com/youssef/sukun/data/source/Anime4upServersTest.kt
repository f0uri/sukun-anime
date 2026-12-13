package com.youssef.sukun.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The details endpoint is the show's, and the episode's own servers live inside it. Asking it
 * with an episode id answers 404, which is what made every anime4up tap fail.
 */
class Anime4upServersTest {

    private val detail = """
        {"id":"show1","episodes":[
          {"number":1,"id":"ep-one","watch_servers":[{"host":"vidmoly.net","embed_url":"https://vidmoly.net/embed-a.html"}]},
          {"number":148,"id":"ep-148","watch_servers":[{"host":"mega.nz","embed_url":"https://mega.nz/x"},{"host":"vidmoly.net","embed_url":"https://vidmoly.net/embed-b.html"}]}
        ]}
    """.trimIndent()

    @Test
    fun theEpisodesOwnServersAreFoundByItsId() {
        val servers = Anime4upSource.serversFor(detail, "ep-148", 148)
        assertEquals(2, servers.size)
        assertEquals("vidmoly.net", servers[1].optString("host"))
        assertEquals("https://vidmoly.net/embed-b.html", servers[1].optString("embed_url"))
    }

    @Test
    fun anIdThatChangedUpstreamFallsBackToTheNumber() {
        val servers = Anime4upSource.serversFor(detail, "stale-id", 1)
        assertEquals(1, servers.size)
        assertEquals("https://vidmoly.net/embed-a.html", servers[0].optString("embed_url"))
    }

    @Test
    fun anEpisodeTheShowDoesNotListHasNoServers() {
        assertTrue(Anime4upSource.serversFor(detail, "nope", 999).isEmpty())
        assertTrue(Anime4upSource.serversFor("not json", "ep-1", 1).isEmpty())
    }
}
