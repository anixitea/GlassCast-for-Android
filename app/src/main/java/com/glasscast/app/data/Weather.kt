package com.glasscast.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

/** The weather, as the background shows it (ui/scenery). */
enum class Sky(
    /** Whether the app goes dark under it: rain, storms and nights are dark, and the rest are light. */
    val dark: Boolean,
    /** The color the app takes from it (Settings > Appearance > Background > Weather Coloring). */
    val tint: Int
) {
    CLEAR(false, 0xFF2F86DC.toInt()),
    SUNRISE(false, 0xFFCB5F8E.toInt()),
    SUNSET(false, 0xFFE36F45.toInt()),
    CLOUDY(false, 0xFF5F80A8.toInt()),
    RAIN(true, 0xFF4E93D9.toInt()),
    STORM(true, 0xFF8A7BFF.toInt()),
    SNOW(false, 0xFF4F9BD6.toInt()),
    NIGHT(true, 0xFF8C86F2.toInt()),

    /** Snow after dark: the night's sky with snow coming down in it. Only the live weather shows it. */
    SNOWY_NIGHT(true, 0xFF8C86F2.toInt())
}

/**
 * Where the weather is looked up: a town that was typed, or about where the
 * phone is, or, on a TV, about where its internet address is. Never closer
 * than a tenth of a degree, some ten kilometers, and that's all that's ever
 * kept or sent.
 */
data class WeatherPlace(
    val name: String,
    /** What tells two towns of a name apart. */
    val region: String,
    val latitude: Double,
    val longitude: Double,
    /** Found by the phone, and looked for again when the weather is. */
    val here: Boolean,
    /** Found by the internet address, and looked for again once a day ([WeatherStore.around]). */
    val byAddress: Boolean = false
)

/** What the sky was last said to be doing. */
private class Report(
    /** The World Meteorological Organization's number for it. */
    val code: Int,
    /** Today's, in milliseconds since 1970. Equal where the sun doesn't rise or set. */
    val sunrise: Long,
    val sunset: Long,
    val day: Boolean,
    val at: Long
)

/**
 * The weather for the background that follows it (2.7), from Open-Meteo: free,
 * no key and no account, and all it's told is a place, to a tenth of a degree.
 * Nothing is asked at all until that background is picked.
 *
 * Asked when the app opens, and at most once an hour. In between, evening
 * comes by the clock: the sun's times come with the weather. Offline, the last
 * sky it gave stays.
 */
class WeatherStore(private val context: Context, private val settings: Settings) {

