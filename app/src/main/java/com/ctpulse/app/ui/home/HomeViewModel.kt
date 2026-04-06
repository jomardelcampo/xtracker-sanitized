package com.X.tracker.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.X.tracker.data.AnalysisRepository
import com.X.tracker.data.PaymentRepository
import com.X.tracker.data.UserRepository
import com.X.tracker.model.AnalysisReport
import com.X.tracker.model.PaymentQuote
import com.X.tracker.model.QuotaExceededException
import com.X.tracker.model.TimeRange
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val keyword: String = "",
    val selectedRange: TimeRange = TimeRange.SixHours,
    val isLoading: Boolean = false,
    val report: AnalysisReport? = null,
    val errorMessage: String? = null,
    val showPaywall: Boolean = false,
    val paymentQuote: PaymentQuote? = null,
    val isPreparingPayment: Boolean = false,
    val isVerifyingPayment: Boolean = false,
    val isAwaitingPaymentConfirmation: Boolean = false,
    val paymentLaunchUrl: String? = null,
    val paymentMessage: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val analysisRepository: AnalysisRepository,
    private val userRepository: UserRepository,
    private val paymentRepository: PaymentRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = mutableState.asStateFlow()

    val user = userRepository.user.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = userRepository.user.value,
    )

    fun updateKeyword(value: String) {
        mutableState.update { it.copy(keyword = value, errorMessage = null) }
    }

    fun selectRange(range: TimeRange) {
        mutableState.update { it.copy(selectedRange = range) }
    }

    fun useSuggestedTag(tag: String) {
        mutableState.update { it.copy(keyword = tag, errorMessage = null) }
    }

    fun dismissPaywall() {
        mutableState.update {
            it.copy(
                showPaywall = false,
                isPreparingPayment = false,
                isVerifyingPayment = false,
                isAwaitingPaymentConfirmation = false,
                paymentLaunchUrl = null,
                paymentMessage = null,
            )
        }
    }

    fun analyze() {
        val keyword = uiState.value.keyword.trim()
        if (keyword.isBlank()) {
            mutableState.update { it.copy(errorMessage = "Enter a keyword to analyze." ) }
            return
        }

        viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                analysisRepository.analyze(keyword, uiState.value.selectedRange)
            }.onSuccess { report ->
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        report = report,
                        showPaywall = false,
                        paymentQuote = null,
                        isAwaitingPaymentConfirmation = false,
                        paymentLaunchUrl = null,
                        paymentMessage = null,
                    )
                }
            }.onFailure { throwable ->
                val quotaHit = throwable is QuotaExceededException
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (quotaHit) {
                            "Free quota exhausted. Unlock 30 more queries with 0.1 SOL."
                        } else {
                            throwable.message ?: "Analysis failed."
                        },
                        showPaywall = quotaHit,
                        paymentMessage = if (quotaHit) {
                            "Your free credits are used up. Pay 0.1 SOL to unlock 30 more credits."
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    fun unlockStarterPack() {
        viewModelScope.launch {
            mutableState.update { it.copy(isPreparingPayment = true, errorMessage = null) }
            runCatching { paymentRepository.fetchQuote() }
                .onSuccess { quote ->
                    mutableState.update {
                        it.copy(
                            isPreparingPayment = false,
                            paymentQuote = quote,
                            paymentLaunchUrl = quote.solanaPayUrl,
                            isAwaitingPaymentConfirmation = true,
                            paymentMessage = "Waiting for on-chain confirmation of your ${quote.amountSol} SOL payment for ${quote.credits} credits.",
                        )
                    }
                }
                .onFailure { throwable ->
                    mutableState.update {
                        it.copy(
                            isPreparingPayment = false,
                            errorMessage = throwable.message ?: "Failed to fetch payment details.",
                        )
                    }
                }
        }
    }

    fun onPaymentLaunchHandled() {
        mutableState.update { it.copy(paymentLaunchUrl = null) }
    }

    fun verifyStarterPackPayment() {
        val quote = uiState.value.paymentQuote ?: run {
            mutableState.update { it.copy(errorMessage = "Fetch a payment address first.") }
            return
        }

        viewModelScope.launch {
            mutableState.update { it.copy(isVerifyingPayment = true, errorMessage = null) }
            runCatching { paymentRepository.verifyPayment(quote.intentId) }
                .onSuccess { result ->
                    mutableState.update {
                        it.copy(
                            isVerifyingPayment = false,
                            showPaywall = !result.verified,
                            paymentQuote = if (result.verified) null else quote,
                            isAwaitingPaymentConfirmation = !result.verified,
                            errorMessage = if (result.verified) {
                                "Payment verified. ${result.credits} queries were credited to your account."
                            } else null,
                            paymentMessage = if (result.verified) {
                                null
                            } else {
                                "Payment pending. Complete the wallet payment and return to Xtracker. Credits unlock automatically after confirmation."
                            },
                        )
                    }
                }
                .onFailure { throwable ->
                    mutableState.update {
                        it.copy(
                            isVerifyingPayment = false,
                            errorMessage = throwable.message ?: "Payment verification failed.",
                        )
                    }
                }
        }
    }

    fun markWalletLaunchFailed(message: String) {
        mutableState.update {
            it.copy(
                paymentLaunchUrl = null,
                isPreparingPayment = false,
                isAwaitingPaymentConfirmation = false,
                errorMessage = message,
            )
        }
    }
}
