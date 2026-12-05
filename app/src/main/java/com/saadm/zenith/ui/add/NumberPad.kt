package com.saadm.zenith.ui.add

import com.saadm.zenith.ui.components.rememberHaptics
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.saadm.zenith.ui.components.Lu
import com.saadm.zenith.ui.theme.ThemeMode
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.ZenithTheme
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors

/**
 * Digits and backspace with the save key under them. The "+/." key slides the operators and the
 * decimal point in from the right; picking one puts them away.
 */
@Composable
fun NumPad(onKey: (String) -> Unit, saveLabel: String, canSave: Boolean, onSave: () -> Unit, proceeds: Boolean = false) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(MORE, "0", BACKSPACE)
    )
    var open by rememberSaveable { mutableStateOf(false) }
    val spacing = Arrangement.spacedBy(ZenithSpacing.space2)
    Column(Modifier.fillMaxWidth(), verticalArrangement = spacing) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f), verticalArrangement = spacing) {
                rows.forEach { keys ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing) {
                        keys.forEach { key ->
                            PadKey(key, { if (key == MORE) open = !open else onKey(key) }, Modifier.weight(1f), active = key == MORE && open)
                        }
                    }
                }
            }
            AnimatedVisibility(open, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                Operators { key ->
                    onKey(key)
                    open = false
                }
            }
        }
        SaveKey(saveLabel, canSave, onSave, Modifier.fillMaxWidth(), proceeds)
    }
}

private const val MORE = "+/."

private val keyHeight = 60.dp

@Composable
private fun Operators(onPick: (String) -> Unit) {
    val colors = zenithColors()
    val haptics = rememberHaptics()
    Column(
        Modifier
            .padding(start = ZenithSpacing.space2)
            .width(56.dp)
            .height(keyHeight * 4 + ZenithSpacing.space2 * 3)
            .clip(CircleShape)
            .background(colors.surfaceSunken)
            .padding(vertical = ZenithSpacing.space2)
    ) {
        listOf(PLUS, MINUS_KEY, TIMES, DIVIDE, ".").forEach { key ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(role = Role.Button) {
                        haptics.tick()
                        onPick(key)
                    }
                    .semantics { contentDescription = describe(key) },
                contentAlignment = Alignment.Center
            ) {
                Text(symbol(key), style = ZenithType.heading, color = colors.ink)
            }
        }
    }
}

private fun describe(key: String): String = when (key) {
    BACKSPACE -> "Backspace"
    MORE -> "Operators and decimal point"
    "." -> "Decimal point"
    PLUS -> "Plus"
    MINUS_KEY -> "Minus"
    TIMES -> "Times"
    DIVIDE -> "Divide"
    else -> key
}

@Composable
private fun PadKey(key: String, onClick: () -> Unit, modifier: Modifier, active: Boolean = false) {
    val colors = zenithColors()
    val shape = MaterialTheme.shapes.medium
    val haptics = rememberHaptics()
    val quiet = active || key == BACKSPACE || key == MORE
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = keyHeight)
            .clip(if (active) CircleShape else shape)
            .background(if (quiet) colors.surfaceSunken else colors.surfaceRaised)
            .clickable(role = Role.Button) {
                haptics.tick()
                onClick()
            }
            .semantics { contentDescription = describe(key) },
        contentAlignment = Alignment.Center
    ) {
        if (key == BACKSPACE) {
            Icon(painterResource(Lu.lucide_ic_delete), contentDescription = null, tint = colors.ink)
        } else {
            Text(key, style = ZenithType.heading, color = colors.ink)
        }
    }
}

@Composable
private fun SaveKey(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier, proceeds: Boolean) {
    val colors = zenithColors()
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = keyHeight)
            .clip(shape)
            .background(if (enabled) colors.ink else colors.surfaceSunken, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(if (proceeds) Lu.lucide_ic_arrow_right else Lu.lucide_ic_check),
            contentDescription = null,
            tint = if (enabled) colors.surface else colors.inkMuted,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewNumPad() {
    ZenithTheme(mode = ThemeMode.Dark) {
        NumPad(onKey = {}, saveLabel = "Save", canSave = true, onSave = {})
    }
}
