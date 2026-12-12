package com.youssef.sukun.data.source

/**
 * Where an episode comes from. The player only ever sees a resolved MP4, so a second site
 * is added by writing another implementation of this and listing it in [Sources]; nothing
 * in the player or the watch screen changes.
 */
interface StreamSource {

    /** Stable id, used by the cache and by the settings row that will pick a source. */
    val id: String

    /** What the site wants to see as the referer on the request that yields the file. */
    val referer: String

    /** The catalogue entry point, opened in the browser view. */
    val homeUrl: String

    /** The site's own search page for a title. */
    fun searchUrl(query: String): String

    /** A frame the app must resolve itself instead of letting the browser load it. */
    fun isStreamFrame(url: String): Boolean

    /** The MP4 behind a frame, or null when the host answered with something else. */
    suspend fun resolve(embedUrl: String): String?
}

object Sources {

    /** The one source that ships today. A movie source is added to this list later. */
    val all: List<StreamSource> = listOf(WitanimeSource)

    val default: StreamSource get() = all.first()

    fun byId(id: String): StreamSource = all.firstOrNull { it.id == id } ?: default
}