    private val prefs = context.getSharedPreferences("glasscast_weather", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _place = MutableStateFlow(readPlace())
    val place: StateFlow<WeatherPlace?> = _place.asStateFlow()

    private var report: Report? = readReport()

    private val _sky = MutableStateFlow(report?.let { skyOf(it, System.currentTimeMillis()) })

    /** The sky now, where [place] is. Null until it's been asked once. */
    val sky: StateFlow<Sky?> = _sky.asStateFlow()

    private val _trouble = MutableStateFlow(false)

    /** The last time it was asked, it couldn't be reached. */
    val trouble: StateFlow<Boolean> = _trouble.asStateFlow()

    @Volatile
    private var asking = false

    /** When it was last asked, by a clock that's never set. */
    private var asked = 0L

    /** Whether the background needs it: it's the one on, and it isn't held to one sky. */
    private val wanted: Boolean
        get() = settings.background.value == Background.WEATHER && settings.weatherSky.value == null

    /** The app is open, or a while has gone by with it open: evening may have come, and the hour may be up. */
    fun look() {
        report?.let { _sky.value = skyOf(it, System.currentTimeMillis()) }
        if (!wanted || asking || _place.value == null) return
        val old = System.currentTimeMillis() - (report?.at ?: 0L)
        if (old in 0 until HOUR) return
        // One that failed isn't tried again on every look.
        if (asked != 0L && SystemClock.elapsedRealtime() - asked < 5 * 60_000L) return
        ask()
    }

    private fun ask() {
        asking = true
        asked = SystemClock.elapsedRealtime()
        scope.launch {
            runCatching {
                // Moved since: the phone's own place is found again, if it still may be.
                val from = _place.value ?: return@runCatching
                val now = when {
                    from.byAddress -> if (System.currentTimeMillis() - prefs.getLong(KEY_AROUND, 0L) < 24 * HOUR) from else around()?.also(::keep) ?: from
                    from.here -> locate()?.also(::keep) ?: from
                    else -> from
                }
                fetch(now)
            }.also { _trouble.value = it.isFailure }
            asking = false
        }
    }

    /**
     * The weather's been picked on a TV, which can't tell where it is and has
     * no keyboard worth typing on: it starts with wherever its internet
     * address is. A town can be typed instead (Settings > Background > Location).
     */
    fun start() {
        if (_place.value != null) return look()
        if (asking) return
        asking = true
        scope.launch {
            val found = runCatching { around() }.getOrNull()
            asking = false
            if (found == null) _trouble.value = true else use(found)
        }
    }

    /** About where this internet address is, by ipwho.is. Asked only from a TV, and only for the live weather. */
    suspend fun around(): WeatherPlace? = withContext(Dispatchers.IO) {
        val o = JSONObject(get("https://ipwho.is/?fields=success,latitude,longitude,city,region,country"))
        if (!o.optBoolean("success")) return@withContext null
        prefs.edit().putLong(KEY_AROUND, System.currentTimeMillis()).apply()
        val town = o.optString("city")
        WeatherPlace(
            name = town,
            region = listOf(o.optString("region"), o.optString("country")).filter { it.isNotBlank() && it != town }.distinct().joinToString(", "),
            latitude = tenth(o.getDouble("latitude")),
            longitude = tenth(o.getDouble("longitude")),
            here = false,
            byAddress = true
        )
    }

    /** Uses [place] from now on, and asks about it right away. */
    fun use(place: WeatherPlace) {
        keep(place)
        ask()
    }

    private fun keep(place: WeatherPlace) {
        _place.value = place
        prefs.edit().putString(
            KEY_PLACE,
            JSONObject()
                .put("name", place.name).put("region", place.region)
                .put("lat", place.latitude).put("lon", place.longitude)
                .put("here", place.here).put("net", place.byAddress).toString()
        ).apply()
    }

    private fun fetch(place: WeatherPlace) {
        val o = JSONObject(
            get(
                "https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}" +
                    "&current=weather_code,is_day&daily=sunrise,sunset&timeformat=unixtime&timezone=auto&forecast_days=1"
            )
        )
        val current = o.getJSONObject("current")
        val daily = o.optJSONObject("daily")
        val r = Report(
            code = current.getInt("weather_code"),
            sunrise = (daily?.optJSONArray("sunrise")?.optLong(0) ?: 0L) * 1000L,
            sunset = (daily?.optJSONArray("sunset")?.optLong(0) ?: 0L) * 1000L,
            day = current.optInt("is_day", 1) == 1,
            at = System.currentTimeMillis()
        )
        report = r
        prefs.edit().putString(
            KEY_REPORT,
            JSONObject().put("code", r.code).put("sunrise", r.sunrise).put("sunset", r.sunset).put("day", r.day).put("at", r.at).toString()
        ).apply()
        _sky.value = skyOf(r, r.at)
    }

    /** Towns called something like [name], the likeliest first. Throws when nothing can be asked. */
    suspend fun find(name: String): List<WeatherPlace> = withContext(Dispatchers.IO) {
        val typed = name.trim()
        if (typed.length < 2) return@withContext emptyList()
        coroutineScope {
            // The phone's own maps know a place by any of its names, a district as well as a town. Not every phone has them.
            val own = async { runCatching { onTheMap(typed) }.getOrDefault(emptyList()) }
            val listed = spellings(typed).map { async { runCatching { listed(it) } } }.awaitAll()
            if (own.await().isEmpty() && listed.all { it.isFailure }) throw listed.first().exceptionOrNull()!!
            // The biggest first: every other town in the world is called Springfield.
            (own.await() + listed.flatMap { it.getOrDefault(emptyList()) }.sortedByDescending { it.second }.map { it.first })
                .distinctBy { Pair(it.latitude, it.longitude) }
                .take(6)
        }
    }

    /**
     * Korea's towns are listed under their full names: Seoul is 서울특별시
     * there, 서울 by itself finds nothing at all, and 부산 finds two villages.
     */
    private fun spellings(name: String): List<String> {
        if (name.none { it in '가'..'힣' }) return listOf(name)
        val bare = name.removeSuffix("시")
        return (listOf(name) + listOf("특별시", "광역시", "특별자치시", "시").map { bare + it }).distinct()
    }

    /** Open-Meteo's own list of towns, each with how many live there. */
    private fun listed(name: String): List<Pair<WeatherPlace, Long>> {
        val o = JSONObject(
            get(
                "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(name, "UTF-8")}" +
                    "&count=8&language=${Locale.getDefault().language}&format=json"
            )
        )
        val found = o.optJSONArray("results") ?: return emptyList()
        return (0 until found.length()).map { found.getJSONObject(it) }
            // Passes and peaks are listed too.
            .filter { it.optString("feature_code").startsWith("PPL") }
            .map { r ->
                val town = r.optString("name")
                WeatherPlace(
                    name = town,
                    region = listOf(r.optString("admin1"), r.optString("country")).filter { it.isNotBlank() && it != town }.distinct().joinToString(", "),
                    latitude = tenth(r.getDouble("latitude")),
                    longitude = tenth(r.getDouble("longitude")),
                    here = false
                ) to r.optLong("population")
            }
    }

    @Suppress("DEPRECATION")
    private fun onTheMap(name: String): List<WeatherPlace> {
        if (!Geocoder.isPresent()) return emptyList()
        return Geocoder(context, Locale.getDefault()).getFromLocationName(name, 3).orEmpty().mapNotNull { a ->
            val town = a.locality ?: a.subLocality ?: a.subAdminArea ?: a.adminArea ?: return@mapNotNull null
            WeatherPlace(
                name = town,
                region = listOfNotNull(a.adminArea, a.countryName).filter { it != town }.distinct().joinToString(", "),
                latitude = tenth(a.latitude),
                longitude = tenth(a.longitude),
                here = false
            )
        }
    }

    val mayLocate: Boolean
        get() = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** About where the phone is, or null when it won't say (no permission, or location is off). */
    @SuppressLint("MissingPermission")
    suspend fun locate(): WeatherPlace? {
        if (!mayLocate) return null
        val from = context.getSystemService(LocationManager::class.java) ?: return null
        val ways = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }.filter { way -> runCatching { from.isProviderEnabled(way) }.getOrDefault(false) }
        // Where it was within the last few hours does: the weather is no more exact than that.
        val known = ways.mapNotNull { way -> runCatching { from.getLastKnownLocation(way) }.getOrNull() }.maxByOrNull { it.time }
        val recent = known?.takeIf { System.currentTimeMillis() - it.time < 3 * HOUR }
        val at = recent ?: ways.firstNotNullOfOrNull { way ->
            if (way == LocationManager.PASSIVE_PROVIDER) null else withTimeoutOrNull(12_000) { ask(from, way) }
        } ?: known ?: return null
        val lat = tenth(at.latitude)
        val lon = tenth(at.longitude)
        val name = withContext(Dispatchers.IO) { nameOf(lat, lon) }
        return WeatherPlace(name, "", lat, lon, here = true)
    }

