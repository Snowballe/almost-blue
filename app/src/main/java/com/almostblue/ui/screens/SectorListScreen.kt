package com.almostblue.ui.screens

import kotlinx.coroutines.CancellationException
import com.almostblue.ui.components.ScoreBadge
import com.almostblue.domain.WeatherForecast
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.produceState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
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
    /** null : catalogue pas encore lu (état de chargement, pas « aucun résultat »). */
    sectors: List<Sector>?,
    /** Importés dont aucun sous-secteur n'a d'orientation (voir [incompleteImported]). */
    incomplete: List<ImportedSectorView>,
    /** ID de secteur → nombre de sous-secteurs « à définir » (voir [undefinedCounts]). */
    undefinedCounts: Map<String, Int>,
    favoriteIds: List<String>,
    onToggleFavorite: (String) -> Unit,
    onOpenSector: (String) -> Unit,
    /** Prévision d'un secteur, via le cache d'OpenMeteoClient (1 h, dédup en vol). */
    loadForecast: suspend (Sector) -> WeatherForecast,
) {
    var query by rememberSaveable { mutableStateOf("") }
    if (sectors == null) {
        Column(
            Modifier.fillMaxSize().background(AppTheme.colors.background),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(color = AppTheme.colors.accent, modifier = Modifier.padding(top = Spacing.xxl))
        }
        return
    }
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
            // Marge basse : le bouton flottant « Importer » ne masque pas la dernière ligne.
            contentPadding = PaddingValues(bottom = Spacing.xxxl * 2),
        ) {
            if (matches.isEmpty() && incompleteMatches.isEmpty()) {
                item { EmptySearchMessage(query) }
            }
            if (sectors.none { it.id in favSet } && query.isBlank()) {
                item { NoFavoriteHint() }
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
                    SectorRow(m, isFav = true, undefinedCounts[m.sector.id] ?: 0, onToggleFavorite, onOpenSector, loadForecast)
                }
            }
            if (others.isNotEmpty()) {
                item { SectionHeader(if (favorites.isNotEmpty()) "Tous les secteurs" else "Secteurs") }
                items(others.size) { i ->
                    val m = others[i]
                    SectorRow(m, isFav = false, undefinedCounts[m.sector.id] ?: 0, onToggleFavorite, onOpenSector, loadForecast)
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
        colors = fieldColors(),
    )
}

/** Encart sans aucun favori : explique comment recevoir des alertes. */
@Composable
private fun NoFavoriteHint() {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md)
            .background(colors.surfaceHigh, RoundedCornerShape(8.dp))
            .padding(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.StarBorder, contentDescription = null, tint = colors.warning)
        Text(
            "Tu peux toucher ★ sur un secteur pour recevoir ses alertes.",
            fontSize = FontSize.sm,
            color = colors.textPrimary,
            modifier = Modifier.padding(start = Spacing.sm),
        )
    }
}

/** État météo d'une ligne : chargement, prêt (null si aucun sous-secteur orienté), erreur. */
private sealed interface RowOutlook {
    data object Loading : RowOutlook
    data class Ready(val outlook: SectorOutlook?) : RowOutlook
    data object Error : RowOutlook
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
                "Orientation à définir pour ${countOf(n, "sous-secteur")}, hors alertes d'ici là",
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
    loadForecast: suspend (Sector) -> WeatherForecast,
) {
    val sector = match.sector
    val colors = AppTheme.colors
    val outlook by produceState<RowOutlook>(RowOutlook.Loading, sector) {
        value = try {
            RowOutlook.Ready(sectorOutlook(sector, loadForecast(sector)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RowOutlook.Error
        }
    }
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
                val altitude = sector.altitude?.let { " · ${it}m" } ?: ""
                Text(
                    countOf(sector.subSectors.size, "sous-secteur") + altitude,
                    fontSize = FontSize.sm,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (undefinedCount > 0) {
                    Text(
                        "${countOf(undefinedCount, "sous-secteur")} à définir (hors alertes)",
                        fontSize = FontSize.sm,
                        color = colors.warning,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                (outlook as? RowOutlook.Ready)?.outlook?.nextWindow?.let { w ->
                    Text(
                        nextWindowText(w),
                        fontSize = FontSize.sm,
                        color = colors.good,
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
            when (val o = outlook) {
                RowOutlook.Loading -> CircularProgressIndicator(
                    color = colors.textMuted,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp).semantics { contentDescription = "Météo en cours de chargement" },
                )
                is RowOutlook.Ready -> ScoreBadge(o.outlook?.best)
                RowOutlook.Error -> ScoreBadge(null, Modifier.semantics { contentDescription = "Météo indisponible" })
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
