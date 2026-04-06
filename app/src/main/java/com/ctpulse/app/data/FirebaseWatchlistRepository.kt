package com.X.tracker.data

import com.X.tracker.model.WatchlistItem
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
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
class FirebaseWatchlistRepository @Inject constructor(
    private val sessionManager: FirebaseSessionManager,
    private val firestore: FirebaseFirestore,
) : WatchlistRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableWatchlist = MutableStateFlow<List<WatchlistItem>>(emptyList())
    private var registration: ListenerRegistration? = null

    override val watchlist: StateFlow<List<WatchlistItem>> = mutableWatchlist.asStateFlow()

    init {
        scope.launch {
            sessionManager.authState.collectLatest { session ->
                registration?.remove()
                registration = null
                mutableWatchlist.value = emptyList()
                if (session.isAuthenticated) {
                    runCatching { observeWatchlist() }
                }
            }
        }
    }

    override suspend fun addKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.isBlank()) return
        watchlistRef().document(clean.lowercase()).set(
            mapOf(
                "keyword" to clean,
                "alertsEnabled" to true,
                "lastSignal" to "Waiting for scheduled monitor",
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    override suspend fun removeKeyword(id: String) {
        watchlistRef().document(id).delete().await()
    }

    override suspend fun toggleAlerts(id: String) {
        val doc = watchlistRef().document(id).get().await()
        val enabled = doc.getBoolean("alertsEnabled") ?: true
        watchlistRef().document(id).update(
            mapOf(
                "alertsEnabled" to !enabled,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    private suspend fun observeWatchlist() {
        if (registration != null) return
        registration = watchlistRef().addSnapshotListener { snapshot, _ ->
            val items = snapshot?.documents.orEmpty()
                .mapNotNull { doc -> doc.data?.let { watchlistFromDocument(doc.id, it) } }
                .sortedBy { it.keyword.lowercase() }
            mutableWatchlist.value = items
        }
    }

    private suspend fun watchlistRef() = firestore.collection("users")
        .document(sessionManager.requireUserId())
        .collection("watchlist")
}
