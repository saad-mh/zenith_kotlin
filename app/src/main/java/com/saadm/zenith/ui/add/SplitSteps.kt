package com.saadm.zenith.ui.add

import com.saadm.zenith.ui.components.Lu
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import com.saadm.zenith.ui.components.ZenithTextField
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.model.Payee
import com.saadm.zenith.domain.model.SplitMode
import com.saadm.zenith.domain.split.YOU
import com.saadm.zenith.ui.components.AmountField
import com.saadm.zenith.ui.components.AmountText
import com.saadm.zenith.ui.components.AmountTone
import com.saadm.zenith.ui.components.Avatar
import com.saadm.zenith.ui.components.FilterChip
import com.saadm.zenith.ui.components.ListRow
import com.saadm.zenith.ui.components.PrimaryButton
import com.saadm.zenith.ui.components.SegmentedControl
import com.saadm.zenith.ui.components.ZenithSwitch
import com.saadm.zenith.ui.components.ZenithTextButton
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors

/** One step back, as a chevron. */
@Composable
fun BackButton(description: String, onBack: () -> Unit) {
    val colors = zenithColors()
    IconButton(onClick = onBack, modifier = Modifier.size(44.dp).background(colors.surfaceSunken, CircleShape)) {
        Icon(painterResource(Lu.lucide_ic_chevron_left), contentDescription = description, tint = colors.ink, modifier = Modifier.size(20.dp))
    }
}

/** The chevron with the step's heading beside it. */
@Composable
fun StepHeader(heading: String, backDescription: String, onBack: () -> Unit, style: TextStyle = ZenithType.subheading) {
    // The top padding keeps the round button clear of the edge the step scrolls under.
    Row(Modifier.padding(top = ZenithSpacing.space1), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space3)) {
        BackButton(backDescription, onBack)
        Text(heading, style = style, color = zenithColors().ink)
    }
}

/** A field and button that creates a person and selects them. */
@Composable
fun NewPersonRow(onAdd: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ZenithTextField(name, { name = it }, "New person", Modifier.weight(1f))
        ZenithTextButton(
            "Add",
            {
                onAdd(name)
                name = ""
            },
            enabled = name.isNotBlank()
        )
    }
}

@Composable
fun WhoStep(
    form: AddForm,
    payees: List<Payee>,
    onChange: ((AddForm) -> AddForm) -> Unit,
    onAddPerson: (String) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val colors = zenithColors()
    StepHeader("Who's in this one?", "Back to amount", onBack)
    payees.forEach { payee ->
        val chosen = payee.id in form.people
        ListRow(
            title = payee.name,
            leading = { Avatar(payee.name, Modifier.clearAndSetSemantics {}) },
            trailing = {
                FilterChip(
                    if (chosen) "In" else "Add",
                    chosen,
                    { onChange { it.copy(people = if (chosen) it.people - payee.id else it.people + payee.id) } },
                    Modifier.semantics { contentDescription = "Share with ${payee.name}" }
                )
            }
        )
    }
    NewPersonRow(onAddPerson)
    PrimaryButton("Next · Split", onNext, Modifier.fillMaxWidth(), enabled = form.people.isNotEmpty())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitStep(
    form: AddForm,
    payees: List<Payee>,
    onChange: ((AddForm) -> AddForm) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    val colors = zenithColors()
    val total = form.paise ?: 0L
    val names = payees.associate { it.id to it.name }
    val people = form.people
    val shares = form.shares()
    val othersOwe = shares?.values?.sum() ?: 0L

    StepHeader(MoneyFormatter.format(total).text, "Back to who", onBack, ZenithType.display)
    Text("You paid · split ${people.size + 1} ways", style = ZenithType.caption, color = colors.inkMuted)
    SegmentedControl(
        options = listOf("Equally", "By items", "Custom"),
        selectedIndex = form.splitMode.ordinal,
        onSelect = { index -> onChange { it.copy(splitMode = SplitMode.entries[index]) } }
    )

    if (form.splitMode == SplitMode.BY_ITEMS) {
        form.items.forEachIndexed { index, item ->
            fun replace(next: DraftItem) = onChange { it.copy(items = it.items.toMutableList().also { list -> list[index] = next }) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)) {
                AmountField(item.amount, { replace(item.copy(amount = it)) }, Modifier.weight(1f), label = "Item ${index + 1}")
                IconButton(onClick = { onChange { it.copy(items = it.items - item) } }, modifier = Modifier.size(44.dp)) {
                    Icon(painterResource(Lu.lucide_ic_trash_2), contentDescription = "Remove item ${index + 1}", tint = colors.inkMuted, modifier = Modifier.size(20.dp))
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2),
                verticalArrangement = Arrangement.spacedBy(ZenithSpacing.space2)
            ) {
                (listOf(YOU) + people).forEach { id ->
                    val on = id in item.participants
                    FilterChip(
                        if (id == YOU) "You" else names[id] ?: "Someone",
                        on,
                        { replace(item.copy(participants = if (on) item.participants - id else item.participants + id)) }
                    )
                }
            }
        }
        ZenithTextButton(
            "Add item",
            { onChange { it.copy(items = it.items + DraftItem(participants = (listOf(YOU) + it.people).toSet())) } }
        )
        Text("Anything not listed is shared equally.", style = ZenithType.caption, color = colors.inkMuted)
    }

    val custom = form.splitMode == SplitMode.CUSTOM
    if (shares == null) {
        Text("These don't add up to the total.", style = ZenithType.bodyStrong, color = colors.negative)
    }
    // In a custom split each person's row holds its own field, and stays while the figures are wrong.
    if (shares != null || custom) {
        (listOf(YOU) + people).forEach { id ->
            val name = if (id == YOU) "You" else names[id] ?: "Someone"
            val share = shares?.let { if (id == YOU) total - othersOwe else it[id] ?: 0L }
            ListRow(
                title = name,
                subtitle = if (id == YOU) "Your share" else "Owes you",
                leading = if (id == YOU) null else {
                    { Avatar(name, Modifier.clearAndSetSemantics {}) }
                },
                trailing = {
                    if (custom) {
                        ShareField(name, form.custom[id].orEmpty(), share) { next -> onChange { it.copy(custom = it.custom + (id to next)) } }
                    } else {
                        AmountText(share ?: 0L)
                    }
                }
            )
        }
        if (custom) Text("Blank fields share what's left.", style = ZenithType.caption, color = colors.inkMuted)
    }
    if (shares != null) {
        ListRow(
            title = "Others owe you",
            trailing = { AmountText(othersOwe, signed = true, tone = AmountTone.Positive, style = ZenithType.heading) }
        )
        ZenithSwitch(
            "Share a payment request after saving",
            form.sendRequest,
            { on -> onChange { it.copy(sendRequest = on) } }
        )
    }
    PrimaryButton(
        "Save · others owe ${MoneyFormatter.format(othersOwe).text}",
        onSave,
        Modifier.fillMaxWidth(),
        enabled = othersOwe > 0
    )
}

/** One typed share. A blank field shows [left], what it will be saved as. */
@Composable
private fun ShareField(name: String, typed: String, left: Long?, onType: (String) -> Unit) {
    ZenithTextField(
        value = typed,
        onValueChange = onType,
        label = null,
        modifier = Modifier.width(148.dp).semantics { contentDescription = "$name share" },
        prefix = "₹",
        placeholder = left?.let(MoneyFormatter::plain),
        error = if (typed.isNotBlank() && typedShare(typed) == null) "Not an amount" else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    )
}
