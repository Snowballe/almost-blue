package com.almostblue.ui.screens

import com.almostblue.data.Sector
import com.almostblue.data.camptocamp.C2cSearchHit
import com.almostblue.domain.GoodWindow
import com.almostblue.domain.Orientation
import com.almostblue.domain.RockType
import com.almostblue.domain.label
import com.almostblue.domain.normalizeForSearch
import com.almostblue.domain.ScoreWeights
import com.almostblue.domain.SubSectorSummary
import com.almostblue.domain.WeatherForecast
import com.almostblue.domain.formatRelativeAge
import com.almostblue.domain.getSubSectorSummary
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Textes d'écran purs (sans Compose ni Android) : élision, pluriels, fenêtre de grimpe,
 * explication du score, fraîcheur, erreurs météo, messages d'import.
 */

// ─── Français : élision et pluriel ───────────────────────────────────────────

/** Mots courants à h aspiré (pas d'élision) ; les autres h sont traités comme muets. */
private val H_ASPIRE = setOf(
    "hache", "haie", "hall", "halle", "hameau", "hangar", "harpe", "hasard", "haut", "haute",
    "hauteur", "hautes", "hauts", "hérisson", "héros", "hêtre", "hibou", "honte", "houle", "hutte",
)

private val VOWELS = setOf('a', 'e', 'i', 'o', 'u', 'y')

private fun startsWithElidingSound(word: String): Boolean {
    val first = word.trimStart().substringBefore(' ').lowercase(Locale.FRENCH)
    if (first.isEmpty()) return false
    val bare = Normalizer.normalize(first, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
    val c = bare.first()
    return when {
        c in VOWELS -> true
        c == 'h' -> first.trimEnd('\'', '’') !in H_ASPIRE
        else -> false
    }
}

/** « de Buoux », « d'Autoroute », « d'Hautecourt » (h muet par défaut), « de Hauteur ». */
fun deName(name: String): String = if (startsWithElidingSound(name)) "d'$name" else "de $name"

/** « 1 sous-secteur », « 2 sous-secteurs » ; 0 au singulier. */
fun countOf(n: Int, singular: String, plural: String = singular + "s"): String =
    "$n ${if (n > 1) plural else singular}"

// ─── Fenêtre de grimpe ───────────────────────────────────────────────────────

private val WINDOW_DAY_FORMAT = DateTimeFormatter.ofPattern("EEE d", Locale.FRENCH)

/** Heure en minutes depuis minuit → « 17h32 », ou « 17h » à l'heure pile. */
fun formatClock(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0) "${h}h" else "${h}h%02d".format(m)
}

/**
 * « mer. 30, 14h-17h », ou « mer. 30, 14h » pour un créneau unique. Bornes ramenées
 * au lever et au coucher du soleil quand ils tombent dans la fenêtre : « ven. 1, 16h-17h32 ».
 */
fun formatWindow(w: GoodWindow): String {
    val day = WINDOW_DAY_FORMAT.format(LocalDate.parse(w.date))
    if (w.startHour == w.endHour) return "$day, ${w.startHour}h"
    return "$day, ${formatClock(w.displayStartMinutes)}-${formatClock(w.displayEndMinutes)}"
}

fun nextWindowText(w: GoodWindow): String = "Prochaine fenêtre grimpable : ${formatWindow(w)}"

/**
 * Avertissement quand la fenêtre déborde sur la nuit ; null sinon, et toujours en repli
 * 7h-20h (lever et coucher inconnus).
 */
