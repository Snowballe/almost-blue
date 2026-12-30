package com.almostblue.domain

import com.almostblue.data.OpenMeteoDaily
import com.almostblue.data.OpenMeteoHourly
import com.almostblue.data.parseOpenMeteoResponse
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Créneaux de jour bornés par le lever et le coucher du soleil (repli 7h-20h). */
class DaylightTest {

    private val paris = ZoneId.of("Europe/Paris")

    /** 48 h de beau temps à partir de [day] 00h (heure de Paris), avec lever/coucher optionnels. */
    private fun forecast(day: String, sunrise: String?, sunset: String?): WeatherForecast {
        val start = LocalDate.parse(day)
        val dates = listOf(start, start.plusDays(1)).map { it.toString() }
        val time = dates.flatMap { d -> (0 until 24).map { h -> "%sT%02d:00".format(d, h) } }
        val hourly = OpenMeteoHourly(
            time = time,
            temperature2m = List(48) { 12.0 },
            windspeed10m = List(48) { 0.0 },
            winddirection10m = List(48) { 0.0 },
            precipitation = List(48) { 0.0 },
            precipitationProbability = List(48) { 0.0 },
            weathercode = List(48) { 0 },
            daily = OpenMeteoDaily(
                time = dates,
                sunrise = dates.map { d -> sunrise?.let { "${d}T$it" } },
                sunset = dates.map { d -> sunset?.let { "${d}T$it" } },
            ),
        )
        return buildForecast(hourly)
    }

    private fun midnight(day: String) = LocalDate.parse(day).atStartOfDay(paris).toInstant().toEpochMilli()

    private fun window(f: WeatherForecast, day: String) =
        getSubSectorSummary(f, Orientation.S, RockType.FAST, horizonHours = 24, nowMs = midnight(day) - 1).nextGoodWindow

    @Test
    fun `hiver - Buoux le 30 decembre, fenetre bornee par le jour`() {
        // Lever 08:06, coucher 17:03 : 8h compte (54 min de jour), 17h non (3 min)
        val w = window(forecast("2026-12-30", "08:06", "17:03"), "2026-12-30")!!
        assertEquals("2026-12-30", w.date)
        assertEquals(8, w.startHour)
        assertEquals(17, w.endHour)
    }

    @Test
    fun `fenetre - porte le lever et le coucher du jour, null en repli`() {
        val w = window(forecast("2026-12-30", "08:06", "17:32"), "2026-12-30")!!
        assertEquals(Daylight(8 * 60 + 6, 17 * 60 + 32), w.daylight)
        assertEquals(18, w.endHour) // créneau de 17h gardé (32 min de jour) : le scoring ne change pas
        assertTrue(w.endsAfterSunset)
        assertEquals(17 * 60 + 32, w.displayEndMinutes)
        assertNull(window(forecast("2026-12-30", null, null), "2026-12-30")!!.daylight)
    }

    @Test
    fun `hiver - Brest, lever a 9h05, le creneau de 9h compte`() {
        val w = window(forecast("2026-12-30", "09:05", "17:15"), "2026-12-30")!!
        assertEquals(9, w.startHour)
        assertEquals(17, w.endHour)
    }

    @Test
    fun `ete - fenetre plus large que l'ancien 7h-20h`() {
        val w = window(forecast("2026-06-21", "05:55", "21:15"), "2026-06-21")!!
        assertEquals(6, w.startHour)
        assertEquals(21, w.endHour)
    }

    @Test
    fun `repli - sans lever ni coucher, creneaux de 7h a 20h inclus`() {
        val w = window(forecast("2026-12-30", null, null), "2026-12-30")!!
        assertEquals(7, w.startHour)
        assertEquals(21, w.endHour)
    }

    @Test
    fun `creneau a cheval sur le coucher - garde a partir de 30 min de jour`() {
        val slot17 = WeatherSlot("2026-12-30", 17, WeatherScore.GOOD, 8.0, 12.0, 0.0, 0.0, 0.0, 0.0, 0, 0.0, 0.0)
        val before = forecast("2026-12-30", "08:00", "17:29")
        val at = forecast("2026-12-30", "08:00", "17:30")
        assertFalse(isDaylightSlot(slot17, before)) // 29 min
        assertTrue(isDaylightSlot(slot17, at)) // 30 min
        assertEquals(29, daylightMinutesInSlot(17, Daylight(8 * 60, 17 * 60 + 29)))
        assertEquals(0, daylightMinutesInSlot(19, Daylight(8 * 60, 17 * 60 + 29)))
        assertNull(daylightMinutesInSlot(17, null))
    }

    @Test
    fun `apres le coucher - plus de fenetre aujourd'hui, la suivante est demain`() {
        val f = forecast("2026-12-30", "08:06", "17:03")
        val evening = LocalDate.parse("2026-12-30").atTime(17, 30).atZone(paris).toInstant().toEpochMilli()
        val w = getSubSectorSummary(f, Orientation.S, RockType.FAST, horizonHours = 24, nowMs = evening).nextGoodWindow!!
        assertEquals("2026-12-31", w.date)
        assertEquals(8, w.startHour)
    }

    @Test
    fun `buildDaylight - jour illisible ou incoherent ignore, les autres gardes`() {
        val daylight = buildDaylight(
            OpenMeteoDaily(
                time = listOf("2026-12-30", "2026-12-31", "2027-01-01"),
                sunrise = listOf("2026-12-30T08:06", null, "2027-01-01T18:00"),
                sunset = listOf("2026-12-30T17:03", "2026-12-31T17:04", "2027-01-01T08:00"),
            ),
        )
        assertEquals(mapOf("2026-12-30" to Daylight(486, 1023)), daylight)
        assertTrue(buildDaylight(null).isEmpty())
    }

    @Test
    fun `parsing - bloc daily lu, absent tolere`() {
        val body = """
            {"hourly": {"time": ["2026-12-30T08:00"], "temperature_2m": [5.0], "windspeed_10m": [3.0],
              "precipitation": [0.0], "weathercode": [0]},
             "daily": {"time": ["2026-12-30"], "sunrise": ["2026-12-30T08:06"], "sunset": ["2026-12-30T17:03"]}}
        """.trimIndent()
        val parsed = parseOpenMeteoResponse(body)
        assertEquals(listOf("2026-12-30T08:06"), parsed.daily?.sunrise)
        assertEquals(Daylight(486, 1023), buildForecast(parsed).daylight["2026-12-30"])

        val noDaily = parseOpenMeteoResponse(body.substringBefore(",\n \"daily\"") + "}")
        assertNull(noDaily.daily)
        assertTrue(buildForecast(noDaily).daylight.isEmpty())
    }
}
