package com.almostblue.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.almostblue.AppGraph
import com.almostblue.BuildConfig
import com.almostblue.data.Sector
import com.almostblue.domain.GeoBounds
import com.almostblue.domain.ScreenPoint
import com.almostblue.domain.pinsNear
import com.almostblue.domain.SubSectorSummary
import com.almostblue.domain.boundsOf
import com.almostblue.domain.shouldReframe
import com.almostblue.domain.getSubSectorSummary
import com.almostblue.ui.components.FavoriteButton
import com.almostblue.ui.components.MapLegend
import com.almostblue.ui.components.OrientationLabel
import com.almostblue.ui.components.ScoreBadge
import com.almostblue.ui.components.rememberIsOnline
import com.almostblue.ui.theme.AppTheme
import com.almostblue.ui.theme.FontSize
import com.almostblue.ui.theme.Spacing
import com.almostblue.ui.theme.scoreGradientColor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.plugins.annotation.Circle
import org.maplibre.android.plugins.annotation.CircleManager
import org.maplibre.android.plugins.annotation.CircleOptions
import org.maplibre.android.utils.ColorUtils

private val SHEET_HEIGHT = 460.dp

/** Rayon visible des pins (diamètre 24 dp). */
private const val PIN_RADIUS_DP = 12f

/**
 * Rayon de la zone de tap autour d'un pin : 24 dp, soit une cible de 48 dp. Le plugin
 * annotations ne teste que le disque dessiné ; on résout donc le tap nous-mêmes
 * (pin le plus proche dans ce rayon, en pixels écran).
 */
private val PIN_TAP_RADIUS = 24.dp

private const val MAP_DESCRIPTION =
    "Carte des secteurs d'escalade. Chaque pin est un secteur, coloré selon les conditions : " +
        "tu peux toucher un pin pour voir ses sous-secteurs."
private val FRANCE_CENTER = LatLng(46.5, 2.3)

/** Marges du cadrage automatique : en haut, place pour la légende et le bandeau hors ligne. */
private val FRAME_PADDING_SIDE = 48.dp
private val FRAME_PADDING_TOP = 140.dp
private val FRAME_PADDING_BOTTOM = 48.dp

/** Zoom d'un cadrage sur un seul secteur, et zoom maximal d'un cadrage sur plusieurs secteurs proches. */
private const val FRAME_MAX_ZOOM = 11.0

/** Style raster OSM sans clé — équivalent de l'OSM_STYLE de MapScreen.tsx. */
private const val OSM_STYLE_JSON = """
{
  "version": 8,
  "sources": {
    "osm": {
      "type": "raster",
      "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
      "tileSize": 256,
      "attribution": "© OpenStreetMap contributors"
    }
  },
  "layers": [{"id": "osm", "type": "raster", "source": "osm"}]
}
"""

/**
 * Carte des secteurs — port de MapScreen.tsx. Pins = cercles de 24 dp à bord blanc
 * (CircleManager), colorés par le meilleur score des sous-secteurs, avec une zone de
 * tap de 48 dp. Panneau glissant : spring à l'ouverture, timing 220 ms à la fermeture,
 * overlay 40 % ; le retour système le ferme.
 */
