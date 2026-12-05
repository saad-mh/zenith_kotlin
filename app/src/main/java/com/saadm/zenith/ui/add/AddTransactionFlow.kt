package com.saadm.zenith.ui.add

import com.saadm.zenith.ui.components.rememberHaptics
import com.saadm.zenith.ui.components.categoryIcon
import com.saadm.zenith.ui.components.Lu
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.saadm.zenith.data.entity.CategoryEntity
import com.saadm.zenith.ui.settings.DEFAULT_TRANSITION_DURATION_MILLIS
import com.saadm.zenith.ui.settings.DEFAULT_TRANSITION_STYLE
import com.saadm.zenith.ui.settings.TransitionStyle
import com.saadm.zenith.data.entity.AccountBalance
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.transaction.dayLabel
import com.saadm.zenith.ui.common.PalettePreview
import com.saadm.zenith.ui.common.shareText
import com.saadm.zenith.ui.components.DateChips
import com.saadm.zenith.ui.components.FilterChip
import com.saadm.zenith.ui.components.PrimaryButton
import com.saadm.zenith.ui.components.SecondaryButton
import com.saadm.zenith.ui.components.SegmentedControl
import com.saadm.zenith.ui.components.ZenithBottomSheet
import com.saadm.zenith.ui.components.ZenithTextButton
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors
import java.time.LocalDate

// In the order they are walked, which decides the way each one slides in.
private enum class Step { Amount, Person, Who, Split }

/** What stands in place of the number pad. */
private enum class Panel { Pad, Note, Category, Date, Account }

// Four rows of keys, the save key and the gaps between them.
private val padHeight = 332.dp

/** Add or edit an entry: the amount first, then the details. */
@Composable
fun AddTransactionFlow(
    onDismissRequest: () -> Unit,
    transitionDurationMillis: Int = DEFAULT_TRANSITION_DURATION_MILLIS,
    transitionStyle: TransitionStyle = DEFAULT_TRANSITION_STYLE,
    viewModel: AddTxnViewModel = hiltViewModel()
) {
    val form by viewModel.form.collectAsState()
    val options by viewModel.options.collectAsState()
    val saved by viewModel.saved.collectAsState()
    val draftHint by viewModel.draftHint.collectAsState()
    var step by rememberSaveable { mutableStateOf(Step.Amount) }
    var panel by rememberSaveable { mutableStateOf(Panel.Pad) }
    val fades = transitionStyle.fades
    val slides = transitionStyle.slides
    val context = LocalContext.current

    val haptics = rememberHaptics()
    LaunchedEffect(saved) {
        val done = saved ?: return@LaunchedEffect
        haptics.click()
        done.request?.let(context::shareText)
        onDismissRequest()
    }
    // Only a new expense can be split.
    val canSplit = !viewModel.isEdit && form.type == TxnType.EXPENSE
    val next = form.amountNext(viewModel.isEdit, viewModel.isRepeat)
    // A due moves no money, so it has no account.
    val shownPanel = if (panel == Panel.Account && form.kind == AddKind.Owed) Panel.Pad else panel

    val title = when {
        viewModel.isEdit -> "Edit transaction"
        viewModel.isRepeat -> "Repeat transaction"
        else -> "Add transaction"
    }
    ZenithBottomSheet(onDismissRequest, fill = true) {
        BackHandler(enabled = step != Step.Amount || shownPanel != Panel.Pad) {
            when (step) {
                Step.Amount -> panel = Panel.Pad
                Step.Split -> step = Step.Who
                Step.Person, Step.Who -> step = Step.Amount
            }
        }
        AnimatedContent(
            targetState = step,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val towards = if (targetState > initialState) SlideDirection.Left else SlideDirection.Right
                val spec = tween<IntOffset>(transitionDurationMillis)
                val fade = tween<Float>(transitionDurationMillis)
                ((if (slides) slideIntoContainer(towards, spec) else EnterTransition.None) +
                    if (fades) fadeIn(fade) else EnterTransition.None) togetherWith
                    ((if (slides) slideOutOfContainer(towards, spec) else ExitTransition.None) +
                        if (fades) fadeOut(fade) else ExitTransition.None)
            },
            label = "step"
        ) { shown ->
            val name = when (shown) {
                Step.Amount -> title
                Step.Person -> "Choose person"
                Step.Who -> "Who's sharing"
                Step.Split -> "How to split"
            }
            StepPage(name, spread = shown == Step.Amount) {
                when (shown) {
                    Step.Amount -> AmountStep(
                        title = title,
                        onClose = onDismissRequest,
                        draftHint = draftHint,
                        form = form,
                        categories = options.categoriesFor(form),
                        defaultCategory = options.defaultFor(form),
                        payeeName = options.payees.firstOrNull { it.id == form.payeeId }?.name,
                        accounts = options.accounts,
                        today = viewModel.today,
                        onChange = viewModel::change,
                        onText = viewModel::setText,
                        panel = shownPanel,
                        onPanel = { panel = it },
                        panelMillis = transitionDurationMillis * 2 / 3,
                        // A new due or payment is asked about after the amount, so it has no chip here.
                        showPerson = form.needsPayee && (viewModel.isEdit || viewModel.isRepeat),
                        canSplit = canSplit,
                        next = next,
                        onPerson = { step = Step.Person },
                        onProceed = {
                            when (next) {
                                AmountNext.Save -> viewModel.save()
                                AmountNext.Person -> step = Step.Person
                                AmountNext.Sharing -> step = Step.Who
                            }
                        }
                    )
                    Step.Person -> PersonStep(
                        form = form,
                        payees = options.payees,
                        saveLabel = saveLabel(form),
                        onChange = viewModel::change,
                        onAddPerson = { person -> viewModel.addPayee(person) { f, id -> f.copy(payeeId = id) } },
                        onBack = { step = Step.Amount },
                        onSave = viewModel::save
                    )
                    Step.Who -> WhoStep(
                        form = form,
                        payees = options.payees,
                        onChange = viewModel::change,
                        onAddPerson = { person -> viewModel.addPayee(person) { f, id -> f.copy(people = f.people + id) } },
                        onBack = { step = Step.Amount },
                        onNext = { step = Step.Split }
                    )
                    Step.Split -> SplitStep(
                        form = form,
                        payees = options.payees,
                        onChange = viewModel::change,
                        onBack = { step = Step.Who },
                        onSave = viewModel::saveSplit
                    )
                }
            }
        }
    }
}

