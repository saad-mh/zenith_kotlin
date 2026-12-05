package com.saadm.zenith.ui.sms

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.sms.SmsGroup
import com.saadm.zenith.domain.sms.SmsItem
import com.saadm.zenith.domain.sms.isTransfer
import com.saadm.zenith.domain.transaction.dayLabel
import com.saadm.zenith.ui.common.LocalBottomBarInset
import com.saadm.zenith.ui.common.ScreenHeader
import com.saadm.zenith.ui.common.toLocalDate
import com.saadm.zenith.ui.components.DateChips
import com.saadm.zenith.ui.components.FilterChip
import com.saadm.zenith.ui.components.ListRow
import com.saadm.zenith.ui.components.PrimaryButton
import com.saadm.zenith.ui.components.SecondaryButton
import com.saadm.zenith.ui.components.ZenithCard
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors

private val sections = listOf(
    SmsGroup.NEW to "New",
    SmsGroup.POSSIBLE_DUPLICATE to "Possible duplicates",
    SmsGroup.NEEDS_LOOK to "Needs a look"
)

/** Permission, then a range, then the review. Nothing is read before Scan, or added before Import. */
@Composable
fun SmsImportScreen(onBack: () -> Unit, viewModel: SmsImportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    fun allowed() = context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(allowed()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    // The permission can be changed in the phone's settings while the screen is behind.
    LifecycleResumeEffect(Unit) {
        granted = allowed()
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        refused = !it
    }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var showMatched by rememberSaveable { mutableStateOf(false) }
    var showSeen by rememberSaveable { mutableStateOf(false) }
    val colors = zenithColors()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Import from SMS", onBack)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = ZenithSpacing.space4, vertical = ZenithSpacing.space2),
            verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space1)
        ) {
            if (!granted) {
                item {
                    PermissionCard(
                        refused = refused,
                        onAsk = { ask.launch(Manifest.permission.READ_SMS) },
                        onAppInfo = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                            )
                        }
                    )
                }
                return@LazyColumn
            }
            item { RangeCard(state, viewModel) }
            state.notice?.let { item { Text(it, style = ZenithType.body, color = colors.ink) } }
            val board = state.board
            if (state.scanned && board.items.isEmpty()) {
                item { Text("Nothing new in this range.", style = ZenithType.body, color = colors.inkMuted) }
            }
            sections.forEach { (group, title) ->
                val rows = board.items.filter { it.row.group == group }
                if (rows.isEmpty()) return@forEach
                item(key = title) { SectionTitle("$title (${rows.size})") }
                items(rows, key = { it.key }) { ReviewRow(it, state, viewModel, onClick = { editing = it.key }) }
            }
            val matched = board.items.filter { it.row.group == SmsGroup.IN_LEDGER }
            if (matched.isNotEmpty()) {
                item { Fold("Already in ledger (${matched.size})", showMatched) { showMatched = !showMatched } }
                if (showMatched) items(matched, key = { it.key }) { ReviewRow(it, state, viewModel, onClick = null) }
            }
            if (board.seen.isNotEmpty()) {
                item { Fold("Imported or ignored before (${board.seen.size})", showSeen) { showSeen = !showSeen } }
                if (showSeen) items(board.seen) { message ->
                    ListRow(
                        title = message.txn.counterparty ?: "Message",
                        subtitle = listOfNotNull(
                            message.receivedAt?.let { dayLabel(it.toLocalDate(), viewModel.today) },
                            "Tap to offer it again"
                        ).joinToString(" · "),
                        trailingCaption = message.txn.amount?.let { MoneyFormatter.format(it).text },
                        onClick = { viewModel.offerAgain(message) }
                    )
                }
            }
        }
        val adding = state.adding.size
        val linking = state.linking.size
        if (granted && adding + linking > 0) {
            PrimaryButton(
                if (adding > 0) "Import $adding" else "Mark $linking as matched",
                viewModel::import,
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ZenithSpacing.space4, vertical = ZenithSpacing.space2)
                    .padding(bottom = LocalBottomBarInset.current),
                enabled = !state.busy
            )
        }
    }

    state.board.items.firstOrNull { it.key == editing }?.let { item ->
        SmsEditSheet(item, state, viewModel, onDismiss = { editing = null })
    }
}

