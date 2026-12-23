package com.glasscast.app.data

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/** One day's listening: time spent, time saved, and time by show. */
data class DayStats(
    val listenedMs: Long = 0L,
    /** Episode time heard beyond the clock time it took: speed and Skip silence. */
    val savedMs: Long = 0L,
    val byShow: Map<String, Long> = emptyMap()
)

/** The week History's card shows: Monday (or the locale's first day) on. */
data class WeekStats(
    /** Seven days, from the week's first; days to come are zero. */
    val days: List<Long>,
    /** Which of [days] is today. */
    val today: Int,
    val totalMs: Long,
    val savedMs: Long,
    /** The show listened to most this week, by feed URL; blank when none. */
    val topShow: String,
    /** Days of the week so far, today included, for the daily average. */
    val daysSoFar: Int,
    /** Each day's narrow name in the phone's language (M, T, W…). */
    val labels: List<String>
)

/** What History's listening card shows at once (2.3): a week, a month or a year. */
enum class StatsSpan { WEEK, MONTH, YEAR }

/**
 * One week, month or year of listening, as History's card draws it (2.3).
 * A bar a day for a week or a month, a bar a month for a year; bars still to
 * come are empty.
 */
data class StatsPeriod(
    val span: StatsSpan,
    /** How many periods back: 0 for this one, −1 for the one before. */
    val shift: Int,
    val bars: List<DayStats>,
    /** Under each bar: a day's narrow name, every seventh date, a month's initial. */
    val axis: List<String>,
    /** Each bar in full, for when it's tapped: "Mon, Nov 17", "November 2026". */
    val names: List<String>,
    /** The whole period: "Nov 17 – Nov 23", "November 2026", "2026". */
    val title: String,
    /** Bars that have happened, the current one included. */
    val elapsed: Int,
    /** Days so far in the period, for the daily average. */
    val daysSoFar: Int,
    /** Whether anything was counted before this period, so there's an earlier one to page to. */
    val hasEarlier: Boolean,
    /** Which day each bar is, "2026-12-23", or which month, "2026-12" ([ListenStats.dayOf]). */
    val keys: List<String> = emptyList()
) {
    val totalMs: Long get() = bars.sumOf { it.listenedMs }
    val savedMs: Long get() = bars.sumOf { it.savedMs }
    val dailyAverageMs: Long get() = totalMs / daysSoFar.coerceAtLeast(1)

    /** The shows listened to most, by feed URL, in [among] (all the bars by default). */
    fun topShows(n: Int, among: List<DayStats> = bars): List<Pair<String, Long>> {
        val shows = HashMap<String, Long>()
        among.forEach { d -> d.byShow.forEach { (url, ms) -> shows[url] = (shows[url] ?: 0L) + ms } }
        return shows.entries.sortedByDescending { it.value }.take(n).map { it.key to it.value }
    }
}

/**
 * Listening time, by day (2.1, for History's card). Counted from the moment
 * this version is installed: nothing before it was ever measured.
 *
 * The playback service samples every few seconds while playing ([sample]).
 * Each sample adds the clock time since the last one, and the episode time
 * that passed beyond it (speed and Skip silence) as time saved. A jump in the
 * episode's position larger than any speed explains is a seek and counts as
 * nothing; a pause ([pause]) drops the last sample, so the gap isn't counted.
 *
 * In one small JSON file, a day per entry, the last [KEEP_DAYS] kept.
 *
 * 2.3: signed in, every phone and TV on the account adds up to one week.
 * Each device counts only its own listening, under an id of its own, and
 * sends its last [SYNC_DAYS] days to the account's library file; the other
 * devices' days are kept here as they last sent them, in a second file, and
 * [days] is the sum. Nothing is counted twice, and a device that stops
 * syncing drops out [FORGET_DAYS] after its last listen.
 */
class ListenStats(context: Context) {

    private val file = File(context.filesDir, "stats.json")
    private val devicesFile = File(context.filesDir, "stats-devices.json")
    private val prefs = context.getSharedPreferences("stats", Context.MODE_PRIVATE)
    /** Not in Android's backup, unlike [prefs]: tells this phone from one restored from it. */
    private val idMark = File(context.noBackupFilesDir, "stats-device")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writing = Mutex()
    private val loaded = CompletableDeferred<Unit>()

    /** Another device's days, as it last sent them, and when it sent them by its own clock. */
    private data class Device(val updated: Long, val days: Map<String, DayStats>)

    /** This device's own listening. */
    private val _days = MutableStateFlow<Map<String, DayStats>>(emptyMap())
    private val others = MutableStateFlow<Map<String, Device>>(emptyMap())
    @Volatile private var deviceId = ""

    private val _all = MutableStateFlow<Map<String, DayStats>>(emptyMap())
    /** Every device's listening on the account, by day; this one's alone when signed out. */
    val days: StateFlow<Map<String, DayStats>> = _all.asStateFlow()

