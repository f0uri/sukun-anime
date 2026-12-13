package com.youssef.sukun.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.data.repository.AnimeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Advanced filter state (Home). season: WINTER/SPRING/SUMMER/FALL or null. */
data class AnimeFilter(
    val genres: Set<String> = emptySet(),
    val season: String? = null,
    val seasonYear: Int? = null,
    val studio: String = ""
)

/** Home grid categories (chips above the endless grid). */
enum class HomeCategory { ALL, AIRING, TOP }

class HomeViewModel(private val repository: AnimeRepository) : ViewModel() {

    private val _category = MutableStateFlow(HomeCategory.ALL)
    val category: StateFlow<HomeCategory> = _category

    private val _gridItems = MutableStateFlow<List<AnimeEntity>>(emptyList())
    val gridItems: StateFlow<List<AnimeEntity>> = _gridItems

    private val _searchResults = MutableStateFlow<List<AnimeEntity>>(emptyList())
    val searchResults: StateFlow<List<AnimeEntity>> = _searchResults

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _followedIds = MutableStateFlow<Set<Int>>(emptySet())
    val followedIds: StateFlow<Set<Int>> = _followedIds

    private val _filter = MutableStateFlow<AnimeFilter?>(null)
    val filter: StateFlow<AnimeFilter?> = _filter

    private val _filterResults = MutableStateFlow<List<AnimeEntity>>(emptyList())
    val filterResults: StateFlow<List<AnimeEntity>> = _filterResults

    private val _isFiltering = MutableStateFlow(false)
    val isFiltering: StateFlow<Boolean> = _isFiltering

    private var searchJob: Job? = null
    private var gridJob: Job? = null

    // Endless grid: current page + in-flight/end guards.
    private var gridPage = 1
    private var loadingMoreGrid = false
    private var gridHasNext = true

    /** The newest episodes and the newest films, which lead the screen. */
    private val _latestEpisodes =
        MutableStateFlow<List<com.youssef.sukun.data.source.Anime4upSource.LatestEpisode>>(emptyList())
    val latestEpisodes: StateFlow<List<com.youssef.sukun.data.source.Anime4upSource.LatestEpisode>> =
        _latestEpisodes

    /** A stream resolved from a latest row, for the screen to hand to the player. */
    private val _latestPlay = MutableStateFlow<com.youssef.sukun.data.source.ResolvedStream?>(null)
    val latestPlay: StateFlow<com.youssef.sukun.data.source.ResolvedStream?> = _latestPlay

    init {
        loadLatest()
        loadHome()
        viewModelScope.launch {
            repository.getAllWatchStatuses().collect { statuses ->
                _followedIds.value = statuses.map { it.animeId }.toSet()
            }
        }
    }

    fun loadHome() = loadCategory(_category.value)

    fun selectCategory(category: HomeCategory) {
        if (category == _category.value && _gridItems.value.isNotEmpty()) return
        _category.value = category
        loadCategory(category)
    }

    private fun loadCategory(category: HomeCategory) {
        gridJob?.cancel()
        gridPage = 1
        gridHasNext = true
        loadingMoreGrid = false
        _gridItems.value = emptyList()
        _isLoading.value = true
        _error.value = null
        gridJob = viewModelScope.launch {
            val result = fetchGridPage(category, 1)
            if (_category.value != category) return@launch
            result.onSuccess { (items, hasNext) ->
                // What the ALL chip was actually handed, so a card that reads «حلقة واحدة»
                // can be traced to the value it came from instead of to a guess.
                if (category == HomeCategory.ALL) {
                    items.take(3).forEach { item ->
                        com.youssef.sukun.data.net.NetLog.note(
                            "grid: " + item.titleRomaji + " eps=" + item.episodes
                        )
                    }
                }
                // The catalogue leads with a run of episodes, not with a one-episode pilot.
                _gridItems.value = SearchRank.rank(items)
                gridHasNext = hasNext
            }.onFailure {
                _error.value = "تعذر الاتصال بالخادم"
            }
            _isLoading.value = false
        }
    }

    /** Appends the next grid page (unlimited scrolling). */
    fun loadMoreGrid() {
        if (loadingMoreGrid || _isLoading.value || !gridHasNext) return
        loadingMoreGrid = true
        val category = _category.value
        val nextPage = gridPage + 1
        viewModelScope.launch {
            try {
                val result = fetchGridPage(category, nextPage)
                if (_category.value != category) return@launch
                result.onSuccess { (items, hasNext) ->
                    if (items.isNotEmpty()) {
                        gridPage = nextPage
                        _gridItems.value =
                            (_gridItems.value + SearchRank.rank(items)).distinctBy { it.id }
                    }
                    gridHasNext = hasNext && items.isNotEmpty()
                }
            } catch (e: Exception) {
                // Keep what is already shown; next scroll retries.
            } finally {
                loadingMoreGrid = false
            }
        }
    }

