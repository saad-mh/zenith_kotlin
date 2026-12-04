package com.saadm.zenith.ui.home

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.MutableState
import com.saadm.zenith.ui.transactions.rememberTxnSheetState
import com.saadm.zenith.ui.transactions.TxnSheets
import com.saadm.zenith.domain.transaction.TxnItem
import androidx.compose.runtime.key
import com.saadm.zenith.ui.components.charts.chart
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import com.saadm.zenith.ui.common.LocalBottomBarInset
import com.saadm.zenith.ui.components.DayHeader
import com.saadm.zenith.ui.components.Lu
import androidx.compose.ui.res.painterResource
import com.saadm.zenith.ui.components.TotalAmount
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.saadm.zenith.data.entity.TransactionEntity
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.domain.account.NetPosition
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.model.MonthPeriods
import com.saadm.zenith.domain.payee.PayeeBalanceLine
import com.saadm.zenith.domain.payee.PayeeReminder
import com.saadm.zenith.domain.payee.SharedBalanceSummary
import com.saadm.zenith.domain.transaction.TxnItems
import com.saadm.zenith.domain.transaction.TxnNames
import com.saadm.zenith.domain.transaction.dayLabel
import com.saadm.zenith.ui.common.PalettePreview
import com.saadm.zenith.ui.common.monthName
import com.saadm.zenith.ui.common.shareText
import com.saadm.zenith.ui.common.shortMonthName
import com.saadm.zenith.ui.components.AmountText
import com.saadm.zenith.ui.components.AmountTone
import com.saadm.zenith.ui.components.Avatar
import com.saadm.zenith.ui.components.ListRow
import com.saadm.zenith.ui.components.SecondaryButton
import com.saadm.zenith.ui.components.SectionHeader
import com.saadm.zenith.ui.components.TxnItemRow
import com.saadm.zenith.ui.components.ZenithCard
import com.saadm.zenith.ui.components.charts.CumulativeLine
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit = {},
    onOpenTransactions: () -> Unit = {},
    onOpenPayees: () -> Unit = {},
    onAdd: () -> Unit = {},
    onEdit: (Long) -> Unit = {},
    onRepeat: (Long) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val sheets = rememberTxnSheetState()
    val context = LocalContext.current
    OverviewContent(
        state = state,
        onOpenSettings = onOpenSettings,
        onOpenTransactions = onOpenTransactions,
        onOpenPayees = onOpenPayees,
        onAdd = onAdd,
        onOpen = { sheets.open(it, onEdit) },
        onDetails = { sheets.detailsId = it },
        onDelete = { sheets.deleteId = it },
        swiped = sheets.swiped,
        onRemind = { line -> PayeeReminder.textFor(line.name, line.net)?.let(context::shareText) },
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZenithSpacing.space4)
            .padding(bottom = LocalBottomBarInset.current)
    )
    state?.let { loaded ->
        TxnSheets(sheets, loaded.recent.map { it.item }, loaded.names, loaded.today, onEdit, onRepeat, viewModel::delete)
    }
}

@Composable
private fun OverviewContent(
    state: OverviewState?,
    onOpenSettings: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenPayees: () -> Unit,
    onRemind: (PayeeBalanceLine) -> Unit,
    modifier: Modifier = Modifier,
    onAdd: () -> Unit = {},
    onOpen: (TxnItem) -> Unit = {},
    onDetails: (Long) -> Unit = {},
    onDelete: (Long) -> Unit = {},
    swiped: MutableState<Long?> = remember { mutableStateOf(null) }
) {
    val colors = zenithColors()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Zenith",
                style = ZenithType.heading,
                color = colors.ink,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            IconButton(onClick = onOpenSettings) {
                val name = state?.profileName.orEmpty()
                if (name.isBlank()) {
                    Icon(painterResource(Lu.lucide_ic_user), contentDescription = "Profile and settings", tint = colors.ink)
                } else {
                    Avatar(name, Modifier.semantics { contentDescription = "Profile and settings" })
                }
            }
        }
        if (state == null) return@Column

        ZenithCard {
            Text("Net position", style = ZenithType.caption, color = colors.inkMuted)
            TotalAmount(state.netPosition.net)
            Text(state.netPosition.subtitle(), style = ZenithType.caption, color = colors.inkMuted)
        }
        if (state.recent.isEmpty()) {
            // Nothing recorded yet. Accounts live in Settings.
            FirstRun(onAdd = onAdd, onAddAccount = onOpenSettings)
            return@Column
        }
        SpendCard(state.spend)
        FriendsCard(state.shared, state.nudge, onOpenPayees, onRemind)

        SectionHeader("Recent", actionLabel = "See all", onAction = onOpenTransactions)
        state.recent.groupBy { it.date }.forEach { (date, entries) ->
            DayHeader(dayLabel(date, state.today), null)
            entries.forEach { (item, _) ->
                key(item.txn.id) {
                    TxnItemRow(
                        item,
                        onClick = { onOpen(item) },
                        onDetails = { onDetails(item.txn.id) },
                        onDelete = { onDelete(item.txn.id) },
                        swiped = swiped
                    )
                }
            }
        }
    }
}