    private var lastGuid: String? = null
    private var lastClock = 0L
    private var lastPosition = 0L
    private var lastWrite = 0L

    init {
        scope.launch {
            var read = runCatching { daysFromJson(JSONObject(file.readText())) }.getOrDefault(emptyMap())
            var devices = runCatching { readDevices() }.getOrDefault(emptyMap())
            val saved = prefs.getString(KEY_DEVICE, null)
            val mark = runCatching { idMark.readText().trim() }.getOrNull()
            deviceId = if (saved != null && saved == mark) saved else {
                // An id in the settings but not the mark: Android restored this
                // phone from another one's backup, and the days in the file are
                // that phone's. They're kept as its, and this one starts at zero.
                if (saved != null && read.isNotEmpty()) {
                    if (saved !in devices) devices = devices + (saved to Device(0L, recent(read)))
                    read = emptyMap()
                    runCatching { write(read); writeDevices(devices) }
                }
                UUID.randomUUID().toString().also { id ->
                    prefs.edit().putString(KEY_DEVICE, id).apply()
                    runCatching { idMark.writeText(id) }
                }
            }
            // Anything counted before the file was read is added to it.
            val counted = _days.value
            _days.value = read + counted.mapValues { (day, s) -> read[day]?.plus(s) ?: s }
            others.value = devices
            _all.value = combine(_days.value, devices)
            loaded.complete(Unit)
        }
    }

    /**
     * For the account's library file: this device's last [SYNC_DAYS] days under
     * its id, and the other devices' as they last sent them, so a device that
     * hasn't heard from them yet, or one on 2.2 that sends none back, loses nothing.
     */
    suspend fun syncedJson(): JSONObject {
        loaded.await()
        val devices = JSONObject()
        others.value.filterValues { it.isCurrent() }.forEach { (id, d) ->
            devices.put(id, JSONObject().apply { put("updated", d.updated); put("days", daysToJson(d.days)) })
        }
        devices.put(deviceId, JSONObject().apply {
            put("updated", System.currentTimeMillis())
            put("days", daysToJson(recent(_days.value)))
        })
        return JSONObject().put("devices", devices)
    }

    /**
     * The other devices' days, from the account's library file: each one's
     * latest, by the time it sent them. A device missing from the file is
     * kept as it was, since a 2.2 phone writes the file without any.
     */
    suspend fun mergeSynced(o: JSONObject?) {
        val devices = o?.optJSONObject("devices") ?: return
        loaded.await()
        val next = HashMap(others.value)
        var changed = false
        devices.keys().forEach { id ->
            if (id == deviceId) return@forEach
            val d = devices.optJSONObject(id) ?: return@forEach
            val updated = d.optLong("updated")
            if (updated > (next[id]?.updated ?: -1L)) {
                next[id] = Device(updated, daysFromJson(d.optJSONObject("days") ?: JSONObject()))
                changed = true
            }
        }
        val kept = next.filterValues { it.isCurrent() }
        if (!changed && kept.size == others.value.size) return
        others.value = kept
        _all.value = combine(_days.value, kept)
        scope.launch { writing.withLock { runCatching { writeDevices(kept) } } }
    }

    /** Playing [guid] (of [feedUrl]) at [positionMs]. Called on the main thread. */
    fun sample(guid: String, feedUrl: String, positionMs: Long) {
        val now = SystemClock.elapsedRealtime()
        if (guid == lastGuid && lastClock > 0L) {
            val clock = now - lastClock
            val heard = positionMs - lastPosition
            // A sample late by more than a minute, or a position that moved
            // backwards or further than 4× would allow, isn't listening.
            if (clock in 1..60_000 && heard in 0..clock * 4) {
                add(feedUrl, clock, (heard - clock).coerceAtLeast(0L))
            }
        }
        lastGuid = guid
        lastClock = now
        lastPosition = positionMs
    }

    /** Playback stopped: the next sample starts a new stretch. */
    fun pause() {
        lastClock = 0L
        save()
    }

    private fun add(feedUrl: String, listened: Long, saved: Long) {
        val day = dayKey(System.currentTimeMillis())
        val current = _days.value[day] ?: DayStats()
        val shows = if (feedUrl.isBlank()) current.byShow
        else current.byShow + (feedUrl to (current.byShow[feedUrl] ?: 0L) + listened)
        val mine = DayStats(current.listenedMs + listened, current.savedMs + saved, shows)
        _days.value = _days.value + (day to mine)
        val total = others.value.values.fold(mine) { sum, d -> d.days[day]?.let { sum.plus(it) } ?: sum }
        _all.value = _all.value + (day to total)
        // At most every half minute while playing; a pause writes at once.
        val now = SystemClock.elapsedRealtime()
        if (now - lastWrite > 30_000L) save()
    }

