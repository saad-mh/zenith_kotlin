package com.saadm.zenith.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A bank message that was imported, linked or ignored, kept so it is not offered again. The text is
 * never stored, only [textHash]. [txnId] has no foreign key: saving an edited entry deletes and
 * reinserts its row, which would clear the link.
 */
@Entity(tableName = "sms_records", indices = [Index("textHash")])
data class SmsRecordEntity(
    val textHash: String,
    val receivedAt: Long? = null,
    val sender: String? = null,
    val refNo: String? = null,
    val amount: Long? = null,
    val isDebit: Boolean? = null,
    val txnId: Long? = null,
    val status: SmsStatus = SmsStatus.IMPORTED,
    @PrimaryKey(autoGenerate = true) val id: Long = 0
)

/** What the user once chose for a counterparty or for account digits, held under [key] in lower case. */
@Entity(tableName = "sms_rules")
data class SmsRuleEntity(
    @PrimaryKey val key: String,
    val name: String? = null,
    val payeeId: Long? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null
)