@Composable
private fun SpendCard(spend: MonthSpend) {
    val colors = zenithColors()
    val thisMonth = spend.period.startDate
    val lastMonth = thisMonth.minusMonths(1).shortMonthName()
    val comparison = if (spend.lastMonth.lastOrNull().let { it == null || it == 0L }) {
        "Nothing spent in $lastMonth to compare with"
    } else if (spend.difference == 0L) {
        "Same as $lastMonth at this point"
    } else {
        val word = if (spend.difference < 0) "less" else "more"
        "${MoneyFormatter.format(abs(spend.difference)).text} $word than $lastMonth at this point"
    }
    ZenithCard {
        Text("Spent in ${thisMonth.monthName()}", style = ZenithType.caption, color = colors.inkMuted)
        AmountText(spend.spent, style = ZenithType.heading)
        Text(comparison, style = ZenithType.caption, color = colors.inkMuted)
        CumulativeLine(
            current = spend.thisSoFar,
            previous = spend.lastMonth,
            modifier = Modifier.padding(top = ZenithSpacing.space2).height(64.dp)
        )
        Row(
            modifier = Modifier.padding(top = ZenithSpacing.space1).clearAndSetSemantics {
                contentDescription = "Solid line this month, dashed line $lastMonth"
            },
            horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space4)
        ) {
            LineKey(thisMonth.shortMonthName(), dashed = false)
            LineKey(lastMonth, dashed = true)
        }
    }
}

/** A short sample of a chart line, drawn the way the chart draws it, then its month. */
@Composable
private fun LineKey(label: String, dashed: Boolean) {
    val colors = zenithColors()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
        Canvas(Modifier.size(width = 24.dp, height = 8.dp)) {
            drawLine(
                color = colors.chart(if (dashed) 2 else 0),
                start = Offset(0f, size.height / 2),
                end = Offset(size.width, size.height / 2),
                strokeWidth = (if (dashed) 1.5f else 2f).dp.toPx(),
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())) else null
            )
        }
        Text(label, style = ZenithType.caption, color = colors.inkMuted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FriendsCard(
    shared: SharedBalanceSummary,
    nudge: Nudge?,
    onOpenPayees: () -> Unit,
    onRemind: (PayeeBalanceLine) -> Unit
) {
    val colors = zenithColors()
    ZenithCard {
        SectionHeader("Between friends", actionLabel = "Open", onAction = onOpenPayees)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
            Column(Modifier.weight(1f)) {
                Text("Owed to you · ${people(shared.peopleOwingYou)}", style = ZenithType.caption, color = colors.inkMuted)
                AmountText(shared.owedToYou, signed = true, tone = AmountTone.Positive, style = ZenithType.heading)
            }
            Column(Modifier.weight(1f)) {
                Text("You owe · ${people(shared.peopleYouOwe)}", style = ZenithType.caption, color = colors.inkMuted)
                AmountText(-shared.youOwe, signed = true, tone = AmountTone.Negative, style = ZenithType.heading)
            }
        }
        Row {
            Text("Net ", style = ZenithType.caption, color = colors.inkMuted)
            AmountText(shared.net, signed = true, style = ZenithType.caption)
        }
        if (nudge != null) {
            HorizontalDivider(Modifier.padding(top = ZenithSpacing.space2), color = colors.border)
            ListRow(
                title = "${nudge.line.name} hasn't paid ${MoneyFormatter.format(nudge.line.net).text}",
                subtitle = when (nudge.daysOpen) {
                    0L -> "Pending since today"
                    1L -> "1 day pending"
                    else -> "${nudge.daysOpen} days pending"
                },
                trailing = { SecondaryButton("Remind", onClick = { onRemind(nudge.line) }) }
            )
        }
    }
}

private fun people(count: Int): String = if (count == 1) "1 person" else "$count people"

@Preview
@Composable
internal fun OverviewPreview() {
    val today = LocalDate.of(2026, 10, 20)
    val coffee = TransactionEntity(
        id = 1, amount = 42_000, type = TxnType.EXPENSE, transactedAt = 0, createdAt = 0, updatedAt = 0,
        categoryId = 1, payeeId = null, accountId = null, note = "Third Wave Coffee", receiptUri = null
    )
    val dev = PayeeBalanceLine(1, "Dev", 32_000, null)
    val state = OverviewState(
        today = today,
        netPosition = NetPosition(10_234_000, 4, 473_000),
        spend = MonthSpend(
            MonthPeriods.containing(today), 1_845_000, 2_060_000,
            thisSoFar = listOf(100, 300, 700, 900), lastMonth = listOf(200, 500, 600, 1100, 1400, 1500)
        ),
        shared = SharedBalanceSummary(685_000, 212_000, 473_000, 4, 2, listOf(dev)),
        nudge = Nudge(dev, 2),
        recent = TxnItems.of(listOf(coffee), TxnNames(mapOf(1L to "Food"))).map { RecentTxn(it, today) }
    )
    PalettePreview { OverviewContent(state, {}, {}, {}, {}) }
}
