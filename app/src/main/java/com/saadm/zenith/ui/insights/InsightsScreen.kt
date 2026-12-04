package com.saadm.zenith.ui.insights

import com.saadm.zenith.ui.components.TotalAmount
import com.saadm.zenith.ui.components.Changing
import com.saadm.zenith.ui.components.LocalMotionMillis
import com.saadm.zenith.ui.components.AvatarSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import com.saadm.zenith.ui.transactions.rememberTxnSheetState
import com.saadm.zenith.ui.transactions.TxnSheets
import com.saadm.zenith.ui.components.TxnItemRow
import com.saadm.zenith.ui.components.DayHeader
import androidx.compose.runtime.key
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.core.tween
import com.saadm.zenith.ui.components.Lu
import com.saadm.zenith.ui.common.LocalBottomBarInset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.saadm.zenith.domain.analytics.MonthSummary
import com.saadm.zenith.domain.analytics.MonthTotal
import com.saadm.zenith.domain.analytics.MonthTrend
import com.saadm.zenith.domain.budget.BudgetLine
import com.saadm.zenith.domain.budget.BudgetStatus
import com.saadm.zenith.domain.budget.MonthBudgets
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.model.MonthPeriods
import com.saadm.zenith.domain.payee.PayeeBalanceLine
import com.saadm.zenith.domain.payee.SharedBalanceSummary
import com.saadm.zenith.domain.transaction.TxnNames
import com.saadm.zenith.domain.transaction.dayLabel
import com.saadm.zenith.ui.common.PalettePreview
import com.saadm.zenith.ui.common.monthName
import com.saadm.zenith.ui.common.shortMonthName
import com.saadm.zenith.ui.common.toLocalDate
import com.saadm.zenith.ui.components.AmountText
import com.saadm.zenith.ui.components.AmountTone
import com.saadm.zenith.ui.components.Avatar
import com.saadm.zenith.ui.components.BudgetLineRow
import com.saadm.zenith.ui.components.ListRow
import com.saadm.zenith.ui.components.MonthSwitcher
import com.saadm.zenith.ui.components.ProgressTrack
import com.saadm.zenith.ui.components.SectionHeader
import com.saadm.zenith.ui.components.ZenithCard
import com.saadm.zenith.ui.components.charts.MonthBar
import com.saadm.zenith.ui.components.charts.MonthlyBars
import com.saadm.zenith.ui.components.charts.ShareBar
import com.saadm.zenith.ui.components.charts.ShareSlice
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private const val OLDEST_SHOWN = 3

