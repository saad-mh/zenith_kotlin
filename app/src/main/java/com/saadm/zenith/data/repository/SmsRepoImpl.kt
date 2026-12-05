package com.saadm.zenith.data.repository

import com.saadm.zenith.data.db.dao.SmsDao
import com.saadm.zenith.data.entity.SmsRecordEntity
import com.saadm.zenith.data.entity.SmsRuleEntity
import com.saadm.zenith.domain.repository.SmsRepo
import javax.inject.Inject

class SmsRepoImpl @Inject constructor(
    private val dao: SmsDao
) : SmsRepo {

    override suspend fun records(): List<SmsRecordEntity> = dao.records()

    override suspend fun remember(records: List<SmsRecordEntity>) = dao.remember(records)

    override suspend fun rules(): List<SmsRuleEntity> = dao.rules()

    override suspend fun saveRule(rule: SmsRuleEntity) =
        dao.upsertRule(rule.copy(key = rule.key.trim().lowercase()))
}