    private suspend fun fetchGridPage(
        category: HomeCategory,
        page: Int
    ): Result<Pair<List<AnimeEntity>, Boolean>> = when (category) {
        HomeCategory.ALL -> repository.getBrowsePage(page, null, null)
            .map { it.items to it.hasNextPage }
        HomeCategory.AIRING -> repository.getHomeAiringTrending(page)
            .map { it to it.isNotEmpty() }
        HomeCategory.TOP -> repository.getHomeTopScored(page)
            .map { it to it.isNotEmpty() }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }
        _isSearching.value = true
        searchJob = viewModelScope.launch {
            delay(450)
            val trimmed = query.trim()
            val result = repository.searchNetwork(trimmed)
            if (_searchQuery.value.trim() != trimmed) return@launch
            // The main run leads: a series before a pilot, an OVA or a film.
            result.onSuccess { _searchResults.value = SearchRank.rank(it) }
                .onFailure { _error.value = "تعذر الاتصال بالخادم" }
            _isSearching.value = false
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _searchQuery.value = ""
        _searchResults.value = emptyList()
        _isSearching.value = false
    }

    fun toggleFollow(anime: AnimeEntity) {
        viewModelScope.launch {
            repository.toggleFollow(anime)
        }
    }

    fun applyFilter(filter: AnimeFilter) {
        viewModelScope.launch {
            _isFiltering.value = true
            _error.value = null
            _filter.value = filter
            val result = repository.filterAnime(
                genres = filter.genres.toList(),
                season = filter.season,
                seasonYear = filter.seasonYear,
                studio = filter.studio.ifBlank { null }
            )
            result.onSuccess { _filterResults.value = it }
                .onFailure { _error.value = "تعذر الاتصال بالخادم" }
            _isFiltering.value = false
        }
    }

    fun clearFilter() {
        _filter.value = null
        _filterResults.value = emptyList()
    }

    /** Picks a random popular anime and opens its details. */
    fun surpriseMe(onAnimeClick: (Int) -> Unit) {
        viewModelScope.launch {
            repository.getSurpriseAnime()
                .onSuccess { anime -> anime?.let { onAnimeClick(it.id) } }
                .onFailure { _error.value = "تعذر الاتصال بالخادم" }
        }
    }

    fun refresh() {
        loadLatest()
        loadHome()
    }

    /**
     * The newest episodes and films, newest first, because that is what the screen leads
     * with. The anime side is the site's own feed of newest episode posts; the film side is
     * the site's own listing order, which is newest first.
     */
    fun loadLatest() {
        viewModelScope.launch {
            _latestEpisodes.value = runCatching {
                com.youssef.sukun.data.source.Anime4upSource.latest(12)
            }.getOrDefault(emptyList())
        }
    }

    /** Plays a latest episode through the source that published it, with its own address. */
    fun playLatestEpisode(entry: com.youssef.sukun.data.source.Anime4upSource.LatestEpisode) {
        viewModelScope.launch {
            val show = com.youssef.sukun.data.source.SourceShow(
                id = entry.postId,
                title = entry.title,
                cover = entry.poster,
                episodes = 1,
                year = 0
            )
            val listing = com.youssef.sukun.data.source.Streams.EpisodeListing(
                sourceId = "anime4up",
                show = show,
                episodes = listOf(
                    com.youssef.sukun.data.source.SourceEpisode(
                        number = entry.episode,
                        title = "الحلقة ${entry.episode}",
                        key = entry.postId
                    )
                )
            )
            _latestPlay.value = com.youssef.sukun.data.source.Streams
                .playFrom(listing, entry.episode)
        }
    }

    fun clearLatestPlay() {
        _latestPlay.value = null
    }

    /**
     * The anime id behind a latest-episode card, so tapping it opens the show's page.
     *
     * A rail card comes from a source post, which carries no AniList id. The title is used
     * to find the entry to open, and the best match is the main run: a TV run before an OVA
     * or a film, then the longer run. That lookup decides which page opens, never which
     * episodes belong to it.
     */
    fun openLatestEpisode(entry: com.youssef.sukun.data.source.Anime4upSource.LatestEpisode) {
        viewModelScope.launch {
            val candidates = repository.searchNetwork(entry.title).getOrNull().orEmpty()
            // A music video is never the show, and the entry whose count is closest to what the
            // source carries is the one that belongs to that row.
            // The episode number is a floor: an entry with fewer episodes than the episode
            // being played is not this show, however popular it is.
            com.youssef.sukun.data.model.Identity.pick(
                candidates,
                atLeastEpisodes = entry.episode
            )?.let {
                _openAnimeId.value = it.id
            }
        }
    }

    private val _openAnimeId = MutableStateFlow<Int?>(null)
    val openAnimeId: StateFlow<Int?> = _openAnimeId

    fun clearOpenAnime() {
        _openAnimeId.value = null
    }
}