@Composable
fun MapScreen(onOpenSector: (String) -> Unit) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val graph = AppGraph.get(context)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val sheetHeightPx = with(density) { SHEET_HEIGHT.toPx() }
    val tapRadiusPx = with(density) { PIN_TAP_RADIUS.toPx() }
    val online by rememberIsOnline()

    var selected by remember { mutableStateOf<Sector?>(null) }
    /** Pins superposés touchés d'un coup : le panneau propose d'abord de choisir. */
    var pickList by remember { mutableStateOf<List<Sector>>(emptyList()) }
    var sheetVisible by remember { mutableStateOf(false) }
    /** 0 = panneau ouvert, 1 = replié sous l'écran (fraction de SHEET_HEIGHT). */
    val slide = remember { Animatable(1f) }

    var pinColors by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var circles by remember { mutableStateOf<Map<String, Circle>>(emptyMap()) }
    var circleManager by remember { mutableStateOf<CircleManager?>(null) }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    /** Boîte du dernier cadrage automatique ; null tant qu'aucun cadrage n'a eu lieu. */
    var lastFramed by remember { mutableStateOf<GeoBounds?>(null) }
    /** Passe à true au premier geste de l'utilisateur : plus aucun recadrage automatique ensuite. */
    var userMoved by remember { mutableStateOf(false) }
    val sectors by graph.catalog.all.collectAsState(initial = emptyList())
    val currentSectors by rememberUpdatedState(sectors)

    val openSheet: (Sector) -> Unit = { sector ->
        selected = sector
        pickList = emptyList()
        sheetVisible = true
        scope.launch {
            // Approximation Compose du spring RN bounciness=4 (léger rebond).
            slide.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 380f))
        }
    }
    val currentOpenSheet by rememberUpdatedState(openSheet)

    val openPicker: (List<Sector>) -> Unit = { candidates ->
        selected = null
        pickList = candidates
        sheetVisible = true
        scope.launch { slide.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 380f)) }
    }
    val currentOpenPicker by rememberUpdatedState(openPicker)

    fun closeSheet(then: (() -> Unit)? = null) {
        scope.launch {
            slide.animateTo(1f, tween(durationMillis = 220))
            sheetVisible = false
            selected = null
            pickList = emptyList()
            then?.invoke()
        }
    }

    BackHandler(enabled = sheetVisible) { closeSheet() }

    // Couleur des pins : toutes les requêtes en parallèle, une seule mise à
    // jour d'état à la fin ; une erreur réseau sur un secteur n'annule pas les
    // autres (équivalent du Promise.allSettled de la v1.3). Relancé au retour
    // du réseau ; hors ligne, on garde les couleurs déjà connues.
    LaunchedEffect(sectors, online) {
        if (sectors.isEmpty() || !online) return@LaunchedEffect
        pinColors = supervisorScope {
            sectors.map { sector ->
                async {
                    runCatching {
                        val forecast =
                            graph.openMeteo.getCachedForecast(sector.latitude, sector.longitude)
                        val best = sector.subSectors.maxOf { ss ->
                            getSubSectorSummary(forecast, ss.orientation, ss.rockType).numericScore
                        }
                        sector.id to scoreGradientColor(best).toArgb()
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }

    // Cadrage sur les secteurs du catalogue : au premier chargement, puis quand la
    // liste change de façon notable (shouldReframe), jamais après un geste.
    val framePadding = with(density) {
        intArrayOf(FRAME_PADDING_SIDE.roundToPx(), FRAME_PADDING_TOP.roundToPx(), FRAME_PADDING_SIDE.roundToPx(), FRAME_PADDING_BOTTOM.roundToPx())
    }
    LaunchedEffect(sectors, mapRef) {
        val map = mapRef ?: return@LaunchedEffect
        val bounds = boundsOf(sectors.map { it.latitude to it.longitude })
        if (!shouldReframe(lastFramed, bounds, userMoved) || bounds == null) return@LaunchedEffect
        val firstFrame = lastFramed == null
        lastFramed = bounds
        // mapRef n'est posé qu'une fois le style chargé : la vue a déjà sa taille.
        frameCamera(map, bounds, framePadding, animate = !firstFrame)
    }

    val accentRgba = ColorUtils.colorToRgbaString(colors.accent.toArgb())
    val whiteRgba = ColorUtils.colorToRgbaString(colors.white.toArgb())

    // Pins = secteurs du catalogue (intégrés + importés) : recréés quand la liste change.
    LaunchedEffect(sectors, circleManager) {
        val manager = circleManager ?: return@LaunchedEffect
        manager.deleteAll()
        circles = sectors.associate { sector ->
            sector.id to manager.create(
                CircleOptions()
                    .withLatLng(LatLng(sector.latitude, sector.longitude))
                    .withCircleRadius(PIN_RADIUS_DP)
                    .withCircleColor(accentRgba)
                    .withCircleStrokeColor(whiteRgba)
                    .withCircleStrokeWidth(2.5f),
            )
        }
    }

    // Applique les couleurs une fois pins ET météo disponibles (ordre libre).
    LaunchedEffect(pinColors, circles) {
        val manager = circleManager ?: return@LaunchedEffect
        if (circles.isEmpty() || pinColors.isEmpty()) return@LaunchedEffect
        for ((id, circle) in circles) {
            pinColors[id]?.let { circle.circleColor = ColorUtils.colorToRgbaString(it) }
        }
        manager.update(circles.values.toList())
    }

    val mapView = remember {
        MapLibre.getInstance(context)
        // Tile usage policy OSM : les requêtes vers tile.openstreetmap.org
        // doivent identifier l'application (User-Agent dédié), sous peine de
        // blocage silencieux des tuiles. Idempotent, ne touche que MapLibre.
        HttpRequestUtil.setOkHttpClient(
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header("User-Agent", "AlmostBlue/${BuildConfig.VERSION_NAME} (com.almostblue; Android)")
                            .build(),
                    )
                }
                .build(),
        )
        MapView(context).apply { onCreate(null) }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = MAP_DESCRIPTION },
            factory = {
                mapView.apply {
                    contentDescription = MAP_DESCRIPTION
                    getMapAsync { map ->
                        map.cameraPosition = CameraPosition.Builder()
                            .target(FRANCE_CENTER)
                            .zoom(5.0)
                            .build()
                        map.addOnCameraMoveStartedListener { reason ->
                            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) userMoved = true
                        }
                        map.setStyle(Style.Builder().fromJson(OSM_STYLE_JSON)) { style ->
                            circleManager = CircleManager(this, map, style)
                            mapRef = map
                            map.addOnMapClickListener { point ->
                                val hits = sectorsNear(map, point, currentSectors, tapRadiusPx)
                                when {
                                    hits.size == 1 -> currentOpenSheet(hits.single())
                                    hits.size > 1 -> currentOpenPicker(hits)
                                }
                                hits.isNotEmpty()
                            }
                        }
                    }
                }
            },
        )

        Column(
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (!online) {
                Text(
                    "Hors ligne : carte et météo indisponibles",
                    fontSize = FontSize.sm,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.background,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.warning)
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                )
            }
            MapLegend()
        }

        if (sheetVisible) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.black.copy(alpha = 0.4f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { closeSheet() },
            )

            selected?.let { sector ->
                SectorSheet(
                    sector = sector,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .graphicsLayer { translationY = slide.value * sheetHeightPx },
                    onNavigateToDetail = {
                        // Capturer l'id AVANT la fermeture : closeSheet null-ifie
                        // `selected` à la fin de l'animation (même piège qu'en v1.3).
                        val sectorId = sector.id
                        closeSheet { onOpenSector(sectorId) }
                    },
                )
            } ?: pickList.takeIf { it.isNotEmpty() }?.let { candidates ->
                SectorPickerSheet(
                    sectors = candidates,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .graphicsLayer { translationY = slide.value * sheetHeightPx },
                    onPick = { sector ->
                        selected = sector
                        pickList = emptyList()
                    },
                )
            }
        }
    }
}

