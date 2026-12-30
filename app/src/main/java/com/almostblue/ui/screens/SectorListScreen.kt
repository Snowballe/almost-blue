package com.almostblue.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.almostblue.data.sectors
import com.almostblue.domain.SectorMatch
import com.almostblue.domain.filterSectors
import com.almostblue.ui.components.FavoriteButton
import com.almostblue.ui.components.settings.SectionHeader
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing

/** Liste des secteurs (sections Favoris / Tous) avec recherche — port de SectorListScreen.tsx. */
@Composable
fun SectorListScreen(
    favoriteIds: List<String>,
    onToggleFavorite: (String) -> Unit,
    onOpenSector: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query) { filterSectors(sectors, query) }
    val favSet = favoriteIds.toSet()
    val favorites = matches.filter { it.sector.id in favSet }
    val others = matches.filter { it.sector.id !in favSet }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppTheme.colors.background),
    ) {
        SearchField(query = query, onQueryChange = { query = it })
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = Spacing.xxxl),
        ) {
            if (matches.isEmpty()) {
                item { EmptySearchMessage(query) }
            }
            if (favorites.isNotEmpty()) {
                item { SectionHeader("Favoris") }
                items(favorites.size) { i ->
                    SectorRow(favorites[i], isFav = true, onToggleFavorite, onOpenSector)
                }
            }
            if (others.isNotEmpty()) {
                item { SectionHeader(if (favorites.isNotEmpty()) "Tous les secteurs" else "Secteurs") }
                items(others.size) { i ->
                    SectorRow(others[i], isFav = false, onToggleFavorite, onOpenSector)
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val colors = AppTheme.colors
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md),
        placeholder = { Text("Rechercher un secteur ou sous-secteur", color = colors.textMuted) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.textMuted) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Effacer la recherche", tint = colors.textMuted)
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.surface,
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.border,
            cursorColor = colors.accent,
        ),
    )
}

@Composable
private fun EmptySearchMessage(query: String) {
    Text(
        "Aucun secteur ne correspond à « ${query.trim()} »",
        fontSize = FontSize.md,
        color = AppTheme.colors.textMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xxl),
    )
}

@Composable
private fun SectorRow(
    match: SectorMatch,
    isFav: Boolean,
    onToggleFavorite: (String) -> Unit,
    onOpenSector: (String) -> Unit,
) {
    val sector = match.sector
    val colors = AppTheme.colors
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .clickable { onOpenSector(sector.id) }
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    sector.name,
                    fontSize = FontSize.md,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                val plural = if (sector.subSectors.size > 1) "s" else ""
                val altitude = sector.altitude?.let { " · ${it}m" } ?: ""
                Text(
                    "${sector.subSectors.size} sous-secteur$plural$altitude",
                    fontSize = FontSize.sm,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (match.matchedSubSectors.isNotEmpty()) {
                    Text(
                        match.matchedSubSectors.joinToString(" · ") { it.name },
                        fontSize = FontSize.sm,
                        color = colors.accent,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            FavoriteButton(
                isFav = isFav,
                onToggle = { onToggleFavorite(sector.id) },
                modifier = Modifier.padding(start = Spacing.md),
            )
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
    }
}
