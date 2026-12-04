package com.saadm.zenith.ui

import androidx.activity.ComponentDialog
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.ui.add.AddTxnViewModel
import org.robolectric.shadows.ShadowDialog
import com.saadm.zenith.domain.model.SplitMode
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.domain.transaction.TxnItems
import com.saadm.zenith.domain.transaction.TxnNames
import com.saadm.zenith.ui.components.TxnItemRow
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.saadm.zenith.testing.TestGraph
import com.saadm.zenith.testing.awaitUntil
import com.saadm.zenith.ui.add.AddTransactionFlow
import com.saadm.zenith.ui.components.FilterChip
import com.saadm.zenith.ui.settings.DeleteAllSheet
import com.saadm.zenith.ui.theme.ZenithTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class ComposeUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val graph = TestGraph()

    private fun click(node: SemanticsNodeInteraction) {
        compose.waitForIdle()
        node.performSemanticsAction(SemanticsActions.OnClick)
    }

    @After
    fun tearDown() = graph.close()

    @Test
    fun typingAnAmountAndTappingTheTickSavesIt() {
        var closed = false
        val vm = graph.add()
        compose.setContent { ZenithTheme { AddTransactionFlow(onDismissRequest = { closed = true }, viewModel = vm) } }
        click(compose.onNodeWithContentDescription("4"))
        click(compose.onNodeWithContentDescription("2"))
        click(compose.onNodeWithContentDescription("Save expense · ₹42"))
        // The write finishes on Room's thread and is delivered through the main looper.
        awaitUntil { vm.saved.value != null }
        compose.waitForIdle()
        assertTrue(closed)
        assertEquals(4_200L, runBlocking { graph.transactions.observeAllActive().first() }.single().amount)
    }

    private fun openAdd(): AddTxnViewModel {
        val vm = graph.add()
        compose.setContent { ZenithTheme { AddTransactionFlow(onDismissRequest = {}, viewModel = vm) } }
        return vm
    }

    private fun pressBack() {
        compose.waitForIdle()
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun addingANoteReplacesOnlyTheNumberPad() {
        val vm = openAdd()
        click(compose.onNodeWithText("Add note"))
        compose.onNodeWithContentDescription("4").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("Chai")
        compose.onNodeWithText("Split").assertExists()
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
        // On screen, not only in the tree: the step has to fill the sheet.
        compose.onNodeWithContentDescription("4").assertIsDisplayed()
        compose.onNodeWithText("Split").assertIsDisplayed()
        assertEquals("Chai", vm.form.value.text)
    }

    @Test
    fun backClosesTheNoteBeforeTheSheet() {
        openAdd()
        click(compose.onNodeWithText("Add note"))
        pressBack()
        compose.onNodeWithContentDescription("4").assertExists()
    }

    @Test
    fun aDueAsksForThePersonAfterTheAmountAndBackKeepsIt() {
        val vm = openAdd()
        vm.change { it.copy(type = TxnType.DUE_TO) }
        vm.addPayee("Asha") { form, _ -> form }
        awaitUntil { vm.options.value.payees.isNotEmpty() }
        compose.onNodeWithText("Choose person").assertDoesNotExist()
        click(compose.onNodeWithContentDescription("4"))
        click(compose.onNodeWithContentDescription("Next"))
        click(compose.onNodeWithText("Asha"))
        pressBack()
        compose.onNodeWithContentDescription("4").assertExists()
        click(compose.onNodeWithContentDescription("Next"))
        click(compose.onNodeWithText("Save due · ₹4"))
        awaitUntil { vm.saved.value != null }
        val row = runBlocking { graph.transactions.observeAllActive().first() }.single()
        assertEquals(TxnType.DUE_TO, row.type)
        assertEquals(vm.options.value.payees.single().id, row.payeeId)
    }

    @Test
    fun splitOnlyChangesTheButtonUntilTheAmountIsIn() {
        openAdd()
        click(compose.onNodeWithText("Split"))
        compose.onNodeWithContentDescription("4").assertExists()
        click(compose.onNodeWithContentDescription("4"))
        click(compose.onNodeWithContentDescription("Next"))
        compose.onNodeWithText("Who's in this one?").assertExists()
    }

    @Test
    fun operatorsSlideInFromTheDotKeyAndLeaveOnceUsed() {
        val vm = openAdd()
        compose.onNodeWithContentDescription("Times").assertDoesNotExist()
        click(compose.onNodeWithContentDescription("4"))
        click(compose.onNodeWithContentDescription("Operators and decimal point"))
        click(compose.onNodeWithContentDescription("Times"))
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Times").assertDoesNotExist()
        click(compose.onNodeWithContentDescription("3"))
        assertEquals(1_200L, vm.form.value.paise)
    }

    @Test
    fun theCategoryDrumTakesThePadsPlaceAndPicksWhatIsTapped() {
        val vm = openAdd()
        awaitUntil { vm.options.value.categories.isNotEmpty() }
        compose.waitForIdle()
        click(compose.onNodeWithContentDescription("Category: Uncategorized. Change"))
        compose.onNodeWithContentDescription("4").assertDoesNotExist()
        assertEquals(false, vm.form.value.categoryPicked)
        click(compose.onNodeWithText("Food"))
        compose.waitForIdle()
        assertTrue(vm.form.value.categoryPicked)
    }

    @Test
    fun aCustomShareLeavesTheRestToWhoeverIsBlank() {
        val vm = openAdd()
        vm.addPayee("Asha") { form, id -> form.copy(people = listOf(id), splitMode = SplitMode.CUSTOM, split = true) }
        awaitUntil { vm.options.value.payees.isNotEmpty() }
        click(compose.onNodeWithContentDescription("4"))
        click(compose.onNodeWithContentDescription("Next"))
        click(compose.onNodeWithText("Next · Split"))
        compose.onNodeWithContentDescription("Asha share").performTextInput("3")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("You share").assertTextContains("1", substring = true)
        assertEquals(listOf(300L), vm.form.value.shares()!!.values.toList())
    }

    private fun entry(id: Long, note: String) = TransactionEntity(
        id = id, amount = 400, type = TxnType.EXPENSE, transactedAt = id, createdAt = id, updatedAt = id,
        categoryId = 1, payeeId = null, accountId = null, note = note, receiptUri = null
    )

    @Test
    fun swipingShowsDeleteEveryTimeAndOnlyOneRowStandsOpen() {
        var opened = 0
        val asked = mutableListOf<String>()
        val rows = TxnItems.of(listOf(entry(1, "Chai"), entry(2, "Bus")), TxnNames(mapOf(1L to "Food")))
        compose.setContent {
            ZenithTheme {
                val swiped = remember { mutableStateOf<Long?>(null) }
                Column {
                    rows.forEach { row ->
                        TxnItemRow(row, onClick = { opened++ }, onDelete = { asked += row.title }, swiped = swiped)
                    }
                }
            }
        }
        fun swipe(name: String, left: Boolean) {
            compose.onNodeWithText(name).performTouchInput { if (left) swipeLeft() else swipeRight() }
            compose.waitForIdle()
        }
        // Open, shut without touching Delete, and again: nothing is asked and nothing sticks.
        repeat(3) {
            swipe("Chai", left = true)
            compose.onNodeWithText("Delete").assertIsDisplayed()
            swipe("Chai", left = false)
            compose.onNodeWithText("Delete").assertDoesNotExist()
        }
        swipe("Chai", left = true)
        swipe("Bus", left = true)
        compose.onAllNodesWithText("Delete").assertCountEquals(1)
        compose.onNodeWithText("Delete").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Bus"), asked)
        compose.onNodeWithText("Delete").assertDoesNotExist()
        // A tap closes an open row first; the next one opens the entry.
        swipe("Chai", left = true)
        click(compose.onNodeWithText("Bus"))
        compose.waitForIdle()
        assertEquals(0, opened)
        click(compose.onNodeWithText("Bus"))
        assertEquals(1, opened)
    }

    @Test
    fun deleteEverythingStaysOffUntilDeleteIsTyped() {
        var confirmed: String? = null
        compose.setContent { ZenithTheme { DeleteAllSheet(onDismiss = {}, onConfirm = { confirmed = it }) } }
        compose.onNodeWithText("Delete everything").assertIsNotEnabled()
        compose.onNode(hasText("Type DELETE")).performTextInput("DELETE")
        click(compose.onNodeWithText("Delete everything"))
        compose.waitForIdle()
        assertEquals("DELETE", confirmed)
    }

    @Test
    fun aFilterChipReportsItselfSelected() {
        compose.setContent {
            ZenithTheme {
                var on by remember { mutableStateOf(false) }
                FilterChip("Income", on, { on = !on })
            }
        }
        compose.onNodeWithText("Income").assertIsDisplayed().performClick()
        compose.onNodeWithText("Income").assertIsSelected()
    }
}
