package com.almostblue.ui.components

import com.almostblue.ui.screens.deName
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.almostblue.ui.theme.AppTheme

/**
 * Étoile de suivi (favori) : bouton bascule M3 de 48 dp.
 * [name] nomme le secteur pour les lecteurs d'écran (« Suivre les alertes d'Autoroute »).
 */
@Composable
fun FavoriteButton(
    isFav: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    name: String? = null,
) {
    val colors = AppTheme.colors
    IconToggleButton(
        checked = isFav,
        onCheckedChange = { onToggle() },
        modifier = modifier.semantics { stateDescription = if (isFav) "Suivi" else "Non suivi" },
    ) {
        Icon(
            if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = if (name != null) "Suivre les alertes ${deName(name)}" else "Suivre ce secteur",
            tint = if (isFav) colors.favorite else colors.textMuted,
        )
    }
}
