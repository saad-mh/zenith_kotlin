package com.saadm.zenith.ui.insights

import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.domain.analytics.CategoryTotal
import com.saadm.zenith.domain.budget.BudgetLine
import com.saadm.zenith.domain.budget.BudgetStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class InsightsStateTest {

    @Test
    fun smallCategoriesGroupAsEverythingElse() {
        val totals = (1L..6L).map { CategoryTotal(it, it * 10) }
        val top = topCategories(totals, emptyMap())
        assertEquals(5, top.size)
        assertEquals("Everything else" to 30L, top.last())
        assertEquals(5, topCategories(totals.take(5), emptyMap()).size)
        assertEquals("Uncategorized" to 50L, topCategories(totals.take(5), emptyMap()).first())
    }

    @Test
    fun worstBudgetsAreOverThenNearing() {
        val lines = listOf(
            BudgetLine(1, 100, 10, BudgetStatus.ON_TRACK),
            BudgetLine(2, 100, 90, BudgetStatus.NEARING),
            BudgetLine(3, 100, 120, BudgetStatus.OVER),
            BudgetLine(4, 100, 86, BudgetStatus.NEARING),
        )
        assertEquals(listOf(3L, 2L), worstBudgets(lines).map { it.categoryId })
    }

    @Test
    fun peopleAreRankedByEntriesThenByWhoCameUpLatest() {
        fun entry(payee: Long?, at: Long) = TransactionEntity(
            id = 0, amount = 100, type = TxnType.DUE_TO, transactedAt = at, createdAt = at, updatedAt = at,
            categoryId = 1, payeeId = payee, accountId = null, note = null, receiptUri = null
        )
        val rows = listOf(
            entry(1, 1), entry(2, 2), entry(2, 3), entry(3, 9), entry(4, 4), entry(null, 5), entry(9, 6), entry(9, 7), entry(9, 8)
        )
        val names = mapOf(1L to "Asha", 2L to "Dev", 3L to "Meera", 4L to "Kabir")
        // 9 was removed, so has no name.
        assertEquals(listOf("Dev" to 2, "Meera" to 1, "Kabir" to 1), topPeople(rows, names).map { it.name to it.entries })
    }
}
