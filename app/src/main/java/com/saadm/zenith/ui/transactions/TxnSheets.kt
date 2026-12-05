package com.saadm.zenith.ui.transactions

import com.saadm.zenith.ui.components.rememberHaptics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.transaction.TxnItem
import com.saadm.zenith.domain.transaction.TxnNames
import com.saadm.zenith.ui.components.ActionSheet
import java.time.LocalDate

/** Which row is being looked at or about to be deleted, for any screen that lists transactions. */
@Stable
class TxnSheetState {
    var detailsId by mutableStateOf<Long?>(null)
    var deleteId by mutableStateOf<Long?>(null)

    /** A tap edits. What can't be edited opens its details instead. */
    fun open(item: TxnItem, onEdit: (Long) -> Unit) {
        if (item.editable) onEdit(item.txn.id) else detailsId = item.txn.id
    }
}

@Composable
fun rememberTxnSheetState(): TxnSheetState = remember { TxnSheetState() }

/** The details sheet and the delete question. Rows are looked up by id, so both close once one is gone. */
@Composable
fun TxnSheets(
    state: TxnSheetState,
    items: List<TxnItem>,
    names: TxnNames,
    today: LocalDate,
    onEdit: (Long) -> Unit,
    onRepeat: (Long) -> Unit,
    onDelete: (TxnItem) -> Unit
) {
    val haptics = rememberHaptics()
    val delete: (TxnItem) -> Unit = {
        haptics.heavy()
        onDelete(it)
    }
    items.firstOrNull { it.txn.id == state.detailsId }?.let { item ->
        TxnDetailSheet(
            item = item,
            names = names,
            today = today,
            onEdit = {
                state.detailsId = null
                onEdit(item.txn.id)
            },
            onRepeat = {
                state.detailsId = null
                onRepeat(item.txn.id)
            },
            onDelete = {
                delete(item)
                state.detailsId = null
            },
            onDismiss = { state.detailsId = null }
        )
    }
    items.firstOrNull { it.txn.id == state.deleteId }?.let { item ->
        val what = "${item.title}, ${MoneyFormatter.format(item.txn.amount).text}"
        ActionSheet(
            title = "Are you sure?",
            message = if (item.shares.isEmpty()) "$what will be deleted for good."
            else "$what and what others owe for it will be deleted for good.",
            confirmLabel = "Delete",
            destructive = true,
            dismissLabel = "Keep it",
            onConfirm = {
                delete(item)
                state.deleteId = null
            },
            onDismiss = { state.deleteId = null }
        )
    }
}
