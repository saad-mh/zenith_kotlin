package com.saadm.zenith.ui.sms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saadm.zenith.data.entity.AccountBalance
import com.saadm.zenith.data.entity.PayeeEntity
import com.saadm.zenith.data.entity.SmsStatus
import com.saadm.zenith.data.preferences.AppPreferencesStore
import com.saadm.zenith.domain.model.MonthPeriods
import com.saadm.zenith.domain.repository.AccountRepo
import com.saadm.zenith.domain.repository.CategoryRepo
import com.saadm.zenith.domain.repository.PayeeRepo
import com.saadm.zenith.domain.repository.SmsRepo
import com.saadm.zenith.domain.repository.TransactionRepo
import com.saadm.zenith.domain.sms.SmsChoice
import com.saadm.zenith.domain.sms.SmsGroup
import com.saadm.zenith.domain.sms.SmsItem
import com.saadm.zenith.domain.sms.SmsMessage
import com.saadm.zenith.domain.sms.key
import com.saadm.zenith.domain.usecase.ImportSms
import com.saadm.zenith.domain.usecase.RememberSms
import com.saadm.zenith.domain.usecase.ScanSms
import com.saadm.zenith.domain.usecase.SmsImportRequest
import com.saadm.zenith.domain.usecase.SmsImportResult
import com.saadm.zenith.domain.usecase.SmsScan
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class SmsRange(val label: String) { SinceLast("Since last import"), ThisMonth("This month"), Custom("Custom") }

data class SmsImportState(
    val range: SmsRange = SmsRange.ThisMonth,
    val from: LocalDate = LocalDate.now().withDayOfMonth(1),
    val to: LocalDate = LocalDate.now(),
    /** When the newest imported or matched message arrived. */
    val lastImport: Long? = null,
    val busy: Boolean = false,
    /** True once a scan has run, even one that found nothing. */
    val scanned: Boolean = false,
    val board: SmsBoard = SmsBoard(),
    val texts: Map<String, String> = emptyMap(),
    /** Keys of messages whose amount or direction could not be read. */
    val unread: Set<String> = emptySet(),
    val accounts: List<AccountBalance> = emptyList(),
    val context: SmsContext = SmsContext(),
    /** Rows the user ticked or unticked. Others start ticked when new. */
    val ticks: Map<String, Boolean> = emptyMap(),
    /** Rows the user says are the entry shown beside them. */
    val same: Set<String> = emptySet(),
    val notice: String? = null,
    /** Earlier imports still uncategorised that could now be filed. */
    val untagged: Int = 0
) {
    fun canAdd(item: SmsItem): Boolean =
        item.row.group != SmsGroup.IN_LEDGER && item.row.group != SmsGroup.NEEDS_LOOK && item.choice.complete

    val adding: Set<String>
        get() = board.items
            .filter { canAdd(it) && it.key !in same && (ticks[it.key] ?: it.row.selectedByDefault) }
            .map { it.key }.toSet()

    /** Marked by the user, plus those already certain. */
    val linking: Set<String>
        get() = board.items
            .filter { it.row.existing != null && (it.row.group == SmsGroup.IN_LEDGER || it.key in same) }
            .map { it.key }.toSet()
}