    /** This week, for History. */
    fun week(days: Map<String, DayStats> = _all.value): WeekStats {
        val cal = Calendar.getInstance()
        val todayKey = dayKey(cal.timeInMillis)
        cal.set(Calendar.HOUR_OF_DAY, 12)
        while (cal.get(Calendar.DAY_OF_WEEK) != cal.firstDayOfWeek) cal.add(Calendar.DAY_OF_YEAR, -1)
        val dates = List(7) { i ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, i)
            c.timeInMillis
        }
        val keys = dates.map { dayKey(it) }
        val narrow = SimpleDateFormat("EEEEE", Locale.getDefault())
        val today = keys.indexOf(todayKey).coerceAtLeast(0)
        val stats = keys.mapIndexed { i, k -> if (i > today) DayStats() else days[k] ?: DayStats() }
        val shows = HashMap<String, Long>()
        stats.forEach { d -> d.byShow.forEach { (url, ms) -> shows[url] = (shows[url] ?: 0L) + ms } }
        return WeekStats(
            days = stats.map { it.listenedMs },
            today = today,
            totalMs = stats.sumOf { it.listenedMs },
            savedMs = stats.sumOf { it.savedMs },
            topShow = shows.maxByOrNull { it.value }?.key.orEmpty(),
            daysSoFar = today + 1,
            labels = dates.map { narrow.format(java.util.Date(it)) }
        )
    }

    /**
     * A week, month or year of listening, [offset] periods back from this one
     * (2.3, History's card): weeks start on the locale's first day, as the
     * week card's always did.
     */
    fun period(span: StatsSpan, offset: Int, days: Map<String, DayStats> = _all.value): StatsPeriod {
        val locale = Locale.getDefault()
        val todayKey = dayKey(System.currentTimeMillis())
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 12)
        val earliest = days.keys.minOrNull()
        fun pattern(skeleton: String) = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        fun dayRun(count: Int): List<Long> = List(count) { i ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, i)
            c.timeInMillis
        }
        when (span) {
            StatsSpan.WEEK, StatsSpan.MONTH -> {
                val count = if (span == StatsSpan.WEEK) {
                    while (cal.get(Calendar.DAY_OF_WEEK) != cal.firstDayOfWeek) cal.add(Calendar.DAY_OF_YEAR, -1)
                    cal.add(Calendar.WEEK_OF_YEAR, offset)
                    7
                } else {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.add(Calendar.MONTH, offset)
                    cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                }
                val dates = dayRun(count)
                val keys = dates.map { dayKey(it) }
                val short = SimpleDateFormat("EEE", locale)
                val full = pattern("EEEMMMd")
                val elapsed = keys.count { it <= todayKey }
                return StatsPeriod(
                    span = span,
                    shift = offset,
                    bars = keys.map { k -> if (k > todayKey) DayStats() else days[k] ?: DayStats() },
                    axis = dates.mapIndexed { i, d ->
                        if (span == StatsSpan.WEEK) short.format(java.util.Date(d))
                        else if (i % 7 == 0) (i + 1).toString() else ""
                    },
                    names = dates.map { full.format(java.util.Date(it)) },
                    title = if (span == StatsSpan.WEEK) {
                        val md = pattern("MMMd")
                        md.format(java.util.Date(dates.first())) + " – " + md.format(java.util.Date(dates.last()))
                    } else {
                        pattern("MMMMy").format(java.util.Date(dates.first()))
                    },
                    elapsed = elapsed,
                    daysSoFar = elapsed,
                    hasEarlier = earliest != null && earliest < keys.first(),
                    keys = keys
                )
            }
            StatsSpan.YEAR -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
                cal.add(Calendar.YEAR, offset)
                val year = cal.get(Calendar.YEAR)
                val prefix = String.format(Locale.US, "%04d-", year)
                val months = Array(12) { DayStats() }
                days.forEach { (k, d) ->
                    if (k.startsWith(prefix) && k <= todayKey) {
                        val m = k.substring(5, 7).toIntOrNull()?.minus(1) ?: return@forEach
                        if (m in 0..11) months[m] = months[m].plus(d)
                    }
                }
                val now = Calendar.getInstance()
                val current = now.get(Calendar.YEAR) == year
                val elapsed = if (current) now.get(Calendar.MONTH) + 1 else 12
                val daysSoFar = if (current) now.get(Calendar.DAY_OF_YEAR) else cal.getActualMaximum(Calendar.DAY_OF_YEAR)
                val starts = List(12) { m ->
                    val c = cal.clone() as Calendar
                    c.set(Calendar.MONTH, m)
                    c.set(Calendar.DAY_OF_MONTH, 1)
                    c.timeInMillis
                }
                val full = pattern("MMMMy")
                return StatsPeriod(
                    span = span,
                    shift = offset,
                    bars = months.toList(),
                    // Month numbers (2.4): first letters repeat (J, M, A)
                    // and say less than 1 to 12.
                    axis = List(12) { (it + 1).toString() },
                    names = starts.map { full.format(java.util.Date(it)) },
                    title = pattern("y").format(java.util.Date(starts.first())),
                    elapsed = elapsed,
                    daysSoFar = daysSoFar,
                    hasEarlier = earliest != null && earliest < prefix + "01-01",
                    keys = List(12) { prefix + String.format(Locale.US, "%02d", it + 1) }
                )
            }
        }
    }

    /** The day [at] was, as [days] has it. */
    fun dayOf(at: Long): String = dayKey(at)

    /** How many days in a row something was listened to, up to today, or to yesterday if today hasn't started. */
    fun streak(days: Map<String, DayStats> = _all.value): Int {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 12)
        fun heard() = (days[dayKey(cal.timeInMillis)]?.listenedMs ?: 0L) >= 60_000L
        if (!heard()) cal.add(Calendar.DAY_OF_YEAR, -1)
        var n = 0
        while (n < 1_000 && heard()) {
            n++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return n
    }

    private fun save() {
        lastWrite = SystemClock.elapsedRealtime()
        val snapshot = _days.value
        scope.launch {
            writing.withLock { runCatching { write(snapshot) } }
        }
    }

    private fun combine(mine: Map<String, DayStats>, devices: Map<String, Device>): Map<String, DayStats> {
        val out = HashMap(mine)
        devices.values.forEach { d -> d.days.forEach { (day, s) -> out[day] = out[day]?.plus(s) ?: s } }
        return out
    }

    /** The last [SYNC_DAYS] days of [days]. */
    private fun recent(days: Map<String, DayStats>): Map<String, DayStats> {
        val from = dayKey(System.currentTimeMillis() - SYNC_DAYS * DAY_MS)
        return days.filterKeys { it >= from }
    }

    /** Listened to within [FORGET_DAYS]: an old phone in a drawer drops out. */
    private fun Device.isCurrent(): Boolean {
        val last = days.keys.maxOrNull() ?: return false
        return last >= dayKey(System.currentTimeMillis() - FORGET_DAYS * DAY_MS)
    }

    private fun readDevices(): Map<String, Device> {
        if (!devicesFile.exists()) return emptyMap()
        val root = JSONObject(devicesFile.readText())
        val out = HashMap<String, Device>()
        root.keys().forEach { id ->
            val o = root.optJSONObject(id) ?: return@forEach
            out[id] = Device(o.optLong("updated"), daysFromJson(o.optJSONObject("days") ?: JSONObject()))
        }
        return out
    }

    private fun writeDevices(devices: Map<String, Device>) {
        val root = JSONObject()
        devices.forEach { (id, d) ->
            root.put(id, JSONObject().apply { put("updated", d.updated); put("days", daysToJson(d.days)) })
        }
        writeFile(devicesFile, root.toString())
    }

    private fun daysFromJson(root: JSONObject): Map<String, DayStats> {
        val out = HashMap<String, DayStats>()
        root.keys().forEach { day ->
            val o = root.optJSONObject(day) ?: return@forEach
            val shows = o.optJSONObject("shows")
            val byShow = HashMap<String, Long>()
            shows?.keys()?.forEach { url -> byShow[url] = shows.optLong(url) }
            out[day] = DayStats(o.optLong("ms"), o.optLong("saved"), byShow)
        }
        return out
    }

    private fun daysToJson(days: Map<String, DayStats>): JSONObject {
        val root = JSONObject()
        days.forEach { (day, s) ->
            root.put(day, JSONObject().apply {
                put("ms", s.listenedMs)
                put("saved", s.savedMs)
                put("shows", JSONObject().apply { s.byShow.forEach { (url, ms) -> put(url, ms) } })
            })
        }
        return root
    }

    private fun write(days: Map<String, DayStats>) {
        val kept = days.keys.sortedDescending().take(KEEP_DAYS).toSet()
        writeFile(file, daysToJson(days.filterKeys { it in kept }).toString())
    }

    private fun writeFile(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
    }

    private fun DayStats.plus(other: DayStats): DayStats {
        val shows = HashMap(byShow)
        other.byShow.forEach { (url, ms) -> shows[url] = (shows[url] ?: 0L) + ms }
        return DayStats(listenedMs + other.listenedMs, savedMs + other.savedMs, shows)
    }

    private companion object {
        const val KEEP_DAYS = 400
        /** How much of its own listening each device sends: the week card needs one. */
        const val SYNC_DAYS = 92L
        const val FORGET_DAYS = 120L
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val KEY_DEVICE = "device"
        private val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fun dayKey(at: Long): String = synchronized(format) { format.format(java.util.Date(at)) }
    }
}