/**
 * Cadre [bounds] avec [padding] (gauche, haut, droite, bas, en px). Un seul secteur, ou des
 * secteurs très proches : zoom limité à [FRAME_MAX_ZOOM] pour garder le contexte.
 */
private fun frameCamera(map: MapLibreMap, bounds: GeoBounds, padding: IntArray, animate: Boolean) {
    val update = if (bounds.latSpan < 1e-4 && bounds.lonSpan < 1e-4) {
        CameraUpdateFactory.newLatLngZoom(LatLng(bounds.south, bounds.west), FRAME_MAX_ZOOM)
    } else {
        val latLngBounds = LatLngBounds.Builder()
            .include(LatLng(bounds.south, bounds.west))
            .include(LatLng(bounds.north, bounds.east))
            .build()
        CameraUpdateFactory.newLatLngBounds(latLngBounds, padding[0], padding[1], padding[2], padding[3])
    }
    val capZoom = {
        if (map.cameraPosition.zoom > FRAME_MAX_ZOOM) map.moveCamera(CameraUpdateFactory.zoomTo(FRAME_MAX_ZOOM))
    }
    // runCatching : newLatLngBounds lève si la vue n'a pas encore de taille.
    runCatching {
        if (animate) {
            map.animateCamera(
                update,
                600,
                object : MapLibreMap.CancelableCallback {
                    override fun onFinish() = capZoom()
                    override fun onCancel() = Unit
                },
            )
        } else {
            map.moveCamera(update)
            capZoom()
        }
    }
}

