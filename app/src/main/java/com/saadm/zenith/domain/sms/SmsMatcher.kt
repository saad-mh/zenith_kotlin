package com.saadm.zenith.domain.sms

import com.saadm.zenith.data.entity.PayeeEntity
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.data.entity.TxnType
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** One read message. [sender] and [receivedAt] are null for a pasted or shared one. */
data class SmsMessage(val textHash: String, val txn: SmsTxn, val sender: String? = null, val receivedAt: Long? = null)

/** A message that was imported, linked or ignored before. [txnId] is the ledger entry it stands for. */
data class SmsRecord(
    val textHash: String,
    val receivedAt: Long? = null,
    val sender: String? = null,
    val refNo: String? = null,
    val amount: Long? = null,
    val isDebit: Boolean? = null,
    val txnId: Long? = null,
)

/** What the user once chose for a counterparty or for account digits, held under [key]. */
data class SmsRule(
    val key: String,
    val name: String? = null,
    val payeeId: Long? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null,
)

enum class SmsGroup { NEW, POSSIBLE_DUPLICATE, NEEDS_LOOK, IN_LEDGER }

/** One line of the review screen. */
data class SmsRow(
    /** More than one when messages with the same reference were merged. */
    val messages: List<SmsMessage>,
    val txn: SmsTxn,
    val accountId: Long?,
    val group: SmsGroup,
    /** The ledger entry this row is, or resembles. */
    val existing: TransactionEntity? = null,
    /** Index of an earlier row that looks like a second message about the same payment. */
    val sameAs: Int? = null,
    /** Index of the row that is the other side of a transfer between the user's accounts. */
    val transferWith: Int? = null,
) {
    val selectedByDefault: Boolean get() = group == SmsGroup.NEW
}

/** [seen] holds messages dealt with before, for the "show ignored and imported" switch. */
data class SmsReview(val rows: List<SmsRow>, val seen: List<SmsMessage>)

/** Sorts read messages into the review groups. The rules are in docs/sms-import/PLAN.md, sections 3 and 4. */
object SmsMatcher {

    private const val TWIN_WINDOW = 10 * 60 * 1000L
    // shortcut: a card bill payment confirmed later than this is not suggested as a transfer; widen if real ones are.
    private const val TRANSFER_WINDOW = 60 * 60 * 1000L
    private const val DAYS_APART = 2L

