package app.lipovka.domain

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** Sunrise and sunset in minutes after local midnight; null on polar day or night. */
data class SunTimes(val rise: Int, val set: Int)

object Sun {
    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)

    /** The sun's year on [date], as an angle. */
    private fun year(date: LocalDate) = 2 * Math.PI / 365 * (date.dayOfYear - 1)

    /** Half the day's arc in degrees at a latitude; null on polar day or night. */
    private fun halfDay(date: LocalDate, lat: Double): Double? {
        val g = year(date)
        val decl = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) + 0.000907 * sin(2 * g) -
            0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val x = cos(rad(90.833)) / (cos(rad(lat)) * cos(decl)) - tan(rad(lat)) * tan(decl)
        return if (x > 1 || x < -1) null else deg(acos(x))
    }

    /**
     * How many minutes longer (or shorter) the day is than yesterday. Taken from the lengths themselves: sunrise and
     * sunset are each rounded to a minute, and their difference could say the day grows while it still shrinks.
     */
    fun growth(date: LocalDate, lat: Double): Int {
        val a = halfDay(date.minusDays(1), lat) ?: return 0
        val b = halfDay(date, lat) ?: return 0
        return ((b - a) * 8).roundToInt()
    }

    /** The latitude of a village in central Russia, when the player hasn't chosen a place. */
    const val HOME_LAT = 56.0

    /**
     * The clock of a chosen town. A place saved before its time zone was asked for has none: then the phone's own,
     * unless the town lies so far round the globe that it can't be, when its hour is told from the longitude.
     */
    fun zone(p: Place?, at: LocalDate, phone: ZoneId = ZoneId.systemDefault()): ZoneId {
        if (p == null) return phone
        if (p.zone.isNotEmpty()) runCatching { return ZoneId.of(p.zone) }
        val hours = (p.lon / 15).roundToInt()
        val mine = phone.rules.getOffset(at.atStartOfDay(phone).toInstant()).totalSeconds / 3600.0
        return if (kotlin.math.abs(mine - hours) > FAR_HOURS) java.time.ZoneOffset.ofHours(hours) else phone
    }

    /** Clocks run up to about three hours off the sun in places (western China); more than that is another zone. */
    private const val FAR_HOURS = 3.5

    /** The NOAA approximation, good to a couple of minutes. */
    fun times(date: LocalDate, lat: Double, lon: Double, zone: ZoneId = ZoneId.systemDefault()): SunTimes? {
        val g = year(date)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val ha = halfDay(date, lat) ?: return null
        val offset = zone.rules.getOffset(date.atStartOfDay(zone).toInstant()).totalSeconds / 60.0
        val noon = 720 - 4 * lon - eqTime + offset
        return SunTimes((noon - ha * 4).roundToInt(), (noon + ha * 4).roundToInt())
    }

    /** Typical times for a village in central Russia, when the player hasn't chosen a place. */
    fun fallback(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): SunTimes {
        val offsetH = zone.rules.getOffset(date.atStartOfDay(zone).toInstant()).totalSeconds / 3600.0
        return times(date, HOME_LAT, offsetH * 15, zone) ?: SunTimes(7 * 60, 19 * 60)
    }
}
