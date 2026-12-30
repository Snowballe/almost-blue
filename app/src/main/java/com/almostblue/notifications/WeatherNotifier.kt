package com.almostblue.notifications

import com.almostblue.data.NotificationRepository
import com.almostblue.data.Sector
import com.almostblue.data.SectorsRepository
import com.almostblue.data.SettingsRepository
import com.almostblue.data.SubSector
import com.almostblue.domain.Orientation
import com.almostblue.domain.PARIS_ZONE
import com.almostblue.domain.RockType
import com.almostblue.domain.WeatherForecast
import com.almostblue.domain.WeatherScore
import com.almostblue.domain.isOffSeason
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

/**
 * Logique de notifications météo — port de checkAndNotify() et sendDailyDigest()
 * de spec/src/services/notificationService.ts.
 *
 * Flux :
 *  1. checkAndNotify() est appelé par le CheckWorker (WorkManager).
 *  2. Pour chaque secteur favori, on calcule le meilleur score par (orientation, roche).
 *     Les secteurs viennent de [sectorsProvider] (SectorCatalog : Sectors.kt + importés,
 *     lus depuis DataStore uniquement) ; un ID favori sans secteur résolu est ignoré.
 *  3. Si un score passe de !good → good par rapport au dernier check → notif.
 *  4. Les nouveaux scores sont persistés dans NotificationRepository.
 */

data class AppNotification(
    val title: String,
    val body: String,
    /** true pour le digest (style BigText Android). */
    val bigText: Boolean = false,
    /**
     * Clé de remplacement stable (tag NotificationManager) : une nouvelle
     * notification portant la même clé remplace la précédente dans la barre.
     * Alertes secteur → id du secteur ; null pour le digest (ID fixe).
     */
    val stableKey: String? = null,
)

/** Frontière vers NotificationManager — implémentée par AndroidNotifier, fake en test. */
interface Notifier {
    fun display(notification: AppNotification)
}

/** Clé de lastScores : ID du sous-secteur, stable quand son orientation est corrigée. */
fun subSectorScoreKey(subSectorId: String) = "sub:$subSectorId"

private val DIGEST_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM")

