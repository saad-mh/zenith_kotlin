package com.saadm.zenith.domain.sms

import com.saadm.zenith.data.entity.TxnType
import java.time.LocalDate

data class RawSms(val sender: String, val body: String, val receivedAt: Long)

/** The phone's inbox. Reading it needs the SMS permission. */
interface SmsSource {
    /** Messages that arrived in [from, until). */
    suspend fun read(from: Long, until: Long): List<RawSms>
}

/** What an entry made from a message would hold. */
data class SmsChoice(
    val type: TxnType,
    /** Paise, or null until the user fills it in. */
    val amount: Long?,
    val date: LocalDate,
    val accountId: Long?,
    val name: String,
    val categoryId: Long?,
    val payeeId: Long?,
    /** The user says this is not one side of a transfer. */
    val separate: Boolean = false
) {
    val isDebit: Boolean get() = type in DEBIT_TYPES
    val needsPerson: Boolean get() = type == TxnType.SETTLEMENT_TO || type == TxnType.SETTLEMENT_FROM || type == TxnType.DUE_TO
    val hasCategory: Boolean get() = type == TxnType.EXPENSE || type == TxnType.INCOME || type == TxnType.DUE_TO
    val complete: Boolean get() = amount != null && (!needsPerson || payeeId != null)

    /** Plain spending or income, which is what two sides of a transfer start as. */
    val canBeTransfer: Boolean get() = !separate && (type == TxnType.EXPENSE || type == TxnType.INCOME)

    companion object {
        val DEBIT_TYPES = listOf(TxnType.EXPENSE, TxnType.SETTLEMENT_TO, TxnType.DUE_TO)
        val CREDIT_TYPES = listOf(TxnType.INCOME, TxnType.SETTLEMENT_FROM)
    }
}

/** One line of the review: what was found, and what would be saved for it. */
data class SmsItem(val key: String, val row: SmsRow, val choice: SmsChoice)

val SmsMessage.key: String get() = "$textHash:$receivedAt"

/** The message as the user corrected it, so duplicates are looked for with the corrected figures. */
fun SmsMessage.with(choice: SmsChoice?): SmsMessage = if (choice == null) this else copy(
    txn = txn.copy(amount = choice.amount, isDebit = choice.isDebit, date = choice.date),
    accountId = choice.accountId,
    separate = !choice.canBeTransfer
)

/** A suggested pair is saved as one transfer only when both sides are plain and on two chosen accounts. */
fun isTransfer(a: SmsChoice, b: SmsChoice): Boolean =
    a.canBeTransfer && b.canBeTransfer && a.accountId != null && b.accountId != null && a.accountId != b.accountId
