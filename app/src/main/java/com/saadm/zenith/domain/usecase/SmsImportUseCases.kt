package com.saadm.zenith.domain.usecase

import com.saadm.zenith.data.entity.PayeeEntity
import com.saadm.zenith.data.entity.SmsStatus
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.domain.repository.CategoryRepo
import com.saadm.zenith.domain.repository.SmsRepo
import com.saadm.zenith.domain.repository.TransactionRepo
import com.saadm.zenith.domain.sms.SmsChoice
import com.saadm.zenith.domain.sms.SmsItem
import com.saadm.zenith.domain.sms.SmsMatcher
import com.saadm.zenith.domain.sms.SmsMessage
import com.saadm.zenith.domain.sms.SmsParser
import com.saadm.zenith.domain.sms.SmsResult
import com.saadm.zenith.domain.sms.SmsRow
import com.saadm.zenith.domain.sms.SmsSource
import com.saadm.zenith.domain.sms.isTransfer
import com.saadm.zenith.domain.sms.key
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Messages that read as payments. [texts] holds their words by hash, for the screen only; nothing saves them. */
data class SmsScan(val messages: List<SmsMessage>, val texts: Map<String, String>)

class ScanSms @Inject constructor(private val source: SmsSource) {
    suspend operator fun invoke(from: Long, until: Long, zone: ZoneId = ZoneId.systemDefault()): SmsScan {
        val texts = mutableMapOf<String, String>()
        val messages = source.read(from, until).mapNotNull { sms ->
            val received = Instant.ofEpochMilli(sms.receivedAt).atZone(zone).toLocalDate()
            val txn = (SmsParser.parse(sms.body, sms.sender, received) as? SmsResult.Read)?.txn ?: return@mapNotNull null
            val hash = SmsMatcher.textHash(sms.body)
            texts[hash] = sms.body
            SmsMessage(hash, txn, sms.sender, sms.receivedAt)
        }
        return SmsScan(messages, texts)
    }
}

/**
 * [shown] is the review as the user saw it. [messages] went into it, with the user's corrections;
 * [originals] are the same ones as read, by key. [edited] are the keys the user changed by hand.
 */
data class SmsImportRequest(
    val shown: List<SmsItem>,
    val messages: List<SmsMessage>,
    val originals: Map<String, SmsMessage>,
    val add: Set<String>,
    val link: Set<String>,
    val edited: Set<String>,
    val payees: List<PayeeEntity>,
    val today: LocalDate
)

/** [changed] rows no longer matched what was shown, so nothing was done with them. */
data class SmsImportResult(val added: Int, val matched: Int, val changed: Int)

class ImportSms @Inject constructor(
    private val transactions: TransactionRepo,
    private val categories: CategoryRepo,
    private val sms: SmsRepo,
    private val recordTransfer: RecordTransfer,
    private val remember: RememberSms
) {
    suspend operator fun invoke(
        request: SmsImportRequest,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): SmsImportResult = sms.atomically {
        // Looked up again here, so an entry added while the review was open is not added twice.
        val fresh = SmsMatcher.review(
            request.messages, sms.records(), transactions.all(), request.payees, sms.rules(), request.today, zone
        ).rows
        val freshByKey = fresh.associateBy { it.messages.first().key }
        val shown = request.shown.associateBy { it.key }
        fun partner(row: SmsRow, rows: List<SmsRow>) = row.transferWith?.let { rows[it].messages.first().key }
        fun unchanged(key: String): Boolean {
            val before = shown[key]?.row ?: return false
            val after = freshByKey[key] ?: return false
            return before.group == after.group && before.existing?.id == after.existing?.id &&
                partner(before, request.shown.map { it.row }) == partner(after, fresh)
        }
        val wanted = request.add + request.link
        val changed = wanted.count { !unchanged(it) }
        val done = mutableSetOf<String>()
        var added = 0
        var matched = 0

        suspend fun note(key: String, txnId: Long, status: SmsStatus) {
            freshByKey.getValue(key).messages.forEach { remember(request.originals.getValue(it.key), txnId, status) }
            done += key
        }

        request.link.filter(::unchanged).forEach { key ->
            val entry = shown.getValue(key).row.existing ?: return@forEach
            note(key, entry.id, SmsStatus.LINKED)
            matched++
        }

        request.add.filter(::unchanged).forEachIndexed { index, key ->
            if (key in done) return@forEachIndexed
            val item = shown.getValue(key)
            val choice = item.choice
            if (!choice.complete) return@forEachIndexed
            val amount = choice.amount ?: return@forEachIndexed
            val original = request.originals.getValue(key)
            val at = timeOn(choice.date, original.receivedAt ?: now, zone)
            // Each entry gets its own createdAt: a shared one with the same time would read as a split.
            val created = now + index
            val other = item.row.transferWith?.let { request.shown[it] }
            if (other != null && other.key in request.add && isTransfer(choice, other.choice)) {
                if (!unchanged(other.key)) return@forEachIndexed
                val (out, into) = if (choice.isDebit) item to other else other to item
                val ids = recordTransfer(
                    out.choice.accountId!!, into.choice.accountId!!, amount, at, out.choice.name, created
                )
                note(out.key, ids[0], SmsStatus.IMPORTED)
                note(into.key, ids[1], SmsStatus.IMPORTED)
                added++
                return@forEachIndexed
            }
            val id = transactions.save(
                TransactionEntity(
                    amount = amount, type = choice.type, transactedAt = at, createdAt = created, updatedAt = created,
                    categoryId = categoryFor(choice),
                    payeeId = choice.payeeId.takeIf { choice.needsPerson },
                    // A due moves no money, so it has no account.
                    accountId = choice.accountId.takeIf { choice.type != TxnType.DUE_TO },
                    note = choice.name.trim().ifEmpty { null }, receiptUri = null
                )
            )
            note(key, id, SmsStatus.IMPORTED)
            remember.learn(
                original,
                accountId = choice.accountId,
                name = choice.name.trim().ifEmpty { null },
                categoryId = choice.categoryId.takeIf { key in request.edited && choice.hasCategory },
                payeeId = choice.payeeId.takeIf { choice.needsPerson }
            )
            added++
        }
        SmsImportResult(added, matched, changed)
    }

    private suspend fun categoryFor(choice: SmsChoice): Long {
        val kind = if (choice.type == TxnType.INCOME || choice.type == TxnType.SETTLEMENT_FROM) TxnType.INCOME
        else TxnType.EXPENSE
        val picked = categories.observeAll().first()
            .firstOrNull { it.id == choice.categoryId && it.txnType == kind && !it.isDeleted }
        return picked?.id ?: categories.defaultCategoryId(kind) ?: error("No default category")
    }

    private fun timeOn(date: LocalDate, keep: Long, zone: ZoneId): Long =
        date.atTime(Instant.ofEpochMilli(keep).atZone(zone).toLocalTime()).atZone(zone).toInstant().toEpochMilli()
}
