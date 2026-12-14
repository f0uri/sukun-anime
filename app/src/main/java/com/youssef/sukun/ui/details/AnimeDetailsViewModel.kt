package com.youssef.sukun.ui.details

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.data.repository.AnimeRepository
import com.youssef.sukun.data.translate.SynopsisTranslator
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Translation UI state for the synopsis (ML Kit on-device). */
sealed class TranslationState {
    object Idle : TranslationState()
    object DownloadingModel : TranslationState()
    object Translating : TranslationState()
    object Done : TranslationState()
    /** Generic failure; the screen shows R.string.translation_failed. */
    object Error : TranslationState()
}

/** The resolver is an addition to a list, so it never gets more than this to answer. */
private const val RESOLVER_MS = 8_000L

class AnimeDetailsViewModel(
    private val repository: AnimeRepository,
    private val animeId: Int,
    context: Context
) : ViewModel() {

    private val appContext = context.applicationContext

    private val _anime = MutableStateFlow<AnimeEntity?>(null)
    val anime: StateFlow<AnimeEntity?> = _anime

    private val _isFollowed = MutableStateFlow(false)
    val isFollowed: StateFlow<Boolean> = _isFollowed

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    /**
     * ML Kit translator — created ONLY on the first translate tap, never on
     * details open. Creating the ML Kit client in init/constructor could
     * throw on some devices and crash the sheet before anything renders.
     */
    private val translatorLazy = lazy { SynopsisTranslator(appContext) }

    private val _translation = MutableStateFlow<String?>(null)
    val translation: StateFlow<String?> = _translation

    private val _translationState = MutableStateFlow<TranslationState>(TranslationState.Idle)
    val translationState: StateFlow<TranslationState> = _translationState

    /** The seasons and parts of the show on screen, as chips. Empty when it has no others. */
    private val _seasons =
        MutableStateFlow<List<com.youssef.sukun.data.model.SeasonRow.Chip>>(emptyList())
    val seasons: StateFlow<List<com.youssef.sukun.data.model.SeasonRow.Chip>> = _seasons

    /** Set when a chip is tapped: the screen opens that entry in the same place. */
    private val _switchTo = MutableStateFlow<Int?>(null)
    val switchTo: StateFlow<Int?> = _switchTo

    private val _richDetails = MutableStateFlow<com.youssef.sukun.data.api.MediaRichDetails?>(null)
    val richDetails: StateFlow<com.youssef.sukun.data.api.MediaRichDetails?> = _richDetails

    // The episode rows, and the one stream the screen should hand to the player.
    private val _episodes = MutableStateFlow<List<com.youssef.sukun.data.source.SourceEpisode>>(emptyList())
    val episodes: StateFlow<List<com.youssef.sukun.data.source.SourceEpisode>> = _episodes
    private val _episodesLoading = MutableStateFlow(true)
    val episodesLoading: StateFlow<Boolean> = _episodesLoading
    /** One line above the list when a source was asked for it and did not answer. */
    private val _episodeNote = MutableStateFlow<String?>(null)
    val episodeNote: StateFlow<String?> = _episodeNote

    private val _episodeMessage = MutableStateFlow<String?>(null)
    val episodeMessage: StateFlow<String?> = _episodeMessage
    private val _playingEpisode = MutableStateFlow<Int?>(null)
    val playingEpisode: StateFlow<Int?> = _playingEpisode
    private val _downloadingEpisode = MutableStateFlow<Int?>(null)
    val downloadingEpisode: StateFlow<Int?> = _downloadingEpisode
    private val _playLocal = MutableStateFlow<Pair<java.io.File, String>?>(null)
    val playLocal: StateFlow<Pair<java.io.File, String>?> = _playLocal
    /** Set when every API source refused: the screen opens the browser path with this title. */
    private val _browserFallback = MutableStateFlow<String?>(null)
    val browserFallback: StateFlow<String?> = _browserFallback
    private val _play = MutableStateFlow<com.youssef.sukun.data.source.ResolvedStream?>(null)
    val play: StateFlow<com.youssef.sukun.data.source.ResolvedStream?> = _play
    /**
     * The chips for this show: the seasons and parts AniList itself relates to it, and
     * nothing else. A row of one is not a row, so a show with no related run shows none.
     */
    private fun seasonsOf(
        details: com.youssef.sukun.data.api.MediaRichDetails
    ): List<com.youssef.sukun.data.model.SeasonRow.Chip> {
        val now = _anime.value ?: return emptyList()
        val current = com.youssef.sukun.data.model.SeasonRow.Entry(
            id = now.id,
            title = now.titleEnglish?.takeIf { it.isNotBlank() } ?: now.titleRomaji,
            format = now.format,
            seasonYear = now.seasonYear,
            relationType = null
        )
        val related = details.relations.map {
            com.youssef.sukun.data.model.SeasonRow.Entry(
                id = it.id,
                title = it.title,
                format = it.format,
                seasonYear = it.seasonYear,
                relationType = it.relationType
            )
        }
        val chips = com.youssef.sukun.data.model.SeasonRow.of(current, related)
        return if (chips.size <= 1) emptyList() else chips
    }

    /** A chip was tapped: the screen opens that entry, which loads its own details and list. */
    fun selectSeason(id: Int) {
        if (id != animeId) _switchTo.value = id
    }

    fun clearSwitch() {
        _switchTo.value = null
    }

    /**
     * What the line says. The site's name, what happened to it, and where the list he is
     * looking at actually came from: a list that is shorter because a source was refused is
     * not a shorter show.
     */
    private fun noteFor(asked: String, why: String, from: String): String {
        val site = com.youssef.sukun.data.source.Sources.byId(asked).label
        val what = when (why) {
            "challenged" -> "تحقق الحماية منع قراءة القائمة"
            "timeout" -> "لم تُجب في الوقت المتاح"
            "empty" -> "لم تُعِد قائمة"
            else -> "تعذر قراءتها"
        }
        return site + ": " + what + "، وهذه القائمة من " + from
    }

    private var episodesLoaded = false
    /**
     * Every name we hold for this show. The Arabic sources list Arabic titles, AniList
     * gives English and romaji and native, and a match on any one of them is a match.
     */
    private fun titlesFor(fallback: String): List<String> {
        val anime = _anime.value
        val names = listOfNotNull(
            anime?.titleEnglish,
            anime?.titleRomaji,
            anime?.titleNative,
            fallback
        ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return names.ifEmpty { listOf(fallback) }
    }

    /** The key a resolver row carries: the resolver is asked by episode number, not by url. */
    private val RESOLVER_KEY = "resolver"

    /** The source that listed these rows, with the show it matched. */
    private var listing: com.youssef.sukun.data.source.Streams.EpisodeListing? = null

    init {
        // Instant content: if the UI already showed this anime (home,
        // schedule, browse, similar…), start from that copy synchronously.
        // The DB flow and the network refresh then update it in place.
        _anime.value = repository.cachedAnime(animeId)
        viewModelScope.launch {
            repository.getAnimeById(animeId).collect { cached ->
                if (cached != null) _anime.value = cached
            }
        }
        viewModelScope.launch {
            repository.getWatchStatus(animeId).collect { _isFollowed.value = it != null }
        }
        // Cached translation only reads SharedPreferences (no ML Kit), and
        // even that read is guarded — a bad prefs read must never kill open.
        try {
            _translation.value = SynopsisTranslator.cachedTranslation(appContext, animeId)
        } catch (e: Exception) {
            _translation.value = null
        }
        if (_translation.value != null) _translationState.value = TranslationState.Done
        refresh()
    }

    /**
     * The rows exist the moment the screen does: the count AniList gave us is the list, so
     * nothing here waits on a source answering. The chain then lends its titles if it has
     * them, and every source it asked is recorded in Diagnostics.
     */
    fun loadEpisodes(title: String, episodeCount: Int) {
        if (episodesLoaded || title.isBlank()) return
        episodesLoaded = true
        val titles = titlesFor(title)
        // A list that was resolved once is shown straight away: resolving means loading a
        // page in the browser, and the same show is opened again and again. The hourly
        // refresh is what tops it up.
        val kept = com.youssef.sukun.data.source.EpisodeListCache.get(appContext, animeId.toString())
        if (kept != null && kept.rows.isNotEmpty()) {
            listing = com.youssef.sukun.data.source.Streams.EpisodeListing(
                sourceId = kept.sourceId,
                show = com.youssef.sukun.data.source.SourceShow(
                    id = kept.showId,
                    title = kept.showTitle,
                    cover = "",
                    episodes = kept.rows.size,
                    year = 0
                ),
                episodes = kept.rows
            )
            _episodes.value = kept.rows
            _episodesLoading.value = false
            // Shown at once, and still refreshed below: a list held on disk is a starting
            // point, not the answer, or an incomplete capture would be the truth forever.
        } else {
            // Nothing is drawn until a source backs a row: the count alone is not a list.
            _episodes.value = emptyList()
            _episodesLoading.value = true
        }
        _episodeMessage.value = null
        viewModelScope.launch {
            // The resolver runs BESIDE the walk, never in front of it.
            //
            // It used to be awaited here with the client's 45 s timeout before episodeList was
            // even called, and when it answered it skipped the device walk entirely. That made a
            // slow resolver every list's problem and made its answer the list. Now it gets its
            // own 8 s cap, it starts at the same moment as the walk, and whatever has rows is
            // drawn: the walk first, the resolver only to improve on it.
            val resolverAnswer = async {
                if (!com.youssef.sukun.data.net.ResolverClient.usable) {
                    emptyList<Pair<Int, String>>()
                } else {
                    kotlinx.coroutines.withTimeoutOrNull(RESOLVER_MS) {
                        com.youssef.sukun.data.net.ResolverClient.episodes(
                            animeId,
                            titles,
                            if (episodeCount > 0) episodeCount else 24
                        )?.first.orEmpty()
                    }.orEmpty()
                }
            }
            val found = com.youssef.sukun.data.source.Streams.episodeList(titles, episodeCount)
            listing = found
            if (found?.approximate == true) {
                // The entry he opened is not carried anywhere; these rows are the base show's.
                // Said plainly, because watching the series while believing it is the special
                // is exactly the substitution he must never be given silently.
                _episodeNote.value = "هذا العنوان نفسه غير متوفر في المصادر، وهذه حلقات السلسلة الأساسية"
            }
            if (found?.mismatch == true) {
                // The rows are drawn; the disagreement is said in one line. The count is a
                // hint, never a gate that can empty the screen.
                _episodeNote.value =
                    "المصدر يعطي " + found.episodes.size + " حلقة، والسجل " + episodeCount
            }
            _episodeNote.value = found?.declined?.let { decline ->
                val asked = decline.substringBefore('|')
                val why = decline.substringAfter('|')
                val from = com.youssef.sukun.data.source.Sources.byId(found.sourceId).label
                noteFor(asked, why, from)
            }
            var rows = com.youssef.sukun.data.source.EpisodeRows.build(
                episodeCount,
                found?.episodes.orEmpty()
            )
            _episodes.value = rows
            _episodesLoading.value = false
            // The resolver's list replaces the walk's only when it has more rows, and only once
            // the walk's rows are already on screen, so it can add but never delay.
            val fromResolver = resolverAnswer.await()
            if (fromResolver.size > rows.size) {
                val episodes = fromResolver.map { (number, label) ->
                    com.youssef.sukun.data.source.SourceEpisode(
                        number = number,
                        title = label,
                        key = RESOLVER_KEY
                    )
                }
                listing = com.youssef.sukun.data.source.Streams.EpisodeListing(
                    sourceId = com.youssef.sukun.data.net.ResolverClient.SOURCE_ID,
                    show = com.youssef.sukun.data.source.SourceShow(
                        id = animeId.toString(),
                        title = title,
                        cover = "",
                        episodes = episodes.size,
                        year = 0
                    ),
                    episodes = episodes
                )
                rows = episodes
                _episodes.value = rows
            }
            // How many the entry has that no source gave us, said in one line instead of
            // drawn as rows that cannot play.
            val missing = com.youssef.sukun.data.source.EpisodeRows.shortfall(episodeCount, rows)
            _episodeMessage.value = when {
                rows.isEmpty() -> "لا توجد حلقات من مصدر لهذا العنوان"
                missing > 0 -> "المصدر يوفّر " + rows.size + " من " + episodeCount + " حلقة"
                else -> null
            }
            if (found != null && rows.isNotEmpty() && !found.approximate) {
                com.youssef.sukun.data.source.EpisodeListCache.put(
                    appContext,
                    com.youssef.sukun.data.source.EpisodeListCache.Entry(
                        showKey = animeId.toString(),
                        sourceId = found.sourceId,
                        showId = found.show.id,
                        showTitle = found.show.title,
                        titles = titles,
                        rows = rows,
                        at = System.currentTimeMillis()
                    )
                )
            }
            if (rows.isEmpty()) _episodeMessage.value = "لا توجد حلقات متاحة"
        }
    }

    /**
     * Plays exactly the row that was tapped. The number is never adjusted: if that episode
     * does not resolve anywhere in the chain the screen says so in one line, because a
     * different episode is worse than an error.
     */
    fun playEpisode(title: String, number: Int) {
        // A tap that is dropped here used to leave no trace at all, which reads in a paste as a
        // tap that never happened. It is one line, and it says which episode was still busy.
        _playingEpisode.value?.let { busy ->
            com.youssef.sukun.data.net.NetLog.note(
                "tap ep=" + number + " ignored: episode " + busy + " is still resolving"
            )
            return
        }
        // A file already on the device plays from the device. The network is not asked.
        com.youssef.sukun.data.download.DownloadStore.localFileFor(title, number)?.let { local ->
            com.youssef.sukun.ui.watch.Playback.rememberEpisode(title, number)
            _playLocal.value = local to title
            return
        }
        _playingEpisode.value = number
        _episodeMessage.value = null
        viewModelScope.launch {
            // A tap that never reaches its end must not leave every row dead. The sheet
            // disables the whole list while this number is set, so the one thing that has to
            // happen on every exit - an exception, a cancellation, a screen that closed under
            // the chain - is this line.
            try {
                // The row's own source and its own episode key first: that is the address the
                // row came from, and it does not depend on a catalogue search succeeding now.
                val known = listing
                val fromResolver = if (
                    known != null &&
                    known.sourceId == com.youssef.sukun.data.net.ResolverClient.SOURCE_ID &&
                    com.youssef.sukun.data.net.ResolverClient.usable
                ) {
                    com.youssef.sukun.data.net.ResolverClient.stream(
                        animeId,
                        number,
                        titlesFor(title),
                        known.episodes.size.coerceAtLeast(1)
                    )?.let { (url, quality, hls) ->
                        com.youssef.sukun.data.source.ResolvedStream(
                            url = url,
                            hls = hls,
                            quality = quality,
                            sourceId = com.youssef.sukun.data.net.ResolverClient.SOURCE_ID,
                            title = title
                        )
                    }
                } else null
                // The row's own source is asked only when that source is allowed to play. A
                // witanime row is a list row: its page mounts no player, so asking it is what put
                // every tap on «الصفحة لا تعرض مشغّلًا لهذه الحلقة».
                val canPlay = known?.sourceId?.let { id ->
                    com.youssef.sukun.data.source.Sources.streamSources.any { it.id == id }
                } == true
                val fromRow =
                    if (known != null && canPlay &&
                        known.sourceId != com.youssef.sukun.data.net.ResolverClient.SOURCE_ID
                    ) {
                        com.youssef.sukun.data.source.Streams.playFrom(known, number)
                    } else null
                // The row's own title leads: it is the name the source that listed this row
                // already agreed with, and it survives a wrong AniList entry behind the screen.
                val names = com.youssef.sukun.data.source.Streams
                    .namesFor(known?.show?.title, titlesFor(title))
                val resolved = fromResolver
                    ?: fromRow
                    ?: com.youssef.sukun.data.source.Streams.forTitle(names, number)
                // One Diagnostics line per tap: which source listed the row, which episode key it
                // carries, which step answered or died. It is the only way a phone can tell us.
                val step = when {
                    fromResolver != null -> "resolver"
                    fromRow != null -> "row:" + known?.sourceId
                    resolved != null -> "search"
                    else -> "none"
                }
                com.youssef.sukun.data.net.NetLog.note(
                    "tap ep=" + number +
                        " row=" + (known?.sourceId ?: "none") +
                        " key=" + (known?.episodes?.firstOrNull { it.number == number }?.key?.take(48) ?: "-") +
                        " step=" + step +
                        " declined=" + (com.youssef.sukun.data.source.Streams.lastChainDecline ?: "-") +
                        " -> " + (resolved?.url?.take(60) ?: "failed")
                )
                if (resolved == null) {
                    // Nothing in the chain has this episode. The answer is one line of our own
                    // text, and it says which thing went wrong: a challenge, a page with no
                    // player, or an episode no source ever listed are three different problems.
                    //
                    // The row's own source is only quoted when it was actually asked. A list-only
                    // source never was, so its state would name the wrong step: what failed is the
                    // stream chain, and the chain keeps its own last word for exactly this line.
                    val declined = if (known != null && canPlay) {
                        com.youssef.sukun.data.source.Sources.byId(known.sourceId).lastDecline
                    } else {
                        com.youssef.sukun.data.source.Streams.lastChainDecline?.substringAfter('|')
                    }
                    _episodeMessage.value = com.youssef.sukun.data.source.TapFailure.describe(
                        decline = declined,
                        hadRow = known?.episodes?.any { it.number == number } == true
                    )
                } else {
                    com.youssef.sukun.ui.watch.Playback.rememberEpisode(title, number)
                    _play.value = resolved
                }
            } finally {
                _playingEpisode.value = null
            }
        }
    }

    /** The same chain that plays resolves the file, so anything that plays can be saved. */
    fun downloadEpisode(title: String, number: Int, episodeTitle: String) {
        if (_downloadingEpisode.value != null) return
        val key = com.youssef.sukun.data.download.DownloadRecord.keyFor(title, number)
        if (com.youssef.sukun.data.download.DownloadStore.records.value.any { it.key == key }) return
        _downloadingEpisode.value = number
        _episodeMessage.value = null
        viewModelScope.launch {
            val resolved = com.youssef.sukun.data.source.Streams.forTitle(titlesFor(title), number)
            _downloadingEpisode.value = null
            if (resolved == null) {
                _episodeMessage.value = "تعذر تنزيل الحلقة"
                return@launch
            }
            com.youssef.sukun.data.download.Downloader.enqueue(
                appContext,
                com.youssef.sukun.data.download.DownloadRecord(
                    key = key,
                    showTitle = title,
                    episodeNumber = number,
                    episodeTitle = episodeTitle,
                    poster = _anime.value?.coverImageUrl.orEmpty(),
                    url = resolved.url,
                    fileName = com.youssef.sukun.data.download.DownloadRecord
                        .fileNameFor(title, number),
                    bytesTotal = 0L,
                    bytesDone = 0L,
                    state = com.youssef.sukun.data.download.DownloadState.QUEUED,
                    error = "",
                    rangeSupported = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun clearPlayLocal() {
        _playLocal.value = null
    }

    fun clearBrowserFallback() {
        _browserFallback.value = null
    }

    fun clearPlay() {
        _play.value = null
    }

    fun toggleFollow() {
        val anime = _anime.value ?: return
        viewModelScope.launch {
            try {
                repository.toggleFollow(anime)
            } catch (e: Exception) {
                // Follow state is best-effort; a DB failure must not crash.
            }
        }
    }

    /** Translates the English synopsis to Arabic on-device (ML Kit). */
    fun translateSynopsis() {
        val synopsis = _anime.value?.description
            ?.replace(Regex("<[^>]*>"), "")?.trim().orEmpty()
        if (synopsis.isEmpty()) return
        if (_translationState.value is TranslationState.DownloadingModel ||
            _translationState.value is TranslationState.Translating
        ) return
        viewModelScope.launch {
            _translationState.value = TranslationState.Translating
            // The lazy translator is created here (first translate tap).
            // Its creation can throw too, so it is covered by the same guard.
            val result = try {
                translatorLazy.value.translate(animeId, synopsis) {
                    _translationState.value = TranslationState.DownloadingModel
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess {
                _translation.value = it
                _translationState.value = TranslationState.Done
            }.onFailure {
                _translationState.value = TranslationState.Error
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                var result = repository.fetchAnimeById(animeId)
                // One delayed retry: a rate-limit or a weak-signal moment
                // must not turn into a full error screen.
                if (result.isFailure && _anime.value == null) {
                    kotlinx.coroutines.delay(3000)
                    result = repository.fetchAnimeById(animeId)
                }
                if (result.isSuccess) {
                    _error.value = null
                } else if (_anime.value == null) {
                    _error.value = "تعذر الاتصال بالخادم"
                }
            } catch (e: Exception) {
                if (_anime.value == null) {
                    _error.value = "تعذر الاتصال بالخادم"
                }
            } finally {
                _isLoading.value = false
            }
        }
        viewModelScope.launch {
            try {
                repository.getMediaDetails(animeId)
                    .onSuccess {
                        _richDetails.value = it
                        _seasons.value = seasonsOf(it)
                    }
            } catch (e: Exception) {
                // Rich details (trailer / characters / similar) are optional;
                // the sheet works without them.
            }
        }
    }

    override fun onCleared() {
        // Only close the translator if it was ever created (lazy).
        if (translatorLazy.isInitialized()) {
            try {
                translatorLazy.value.close()
            } catch (e: Exception) {
            }
        }
        super.onCleared()
    }
}
