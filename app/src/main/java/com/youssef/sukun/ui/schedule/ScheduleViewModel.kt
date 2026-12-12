package com.youssef.sukun.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youssef.sukun.data.api.AiringScheduleItem
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.data.repository.AnimeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ScheduleViewModel(private val repository: AnimeRepository) : ViewModel() {

    private val _timezone = MutableStateFlow("Asia/Tokyo")
    val timezone: StateFlow<String> = _timezone

    // 7 days starting today (Claude HTML days())
    private val _days = MutableStateFlow<List<LocalDate>>(emptyList())
    val days: StateFlow<List<LocalDate>> = _days

    private val _selectedDayIndex = MutableStateFlow(0)
    val selectedDayIndex: StateFlow<Int> = _selectedDayIndex

    private val _episodesByDay = MutableStateFlow<Map<Int, List<AiringScheduleItem>>>(emptyMap())
    val episodesByDay: StateFlow<Map<Int, List<AiringScheduleItem>>> = _episodesByDay

    private val _hasMoreByDay = MutableStateFlow<Map<Int, Boolean>>(emptyMap())
    val hasMoreByDay: StateFlow<Map<Int, Boolean>> = _hasMoreByDay

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _followedIds = MutableStateFlow<Set<Int>>(emptySet())
    val followedIds: StateFlow<Set<Int>> = _followedIds

    private val pageByDay = mutableMapOf<Int, Int>()
    private val loadingMoreDays = mutableSetOf<Int>()

    init {
        rebuildDays()
        viewModelScope.launch {
            repository.getAllWatchStatuses().collect { statuses ->
                _followedIds.value = statuses.map { it.animeId }.toSet()
            }
        }
        loadDay(0)
    }

    private fun rebuildDays() {
        val zone = ZoneId.of(_timezone.value)
        val today = LocalDate.now(zone)
        _days.value = (0 until 7).map { today.plusDays(it.toLong()) }
    }

    private fun dayBounds(index: Int): Pair<Long, Long> {
        val zone = ZoneId.of(_timezone.value)
        val day = _days.value[index]
        val from = day.atStartOfDay(zone).toEpochSecond()
        val to = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
        return from to to
    }

    fun loadDay(index: Int, loadMore: Boolean = false) {
        if (loadMore) {
            // Unlimited schedule: auto load-more must not double-fire.
            if (loadingMoreDays.contains(index)) return
            if (_hasMoreByDay.value[index] != true) return
            loadingMoreDays.add(index)
        }
        viewModelScope.launch {
            try {
            if (!loadMore) {
                if (_episodesByDay.value.containsKey(index)) return@launch
                _isLoading.value = true
            }
            _error.value = null
            val (from, to) = dayBounds(index)
            val page = if (loadMore) (pageByDay[index] ?: 1) + 1 else 1
            val result = repository.getDaySchedule(from - 1, to, page)
            result.onSuccess { data ->
                pageByDay[index] = page
                val current = if (loadMore) _episodesByDay.value[index].orEmpty() else emptyList()
                _episodesByDay.value = _episodesByDay.value + (index to (current + data.items))
                _hasMoreByDay.value = _hasMoreByDay.value + (index to data.hasNextPage)
            }.onFailure {
                if (!loadMore) _error.value = "تعذر الاتصال بالخادم"
            }
            _isLoading.value = false
            } finally {
                loadingMoreDays.remove(index)
            }
        }
    }

    fun selectDay(index: Int) {
        _selectedDayIndex.value = index
        loadDay(index)
    }

    fun setTimezone(timezone: String) {
        _timezone.value = timezone
        rebuildDays()
        _episodesByDay.value = emptyMap()
        _hasMoreByDay.value = emptyMap()
        pageByDay.clear()
        loadDay(_selectedDayIndex.value)
    }

    /** Short weekday name (Claude HTML weekday:'short'). */
    fun getDayShortName(date: LocalDate): String {
        val formatter = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
        return date.format(formatter)
    }

    fun toggleFollow(anime: AnimeEntity) {
        viewModelScope.launch {
            repository.toggleFollow(anime)
        }
    }

    fun refresh() {
        val day = _selectedDayIndex.value
        _episodesByDay.value = _episodesByDay.value - day
        pageByDay.remove(day)
        loadDay(day)
    }
}