@Composable
fun InsightsScreen(
    onOpenBudgets: () -> Unit = {},
    onOpenPayees: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onAdd: () -> Unit = {},
    onOpenTransactions: () -> Unit = {},
    onEdit: (Long) -> Unit = {},
    onRepeat: (Long) -> Unit = {},
    onOpenPayee: (Long) -> Unit = {},
    viewModel: InsightsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val sheets = rememberTxnSheetState()
    Column(Modifier.fillMaxSize()) {
        // Outside the scroll, so the title and month switcher stay put.
        Header(state, viewModel::previousMonth, viewModel::nextMonth)
        state?.takeIf { !it.history.enough }?.let {
            NotEnoughHistory(
                it.history, it.summary.expense, onAdd,
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(ZenithSpacing.space4)
                    .padding(bottom = LocalBottomBarInset.current)
            )
        }
        state?.takeIf { it.history.enough }?.let { loaded ->
            val motion = LocalMotionMillis.current
            // Lazy, so a month with hundreds of entries only builds the rows on screen.
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = ZenithSpacing.space4,
                    top = ZenithSpacing.space4,
                    end = ZenithSpacing.space4,
                    bottom = ZenithSpacing.space4 + LocalBottomBarInset.current
                ),
                verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)
            ) {
                item {
                    InsightsContent(
                        state = loaded,
                        onOpenBudgets = onOpenBudgets,
                        onOpenPayees = onOpenPayees,
                        onOpenCategories = onOpenCategories,
                        onOpenPayee = onOpenPayee
                    )
                }
                item { SectionHeader("Transactions", actionLabel = "Search", onAction = onOpenTransactions) }
                if (loaded.days.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            "Nothing recorded in this month.",
                            style = ZenithType.body,
                            color = zenithColors().inkMuted,
                            modifier = Modifier.animateItem(fadeInSpec = tween(motion))
                        )
                    }
                }
                items(loaded.days, key = { it.date.toEpochDay() }) { day ->
                    Column(Modifier.animateItem(fadeInSpec = tween(motion), fadeOutSpec = tween(motion / 2))) {
                        DayHeader(dayLabel(day.date, loaded.today), day.total)
                        day.items.forEach { item ->
                            key(item.txn.id) {
                                TxnItemRow(
                                    item,
                                    onClick = { sheets.open(item, onEdit) },
                                    onDetails = { sheets.detailsId = item.txn.id },
                                    onDelete = { sheets.deleteId = item.txn.id }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    state?.let { loaded ->
        TxnSheets(sheets, loaded.days.flatMap { it.items }, loaded.names, loaded.today, onEdit, onRepeat, viewModel::delete)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(state: InsightsState?, onPrevious: () -> Unit, onNext: () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ZenithSpacing.space4, vertical = ZenithSpacing.space2),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Insights",
            style = ZenithType.heading,
            color = zenithColors().ink,
            modifier = Modifier.semantics { heading() }
        )
        if (state != null) {
            MonthSwitcher(
                label = "${state.period.startDate.shortMonthName()} ${state.period.startDate.year}",
                onPrevious = onPrevious,
                onNext = onNext,
                nextEnabled = !state.isCurrentMonth
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InsightsContent(
    state: InsightsState,
    onOpenBudgets: () -> Unit,
    onOpenPayees: () -> Unit,
    onOpenCategories: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPayee: (Long) -> Unit = {}
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
        CashFlow(state)
        if (state.history.trendReady(state.today)) TrendCard(state)
        WhereItWentCard(state)
        BudgetHealthCard(state, onOpenBudgets)
        SharedMoneyCard(state.shared, state.today, onOpenPayees)
        PeopleCard(state.people, onOpenPayees, onOpenPayee)
        ZenithCard {
            LinkRow("Budgets", Lu.lucide_ic_target, onOpenBudgets)
            LinkRow("Categories", Lu.lucide_ic_tag, onOpenCategories)
        }
    }
}

/** The three people who come up most. A face opens that person; anywhere else opens everyone. */
@Composable
private fun PeopleCard(people: List<FrequentPerson>, onOpenPayees: () -> Unit, onOpenPayee: (Long) -> Unit) {
    val colors = zenithColors()
    ZenithCard(onClick = onOpenPayees) {
        SectionHeader("People", actionLabel = "All", onAction = onOpenPayees)
        if (people.isEmpty()) {
            Text("No one in your entries yet.", style = ZenithType.body, color = colors.inkMuted)
            return@ZenithCard
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
            people.forEach { person ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { onOpenPayee(person.id) }
                        .padding(vertical = ZenithSpacing.space2),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space1)
                ) {
                    Avatar(person.name, Modifier.clearAndSetSemantics {}, AvatarSize.XLarge)
                    Text(person.name, style = ZenithType.body, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (person.entries == 1) "1 entry" else "${person.entries} entries",
                        style = ZenithType.caption,
                        color = colors.inkMuted
                    )
                }
            }
            // Fewer than three keep the same width each, from the left.
            repeat(3 - people.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun LinkRow(title: String, icon: Int, onClick: () -> Unit) {
    val muted = zenithColors().inkMuted
    ListRow(
        title = title,
        leading = { Icon(painterResource(icon), contentDescription = null, tint = muted, modifier = Modifier.size(20.dp)) },
        trailing = { Icon(painterResource(Lu.lucide_ic_chevron_right), contentDescription = null, tint = muted, modifier = Modifier.size(18.dp)) },
        onClick = onClick
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CashFlow(state: InsightsState) {
    val colors = zenithColors()
    val summary = state.summary
    val start = state.period.startDate
    val end = if (state.isCurrentMonth) state.today else state.period.endDate.minusDays(1)
    val range = "${start.dayOfMonth} ${start.shortMonthName()} to ${end.dayOfMonth} ${end.shortMonthName()}"
    val days = (ChronoUnit.DAYS.between(start, end) + 1).coerceAtLeast(1)
    // Net on the left, spend per day on the right; they wrap at large font sizes.
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Changing(range.uppercase()) { Text(it, style = ZenithType.caption, color = colors.inkMuted) }
            TotalAmount(summary.net, signed = true)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("SPENT/DAY", style = ZenithType.caption, color = colors.inkMuted)
            TotalAmount(summary.expense / days / 100 * 100, align = Alignment.TopEnd)
        }
    }
    state.keptPercent?.let { kept ->
        val words = if (kept >= 0) "Kept $kept% of income" else "Spent ${-kept}% more than income"
        Changing(words) { Text(it, style = ZenithType.caption, color = colors.inkMuted) }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space3),
        verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space3)
    ) {
        FlowTile("Income", summary.income, Lu.lucide_ic_arrow_up_right, colors.positive, Modifier.weight(1f))
        FlowTile("Expenses", summary.expense, Lu.lucide_ic_arrow_down_right, colors.negative, Modifier.weight(1f))
    }
}

/** An income or expense total with an arrow for its direction. */
@Composable
private fun FlowTile(label: String, amount: Long, icon: Int, tint: Color, modifier: Modifier = Modifier) {
    val colors = zenithColors()
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceRaised)
            .padding(ZenithSpacing.space3)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)
    ) {
        Box(
            Modifier.size(36.dp).background(colors.surfaceSunken, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column {
            Text(label, style = ZenithType.caption, color = colors.inkMuted)
            TotalAmount(amount, style = ZenithType.numeric)
        }
    }
}

@Composable
private fun BudgetHealthCard(state: InsightsState, onOpenBudgets: () -> Unit) {
    val colors = zenithColors()
    ZenithCard(onClick = onOpenBudgets) {
        SectionHeader("Budget health", actionLabel = "All budgets", onAction = onOpenBudgets)
        Changing(state.budgets) { budgets ->
            val worst = worstBudgets(budgets.categories)
            val onTrack = budgets.categories.count { it.status == BudgetStatus.ON_TRACK }
            Column(Modifier.fillMaxWidth()) {
                if (budgets.categories.isEmpty()) {
                    Text("No budgets for this month.", style = ZenithType.body, color = colors.inkMuted)
                } else {
                    worst.forEach { line ->
                        BudgetLineRow(state.names.categories[line.categoryId] ?: "Uncategorized", line, budgets.pace)
                    }
                    if (onTrack > 0) {
                        val more = if (worst.isEmpty()) "" else "more "
                        Text("$onTrack ${more}on track", style = ZenithType.body, color = colors.ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendCard(state: InsightsState) {
    val colors = zenithColors()
    val trend = state.trend
    val spent = trend.months.last().expense
    // A past month is already complete, so there is nothing to project.
    val projection = trend.projection.takeIf { state.isCurrentMonth }
    val figure = projection ?: spent
    val difference = figure - trend.fiveMonthAverage
    ZenithCard {
        SectionHeader("Spending trend")
        val headline = if (projection != null) "On pace for ~${MoneyFormatter.format(projection).text} this month"
        else "${MoneyFormatter.format(spent).text} in ${state.period.startDate.monthName()}"
        val against = "${MoneyFormatter.format(abs(difference)).text} ${if (difference >= 0) "above" else "below"} " +
            "your 5-month average"
        Changing(headline to against) { (first, second) ->
            Column {
                Text(first, style = ZenithType.bodyStrong, color = colors.ink)
                Text(second, style = ZenithType.caption, color = colors.inkMuted)
            }
        }
        MonthlyBars(
            bars = trend.months.map { MonthBar(it.period.startDate.shortMonthName(), it.expense) },
            average = trend.fiveMonthAverage,
            projection = projection
        )
    }
}

@Composable
private fun WhereItWentCard(state: InsightsState) {
    val colors = zenithColors()
    ZenithCard {
        SectionHeader("Where it went")
        if (state.categories.isEmpty()) {
            Text("Nothing spent in this month.", style = ZenithType.body, color = colors.inkMuted)
        } else {
            ShareBar(state.categories.map { (name, amount) -> ShareSlice(name, amount) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SharedMoneyCard(shared: SharedBalanceSummary, today: LocalDate, onOpenPayees: () -> Unit) {
    val colors = zenithColors()
    ZenithCard(onClick = onOpenPayees) {
        SectionHeader("Shared money", actionLabel = "Open", onAction = onOpenPayees)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
            Column(Modifier.weight(1f)) {
                Text("Owed to you", style = ZenithType.caption, color = colors.inkMuted)
                AmountText(shared.owedToYou, signed = true, tone = AmountTone.Positive, style = ZenithType.heading)
            }
            Column(Modifier.weight(1f)) {
                Text("You owe", style = ZenithType.caption, color = colors.inkMuted)
                AmountText(-shared.youOwe, signed = true, tone = AmountTone.Negative, style = ZenithType.heading)
            }
        }
        if (shared.oldestFirst.isNotEmpty()) {
            Text("Oldest first", style = ZenithType.caption, color = colors.inkMuted)
        }
        shared.oldestFirst.take(OLDEST_SHOWN).forEach { line -> OpenBalanceRow(line, today) }
    }
}

@Composable
private fun OpenBalanceRow(line: PayeeBalanceLine, today: LocalDate) {
    val since = line.oldestOpenAt?.toLocalDate()
    ListRow(
        title = if (line.net > 0) "${line.name} owes you" else "You owe ${line.name}",
        subtitle = since?.let {
            val days = ChronoUnit.DAYS.between(it, today)
            "$days ${if (days == 1L) "day" else "days"} · since ${dayLabel(it, today)}"
        },
        leading = { Avatar(line.name, Modifier.clearAndSetSemantics {}) },
        trailing = {
            AmountText(
                line.net,
                signed = true,
                tone = if (line.net > 0) AmountTone.Positive else AmountTone.Negative
            )
        }
    )
}

@Preview
@Composable
internal fun InsightsPreview() {
    val today = LocalDate.of(2026, 10, 20)
    val period = MonthPeriods.containing(today)
    val months = generateSequence(period) { MonthPeriods.previous(it) }.take(6).toList().reversed()
    val state = InsightsState(
        today = today,
        period = period,
        isCurrentMonth = true,
        summary = MonthSummary(income = 3_200_000, expense = 1_845_000),
        budgets = MonthBudgets(
            period, null, listOf(BudgetLine(1, 600_000, 684_000, BudgetStatus.OVER)), 0.65f, null, null, true
        ),
        trend = MonthTrend(
            months.mapIndexed { i, m -> MonthTotal(m, 2_200_000L + i * 100_000) }, 2_530_000, 2_860_000
        ),
        categories = listOf("Food" to 684_000L, "Transport" to 274_000L),
        shared = SharedBalanceSummary(
            685_000, 212_000, 473_000, 4, 2, listOf(PayeeBalanceLine(1, "Kabir", 320_000, 0))
        ),
        names = TxnNames(categories = mapOf(1L to "Food")),
        history = History(40, today.minusMonths(6)),
        people = listOf(FrequentPerson(1, "Kabir", 12), FrequentPerson(2, "Dev", 7), FrequentPerson(3, "Meera", 4))
    )
    PalettePreview { InsightsContent(state, {}, {}, {}) }
}
