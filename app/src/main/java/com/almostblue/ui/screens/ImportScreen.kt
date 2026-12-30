package com.almostblue.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.almostblue.AppGraph
import com.almostblue.data.camptocamp.C2cSearchHit
import com.almostblue.data.imported.ImportedSector
import com.almostblue.ui.components.AttributionBlock
import com.almostblue.ui.components.OrientationLabel
import com.almostblue.ui.components.settings.SectionHeader
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val query: String, val hits: List<C2cSearchHit>) : SearchState
    data class Error(val message: String) : SearchState
}

private sealed interface PreviewState {
    data object Loading : PreviewState
    data class Ready(val sector: ImportedSector) : PreviewState
    data class Error(val message: String) : PreviewState
}

/** Une recherche validée ; [n] relance la même requête. Sauvegardable (rotation). */
private data class SubmittedSearch(val query: String, val n: Int)

private val SubmittedSearchSaver = listSaver<SubmittedSearch?, Any>(
    save = { it?.let { s -> listOf(s.query, s.n) } ?: emptyList() },
    restore = { if (it.isEmpty()) null else SubmittedSearch(it[0] as String, it[1] as Int) },
)

/**
 * Recherche d'un site Camptocamp, à la validation seulement (jamais à la frappe).
 * L'état affiché découle de la dernière recherche validée, qui survit à la rotation ;
 * la relancer après restauration sert le cache du client (24 h), sans requête.
 */
