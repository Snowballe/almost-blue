package com.almostblue.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing
import com.almostblue.ui.theme.scoreGradientColor

/**
 * Légende repliable des pins de la carte : dégradé du score (rouge défavorable →
 * vert grimpable, mêmes couleurs que [scoreGradientColor]) et bleu accent pour
 * « chargement ou pas de données ». Repliée par défaut.
 */
@Composable
fun MapLegend(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface.copy(alpha = 0.94f))
            .border(1.dp, colors.border, RoundedCornerShape(10.dp)),
    ) {
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = if (expanded) "Replier la légende" else "Déplier la légende") {
                    expanded = !expanded
                }
                .semantics { stateDescription = if (expanded) "dépliée" else "repliée" }
                .padding(horizontal = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Légende", fontSize = FontSize.sm, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Spacer(Modifier.width(Spacing.sm))
            Text(if (expanded) "▴" else "▾", fontSize = FontSize.sm, color = colors.textMuted)
        }

        if (expanded) {
            Column(
                Modifier
                    .padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.md)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Couleur des pins : du rouge, conditions défavorables, au vert, " +
                            "grimpable. Bleu : météo en cours de chargement ou indisponible."
                    },
            ) {
                Box(
                    Modifier
                        .width(160.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Brush.horizontalGradient((0..10).map { scoreGradientColor(it.toDouble()) })),
                )
                Row(
                    Modifier
                        .width(160.dp)
                        .padding(top = Spacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Défavorable", fontSize = FontSize.xs, color = colors.textMuted)
                    Text("Grimpable", fontSize = FontSize.xs, color = colors.textMuted)
                }
                Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .border(1.5.dp, colors.white, CircleShape),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text("Chargement ou pas de données", fontSize = FontSize.xs, color = colors.textMuted)
                }
            }
        }
    }
}
