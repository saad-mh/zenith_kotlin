package com.saadm.zenith.ui.sms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saadm.zenith.data.entity.SmsStatus
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.repository.PayeeRepo
import com.saadm.zenith.domain.repository.SmsRepo
import com.saadm.zenith.domain.sms.SmsDrop
import com.saadm.zenith.domain.sms.SmsGroup
import com.saadm.zenith.domain.sms.SmsMessage
import com.saadm.zenith.domain.usecase.CheckSharedSms
import com.saadm.zenith.domain.usecase.RememberSms
import com.saadm.zenith.domain.usecase.SharedSms
import com.saadm.zenith.ui.common.toLocalDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/** What has to be asked or said before, or instead of, the add screen. */
sealed interface SmsQuestion {
    data class Nothing(val why: String) : SmsQuestion
    data class Seen(val message: SmsMessage) : SmsQuestion

    /** [sure] means the ledger entry is taken to be this payment; otherwise the user is asked. */
    data class Matches(val message: SmsMessage, val entry: TransactionEntity, val sure: Boolean) : SmsQuestion {
        val entryLine: String
            get() = listOfNotNull(
                MoneyFormatter.format(entry.amount).text,
                entry.transactedAt.toLocalDate().format(DAY),
                entry.note?.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
    }

    /** The message is ready for the add screen. */
    data object Add : SmsQuestion

    private companion object {
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    }
}

@HiltViewModel
class SharedSmsViewModel @Inject constructor(
    private val checkSms: CheckSharedSms,
    private val rememberSms: RememberSms,
    private val sms: SmsRepo,
    private val payees: PayeeRepo,
    private val handoff: SmsHandoff
) : ViewModel() {

    private val _question = MutableStateFlow<SmsQuestion?>(null)
    val question: StateFlow<SmsQuestion?> = _question.asStateFlow()

    fun check(text: String) {
        if (text.isBlank()) {
            _question.value = SmsQuestion.Nothing("Copy a bank message first, then try again.")
            return
        }
        viewModelScope.launch {
            when (val result = checkSms(text, LocalDate.now())) {
                is SharedSms.NotAPayment -> _question.value = SmsQuestion.Nothing(explain(result.reason))
                is SharedSms.Payment -> {
                    val row = result.row
                    val entry = row?.existing
                    when {
                        row == null -> _question.value = SmsQuestion.Seen(result.message)
                        entry != null ->
                            _question.value = SmsQuestion.Matches(result.message, entry, row.group == SmsGroup.IN_LEDGER)
                        else -> add(result.message)
                    }
                }
            }
        }
    }

    /** Takes the message on to the add screen. */
    fun add(message: SmsMessage) {
        viewModelScope.launch {
            val form = prefill(message, sms.rules(), payees.observeAllActive().first(), LocalDate.now())
            handoff.give(PendingSms(message, form))
            _question.value = SmsQuestion.Add
        }
    }

    /** The message and the entry are one payment: nothing is added, and the message is not offered again. */
    fun link(question: SmsQuestion.Matches) {
        _question.value = null
        viewModelScope.launch { rememberSms(question.message, question.entry.id, SmsStatus.LINKED) }
    }

    fun close() {
        _question.value = null
    }

    private fun explain(reason: SmsDrop): String = when (reason) {
        SmsDrop.OTP -> "This is a one-time password, not a payment."
        SmsDrop.FAILED -> "This payment did not go through."
        SmsDrop.REQUEST -> "This asks for money. Nothing was paid."
        SmsDrop.NOT_YET -> "This is about a payment that has not happened yet."
        SmsDrop.OFFER -> "This is an offer, not a payment."
        SmsDrop.WALLET -> "This is from a wallet or app, not a bank account or card."
        SmsDrop.PERSONAL_SENDER, SmsDrop.NOT_A_TRANSACTION -> "No bank payment was found in this text."
    }
}