@Composable
private fun PermissionCard(refused: Boolean, onAsk: () -> Unit, onAppInfo: () -> Unit) {
    val colors = zenithColors()
    ZenithCard {
        Column(verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space3)) {
            Text(
                "Zenith can read the bank messages on this phone and list the payments in them. It reads only " +
                    "when you press Scan, skips personal numbers, never stores a message's text, and adds " +
                    "nothing until you press Import. Messages are never sent anywhere.",
                style = ZenithType.body,
                color = colors.ink
            )
            PrimaryButton("Allow SMS access", onAsk, Modifier.fillMaxWidth())
            if (refused) {
                Text(
                    "If Android did not ask, it may be restricting this app because it was installed from a " +
                        "file. Open App info, choose Allow restricted settings from the ⋮ menu, then allow SMS " +
                        "under Permissions. You can still share or paste single messages without this.",
                    style = ZenithType.caption,
                    color = colors.inkMuted
                )
                SecondaryButton("Open App info", onAppInfo, Modifier.fillMaxWidth())
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RangeCard(state: SmsImportState, viewModel: SmsImportViewModel) {
    ZenithCard {
        Column(verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space3)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
                SmsRange.entries
                    .filter { it != SmsRange.SinceLast || state.lastImport != null }
                    .forEach { FilterChip(it.label, state.range == it, { viewModel.setRange(it) }) }
            }
            if (state.range == SmsRange.Custom) {
                Text("From", style = ZenithType.caption, color = zenithColors().inkMuted)
                DateChips(state.from, viewModel.today, viewModel::setFrom)
                Text("To", style = ZenithType.caption, color = zenithColors().inkMuted)
                DateChips(state.to, viewModel.today, viewModel::setTo)
            }
            PrimaryButton(
                if (state.busy) "Working…" else "Scan",
                { viewModel.scan() },
                Modifier.fillMaxWidth(),
                enabled = !state.busy
            )
            if (state.untagged > 0) {
                SecondaryButton("Categorise ${state.untagged} earlier imports", viewModel::tagEarlier, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = ZenithType.bodyStrong,
        color = zenithColors().ink,
        modifier = Modifier.padding(top = ZenithSpacing.space3).semantics { heading() }
    )
}

@Composable
private fun Fold(title: String, open: Boolean, onClick: () -> Unit) {
    ListRow(title = title, trailingCaption = if (open) "Hide" else "Show", onClick = onClick)
}

@Composable
private fun ReviewRow(item: SmsItem, state: SmsImportState, viewModel: SmsImportViewModel, onClick: (() -> Unit)?) {
    val choice = item.choice
    val account = state.accounts.firstOrNull { it.id == choice.accountId }?.name
    val category = state.context.categories.firstOrNull { it.id == choice.categoryId }?.name
    val facts = listOfNotNull(
        dayLabel(choice.date, viewModel.today),
        typeLabel(choice.type).takeIf { item.row.group != SmsGroup.NEEDS_LOOK },
        account ?: item.row.txn.account?.let { "··$it" },
        category.takeIf { choice.hasCategory }
    ).joinToString(" · ")
    val name = choice.name.ifBlank { "No name" }
    ListRow(
        title = name,
        subtitle = listOfNotNull(facts, note(item, state, viewModel)).joinToString("\n"),
        leading = {
            Checkbox(
                checked = item.key in state.adding,
                onCheckedChange = { viewModel.tick(item.key, it) },
                enabled = state.canAdd(item),
                modifier = Modifier.semantics { contentDescription = "Import $name" }
            )
        },
        trailingCaption = choice.amount?.let { (if (choice.isDebit) "−" else "+") + MoneyFormatter.format(it).text } ?: "?",
        onClick = onClick
    )
}

/** Why a row is not simply ready, if it isn't. */
private fun note(item: SmsItem, state: SmsImportState, viewModel: SmsImportViewModel): String? {
    val row = item.row
    val entry = row.existing
    val other = row.transferWith?.let { state.board.items.getOrNull(it) }
    return when {
        row.group == SmsGroup.NEEDS_LOOK -> "Tap to fill in what could not be read"
        !item.choice.complete -> "Choose a person"
        item.key in state.same -> "Marked as the same payment"
        entry != null -> "Like " + listOfNotNull(
            MoneyFormatter.format(entry.amount).text,
            dayLabel(entry.transactedAt.toLocalDate(), viewModel.today),
            entry.note?.takeIf { it.isNotBlank() }
        ).joinToString(", ")
        other != null && isTransfer(item.choice, other.choice) -> "Transfer between your accounts"
        other != null && item.choice.canBeTransfer -> "Looks like a transfer: choose both accounts"
        row.sameAs != null -> "A second message about a payment above"
        row.txn.isRefund -> "Looks like a refund"
        else -> null
    }
}

internal fun typeLabel(type: TxnType): String = when (type) {
    TxnType.EXPENSE -> "Expense"
    TxnType.INCOME -> "Income"
    TxnType.SETTLEMENT_TO -> "Paid a person"
    TxnType.SETTLEMENT_FROM -> "From a person"
    TxnType.DUE_TO -> "Lent"
    else -> "Transfer"
}
