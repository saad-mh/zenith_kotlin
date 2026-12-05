package com.saadm.zenith.domain.usecase

import com.saadm.zenith.data.entity.PayeeEntity
import com.saadm.zenith.data.entity.SmsRecordEntity
import com.saadm.zenith.data.entity.SmsRuleEntity
import com.saadm.zenith.data.entity.SmsStatus
import com.saadm.zenith.domain.repository.PayeeRepo
import com.saadm.zenith.domain.repository.SmsRepo
import com.saadm.zenith.domain.repository.TransactionRepo
import com.saadm.zenith.domain.sms.SmsDrop
import com.saadm.zenith.domain.sms.SmsMatcher
import com.saadm.zenith.domain.sms.SmsMessage
import com.saadm.zenith.domain.sms.SmsParser
import com.saadm.zenith.domain.sms.SmsResult
import com.saadm.zenith.domain.sms.SmsRow
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

/** What came of one shared or pasted message. */
sealed interface SharedSms {
    data class NotAPayment(val reason: SmsDrop) : SharedSms

    /** [row] is null when the message was dealt with before. */
    data class Payment(val message: SmsMessage, val row: SmsRow?) : SharedSms
}

class CheckSharedSms @Inject constructor(
    private val transactions: TransactionRepo,
    private val payees: PayeeRepo,
    private val sms: SmsRepo
) {
    suspend operator fun invoke(text: String, today: LocalDate): SharedSms {
        // Longer than any bank message. Anything past this was not one.
        val body = text.take(MAX_LENGTH)
        val txn = when (val result = SmsParser.parse(body)) {
            is SmsResult.Dropped -> return SharedSms.NotAPayment(result.reason)
            is SmsResult.Read -> result.txn
        }
        val message = SmsMessage(SmsMatcher.textHash(body), txn)
        val people = payees.observeAllActive().first()
            .map { PayeeEntity(it.id, it.name, it.avatarUri, it.phone, it.upiId, it.createdAt) }
        val review = SmsMatcher.review(
            listOf(message), sms.records(), transactions.observeAllActive().first(), people, sms.rules(), today
        )
        return SharedSms.Payment(message, review.rows.singleOrNull())
    }

    private companion object {
        const val MAX_LENGTH = 2_000
    }
}

/** Notes what was done with a message, so it is not offered again and the next one fills itself in. */
class RememberSms @Inject constructor(private val sms: SmsRepo) {

    suspend operator fun invoke(message: SmsMessage, txnId: Long?, status: SmsStatus) = sms.remember(
        listOf(
            SmsRecordEntity(
                textHash = message.textHash,
                receivedAt = message.receivedAt,
                sender = message.sender,
                refNo = message.txn.refNo,
                amount = message.txn.amount,
                isDebit = message.txn.isDebit,
                txnId = txnId,
                status = status
            )
        )
    )

    /** Keeps the user's choices under the message's account digits and counterparty. Blanks keep what was known. */
    suspend fun learn(message: SmsMessage, accountId: Long?, name: String?, categoryId: Long?, payeeId: Long?) {
        val known = sms.rules().associateBy { it.key }
        fun rule(key: String) = known[key.trim().lowercase()] ?: SmsRuleEntity(key)
        val digits = message.txn.account
        if (digits != null && accountId != null) sms.saveRule(rule(digits).copy(accountId = accountId))
        val counterparty = message.txn.counterparty ?: return
        val old = rule(counterparty)
        sms.saveRule(
            old.copy(
                name = name ?: old.name,
                categoryId = categoryId ?: old.categoryId,
                payeeId = payeeId ?: old.payeeId
            )
        )
    }
}
