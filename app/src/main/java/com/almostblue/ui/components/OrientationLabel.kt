package com.almostblue.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.North
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.almostblue.domain.Orientation
import com.almostblue.domain.frenchName
import com.almostblue.domain.label
import com.almostblue.ui.screens.UNDEFINED_ORIENTATION_LABEL
import com.almostblue.ui.theme.FontSize

/**
 * Orientation d'une face : flèche (icône North tournée de 45° par cran, même taille pour
 * les diagonales) puis la notation des topos (« NW »). null : « à définir », sans flèche.
 * TalkBack lit le nom complet (« Nord-Ouest »).
 */
@Composable
fun OrientationLabel(
    orientation: Orientation?,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = FontSize.sm,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    val spoken = orientation?.frenchName ?: "Orientation à définir"
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (orientation != null) {
            val iconSize = with(LocalDensity.current) { fontSize.toDp() } + 2.dp
            Icon(
                Icons.Filled.North,
                contentDescription = null,
                tint = color,
                modifier = Modifier
                    .size(iconSize)
                    .rotate(45f * orientation.ordinal),
            )
        }
        Text(
            orientation?.label ?: UNDEFINED_ORIENTATION_LABEL,
            fontSize = fontSize,
            fontWeight = fontWeight,
            color = color,
            modifier = Modifier.padding(start = if (orientation != null) 2.dp else 0.dp),
        )
    }
}
