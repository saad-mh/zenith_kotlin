package com.saadm.zenith.domain.sms

import com.saadm.zenith.data.entity.PayeeEntity
import com.saadm.zenith.data.entity.SmsRecordEntity
import com.saadm.zenith.data.entity.SmsRuleEntity
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.data.entity.TxnType
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmsMatcherTest {

    private val today = LocalDate.of(2026, 12, 5)
    private val noon = today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val minute = 60_000L
    private val day = 24 * 60 * minute

    private fun sms(
        id: String,
        isDebit: Boolean? = true,
        amount: Long? = 2000,
        account: String? = null,
        counterparty: String? = null,
        ref: String? = null,
        sender: String? = "VM-BANKA",
        at: Long? = noon,
        refund: Boolean = false,
    ) = SmsMessage(id, SmsTxn(amount, isDebit, account, counterparty, ref, today, refund), sender, at)

    private fun entry(
        id: Long,
        type: TxnType = TxnType.EXPENSE,
        amount: Long = 2000,
        at: Long = noon,
        account: Long? = null,
        payee: Long? = null,
        note: String? = null,
        created: Long = id,
    ) = TransactionEntity(id, amount, type, at, created, created, 1, payee, account, note, null)

    private val ravi = PayeeEntity(7, "Ravi Kumar", null, null, "ravi@testaxis", 0)
    private val rules = listOf(SmsRuleEntity("1111", accountId = 1), SmsRuleEntity("2222", accountId = 2))

    private fun review(
        vararg messages: SmsMessage,
        ledger: List<TransactionEntity> = emptyList(),
        records: List<SmsRecordEntity> = emptyList(),
        rules: List<SmsRuleEntity> = this.rules,
    ) = SmsMatcher.review(messages.toList(), records, ledger, listOf(ravi), rules, today, ZoneOffset.UTC)

    private fun SmsReview.groups() = rows.map { it.group }

    @Test
    fun textHashIgnoresCaseAndSpacing() {
        assertEquals(SmsMatcher.textHash("Rs 5  paid\nto X"), SmsMatcher.textHash(" rs 5 paid to x "))
    }

    @Test
    fun aRememberedMessageIsNotOfferedAgain() {
        val records = listOf(SmsRecordEntity("a", noon), SmsRecordEntity("pasted"))
        val result = review(sms("a"), sms("pasted", at = noon + day), sms("a", at = noon + day), records = records)
        assertEquals(listOf("a", "pasted"), result.seen.map { it.textHash })
        // The same words arriving at another time are a new payment.
        assertEquals(listOf(SmsGroup.NEW), result.groups())
    }

    @Test
    fun aRememberedReferenceCoversTheOtherSendersMessage() {
        val records = listOf(SmsRecordEntity("x", refNo = "999", amount = 2000, isDebit = true))
        assertEquals(1, review(sms("b", ref = "999"), records = records).seen.size)
        assertEquals(0, review(sms("b", ref = "999", isDebit = false), records = records).seen.size)
    }

    @Test
    fun oneReferenceMakesOneRow() {
        val result = review(sms("a", ref = "999"), sms("b", ref = "999", counterparty = "Ravi", sender = "VM-APP"))
        assertEquals(2, result.rows.single().messages.size)
        assertEquals("Ravi", result.rows.single().txn.counterparty)
    }

    @Test
    fun aSecondSenderMinutesLaterIsAPossibleDuplicate() {
        val result = review(sms("a"), sms("b", sender = "VM-APP", at = noon + 5 * minute))
        assertEquals(listOf(SmsGroup.NEW, SmsGroup.POSSIBLE_DUPLICATE), result.groups())
        assertEquals(0, result.rows[1].sameAs)
        // The same bank through another route, or later than ten minutes, is a second payment.
        assertEquals(listOf(SmsGroup.NEW, SmsGroup.NEW), review(sms("a"), sms("b", sender = "AD-BANKA-S")).groups())
        assertEquals(
            listOf(SmsGroup.NEW, SmsGroup.NEW),
            review(sms("a"), sms("b", sender = "VM-APP", at = noon + 11 * minute)).groups(),
        )
        val records = listOf(SmsRecordEntity("x", noon, "VM-APP", amount = 2000, isDebit = true))
        assertEquals(listOf(SmsGroup.POSSIBLE_DUPLICATE), review(sms("a"), records = records).groups())
    }

    @Test
    fun oneSureCandidateIsAlreadyInTheLedger() {
        val byAccount = review(sms("a", account = "1111"), ledger = listOf(entry(1, account = 1)))
        assertEquals(listOf(SmsGroup.IN_LEDGER), byAccount.groups())
        assertEquals(1L, byAccount.rows.single().existing?.id)
        val byPayee = review(sms("a", counterparty = "RAVI KUMAR"), ledger = listOf(entry(1, payee = 7)))
        assertEquals(listOf(SmsGroup.IN_LEDGER), byPayee.groups())
        val byUpi = review(sms("a", counterparty = "ravi@testaxis"), ledger = listOf(entry(1, payee = 7)))
        assertEquals(listOf(SmsGroup.IN_LEDGER), byUpi.groups())
        val byRule = review(
            sms("a", counterparty = "SHOP PVT"),
            ledger = listOf(entry(1, note = "Groceries")),
            rules = listOf(SmsRuleEntity("shop pvt", name = "Groceries")),
        )
        assertEquals(listOf(SmsGroup.IN_LEDGER), byRule.groups())
    }

    @Test
    fun anythingLessSureIsAPossibleDuplicate() {
        fun group(message: SmsMessage, vararg ledger: TransactionEntity) =
            review(message, ledger = ledger.toList()).rows.single().group
        val mine = sms("a", account = "1111")
        assertEquals(SmsGroup.POSSIBLE_DUPLICATE, group(sms("a"), entry(1)))
        assertEquals(SmsGroup.POSSIBLE_DUPLICATE, group(mine, entry(1, account = 1, at = noon - 2 * day)))
        assertEquals(SmsGroup.POSSIBLE_DUPLICATE, group(mine, entry(1, account = 1), entry(2, account = 1)))
        assertEquals(SmsGroup.POSSIBLE_DUPLICATE, group(mine, entry(1, TxnType.DUE_TO, account = 1)))
        assertEquals(SmsGroup.NEW, group(mine, entry(1, account = 1, at = noon - 3 * day)))
        assertEquals(SmsGroup.NEW, group(mine, entry(1, account = 2)))
        assertEquals(SmsGroup.NEW, group(mine, entry(1, TxnType.INCOME, account = 1)))
        assertEquals(SmsGroup.NEW, group(mine, entry(1, amount = 2001, account = 1)))
        assertEquals(SmsGroup.NEW, group(mine, entry(1, account = 1).copy(isDeleted = true)))
    }

    @Test
    fun aSplitIsComparedByItsExpenseOnly() {
        val split = listOf(entry(1, created = 5), entry(2, TxnType.DUE_TO, amount = 1000, payee = 7, created = 5))
        assertEquals(1L, review(sms("a"), ledger = split).rows.single().existing?.id)
        assertEquals(listOf(SmsGroup.NEW), review(sms("a", amount = 1000), ledger = split).groups())
    }

    @Test
    fun oneEntryMatchesOneMessage() {
        val result = review(sms("a", account = "1111"), sms("b", account = "1111"), ledger = listOf(entry(1, account = 1)))
        assertEquals(listOf(SmsGroup.IN_LEDGER, SmsGroup.NEW), result.groups())
        val linked = listOf(SmsRecordEntity("old", txnId = 1))
        assertEquals(listOf(SmsGroup.NEW), review(sms("a"), ledger = listOf(entry(1)), records = linked).groups())
    }

    @Test
    fun anEarlierPairMovesOverSoNeitherLooksNew() {
        // "a" fits both entries and prefers 1; "b" fits only 1, being on another account than 2.
        val result = review(
            sms("a"),
            sms("b", account = "1111", at = noon + minute),
            ledger = listOf(entry(1, account = 1), entry(2, account = 2)),
        )
        assertEquals(listOf(2L, 1L), result.rows.map { it.existing?.id })
    }

    @Test
    fun anUnreadFieldNeedsALookAndARefundIsNeverPreselected() {
        val result = review(sms("a", amount = null), sms("b", isDebit = false, refund = true))
        assertEquals(listOf(SmsGroup.NEEDS_LOOK, SmsGroup.POSSIBLE_DUPLICATE), result.groups())
    }

    @Test
    fun moneyBetweenOwnAccountsIsSuggestedAsATransfer() {
        val out = sms("a", account = "1111")
        val into = sms("b", isDebit = false, account = "2222", sender = "VM-BANKB", at = noon + minute)
        val result = review(out, into)
        assertEquals(listOf(1, 0), result.rows.map { it.transferWith })
        assertEquals(listOf(SmsGroup.NEW, SmsGroup.NEW), result.groups())
        assertNull(review(out, into.copy(txn = into.txn.copy(account = "1111"))).rows[0].transferWith)
        assertNull(review(out, into.copy(receivedAt = noon + 2 * 60 * minute)).rows[0].transferWith)
    }

    @Test
    fun theOtherSideOfASavedTransferLinksToIt() {
        val saved = listOf(
            entry(1, TxnType.TRANSFER_OUT, account = 1, created = 5),
            entry(2, TxnType.TRANSFER_IN, created = 5),
        )
        val result = review(
            sms("a", account = "1111"),
            sms("b", isDebit = false, account = "3333", sender = "VM-BANKB", at = noon + minute),
            ledger = saved,
        )
        assertEquals(listOf(SmsGroup.IN_LEDGER, SmsGroup.IN_LEDGER), result.groups())
        assertEquals(listOf(1L, 2L), result.rows.map { it.existing?.id })
    }
}
