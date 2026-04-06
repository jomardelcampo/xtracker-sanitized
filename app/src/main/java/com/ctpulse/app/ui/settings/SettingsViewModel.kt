package com.X.tracker.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.X.tracker.data.AuthSession
import com.X.tracker.data.FirebaseSessionManager
import com.X.tracker.data.UserRepository
import com.X.tracker.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val statusMessage: String? = null,
    val walletAddressDraft: String = "",
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val sessionManager: FirebaseSessionManager,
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

    private val mutableState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            user.collectLatest { profile ->
                mutableState.update { state ->
                    if (state.walletAddressDraft == profile.walletAddress.orEmpty()) {
                        state
                    } else {
                        state.copy(walletAddressDraft = profile.walletAddress.orEmpty())
                    }
                }
            }
        }
    }

    fun updateWalletAddressDraft(value: String) {
        mutableState.update { it.copy(walletAddressDraft = value.trim(), statusMessage = null) }
    }

    fun saveWalletAddress() {
        val address = uiState.value.walletAddressDraft.ifBlank { null }
        viewModelScope.launch {
            userRepository.setWalletAddress(address)
            mutableState.update {
                it.copy(
                    statusMessage = if (address == null) {
                        "Wallet address cleared."
                    } else {
                        "Wallet address saved to your profile."
                    }
                )
            }
        }
    }

    fun clearWalletAddress() {
        mutableState.update { it.copy(walletAddressDraft = "", statusMessage = null) }
        saveWalletAddress()
    }

    fun signOut() {
        sessionManager.signOut()
        mutableState.update { it.copy(statusMessage = "Signed out.") }
    }
}
