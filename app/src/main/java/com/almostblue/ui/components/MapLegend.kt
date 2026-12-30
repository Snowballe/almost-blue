package com.almostblue.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.almostblue.domain.ScoreWeights
import com.almostblue.domain.WeatherScore
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing
import com.almostblue.ui.theme.scoreGradientColor

/** Largeur commune de la barre et de ses libellés : ils restent alignés. */
private val SCALE_WIDTH = 210.dp

private val THRESHOLD_OK_LABEL = ScoreWeights.THRESHOLD_OK.toInt().toString()
private val THRESHOLD_GOOD_LABEL = ScoreWeights.THRESHOLD_GOOD.toInt().toString()

/** Une plage de score de la légende : bornes et classe de score qu'elle représente. */
private data class ScoreBand(val from: Double, val to: Double, val score: WeatherScore) {
    val weight get() = (to - from).toFloat()
    /** Couleur du milieu de la plage, sur le même dégradé que les pins. */
    val color @Composable get() = scoreGradientColor((from + to) / 2)
}

/** Plages lues dans [ScoreWeights] : 0 → OK (4) → GOOD (7) → 10. */
private val SCORE_BANDS = listOf(
    ScoreBand(0.0, ScoreWeights.THRESHOLD_OK, WeatherScore.BAD),
    ScoreBand(ScoreWeights.THRESHOLD_OK, ScoreWeights.THRESHOLD_GOOD, WeatherScore.OK),
    ScoreBand(ScoreWeights.THRESHOLD_GOOD, 10.0, WeatherScore.GOOD),
)

/**
 * Légende repliable des pins de la carte : trois plages de score (Défavorable,
 * Incertain, Grimpable) graduées aux seuils de [ScoreWeights], et bleu accent pour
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
                        contentDescription = "Couleur des pins selon le score sur 10 : défavorable sous " +
                            "${THRESHOLD_OK_LABEL}, incertain jusqu'à ${THRESHOLD_GOOD_LABEL}, grimpable au-delà. " +
                            "Bleu : météo en cours de chargement ou indisponible."
                    },
            ) {
                ScoreScale()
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

/** Barre en trois segments, graduations aux seuils, libellé centré sous chaque segment. */
@Composable
private fun ScoreScale() {
    val colors = AppTheme.colors
    Column(Modifier.width(SCALE_WIDTH)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                // Contour : le segment jaune n'atteint que 1,66:1 sur la carte blanche.
                .border(1.dp, colors.textMuted, RoundedCornerShape(5.dp))
                .padding(1.dp)
                .clip(RoundedCornerShape(4.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (band in SCORE_BANDS) {
                Box(
                    Modifier
                        .weight(band.weight)
                        .fillMaxHeight()
                        .background(band.color),
                )
            }
        }
        // Graduations : « 4 » et « 7 » sous la jonction des segments.
        Row(Modifier.fillMaxWidth()) {
            for ((i, band) in SCORE_BANDS.withIndex()) {
                Box(Modifier.weight(band.weight)) {
                    if (i > 0) {
                        Text(
                            band.from.toInt().toString(),
                            fontSize = FontSize.xs,
                            color = colors.textMuted,
                            modifier = Modifier.offset(x = (-3).dp),
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            for (band in SCORE_BANDS) {
                Text(
                    SCORE_BADGE_LABEL.getValue(band.score),
                    fontSize = FontSize.xs,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(band.weight),
                )
            }
        }
    }
}
