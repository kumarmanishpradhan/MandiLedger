package com.example.mandiledger.sales

import com.example.mandiledger.core.db.PartyDao
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

data class CreditAssessment(
    val outstandingPaise: Long,
    val projectedOutstandingPaise: Long,
    val creditLimitPaise: Long
) {
    val exceedsLimit: Boolean
        get() = projectedOutstandingPaise > creditLimitPaise
}

interface CreditScorer {
    suspend fun assess(partyId: Long, additionalCreditPaise: Long): CreditAssessment?
}

class RoomCreditScorer @Inject constructor(
    private val partyDao: PartyDao
) : CreditScorer {
    override suspend fun assess(
        partyId: Long,
        additionalCreditPaise: Long
    ): CreditAssessment? {
        val party = partyDao.getById(partyId) ?: return null
        val outstanding = partyDao.outstandingBalancePaise(partyId) ?: return null
        val projected = Math.addExact(outstanding, additionalCreditPaise)
        return CreditAssessment(
            outstandingPaise = outstanding,
            projectedOutstandingPaise = projected,
            creditLimitPaise = party.creditLimitPaise
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CreditScorerModule {
    @Binds
    @Singleton
    abstract fun bindCreditScorer(implementation: RoomCreditScorer): CreditScorer
}
