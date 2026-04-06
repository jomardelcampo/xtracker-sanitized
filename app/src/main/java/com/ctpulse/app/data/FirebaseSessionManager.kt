package com.X.tracker.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

data class AuthSession(
    val isAuthenticated: Boolean = false,
    val email: String? = null,
)

@Singleton
class FirebaseSessionManager @Inject constructor(
    private val auth: FirebaseAuth,
) {
    private val mutex = Mutex()
    private val mutableAuthState = MutableStateFlow(auth.currentUser.toAuthSession())
    val authState: StateFlow<AuthSession> = mutableAuthState.asStateFlow()

    init {
        auth.addAuthStateListener { firebaseAuth ->
            mutableAuthState.value = firebaseAuth.currentUser.toAuthSession()
        }
    }

    suspend fun requireUserId(): String {
        auth.currentUser?.uid?.let { return it }
        return mutex.withLock {
            auth.currentUser?.uid ?: throw IllegalStateException(
                "Sign in with your email and password before using Xtracker."
            )
        }
    }

    suspend fun signIn(email: String, password: String) {
        mutex.withLock {
            runCatching {
                auth.signInWithEmailAndPassword(email, password).await()
            }.getOrElse { error ->
                throw IllegalStateException(error.message ?: "Email sign-in failed.", error)
            }
        }
    }

    suspend fun createAccount(email: String, password: String) {
        mutex.withLock {
            runCatching {
                auth.createUserWithEmailAndPassword(email, password).await()
            }.getOrElse { error ->
                throw IllegalStateException(error.message ?: "Account creation failed.", error)
            }
        }
    }

    fun signOut() {
        auth.signOut()
    }
}

private fun FirebaseUser?.toAuthSession(): AuthSession = AuthSession(
    isAuthenticated = this != null,
    email = this?.email,
)
