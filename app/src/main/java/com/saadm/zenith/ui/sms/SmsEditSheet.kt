package com.saadm.zenith.ui.sms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.sms.SmsChoice
import com.saadm.zenith.domain.sms.SmsGroup
import com.saadm.zenith.domain.sms.SmsItem
import com.saadm.zenith.ui.components.ActionSheet
import com.saadm.zenith.ui.components.DateChips
import com.saadm.zenith.ui.components.FilterChip
import com.saadm.zenith.ui.components.SecondaryButton
import com.saadm.zenith.ui.components.ZenithTextField
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors

/** One row of the review, corrected before it is imported. Nothing is saved to the ledger from here. */
@Composable
internal fun SmsEditSheet(item: SmsItem, state: SmsImportState, viewModel: SmsImportViewModel, onDismiss: () -> Unit) {
    var choice by remember(item.key) { mutableStateOf(item.choice) }
    var amount by remember(item.key) { mutableStateOf(item.choice.amount?.let(MoneyFormatter::plain).orEmpty()) }
    var allAlike by remember(item.key) { mutableStateOf(false) }
    val unread = item.key in state.unread
    val counterparty = item.row.txn.counterparty
    val alike = state.board.items.count {
        counterparty != null && it.row.txn.counterparty == counterparty && it.choice.isDebit == item.choice.isDebit
    }
    val colors = zenithColors()

    ActionSheet(
        title = "Edit",
        confirmLabel = "Done",
        enabled = choice.amount != null,
        onConfirm = {
            viewModel.edit(item, choice, allAlike)
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        // Shown from memory, so there is something to check the figures against.
        state.texts[item.row.messages.first().textHash]?.let {
            Text(it, style = ZenithType.caption, color = colors.inkMuted)
        }
        if (unread) {
            ZenithTextField(
                amount,
                {
                    amount = it
                    choice = choice.copy(amount = MoneyFormatter.parse(it))
                },
                "Amount",
                prefix = "₹",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        }
        ZenithTextField(choice.name, { choice = choice.copy(name = it) }, "Name")

        val types = when {
            unread -> SmsChoice.DEBIT_TYPES + SmsChoice.CREDIT_TYPES
            item.choice.isDebit -> SmsChoice.DEBIT_TYPES
            else -> SmsChoice.CREDIT_TYPES
        }
        Chips("Kind", types.map { it to typeLabel(it) }, choice.type) { choice = choice.copy(type = it) }
        if (choice.needsPerson) {
            val people = state.context.payees.filter { !it.isDeleted }
            if (people.isEmpty()) {
                Text("Add people from Settings first.", style = ZenithType.caption, color = colors.inkMuted)
            } else {
                Chips("Person", people.map { it.id to it.name }, choice.payeeId) { choice = choice.copy(payeeId = it) }
            }
        }
        if (choice.type != TxnType.DUE_TO) {
            val accounts = listOf<Pair<Long?, String>>(null to "None") + state.accounts.map { it.id to it.name }
            val digits = item.row.txn.account?.let { " (··$it)" }.orEmpty()
            Chips("Account$digits", accounts, choice.accountId) { choice = choice.copy(accountId = it) }
        }
        if (choice.hasCategory) {
            val kind = if (choice.type == TxnType.INCOME) TxnType.INCOME else TxnType.EXPENSE
            val categories = state.context.categories.filter { it.txnType == kind && !it.isDeleted }
            Chips("Category", categories.map { it.id to it.name }, choice.categoryId) { choice = choice.copy(categoryId = it) }
        }
        DateChips(choice.date, viewModel.today) { choice = choice.copy(date = it) }
        if (item.row.transferWith != null) {
            FilterChip("Not a transfer", choice.separate, { choice = choice.copy(separate = !choice.separate) })
        }
        if (alike > 1) {
            FilterChip("Use for all $alike from $counterparty", allAlike, { allAlike = !allAlike })
        }
        if (item.row.group == SmsGroup.POSSIBLE_DUPLICATE && item.row.existing != null) {
            SecondaryButton(
                "Same payment",
                {
                    viewModel.samePayment(item.key)
                    onDismiss()
                },
                Modifier.fillMaxWidth()
            )
        }
        SecondaryButton(
            "Ignore this message",
            {
                viewModel.ignore(item)
                onDismiss()
            },
            Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(label: String, options: List<Pair<T, String>>, selected: T?, onPick: (T) -> Unit) {
    Text(label, style = ZenithType.caption, color = zenithColors().inkMuted)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2),
        verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)
    ) {
        options.forEach { (value, name) -> FilterChip(name, value == selected, { onPick(value) }) }
    }
}