@Composable
fun ImportScreen(onOpenSite: (Long) -> Unit) {
    val colors = AppTheme.colors
    val graph = AppGraph.get(LocalContext.current)
    val focusManager = LocalFocusManager.current

    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable(stateSaver = SubmittedSearchSaver) { mutableStateOf<SubmittedSearch?>(null) }
    var search by remember { mutableStateOf<SearchState>(SearchState.Idle) }

    LaunchedEffect(submitted) {
        val s = submitted ?: return@LaunchedEffect
        search = SearchState.Loading
        search = try {
            SearchState.Results(s.query, orderSearchHits(graph.camptocamp.searchSiteHits(s.query)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SearchState.Error(camptocampErrorMessage(e))
        }
    }

    fun submit() {
        val q = query.trim()
        if (q.isEmpty()) return
        focusManager.clearFocus()
        submitted = SubmittedSearch(q, (submitted?.n ?: 0) + 1)
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md),
            placeholder = { Text("Nom du site (ex. Buoux)", color = colors.textMuted) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.textMuted) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Effacer la recherche", tint = colors.textMuted)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            colors = fieldColors(),
        )
        Button(
            onClick = { submit() },
            enabled = query.isNotBlank() && search != SearchState.Loading,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accentContainer,
                contentColor = colors.white,
                disabledContainerColor = colors.surfaceHigh,
                disabledContentColor = colors.textMuted,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        ) { Text("Rechercher sur Camptocamp") }

        when (val s = search) {
            SearchState.Idle -> Message("Tu peux rechercher un site d'escalade par son nom, puis valider.")
            SearchState.Loading -> Spinner()
            is SearchState.Error -> ErrorWithRetry(s.message, onRetry = { submit() })
            is SearchState.Results -> if (s.hits.isEmpty()) {
                Message("Aucun site d'escalade trouvé pour « ${s.query} ».")
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = Spacing.xxxl)) {
                    item { SectionHeader("Sites Camptocamp") }
                    items(s.hits.size) { i ->
                        val hit = s.hits[i]
                        SiteRow(hit, onClick = { onOpenSite(hit.summary.documentId) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SiteRow(hit: C2cSearchHit, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Column {
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .clickable(onClick = onClick)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        ) {
            Text(
                hit.title,
                fontSize = FontSize.md,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
            searchHitSubtitle(hit)?.let {
                Text(it, fontSize = FontSize.sm, color = colors.textMuted, modifier = Modifier.padding(top = 2.dp))
            }
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
    }
}

/** Aperçu d'un site avant import ; [onImported] reçoit l'ID du secteur importé. */
@Composable
fun SitePreviewScreen(siteId: Long, onImported: (String) -> Unit) {
    val colors = AppTheme.colors
    val graph = AppGraph.get(LocalContext.current)
    val scope = rememberCoroutineScope()
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<PreviewState>(PreviewState.Loading) }
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    val importedIds by graph.importedSectorsRepo.sectors.collectAsState(initial = emptyList())

    LaunchedEffect(siteId, attempt) {
        state = PreviewState.Loading
        state = try {
            graph.camptocamp.getSector(siteId)?.let { PreviewState.Ready(it) } ?: PreviewState.Error(NO_GPS_MESSAGE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PreviewState.Error(camptocampErrorMessage(e))
        }
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        when (val s = state) {
            PreviewState.Loading -> Spinner()
            is PreviewState.Error -> ErrorWithRetry(s.message, onRetry = { attempt++ })
            is PreviewState.Ready -> {
                val sector = s.sector
                val rows = remember(sector) { previewRows(sector) }
                val commonRock = remember(rows) { commonRockType(rows.map { it.rockType }) }
                val alreadyImported = importedIds.any { it.id == sector.id }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = Spacing.lg)) {
                    item {
                        Column(Modifier.fillMaxWidth().background(colors.surface).padding(Spacing.lg)) {
                            Text(sector.name, fontSize = FontSize.lg, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            sector.altitude?.let {
                                Text("Altitude : ${formatAltitude(it)}", fontSize = FontSize.sm, color = colors.textMuted)
                            }
                            commonRock?.let {
                                Text(it.label(), fontSize = FontSize.sm, color = colors.textMuted, modifier = Modifier.padding(top = 2.dp))
                            }
                            val undefined = rows.count { it.undefined }
                            if (undefined > 0) {
                                Text(
                                    "${countOf(undefined, "sous-secteur")} sans orientation sur Camptocamp : " +
                                        "à définir après l'import. D'ici là, ${if (undefined > 1) "ils ne comptent" else "il ne compte"} " +
                                        "pas dans les alertes.",
                                    fontSize = FontSize.sm,
                                    color = colors.warning,
                                    modifier = Modifier.padding(top = Spacing.sm),
                                )
                            }
                        }
                    }
                    item { SectionHeader(countOf(rows.size, "sous-secteur")) }
                    items(rows.size) { i -> PreviewRowItem(rows[i], showRock = commonRock == null) }
                    item { AttributionBlock(sector.attributions, Modifier.padding(top = Spacing.lg)) }
                }
                importError?.let {
                    Text(
                        it,
                        fontSize = FontSize.sm,
                        color = colors.danger,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm),
                    )
                }
                Button(
                    onClick = {
                        importing = true
                        importError = null
                        scope.launch {
                            try {
                                graph.importedSectorsRepo.upsert(sector)
                                onImported(sector.id)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                importError = IMPORT_SAVE_ERROR
                            } finally {
                                importing = false
                            }
                        }
                    },
                    enabled = !importing,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentContainer, contentColor = colors.white),
                    modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
                ) { Text(if (alreadyImported) "Mettre à jour l'import" else "Importer") }
            }
        }
    }
}

@Composable
private fun PreviewRowItem(row: PreviewRow, showRock: Boolean) {
    val colors = AppTheme.colors
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(row.name, fontSize = FontSize.md, color = colors.textPrimary)
                if (showRock) {
                    Text(row.rockType.label(), fontSize = FontSize.sm, color = colors.textMuted, modifier = Modifier.padding(top = 2.dp))
                }
            }
            OrientationLabel(
                row.orientation,
                color = if (row.undefined) colors.warning else colors.textMuted,
                fontWeight = if (row.undefined) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
    }
}

@Composable
private fun Spinner() {
    Column(Modifier.fillMaxWidth().padding(top = Spacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = AppTheme.colors.accent)
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        fontSize = FontSize.md,
        color = AppTheme.colors.textMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xxl),
    )
}

@Composable
private fun ErrorWithRetry(message: String, onRetry: () -> Unit) {
    val colors = AppTheme.colors
    Column(Modifier.fillMaxWidth().padding(Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, fontSize = FontSize.md, color = colors.danger, textAlign = TextAlign.Center)
        OutlinedButton(
            onClick = onRetry,
            border = BorderStroke(1.dp, colors.outline),
            modifier = Modifier.padding(top = Spacing.sm),
        ) { Text("Réessayer", color = colors.accent) }
    }
}

@Composable
internal fun fieldColors() = AppTheme.colors.let { colors ->
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedContainerColor = colors.surface,
        unfocusedContainerColor = colors.surface,
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.outline,
        cursorColor = colors.accent,
    )
}
