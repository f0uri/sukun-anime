package com.youssef.sukun.data.source

/** One title in a source's catalogue. */
data class SourceShow(
    val id: String,
    val title: String,
    val cover: String,
    val episodes: Int,
    val year: Int,
    /** The site's own categories for this title, empty when it published none. */
    val categories: List<String> = emptyList()
)

/** One episode of a title. [key] is what the source needs to ask for the stream. */
data class SourceEpisode(
    val number: Int,
    val title: String,
    val key: String
)

/** A playable address. [hls] tells the player which extractor to use. */
data class SourceStream(val url: String, val hls: Boolean, val quality: String = "")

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

    /**
     * Why this source did not answer the last time it was asked, in one word, or null when
     * it was not asked or it answered. A challenged read is the case this exists for: a
     * source that was asked and refused must never look like a source that had nothing.
     */
    val lastDecline: String? get() = null

    /**
     * False when this source knows it cannot answer right now, so the chain can leave it out
     * instead of spending its time to find that out. A tap must not pay for a source that is
     * already known to be shut.
     */
    fun canServe(): Boolean = true

    suspend fun catalogue(): List<SourceShow>

    /**
     * A source that finds a show by name itself, because it has no cheap catalogue to list.
     *
     * A browser source works this way: its own search page is read in the offscreen browser
     * and the first show it answers is the one meant. Null means this source could not find
     * the show, and the chain moves on.
     */
    suspend fun showFor(titles: List<String>): SourceShow? = null

    suspend fun episodes(show: SourceShow): List<SourceEpisode>

    suspend fun stream(show: SourceShow, episode: SourceEpisode): SourceStream?

    // Browser sources only. An API source answers empty or false to all of these.

    val homeUrl: String

    fun searchUrl(query: String): String

    /** True when this address is a frame this source wants to resolve itself. */
    fun isStreamFrame(url: String): Boolean = false

    /** The playable address behind an embed page, for the sources that resolve one. */
    suspend fun resolve(embedUrl: String): String? = null
}

object Sources {

    /**
     * The application context, so a source can read a page in the browser.
     *
     * A plain client is refused on some networks where the browser is not, so the sources
     * read their pages the way the phone's browser does. This is set once at start.
     */
    @Volatile
    private var appContext: android.content.Context? = null

    fun attach(context: android.content.Context) {
        appContext = context.applicationContext
    }

    val context: android.content.Context? get() = appContext

    /** Order matters: the first source that answers wins, and the default is the first. */
    /**
     * The measured order: snoanime first (18 of 20 back-catalogue episodes, ~1.9 s median),
     * then anime4up (12 of 20 by page read, 17 of 20 through the megamax resolver), then
     * shahiid, whose embeds carry no native stream but whose lists still answer.
     */
    private val anime: List<StreamSource> =
        // Measured on 20 back-catalogue episodes: snoanime played 18 of 20 at a median ~1.9 s
        // to first byte, anime4up 12 of 20 at ~8.1 s because most of its mirrors are dead
        // ends. witanime stays first because it finds the show and its rows; it does not
        // stream (its mirrors are embed players and one one-shot link).
        // witanime is gone by his decision ("حدف انت witanime"). Its lists were the best but
        // its player mounts only behind a click and then opens an embed we cannot play, so a
        // list from there led every tap into a no-player page. With the list and the stream
        // coming from the same sources, that mismatch cannot happen at all.
        // Lists: witanime first, because its episode lists are the best we have and his
        // decision was to keep them. It never plays anything.
        // blkom sits second: snoanime needs no browser and covers 18 of 20 back-catalogue
        // episodes, blkom costs one page load and covers 20 of 20, and both of them carry
        // Arabic hardsubs. It is ahead of anime4up, whose last-resort megamax mirror has no
        // Arabic subtitles at all.
        // blkom and shahiid left the list chain on his 11:56pm log. blkom never clears on his
        // network - "clearance missing (page loaded)" on every title and one outright failure -
        // so its pass could only cost time; shahiid is 285 films and ONAs with no TV series at
        // all, 3.3-4.1 s of every cold walk for a list it cannot hold. Both keep their code and
        // stay resolvable by id, so a row stored under their name still plays through them.
        // anime3rb is last on purpose: its catalogue is challenged, so it costs a browser pass,
        // and it is unverified from his network. A source that has to prove itself goes behind
        // the ones that already answer, where it can only win when they have nothing.
        listOf(WitanimeSource, SnoanimeSource, Anime4upSource, Anime3rbSource)

    /**
     * Out of the chain, still answerable by name.
     *
     * A list stored before a source left names that source, and [byId] has to find it, or a row
     * it listed would be played by whichever source happens to be first.
     */
    private val retired: List<StreamSource> = listOf(BlkomSource, ShahiidSource)

    private var films: StreamSource? = null

    /** Registered once from the app, because its client needs a Context. */
    fun registerFilms(source: StreamSource) {
        films = source
    }

    /** Films and series are their own section and are not part of the anime chain. */
    val all: List<StreamSource> get() = anime + retired + listOfNotNull(films)

    val animeSources: List<StreamSource> get() = anime

    /**
     * Who may play, in the measured order. witanime is deliberately absent: its watch page
     * mounts a player only behind a click and then opens an embed we cannot play, so asking it
     * for a stream is what put every tap on «الصفحة لا تعرض مشغّلًا لهذه الحلقة».
     */
    val streamSources: List<StreamSource>
        get() = anime.filter { it.id != WitanimeSource.id }

    /** The films and series section: everything that is not the anime chain. */
    val filmSources: List<StreamSource> get() = listOfNotNull(films)

    /**
     * Called when the app returns to the foreground. A cached catalogue must not hide an
     * episode published while the app was in the background.
     */
    fun refresh() {
        Anime4upSource.invalidate()
        SnoanimeSource.invalidate()
        BlkomSource.invalidate()
    }

    val default: StreamSource get() = all.first()

    fun byId(id: String): StreamSource = all.firstOrNull { it.id == id } ?: default
}
