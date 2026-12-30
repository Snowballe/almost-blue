package com.almostblue.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.almostblue.AppGraph
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import com.almostblue.data.imported.OrientationStatus
import com.almostblue.data.imported.CatalogEntry
import kotlinx.coroutines.flow.map
import com.almostblue.domain.Orientation
import com.almostblue.ui.components.AttributionBlock
import kotlinx.coroutines.launch
import com.almostblue.domain.GoodWindow
import com.almostblue.domain.WeatherForecast
import com.almostblue.domain.WeatherScore
import com.almostblue.domain.formatRelativeAge
import com.almostblue.domain.getSubSectorSummary
import com.almostblue.domain.label
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing
import com.almostblue.ui.theme.scoreGradientColor
import com.almostblue.ui.theme.scoreOnGradientColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SCORE_LABEL = mapOf(
    WeatherScore.GOOD to "Sec",
    WeatherScore.OK to "Incertain",
    WeatherScore.BAD to "Humide",
)

private val WINDOW_DAY_FORMAT = DateTimeFormatter.ofPattern("EEE d", Locale.FRENCH)

/** « ven. 15 14h–17h » — port du formatWindow de SectorDetailScreen.tsx. */
private fun formatWindow(w: GoodWindow?): String? {
    if (w == null) return null
    val day = WINDOW_DAY_FORMAT.format(LocalDate.parse(w.date))
    return if (w.startHour == w.endHour) {
        "$day ${w.startHour}h"
    } else {
        "$day ${w.startHour}h–${w.endHour}h"
    }
}

private sealed interface ForecastState {
    data object Loading : ForecastState
    data object Error : ForecastState
    data class Ready(val forecast: WeatherForecast) : ForecastState
}

/** Distingue « pas encore lu » (null) de « lu, secteur absent » ([entry] null). */
private data class LoadedEntry(val entry: CatalogEntry?)

/** Une demande de chargement : [n] force la relance, [force] bypasse le TTL du cache. */
private data class LoadRequest(val n: Int = 0, val force: Boolean = false)

/**
 * Détail d'un secteur (intégré ou importé) : méta, météo 72h et correction d'orientation
 * par sous-secteur, attribution et suppression pour un importé — port de SectorDetailScreen.tsx.
 * [onDeleted] est appelé après la suppression d'un secteur importé.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectorDetailScreen(sectorId: String, onDeleted: () -> Unit) {
    val colors = AppTheme.colors
    val graph = AppGraph.get(LocalContext.current)
    val scope = rememberCoroutineScope()
    // Entrée non résolue : les sous-secteurs « à définir » restent affichables et corrigeables.
    val loaded by remember(sectorId) { graph.catalog.entry(sectorId).map { LoadedEntry(it) } }
        .collectAsState(initial = null)
    val entry = loaded ?: return // hydratation DataStore, quelques ms
    val sector = remember(entry) { entry.entry?.let(::buildSectorDetail) }
    var editing by remember { mutableStateOf<SubSectorRowModel?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (sector == null) {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            Text(
                "Secteur introuvable.",
                color = colors.danger,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            )
        }
        return
    }

    var request by remember { mutableStateOf(LoadRequest()) }
    var isRefreshing by remember { mutableStateOf(false) }
    val state by produceState<ForecastState>(ForecastState.Loading, sector.latitude, sector.longitude, request) {
        // Pull-to-refresh : on garde le contenu affiché, l'indicateur suffit.
        if (!request.force) value = ForecastState.Loading
        value = try {
            ForecastState.Ready(
                graph.openMeteo.getCachedForecast(
                    sector.latitude, sector.longitude, forceRefresh = request.force,
                ),
            )
        } catch (_: Exception) {
            ForecastState.Error
        }
        isRefreshing = false
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            request = LoadRequest(n = request.n + 1, force = true)
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(bottom = Spacing.xxxl),
    ) {
        // Bloc méta
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(Spacing.lg),
        ) {
            if (sector.altitude != null) {
                Text("Altitude : ${sector.altitude}m", fontSize = FontSize.sm, color = colors.textMuted)
            }
            Text(
                "%.4f°N, %.4f°E".format(Locale.US, sector.latitude, sector.longitude),
                fontSize = FontSize.sm,
                color = colors.textMuted,
            )
            if (sector.notes != null) {
                Text(
                    sector.notes,
                    fontSize = FontSize.sm,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
            }
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(
                start = Spacing.lg, end = Spacing.lg, top = Spacing.xl, bottom = Spacing.sm,
            ),
        ) {
            Text(
                "Sous-secteurs — météo 72h",
                fontSize = FontSize.xs,
                fontWeight = FontWeight.SemiBold,
                color = colors.textMuted,
            )
            (state as? ForecastState.Ready)?.let { ready ->
                Text(
                    remember(ready) {
                        formatRelativeAge(ready.forecast.fetchedAt, System.currentTimeMillis())
                    },
                    fontSize = FontSize.xs,
                    color = colors.textMuted,
                )
            }
        }

        when (val s = state) {
            ForecastState.Loading -> CircularProgressIndicator(
                color = colors.accent,
                modifier = Modifier
                    .padding(top = Spacing.xl)
                    .align(Alignment.CenterHorizontally),
            )
            ForecastState.Error -> {
                Text(
                    "Météo indisponible.",
                    color = colors.danger,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
                )
                Text(
                    "Réessayer",
                    fontSize = FontSize.sm,
                    color = colors.textMuted,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                        .clickable { request = LoadRequest(n = request.n + 1) }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                )
                SubSectorRows(sector.rows, forecast = null, onEdit = { editing = it })
            }
            is ForecastState.Ready -> SubSectorRows(sector.rows, s.forecast, onEdit = { editing = it })
        }

        if (sector.isImported) {
            AttributionBlock(sector.attributions, Modifier.padding(top = Spacing.xl))
            Text(
                "Supprimer ce secteur importé",
                fontSize = FontSize.sm,
                color = colors.danger,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = Spacing.xl)
                    .border(1.dp, colors.danger, RoundedCornerShape(8.dp))
                    .clickable { confirmDelete = true }
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
        }
    }
    }

    editing?.let { row ->
        OrientationDialog(
            row = row,
            onPick = { o ->
                editing = null
                scope.launch { graph.importedSectorsRepo.setOrientation(row.id, o) }
            },
            onDismiss = { editing = null },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textMuted,
            title = { Text("Supprimer « ${sector.name} » ?") },
            text = {
                Text(
                    "Le secteur et ses orientations corrigées seront retirés de l'appareil. " +
                        "Tu pourras le réimporter depuis Camptocamp.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        graph.importedSectorsRepo.remove(sector.id)
                        onDeleted()
                    }
                }) { Text("Supprimer", color = colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Annuler", color = colors.textMuted) }
            },
        )
    }
}

@Composable
private fun SubSectorRows(rows: List<SubSectorRowModel>, forecast: WeatherForecast?, onEdit: (SubSectorRowModel) -> Unit) {
    for (row in rows) {
        SubSectorRow(row, forecast, onEdit)
    }
}

/** Rose des vents 3×3 (centre vide) ; null au centre. */
private val COMPASS: List<Orientation?> = listOf(
    Orientation.NW, Orientation.N, Orientation.NE,
    Orientation.W, null, Orientation.E,
    Orientation.SW, Orientation.S, Orientation.SE,
)

