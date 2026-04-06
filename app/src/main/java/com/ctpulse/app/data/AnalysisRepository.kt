package com.X.tracker.data

import com.X.tracker.model.AnalysisReport
import com.X.tracker.model.HistoryItem
import com.X.tracker.model.TimeRange
import kotlinx.coroutines.flow.StateFlow

interface AnalysisRepository {
    val history: StateFlow<List<HistoryItem>>
    suspend fun analyze(keyword: String, timeRange: TimeRange): AnalysisReport
}
