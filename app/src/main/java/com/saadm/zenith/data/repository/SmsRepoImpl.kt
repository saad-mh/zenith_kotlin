package com.saadm.zenith.data.repository

import androidx.room.withTransaction
import com.saadm.zenith.data.db.AppDatabase
import com.saadm.zenith.data.entity.SmsRecordEntity
import com.saadm.zenith.data.entity.SmsRuleEntity
import com.saadm.zenith.domain.repository.SmsRepo
import javax.inject.Inject

class SmsRepoImpl @Inject constructor(
    private val db: AppDatabase
) : SmsRepo {

    private val dao get() = db.smsDao()

    override suspend fun forget(textHash: String, receivedAt: Long?) = dao.forget(textHash, receivedAt)

    override suspend fun <T> atomically(block: suspend () -> T): T = db.withTransaction { block() }

    override suspend fun records(): List<SmsRecordEntity> = dao.records()

    override suspend fun remember(records: List<SmsRecordEntity>) = dao.remember(records)

    override suspend fun rules(): List<SmsRuleEntity> = dao.rules()

    override suspend fun saveRule(rule: SmsRuleEntity) =
        dao.upsertRule(rule.copy(key = rule.key.trim().lowercase()))
}
