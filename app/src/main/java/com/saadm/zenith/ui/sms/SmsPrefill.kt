package com.saadm.zenith.ui.sms

import com.saadm.zenith.data.entity.SmsRuleEntity
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.model.Payee
import com.saadm.zenith.domain.sms.SmsMessage
import com.saadm.zenith.ui.add.AddForm
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** A message on its way to the add screen. */
data class PendingSms(val message: SmsMessage, val form: AddForm)

/** Carries it there. Held in memory only, so message details are never written into saved state. */
@Singleton
class SmsHandoff @Inject constructor() {
    private var pending: PendingSms? = null

    fun give(sms: PendingSms) {
        pending = sms
    }

    fun take(): PendingSms? = pending.also { pending = null }
}

/** The add form as far as the message, and what was chosen for its like before, can fill it. */
fun prefill(message: SmsMessage, rules: List<SmsRuleEntity>, payees: List<Payee>, today: LocalDate): AddForm {
    val txn = message.txn
    val byKey = rules.associateBy { it.key }
    val counterparty = txn.counterparty
    val known = counterparty?.let { byKey[it.lowercase()] }
    val person = payees.firstOrNull {
        it.id == known?.payeeId || it.upiId.equals(counterparty, ignoreCase = true) && counterparty != null
    }
    return AddForm(
        date = txn.date ?: today,
        type = if (txn.isDebit == false) TxnType.INCOME else TxnType.EXPENSE,
        amount = txn.amount?.let(MoneyFormatter::plain).orEmpty(),
        accountId = txn.account?.let { byKey[it]?.accountId },
        payeeId = person?.id,
        text = known?.name ?: person?.name ?: counterparty.orEmpty(),
        categoryId = known?.categoryId,
        categoryPicked = known?.categoryId != null
    )
}
