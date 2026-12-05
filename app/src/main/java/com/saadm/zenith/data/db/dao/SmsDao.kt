package com.saadm.zenith.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.saadm.zenith.data.entity.SmsRecordEntity
import com.saadm.zenith.data.entity.SmsRuleEntity

@Dao
interface SmsDao {
	@Query("SELECT * FROM sms_records ORDER BY id ASC")
	suspend fun records(): List<SmsRecordEntity>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertRecord(record: SmsRecordEntity): Long

	// IS, not =, so a pasted message (no arrival time) finds its earlier row too.
	@Query("DELETE FROM sms_records WHERE textHash = :textHash AND receivedAt IS :receivedAt")
	suspend fun forget(textHash: String, receivedAt: Long?)

	/** One row per message: remembering it again replaces what was known. */
	@Transaction
	suspend fun remember(records: List<SmsRecordEntity>) {
		records.forEach {
			forget(it.textHash, it.receivedAt)
			upsertRecord(it)
		}
	}

	@Query("SELECT * FROM sms_rules ORDER BY `key` ASC")
	suspend fun rules(): List<SmsRuleEntity>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertRule(rule: SmsRuleEntity)
}
