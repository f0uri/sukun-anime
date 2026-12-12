package com.youssef.sukun.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.data.repository.AnimeRepository
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Huge library: every anime, most popular first, paged 30 at a time,
 * optionally limited to one season. Defaults to the current season.
 * The error value is the generic internal signal only — screens render
 * R.string.connection_error, never a raw message.
 */
class BrowseViewModel(private val repository: AnimeRepository) : ViewModel() {

    private val _items = MutableStateFlow<List<AnimeEntity>>(emptyList())
    val items: StateFlow<List<AnimeEntity>> = _items

    private val _season = MutableStateFlow(currentSeason())
    val season: StateFlow<String> = _season

    private val _seasonYear = MutableStateFlow(currentSeasonYear())
    val seasonYear: StateFlow<Int> = _seasonYear

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _hasNextPage = MutableStateFlow(true)
    val hasNextPage: StateFlow<Boolean> = _hasNextPage

    private var page = 1
    private var loadJob: Job? = null
    private var debounceJob: Job? = null

    init {
        loadPage(reset = true)
    }

    fun selectSeason(season: String) {
        if (season == _season.value) return
        _season.value = season
        scheduleReload()
    }

    /** Steps the season year; clamped so the picker cannot run away. */
    fun shiftYear(delta: Int) {
        val now = LocalDate.now().year
        val next = (_seasonYear.value + delta).coerceIn(1990, now + 1)
        if (next == _seasonYear.value) return
        _seasonYear.value = next
        scheduleReload()
    }

    /**
     * Season/year taps update instantly but only hit the server after
     * 700ms idle — stepping back many years used to fire a request per
     * tap and trip AniList's rate limit («تعذر الاتصال بالخادم»).
     */
    private fun scheduleReload() {
        debounceJob?.cancel()
        _isLoading.value = true
        _error.value = null
        debounceJob = viewModelScope.launch {
            delay(700)
            reload()
        }
    }

    fun loadMore() {
        if (_isLoadingMore.value || _isLoading.value || !_hasNextPage.value) return
        page++
        loadPage(reset = false)
    }

    fun refresh() = reload()

    private fun reload() {
        page = 1
        _hasNextPage.value = true
        _items.value = emptyList()
        loadPage(reset = true)
    }

    private fun loadPage(reset: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                if (reset) {
                    _isLoading.value = true
                    _error.value = null
                } else {
                    _isLoadingMore.value = true
                }
                val result = repository.getBrowsePage(page, _season.value, _seasonYear.value)
                result.onSuccess { data ->
                    _items.value = if (reset) data.items else _items.value + data.items
                    _hasNextPage.value = data.hasNextPage
                    _error.value = null
                }.onFailure {
                    // A failed "load more" must not skip the page.
                    if (!reset) page = maxOf(1, page - 1)
                    _error.value = "تعذر الاتصال بالخادم"
                }
            } catch (e: Exception) {
                if (!reset) page = maxOf(1, page - 1)
                _error.value = "تعذر الاتصال بالخادم"
            } finally {
                _isLoading.value = false
                _isLoadingMore.value = false
            }
        }
    }

    companion object {
        /** AniList seasons: December belongs to next year's Winter. */
        fun currentSeason(today: LocalDate = LocalDate.now()): String = when (today.monthValue) {
            12, 1, 2 -> "WINTER"
            3, 4, 5 -> "SPRING"
            6, 7, 8 -> "SUMMER"
            else -> "FALL"
        }

        fun currentSeasonYear(today: LocalDate = LocalDate.now()): Int =
            if (today.monthValue == 12) today.year + 1 else today.year
    }
}
