package com.X.tracker.data

import com.X.tracker.model.UserProfile
import kotlinx.coroutines.flow.StateFlow

interface UserRepository {
    val user: StateFlow<UserProfile>
    suspend fun consumeQuery(): Boolean
    suspend fun addPaidQueries(amount: Int)
    suspend fun setWalletAddress(address: String?)
}
