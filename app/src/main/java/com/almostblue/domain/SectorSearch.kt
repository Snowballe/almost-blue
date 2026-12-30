package com.almostblue.domain

import com.almostblue.data.Sector
import com.almostblue.data.SubSector
import java.text.Normalizer
import java.util.Locale

/** Un secteur retenu par la recherche, avec les sous-secteurs dont le nom correspond. */
data class SectorMatch(
    val sector: Sector,
    /** Vide si seul le nom du secteur correspond (ou si la recherche est vide). */
    val matchedSubSectors: List<SubSector>,
)

private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val WHITESPACE = Regex("\\s+")

/**
 * Forme comparable d'un texte : sans accents ni casse, apostrophe typographique
 * ramenée à l'apostrophe droite, espaces normalisés (« L’Impératrice » → « l'imperatrice »).
 */
fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
        .lowercase(Locale.ROOT)
        .replace("œ", "oe")
        .replace("æ", "ae")
        .replace('’', '\'')
        .replace(WHITESPACE, " ")
        .trim()

/**
 * Filtre [sectors] sur le nom du secteur et celui de ses sous-secteurs (sous-chaîne,
 * sans casse ni accents). Un sous-secteur qui correspond fait remonter son secteur.
 * L'ordre d'entrée est préservé ; une recherche vide renvoie tout.
 */
fun filterSectors(sectors: List<Sector>, query: String): List<SectorMatch> {
    val q = normalizeForSearch(query)
    if (q.isEmpty()) return sectors.map { SectorMatch(it, emptyList()) }
    return sectors.mapNotNull { sector ->
        val subs = sector.subSectors.filter { q in normalizeForSearch(it.name) }
        if (q in normalizeForSearch(sector.name) || subs.isNotEmpty()) SectorMatch(sector, subs) else null
    }
}
