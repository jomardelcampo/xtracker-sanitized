package com.X.tracker.data

import com.X.tracker.model.PaymentQuote
import com.X.tracker.model.PaymentVerificationResult
import com.google.firebase.functions.FirebaseFunctions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await

@Singleton
class FirebasePaymentRepository @Inject constructor(
    private val functions: FirebaseFunctions,
) : PaymentRepository {
    override suspend fun fetchQuote(): PaymentQuote {
        val result = functions.getHttpsCallable("getPaymentAddress").call().await().data as Map<String, Any?>
        return PaymentQuote(
            intentId = result["intentId"]?.toString().orEmpty(),
            treasuryWallet = result["treasuryWallet"]?.toString().orEmpty(),
            amountSol = (result["amountSol"] as? Number)?.toDouble() ?: 0.0,
            credits = (result["credits"] as? Number)?.toInt() ?: 0,
            solanaPayUrl = result["solanaPayUrl"]?.toString().orEmpty(),
            reference = result["reference"]?.toString().orEmpty(),
        )
    }

    override suspend fun verifyPayment(intentId: String): PaymentVerificationResult {
        val result = functions.getHttpsCallable("verifyPayment")
            .call(
                mapOf(
                    "intentId" to intentId,
                )
            )
            .await()
            .data as Map<String, Any?>
        return PaymentVerificationResult(
            verified = result["verified"] as? Boolean ?: false,
            credits = (result["credits"] as? Number)?.toInt() ?: 0,
            status = result["status"]?.toString().orEmpty(),
        )
    }
}