fun windowNightWarning(w: GoodWindow): String? {
    val daylight = w.daylight ?: return null
    val parts = buildList {
        if (w.startsBeforeSunrise) add("Avant ${formatClock(daylight.sunriseMinutes)}, il fait encore nuit.")
        if (w.endsAfterSunset) add("De nuit après ${formatClock(daylight.sunsetMinutes)} : pense à ta frontale.")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
}

/** Fenêtre la plus proche ; null si aucune. */
fun earliestWindow(windows: List<GoodWindow?>): GoodWindow? =
    windows.filterNotNull().minWithOrNull(compareBy({ it.date }, { it.startHour }))

/** Résumé d'un secteur pour la liste : meilleur score de ses sous-secteurs, fenêtre la plus proche. */
data class SectorOutlook(val best: SubSectorSummary, val nextWindow: GoodWindow?)

fun sectorOutlook(
    sector: Sector,
    forecast: WeatherForecast,
    summarize: (WeatherForecast, Sector, Int) -> SubSectorSummary = { f, s, i ->
        val ss = s.subSectors[i]
        getSubSectorSummary(f, ss.orientation, ss.rockType)
    },
): SectorOutlook? {
    if (sector.subSectors.isEmpty()) return null
    val summaries = sector.subSectors.indices.map { summarize(forecast, sector, it) }
    return SectorOutlook(
        best = summaries.maxBy { it.numericScore },
        nextWindow = earliestWindow(summaries.map { it.nextGoodWindow }),
    )
}

// ─── Nombres et unités ───────────────────────────────────────────────────────

/** Espace insécable, entre un nombre et son unité (« 80 m »). */
const val NBSP = '\u00A0'

/** Espace fine insécable, devant %, °C et km/h (« 40 % »). */
const val NNBSP = '\u202F'

/** 2.5 → « 2,5 », 2.0 → « 2 », signe retiré. */
fun pts(value: Double): String {
    val a = abs(value)
    return if (a == Math.floor(a)) a.toLong().toString() else "%.1f".format(Locale.FRENCH, a)
}

/** Signe explicite : « -2,5 », « +2 » (trait d'union ASCII, pas de tiret long). */
fun signed(value: Double): String = (if (value < 0) "-" else "+") + pts(value)

private val SPACE_BEFORE_UNIT = Regex("""(\d) (m|km|h|min|mm|voies?)\b""")
private val SPACE_BEFORE_FINE_UNIT = Regex("""(\d) ?(%|°C)""")

/**
 * Notes affichées : espace insécable entre un nombre et son unité (« 50 m », « 5 voies »),
 * fine insécable devant % et °C. Les cotations (« 4-8b ») et les routes (« RN 165 ») restent.
 */
fun nbspUnits(text: String): String = text
    .replace(SPACE_BEFORE_UNIT) { "${it.groupValues[1]}$NBSP${it.groupValues[2]}" }
    .replace(SPACE_BEFORE_FINE_UNIT) { "${it.groupValues[1]}$NNBSP${it.groupValues[2]}" }

// ─── Grande police ───────────────────────────────────────────────────────────

/** Échelle de police à partir de laquelle on raccourcit les libellés. */
const val LARGE_FONT_SCALE = 1.3f

fun isLargeFont(fontScale: Float): Boolean = fontScale >= LARGE_FONT_SCALE

fun searchPlaceholder(fontScale: Float): String =
    if (isLargeFont(fontScale)) "Rechercher" else "Rechercher un secteur"

fun formatAltitude(meters: Int): String = "$meters${NBSP}m"

fun percent(value: Double): String = "${pts(value)}$NNBSP%"

fun celsius(value: Double): String = "${pts(value)}$NNBSP°C"

fun kmh(value: Double): String = "${pts(value)}${NNBSP}km/h"

// ─── Explication du score ────────────────────────────────────────────────────

/** Une puce de la feuille d'explication : [label] en gras, puis [text]. */
data class ExplanationLine(val label: String, val text: String)

/** Puces chiffrées de « Comment est calculé le score ? », valeurs tirées de [ScoreWeights]. */
fun scoreExplanationLines(): List<ExplanationLine> = with(ScoreWeights) {
    listOf(
        ExplanationLine(
            "Pluie",
            "${signed(PRECIP_ACTIVE_PER_MM)}${NBSP}points par mm/h. Probabilité de pluie : " +
                "${signed(PRECIP_PROB_WARN)} dès ${percent(PRECIP_PROB_WARN_THRESHOLD)}, " +
                "${signed(PRECIP_PROB_HIGH)} dès ${percent(PRECIP_PROB_HIGH_THRESHOLD)}. " +
                "Orage ${signed(WMO_STORM_PENALTY)}, neige ${signed(WMO_SNOW_PENALTY)}, " +
                "forte averse ${signed(WMO_HEAVY_RAIN_PENALTY)}.",
        ),
        ExplanationLine(
            "Pluie récente",
            "séchage rapide (granite) ${signed(RECENT_RAIN_PER_MM_FAST)} par mm des dernières heures, " +
                "séchage lent (calcaire) ${signed(RECENT_RAIN_PER_MM_SLOW)} par mm de la dernière journée. " +
                "Grès et roches fragiles humides : ${signed(FAST_RESERVED_PENALTY)} de réserve en plus " +
                "après toute pluie de la journée.",
        ),
        ExplanationLine(
            "Température",
            "${signed(-TEMP_COLD_PER_DEG)} par degré sous le seuil de froid. Le seuil est plus haut " +
                "pour une face nord, plus bas pour une face sud.",
        ),
        ExplanationLine(
            "Vent",
            "${signed(WIND_DRYING_BONUS)} avec un vent de face qui sèche la paroi (il efface aussi le malus " +
                "de pluie récente), ${signed(WIND_STRONG_PENALTY)} au-delà de ${kmh(WIND_STRONG_THRESHOLD)}.",
        ),
        ExplanationLine(
            "Conditions excellentes",
            "${signed(DRY_STREAK_BONUS)} sans aucun malus sur roche sèche, ${signed(TEMP_IDEAL_BONUS)} de plus " +
                "entre ${pts(TEMP_IDEAL_MIN)} et ${celsius(TEMP_IDEAL_MAX)} (décalés selon l'orientation).",
        ),
        ExplanationLine(
            "Seuils",
            "le score part de ${pts(BASE)}/10. ${pts(THRESHOLD_GOOD)} et plus : grimpable ; " +
                "de ${pts(THRESHOLD_OK)} à ${pts(THRESHOLD_GOOD)} : incertain ; en dessous : défavorable.",
        ),
    )
}

// ─── Orientation : suggestion d'après le nom ─────────────────────────────────

private val CARDINAL_WORDS: List<Pair<Regex, Orientation>> = listOf(
    "nord[- ]?est" to Orientation.NE,
    "nord[- ]?ouest" to Orientation.NW,
    "sud[- ]?est" to Orientation.SE,
    "sud[- ]?ouest" to Orientation.SW,
    "nord" to Orientation.N,
    "sud" to Orientation.S,
    "est" to Orientation.E,
    "ouest" to Orientation.W,
).map { (pattern, o) -> Regex("(?<![\\p{L}])$pattern(?![\\p{L}])") to o }

/**
 * Orientation suggérée par le nom (« Face Ouest » → W, « Pilier Sud-Est » → SE) ; null
 * sinon. Composés d'abord ; insensible à la casse et aux accents. Une suggestion, jamais
 * appliquée d'office.
 */
fun suggestOrientation(name: String): Orientation? {
    val n = normalizeForSearch(name)
    return CARDINAL_WORDS.firstOrNull { (re, _) -> re.containsMatchIn(n) }?.second
}

/** Texte « source » de la rose des orientations. */
fun sourceOrientationText(source: Orientation?, isImported: Boolean): String = when {
    source == null && isImported -> "Camptocamp ne donne pas d'orientation"
    source == null -> "Le topo ne donne pas d'orientation"
    isImported -> "Orientation Camptocamp : ${source.label}"
    else -> "Orientation du topo : ${source.label}"
}

// ─── Roche ───────────────────────────────────────────────────────────────────

/** Roche commune à toutes les lignes (une seule mention dans l'en-tête) ; null si elles diffèrent. */
fun commonRockType(rocks: List<RockType>): RockType? = rocks.distinct().singleOrNull()

// ─── Ligne de liste ──────────────────────────────────────────────────────────

/** Méta d'une ligne de liste : « 8 sous-secteurs · 80 m ». */
fun sectorMeta(sector: Sector): String =
    listOfNotNull(countOf(sector.subSectors.size, "sous-secteur"), sector.altitude?.let(::formatAltitude))
        .joinToString(" · ")

// ─── Résultats de recherche ──────────────────────────────────────────────────

/** Ligne secondaire d'un résultat : « secteur de Buoux · Vaucluse · 450 m ». */
fun searchHitSubtitle(hit: C2cSearchHit): String? =
    listOfNotNull(probableSectorLabel(hit), hit.region, hit.summary.elevation?.let(::formatAltitude))
        .joinToString(" · ")
        .ifEmpty { null }

// ─── Fraîcheur et erreurs météo ──────────────────────────────────────────────

fun freshnessText(fetchedAtIso: String, nowMs: Long): String =
    "Mis à jour ${formatRelativeAge(fetchedAtIso, nowMs)} · tire vers le bas pour actualiser"

enum class ForecastErrorKind { OFFLINE, SERVICE }

/**
 * Hors ligne si l'appareil n'a pas de réseau ou si l'hôte est injoignable ; sinon le service
 * (HTTP 5xx, réponse invalide, délai dépassé côté Open-Meteo).
 */
fun forecastErrorKind(error: Throwable, online: Boolean): ForecastErrorKind = when {
    !online -> ForecastErrorKind.OFFLINE
    error is UnknownHostException || error is ConnectException || error is NoRouteToHostException ->
        ForecastErrorKind.OFFLINE
    else -> ForecastErrorKind.SERVICE
}

fun forecastErrorMessage(kind: ForecastErrorKind): String = when (kind) {
    ForecastErrorKind.OFFLINE -> "Hors ligne : la météo s'affichera au retour du réseau."
    ForecastErrorKind.SERVICE -> "Open-Meteo est indisponible pour le moment. Tu peux réessayer dans quelques minutes."
}

// ─── Import ──────────────────────────────────────────────────────────────────

data class ImportSnackbar(val message: String, val actionLabel: String?)

/** Message après un import ; l'action « Suivre » seulement si le secteur n'est pas déjà suivi. */
fun importSnackbar(alreadyFollowed: Boolean): ImportSnackbar =
    if (alreadyFollowed) ImportSnackbar("Import mis à jour.", null)
    else ImportSnackbar("Importé. Tu peux le suivre pour recevoir les alertes.", "Suivre")