@HiltViewModel
class SmsImportViewModel @Inject constructor(
    private val scanSms: ScanSms,
    private val importSms: ImportSms,
    private val rememberSms: RememberSms,
    private val sms: SmsRepo,
    private val transactions: TransactionRepo,
    private val payees: PayeeRepo,
    private val categories: CategoryRepo,
    private val accounts: AccountRepo,
    private val preferences: AppPreferencesStore
) : ViewModel() {

    val today: LocalDate = LocalDate.now()

    private val _state = MutableStateFlow(SmsImportState())
    val state: StateFlow<SmsImportState> = _state.asStateFlow()

    private var read = SmsScan(emptyList(), emptyMap())
    private val edits = mutableMapOf<String, SmsChoice>()

    init {
        viewModelScope.launch {
            refresh()
            if (_state.value.lastImport != null) _state.update { it.copy(range = SmsRange.SinceLast) }
        }
    }

    fun setRange(range: SmsRange) = _state.update { it.copy(range = range) }

    fun setFrom(date: LocalDate) = _state.update { it.copy(from = date, to = maxOf(date, it.to)) }

    fun setTo(date: LocalDate) = _state.update { it.copy(to = date, from = minOf(date, it.from)) }

    fun scan(zone: ZoneId = ZoneId.systemDefault()) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, notice = null) }
        attempt("The messages could not be read.") {
            val chosen = _state.value
            fun start(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val (from, until) = when (chosen.range) {
                SmsRange.SinceLast -> (chosen.lastImport ?: 0L) + 1 to Long.MAX_VALUE
                SmsRange.ThisMonth -> {
                    val startDay = preferences.preferencesFlow.first().monthStartDay
                    MonthPeriods.containing(today, startDay, zone).startMillis to Long.MAX_VALUE
                }
                SmsRange.Custom -> start(chosen.from) to start(chosen.to.plusDays(1))
            }
            read = scanSms(from, until, zone)
            edits.clear()
            val unread = read.messages.filter { it.txn.needsLook }.map { it.key }.toSet()
            _state.update {
                it.copy(scanned = true, texts = read.texts, unread = unread, ticks = emptyMap(), same = emptySet())
            }
            refresh()
        }
    }

    fun tick(key: String, on: Boolean) = _state.update { it.copy(ticks = it.ticks + (key to on), same = it.same - key) }

    fun samePayment(key: String) = _state.update { it.copy(same = it.same + key) }

    /**
     * Keeps the user's corrections. An account applies to every message naming the same digits; with
     * [allAlike] the name, kind, category and person apply to every one from the same counterparty.
     */
    fun edit(item: SmsItem, choice: SmsChoice, allAlike: Boolean) {
        val digits = item.row.txn.account
        val counterparty = item.row.txn.counterparty
        _state.value.board.items.forEach { other ->
            if (other.key == item.key) return@forEach
            var next = other.choice
            if (digits != null && other.row.txn.account == digits && choice.accountId != item.choice.accountId) {
                next = next.copy(accountId = choice.accountId)
            }
            if (allAlike && counterparty != null && other.row.txn.counterparty == counterparty &&
                other.choice.isDebit == choice.isDebit
            ) {
                next = next.copy(
                    name = choice.name, type = choice.type, categoryId = choice.categoryId, payeeId = choice.payeeId
                )
            }
            if (next != other.choice) edits[other.key] = next
        }
        edits[item.key] = choice
        _state.update { it.copy(ticks = it.ticks - item.key, same = it.same - item.key) }
        attempt("That change could not be applied.") { refresh() }
    }

    fun ignore(item: SmsItem) = attempt("That message could not be ignored.") {
        val originals = originals()
        item.row.messages.forEach { rememberSms(originals.getValue(it.key), null, SmsStatus.IGNORED) }
        refresh()
    }

    fun offerAgain(message: SmsMessage) = attempt("That message could not be brought back.") {
        sms.forget(message.textHash, message.receivedAt)
        refresh()
    }

    fun tagEarlier() = attempt("The categories could not be changed.") {
        val count = sms.atomically {
            val changed = retagged(sms.records(), transactions.all(), categories.observeAll().first())
            val now = System.currentTimeMillis()
            transactions.saveAll(changed.map { it.copy(updatedAt = now) })
            changed.size
        }
        _state.update { it.copy(notice = "Categorised $count earlier imports.") }
        refresh()
    }

    fun import() {
        val now = _state.value
        if (now.busy) return
        _state.update { it.copy(busy = true, notice = null) }
        attempt("Nothing was imported.") {
            val result = importSms(
                SmsImportRequest(
                    shown = now.board.items,
                    messages = now.board.messages,
                    originals = originals(),
                    add = now.adding,
                    link = now.linking,
                    edited = edits.keys.toSet(),
                    payees = now.context.payees,
                    today = today
                )
            )
            _state.update { it.copy(ticks = emptyMap(), same = emptySet(), notice = describe(result)) }
            refresh()
        }
    }

    private fun describe(result: SmsImportResult): String = buildString {
        append("Added ${result.added}, matched ${result.matched}.")
        if (result.changed > 0) append(" ${result.changed} changed since you looked and are still here.")
    }

    private fun originals() = read.messages.associateBy { it.key }

    private fun attempt(failure: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                _state.update { it.copy(busy = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, notice = failure) }
            }
        }
    }

    private suspend fun refresh() {
        val stored = preferences.preferencesFlow.first()
        val records = sms.records()
        val context = SmsContext(
            records = records,
            ledger = transactions.all(),
            payees = payees.observeAllActive().first()
                .map { PayeeEntity(it.id, it.name, it.avatarUri, it.phone, it.upiId, it.createdAt) },
            rules = sms.rules(),
            categories = categories.observeAll().first(),
            defaultExpense = stored.defaultExpenseCategory,
            defaultIncome = stored.defaultIncomeCategory
        )
        val board = smsBoard(read.messages, edits, context, today)
        val balances = accounts.observeBalances().first()
        _state.update {
            it.copy(
                board = board,
                context = context,
                accounts = balances,
                untagged = retagged(records, context.ledger, context.categories).size,
                lastImport = records.filter { r -> r.status != SmsStatus.IGNORED }.mapNotNull { r -> r.receivedAt }.maxOrNull()
            )
        }
    }
}