/** One step, filling the sheet and scrolling on its own. With [spread] its parts share out the height. */
@Composable
private fun StepPage(name: String, spread: Boolean, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().semantics { paneTitle = name }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = ZenithSpacing.space4)
                .padding(bottom = ZenithSpacing.space4),
            verticalArrangement = if (spread) Arrangement.SpaceBetween else Arrangement.spacedBy(ZenithSpacing.space3),
            content = content
        )
    }
}

private fun saveLabel(form: AddForm): String {
    val what = when (form.type) {
        TxnType.EXPENSE -> "expense"
        TxnType.INCOME -> "income"
        TxnType.DUE_TO, TxnType.DUE_FROM -> "due"
        else -> "payment"
    }
    return "Save $what" + (form.paise?.let { " · ${MoneyFormatter.format(it).text}" } ?: "")
}

internal fun directionLabel(type: TxnType): String = when (type) {
    TxnType.DUE_TO -> "They owe me"
    TxnType.DUE_FROM -> "I owe them"
    TxnType.SETTLEMENT_TO -> "I paid"
    else -> "They paid"
}

@Composable
private fun KindSwitch(form: AddForm, onChange: ((AddForm) -> AddForm) -> Unit) {
    val kinds = AddKind.entries
    SegmentedControl(
        options = kinds.map { it.label },
        selectedIndex = kinds.indexOf(form.kind),
        onSelect = { index ->
            val kind = kinds[index]
            if (kind != form.kind) {
                onChange { it.copy(type = kind.types.first(), categoryId = null, categoryPicked = false) }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectionChips(form: AddForm, onChange: ((AddForm) -> AddForm) -> Unit) {
    if (form.kind.types.size <= 1) return
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)
    ) {
        form.kind.types.forEach { type ->
            FilterChip(directionLabel(type), form.type == type, { onChange { it.copy(type = type) } })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmountStep(
    title: String,
    onClose: () -> Unit,
    draftHint: Boolean,
    form: AddForm,
    categories: List<CategoryEntity>,
    defaultCategory: Long?,
    payeeName: String?,
    accounts: List<AccountBalance>,
    today: LocalDate,
    onChange: ((AddForm) -> AddForm) -> Unit,
    onText: (String) -> Unit,
    panel: Panel,
    onPanel: (Panel) -> Unit,
    panelMillis: Int,
    showPerson: Boolean,
    canSplit: Boolean,
    next: AmountNext,
    onPerson: () -> Unit,
    onProceed: () -> Unit
) {
    val colors = zenithColors()
    val gap = Arrangement.spacedBy(ZenithSpacing.space3)
    fun toggle(wanted: Panel) = onPanel(if (panel == wanted) Panel.Pad else wanted)
    Column(verticalArrangement = gap) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(44.dp).background(colors.surfaceSunken, CircleShape)
            ) {
                Icon(painterResource(Lu.lucide_ic_x), contentDescription = "Close $title", tint = colors.ink, modifier = Modifier.size(20.dp))
            }
            Box(Modifier.weight(1f)) { KindSwitch(form, onChange) }
        }
        DirectionChips(form, onChange)
    }

    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = gap, horizontalAlignment = Alignment.CenterHorizontally) {
        if (title != "Add transaction") Text(title, style = ZenithType.caption, color = colors.inkMuted)
        val shown = displayAmount(form.amount)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = colors.inkMuted, fontSize = ZenithType.heading.fontSize)) { append("₹ ") }
                append(shown)
            },
            style = ZenithType.display.copy(fontSize = 56.sp, lineHeight = 64.sp),
            color = if (form.amount.isEmpty()) colors.inkMuted else colors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = "$shown rupees"
                liveRegion = LiveRegionMode.Polite
            }
        )
        val sum = form.paise
        if (isSum(form.amount) && sum != null) {
            Text("= ${MoneyFormatter.format(sum).text}", style = ZenithType.bodyStrong, color = colors.ink)
        }
        if (panel == Panel.Note) {
            NoteField(form.text, onText) { onPanel(Panel.Pad) }
        } else {
            FilterChip(form.text.ifBlank { "Add note" }, false, { onPanel(Panel.Note) }, icon = Lu.lucide_ic_text_align_start)
        }
        if (form.amount.isNotEmpty() && draftHint) {
            Text("Closing keeps this as a draft", style = ZenithType.caption, color = colors.inkMuted)
        }
        // A zero amount needs no telling off before anything is typed. A missing person is asked for next.
        if (form.amount.isNotEmpty() && form.paise == null) {
            form.problem?.let { Text(it, style = ZenithType.caption, color = colors.inkMuted) }
        }
    }

    Column(verticalArrangement = gap) {
        // What it is on the left, when and how on the right, so a long name never pushes the others about.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
            val rows = Arrangement.spacedBy(ZenithSpacing.space2)
            Column(Modifier.weight(1f), verticalArrangement = rows) {
                effectiveCategory(categories, form.categoryId, defaultCategory)?.let { category ->
                    FilterChip(
                        category.name,
                        false,
                        { toggle(Panel.Category) },
                        Modifier.semantics { contentDescription = "Category: ${category.name}. Change" },
                        icon = categoryIcon(category.emoji)?.image ?: Lu.lucide_ic_tag
                    )
                }
                // A due moves no money, so it has no account.
                if (form.kind != AddKind.Owed) {
                    val accountName = accounts.firstOrNull { it.id == form.accountId }?.name
                    FilterChip(accountName ?: "Paid with", false, { toggle(Panel.Account) }, icon = Lu.lucide_ic_wallet)
                }
                if (showPerson) FilterChip(payeeName ?: "Choose person", false, onPerson, icon = Lu.lucide_ic_user)
            }
            Column(verticalArrangement = rows, horizontalAlignment = Alignment.End) {
                FilterChip(dayLabel(form.date, today), false, { toggle(Panel.Date) }, icon = Lu.lucide_ic_calendar)
                if (canSplit) {
                    FilterChip("Split", form.split, { onChange { it.copy(split = !it.split) } }, icon = Lu.lucide_ic_split)
                }
            }
        }
        AnimatedContent(
            targetState = panel,
            transitionSpec = {
                (fadeIn(tween(panelMillis)) + slideInVertically(tween(panelMillis)) { it / 8 }) togetherWith
                    fadeOut(tween(panelMillis)) using SizeTransform(clip = false)
            },
            label = "panel"
        ) { shown ->
            // Date and account keep the pad's height so the chips stay put; a note has the keyboard there instead.
            val height = if (shown == Panel.Note) 0.dp else padHeight
            Box(Modifier.fillMaxWidth().heightIn(min = height)) {
                when (shown) {
                    Panel.Pad -> NumPad(
                        onKey = { key -> onChange { it.copy(amount = typeKey(it.amount, key)) } },
                        saveLabel = if (next == AmountNext.Save) saveLabel(form) else "Next",
                        canSave = form.paise != null,
                        onSave = onProceed,
                        proceeds = next != AmountNext.Save
                    )
                    Panel.Note -> Unit
                    Panel.Category -> CategoryWheel(
                        categories,
                        effectiveCategory(categories, form.categoryId, defaultCategory)?.id,
                        onPick = { id -> onChange { it.copy(categoryId = id, categoryPicked = true) } },
                        onDone = { onPanel(Panel.Pad) }
                    )
                    Panel.Date -> DateChips(form.date, today) { date ->
                        onChange { it.copy(date = date) }
                        onPanel(Panel.Pad)
                    }
                    Panel.Account -> AccountPanel(accounts, form.accountId) { id ->
                        onChange { it.copy(accountId = id) }
                        onPanel(Panel.Pad)
                    }
                }
            }
        }
    }
}

