package com.X.tracker.data

import com.X.tracker.model.AnalysisReport
import com.X.tracker.model.HistoryItem
import com.X.tracker.model.QuotaExceededException
import com.X.tracker.model.TimeRange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.functions.FirebaseFunctions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Singleton
class FirebaseAnalysisRepository @Inject constructor(
    private val sessionManager: FirebaseSessionManager,
    private val firestore: FirebaseFirestore,
    private val functions: FirebaseFunctions,
) : AnalysisRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableHistory = MutableStateFlow<List<HistoryItem>>(emptyList())
    private var registration: ListenerRegistration? = null

    override val history: StateFlow<List<HistoryItem>> = mutableHistory.asStateFlow()

    init {
        scope.launch {
            sessionManager.authState.collectLatest { session ->
                registration?.remove()
                registration = null
                mutableHistory.value = emptyList()
                if (session.isAuthenticated) {
                    runCatching { observeHistory() }
                }
            }
        }
    }

    override suspend fun analyze(keyword: String, timeRange: TimeRange): AnalysisReport {
        observeHistory()
        return try {
            val result = functions
                .getHttpsCallable("analyzeCryptoHotspot")
                .call(
                    mapOf(
                        "keyword" to keyword,
                        "timeRange" to timeRange.label,
                    )
                )
                .await()
                .data as Map<String, Any?>
            mapToAnalysisReport(result)
        } catch (error: Exception) {
            if ((error.message ?: "").contains("resource-exhausted", ignoreCase = true) ||
                (error.message ?: "").contains("Query limit reached", ignoreCase = true)
            ) {
                throw QuotaExceededException()
            }
            throw error
        }
    }

    private suspend fun observeHistory() {
        if (registration != null) return
        val uid = sessionManager.requireUserId()
        registration = firestore.collection("users")
            .document(uid)
            .collection("history")
            .addSnapshotListener { snapshot, _ ->
                val items = snapshot?.documents.orEmpty()
                    .mapNotNull { doc -> doc.data?.let { historyFromDocument(doc.id, it) } }
                    .sortedByDescending { it.report.generatedAt }
                mutableHistory.value = items
            }
    }
}
