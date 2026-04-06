package com.X.tracker.ui.watchlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.X.tracker.data.WatchlistRepository
import com.X.tracker.model.WatchlistItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class WatchlistViewModel @Inject constructor(
    private val repository: WatchlistRepository,
) : ViewModel() {
    val items: StateFlow<List<WatchlistItem>> = repository.watchlist.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = repository.watchlist.value,
    )

    private val mutableDraft = MutableStateFlow("")
    val draft = mutableDraft.asStateFlow()

    fun updateDraft(value: String) {
        mutableDraft.value = value
    }

    fun addKeyword() {
        val value = draft.value
        viewModelScope.launch {
            repository.addKeyword(value)
            mutableDraft.value = ""
        }
    }

    fun remove(id: String) {
        viewModelScope.launch { repository.removeKeyword(id) }
    }

    fun toggle(id: String) {
        viewModelScope.launch { repository.toggleAlerts(id) }
    }
}
