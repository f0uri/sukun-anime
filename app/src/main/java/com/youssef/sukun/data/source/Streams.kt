package com.youssef.sukun.data.source

import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** A stream that is ready for the player, with what the source says about it. */
data class ResolvedStream(
    val url: String,
    val hls: Boolean,
    val quality: String,
    val sourceId: String,
    val title: String
)

/**
 * The failover chain for one episode. Sources are tried in their declared order and the
 * first that answers wins; a source with no such title, no such episode or no live mirror
 * is skipped, so the switch is invisible to the person watching.
 */
object Streams {

    /**
     * A source is now read in the browser, which takes longer than a plain request: the
     * page has to load before its text is read. Fifteen seconds cut every browser read off
     * before it could answer, and ten seconds cut it off sooner still, so this sits above the
     * browser read's own 25 s budget. It costs nothing on the happy path: the walk hands back
     * the first answer the moment it arrives, and this only bounds a source that has not
     * spoken yet.
     */
    private const val PER_SOURCE_MS = 30_000L

    /**
     * True when the last walk refused a list because its length could not be this entry's.
     * The screen needs it even when every source was refused, which is the case where the
     * walk has no listing to hand back and the reason would otherwise vanish.
     */
    @Volatile
    var lastRefused: Boolean = false
        private set

    /**
     * The chain's own last word about why it ended with nothing, as the source's id and its
     * one-word state ("snoanime|timeout").
     *
     * The screen needs it because the row's source and the source that failed are often not
     * the same one: a witanime row is played by this chain, and quoting witanime's state for
     * a failure it never took part in names the wrong step.
     */
    @Volatile
    var lastChainDecline: String? = null
        private set

    /** The episode rows a title has, from the first source in this chain that has them. */
    data class EpisodeListing(
        val sourceId: String,
        val show: SourceShow,
        val episodes: List<SourceEpisode>,
        /**
         * A source that was asked for this list and did not answer, in the words the show
         * page shows. A shorter list from another source is not the same thing as the right
         * list, and the screen says so instead of letting nine rows look like the truth.
         */
        val declined: String? = null,
        /**
         * True when the rows a source returned do not match the count AniList holds. The rows
         * are still drawn; the screen says the counts disagree in one line.
         */
        val mismatch: Boolean = false,
        /**
         * True when the show itself is not carried and these rows are the base series' run.
         * The screen says so in one line: an honest near miss, never a silent substitution.
         */
        val approximate: Boolean = false
    ) {
        val showTitle: String get() = show.title
    }

    /**
     * The list the details screen shows, taken from the same walk that plays an episode:
     * the first source that knows the title and answers with episodes. That is what makes
     * "a row that exists is a row that plays" true, rather than a promise about it.
     */
    suspend fun episodeList(
        title: String,
        chain: List<StreamSource> = Sources.animeSources
    ): EpisodeListing? = episodeList(listOf(title), null, chain)

