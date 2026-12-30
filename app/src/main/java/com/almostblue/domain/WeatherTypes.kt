package com.almostblue.domain

/** Port de spec/src/types/sector.ts (Orientation) et spec/src/types/weather.ts. */

enum class Orientation { N, NE, E, SE, S, SW, W, NW }

/**
 * Classe de séchage de la roche (même découpage que `CragWeather::RockClass` d'Oblyk).
 * - FAST : granite, quartzite… — sèche en quelques heures (fenêtre 6h, malus doux).
 * - FAST_RESERVED : grès, schiste, basalte… — sèche comme FAST mais reste fragile ou
 *   glissant humide : malus de réserve supplémentaire après toute pluie des 24h.
 * - SLOW : calcaire, conglomérat… — peut suinter 24h+ (fenêtre 24h, malus sévère).
 */
enum class RockType { FAST, FAST_RESERVED, SLOW }

enum class WeatherScore { GOOD, OK, BAD }

data class WeatherSlot(
    val date: String,
    val hour: Int,
    /** Score générique dérivé du numericScore (sans orientation ni rockType). */
    val score: WeatherScore,
    /** Score numérique additif, de 0 à 10. */
    val numericScore: Double,
    val temperature: Double,
    val windspeed: Double,
    /** Direction d'où vient le vent, en degrés météo (0° = N, 90° = E…). */
    val windDirection: Double,
    val precipitation: Double,
    val precipProbability: Double,
    val weatherCode: Int,
    /** mm de pluie cumulés sur les 6h précédentes (fenêtre roche rapide). */
    val recentRainMm6h: Double,
    /** mm de pluie cumulés sur les 24h précédentes (fenêtre roche lente). */
    val recentRainMm24h: Double,
)

data class GoodWindow(
    val date: String,
    val startHour: Int,
    val endHour: Int,
    /**
     * Lever et coucher du soleil de [date] quand ils sont connus ; null en repli 7h-20h.
     * Sert seulement à l'affichage : un créneau gardé (au moins 30 min de jour) peut
     * commencer avant le lever ou finir après le coucher.
     */
    val daylight: Daylight? = null,
) {
    /** Le premier créneau commence de nuit (avant le lever). */
    val startsBeforeSunrise: Boolean get() = daylight != null && startHour * 60 < daylight.sunriseMinutes

    /** Le dernier créneau finit de nuit (après le coucher). */
    val endsAfterSunset: Boolean get() = daylight != null && endHour * 60 > daylight.sunsetMinutes

    /** Début affiché, en minutes depuis minuit : le lever s'il tombe dans le premier créneau. */
    val displayStartMinutes: Int get() = if (startsBeforeSunrise) daylight!!.sunriseMinutes else startHour * 60

    /** Fin affichée, en minutes depuis minuit : le coucher s'il tombe dans le dernier créneau. */
    val displayEndMinutes: Int get() = if (endsAfterSunset) daylight!!.sunsetMinutes else endHour * 60
}

data class SubSectorSummary(
    val score: WeatherScore,
    /** Score numérique du meilleur créneau dans la fenêtre de 72h. */
    val numericScore: Double,
    /** Première fenêtre de créneaux consécutifs "good" ; null si aucune. */
    val nextGoodWindow: GoodWindow?,
)

data class WeatherForecast(
    val slots: List<WeatherSlot>,
    val source: String = "open-meteo",
    val fetchedAt: String,
    /** Date ISO (« 2026-12-30 ») → lever et coucher du soleil ; jour absent → repli 7h-20h. */
    val daylight: Map<String, Daylight> = emptyMap(),
)

/** Lever et coucher du soleil, en minutes depuis minuit, heure locale du site (fuseau de la requête). */
data class Daylight(val sunriseMinutes: Int, val sunsetMinutes: Int)
