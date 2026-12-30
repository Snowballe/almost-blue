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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.almostblue.data.Sector
import com.almostblue.data.imported.ImportedSectorView
import com.almostblue.domain.SectorMatch
import com.almostblue.domain.filterSectors
import com.almostblue.ui.components.FavoriteButton
import com.almostblue.ui.components.settings.SectionHeader
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing

/**
 * Liste des secteurs du catalogue (sections Favoris / Tous) avec recherche, plus les
 * importés à compléter (aucune orientation : absents du catalogue) — port de SectorListScreen.tsx.
 */
@Composable
fun SectorListScreen(
    sectors: List<Sector>,
    /** Importés dont aucun sous-secteur n'a d'orientation (voir [incompleteImported]). */
    incomplete: List<ImportedSectorView>,
    /** ID de secteur → nombre de sous-secteurs « à définir » (voir [undefinedCounts]). */
    undefinedCounts: Map<String, Int>,
    favoriteIds: List<String>,
    onToggleFavorite: (String) -> Unit,
    onOpenSector: (String) -> Unit,
    onImport: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(sectors, query) { filterSectors(sectors, query) }
    val incompleteMatches = remember(incomplete, query) { filterImportedViews(incomplete, query) }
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
            if (matches.isEmpty() && incompleteMatches.isEmpty()) {
                item { EmptySearchMessage(query) }
            }
            if (incompleteMatches.isNotEmpty()) {
                item { SectionHeader("Importés à compléter") }
                items(incompleteMatches.size) { i ->
                    IncompleteRow(incompleteMatches[i], onOpenSector)
                }
            }
            if (favorites.isNotEmpty()) {
                item { SectionHeader("Favoris") }
                items(favorites.size) { i ->
                    val m = favorites[i]
                    SectorRow(m, isFav = true, undefinedCounts[m.sector.id] ?: 0, onToggleFavorite, onOpenSector)
                }
            }
            if (others.isNotEmpty()) {
                item { SectionHeader(if (favorites.isNotEmpty()) "Tous les secteurs" else "Secteurs") }
                items(others.size) { i ->
                    val m = others[i]
                    SectorRow(m, isFav = false, undefinedCounts[m.sector.id] ?: 0, onToggleFavorite, onOpenSector)
                }
            }
            item { ImportButton(onImport) }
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
        colors = fieldColors(),
    )
}

@Composable
private fun ImportButton(onImport: () -> Unit) {
    val colors = AppTheme.colors
    OutlinedButton(
        onClick = onImport,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xl),
    ) {
        Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = colors.accent)
        Text("Importer depuis Camptocamp", color = colors.accent, modifier = Modifier.padding(start = Spacing.sm))
    }
}

/** Importé sans aucune orientation : ouvre le détail pour la fixer (pas d'étoile, pas d'alerte possible). */
@Composable
private fun IncompleteRow(view: ImportedSectorView, onOpenSector: (String) -> Unit) {
    val colors = AppTheme.colors
    Column {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .clickable { onOpenSector(view.sector.id) }
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        ) {
            Text(view.sector.name, fontSize = FontSize.md, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            val n = view.subSectors.size
            Text(
                "Orientation à définir pour $n sous-secteur${if (n > 1) "s" else ""}, hors alertes d'ici là",
                fontSize = FontSize.sm,
                color = colors.warning,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
    }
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
    undefinedCount: Int,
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
                if (undefinedCount > 0) {
                    Text(
                        "$undefinedCount sous-secteur${if (undefinedCount > 1) "s" else ""} à définir (hors alertes)",
                        fontSize = FontSize.sm,
                        color = colors.warning,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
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
                modifier = Modifier.padding(start = Spacing.xs),
                name = sector.name,
            )
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
    }
}