/** Secteurs dont le pin est à moins de [radiusPx] du tap (pixels écran), du plus proche au plus lointain. */
private fun sectorsNear(map: MapLibreMap, tap: LatLng, sectors: List<Sector>, radiusPx: Float): List<Sector> {
    fun LatLng.onScreen() = map.projection.toScreenLocation(this).let { ScreenPoint(it.x.toDouble(), it.y.toDouble()) }
    val byId = sectors.associateBy { it.id }
    val pins = sectors.map { it.id to LatLng(it.latitude, it.longitude).onScreen() }
    return pinsNear(tap.onScreen(), pins, radiusPx.toDouble()).mapNotNull { byId[it] }
}

/**
 * Pins superposés : un bouton de 48 dp par secteur, avec son nom et le badge de son
 * meilleur sous-secteur. Le choix ouvre le panneau du secteur à la place.
 */
@Composable
private fun SectorPickerSheet(
    sectors: List<Sector>,
    modifier: Modifier = Modifier,
    onPick: (Sector) -> Unit,
) {
    val colors = AppTheme.colors
    val graph = AppGraph.get(LocalContext.current)

    // Meilleur résumé par secteur, depuis la prévision en cache ; absent hors ligne.
    var best by remember(sectors) { mutableStateOf<Map<String, SubSectorSummary>>(emptyMap()) }
    LaunchedEffect(sectors) {
        best = sectors.mapNotNull { sector ->
            runCatching {
                val forecast = graph.openMeteo.getCachedForecast(sector.latitude, sector.longitude)
                sector.id to sector.subSectors
                    .map { getSubSectorSummary(forecast, it.orientation, it.rockType) }
                    .maxBy { it.numericScore }
            }.getOrNull()
        }.toMap()
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(colors.surface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.border),
        )
        Text(
            "${sectors.size} secteurs ici. Tu peux choisir lequel ouvrir :",
            fontSize = FontSize.md,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        for (sector in sectors) {
            OutlinedButton(
                onClick = { onPick(sector) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, colors.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
            ) {
                Text(
                    sector.name,
                    fontSize = FontSize.md,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = Spacing.md),
                )
                ScoreBadge(best[sector.id])
            }
        }
    }
}

@Composable
private fun SectorSheet(
    sector: Sector,
    modifier: Modifier = Modifier,
    onNavigateToDetail: () -> Unit,
) {
    val colors = AppTheme.colors
    val graph = AppGraph.get(LocalContext.current)
    val scope = rememberCoroutineScope()
    val favoriteIds by graph.sectorsRepo.favoriteIds.collectAsState(initial = emptyList())

    // Prévision en cache (déjà chargée pour la couleur du pin) ; null hors ligne ou en erreur.
    var summaries by remember(sector.id) { mutableStateOf<Map<String, SubSectorSummary>>(emptyMap()) }
    LaunchedEffect(sector) {
        summaries = runCatching {
            val forecast = graph.openMeteo.getCachedForecast(sector.latitude, sector.longitude)
            sector.subSectors.associate { it.id to getSubSectorSummary(forecast, it.orientation, it.rockType) }
        }.getOrDefault(emptyMap())
    }

    Column(
        modifier
            .fillMaxWidth()
            .height(SHEET_HEIGHT)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(colors.surface)
            // Consomme les taps pour qu'ils ne ferment pas le panneau via l'overlay.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.xl),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = Spacing.sm)
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.border),
        )

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = Spacing.md, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                sector.name,
                fontSize = FontSize.lg,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = Spacing.md),
            )
            FavoriteButton(
                isFav = sector.id in favoriteIds,
                onToggle = { scope.launch { graph.sectorsRepo.toggleFavorite(sector.id) } },
                name = sector.name,
            )
        }

        if (sector.altitude != null) {
            Text(
                formatAltitude(sector.altitude),
                fontSize = FontSize.sm,
                color = colors.textMuted,
                modifier = Modifier.padding(bottom = Spacing.md),
            )
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.md),
        ) {
            for (ss in sector.subSectors) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        ss.name,
                        fontSize = FontSize.md,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = Spacing.md),
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        OrientationLabel(ss.orientation, color = colors.textMuted, fontWeight = FontWeight.Medium)
                        ScoreBadge(summaries[ss.id], Modifier.padding(top = Spacing.xs))
                    }
                }
                HorizontalDivider(color = colors.border, thickness = 1.dp)
            }
        }

        Button(
            onClick = onNavigateToDetail,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.accentContainer, contentColor = colors.white),
        ) {
            Text("Voir le détail →", fontSize = FontSize.md, fontWeight = FontWeight.SemiBold)
        }
    }
}