    @SuppressLint("MissingPermission")
    private suspend fun ask(from: LocationManager, way: String): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { waiting ->
            val stop = CancellationSignal()
            waiting.invokeOnCancellation { stop.cancel() }
            runCatching {
                from.getCurrentLocation(way, stop, context.mainExecutor) { if (waiting.isActive) waiting.resume(it) }
            }.onFailure { if (waiting.isActive) waiting.resume(null) }
        }
    }

    /** What the place is called, from the phone's own maps. Empty where there's none to ask. */
    @Suppress("DEPRECATION")
    private fun nameOf(lat: Double, lon: Double): String = runCatching {
        if (!Geocoder.isPresent()) return@runCatching ""
        Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { it.locality ?: it.adminArea ?: it.countryName }.orEmpty()
    }.getOrDefault("")

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("User-Agent", "GlassCast")
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun readPlace(): WeatherPlace? = runCatching {
        prefs.getString(KEY_PLACE, null)?.let(::JSONObject)?.let {
            WeatherPlace(it.getString("name"), it.optString("region"), it.getDouble("lat"), it.getDouble("lon"), it.optBoolean("here"), it.optBoolean("net"))
        }
    }.getOrNull()

    private fun readReport(): Report? = runCatching {
        prefs.getString(KEY_REPORT, null)?.let(::JSONObject)?.let {
            Report(it.getInt("code"), it.getLong("sunrise"), it.getLong("sunset"), it.optBoolean("day", true), it.getLong("at"))
        }
    }.getOrNull()

    private companion object {
        const val KEY_PLACE = "place"
        const val KEY_REPORT = "report"
        const val KEY_AROUND = "around_at"
        const val HOUR = 3_600_000L
        const val MINUTE = 60_000L

        fun tenth(v: Double): Double = Math.round(v * 10) / 10.0

        /**
         * The picture for [r] at [now]. By the clock, so a report from this
         * morning has its evening, and one from yesterday today's: the sun's
         * times move by a minute or two in a day.
         */
        fun skyOf(r: Report, now: Long): Sky {
            val length = r.sunset - r.sunrise
            val since = Math.floorMod(now - r.sunrise, 24 * HOUR)
            val known = r.sunrise > 0 && length in 1 until 24 * HOUR
            val up = if (known) since < length else r.day
            // The hour the sky is in color, at either end of the day.
            val rising = known && (since < 55 * MINUTE || since > 24 * HOUR - 30 * MINUTE)
            val setting = known && since in (length - 50 * MINUTE)..(length + 20 * MINUTE)
            return when (r.code) {
                in 95..99 -> Sky.STORM
                in 51..67, in 80..82 -> Sky.RAIN
                in 71..77, 85, 86 -> if (up) Sky.SNOW else Sky.SNOWY_NIGHT
                3, 45, 48 -> if (up) Sky.CLOUDY else Sky.NIGHT
                else -> if (rising) Sky.SUNRISE else if (setting) Sky.SUNSET else if (up) Sky.CLEAR else Sky.NIGHT
            }
        }
    }
}
