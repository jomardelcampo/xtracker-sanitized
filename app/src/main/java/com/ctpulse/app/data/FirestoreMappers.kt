package com.X.tracker.data

import com.X.tracker.model.AnalysisReport
import com.X.tracker.model.HistoryItem
import com.X.tracker.model.SourcePost
import com.X.tracker.model.TimeRange
import com.X.tracker.model.UserProfile
import com.X.tracker.model.WatchlistItem
import com.google.firebase.Timestamp
import java.time.Instant

internal fun Map<String, Any?>.toUserProfile(): UserProfile = UserProfile(
    walletAddress = this["walletAddress"] as? String,
    freeQueriesRemaining = (this["freeQueriesRemaining"] as? Number)?.toInt() ?: 0,
    paidQueriesRemaining = (this["paidQueriesRemaining"] as? Number)?.toInt() ?: 0,
)

internal fun mapToAnalysisReport(value: Map<String, Any?>): AnalysisReport {
    val timeRange = TimeRange.entries.firstOrNull { it.label == value["timeRange"]?.toString() } ?: TimeRange.SixHours
    val generatedAt = when (val raw = value["generatedAt"]) {
        is Timestamp -> raw.toDate().toInstant()
        is String -> runCatching { Instant.parse(raw) }.getOrDefault(Instant.now())
        else -> Instant.now()
    }
    return AnalysisReport(
        keyword = value["keyword"]?.toString().orEmpty(),
        timeRange = timeRange,
        generatedAt = generatedAt,
        heatScore = (value["heatScore"] as? Number)?.toInt() ?: 0,
        sentimentScore = (value["sentimentScore"] as? Number)?.toInt() ?: 0,
        summary = value["summary"]?.toString().orEmpty(),
        coreNarratives = (value["coreNarratives"] as? List<*>)?.map { it.toString() }.orEmpty(),
        keyEvents = (value["keyEvents"] as? List<*>)?.map { it.toString() }.orEmpty(),
        kolActivity = (value["kolActivity"] as? List<*>)?.map { it.toString() }.orEmpty(),
        tradingSignals = (value["tradingSignals"] as? List<*>)?.map { it.toString() }.orEmpty(),
        riskFlags = (value["riskFlags"] as? List<*>)?.map { it.toString() }.orEmpty(),
        sources = ((value["sources"] as? List<*>) ?: emptyList<Any?>()).mapNotNull { source: Any? ->
            val map = source as? Map<*, *> ?: return@mapNotNull null
            SourcePost(
                author = map["author"]?.toString().orEmpty(),
                handle = map["handle"]?.toString().orEmpty(),
                engagement = (map["engagement"] as? Number)?.toInt() ?: 0,
                url = map["url"]?.toString().orEmpty(),
                excerpt = map["excerpt"]?.toString().orEmpty(),
            )
        },
    )
}

internal fun historyFromDocument(id: String, value: Map<String, Any?>): HistoryItem {
    val reportMap = value["report"] as? Map<String, Any?> ?: value
    return HistoryItem(id = id, report = mapToAnalysisReport(reportMap))
}

internal fun watchlistFromDocument(id: String, value: Map<String, Any?>): WatchlistItem = WatchlistItem(
    id = id,
    keyword = value["keyword"]?.toString().orEmpty(),
    alertsEnabled = value["alertsEnabled"] as? Boolean ?: true,
    lastSignal = value["lastSignal"]?.toString() ?: "No spikes yet",
)
