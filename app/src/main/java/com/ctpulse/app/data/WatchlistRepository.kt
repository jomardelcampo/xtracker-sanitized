package com.X.tracker.data

import com.X.tracker.model.WatchlistItem
import kotlinx.coroutines.flow.StateFlow

interface WatchlistRepository {
    val watchlist: StateFlow<List<WatchlistItem>>
    suspend fun addKeyword(keyword: String)
    suspend fun removeKeyword(id: String)
    suspend fun toggleAlerts(id: String)
}
