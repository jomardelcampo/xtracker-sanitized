package com.X.tracker.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.absoluteValue

enum class TimeRange(val label: String) {
    OneHour("1H"),
    SixHours("6H"),
    OneDay("24H"),
    SevenDays("7D"),
}

data class UserProfile(
    val walletAddress: String? = null,
    val freeQueriesRemaining: Int = 0,
    val paidQueriesRemaining: Int = 0,
) {
    val totalQueriesRemaining: Int = freeQueriesRemaining + paidQueriesRemaining
    val isWalletConnected: Boolean = walletAddress != null
}

data class SourcePost(
    val author: String,
    val handle: String,
    val engagement: Int,
    val url: String,
    val excerpt: String,
)

data class AnalysisReport(
    val keyword: String,
    val timeRange: TimeRange,
    val generatedAt: Instant,
    val heatScore: Int,
    val sentimentScore: Int,
    val summary: String,
    val coreNarratives: List<String>,
    val keyEvents: List<String>,
    val kolActivity: List<String>,
    val tradingSignals: List<String>,
    val riskFlags: List<String>,
    val sources: List<SourcePost>,
) {
    val heatLabel: String
        get() = when {
            heatScore >= 80 -> "Overheated"
            heatScore >= 60 -> "Active"
            heatScore >= 40 -> "Building"
            else -> "Early"
        }

    val sentimentLabel: String
        get() = when {
            sentimentScore >= 25 -> "Bullish"
            sentimentScore <= -20 -> "Bearish"
            else -> "Mixed"
        }

    fun shareText(): String = buildString {
        appendLine("Xtracker analysis: $keyword (${timeRange.label})")
        appendLine("Heat: $heatScore/$heatLabel")
        appendLine("Sentiment: $sentimentScore/$sentimentLabel")
        appendLine(summary)
        appendLine("Top narratives:")
        coreNarratives.take(3).forEach { appendLine("- $it") }
    }
}

data class HistoryItem(
    val id: String,
    val report: AnalysisReport,
)

data class WatchlistItem(
    val id: String,
    val keyword: String,
    val alertsEnabled: Boolean = true,
    val lastSignal: String = "No spikes yet",
)

data class PaymentQuote(
    val intentId: String,
    val treasuryWallet: String,
    val amountSol: Double,
    val credits: Int,
    val solanaPayUrl: String,
    val reference: String,
)

data class PaymentVerificationResult(
    val verified: Boolean,
    val credits: Int,
    val status: String,
)

class QuotaExceededException : IllegalStateException("Query limit reached")

fun shortWallet(address: String?): String = when {
    address.isNullOrBlank() -> "Wallet offline"
    address.length < 10 -> address
    else -> "${address.take(4)}...${address.takeLast(4)}"
}

fun Instant.asDisplayString(): String =
    DateTimeFormatter.ofPattern("MMM d, HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(this)

fun seededValue(keyword: String, min: Int, max: Int): Int {
    val range = max - min
    if (range <= 0) return min
    return min + (keyword.hashCode().absoluteValue % (range + 1))
}
