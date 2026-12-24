package cz.stanislav.pocasigraf

import android.content.Context
import android.graphics.Color

data class CityOption(
    val id: String,
    val label: String,
    val lat: Double,
    val lon: Double
)

enum class GraphTheme(
    val id: String,
    val label: String,
    val accentColor: Int,
    val isMono: Boolean
) {
    GREEN("green", "Zelená", Color.parseColor("#22C55E"), false),
    ROSE("rose", "Malinová", Color.parseColor("#F43F5E"), false),
    CYAN("cyan", "Modrá", Color.parseColor("#38BDF8"), false),
    AMBER("amber", "Zlatá", Color.parseColor("#F59E0B"), false),
    MONO("mono", "Čistě bílá (monochrom)", Color.WHITE, true);

    companion object {
        fun fromId(id: String?): GraphTheme = values().firstOrNull { it.id == id } ?: MONO
    }
}

object Prefs {
    private const val PREF_NAME = "pocasi_graf_prefs"
    private const val KEY_THEME = "theme_id_v2"
    private const val KEY_CITY = "city_id"
    private const val KEY_LAST_LAT = "last_lat"
    private const val KEY_LAST_LON = "last_lon"
    private const val KEY_CACHE_JSON = "cache_json"
    private const val KEY_CACHE_TS = "cache_ts"

    val CITIES = listOf(
        CityOption("gps", "GPS (automaticky)", 49.4144, 14.6578),
        CityOption("tabor", "Tábor", 49.4144, 14.6578),
        CityOption("praha", "Praha", 50.0755, 14.4378),
        CityOption("cb", "České Budějovice", 48.9745, 14.4743),
        CityOption("brno", "Brno", 49.1951, 16.6068),
        CityOption("plzen", "Plzeň", 49.7384, 13.3736),
        CityOption("ostrava", "Ostrava", 49.8209, 18.2625)
    )

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getTheme(ctx: Context): GraphTheme =
        GraphTheme.fromId(sp(ctx).getString(KEY_THEME, GraphTheme.MONO.id))

    fun setTheme(ctx: Context, theme: GraphTheme) {
        sp(ctx).edit().putString(KEY_THEME, theme.id).apply()
    }

    fun getCityId(ctx: Context): String = sp(ctx).getString(KEY_CITY, "gps") ?: "gps"

    fun setCityId(ctx: Context, cityId: String) {
        sp(ctx).edit().putString(KEY_CITY, cityId).apply()
    }

    fun getCity(ctx: Context): CityOption {
        val id = getCityId(ctx)
        return CITIES.firstOrNull { it.id == id } ?: CITIES[0]
    }

    fun saveLastGps(ctx: Context, lat: Double, lon: Double) {
        sp(ctx).edit()
            .putLong(KEY_LAST_LAT, java.lang.Double.doubleToRawLongBits(lat))
            .putLong(KEY_LAST_LON, java.lang.Double.doubleToRawLongBits(lon))
            .apply()
    }

    fun getLastGps(ctx: Context): Pair<Double, Double>? {
        val prefs = sp(ctx)
        if (!prefs.contains(KEY_LAST_LAT) || !prefs.contains(KEY_LAST_LON)) return null
        val lat = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_LAST_LAT, 0L))
        val lon = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_LAST_LON, 0L))
        return lat to lon
    }

    fun saveCache(ctx: Context, json: String, timestampMs: Long) {
        sp(ctx).edit()
            .putString(KEY_CACHE_JSON, json)
            .putLong(KEY_CACHE_TS, timestampMs)
            .apply()
    }

    fun getCacheJson(ctx: Context): String? = sp(ctx).getString(KEY_CACHE_JSON, null)

    fun getCacheTimestamp(ctx: Context): Long = sp(ctx).getLong(KEY_CACHE_TS, 0L)
}
