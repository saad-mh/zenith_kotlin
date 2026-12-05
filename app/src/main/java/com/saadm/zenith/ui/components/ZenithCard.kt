package com.saadm.zenith.ui.components

import com.saadm.zenith.ui.theme.ZenithType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.saadm.zenith.ui.theme.ZenithSpacing
import com.saadm.zenith.ui.theme.zenithColors

/** A flat tile: soft fill, no border, large radius. With [onClick] the whole tile is the button. */
@Composable
fun ZenithCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(zenithColors().surfaceRaised, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(ZenithSpacing.space4),
        content = content
    )
}

/**
 * The heading of a card that opens a page when tapped. The chevron says so without a button, which would
 * stand taller than the title and push everything down.
 */
@Composable
fun CardHeader(title: String) {
    val colors = zenithColors()
    Row(Modifier.fillMaxWidth().padding(bottom = ZenithSpacing.space2), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = ZenithType.subheading, color = colors.ink, modifier = Modifier.weight(1f).semantics { heading() })
        Icon(painterResource(Lu.lucide_ic_chevron_right), contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(18.dp))
    }
}
