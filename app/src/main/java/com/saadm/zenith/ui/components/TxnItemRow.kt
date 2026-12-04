package com.saadm.zenith.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.saadm.zenith.data.entity.TxnType
import com.saadm.zenith.domain.transaction.TxnItem
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors
import kotlin.math.roundToInt

/**
 * A transaction in a list: its name, at most one quiet line, and the signed amount. Swiping left uncovers
 * a Delete button that calls [onDelete]; a long press asks for [onDetails]. Both are also screen reader
 * actions. [swiped] holds the id of the one row standing open, so rows that share it close each other.
 */
@Composable
fun TxnItemRow(
    item: TxnItem,
    modifier: Modifier = Modifier,
    caption: String? = null,
    onClick: (() -> Unit)? = null,
    onDetails: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    swiped: MutableState<Long?> = remember { mutableStateOf(null) }
) {
    val actions = listOfNotNull(
        onDetails?.let { CustomAccessibilityAction("Details") { it(); true } },
        onDelete?.let { CustomAccessibilityAction("Delete") { it(); true } }
    )
    val row: @Composable (Modifier) -> Unit = { rowModifier ->
        ListRow(
            title = item.title,
            modifier = rowModifier.semantics { customActions = actions },
            subtitle = item.detail.ifEmpty { null },
            leading = {
                // Entries with people show who; transfers an arrow, their category being automatic; the rest their category.
                when {
                    item.txn.type == TxnType.TRANSFER_IN || item.txn.type == TxnType.TRANSFER_OUT -> TransferBadge()
                    item.people.size > 1 -> AvatarStack(item.people, maxVisible = 2)
                    item.people.size == 1 -> Avatar(item.people.first())
                    else -> CategoryBadge(item.categoryIcon, item.category)
                }
            },
            trailing = {
                AmountText(
                    amount = item.signedAmount,
                    signed = true,
                    tone = if (item.signedAmount > 0) AmountTone.Positive else AmountTone.Neutral
                )
            },
            trailingCaption = caption,
            // With a row standing open, a tap only closes it.
            onClick = onClick?.let { open -> { if (swiped.value != null) swiped.value = null else open() } },
            onLongClick = onDetails,
            titleLines = 1
        )
    }
    if (onDelete == null) {
        row(modifier)
    } else {
        SwipeToDelete(
            open = swiped.value == item.txn.id,
            onOpen = { wanted ->
                if (wanted) swiped.value = item.txn.id else if (swiped.value == item.txn.id) swiped.value = null
            },
            onDelete = {
                swiped.value = null
                onDelete()
            },
            modifier = modifier
        ) { row(it) }
    }
}

@Composable
private fun TransferBadge() {
    val colors = zenithColors()
    Box(Modifier.size(40.dp).background(colors.surfaceSunken, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
        Icon(painterResource(Lu.lucide_ic_arrow_left_right), contentDescription = null, tint = colors.ink, modifier = Modifier.size(20.dp))
    }
}

/** Dragging left uncovers a Delete button, which stays until it is tapped, swiped shut or another row opens. */
@Composable
private fun SwipeToDelete(
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
    content: @Composable (Modifier) -> Unit
) {
    val colors = zenithColors()
    val button = with(LocalDensity.current) { 88.dp.toPx() }
    val gap = with(LocalDensity.current) { ZenithSpacing.space3.toPx() }
    val rest = button + gap
    val fling = with(LocalDensity.current) { 400.dp.toPx() }
    var offset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val showing by remember { derivedStateOf { offset < 0f } }
    val view = LocalView.current
    // The one place the row settles. A new drag restarts it, so it can never be left part way.
    LaunchedEffect(open, dragging) {
        if (!dragging) animate(offset, if (open) -rest else 0f) { value, _ -> offset = value }
    }
    val drag = rememberDraggableState { delta -> offset = (offset + delta).coerceIn(-rest * 1.25f, 0f) }
    Box(
        modifier.draggable(
            drag,
            Orientation.Horizontal,
            onDragStarted = { dragging = true },
            onDragStopped = { velocity ->
                val wanted = when {
                    velocity < -fling -> true
                    velocity > fling -> false
                    else -> offset < -rest / 2
                }
                if (wanted && !open) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onOpen(wanted)
                dragging = false
            }
        )
    ) {
        if (showing) {
            // Grows into the space the row leaves, with a gap so the two never touch.
            Box(Modifier.matchParentSize().padding(vertical = ZenithSpacing.space1), contentAlignment = Alignment.CenterEnd) {
                Column(
                    Modifier
                        .fillMaxHeight()
                        .layout { measurable, constraints ->
                            val width = (-offset - gap).roundToInt().coerceAtLeast(0)
                            val placed = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                            layout(width, placed.height) { placed.place(0, 0) }
                        }
                        .clip(MaterialTheme.shapes.medium)
                        .background(colors.negative)
                        .clickable(role = Role.Button, onClick = onDelete)
                        .graphicsLayer { alpha = (-offset / (rest / 2)).coerceIn(0f, 1f) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(painterResource(Lu.lucide_ic_trash_2), contentDescription = null, tint = colors.surface, modifier = Modifier.size(18.dp))
                    Text("Delete", style = ZenithType.caption, color = colors.surface, maxLines = 1, softWrap = false)
                }
            }
        }
        content(
            Modifier
                .offset { IntOffset(offset.roundToInt(), 0) }
                .background(colors.surface)
        )
    }
}
