package cz.stanislav.pocasigraf

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class HourlyPoint(
    val hourLabel: String,
    val hourOfDay: Int,
    val tempC: Double,
    val rainMm: Double,
    val snowCm: Double,
    val precipProb: Int
)

data class WeatherSnapshot(
    val currentTemp: Int,
    val feelsLikeTemp: Int,
    val currentCode: Int,
    val tomorrowMaxTemp: Int,
    val tomorrowCode: Int,
    val totalRainMm: Double,
    val totalSnowCm: Double,
    val maxPrecipProb: Int,
    val points: List<HourlyPoint>,
    val midnightFraction: Float?,
    val fetchedAtMs: Long,
    val isFallback: Boolean = false
)

object WeatherRepository {

    private const val CACHE_MAX_AGE_MS = 35L * 60L * 1000L

    fun resolveCoordinates(ctx: Context): Pair<Double, Double> {
        val city = Prefs.getCity(ctx)
        if (city.id != "gps") {
            return city.lat to city.lon
        }

        val hasFine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            try {
                val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                var bestLat: Double? = null
                var bestLon: Double? = null
                var bestTime = 0L
                for (p in providers) {
                    val loc = runCatching { lm?.getLastKnownLocation(p) }.getOrNull() ?: continue
                    if (loc.time > bestTime) {
                        bestTime = loc.time
                        bestLat = loc.latitude
                        bestLon = loc.longitude
                    }
                }
                if (bestLat != null && bestLon != null) {
                    Prefs.saveLastGps(ctx, bestLat, bestLon)
                    return bestLat to bestLon
                }
            } catch (_: Throwable) {
                // Fall back to cached GPS or Tábor
            }
        }
        return Prefs.getLastGps(ctx) ?: (city.lat to city.lon)
    }

    suspend fun getWeather(ctx: Context, forceRefresh: Boolean = false): WeatherSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cachedJson = Prefs.getCacheJson(ctx)
        val cacheAge = now - Prefs.getCacheTimestamp(ctx)

        if (!forceRefresh && cachedJson != null && cacheAge in 0..CACHE_MAX_AGE_MS) {
            parseOpenMeteo(cachedJson, Prefs.getCacheTimestamp(ctx))?.let { return@withContext it }
        }

        val (lat, lon) = resolveCoordinates(ctx)
        val fetched = fetchOpenMeteoJson(lat, lon)
        if (fetched != null) {
            Prefs.saveCache(ctx, fetched, now)
            parseOpenMeteo(fetched, now)?.let { return@withContext it }
        }

        if (cachedJson != null) {
            parseOpenMeteo(cachedJson, Prefs.getCacheTimestamp(ctx))?.let { return@withContext it }
        }

        buildFallbackSnapshot()
    }

    private fun fetchOpenMeteoJson(lat: Double, lon: Double): String? {
        var conn: HttpURLConnection? = null
        return try {
            val urlStr = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&current=temperature_2m,apparent_temperature,weather_code" +
                    "&hourly=temperature_2m,rain,snowfall,precipitation_probability" +
                    "&daily=weather_code,temperature_2m_max&timezone=auto&forecast_days=3",
                lat, lon
            )
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Cifernik24-WatchFace/2.3")
            }
            if (conn.responseCode == 200) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseOpenMeteo(jsonStr: String, fetchedAtMs: Long): WeatherSnapshot? {
        return try {
            val root = JSONObject(jsonStr)
            val current = root.getJSONObject("current")
            val curTemp = current.optDouble("temperature_2m", 0.0).roundToInt()
            val feelsTemp = current.optDouble("apparent_temperature", curTemp.toDouble()).roundToInt()
            val curCode = current.optInt("weather_code", 0)

            val daily = root.getJSONObject("daily")
            val dailyMax = daily.getJSONArray("temperature_2m_max")
            val dailyCode = daily.getJSONArray("weather_code")
            val tmrwMax = if (dailyMax.length() > 1) dailyMax.optDouble(1, curTemp.toDouble()).roundToInt() else curTemp
            val tmrwCode = if (dailyCode.length() > 1) dailyCode.optInt(1, curCode) else curCode

            val hourly = root.getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val temps = hourly.getJSONArray("temperature_2m")
            val rains = hourly.getJSONArray("rain")
            val snows = hourly.getJSONArray("snowfall")
            val probs = hourly.optJSONArray("precipitation_probability")

            // Find index matching current local hour
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US)
            val currentPrefix = fmt.format(Date())
            var startIdx = 0
            for (i in 0 until times.length()) {
                if (times.getString(i).startsWith(currentPrefix)) {
                    startIdx = i
                    break
                }
            }

            // Build 13 points spaced every 2 hours across the next 24h (summing rain/snow over each 2h bin!)
            val points = mutableListOf<HourlyPoint>()
            var totalRain = 0.0
            var totalSnow = 0.0
            var maxProb = 0
            var midnightIdx: Float? = null

            for (step in 0..12) {
                val idx = (startIdx + step * 2).coerceAtMost(times.length() - 1)
                val timeStr = times.getString(idx)
                val hourInt = timeStr.substringAfter('T', "00:00").take(2).toIntOrNull() ?: 0
                val tVal = temps.optDouble(idx, curTemp.toDouble())

                // Sum rain & snow over the 2-hour window [idx, idx+1] (except final point)
                var binRain = rains.optDouble(idx, 0.0)
                var binSnow = snows.optDouble(idx, 0.0)
                var binProb = probs?.optInt(idx, 0) ?: 0
                if (step < 12 && idx + 1 < times.length()) {
                    binRain += rains.optDouble(idx + 1, 0.0)
                    binSnow += snows.optDouble(idx + 1, 0.0)
                    binProb = maxOf(binProb, probs?.optInt(idx + 1, 0) ?: 0)
                }

                if (step < 12) {
                    totalRain += binRain
                    totalSnow += binSnow
                    maxProb = maxOf(maxProb, binProb)
                }

                // Detect midnight crossing between previous point and this point
                if (step > 0 && midnightIdx == null) {
                    val prevHour = points.last().hourOfDay
                    if (hourInt < prevHour) {
                        val hoursToMid = 24 - prevHour
                        midnightIdx = (step - 1 + hoursToMid / 2f) / 12f
                    } else if (hourInt == 0) {
                        midnightIdx = step / 12f
                    }
                }

                points.add(
                    HourlyPoint(
                        hourLabel = String.format(Locale.US, "%02dh", hourInt),
                        hourOfDay = hourInt,
                        tempC = tVal,
                        rainMm = binRain,
                        snowCm = binSnow,
                        precipProb = binProb
                    )
                )
            }

            WeatherSnapshot(
                currentTemp = curTemp,
                feelsLikeTemp = feelsTemp,
                currentCode = curCode,
                tomorrowMaxTemp = tmrwMax,
                tomorrowCode = tmrwCode,
                totalRainMm = totalRain,
                totalSnowCm = totalSnow,
                maxPrecipProb = maxProb,
                points = points,
                midnightFraction = midnightIdx,
                fetchedAtMs = fetchedAtMs
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun wmoSymbol(code: Int, mono: Boolean): String = when (code) {
        0 -> "☼"
        1, 2 -> "⛅"
        3 -> "☁"
        45, 48 -> "☁"
        51, 53, 55, 56, 57, 61, 63, 65, 80, 81, 82 -> if (mono) "☂" else "🌧"
        66, 67 -> if (mono) "✻" else "🌨"
        71, 73, 75, 77, 85, 86 -> if (mono) "✻" else "❄"
        95, 96, 99 -> "⚡"
        else -> "☁"
    }

    private fun buildFallbackSnapshot(): WeatherSnapshot {
        val startHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val sampleTemps = listOf(4.0, 3.0, 2.0, 1.0, 0.0, 0.0, 1.0, 2.0, 4.0, 6.0, 7.0, 6.0, 5.0)
        val pts = sampleTemps.mapIndexed { i, t ->
            val h = (startHour + i * 2) % 24
            HourlyPoint(String.format(Locale.US, "%02dh", h), h, t, 0.0, 0.0, 0)
        }
        return WeatherSnapshot(
            currentTemp = 4,
            feelsLikeTemp = 2,
            currentCode = 2,
            tomorrowMaxTemp = 7,
            tomorrowCode = 2,
            totalRainMm = 0.0,
            totalSnowCm = 0.0,
            maxPrecipProb = 0,
            points = pts,
            midnightFraction = 0.35f,
            fetchedAtMs = 0L,
            isFallback = true
        )
    }
}
