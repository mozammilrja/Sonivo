package com.sonivo.core.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonivo.core.model.AudioTrack
import com.sonivo.core.model.Rights

/** Opens a web page; only https addresses leave the app. */
@Composable
fun rememberOpenWeb(): (String) -> Unit {
    val context = LocalContext.current
    return { url -> if (url.startsWith("https://")) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)) } }
}

@Composable
fun AudioTrack.sourceName() = LocalProviders.current[providerId]?.name.orEmpty()

/** Where a recording comes from and under which licence, with links to both. */
@Composable
fun SourceCredit(providerId: String, rights: Rights, sourceUrl: String?, modifier: Modifier = Modifier) {
    val c = Sonivo.colors
    val open = rememberOpenWeb()
    val name = LocalProviders.current[providerId]?.name ?: return
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.elevated).padding(horizontal = Space.page, vertical = Space.s12)) {
        SText("Source: $name", style = Type.label, weight = FontWeight.SemiBold)
        if (rights.licence.isNotBlank()) SText("Licence: ${rights.licence}", Modifier.padding(top = Space.xs), Type.label, c.textSecondary)
        if (rights.attribution.isNotBlank()) SText(rights.attribution, Modifier.padding(top = Space.xs), Type.label, c.textSecondary)
        Row(Modifier.offset(x = -Space.sm)) {
            sourceUrl?.let { TextAction("Original page", { open(it) }, color = c.primary) }
            rights.licenceUrl?.let { TextAction("Licence text", { open(it) }, color = c.primary) }
        }
    }
}

/** A filter chip that opens its choices. */
@Composable
fun <T> ChoiceChip(label: String, options: List<Pair<T, String>>, selected: T, neutral: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(contentAlignment = Alignment.Center) {
        Chip((if (selected == neutral) label else options.firstOrNull { it.first == selected }?.second ?: label) + " ▾", selected != neutral, { open = true })
        DropdownMenu(open, { open = false }, containerColor = Sonivo.colors.elevated) { options.forEach { (value, text) -> DropdownMenuItem({ SText(text, color = if (value == selected) Sonivo.colors.primary else Sonivo.colors.textPrimary) }, { open = false; onSelect(value) }) } }
    }
}
