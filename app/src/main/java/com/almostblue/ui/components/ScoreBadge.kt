package com.almostblue.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.almostblue.domain.SubSectorSummary
import com.almostblue.domain.WeatherScore
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing
import com.almostblue.ui.theme.scoreGradientColor
import com.almostblue.ui.theme.scoreOnGradientColor
import java.util.Locale

val SCORE_BADGE_LABEL = mapOf(
    WeatherScore.GOOD to "Grimpable",
    WeatherScore.OK to "Incertain",
    WeatherScore.BAD to "Défavorable",
)

/**
 * Badge de score d'un sous-secteur (« Grimpable · 8,0/10 ») sur le dégradé des pins ;
 * [summary] null : tiret neutre (météo en cours de chargement ou indisponible).
 * Même rendu que le badge de SectorDetailScreen.
 */
@Composable
fun ScoreBadge(summary: SubSectorSummary?, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    if (summary != null) {
        Text(
            "${SCORE_BADGE_LABEL[summary.score]} · ${"%.1f".format(Locale.FRENCH, summary.numericScore)}/10",
            fontSize = FontSize.sm,
            fontWeight = FontWeight.SemiBold,
            color = scoreOnGradientColor(summary.numericScore, colors),
            modifier = modifier
                .background(scoreGradientColor(summary.numericScore), RoundedCornerShape(6.dp))
                .padding(horizontal = Spacing.sm, vertical = 3.dp),
        )
    } else {
        Text(
            "-",
            fontSize = FontSize.sm,
            color = colors.background,
            modifier = modifier
                .background(colors.border, RoundedCornerShape(6.dp))
                .padding(horizontal = Spacing.sm, vertical = 3.dp),
        )
    }
}