    /** A stable id for a message's text, ignoring case and spacing. The text itself is never kept. */
    fun textHash(body: String): String {
        val normal = body.trim().lowercase().replace(Regex("\\s+"), " ")
        return MessageDigest.getInstance("SHA-256").digest(normal.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    fun review(
        messages: List<SmsMessage>,
        records: List<SmsRecord>,
        ledger: List<TransactionEntity>,
        payees: List<PayeeEntity>,
        rules: List<SmsRule>,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): SmsReview {
        val (seen, fresh) = messages.sortedBy { it.receivedAt ?: Long.MAX_VALUE }.partition { seenBefore(it, records) }
        val ruleFor = rules.associateBy { it.key.lowercase() }
        val rows = merge(fresh.distinctBy { it.textHash to it.receivedAt }).map { (group, txn) ->
            SmsRow(
                messages = group,
                txn = txn,
                accountId = txn.account?.let { ruleFor[it]?.accountId },
                group = when {
                    txn.needsLook -> SmsGroup.NEEDS_LOOK
                    txn.isRefund -> SmsGroup.POSSIBLE_DUPLICATE
                    else -> SmsGroup.NEW
                },
            )
        }.toMutableList()
        markSecondReports(rows, records)
        matchLedger(rows, records, ledger, payees, ruleFor, today, zone)
        suggestTransfers(rows)
        return SmsReview(rows, seen)
    }

    private fun seenBefore(message: SmsMessage, records: List<SmsRecord>) = records.any { record ->
        val sameText = record.textHash == message.textHash &&
            (record.receivedAt == null || message.receivedAt == null || record.receivedAt == message.receivedAt)
        val sameReference = message.txn.refNo != null && record.refNo == message.txn.refNo &&
            record.amount == message.txn.amount && record.isDebit == message.txn.isDebit
        sameText || sameReference
    }

    /** Messages sharing a reference, amount and direction are one payment; later ones fill in blanks. */
    private fun merge(messages: List<SmsMessage>): List<Pair<List<SmsMessage>, SmsTxn>> =
        messages.withIndex()
            .groupBy { (index, it) ->
                val txn = it.txn
                if (txn.refNo == null || txn.needsLook) index else Triple(txn.refNo, txn.amount, txn.isDebit)
            }
            .values
            .map { indexed ->
                val group = indexed.map { it.value }
                group to group.map { it.txn }.reduce { a, b ->
                    a.copy(
                        account = a.account ?: b.account,
                        counterparty = a.counterparty ?: b.counterparty,
                        date = a.date ?: b.date,
                        isRefund = a.isRefund || b.isRefund,
                    )
                }
            }

    /** Two senders, the same money, minutes apart and no shared reference: probably one payment. */
    private fun markSecondReports(rows: MutableList<SmsRow>, records: List<SmsRecord>) {
        val paired = mutableSetOf<Int>()
        rows.indices.forEach { later ->
            val row = rows[later]
            if (row.txn.needsLook) return@forEach
            val earlier = (0 until later).firstOrNull { index ->
                val other = rows[index]
                index !in paired && other.sameAs == null &&
                    other.txn.amount == row.txn.amount && other.txn.isDebit == row.txn.isDebit &&
                    other.messages.any { a -> row.messages.any { b -> twins(a.sender, a.receivedAt, b) } }
            }
            val reportedBefore = records.any { record ->
                record.amount == row.txn.amount && record.isDebit == row.txn.isDebit &&
                    row.messages.any { twins(record.sender, record.receivedAt, it) }
            }
            if (earlier != null) paired += earlier
            if (earlier != null || reportedBefore) {
                rows[later] = row.copy(group = SmsGroup.POSSIBLE_DUPLICATE, sameAs = earlier)
            }
        }
    }

    private fun twins(sender: String?, at: Long?, message: SmsMessage): Boolean =
        sender != null && message.sender != null && senderName(sender) != senderName(message.sender) &&
            at != null && message.receivedAt != null && abs(at - message.receivedAt) <= TWIN_WINDOW

    // "VM-TESTBK-S" and "AD-TESTBK" are one bank: the parts around the name only describe the route.
    private fun senderName(sender: String) = sender.uppercase().split('-').maxBy { it.length }

    private data class Candidate(val row: Int, val entry: TransactionEntity, val days: Long, val agrees: Boolean, val gap: Long)

    private fun matchLedger(
        rows: MutableList<SmsRow>,
        records: List<SmsRecord>,
        ledger: List<TransactionEntity>,
        payees: List<PayeeEntity>,
        ruleFor: Map<String, SmsRule>,
        today: LocalDate,
        zone: ZoneId,
    ) {
        val splitStamps = ledger.filter { it.type == TxnType.EXPENSE }.map { it.createdAt to it.transactedAt }.toSet()
        val taken = records.mapNotNull { it.txnId }.toSet()
        val open = ledger.filter {
            !it.isDeleted && it.id !in taken &&
                !(it.type == TxnType.DUE_TO && (it.createdAt to it.transactedAt) in splitStamps)
        }
        val payeeById = payees.associateBy { it.id }
        fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

        val candidates = rows.flatMapIndexed { index, row ->
            // A second report must not use up the entry that belongs to the first one.
            if (row.txn.needsLook || row.sameAs != null) return@flatMapIndexed emptyList()
            val received = row.messages.firstNotNullOfOrNull { it.receivedAt }
            val date = row.txn.date ?: received?.let(::day) ?: today
            open.filter { entry ->
                entry.amount == row.txn.amount &&
                    compatible(row.txn.isDebit == true, entry.type) &&
                    (row.accountId == null || entry.accountId == null || row.accountId == entry.accountId)
            }.mapNotNull { entry ->
                val days = abs(ChronoUnit.DAYS.between(date, day(entry.transactedAt)))
                if (days > DAYS_APART) return@mapNotNull null
                val accountAgrees = row.accountId != null && row.accountId == entry.accountId
                val nameAgrees = counterpartyAgrees(row.txn.counterparty, entry, payeeById[entry.payeeId], ruleFor)
                Candidate(index, entry, days, accountAgrees || nameAgrees, abs(entry.transactedAt - (received ?: entry.transactedAt)))
            }
        }

        val matched = assign(candidates.sortedWith(compareBy<Candidate> { it.days }.thenBy { !it.agrees }.thenBy { it.gap }))
        val count = candidates.groupingBy { it.row }.eachCount()
        matched.forEach { (index, match) ->
            val sure = count[index] == 1 && match.days == 0L && match.agrees && match.entry.type != TxnType.DUE_TO
            rows[index] = rows[index].copy(
                group = if (sure) SmsGroup.IN_LEDGER else SmsGroup.POSSIBLE_DUPLICATE,
                existing = match.entry,
            )
        }
    }

    /**
     * One entry for one message. Closest pairs go first; a message left without one then asks others to
     * move over, so that none is offered as new while an entry that fits it is still free.
     */
    private fun assign(sorted: List<Candidate>): Map<Int, Candidate> {
        val byRow = mutableMapOf<Int, Candidate>()
        val byEntry = mutableMapOf<Long, Int>()
        fun take(candidate: Candidate) {
            byRow[candidate.row] = candidate
            byEntry[candidate.entry.id] = candidate.row
        }
        sorted.forEach { if (it.row !in byRow && it.entry.id !in byEntry) take(it) }
        val choices = sorted.groupBy { it.row }
        fun place(row: Int, tried: MutableSet<Long>): Boolean = choices.getValue(row).any { candidate ->
            if (!tried.add(candidate.entry.id)) return@any false
            val holder = byEntry[candidate.entry.id]
            (holder == null || place(holder, tried)).also { if (it) take(candidate) }
        }
        choices.keys.filter { it !in byRow }.forEach { place(it, mutableSetOf()) }
        return byRow
    }

    private fun compatible(isDebit: Boolean, type: TxnType): Boolean = when (type) {
        TxnType.EXPENSE, TxnType.SETTLEMENT_TO, TxnType.TRANSFER_OUT, TxnType.DUE_TO -> isDebit
        TxnType.INCOME, TxnType.SETTLEMENT_FROM, TxnType.TRANSFER_IN -> !isDebit
        TxnType.DUE_FROM -> false
    }

    private fun counterpartyAgrees(
        counterparty: String?,
        entry: TransactionEntity,
        payee: PayeeEntity?,
        ruleFor: Map<String, SmsRule>,
    ): Boolean {
        if (counterparty == null) return false
        val rule = ruleFor[counterparty.lowercase()]
        fun same(other: String?) = other != null && other.trim().equals(counterparty, ignoreCase = true)
        return (rule?.payeeId != null && rule.payeeId == entry.payeeId) ||
            same(payee?.name) || same(payee?.upiId) || same(entry.note) ||
            (rule?.name != null && rule.name.equals(entry.note?.trim(), ignoreCase = true))
    }

    /**
     * Money leaving one of the user's accounts and the same sum reaching another soon after. If one side
     * is surely a saved transfer, the other side links to that transfer's other row.
     */
    private fun suggestTransfers(rows: MutableList<SmsRow>) {
        fun free(row: SmsRow) = !row.txn.needsLook && !row.txn.isRefund && row.sameAs == null && row.transferWith == null
        rows.indices.forEach { out ->
            val debit = rows[out]
            if (!free(debit) || debit.txn.isDebit != true) return@forEach
            val into = rows.indices
                .filter { index ->
                    val credit = rows[index]
                    free(credit) && credit.txn.isDebit == false && credit.txn.amount == debit.txn.amount &&
                        differentAccounts(debit, credit) && gap(debit, credit) <= TRANSFER_WINDOW &&
                        fitsOneTransfer(debit.existing, credit.existing)
                }
                .minByOrNull { gap(debit, rows[it]) } ?: return@forEach
            val credit = rows[into]
            val alreadySaved = debit.existing != null &&
                (debit.group == SmsGroup.IN_LEDGER || credit.group == SmsGroup.IN_LEDGER)
            fun linked(row: SmsRow, with: Int) =
                row.copy(transferWith = with, group = if (alreadySaved) SmsGroup.IN_LEDGER else row.group)
            rows[out] = linked(debit, into)
            rows[into] = linked(credit, out)
        }
    }

    private fun differentAccounts(a: SmsRow, b: SmsRow): Boolean =
        if (a.accountId != null && b.accountId != null) a.accountId != b.accountId
        else a.txn.account != null && b.txn.account != null && a.txn.account != b.txn.account

    private fun gap(a: SmsRow, b: SmsRow): Long {
        val first = a.messages.firstNotNullOfOrNull { it.receivedAt }
        val second = b.messages.firstNotNullOfOrNull { it.receivedAt }
        if (first != null && second != null) return abs(first - second)
        return if (a.txn.date != null && a.txn.date == b.txn.date) 0 else Long.MAX_VALUE
    }

    /** Neither side is saved yet, or they are saved as the two rows of one transfer. */
    private fun fitsOneTransfer(out: TransactionEntity?, into: TransactionEntity?): Boolean {
        if (out == null || into == null) return out == null && into == null
        return out.type == TxnType.TRANSFER_OUT && into.type == TxnType.TRANSFER_IN &&
            out.createdAt == into.createdAt && out.transactedAt == into.transactedAt
    }
}
