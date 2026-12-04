package com.saadm.zenith.ui

import com.saadm.zenith.ui.settings.durationLabel
import com.saadm.zenith.ui.settings.TransitionDurationOptions
import com.saadm.zenith.ui.settings.normalizeTransitionDurationMillis
import com.saadm.zenith.ui.settings.NO_ANIMATION_MILLIS
import com.saadm.zenith.ui.components.LocalMotionMillis
import androidx.compose.runtime.snapshots.Snapshot
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.ui.components.TotalAmount
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import com.saadm.zenith.ui.insights.InsightsScreen
import androidx.compose.material3.Text
import com.saadm.zenith.ui.components.ZenithCard
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import androidx.compose.ui.platform.LocalContext
import org.robolectric.Shadows.shadowOf
import com.saadm.zenith.ui.add.NumPad
import com.saadm.zenith.ui.components.LocalHapticsEnabled
import androidx.compose.runtime.CompositionLocalProvider
import android.os.VibratorManager
import android.content.Context
import androidx.activity.ComponentDialog
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.ui.add.AddTxnViewModel
import org.robolectric.shadows.ShadowDialog
import com.saadm.zenith.domain.model.SplitMode
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.domain.transaction.TxnItems
import com.saadm.zenith.domain.transaction.TxnNames
import com.saadm.zenith.ui.components.TxnItemRow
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
    fun insightsListsTheShownMonthsEntries() {
        val now = System.currentTimeMillis()
        runBlocking {
            (1L..5L).forEach { graph.transactions.save(entry(it, "Chai $it").copy(transactedAt = now)) }
            graph.transactions.save(entry(6, "Old rent").copy(transactedAt = now - 70L * 24 * 60 * 60 * 1000))
        }
        val vm = graph.insights()
        compose.setContent { ZenithTheme { InsightsScreen(viewModel = vm) } }
        awaitUntil { vm.state.value != null }
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Chai 1"))
        compose.onNodeWithText("Chai 1").assertIsDisplayed()
        assertEquals(5, vm.state.value!!.days.sumOf { it.items.size })
    }

    @Test
    fun aRowOpensOnTapAndAsksToDeleteOnlyAfterALongSwipeLeft() {
        var opened = 0
        var asked = 0
        val row = TxnItems.of(
            listOf(
                TransactionEntity(
                    id = 1, amount = 400, type = TxnType.EXPENSE, transactedAt = 0, createdAt = 0, updatedAt = 0,
                    categoryId = 1, payeeId = null, accountId = null, note = "Chai", receiptUri = null
                )
            ),
            TxnNames(mapOf(1L to "Food"))
        ).single()
        compose.setContent { ZenithTheme { TxnItemRow(row, onClick = { opened++ }, onDelete = { asked++ }) } }
        compose.onNodeWithText("Chai").performTouchInput { swipeLeft(startX = right, endX = right - 40.dp.toPx()) }
        compose.waitForIdle()
        assertEquals(0, asked)
        // Out and back in one touch asks nothing.
        compose.onNodeWithText("Chai").performTouchInput {
            down(centerRight)
            moveTo(centerLeft)
            moveTo(centerRight)
            up()
        }
        compose.waitForIdle()
        assertEquals(0, asked)
        // Every full swipe asks, each time.
        repeat(3) { time ->
            compose.onNodeWithText("Chai").performTouchInput { swipeLeft() }
            compose.waitForIdle()
            assertEquals(time + 1, asked)
            compose.onNodeWithText("Delete").assertDoesNotExist()
        }
        click(compose.onNodeWithText("Chai"))
        assertEquals(1, opened)
    }

    @Test
    fun aKeyPressVibratesUnlessHapticsAreSwitchedOff() {
        lateinit var context: Context
        var on by mutableStateOf(false)
        compose.setContent {
            context = LocalContext.current
            ZenithTheme {
                CompositionLocalProvider(LocalHapticsEnabled provides on) {
                    NumPad(onKey = {}, saveLabel = "Save", canSave = true, onSave = {})
                }
            }
        }
        // The attributes of the last vibration; isVibrating is already false again once Compose settles.
        fun vibrationOnAKey(): Any? {
            click(compose.onNodeWithContentDescription("4"))
            compose.waitForIdle()
            return shadowOf(context.getSystemService(VibratorManager::class.java).defaultVibrator).vibrationAttributesFromLastVibration
        }
        assertNull(vibrationOnAKey())
        on = true
        assertNotNull(vibrationOnAKey())
    }

    @Test
    fun aTapAnywhereOnATappableCardOpensIt() {
        var opened = 0
        compose.setContent { ZenithTheme { ZenithCard(onClick = { opened++ }) { Text("Nothing spent") } } }
        click(compose.onNodeWithText("Nothing spent"))
        assertEquals(1, opened)
    }

    @Test
    fun aChangedTotalLeavesAsTheNewOneArrives() {
        var amount by mutableStateOf(100L)
        compose.setContent { ZenithTheme { TotalAmount(amount) } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            amount = 200L
            Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeBy(50)
        compose.onNodeWithContentDescription(MoneyFormatter.format(100).spoken).assertExists()
        compose.onNodeWithContentDescription(MoneyFormatter.format(200).spoken).assertExists()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithContentDescription(MoneyFormatter.format(100).spoken).assertDoesNotExist()
    }

    @Test
    fun withAnimationOffAChangedTotalIsSimplyReplaced() {
        var amount by mutableStateOf(100L)
        compose.setContent { ZenithTheme { CompositionLocalProvider(LocalMotionMillis provides NO_ANIMATION_MILLIS) { TotalAmount(amount) } } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            amount = 200L
            Snapshot.sendApplyNotifications()
        }
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithContentDescription(MoneyFormatter.format(100).spoken).assertDoesNotExist()
        compose.onNodeWithContentDescription(MoneyFormatter.format(200).spoken).assertExists()
    }

    @Test
    fun animationSpeedsDefaultTo200AndOfferOff() {
        assertEquals(200, normalizeTransitionDurationMillis(250))
        assertEquals(0, normalizeTransitionDurationMillis(0))
        assertEquals(listOf("Off", "100 ms", "150 ms", "200 ms", "300 ms", "400 ms"), TransitionDurationOptions.map(::durationLabel))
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
