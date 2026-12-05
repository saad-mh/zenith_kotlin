package com.saadm.zenith.domain.repository

import com.saadm.zenith.data.entity.SmsRecordEntity
import com.saadm.zenith.data.entity.SmsRuleEntity

/** What SMS import remembers between scans. */
interface SmsRepo {

    suspend fun records(): List<SmsRecordEntity>

    /** Saves each message as dealt with, replacing an earlier record of the same message. */
    suspend fun remember(records: List<SmsRecordEntity>)

    suspend fun rules(): List<SmsRuleEntity>

    /** Inserts a rule, or replaces the one under the same key, ignoring case. */
    suspend fun saveRule(rule: SmsRuleEntity)
}
