package com.almostblue.data.camptocamp

/**
 * Résultat de recherche prêt à afficher.
 *
 * L'API ne dit pas, dans une liste, si un waypoint est le secteur d'un autre (aucun champ
 * parent, aucun filtre « sites racines »). On le déduit de la convention de nommage de
 * Camptocamp, « Site - Secteur » : un résultat est marqué comme secteur probable quand
 * son titre moins le dernier « - … » est le titre d'un AUTRE résultat de la même liste.
 * Sans ce site dans la liste, rien n'est marqué (« Calanques - Morgiou - Clown » sous
 * « Calanque de Morgiou », ou « Morlaix - Presqu'île de Primel », qui est un site).
 */
data class C2cSearchHit(
    val summary: C2cWaypointSummary,
    val title: String,
    /** Département (admin_limits), sinon massif, sinon pays ; null si l'API n'en donne pas. */
    val region: String?,
    /** Site parent probable, présent dans la même liste ; null sinon. */
    val probableParentId: Long? = null,
    val probableParentTitle: String? = null,
) {
    val isProbableSector: Boolean get() = probableParentId != null
}

fun toSearchHits(summaries: List<C2cWaypointSummary>): List<C2cSearchHit> {
    val titled = summaries.map { it to (it.locales.bestTitle() ?: "#${it.documentId}") }
    val byTitle = titled.associate { (summary, title) -> title.lowercase() to (summary.documentId to title) }
    return titled.map { (summary, title) ->
        val prefix = title.substringBeforeLast(" - ", missingDelimiterValue = "").trim()
        val parent = prefix.takeIf { it.isNotEmpty() }?.let { byTitle[it.lowercase()] }
            ?.takeIf { (id, _) -> id != summary.documentId }
        C2cSearchHit(summary, title, summary.region(), parent?.first, parent?.second)
    }
}
