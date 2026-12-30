package com.almostblue.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
        for (link in model.editLinks) LinkButton(link)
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