    /**
     * The same walk, matched against every name we hold for a show.
     *
     * One name is not enough: AniList calls a show "Attack on Titan" and the Arabic source
     * lists it as "هجوم العمالقة", so a single-title match found nothing and every row the
     * screen showed failed when it was tapped. Any of the names matching is a match.
     */
    suspend fun episodeList(
        titles: List<String>,
        knownCount: Int? = null,
        chain: List<StreamSource> = Sources.animeSources
    ): EpisodeListing? {
        lastRefused = false
        if (chain.isEmpty()) return null
        val outcome = kotlinx.coroutines.CompletableDeferred<EpisodeListing?>()
        val declines = java.util.Collections.synchronizedList(ArrayList<String>())
        val left = java.util.concurrent.atomic.AtomicInteger(chain.size)
        // The walk runs in a scope of its own, never in the caller's. A coroutineScope does not
        // return until every child has finished, and cancel() cannot interrupt a plain OkHttp
        // call, so one source still on the wire held the whole list: a winner at one second
        // waited for a browser read's socket timeout before the screen was given its rows.
        val job = kotlinx.coroutines.SupervisorJob()
        val walkScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + job)
        try {
            // Asked in parallel for the same reason the stream chain is: in series the first
            // open of a show waited for witanime's browser read before snoanime was started.
            for (source in chain) {
                walkScope.launch {
                    try {
                        val listing = withTimeoutOrNull(PER_SOURCE_MS) {
                            runCatching { walk(source, titles, knownCount) }.getOrNull()
                        }
                        if (listing != null) {
                            com.youssef.sukun.data.net.NetLog.note(
                                "episodes " + source.id + ": " + listing.episodes.size + " rows"
                            )
                            if (!outcome.isCompleted) outcome.complete(listing)
                        } else {
                            source.lastDecline?.let { declines.add(source.id + "|" + it) }
                            com.youssef.sukun.data.net.NetLog.note(
                                "episodes " + source.id + ": nothing for this title"
                            )
                        }
                    } finally {
                        // The last source to speak ends the wait, so a title nobody carries
                        // reports itself now instead of sitting out the ceiling.
                        if (left.decrementAndGet() == 0 && !outcome.isCompleted) {
                            outcome.complete(null)
                        }
                    }
                }
            }
            val answer = withTimeoutOrNull(PER_SOURCE_MS + 5_000L) { outcome.await() }
            // A note that explains rows which came from the base show outranks a source's decline.
            return when {
                answer == null -> null
                answer.approximate -> answer.copy(declined = null)
                else -> answer.copy(declined = declines.firstOrNull())
            }
        } finally {
            job.cancel()
        }
    }

    /**
     * The rows of a show a source has already handed us, through the same ceiling.
     *
     * The watch tab and the film sheet know their show exactly, so they do not search for it
     * again; what they were missing was the chain's ceiling and its honest "nothing". A source
     * that never answers is a null here instead of a screen that waits forever.
     */
    suspend fun rowsFor(source: StreamSource, show: SourceShow): EpisodeListing? {
        val rows = withTimeoutOrNull(PER_SOURCE_MS) {
            runCatching { source.episodes(show) }.getOrNull()
        }.orEmpty()
        if (rows.isEmpty()) {
            com.youssef.sukun.data.net.NetLog.note(
                "episodes " + source.id + ": nothing for " + show.title.take(60)
            )
            return null
        }
        return EpisodeListing(source.id, show, rows.sortedBy { it.number })
    }

    /** One source's answer for a list, or null when it has none for these names. */
    private suspend fun walk(
        source: StreamSource,
        titles: List<String>,
        knownCount: Int?
    ): EpisodeListing? {
        // A browser source finds the show itself; the others are matched from their catalogue.
        var matchedExactly = false
        val show = if (source.browserOnly) {
            // The exact names only: a browser source cannot tell us whether it matched the
            // entry or its base, and a silent substitution is worse than an honest empty page.
            source.showFor(titles) ?: return null
        } else {
            val catalogue = source.catalogue()
            val exact = pick(catalogue, titles)
            if (exact != null) {
                matchedExactly = true
                exact
            } else {
                pick(catalogue, searchNames(titles)) ?: return null
            }
        }
        // One catalogue read per source. The index is the expensive half of an answer - anime4up's
        // is 761 KB - and asking it a second time only to fill in a note spent the source's own
        // time budget, which is how a correct answer was thrown away by the ceiling.
        val approximate = !source.browserOnly && !matchedExactly
        val episodes = source.episodes(show).sortedBy { it.number }
        // The only thing that may leave the screen empty: a source with no rows.
        if (episodes.isEmpty()) return null
        // Rows a source actually returned are always drawn. The count AniList holds is a hint
        // for the shortfall line, never a gate: refusing real rows hid episodes the source had.
        if (!com.youssef.sukun.data.model.ListFit.accepts(knownCount, episodes.size)) {
            com.youssef.sukun.data.net.NetLog.note(
                "episodes " + source.id + ": " + episodes.size + " rows for " + knownCount +
                    " (drawn anyway)"
            )
        }
        return EpisodeListing(source.id, show, episodes, approximate = approximate)
    }

    /**
     * Plays a row through the source that listed it, with that row's own address.
     *
     * This is the path that must be tried first: the row came from a specific source and
     * carries that source's own episode key, so nothing has to be searched for again. A
     * late title search is what made a tap fail on a network where the catalogue call is
     * refused, even though the episode itself was known.
     */
    suspend fun playFrom(listing: EpisodeListing, number: Int): ResolvedStream? {
        val source = Sources.byId(listing.sourceId)
        val episode = listing.episodes.firstOrNull { it.number == number } ?: return null
        val resolved = withTimeoutOrNull(PER_SOURCE_MS) {
            runCatching {
                source.stream(listing.show, episode)?.let {
                    ResolvedStream(it.url, it.hls, it.quality, source.id, listing.show.title)
                }
            }.getOrNull()
        }
        com.youssef.sukun.data.net.NetLog.note(
            if (resolved == null) "play " + source.id + ": row failed"
            else "play " + source.id + ": served the row"
        )
        return resolved
    }

    /**
     * The names a chain is asked with: the row's own title first, then everything we hold.
     *
     * The row came from a source's catalogue, so its title is the one that source already
     * agreed with. When the AniList entry behind the screen is the wrong one - a one-episode
     * special standing in for a 28-episode run, which is the bug class that has hit him three
     * times - the AniList names belong to that wrong entry and no catalogue matches them,
     * while the row's own title still matches. Sources are the ones who have to serve it, so
     * their own name goes first.
     */
    internal fun namesFor(rowTitle: String?, titles: List<String>): List<String> {
        val names = ArrayList<String>(titles.size + 1)
        val row = rowTitle?.trim().orEmpty()
        if (row.isNotEmpty() && agreesWith(row, titles)) {
            names.add(row)
        } else if (row.isNotEmpty()) {
            // The row's title is only a name for this show when it shares a name with it. A
            // row that belongs to another show - which is how every show became Frieren - is
            // not allowed to lead the search, because leading it makes the wrong show play.
            com.youssef.sukun.data.net.NetLog.note(
                "play: the row says \"" + row.take(60) + "\", which is not a name of this show, so it is not used"
            )
        }
        for (title in titles) {
            val clean = title.trim()
            if (clean.isEmpty()) continue
            if (names.any { it.equals(clean, ignoreCase = true) }) continue
            names.add(clean)
        }
        return names
    }

    /**
     * The names to search with: what we hold, plus the base of a decorated title.
     *
     * A special or a film is titled by its suffix - "Vivy -Fluorite Eye's Song- : PILOT
     * MOVIE", "Yuri!!! on Ice the Movie: Ice Adolescence" - and no source carries those
     * entries. The base show usually is carried, so its name is searched too, and the screen
     * says when the rows came from the base rather than from the entry itself.
     */
    internal fun searchNames(titles: List<String>): List<String> {
        val out = ArrayList<String>(titles.size * 2)
        for (title in titles) {
            val clean = title.trim()
            if (clean.isEmpty()) continue
            if (out.none { it.equals(clean, ignoreCase = true) }) out.add(clean)
        }
        for (title in titles) {
            val base = baseOf(title)
            if (base.isNotEmpty() && out.none { it.equals(base, ignoreCase = true) }) out.add(base)
        }
        return out
    }

    /**
     * The show behind a decorated title: before the colon, and without a trailing format word.
     *
     * Both cuts are tried and the longest usable one wins, because a colon is part of some real
     * names ("Vivy: Fluorite Eye's Song") and a decoration on others ("... : PILOT MOVIE").
     */
    internal fun baseOf(title: String): String {
        val formatTail = Regex(
            """\s*(pilot\s+movie|pilot[\s-]*ban|the\s+movie|movie|film|pilot|special|ova|ona|gekijouban|劇場版|パイロット版|映像特典)\s*${'$'}""",
            RegexOption.IGNORE_CASE
        )
        fun strip(text: String): String {
            var current = text.trim()
            var changed = true
            while (changed) {
                val next = formatTail.replace(current, "").trim()
                changed = next != current
                current = next
            }
            return current.replace(Regex("""\s*[\(\[].*?[\)\]]"""), " ")
                .replace(Regex("""\s+"""), " ").trim()
                .trimEnd(':', '-', '–', '—', ' ')
        }
        val candidates = listOf(strip(title), strip(title.substringBefore(':')))
            .filter { it.isNotEmpty() && !it.equals(title.trim(), ignoreCase = true) }
            .filter { candidate ->
                val words = candidate.split(' ').filter { it.isNotEmpty() }
                words.size >= 2 || candidate.length >= 6
            }
        return candidates.maxByOrNull { it.length }.orEmpty()
    }

    /** Whether a row's title shares a name with the show being played. */
    internal fun agreesWith(rowTitle: String, titles: List<String>): Boolean {
        val here = Catalogue.normalised(rowTitle)
        if (here.length < 3) return false
        return titles.any { title ->
            val wanted = Catalogue.normalised(title)
            wanted.length >= 3 && (wanted.contains(here) || here.contains(wanted))
        }
    }

    suspend fun forTitle(title: String, episode: Int): ResolvedStream? =
        forTitle(listOf(title), episode)

    suspend fun forTitle(titles: List<String>, episode: Int): ResolvedStream? =
        forTitle(titles, episode, Sources.streamSources)

    /**
     * The same walk over a chain given from outside, which is how the order and the decline
     * bookkeeping are covered by a test.
     */
    suspend fun forTitle(
        titles: List<String>,
        episode: Int,
        chain: List<StreamSource>
    ): ResolvedStream? = kotlinx.coroutines.coroutineScope {
        // The stream chain, not the list chain: which source produced the row must not decide
        // who is allowed to play it.
        //
        // Asked in parallel, because in series the tap waited for every source to finish
        // before the next one started: his log had a 1.1 MB catalogue read, a seven-page
        // crawl and an 8-second index read one after another, all before a frame appeared.
        // The first source that serves wins and the rest are cancelled on the spot.
        lastChainDecline = null
        val winner = kotlinx.coroutines.CompletableDeferred<ResolvedStream>()
        val workers = chain.map { source ->
            launch(kotlinx.coroutines.Dispatchers.IO) {
                if (!source.canServe()) {
                    com.youssef.sukun.data.net.NetLog.note(
                        "play " + source.id + ": skipped, it cannot serve right now"
                    )
                    return@launch
                }
                val resolved = withTimeoutOrNull(PER_SOURCE_MS) {
                    runCatching { attempt(source, titles, episode) }.getOrNull()
                }
                if (resolved != null) {
                    com.youssef.sukun.data.net.NetLog.note("play " + source.id + ": served it")
                    if (!winner.isCompleted) winner.complete(resolved)
                } else {
                    source.lastDecline?.let { lastChainDecline = source.id + "|" + it }
                    com.youssef.sukun.data.net.NetLog.note("play " + source.id + ": refused or missing")
                }
            }
        }
        val answer = withTimeoutOrNull(PER_SOURCE_MS + 5_000L) { winner.await() }
        workers.forEach { it.cancel() }
        if (answer == null) {
            // One line that names every source that was asked, so a tap's failure reads as the
            // chain's own answer instead of a gap between the lines above.
            com.youssef.sukun.data.net.NetLog.note(
                "play: none of " + chain.joinToString(", ") { it.id } + " has this show or episode," +
                    " asked with: " + titles.joinToString(" | ").take(180)
            )
        }
        answer
    }

    private suspend fun attempt(
        source: StreamSource,
        titles: List<String>,
        episode: Int
    ): ResolvedStream? {
        // Every step that ends the attempt says so. A source that does not know the title
        // makes no request at all, and without this line it left no trace anywhere - which is
        // how a whole source went missing from a Diagnostics paste.
        val show = if (source.browserOnly) {
            source.showFor(titles)
        } else {
            pick(source.catalogue(), titles)
        }
        if (show == null) {
            // The names, not only the verdict: "no show for these titles" cannot be checked
            // without them, and a wrong name and a missing show look identical without it.
            com.youssef.sukun.data.net.NetLog.note(
                "play " + source.id + ": no show for " + titles.joinToString(" | ").take(180)
            )
            return null
        }
        val wanted = source.episodes(show).firstOrNull { it.number == episode }
        if (wanted == null) {
            com.youssef.sukun.data.net.NetLog.note("play " + source.id + ": no episode " + episode)
            return null
        }
        val stream = source.stream(show, wanted)
        if (stream == null) {
            com.youssef.sukun.data.net.NetLog.note("play " + source.id + ": no stream")
            return null
        }
        return ResolvedStream(stream.url, stream.hls, stream.quality, source.id, show.title)
    }

    /**
     * A show's identity: its name with the site's decorations gone, and its season.
     *
     * Two seasons of one show are two different runs, so the season is not a decoration:
     * it is read out of the title and kept, and it is compared.
     */
    internal data class Identity(val base: String, val season: Int)

    /**
     * The best match for any name we hold for a show, and only when the identity is sure.
     *
     * The loose rule this replaces ("starts with", "contains", shortest title wins) is what
     * put one anime's episodes under another: a season-1 screen matched the season-3 entry
     * because "Bleach" is a prefix of "Bleach الموسم 3", and the rows then came from that
     * entry's own list. A candidate now matches only when the base names are the same and
     * the seasons are the same. When nothing is certain this returns null, and the caller
     * shows the count's rows instead: fewer episodes rather than another show's.
     */
    internal fun pick(catalogue: List<SourceShow>, titles: List<String>): SourceShow? {
        val wanted = titles.map { identity(it) }.filter { it.base.isNotEmpty() }
        if (wanted.isEmpty()) return null
        var best: SourceShow? = null
        var bestExtra = Int.MAX_VALUE
        for (candidate in catalogue) {
            val here = identity(candidate.title)
            if (here.base.isEmpty()) continue
            for (want in wanted) {
                if (here.season != want.season) continue
                val extra = extraWords(here.base, want.base)
                if (extra < 0) continue
                if (extra < bestExtra) {
                    best = candidate
                    bestExtra = extra
                }
            }
        }
        return best
    }

    /**
     * How many words the longer of the two names adds, or -1 when they are not the same
     * name.
     *
     * The shorter name has to appear inside the longer one word for word, in order, and
     * every added word has to be Arabic: an Arabic name beside the Latin one is how these
     * sites write a title, while an added Latin word means a different show, a sequel or a
     * part of one.
     */
    private fun extraWords(one: String, other: String): Int {
        val a = one.split(' ').filter { it.isNotEmpty() }
        val b = other.split(' ').filter { it.isNotEmpty() }
        if (a.isEmpty() || b.isEmpty()) return -1
        val longer = if (a.size >= b.size) a else b
        val shorter = if (a.size >= b.size) b else a
        var start = -1
        for (index in 0..(longer.size - shorter.size)) {
            if (longer.subList(index, index + shorter.size) == shorter) {
                start = index
                break
            }
        }
        if (start < 0) return -1
        val added = longer.filterIndexed { index, _ ->
            index < start || index >= start + shorter.size
        }
        if (added.isEmpty()) return 0
        val arabic = added.all { word -> word.all { it in '\u0600'..'\u06FF' } }
        return if (arabic) added.size else -1
    }

    /** The season a title names, or 0 when it names none. An explicit first season is 0. */
    private fun seasonOf(text: String): Int {
        var season = 0
        for (match in Regex("""(?:الموسم|الجزء|part|season)\s*([^\s]+)""").findAll(text)) {
            val token = match.groupValues[1]
            val value = SEASON_WORDS[token] ?: LATIN_ORDINALS[token] ?: token.toIntOrNull() ?: 0
            if (value > season) season = value
        }
        for (match in Regex("""\b(\d+)(?:st|nd|rd|th)\s+season\b""").findAll(text)) {
            val value = match.groupValues[1].toIntOrNull() ?: 0
            if (value > season) season = value
        }
        for ((word, value) in LATIN_ORDINALS) {
            if (value > season && Regex("""\b$word\s+season\b""").containsMatchIn(text)) {
                season = value
            }
        }
        return if (season == 1) 0 else season
    }

    /** A title reduced to what identifies the show: its name words and its season. */
    internal fun identity(raw: String): Identity {
        var text = raw.lowercase()
            .replace("انمي", " ").replace("أنمي", " ")
            .replace("جميع حلقات", " ")
            .replace(Regex("""الحلقة\s*\d+"""), " ")
            .replace(Regex("""حلقة\s*\d+"""), " ")
            .replace("والاخيرة", " ").replace("والأخيرة", " ")
            .replace("الاخيرة", " ").replace("الأخيرة", " ")
            .replace("مترجمة", " ").replace("مترجم", " ")
            .replace("مدبلجة", " ").replace("مدبلج", " ")
            .replace("اون لاين", " ").replace("أون لاين", " ").replace("اونلاين", " ")
        val season = seasonOf(text)
        text = text
            .replace(Regex("""(?:الموسم|الجزء|part|season)\s*[^\s]+"""), " ")
            .replace(Regex("""\b\d+(?:st|nd|rd|th)\s+season\b"""), " ")
            .replace(Regex("""\b(first|second|third|fourth|fifth|sixth)\s+season\b"""), " ")
        var base = normalise(text)
        // AniList marks a sequel with a bare trailing number ("Boku no Hero Academia 2")
        // where the sources write "الموسم 2". A trailing 2 to 9 is that marker and is read
        // as the season; 0 and 1 are left alone because they are part of real names
        // ("Gundam 00") and because a first season is the same run as no marker.
        var withNumber = season
        if (withNumber == 0) {
            val tail = base.substringAfterLast(' ', "")
            val number = tail.toIntOrNull()
            if (number != null && number in 2..9) {
                withNumber = number
                base = base.removeSuffix(" $tail").trim()
            } else {
                // AniList writes the sequel as "Mushoku Tensei II" where the sources write a
                // season word. Left alone, "ii" was a base word and the two could never match.
                val roman = ROMAN_TAIL[tail]
                if (roman != null) {
                    withNumber = roman
                    base = base.removeSuffix(" $tail").trim()
                }
            }
        }
        return Identity(base, withNumber)
    }

    private val SEASON_WORDS = mapOf(
        "الاول" to 1, "الأول" to 1, "الحادي" to 1,
        "الثاني" to 2, "الثانيه" to 2, "الثانية" to 2,
        "الثالث" to 3, "الثالثه" to 3, "الثالثة" to 3,
        "الرابع" to 4, "الرابعه" to 4, "الرابعة" to 4,
        "الخامس" to 5, "الخامسه" to 5, "الخامسة" to 5,
        "السادس" to 6, "السابع" to 7, "الثامن" to 8, "التاسع" to 9, "العاشر" to 10
    )

    /**
     * A trailing roman numeral, read as a season marker.
     *
     * "v" and "x" are left out on purpose: they are single letters that are also real words in
     * a title, and a wrong season is worse than a missed one.
     */
    private val ROMAN_TAIL = mapOf(
        "ii" to 2, "iii" to 3, "iv" to 4, "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9
    )

    private val LATIN_ORDINALS = mapOf(
        "first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5, "sixth" to 6
    )

    private fun normalise(value: String): String =
        value.lowercase()
            .replace("انمي", " ")
            .replace("أنمي", " ")
            .replace(Regex("""الحلقة\s*\d+"""), "")
            // CJK is a name, not punctuation. Erasing it turned "牧神记5" into "5", which the
            // trailing-number rule then read as a season marker for a show called nothing.
            .replace(Regex("""[^a-z0-9\u0600-\u06FF\u3040-\u30FF\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF\uAC00-\uD7AF]+"""), " ")
            // The same two letters Catalogue.normalised already unifies. Identity did not, so
            // the two rules disagreed on Arabic spelling and a source that writes "مدرسه" could
            // never match a title written "مدرسة". One Arabic form, in both rules, or the five
            // rules keep drifting apart.
            .replace('\u0649', '\u064a').replace('\u0629', '\u0647')
            .trim()
}

