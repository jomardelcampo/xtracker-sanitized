package com.X.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.X.tracker.data.AuthSession
import com.X.tracker.data.FirebaseSessionManager
import com.X.tracker.data.UserRepository
import com.X.tracker.model.UserProfile
import com.X.tracker.wallet.WalletAuthManager
import com.X.tracker.wallet.WalletAuthResult
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WalletGateUiState(
    val isAuthorizing: Boolean = false,
    val message: String? = null,
    val hasAttempted: Boolean = false,
)

data class EmailAuthUiState(
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class MainViewModel @Inject constructor(
    userRepository: UserRepository,
    private val sessionManager: FirebaseSessionManager,
    private val walletAuthManager: WalletAuthManager,
) : ViewModel() {
    val user: StateFlow<UserProfile> = userRepository.user.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = userRepository.user.value,
    )
    val authSession: StateFlow<AuthSession> = sessionManager.authState.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = sessionManager.authState.value,
    )

    private val mutableWalletGateState = MutableStateFlow(WalletGateUiState())
    val walletGateState: StateFlow<WalletGateUiState> = mutableWalletGateState.asStateFlow()
    private val mutableEmailAuthState = MutableStateFlow(EmailAuthUiState())
    val emailAuthState: StateFlow<EmailAuthUiState> = mutableEmailAuthState.asStateFlow()

    fun updateEmail(value: String) {
        mutableEmailAuthState.update { it.copy(email = value.trim(), message = null) }
    }

    fun updatePassword(value: String) {
        mutableEmailAuthState.update { it.copy(password = value, message = null) }
    }

    fun signInWithEmail() {
        val email = emailAuthState.value.email
        val password = emailAuthState.value.password
        if (email.isBlank() || password.isBlank()) {
            mutableEmailAuthState.update { it.copy(message = "Enter your email and password.") }
            return
        }

        viewModelScope.launch {
            mutableEmailAuthState.update { it.copy(isLoading = true, message = null) }
            runCatching { sessionManager.signIn(email, password) }
                .onSuccess {
                    mutableEmailAuthState.update { it.copy(isLoading = false, message = null) }
                }
                .onFailure { error ->
                    mutableEmailAuthState.update {
                        it.copy(
                            isLoading = false,
                            message = error.message ?: "Email sign-in failed.",
                        )
                    }
                }
        }
    }

    fun createAccount() {
        val email = emailAuthState.value.email
        val password = emailAuthState.value.password
        if (email.isBlank() || password.isBlank()) {
            mutableEmailAuthState.update { it.copy(message = "Enter your email and password.") }
            return
        }

        viewModelScope.launch {
            mutableEmailAuthState.update { it.copy(isLoading = true, message = null) }
            runCatching { sessionManager.createAccount(email, password) }
                .onSuccess {
                    mutableEmailAuthState.update {
                        it.copy(
                            isLoading = false,
                            message = "Account created. Continue with wallet sign-in.",
                        )
                    }
                }
                .onFailure { error ->
                    mutableEmailAuthState.update {
                        it.copy(
                            isLoading = false,
                            message = error.message ?: "Account creation failed.",
                        )
                    }
                }
        }
    }

    fun signOut() {
        sessionManager.signOut()
        mutableWalletGateState.value = WalletGateUiState()
    }

    fun ensureWalletSignIn(activityResultSender: ActivityResultSender) {
        if (!authSession.value.isAuthenticated || user.value.isWalletConnected || mutableWalletGateState.value.isAuthorizing) return

        viewModelScope.launch {
            mutableWalletGateState.update {
                it.copy(
                    isAuthorizing = true,
                    hasAttempted = true,
                    message = "Connecting to a Solana wallet...",
                )
            }
            try {
                when (val result = walletAuthManager.signIn(activityResultSender)) {
                    is WalletAuthResult.Success -> {
                        mutableWalletGateState.update {
                            it.copy(
                                isAuthorizing = false,
                                message = "Wallet connected: ${result.walletAddress.take(4)}...${result.walletAddress.takeLast(4)}",
                            )
                        }
                    }
                    WalletAuthResult.NoWalletFound -> {
                        mutableWalletGateState.update {
                            it.copy(
                                isAuthorizing = false,
                                message = "Wallet connection is not available right now. Open your Solana wallet and try again.",
                            )
                        }
                    }
                    is WalletAuthResult.Failure -> {
                        mutableWalletGateState.update {
                            it.copy(
                                isAuthorizing = false,
                                message = result.message,
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                mutableWalletGateState.update {
                    it.copy(
                        isAuthorizing = false,
                        message = "Wallet sign-in failed. Try again.",
                    )
                }
            }
        }
    }
}
