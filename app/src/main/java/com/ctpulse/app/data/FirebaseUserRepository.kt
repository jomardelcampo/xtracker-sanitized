package com.X.tracker.data

import com.X.tracker.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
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
class FirebaseUserRepository @Inject constructor(
    private val sessionManager: FirebaseSessionManager,
    private val firestore: FirebaseFirestore,
) : UserRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableUser = MutableStateFlow(UserProfile())
    private var registration: ListenerRegistration? = null

    override val user: StateFlow<UserProfile> = mutableUser.asStateFlow()

    init {
        scope.launch {
            sessionManager.authState.collectLatest { session ->
                registration?.remove()
                registration = null
                mutableUser.value = UserProfile()
                if (session.isAuthenticated) {
                    runCatching { observeUserDocument() }
                }
            }
        }
    }

    override suspend fun consumeQuery(): Boolean {
        observeUserDocument()
        return user.value.totalQueriesRemaining > 0
    }

    override suspend fun addPaidQueries(amount: Int) {
        throw UnsupportedOperationException("Paid query grants must come from verified backend payment.")
    }

    override suspend fun setWalletAddress(address: String?) {
        val userRef = userRef()
        userRef.set(mapOf("walletAddress" to address), SetOptions.merge()).await()
    }

    private suspend fun observeUserDocument() {
        if (registration != null) return
        val userRef = userRef()
        val existing = userRef.get().await()
        if (!existing.exists()) {
            userRef.set(
                mapOf(
                    "freeQueriesRemaining" to 0,
                    "paidQueriesRemaining" to 0,
                ),
                SetOptions.merge(),
            ).await()
        }
        registration = userRef.addSnapshotListener { snapshot, _ ->
            val data = snapshot?.data ?: return@addSnapshotListener
            mutableUser.value = data.toUserProfile()
        }
    }

    private suspend fun userRef() = firestore.collection("users").document(sessionManager.requireUserId())
}
