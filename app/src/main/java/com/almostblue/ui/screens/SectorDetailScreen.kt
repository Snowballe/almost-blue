package com.almostblue.ui.screens

import com.almostblue.ui.components.OrientationLabel
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.rememberUpdatedState
import com.almostblue.ui.components.rememberIsOnline
import kotlinx.coroutines.CancellationException
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import com.almostblue.data.imported.OrientationStatus
import com.almostblue.data.imported.CatalogEntry
import kotlinx.coroutines.flow.map
import com.almostblue.domain.Orientation
import com.almostblue.ui.components.AttributionBlock
import com.almostblue.ui.components.ScoreBadge
import kotlinx.coroutines.launch
import com.almostblue.domain.WeatherForecast
import com.almostblue.domain.WeatherScore
import com.almostblue.domain.getSubSectorSummary
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing

private sealed interface ForecastState {
    data object Loading : ForecastState
    data class Error(val kind: ForecastErrorKind) : ForecastState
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

    // Même roche partout : une seule mention, dans l'en-tête ; sinon une par ligne.
    val commonRock = remember(sector) { commonRockType(sector.rows.map { it.rockType }) }
    var request by remember { mutableStateOf(LoadRequest()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showScoreHelp by remember { mutableStateOf(false) }
    val online by rememberIsOnline()
    val currentOnline by rememberUpdatedState(online)
    val state by produceState<ForecastState>(ForecastState.Loading, sector.latitude, sector.longitude, request) {
        // Pull-to-refresh : on garde le contenu affiché, l'indicateur suffit.
        if (!request.force) value = ForecastState.Loading
        value = try {
            ForecastState.Ready(
                graph.openMeteo.getCachedForecast(
                    sector.latitude, sector.longitude, forceRefresh = request.force,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ForecastState.Error(forecastErrorKind(e, currentOnline))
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
                Text("Altitude : ${formatAltitude(sector.altitude)}", fontSize = FontSize.sm, color = colors.textMuted)
            }
            commonRock?.let { Text(it.label(), fontSize = FontSize.sm, color = colors.textMuted) }
            Text(
                formatCoordinates(sector.latitude, sector.longitude),
                fontSize = FontSize.sm,
                color = colors.textMuted,
            )
            if (sector.notes != null) {
                Text(
                    nbspUnits(sector.notes),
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
                "Sous-secteurs · météo 72h",
                fontSize = FontSize.xs,
                fontWeight = FontWeight.SemiBold,
                color = colors.textMuted,
            )
        }
        (state as? ForecastState.Ready)?.let { ready ->
            Text(
                remember(ready) { freshnessText(ready.forecast.fetchedAt, System.currentTimeMillis()) },
                fontSize = FontSize.xs,
                color = colors.textMuted,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
        }
        TextButton(
            onClick = { showScoreHelp = true },
            modifier = Modifier.padding(horizontal = Spacing.xs),
        ) { Text("Comment est calculé le score ?", fontSize = FontSize.sm, color = colors.accent) }

        when (val s = state) {
            ForecastState.Loading -> CircularProgressIndicator(
                color = colors.accent,
                modifier = Modifier
                    .padding(top = Spacing.xl)
                    .align(Alignment.CenterHorizontally),
            )
            is ForecastState.Error -> {
                Text(
                    forecastErrorMessage(s.kind),
                    color = if (s.kind == ForecastErrorKind.OFFLINE) colors.warning else colors.danger,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
                )
                OutlinedButton(
                    onClick = { request = LoadRequest(n = request.n + 1) },
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) { Text("Réessayer", color = colors.textPrimary) }
                SubSectorRows(sector.rows, forecast = null, showRock = commonRock == null, onEdit = { editing = it })
            }
            is ForecastState.Ready -> SubSectorRows(sector.rows, s.forecast, showRock = commonRock == null, onEdit = { editing = it })
        }

        if (sector.isImported) {
            AttributionBlock(sector.attributions, Modifier.padding(top = Spacing.xl))
            OutlinedButton(
                onClick = { confirmDelete = true },
                border = BorderStroke(1.dp, colors.danger),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = Spacing.xl),
            ) { Text("Supprimer ce secteur importé", color = colors.danger) }
        }
    }
    }

    if (showScoreHelp) {
        ScoreHelpSheet(onDismiss = { showScoreHelp = false })
    }

    editing?.let { row ->
        OrientationDialog(
            row = row,
            isImported = sector.isImported,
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
private fun SubSectorRows(
    rows: List<SubSectorRowModel>,
    forecast: WeatherForecast?,
    showRock: Boolean,
    onEdit: (SubSectorRowModel) -> Unit,
) {
    for (row in rows) {
        SubSectorRow(row, forecast, showRock, onEdit)
    }
}

/** Rose des vents 3×3 (centre vide) ; null au centre. */
private val COMPASS: List<Orientation?> = listOf(
    Orientation.NW, Orientation.N, Orientation.NE,
    Orientation.W, null, Orientation.E,
    Orientation.SW, Orientation.S, Orientation.SE,
)

@Composable
private fun OrientationDialog(
    row: SubSectorRowModel,
    isImported: Boolean,
    onPick: (Orientation?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    // Suggestion tirée du nom (« Face Ouest ») : surlignée, jamais appliquée d'office.
    val suggested = remember(row.name) { suggestOrientation(row.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textMuted,
        title = { Text("Orientation · ${row.name}") },
        text = {
            Column {
                for (line in COMPASS.chunked(3)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        for (o in line) {
                            if (o == null) {
                                Spacer(Modifier.padding(Spacing.xs).defaultMinSize(minWidth = 64.dp, minHeight = 48.dp))
                            } else {
                                val selected = o == row.orientation
                                val isSuggested = o == suggested && !selected
                                val shape = RoundedCornerShape(8.dp)
                                // Taille minimale (pas fixe) : tient à 200 % de police.
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .padding(Spacing.xs)
                                        .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                                        .clip(shape)
                                        .then(if (isSuggested) Modifier.background(colors.surfaceHigh) else Modifier)
                                        .border(
                                            if (selected || isSuggested) 2.dp else 1.dp,
                                            when {
                                                selected -> colors.accent
                                                isSuggested -> colors.good
                                                else -> colors.outline
                                            },
                                            shape,
                                        )
                                        .selectable(selected = selected, role = Role.RadioButton) { onPick(o) }
                                        .semantics { if (isSuggested) stateDescription = "Suggérée d'après le nom" }
                                        .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        OrientationLabel(
                                            o,
                                            color = if (selected) colors.accent else colors.textPrimary,
                                            fontSize = FontSize.md,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                        if (isSuggested) {
                                            Text("suggérée", fontSize = FontSize.xs, color = colors.good)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Text(
                    sourceOrientationText(row.sourceOrientation, isImported),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubSectorRow(
    row: SubSectorRowModel,
    forecast: WeatherForecast?,
    showRock: Boolean,
    onEdit: (SubSectorRowModel) -> Unit,
) {
    val colors = AppTheme.colors
    val orientation = row.orientation
    val undefined = orientation == null
    val summary = if (forecast != null && orientation != null) {
        getSubSectorSummary(forecast, orientation, row.rockType)
    } else {
        null
    }
    val goodWindow = summary?.nextGoodWindow?.takeIf { summary.score == WeatherScore.GOOD }
    val window = goodWindow?.let(::nextWindowText)
    val nightWarning = goodWindow?.let(::windowNightWarning)

    Column {
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .then(if (undefined) Modifier.border(1.dp, colors.warning).clickable { onEdit(row) } else Modifier)
                .padding(start = Spacing.lg, top = Spacing.xs, bottom = Spacing.md, end = Spacing.xs),
        ) {
            // Étage 1 : nom, orientation, crayon.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.name,
                    fontSize = FontSize.md,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Column(horizontalAlignment = Alignment.End) {
                    OrientationLabel(
                        orientation,
                        color = if (undefined) colors.warning else colors.textMuted,
                        fontWeight = if (undefined) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    if (row.status == OrientationStatus.USER) {
                        Text("corrigée", fontSize = FontSize.xs, color = colors.accent)
                    }
                }
                IconButton(onClick = { onEdit(row) }) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = "Modifier l'orientation ${deName(row.name)}",
                        tint = if (undefined) colors.warning else colors.textMuted,
                    )
                }
            }
            Column(Modifier.padding(end = Spacing.md)) {
                if (undefined) {
                    Text(
                        "Orientation à définir : ne compte pas dans les alertes tant qu'elle n'est pas fixée. Tu peux toucher la ligne pour la choisir.",
                        fontSize = FontSize.sm,
                        color = colors.warning,
                    )
                } else {
                    // Étage 2 : badge puis fenêtre, pleine largeur ; la fenêtre passe dessous si besoin.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        ScoreBadge(summary, Modifier.align(Alignment.CenterVertically))
                        if (window != null) {
                            Text(window, fontSize = FontSize.sm, color = colors.good, modifier = Modifier.align(Alignment.CenterVertically))
                        }
                    }
                    if (nightWarning != null) {
                        Text(nightWarning, fontSize = FontSize.sm, color = colors.warning, modifier = Modifier.padding(top = Spacing.xs))
                    }
                }
                // Étage 3 : roche (si elle diffère d'une ligne à l'autre) puis notes.
                if (showRock) {
                    Text(row.rockType.label(), fontSize = FontSize.xs, color = colors.textMuted, modifier = Modifier.padding(top = Spacing.xs))
                }
                if (row.notes != null) {
                    Text(nbspUnits(row.notes), fontSize = FontSize.sm, color = colors.textMuted, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScoreHelpSheet(onDismiss: () -> Unit) {
    val colors = AppTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                "Comment est calculé le score ?",
                fontSize = FontSize.lg,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
            for (line in scoreExplanationLines()) {
                Row {
                    Text("•", fontSize = FontSize.sm, color = colors.textMuted, modifier = Modifier.padding(end = Spacing.sm))
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.textPrimary)) {
                                append(line.label)
                            }
                            append(" : ")
                            append(line.text)
                        },
                        fontSize = FontSize.sm,
                        color = colors.textMuted,
                        lineHeight = FontSize.sm * 1.4f,
                    )
                }
            }
        }
    }
}
