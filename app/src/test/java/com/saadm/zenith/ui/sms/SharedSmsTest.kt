package com.saadm.zenith.ui.sms

import androidx.lifecycle.SavedStateHandle
import com.saadm.zenith.data.entity.AccountEntity
import com.saadm.zenith.data.entity.AccountType
import com.saadm.zenith.data.entity.SmsStatus
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.testing.TestGraph
import com.saadm.zenith.testing.awaitUntil
import com.saadm.zenith.ui.add.AddTxnViewModel
import com.saadm.zenith.ui.navigation.SMS_ARG
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedSmsTest {

    private val graph = TestGraph()

    @After
    fun tearDown() = graph.close()

    private fun message(amount: String, ref: String) =
        "Sent Rs.$amount\nFrom TEST Bank A/C *1111\nTo CORNER SHOP\nRef $ref"

    private fun ask(text: String): SmsQuestion {
        val shared = graph.sharedSms()
        shared.check(text)
        awaitUntil { shared.question.value != null }
        return shared.question.value!!
    }

    private fun addScreen(): AddTxnViewModel = graph.add(SavedStateHandle(mapOf(SMS_ARG to true)))

    private fun save(add: AddTxnViewModel) {
        add.save()
        awaitUntil { add.saved.value != null }
    }

    private fun ledger() = runBlocking { graph.transactions.observeAllActive().first() }

    @Test
    fun aSharedPaymentFillsTheAddScreenAndTeachesTheNextOne() {
        val bank = runBlocking {
            graph.db.accountDao().insert(AccountEntity(name = "Bank", type = AccountType.UPI, colorHex = "#111111", emoji = "B", sortOrder = 0))
        }
        assertEquals(SmsQuestion.Add, ask(message("45.50", "600000000001")))
        val first = addScreen()
        assertEquals("45.50", first.form.value.amount)
        assertEquals("CORNER SHOP", first.form.value.text)
        assertEquals(TxnType.EXPENSE, first.form.value.type)
        // The draft of an entry being typed by hand is left alone.
        assertFalse(first.keepsDraft)
        first.change { it.copy(text = "Groceries", accountId = bank, categoryId = 3, categoryPicked = true) }
        save(first)

        val record = runBlocking { graph.sms.records().single() }
        assertEquals(SmsStatus.IMPORTED to ledger().single().id, record.status to record.txnId)
        assertTrue(ask(message("45.50", "600000000001")) is SmsQuestion.Seen)

        assertEquals(SmsQuestion.Add, ask(message("60", "600000000002")))
        val next = addScreen().form.value
        assertEquals(listOf("Groceries", bank, 3L), listOf(next.text, next.accountId, next.categoryId))
    }

    @Test
    fun aKnownMerchantArrivesAlreadyCategorised() {
        assertEquals(SmsQuestion.Add, ask("Sent Rs.80\nFrom TEST Bank A/C *1111\nTo SWIGGY\nRef 600000000009"))
        val add = addScreen()
        // 3 is the seeded Food category.
        awaitUntil { add.form.value.categoryId == 3L }
    }

    @Test
    fun aMatchingEntryIsAskedAboutAndCanBeLinked() {
        val now = System.currentTimeMillis()
        val id = runBlocking {
            graph.transactions.save(
                TransactionEntity(
                    amount = 4550, type = TxnType.EXPENSE, transactedAt = now, createdAt = now, updatedAt = now,
                    categoryId = 3, payeeId = null, accountId = null, note = "Bread", receiptUri = null
                )
            )
        }
        val text = message("45.50", "600000000001") + "\nOn ${LocalDate.now()}"
        val unsure = ask(text) as SmsQuestion.Matches
        assertFalse(unsure.sure)
        assertTrue(unsure.entryLine.endsWith("Bread"))

        val shared = graph.sharedSms()
        shared.link(unsure)
        awaitUntil { runBlocking { graph.sms.records() }.isNotEmpty() }
        assertEquals(SmsStatus.LINKED to id, runBlocking { graph.sms.records().single().let { it.status to it.txnId } })
        assertEquals(1, ledger().size)
        assertTrue(ask(text) is SmsQuestion.Seen)
    }

    @Test
    fun textThatIsNotAPaymentSaysWhy() {
        assertEquals(SmsQuestion.Nothing("This is a one-time password, not a payment."), ask("123456 is your OTP for Rs 5"))
        assertEquals(SmsQuestion.Nothing("Copy a bank message first, then try again."), ask("  "))
    }
}
