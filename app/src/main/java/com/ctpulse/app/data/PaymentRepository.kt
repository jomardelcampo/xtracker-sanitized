package com.X.tracker.data

import com.X.tracker.model.PaymentVerificationResult
import com.X.tracker.model.PaymentQuote

interface PaymentRepository {
    suspend fun fetchQuote(): PaymentQuote
    suspend fun verifyPayment(intentId: String): PaymentVerificationResult
}