/**
 * The merged catalogue of a section. Two sources carrying the same show collapse into one
 * row so nothing is listed twice; the resolver still decides which source serves an
 * episode. A year that disagrees, or is missing on one side, keeps the entries apart:
 * a doubtful match is its own row rather than a wrong merge.
 *
 * Identity is the normalised title plus its season. The normalisation exists because the
 * same show is decorated differently on each site ("Hoppers الحلقة 3 مترجمة" and
 * "انمي Hoppers FHD" are one show), and it is deliberately exact: no fuzzy matching, so
 * two different shows with similar names stay apart.
 */
object Catalogue {

    private val DIACRITICS = Regex("[\u064B-\u0652\u0670\u0640]")
    private val EPISODE_TAIL = Regex("""(الحلقة|الحلقه|حلقة|حلقه)\s*\d+""")
    private val QUALITY = listOf(
        "مترجمة", "مترجم", "مدبلجة", "مدبلج", "اون لاين", "اونلاين",
        "fhd", "hd", "sd", "web-dl", "webdl", "bluray", "blu-ray", "1080p", "720p",
        "480p", "360p", "2160p"
    )
    private val ARABIC_DIGITS = mapOf(
        '\u0660' to '0', '\u0661' to '1', '\u0662' to '2', '\u0663' to '3', '\u0664' to '4',
        '\u0665' to '5', '\u0666' to '6', '\u0667' to '7', '\u0668' to '8', '\u0669' to '9'
    )
    private val ORDINALS = mapOf(
        "الاول" to "1", "الحادي" to "1",
        "الثاني" to "2", "الثانيه" to "2",
        "الثالث" to "3", "الثالثه" to "3",
        "الرابع" to "4", "الرابعه" to "4",
        "الخامس" to "5", "الخامسه" to "5",
        "السادس" to "6", "السادسه" to "6",
        "السابع" to "7", "الثامن" to "8", "التاسع" to "9", "العاشر" to "10"
    )
    private val SEASON = Regex("""الموسم\s*([^\s]+)""")

