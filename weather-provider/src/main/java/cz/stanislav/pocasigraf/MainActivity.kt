package cz.stanislav.pocasigraf

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import kotlinx.coroutines.*

/**
 * Minimal, clean circular Wear OS settings screen right on the watch:
 * - Pick Location (GPS auto or Czech fallback city — default Tábor)
 * - Trigger immediate weather & complication refresh
 * (Graph color is automatically synchronized with the watch face color theme via WFF tintColor.)
 */
class MainActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var statusView: TextView
    private lateinit var cityBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(42, 48, 42, 64)
        }

        val title = TextView(this).apply {
            text = "24h Graf počasí"
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 14)
        }
        box.addView(title)

        cityBtn = makeButton("").apply {
            setOnClickListener { cycleCity() }
        }
        box.addView(cityBtn)

        val refreshBtn = makeButton("↻ Aktualizovat hned").apply {
            setTextColor(Color.parseColor("#22C55E"))
            setOnClickListener { refreshNow() }
        }
        box.addView(refreshBtn)

        val themeNote = TextView(this).apply {
            text = "Barva grafu se mění automaticky podle motivu ciferníku."
            textSize = 10.5f
            setTextColor(Color.parseColor("#71717A"))
            gravity = Gravity.CENTER
            setPadding(4, 10, 4, 0)
        }
        box.addView(themeNote)

        statusView = TextView(this).apply {
            text = ""
            textSize = 11.5f
            setTextColor(Color.parseColor("#9CA3AF"))
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 0)
        }
        box.addView(statusView)

        scroll.addView(box)
        setContentView(scroll)

        updateLabels()
        ensureLocationPermissionIfGps()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun makeButton(label: String): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 12.5f
        setTextColor(Color.WHITE)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = 10
        }
        layoutParams = lp
    }

    private fun updateLabels() {
        val city = Prefs.getCity(this)
        cityBtn.text = "Poloha: ${city.label}"
    }

    private fun cycleCity() {
        val all = Prefs.CITIES
        val currIdx = all.indexOfFirst { it.id == Prefs.getCityId(this) }.coerceAtLeast(0)
        val next = all[(currIdx + 1) % all.size]
        Prefs.setCityId(this, next.id)
        updateLabels()
        if (next.id == "gps") ensureLocationPermissionIfGps()
        refreshNow()
    }

    private fun ensureLocationPermissionIfGps() {
        if (Prefs.getCityId(this) != "gps") return
        val ok = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!ok) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION),
                101
            )
        }
    }

    private fun refreshNow() {
        statusView.text = "Načítám předpověď..."
        scope.launch {
            val snap = WeatherRepository.getWeather(this@MainActivity, forceRefresh = true)
            requestAllComplicationsUpdate()
            statusView.text = if (snap.isFallback) {
                "Bez připojení k internetu"
            } else {
                "Aktualizováno: ${snap.currentTemp}° (pocit. ${snap.feelsLikeTemp}°)"
            }
        }
    }

    private fun requestAllComplicationsUpdate() {
        val services = listOf(
            WeatherGraphComplicationService::class.java,
            RimWeatherComplicationService::class.java,
            AstroComplicationService::class.java
        )
        for (cls in services) {
            ComplicationDataSourceUpdateRequester
                .create(this, ComponentName(this, cls))
                .requestUpdateAll()
        }
    }
}
