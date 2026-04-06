package com.X.tracker.wallet

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.X.tracker.data.FirebaseSessionManager
import com.google.firebase.functions.FirebaseFunctions
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import com.solana.mobilewalletadapter.clientlib.ConnectionIdentity
import com.solana.mobilewalletadapter.clientlib.MobileWalletAdapter
import com.solana.mobilewalletadapter.clientlib.TransactionResult
import com.solana.mobilewalletadapter.common.signin.SignInWithSolana
import com.solana.mobilewalletadapter.common.util.Base58
import dagger.hilt.android.qualifiers.ApplicationContext
import com.google.firebase.functions.FirebaseFunctionsException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await

sealed interface WalletAuthResult {
    data class Success(val walletAddress: String) : WalletAuthResult
    data class Failure(val message: String) : WalletAuthResult
    data object NoWalletFound : WalletAuthResult
}

@Singleton
class WalletAuthManager @Inject constructor(
    @ApplicationContext context: Context,
    private val sessionManager: FirebaseSessionManager,
    private val functions: FirebaseFunctions,
) {
    private val connectionIdentity = ConnectionIdentity(
        Uri.parse("https://xtracker.app"),
        Uri.parse("/favicon.ico"),
        "Xtracker",
    )

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "wallet_auth",
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    suspend fun signIn(sender: ActivityResultSender): WalletAuthResult {
        return try {
            sessionManager.requireUserId()
            val challenge = functions
                .getHttpsCallable("getWalletSignInNonce")
                .call()
                .await()
                .data as? Map<String, Any?>
                ?: return WalletAuthResult.Failure("Failed to load wallet sign-in challenge.")

            val payload = SignInWithSolana.Payload(
                challenge["domain"]?.toString(),
                null as ByteArray?,
                challenge["statement"]?.toString(),
                challenge["uri"]?.toString()?.let(Uri::parse),
                challenge["version"]?.toString(),
                challenge["chainId"]?.toString(),
                challenge["nonce"]?.toString(),
                challenge["issuedAt"]?.toString(),
                null,
                null,
                null,
                null,
            )

            val adapter = MobileWalletAdapter(connectionIdentity).apply {
                authToken = prefs.getString(KEY_AUTH_TOKEN, null)
            }

            when (val result = adapter.signIn(sender, payload)) {
                is TransactionResult.NoWalletFound -> WalletAuthResult.NoWalletFound
                is TransactionResult.Failure -> WalletAuthResult.Failure(result.message)
                is TransactionResult.Success -> {
                    val signInResult = result.payload
                    val walletAddress = Base58.encode(signInResult.publicKey)
                    val verifyResult = functions
                        .getHttpsCallable("verifyWalletSignIn")
                        .call(
                            mapOf(
                                "walletAddress" to walletAddress,
                                "publicKey" to signInResult.publicKey.toBase64(),
                                "signedMessage" to signInResult.signedMessage.toBase64(),
                                "signature" to signInResult.signature.toBase64(),
                                "signatureType" to signInResult.signatureType,
                            )
                        )
                        .await()
                        .data as? Map<String, Any?>
                        ?: return WalletAuthResult.Failure("Wallet verification failed.")

                    val verified = verifyResult["verified"] as? Boolean ?: false
                    if (!verified) {
                        WalletAuthResult.Failure("Wallet verification failed.")
                    } else {
                        prefs.edit()
                            .putString(KEY_AUTH_TOKEN, result.authResult.authToken)
                            .putString(KEY_WALLET_ADDRESS, walletAddress)
                            .apply()
                        WalletAuthResult.Success(walletAddress)
                    }
                }
            }
        } catch (error: FirebaseFunctionsException) {
            WalletAuthResult.Failure(error.message ?: "Wallet sign-in is temporarily unavailable.")
        } catch (error: Exception) {
            WalletAuthResult.Failure(error.message ?: "Wallet sign-in failed.")
        }
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_WALLET_ADDRESS = "wallet_address"
    }
}

private fun ByteArray.toBase64(): String = Base64.encodeToString(this, Base64.NO_WRAP)