    fun merge(entries: List<Pair<StreamSource, SourceShow>>): List<Pair<StreamSource, SourceShow>> {
        // The films catalogue is 17k entries and this runs on the screen's path, so it is
        // one pass with one key per entry. A nested scan here froze the grid for minutes.
        val yearsByIdentity = HashMap<String, MutableList<Int>>(entries.size * 2)
        val kept = ArrayList<Pair<StreamSource, SourceShow>>(entries.size)
        for (entry in entries) {
            val show = entry.second
            val seen = yearsByIdentity.getOrPut(identity(show.title)) { ArrayList(1) }
            if (seen.any { same(it, show.year) }) continue
            seen.add(show.year)
            kept.add(entry)
        }
        return kept
    }

    private fun same(storedYear: Int, year: Int): Boolean =
        !(year > 0 && storedYear > 0 && year != storedYear)

    /** Normalised title and season: the whole identity of a show. */
    fun identity(title: String): String = normalised(title) + "|" + season(title)

    private fun plain(title: String): String = title.lowercase()
        .map { ARABIC_DIGITS[it] ?: it }
        .joinToString("")
        .let { DIACRITICS.replace(it, "") }
        .replace('\u0623', '\u0627').replace('\u0625', '\u0627').replace('\u0622', '\u0627')

    /** Lowercase, no diacritics, no decorations, one Arabic form, single spaces. */
    fun normalised(title: String): String {
        var text = plain(title)
        text = EPISODE_TAIL.replace(text, " ")
        QUALITY.forEach { text = text.replace(it, " ") }
        text = text.replace("\u0627\u0646\u0645\u064a", " ")
        text = text.replace('\u0649', '\u064a').replace('\u0629', '\u0647')
        text = SEASON.replace(text, " ")
        text = text.replace(
            Regex("""[^a-z0-9\u0600-\u06FF\u3040-\u30FF\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF\uAC00-\uD7AF]+"""),
            " "
        )
        return text.replace(Regex("""\s+"""), " ").trim()
    }

    /** The season number a title names, or "1" when it names none. */
    fun season(title: String): String {
        val raw = SEASON.find(plain(title))?.groupValues?.get(1)?.trim() ?: return "1"
        val digits = raw.filter { it.isDigit() }
        if (digits.isNotEmpty()) return digits
        val word = raw.replace(Regex("""[^\u0600-\u06FF]+"""), "")
            .replace('\u0629', '\u0647')
        return ORDINALS[word] ?: raw
    }
}
