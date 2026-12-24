package cz.stanislav.pocasigraf

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.*
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService

private fun settingsTapAction(service: SuspendingComplicationDataSourceService): PendingIntent {
    val intent = Intent(service, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
        service,
        service.javaClass.simpleName.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/**
 * 1. Renders the borderless 24h temperature + rain/snow forecast graph into Slot 7.
 * Supports SMALL_IMAGE (required for Samsung Galaxy Wearable slot picker!) and PHOTO_IMAGE.
 */
class WeatherGraphComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val sample = WeatherSnapshot(
            currentTemp = 2,
            feelsLikeTemp = -1,
            currentCode = 66,
            tomorrowMaxTemp = 1,
            tomorrowCode = 73,
            totalRainMm = 1.8,
            totalSnowCm = 4.5,
            maxPrecipProb = 85,
            points = listOf(
                HourlyPoint("15h", 15, 2.0, 0.6, 0.0, 55),
                HourlyPoint("17h", 17, 1.0, 1.2, 0.2, 75),
                HourlyPoint("19h", 19, 0.0, 0.0, 0.9, 85),
                HourlyPoint("21h", 21, -1.0, 0.0, 1.4, 90),
                HourlyPoint("23h", 23, -2.0, 0.0, 1.1, 80),
                HourlyPoint("01h", 1, -3.0, 0.0, 0.6, 60),
                HourlyPoint("03h", 3, -4.0, 0.0, 0.3, 35),
                HourlyPoint("05h", 5, -4.0, 0.0, 0.0, 15),
                HourlyPoint("07h", 7, -3.0, 0.0, 0.0, 10),
                HourlyPoint("09h", 9, -1.0, 0.0, 0.0, 10),
                HourlyPoint("11h", 11, 1.0, 0.0, 0.0, 15),
                HourlyPoint("13h", 13, 3.0, 0.0, 0.0, 20),
                HourlyPoint("15h", 15, 2.0, 0.0, 0.0, 15)
            ),
            midnightFraction = 0.375f,
            fetchedAtMs = 0L
        )
        return buildData(type, sample, GraphTheme.MONO, null)
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val snapshot = WeatherRepository.getWeather(this)
        // Always render pure white+alpha so watchface.xml WFF tintColor recolors cleanly to any theme
        return buildData(request.complicationType, snapshot, GraphTheme.MONO, settingsTapAction(this))
    }

    private fun buildData(
        type: ComplicationType,
        snapshot: WeatherSnapshot,
        theme: GraphTheme,
        tapAction: PendingIntent?
    ): ComplicationData? {
        val bmp = WeatherGraphRenderer.render(snapshot, theme)
        val icon = Icon.createWithBitmap(bmp)
        val desc = PlainComplicationText.Builder("24h graf počasí").build()
        return when (type) {
            ComplicationType.SMALL_IMAGE -> {
                SmallImageComplicationData.Builder(
                    smallImage = SmallImage.Builder(icon, SmallImageType.PHOTO).build(),
                    contentDescription = desc
                ).setTapAction(tapAction).build()
            }
            ComplicationType.PHOTO_IMAGE -> {
                PhotoImageComplicationData.Builder(
                    photoImage = icon,
                    contentDescription = desc
                ).setTapAction(tapAction).build()
            }
            else -> null
        }
    }
}

/**
 * 2. Bottom-left curved rim weather: Today · Feels-like · Tomorrow (crisp, large, compact).
 */
class RimWeatherComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val txt = "🌨2°  🌡-1°  →❄1°"
        return buildText(type, txt, null)
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val s = WeatherRepository.getWeather(this)
        val todayIc = WeatherRepository.wmoSymbol(s.currentCode, false)
        val tmrwIc = WeatherRepository.wmoSymbol(s.tomorrowCode, false)
        val text = if (request.complicationType == ComplicationType.SHORT_TEXT) {
            "$todayIc${s.currentTemp}°"
        } else {
            "$todayIc${s.currentTemp}°  🌡${s.feelsLikeTemp}°  →$tmrwIc${s.tomorrowMaxTemp}°"
        }
        return buildText(request.complicationType, text, settingsTapAction(this))
    }

    private fun buildText(type: ComplicationType, text: String, tapAction: PendingIntent?): ComplicationData? {
        val desc = PlainComplicationText.Builder("Počasí dnes, pocitová, zítra").build()
        return when (type) {
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                PlainComplicationText.Builder(text).build(), desc
            ).setTapAction(tapAction).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                PlainComplicationText.Builder(text).build(), desc
            ).setTapAction(tapAction).build()
            else -> null
        }
    }
}

/**
 * 3. Bottom-right curved rim astronomy: Sunrise & Sunset only (large & crisp!).
 */
class AstroComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val txt = "☼↑07:55  ↓16:04"
        return buildText(type, txt, null)
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val (lat, lon) = WeatherRepository.resolveCoordinates(this)
        val sun = AstronomyCalculator.computeSunToday(lat, lon)
        val text = "☼↑${sun.sunrise}  ↓${sun.sunset}"
        return buildText(request.complicationType, text, settingsTapAction(this))
    }

    private fun buildText(type: ComplicationType, text: String, tapAction: PendingIntent?): ComplicationData? {
        val desc = PlainComplicationText.Builder("Východ a západ Slunce").build()
        return when (type) {
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                PlainComplicationText.Builder(text).build(), desc
            ).setTapAction(tapAction).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                PlainComplicationText.Builder(text).build(), desc
            ).setTapAction(tapAction).build()
            else -> null
        }
    }
}