/** The note chip while it is being typed in: same place, same shape. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteField(text: String, onText: (String) -> Unit, onDone: () -> Unit) {
    val colors = zenithColors()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Held here so the cursor starts after what is already written.
    var value by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // Dismissing the keyboard finishes the note, so one Back is enough.
    val keyboardUp = WindowInsets.isImeVisible
    var wasUp by remember { mutableStateOf(false) }
    LaunchedEffect(keyboardUp) {
        if (keyboardUp) wasUp = true else if (wasUp) onDone()
    }
    BasicTextField(
        value = value,
        onValueChange = {
            value = it
            if (it.text != text) onText(it.text)
        },
        modifier = Modifier.width(IntrinsicSize.Max).widthIn(min = 200.dp).focusRequester(focus),
        singleLine = true,
        textStyle = ZenithType.body.copy(color = colors.ink),
        cursorBrush = SolidColor(colors.link),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            keyboard?.hide()
            onDone()
        }),
        decorationBox = { field ->
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .background(colors.surfaceSunken, CircleShape)
                    .padding(horizontal = ZenithSpacing.space3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)
            ) {
                Icon(painterResource(Lu.lucide_ic_text_align_start), contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                Box {
                    if (value.text.isEmpty()) Text("Merchant or note", style = ZenithType.body, color = colors.inkMuted)
                    field()
                }
            }
        }
    )
}

/** Tapping the chosen account again clears it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountPanel(accounts: List<AccountBalance>, chosen: Long?, onPick: (Long?) -> Unit) {
    if (accounts.isEmpty()) {
        Text("No accounts yet", style = ZenithType.caption, color = zenithColors().inkMuted)
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2),
        verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)
    ) {
        accounts.forEach { account ->
            val selected = chosen == account.id
            FilterChip(account.name, selected, { onPick(if (selected) null else account.id) })
        }
    }
}

@Preview
@Composable
private fun AmountStepPreview() {
    val today = LocalDate.of(2026, 10, 20)
    val categories = listOf(CategoryEntity(1, "Food", "", "#000000", TxnType.EXPENSE, 0))
    PalettePreview {
        Column(verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space3)) {
            AmountStep(
                "Add transaction", {}, true, AddForm(today, amount = "2450", categoryId = 1), categories, 1, null,
                emptyList(), today, {}, {}, Panel.Pad, {}, 200, false, true, AmountNext.Save, {}, {}
            )
        }
    }
}
