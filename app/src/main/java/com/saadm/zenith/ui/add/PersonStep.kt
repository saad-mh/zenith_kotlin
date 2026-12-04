package com.saadm.zenith.ui.add

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.saadm.zenith.domain.model.MoneyFormatter
import com.saadm.zenith.domain.model.Payee
import com.saadm.zenith.ui.components.Avatar
import com.saadm.zenith.ui.components.ListRow
import com.saadm.zenith.ui.components.Lu
import com.saadm.zenith.ui.components.PrimaryButton
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors

/** Who a due or a payment is with. Tapping only selects; the button saves. */
@Composable
fun PersonStep(
    form: AddForm,
    payees: List<Payee>,
    saveLabel: String,
    onChange: ((AddForm) -> AddForm) -> Unit,
    onAddPerson: (String) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    val colors = zenithColors()
    StepHeader("Who is it with?", "Back to amount", onBack)
    form.paise?.let {
        Text("${MoneyFormatter.format(it).text} · ${directionLabel(form.type)}", style = ZenithType.caption, color = colors.inkMuted)
    }
    payees.forEach { payee ->
        val chosen = form.payeeId == payee.id
        ListRow(
            title = payee.name,
            modifier = Modifier.semantics { selected = chosen },
            leading = { Avatar(payee.name, Modifier.clearAndSetSemantics {}) },
            trailing = if (chosen) {
                { Icon(painterResource(Lu.lucide_ic_check), contentDescription = null, tint = colors.link, modifier = Modifier.size(20.dp)) }
            } else null,
            onClick = { onChange { it.copy(payeeId = payee.id) } }
        )
    }
    NewPersonRow(onAddPerson)
    PrimaryButton(saveLabel, onSave, Modifier.fillMaxWidth(), enabled = form.problem == null)
}
