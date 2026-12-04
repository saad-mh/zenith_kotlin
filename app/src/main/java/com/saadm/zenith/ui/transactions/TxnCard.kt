package com.saadm.zenith.ui.transactions

import com.saadm.zenith.ui.components.Lu
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.saadm.zenith.domain.transaction.TxnItem
import com.saadm.zenith.domain.transaction.dayLabel
import com.saadm.zenith.ui.common.toLocalDate
import com.saadm.zenith.ui.components.DayHeader
import com.saadm.zenith.ui.components.TxnItemRow
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors
import java.time.LocalDate

/** A few entries under their days, for inside a card. [items] are newest first. */
@Composable
fun TxnCardRows(
    items: List<TxnItem>,
    today: LocalDate,
    onOpen: (TxnItem) -> Unit,
    onDetails: (Long) -> Unit,
    onDelete: (Long) -> Unit
) {
    val colors = zenithColors()
    items.groupBy { it.txn.transactedAt.toLocalDate() }.forEach { (date, onDay) ->
        DayHeader(dayLabel(date, today), null)
        onDay.forEach { item ->
            key(item.txn.id) {
                TxnItemRow(
                    item,
                    onClick = { onOpen(item) },
                    onDetails = { onDetails(item.txn.id) },
                    onDelete = { onDelete(item.txn.id) },
                    surface = colors.surfaceRaised
                )
            }
        }
    }
}

/** The line at the foot of a card saying a tap shows the rest. */
@Composable
fun CardFooter(text: String) {
    val link = zenithColors().link
    Row(
        Modifier.fillMaxWidth().padding(top = ZenithSpacing.space3),
        horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = ZenithType.bodyStrong, color = link)
        Icon(painterResource(Lu.lucide_ic_arrow_right), contentDescription = null, tint = link, modifier = Modifier.size(16.dp))
    }
}
