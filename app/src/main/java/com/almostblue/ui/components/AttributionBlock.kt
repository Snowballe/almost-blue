package com.almostblue.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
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
    Column(
        modifier
            .fillMaxWidth()
            .background(AppTheme.colors.surface)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
    ) {
        LinkButton(model.source, prefix = "Données : ")
        for (license in model.licenses) LinkButton(license, prefix = "Licence : ")
        LinkButton(model.siteEditLink)
        if (model.sectorEditLinks.isNotEmpty()) {
            // Un lien par document reste exigé : on replie, on ne supprime pas.
            var expanded by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = AppTheme.colors.accent,
                )
                Text(
                    "Modifier un secteur (${model.sectorEditLinks.size})",
                    fontSize = FontSize.sm,
                    color = AppTheme.colors.accent,
                    modifier = Modifier
                        .padding(start = Spacing.xs)
                        .semantics { stateDescription = if (expanded) "Déplié" else "Replié" },
                )
            }
            if (expanded) {
                Column(Modifier.padding(start = Spacing.lg)) {
                    for (link in model.sectorEditLinks) LinkButton(link)
                }
            }
        }
    }
}

/** Lien en TextButton M3 (cible tactile ≥ 48 dp). */
@Composable
private fun LinkButton(link: Link, prefix: String = "") {
    val uriHandler = LocalUriHandler.current
    val colors = AppTheme.colors
    TextButton(onClick = { runCatching { uriHandler.openUri(link.url) } }) {
        Text(
            buildAnnotatedString {
                if (prefix.isNotEmpty()) withStyle(SpanStyle(color = colors.textMuted)) { append(prefix) }
                withStyle(SpanStyle(color = colors.accent, textDecoration = TextDecoration.Underline)) { append(link.label) }
            },
            fontSize = FontSize.sm,
        )
    }
}
