package com.youssef.sukun.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.data.repository.AnimeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class LibraryViewModel(private val repository: AnimeRepository) : ViewModel() {

    // Followed anime, soonest next episode first (Claude HTML drawFol sort)
    private val _followedAnime = MutableStateFlow<List<AnimeEntity>>(emptyList())
    val followedAnime: StateFlow<List<AnimeEntity>> = _followedAnime

    init {
        viewModelScope.launch {
            repository.getFollowedAnime().collect { list ->
                _followedAnime.value = list.sortedBy { it.nextAiringAt ?: Long.MAX_VALUE }
            }
        }
        refresh()
    }

    fun toggleFollow(anime: AnimeEntity) {
        viewModelScope.launch {
            repository.toggleFollow(anime)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                repository.refreshFollowedAnime()
            } catch (e: Exception) {
                // Keep the cached list on failure
            }
        }
    }
}
