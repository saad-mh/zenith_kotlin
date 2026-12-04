package com.saadm.zenith.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A transaction in a list: its name, at most one quiet line, and the signed amount. Swiping left asks
 * for deletion through [onDelete]; a long press asks for [onDetails]. Both are also screen reader actions.
 */
@Composable
fun TxnItemRow(
    item: TxnItem,
    modifier: Modifier = Modifier,
    caption: String? = null,
    onClick: (() -> Unit)? = null,
    onDetails: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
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
            onClick = onClick,
            onLongClick = onDetails,
            titleLines = 1
        )
    }
    if (onDelete == null) row(modifier) else SwipeToDelete(onDelete, modifier) { row(it) }
}

@Composable
private fun TransferBadge() {
    val colors = zenithColors()
    Box(Modifier.size(40.dp).background(colors.surfaceSunken, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
        Icon(painterResource(Lu.lucide_ic_arrow_left_right), contentDescription = null, tint = colors.ink, modifier = Modifier.size(20.dp))
    }
}

/** Dragging left uncovers "Delete"; letting go past the mark calls [onDelete]. The row always settles back. */
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, modifier: Modifier, content: @Composable (Modifier) -> Unit) {
    val colors = zenithColors()
    val mark = with(LocalDensity.current) { 96.dp.toPx() }
    val gap = with(LocalDensity.current) { ZenithSpacing.space3.toPx() }
    val offset = remember { Animatable(0f) }
    val armed by remember { derivedStateOf { offset.value <= -mark } }
    val showing by remember { derivedStateOf { offset.value < 0f } }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val drag = rememberDraggableState { delta ->
        val next = (offset.value + delta).coerceIn(-mark * 1.5f, 0f)
        if (!armed && next <= -mark) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        scope.launch { offset.snapTo(next) }
    }
    Box(modifier) {
        if (showing) {
            // A pill that grows into the space the row leaves, with a gap so the two never touch.
            Box(Modifier.matchParentSize().padding(vertical = ZenithSpacing.space1), contentAlignment = Alignment.CenterEnd) {
                val ink = if (armed) colors.surface else colors.negative
                Column(
                    Modifier
                        .fillMaxHeight()
                        .layout { measurable, constraints ->
                            val width = (-offset.value - gap).roundToInt().coerceAtLeast(0)
                            val placed = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                            layout(width, placed.height) { placed.place(0, 0) }
                        }
                        .clip(MaterialTheme.shapes.medium)
                        .background(if (armed) colors.negative else colors.surfaceSunken)
                        .graphicsLayer { alpha = (-offset.value / (mark / 2)).coerceIn(0f, 1f) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(painterResource(Lu.lucide_ic_trash_2), contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                    Text("Delete", style = ZenithType.caption, color = ink, maxLines = 1, softWrap = false)
                }
            }
        }
        content(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .background(colors.surface)
                .draggable(drag, Orientation.Horizontal, onDragStopped = {
                    val asked = armed
                    offset.animateTo(0f)
                    if (asked) onDelete()
                })
        )
    }
}
