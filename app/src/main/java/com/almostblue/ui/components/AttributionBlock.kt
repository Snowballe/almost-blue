package com.almostblue.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.almostblue.data.camptocamp.C2cAttribution
import com.almostblue.ui.screens.Link
import com.almostblue.ui.screens.attributionModel
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing

/**
 * Attribution exigée par les CGU de l'API Camptocamp : source camptocamp.org,
 * licence CC BY-SA avec lien, et « Modifier sur Camptocamp » par document affiché.
 */
@Composable
fun AttributionBlock(attributions: List<C2cAttribution>, modifier: Modifier = Modifier) {
    val model = attributionModel(attributions) ?: return
    val colors = AppTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    ) {
        Row {
            Text("Données : ", fontSize = FontSize.sm, color = colors.textMuted)
            LinkText(model.source)
        }
        Row(Modifier.padding(top = 2.dp)) {
            Text("Licence : ", fontSize = FontSize.sm, color = colors.textMuted)
            model.licenses.forEachIndexed { i, license ->
                if (i > 0) Text(", ", fontSize = FontSize.sm, color = colors.textMuted)
                LinkText(license)
            }
        }
        for (link in model.editLinks) {
            LinkText(link, Modifier.padding(top = Spacing.xs))
        }
    }
}

@Composable
private fun LinkText(link: Link, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Text(
        link.label,
        fontSize = FontSize.sm,
        color = AppTheme.colors.accent,
        textDecoration = TextDecoration.Underline,
        modifier = modifier.clickable { runCatching { uriHandler.openUri(link.url) } },
    )
}
