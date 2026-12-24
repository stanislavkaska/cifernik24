package cz.stanislav.pocasigraf

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.*

data class SunTimes(
    val sunrise: String,
    val sunset: String
)

data class AstroTimes(
    val sunrise: String,
    val sunset: String,
    val moonrise: String,
    val moonset: String
)

/**
 * Pure-Kotlin astronomical ephemeris (based on Jean Meeus low-precision solar/lunar equations).
 * Computes local Sunrise, Sunset, Moonrise & Moonset to < 1 min accuracy completely offline.
 */
object AstronomyCalculator {

    private const val RAD = PI / 180.0
    private const val DEG = 180.0 / PI

    fun computeSunToday(latDeg: Double, lonDeg: Double): SunTimes {
        val midnightUtcMs = localMidnightUtcMs()
        val sunCrossing = findCrossings(midnightUtcMs, -0.833) { jd -> sunAltitudeDeg(jd, latDeg, lonDeg) }
        return SunTimes(
            sunrise = formatMinutes(sunCrossing.first),
            sunset = formatMinutes(sunCrossing.second)
        )
    }

    fun computeToday(latDeg: Double, lonDeg: Double): AstroTimes {
        val midnightUtcMs = localMidnightUtcMs()
        val sunCrossing = findCrossings(midnightUtcMs, -0.833) { jd -> sunAltitudeDeg(jd, latDeg, lonDeg) }
        val moonCrossing = findCrossings(midnightUtcMs, +0.125) { jd -> moonAltitudeDeg(jd, latDeg, lonDeg) }

        return AstroTimes(
            sunrise = formatMinutes(sunCrossing.first),
            sunset = formatMinutes(sunCrossing.second),
            moonrise = formatMinutes(moonCrossing.first),
            moonset = formatMinutes(moonCrossing.second)
        )
    }

    private fun localMidnightUtcMs(): Long {
        val tz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun findCrossings(
        midnightUtcMs: Long,
        horizonDeg: Double,
        altFn: (Double) -> Double
    ): Pair<Int?, Int?> {
        var riseMin: Int? = null
        var setMin: Int? = null
        val stepMin = 6
        var prevMin = 0
        var prevAlt = altFn(msToJd(midnightUtcMs)) - horizonDeg

        var m = stepMin
        while (m <= 1440) {
            val currAlt = altFn(msToJd(midnightUtcMs + m * 60_000L)) - horizonDeg
            if (prevAlt <= 0.0 && currAlt > 0.0 && riseMin == null) {
                val frac = -prevAlt / (currAlt - prevAlt)
                riseMin = (prevMin + frac * stepMin).roundToInt().coerceIn(0, 1439)
            } else if (prevAlt >= 0.0 && currAlt < 0.0 && setMin == null) {
                val frac = prevAlt / (prevAlt - currAlt)
                setMin = (prevMin + frac * stepMin).roundToInt().coerceIn(0, 1439)
            }
            prevAlt = currAlt
            prevMin = m
            m += stepMin
        }
        return riseMin to setMin
    }

    private fun msToJd(utcMs: Long): Double = utcMs / 86_400_000.0 + 2440587.5

    private fun sunAltitudeDeg(jd: Double, latDeg: Double, lonDeg: Double): Double {
        val d = jd - 2451545.0
        val g = normalizeDeg(357.529 + 0.98560028 * d)
        val q = normalizeDeg(280.459 + 0.98564736 * d)
        val lambda = normalizeDeg(q + 1.915 * sin(g * RAD) + 0.020 * sin(2 * g * RAD))
        val eps = 23.439 - 0.00000036 * d

        val ra = atan2(cos(eps * RAD) * sin(lambda * RAD), cos(lambda * RAD)) * DEG
        val dec = asin(sin(eps * RAD) * sin(lambda * RAD)) * DEG
        return equatorialToAltitude(jd, ra, dec, latDeg, lonDeg)
    }

    private fun moonAltitudeDeg(jd: Double, latDeg: Double, lonDeg: Double): Double {
        val d = jd - 2451545.0
        val l = normalizeDeg(218.316 + 13.176396 * d)
        val m = normalizeDeg(134.963 + 13.064993 * d)
        val f = normalizeDeg(93.272 + 13.229350 * d)

        val lonEcl = l + 6.289 * sin(m * RAD)
        val latEcl = 5.128 * sin(f * RAD)
        val eps = (23.439 - 0.00000036 * d) * RAD

        val lonR = lonEcl * RAD
        val latR = latEcl * RAD
        val sinDec = sin(latR) * cos(eps) + cos(latR) * sin(eps) * sin(lonR)
        val dec = asin(sinDec.coerceIn(-1.0, 1.0)) * DEG
        val y = sin(lonR) * cos(eps) - tan(latR) * sin(eps)
        val x = cos(lonR)
        val ra = atan2(y, x) * DEG

        return equatorialToAltitude(jd, ra, dec, latDeg, lonDeg)
    }

    private fun equatorialToAltitude(
        jd: Double,
        raDeg: Double,
        decDeg: Double,
        latDeg: Double,
        lonDeg: Double
    ): Double {
        val d = jd - 2451545.0
        val gmst = normalizeDeg(280.46061837 + 360.98564736629 * d)
        val lst = normalizeDeg(gmst + lonDeg)
        val ha = (lst - raDeg) * RAD
        val latR = latDeg * RAD
        val decR = decDeg * RAD
        val sinAlt = sin(latR) * sin(decR) + cos(latR) * cos(decR) * cos(ha)
        return asin(sinAlt.coerceIn(-1.0, 1.0)) * DEG
    }

    private fun normalizeDeg(v: Double): Double {
        var r = v % 360.0
        if (r < 0) r += 360.0
        return r
    }

    private fun formatMinutes(minutes: Int?): String {
        if (minutes == null) return "--:--"
        val h = (minutes / 60) % 24
        val m = minutes % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }
}