class WeatherNotifier(
    private val settingsRepo: SettingsRepository,
    private val sectorsRepo: SectorsRepository,
    private val notificationRepo: NotificationRepository,
    private val fetchForecast: suspend (latitude: Double, longitude: Double) -> WeatherForecast,
    private val notifier: Notifier,
    private val summarize: Summarizer = defaultSummarizer,
    private val sectorsProvider: suspend () -> List<Sector>,
    private val today: () -> LocalDate = { LocalDate.now(PARIS_ZONE) },
) {

    /**
     * Point d'entrée du check périodique.
     * Compare les scores actuels aux derniers scores connus et envoie des notifs
     * pour les transitions !good → good sur les secteurs favoris.
     */
    suspend fun checkAndNotify(force: Boolean = false) {
        val settings = settingsRepo.settings.first()

        if (!force && !settings.notificationsEnabled) return

        // Journal de fiabilité : la chaîne a tourné, quel que soit le
        // déclencheur (CheckWorker, ouverture d'app, check manuel). Avant la
        // garde saison : un passage estival dormant compte comme signe de vie.
        notificationRepo.setLastCheckAtMs(System.currentTimeMillis())

        // Respecter la saisonnalité : pas de notifs en été sauf si activé ou forcé
        val offSeason = isOffSeason(today(), settings.offseasonStart, settings.offseasonEnd)
        if (!force && !offSeason && !settings.notificationsInSummer) return

        val favoriteIds = sectorsRepo.favoriteIds.first()
        if (favoriteIds.isEmpty()) return

        val lastScores = notificationRepo.lastScores.first()
        val newScores = lastScores.toMutableMap()

        val favSectors = sectorsProvider().filter { it.id in favoriteIds }

        for (sector in favSectors) {
            val forecast = try {
                fetchForecast(sector.latitude, sector.longitude)
            } catch (_: Exception) {
                continue // Erreur réseau → on skip ce secteur
            }

            // Grouper par (orientation, roche), le premier sous-secteur servant de
            // représentant : deux roches d'une même face ne sèchent pas à la même
            // vitesse (ex. Pen-Hir N : Menhir FAST vs Face nord SLOW), chacune
            // mérite son propre suivi.
            val faceMap = LinkedHashMap<Pair<Orientation, RockType>, MutableList<SubSector>>()
            for (ss in sector.subSectors) {
                faceMap.getOrPut(ss.orientation to ss.rockType) { mutableListOf() }.add(ss)
            }

            val newlyGood = mutableListOf<GoodOrientation>()

            for ((face, members) in faceMap) {
                val (orientation, rockType) = face
                // Clé par sous-secteur : corriger une orientation à la main ne
                // change pas la clé, donc pas de re-notification. La face était
                // GOOD si l'un de ses sous-secteurs l'était.
                val keys = members.map { subSectorScoreKey(it.id) }
                // Anciens formats (sectorId:orientation:roche, puis sectorId:orientation),
                // lus en repli pour ne pas re-notifier à la migration, puis effacés.
                val faceKey = "${sector.id}:${orientation.name}:${rockType.name}"
                val legacyKey = "${sector.id}:${orientation.name}"
                val summary = summarize(forecast, orientation, rockType, 72)
                val wasGood = keys.any { lastScores[it] == WeatherScore.GOOD } ||
                    (lastScores[faceKey] ?: lastScores[legacyKey]) == WeatherScore.GOOD

                if (summary.score == WeatherScore.GOOD && !wasGood) {
                    newlyGood.add(GoodOrientation(orientation, members.first().name, summary.nextGoodWindow))
                }

                keys.forEach { newScores[it] = summary.score }
                newScores.remove(faceKey)
                newScores.remove(legacyKey)
            }

            if (newlyGood.isNotEmpty()) {
                val timing = formatNextWindow(getEarliestWindow(newlyGood.map { it.nextGoodWindow }), today())
                notifier.display(
                    AppNotification(
                        title = "${sector.name} — $timing",
                        body = buildNotificationBody(newlyGood, faceMap.size),
                        stableKey = sector.id,
                    ),
                )
            }
        }

        notificationRepo.setScores(newScores)
    }

    /**
     * Envoie la notification de digest quotidien.
     * Gardes :
     *  - notificationsEnabled + digestEnabled (jamais bypassées)
     *  - favoriteIds non vide
     *  - contenu identique au dernier digest envoyé (pas de nouvelle info → silence)
     *  - même jour calendaire (Paris) que lastDigestDate (garde anti-doublon intra-journalier)
     * Passer force=true pour bypasser les deux gardes de dédup (bouton debug).
     */
    suspend fun sendDailyDigest(force: Boolean = false) {
        val settings = settingsRepo.settings.first()
        if (!settings.notificationsEnabled || !settings.digestEnabled) return

        val favoriteIds = sectorsRepo.favoriteIds.first()
        if (favoriteIds.isEmpty()) return

        val favSectors = sectorsProvider().filter { it.id in favoriteIds }
        val forecasts = mutableMapOf<String, WeatherForecast>()

        for (sector in favSectors) {
            try {
                forecasts[sector.id] = fetchForecast(sector.latitude, sector.longitude)
            } catch (_: Exception) {
                // Erreur réseau → ce secteur sera absent de la map, buildDigestLines le skipera
            }
        }

        val lines = buildDigestLines(favSectors, forecasts, summarize, today())
        if (lines.isEmpty()) return

        val body = lines.joinToString("\n")
        val todayStr = today().toString() // ISO "2026-12-15", format de lastDigestDate

        if (!force && body == notificationRepo.lastDigestSummary.first()) return
        if (!force && todayStr == notificationRepo.lastDigestDate.first()) return

        notifier.display(
            AppNotification(
                title = "Résumé grimpe · ${DIGEST_DATE_FORMAT.format(today())}",
                body = body,
                bigText = true,
            ),
        )

        notificationRepo.setLastDigestSummary(body)
        notificationRepo.setLastDigestDate(todayStr)
        // Journal de fiabilité : heure de tir réelle, affichée dans Réglages.
        notificationRepo.setLastDigestFiredAtMs(System.currentTimeMillis())
    }
}
