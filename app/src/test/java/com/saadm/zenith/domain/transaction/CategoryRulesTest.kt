package com.saadm.zenith.domain.transaction

import com.saadm.zenith.data.entity.CategoryEntity
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.ui.add.guessCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryRulesTest {

    private fun category(id: Long, name: String) =
        CategoryEntity(id = id, name = name, emoji = "", colorHex = "#000000", txnType = TxnType.EXPENSE, sortOrder = id.toInt(), isDefault = id == 1L, isDeleted = false)

    private val seeded = listOf("Uncategorized", "Food", "Transport", "Utilities", "Misc")
        .mapIndexed { i, name -> category(i + 1L, name) }

    private fun named(name: String, among: List<CategoryEntity> = seeded) =
        among.firstOrNull { it.id == ruleCategory(name, among) }?.name

    @Test
    fun commonMerchantsLandInTheSeededCategories() {
        val expected = mapOf(
            "SWIGGY" to "Food", "swiggystores@icici" to "Food", "CORNER BAKERY" to "Food", "TEA STALL" to "Food",
            "UBER INDIA" to "Transport", "Uber Eats" to "Food", "OLA" to "Transport", "HPCL PETROL PUMP" to "Transport",
            "AIRTEL" to "Utilities", "Jio Recharge" to "Utilities", "JIOMART" to "Food",
            "AMAZON PAY" to "Misc", "APOLLO PHARMACY" to "Misc",
            // Short words must stand alone.
            "OLAM TRADERS" to null, "STEAMER CO" to null, "RAVI KUMAR" to null, "" to null
        )
        expected.forEach { (name, category) -> assertEquals(name, category, named(name)) }
    }

    @Test
    fun theUsersOwnCategoriesComeFirst() {
        val mine = seeded + category(6, "Groceries") + category(7, "Rent")
        assertEquals("Groceries", named("Swiggy Instamart", mine))
        assertEquals("Rent", named("HOUSE RENT JUNE", mine))
    }

    @Test
    fun whatTheUserChoseBeforeOutranksARuleButUncategorizedDoesNot() {
        fun past(categoryId: Long) = TransactionEntity(
            amount = 100, type = TxnType.EXPENSE, transactedAt = 1, createdAt = 1, updatedAt = 1,
            categoryId = categoryId, payeeId = null, accountId = null, note = "SWIGGY", receiptUri = null
        )
        assertEquals(5L, guessCategory("SWIGGY", listOf(past(5)), seeded))
        assertEquals(2L, guessCategory("SWIGGY", listOf(past(1)), seeded))
    }
}
