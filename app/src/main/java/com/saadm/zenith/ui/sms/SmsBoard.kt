package com.saadm.zenith.ui.sms

import com.saadm.zenith.data.entity.CategoryEntity
import com.saadm.zenith.data.entity.PayeeEntity
import com.saadm.zenith.data.entity.SmsRecordEntity
import com.saadm.zenith.data.entity.SmsRuleEntity
import com.saadm.zenith.data.entity.SmsStatus
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.domain.sms.SmsChoice
import com.saadm.zenith.domain.sms.SmsItem
import com.saadm.zenith.domain.sms.SmsMatcher
import com.saadm.zenith.domain.sms.SmsMessage
import com.saadm.zenith.domain.sms.SmsRow
import com.saadm.zenith.domain.sms.key
import com.saadm.zenith.domain.sms.with
import com.saadm.zenith.domain.transaction.preferredCategory
import com.saadm.zenith.ui.add.guessCategory
import com.saadm.zenith.ui.common.toLocalDate
import java.time.LocalDate
import java.time.ZoneId

/** Everything a review is worked out against. */
data class SmsContext(
    val records: List<SmsRecordEntity> = emptyList(),
    val ledger: List<TransactionEntity> = emptyList(),
    val payees: List<PayeeEntity> = emptyList(),
    val rules: List<SmsRuleEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val defaultExpense: Long? = null,
    val defaultIncome: Long? = null
)

/** [messages] are what was matched: the ones read, with [edits] applied. */
data class SmsBoard(
    val items: List<SmsItem> = emptyList(),
    val seen: List<SmsMessage> = emptyList(),
    val messages: List<SmsMessage> = emptyList()
)

fun smsBoard(
    read: List<SmsMessage>,
    edits: Map<String, SmsChoice>,
    context: SmsContext,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): SmsBoard {
    val messages = read.map { it.with(edits[it.key]) }
    val review = SmsMatcher.review(messages, context.records, context.ledger, context.payees, context.rules, today, zone)
    val rules = context.rules.associateBy { it.key }
    val items = review.rows.map { row ->
        val key = row.messages.first().key
        SmsItem(key, row, edits[key] ?: suggested(row, rules, context, today, zone))
    }
    return SmsBoard(items, review.seen, messages)
}

/**
 * Entries made from a message and still "Uncategorized", given the category they would get today.
 * Entries typed by hand, and ones a message was only matched to, are left alone.
 */
fun retagged(
    records: List<SmsRecordEntity>,
    ledger: List<TransactionEntity>,
    categories: List<CategoryEntity>
): List<TransactionEntity> {
    val imported = records.filter { it.status == SmsStatus.IMPORTED }.mapNotNull { it.txnId }.toSet()
    val unfiled = categories.filter { it.isDefault }.map { it.id }.toSet()
    return ledger.filter { it.id in imported && it.categoryId in unfiled }.mapNotNull { entry ->
        if (entry.type != TxnType.EXPENSE && entry.type != TxnType.INCOME && entry.type != TxnType.DUE_TO) return@mapNotNull null
        val kind = if (entry.type == TxnType.INCOME) TxnType.INCOME else TxnType.EXPENSE
        val usable = categories.filter { it.txnType == kind && !it.isDeleted }
        guessCategory(entry.note.orEmpty(), ledger, usable)?.let { entry.copy(categoryId = it) }
    }
}

private fun suggested(
    row: SmsRow,
    rules: Map<String, SmsRuleEntity>,
    context: SmsContext,
    today: LocalDate,
    zone: ZoneId
): SmsChoice {
    val counterparty = row.txn.counterparty
    val rule = counterparty?.let { rules[it.lowercase()] }
    val person = context.payees.firstOrNull {
        !it.isDeleted && (it.id == rule?.payeeId || (counterparty != null && it.upiId.equals(counterparty, ignoreCase = true)))
    }
    val type = if (row.txn.isDebit == false) TxnType.INCOME else TxnType.EXPENSE
    val name = rule?.name ?: person?.name ?: counterparty.orEmpty()
    val usable = context.categories.filter { it.txnType == type && !it.isDeleted }
    val category = rule?.categoryId?.takeIf { id -> usable.any { it.id == id } }
        ?: guessCategory(name, context.ledger, usable, counterparty)
        ?: preferredCategory(
            if (type == TxnType.INCOME) context.defaultIncome else context.defaultExpense, usable, context.ledger
        )
    return SmsChoice(
        type = type,
        amount = row.txn.amount,
        date = row.txn.date ?: row.messages.first().receivedAt?.toLocalDate(zone) ?: today,
        accountId = row.accountId,
        name = name,
        categoryId = category,
        payeeId = person?.id
    )
}
