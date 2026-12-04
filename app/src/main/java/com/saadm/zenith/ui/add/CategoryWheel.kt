package com.saadm.zenith.ui.add

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.saadm.zenith.data.entity.CategoryEntity
import com.saadm.zenith.ui.components.Lu
import com.saadm.zenith.ui.components.categoryIcon
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

private val rowHeight = 52.dp
private const val ROWS = 5

// Enough turns either way that nobody reaches an end.
private const val TURNS = 1_000

// A fling past either end must not carry on into the sheet and drag it shut.
private val keepScroll = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

/** A drum of categories: whatever rests in the middle is chosen. Tapping the middle one closes it. */
@Composable
fun CategoryWheel(categories: List<CategoryEntity>, chosenId: Long?, onPick: (Long) -> Unit, onDone: () -> Unit) {
    val colors = zenithColors()
    // With too few to fill the drum it stops at its ends, so nothing shows twice.
    val loops = categories.size >= ROWS
    val count = if (loops) categories.size * TURNS else categories.size
    val start = remember {
        categories.indexOfFirst { it.id == chosenId }.coerceAtLeast(0) + if (loops) categories.size * (TURNS / 2) else 0
    }
    val state = rememberLazyListState(start)
    val half = with(LocalDensity.current) { rowHeight.toPx() / 2 }
    val middle by remember {
        derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > half) 1 else 0 }
    }
    val current by rememberUpdatedState(categories)
    val pick by rememberUpdatedState(onPick)
    val view = LocalView.current
    // The first value is where it opened, which is not a choice.
    LaunchedEffect(Unit) {
        snapshotFlow { middle }.drop(1).collect { index ->
            current.getOrNull(index % current.size.coerceAtLeast(1))?.let {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                pick(it.id)
            }
        }
    }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth().height(rowHeight * ROWS), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(rowHeight).background(colors.surfaceSunken, CircleShape))
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(vertical = rowHeight * (ROWS / 2)),
            modifier = Modifier.fillMaxWidth().height(rowHeight * ROWS).nestedScroll(keepScroll)
        ) {
            items(count) { index ->
                val category = categories[index % categories.size]
                val away = abs(index - middle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .alpha(if (away == 0) 1f else if (away == 1) 0.6f else 0.3f)
                        .selectable(selected = away == 0) {
                            if (away == 0) onDone() else scope.launch { state.animateScrollToItem(index) }
                        },
                    horizontalArrangement = Arrangement.spacedBy(ZenithSpacing.space2, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painterResource(categoryIcon(category.emoji)?.image ?: Lu.lucide_ic_tag),
                        contentDescription = null,
                        tint = colors.ink,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(category.name, style = if (away == 0) ZenithType.subheading else ZenithType.body, color = colors.ink, maxLines = 1)
                }
            }
        }
    }
}