@Composable
private fun OrientationDialog(row: SubSectorRowModel, onPick: (Orientation?) -> Unit, onDismiss: () -> Unit) {
    val colors = AppTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textMuted,
        title = { Text("Orientation — ${row.name}") },
        text = {
            Column {
                for (line in COMPASS.chunked(3)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        for (o in line) {
                            if (o == null) {
                                Text("", modifier = Modifier.size(64.dp, 40.dp))
                            } else {
                                val selected = o == row.orientation
                                Text(
                                    o.label,
                                    fontSize = FontSize.md,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) colors.accent else colors.textPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .padding(Spacing.xs)
                                        .border(1.dp, if (selected) colors.accent else colors.border, RoundedCornerShape(8.dp))
                                        .clickable { onPick(o) }
                                        .padding(vertical = Spacing.sm)
                                        .size(56.dp, 24.dp),
                                )
                            }
                        }
                    }
                }
                Text(
                    "Source : ${orientationLabel(row.sourceOrientation)}",
                    fontSize = FontSize.sm,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = Spacing.md),
                )
            }
        },
        confirmButton = {
            resetToSourceLabel(row)?.let { label ->
                TextButton(onClick = { onPick(null) }) { Text(label, color = colors.accent) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = colors.textMuted) }
        },
    )
}

@Composable
private fun SubSectorRow(row: SubSectorRowModel, forecast: WeatherForecast?, onEdit: (SubSectorRowModel) -> Unit) {
    val colors = AppTheme.colors
    val orientation = row.orientation
    val undefined = orientation == null
    val summary = if (forecast != null && orientation != null) {
        getSubSectorSummary(forecast, orientation, row.rockType)
    } else {
        null
    }
    val window = summary?.let { formatWindow(it.nextGoodWindow) }

    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .then(if (undefined) Modifier.border(1.dp, colors.warning) else Modifier)
                .clickable { onEdit(row) }
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    row.name,
                    fontSize = FontSize.md,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                if (window != null && summary.score == WeatherScore.GOOD) {
                    Text(window, fontSize = FontSize.sm, color = colors.good, modifier = Modifier.padding(top = 2.dp))
                }
                if (undefined) {
                    Text(
                        "Orientation à définir : ne compte pas dans les alertes tant qu'elle n'est pas fixée. Touche pour la choisir.",
                        fontSize = FontSize.sm,
                        color = colors.warning,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Text(row.rockType.label(), fontSize = FontSize.xs, color = colors.textMuted, modifier = Modifier.padding(top = 2.dp))
                if (row.notes != null) {
                    Text(
                        row.notes,
                        fontSize = FontSize.sm,
                        color = colors.textMuted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    orientationLabel(orientation) + " ✎",
                    fontSize = FontSize.sm,
                    fontWeight = if (undefined) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (undefined) colors.warning else colors.textMuted,
                )
                if (row.status == OrientationStatus.USER) {
                    Text("corrigée", fontSize = FontSize.xs, color = colors.accent)
                }
                if (summary != null) {
                    Text(
                        "${SCORE_LABEL[summary.score]} · ${"%.1f".format(Locale.FRENCH, summary.numericScore)}/10",
                        fontSize = FontSize.sm,
                        fontWeight = FontWeight.SemiBold,
                        color = scoreOnGradientColor(summary.numericScore, colors),
                        modifier = Modifier
                            .padding(top = Spacing.xs)
                            .background(scoreGradientColor(summary.numericScore), RoundedCornerShape(6.dp))
                            .padding(horizontal = Spacing.sm, vertical = 3.dp),
                    )
                } else if (!undefined) {
                    Text(
                        "—",
                        fontSize = FontSize.sm,
                        color = colors.background,
                        modifier = Modifier
                            .padding(top = Spacing.xs)
                            .background(colors.border, RoundedCornerShape(6.dp))
                            .padding(horizontal = Spacing.sm, vertical = 3.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
    }
}
