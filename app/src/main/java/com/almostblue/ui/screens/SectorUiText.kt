package com.almostblue.ui.screens

import com.almostblue.data.Sector
import com.almostblue.domain.GoodWindow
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

/** « mer. 30, 14h-17h », ou « mer. 30, 14h » pour un créneau unique. */
fun formatWindow(w: GoodWindow): String {
    val day = WINDOW_DAY_FORMAT.format(LocalDate.parse(w.date))
    return if (w.startHour == w.endHour) "$day, ${w.startHour}h" else "$day, ${w.startHour}h-${w.endHour}h"
}

fun nextWindowText(w: GoodWindow): String = "Prochaine fenêtre grimpable : ${formatWindow(w)}"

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

// ─── Explication du score ────────────────────────────────────────────────────

/** 2.5 → « 2,5 », 2.0 → « 2 », signe retiré. */
fun pts(value: Double): String {
    val a = abs(value)
    return if (a == Math.floor(a)) a.toLong().toString() else "%.1f".format(Locale.FRENCH, a)
}

/** Lignes de la feuille « Comment est calculé le score ? », valeurs tirées de [ScoreWeights]. */
fun scoreExplanationLines(): List<String> = with(ScoreWeights) {
    listOf(
        "Pluie : chaque mm/h de pluie retire ${pts(PRECIP_ACTIVE_PER_MM)} points, une probabilité de pluie " +
            "de ${pts(PRECIP_PROB_WARN_THRESHOLD)} % ou plus en retire ${pts(PRECIP_PROB_WARN)}, " +
            "${pts(PRECIP_PROB_HIGH_THRESHOLD)} % ou plus ${pts(PRECIP_PROB_HIGH)}. Orages, neige et fortes " +
            "averses pèsent plus lourd.",
        "Pluie récente : sur une roche à séchage rapide (granite), ${pts(RECENT_RAIN_PER_MM_FAST)} point par mm " +
            "des dernières heures ; à séchage lent (calcaire), ${pts(RECENT_RAIN_PER_MM_SLOW)} par mm de la " +
            "dernière journée. Le grès et les roches fragiles humides prennent ${pts(FAST_RESERVED_PENALTY)} " +
            "point de réserve en plus après toute pluie de la journée.",
        "Température : le froid sec gêne peu (${pts(TEMP_COLD_PER_DEG)} point par degré sous le seuil). " +
            "Le seuil est plus haut pour une face nord, plus bas pour une face sud.",
        "Vent : un vent de face sèche la paroi (+${pts(WIND_DRYING_BONUS)} point, et il efface le malus de " +
            "pluie récente). Au-delà de ${pts(WIND_STRONG_THRESHOLD)} km/h, ${pts(WIND_STRONG_PENALTY)} point.",
        "Conditions excellentes : sans aucun malus et sur roche sèche, +${pts(DRY_STREAK_BONUS)} points, et " +
            "+${pts(TEMP_IDEAL_BONUS)} si la température est idéale pour l'adhérence " +
            "(${pts(TEMP_IDEAL_MIN)} à ${pts(TEMP_IDEAL_MAX)} °C, décalés selon l'orientation).",
        "Seuils : le score part de ${pts(BASE)} sur 10. ${pts(THRESHOLD_GOOD)} et plus : grimpable ; " +
            "de ${pts(THRESHOLD_OK)} à ${pts(THRESHOLD_GOOD)} : incertain ; en dessous : défavorable.",
    )
}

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
