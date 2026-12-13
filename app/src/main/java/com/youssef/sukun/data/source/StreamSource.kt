package com.youssef.sukun.data.source

/** One title in a source's catalogue. */
data class SourceShow(
    val id: String,
    val title: String,
    val cover: String,
    val episodes: Int,
    val year: Int
)

/** One episode of a title. [key] is what the source needs to ask for the stream. */
data class SourceEpisode(
    val number: Int,
    val title: String,
    val key: String
)

/** A playable address. [hls] tells the player which extractor to use. */
data class SourceStream(val url: String, val hls: Boolean)

/**
 * Where episodes come from. The player only ever receives a [SourceStream], so a site is
 * added by writing one implementation and listing it in [Sources]; nothing in the player
 * or in the browsing screen changes.
 *
 * A source is either an API source, which lists its own catalogue and hands back a direct
 * address, or a browser source, which only works inside the WebView and answers with a
 * frame the app resolves itself.
 */
interface StreamSource {

    val id: String

    /** What the source picker shows. */
    val label: String

    /** True when the catalogue exists only inside the browser view. */
    val browserOnly: Boolean

    suspend fun catalogue(): List<SourceShow> = emptyList()

    suspend fun episodes(show: SourceShow): List<SourceEpisode> = emptyList()

    suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream? = null

    // Browser sources only.

    val homeUrl: String get() = ""

    fun searchUrl(query: String): String = homeUrl

    fun isStreamFrame(url: String): Boolean = false

    suspend fun resolve(embedUrl: String): String? = null
}

object Sources {

    /** Order matters: the first source that answers wins, and the default is the first. */
    val all: List<StreamSource> = listOf(SnoanimeSource, Anime4upSource, WitanimeSource)

    val default: StreamSource get() = all.first()

    fun byId(id: String): StreamSource = all.firstOrNull { it.id == id } ?: default
}
