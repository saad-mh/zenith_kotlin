package com.saadm.zenith.ui.sms

import com.saadm.zenith.data.entity.AccountEntity
import com.saadm.zenith.data.entity.AccountType
import com.saadm.zenith.data.entity.SmsStatus
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.domain.sms.RawSms
import com.saadm.zenith.domain.sms.SmsGroup
import com.saadm.zenith.testing.TestGraph
import com.saadm.zenith.testing.awaitUntil
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmsImportTest {

    private val graph = TestGraph()
    private val now = System.currentTimeMillis() - 60_000

    @After
    fun tearDown() = graph.close()

    private fun receive(body: String, at: Long = now, sender: String = "VM-TESTBK") =
        graph.inbox.add(RawSms(sender, body, at))

    private fun spend(amount: Int, shop: String, ref: Long) =
        "Sent Rs.$amount From TEST Bank A/C *1111 To $shop Ref 6000000000$ref"

    private fun scanned(): SmsImportViewModel {
        val model = graph.smsImport()
        awaitUntil { model.state.value.context.categories.isNotEmpty() }
        model.setRange(SmsRange.Custom)
        model.scan()
        awaitUntil { model.state.value.scanned && !model.state.value.busy }
        return model
    }

    private fun import(model: SmsImportViewModel) {
        model.import()
        awaitUntil { !model.state.value.busy && model.state.value.notice != null }
    }

    private fun ledger() = runBlocking { graph.transactions.all() }

    private fun account(name: String) = runBlocking {
        graph.db.accountDao().insert(AccountEntity(name = name, type = AccountType.UPI, colorHex = "#111111", emoji = "B", sortOrder = 0))
    }

    private fun entry(amount: Long, note: String) = runBlocking {
        graph.transactions.save(
            TransactionEntity(
                amount = amount, type = TxnType.EXPENSE, transactedAt = now, createdAt = now, updatedAt = now,
                categoryId = 3, payeeId = null, accountId = null, note = note, receiptUri = null
            )
        )
    }

    @Test
    fun scanningTheSameRangeTwiceAddsNothing() {
        receive(spend(10, "BAKERY", 1))
        receive(spend(20, "CAFE", 2), now + 1)
        receive("123456 is your OTP for Rs 5", now + 2)
        entry(2000, "CAFE")
        val first = scanned()
        assertEquals(listOf(SmsGroup.NEW, SmsGroup.IN_LEDGER), first.state.value.board.items.map { it.row.group })
        import(first)
        assertEquals("Added 1, matched 1.", first.state.value.notice)
        assertEquals(2, ledger().size)

        val again = scanned()
        assertTrue(again.state.value.board.items.isEmpty())
        assertEquals(2, again.state.value.board.seen.size)
        // Brought back, an imported message still finds its entry rather than looking new.
        again.offerAgain(again.state.value.board.seen.first())
        awaitUntil { again.state.value.board.items.size == 1 }
        assertEquals(SmsGroup.IN_LEDGER, again.state.value.board.items.single().row.group)
    }

    @Test
    fun aKnownMerchantIsImportedAlreadyCategorised() {
        receive(spend(10, "SWIGGY", 9))
        import(scanned())
        // 3 is the seeded Food category.
        assertEquals(3L, ledger().single().categoryId)
    }

    @Test
    fun earlierImportsLeftUncategorisedCanBeFiled() {
        receive(spend(10, "SWIGGY", 9))
        import(scanned())
        // As it was before the rules: imported, and also one typed by hand, both under "Uncategorized".
        runBlocking { graph.transactions.save(ledger().single().copy(categoryId = 1)) }
        entry(500, "SWIGGY")
        runBlocking { graph.transactions.save(ledger().first { it.amount == 500L }.copy(categoryId = 1)) }

        val model = graph.smsImport()
        awaitUntil { model.state.value.untagged == 1 }
        model.tagEarlier()
        awaitUntil { model.state.value.notice != null && model.state.value.untagged == 0 }
        assertEquals(mapOf(1000L to 3L, 500L to 1L), ledger().associate { it.amount to it.categoryId })
    }

    @Test
    fun anEntryAddedDuringTheReviewIsNotAddedAgain() {
        receive(spend(10, "BAKERY", 1))
        receive(spend(30, "BOOKS", 3), now + 1)
        val model = scanned()
        entry(1000, "typed in meanwhile")
        import(model)

        assertEquals("Added 1, matched 0. 1 changed since you looked and are still here.", model.state.value.notice)
        assertEquals(2, ledger().size)
        assertEquals(SmsGroup.POSSIBLE_DUPLICATE, model.state.value.board.items.single().row.group)
    }

    @Test
    fun editsApplyToAlikeRowsAndAreLearnt() {
        val bank = account("Bank")
        receive(spend(10, "SHOP PVT", 1))
        receive(spend(11, "SHOP PVT", 2), now + 1)
        val model = scanned()
        val first = model.state.value.board.items.first()
        model.edit(first, first.choice.copy(name = "Groceries", accountId = bank, categoryId = 3), allAlike = true)
        awaitUntil { model.state.value.board.items.all { it.choice.name == "Groceries" } }
        import(model)

        assertEquals(listOf(Triple("Groceries", bank, 3L), Triple("Groceries", bank, 3L)), ledger().map { Triple(it.note, it.accountId, it.categoryId) })
        assertEquals(setOf("1111", "shop pvt"), runBlocking { graph.sms.rules() }.map { it.key }.toSet())
    }

    @Test
    fun moneyBetweenOwnAccountsIsSavedAsOneTransfer() {
        val one = account("One")
        val two = account("Two")
        runBlocking {
            graph.sms.saveRule(com.saadm.zenith.data.entity.SmsRuleEntity("1111", accountId = one))
            graph.sms.saveRule(com.saadm.zenith.data.entity.SmsRuleEntity("2222", accountId = two))
        }
        receive("Rs.500 debited from a/c XX1111. Ref 600000000011")
        receive("Rs.500 credited to a/c XX2222. Ref 600000000012", now + 1, "VM-OTHERB")
        val model = scanned()
        import(model)

        assertEquals(
            listOf(TxnType.TRANSFER_IN to two, TxnType.TRANSFER_OUT to one),
            ledger().map { it.type to it.accountId }.sortedBy { it.first.name }
        )
        assertTrue(scanned().state.value.board.items.isEmpty())
    }

    @Test
    fun anIgnoredMessageAndAnUnreadOneAddNothing() {
        receive(spend(10, "BAKERY", 1))
        receive("USD 12.50 spent on card XX9876 at STORE", now + 1)
        val model = scanned()
        assertEquals(1, model.state.value.adding.size)
        model.ignore(model.state.value.board.items.first())
        awaitUntil { model.state.value.board.items.size == 1 }
        assertTrue(model.state.value.adding.isEmpty())
        assertEquals(SmsStatus.IGNORED, runBlocking { graph.sms.records() }.single().status)

        // Filled in, the unread one can be added.
        val unread = model.state.value.board.items.single()
        model.edit(unread, unread.choice.copy(amount = 105000, name = "Store"), allAlike = false)
        awaitUntil { model.state.value.adding.size == 1 }
        import(model)
        assertEquals(105000L, ledger().single().amount)
    }
}
