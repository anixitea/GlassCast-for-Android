package com.glasscast.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Three modes, not five. Lights out and Show colors were separate entries in
 * the same list, which made "use the artwork's colors" and "which brightness"
 * mutually exclusive — you could have dynamic color or dark mode, not both.
 * Brightness is this enum; artwork color is [Settings.dynamicColor], and the
 * two combine freely.
 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * How the app is drawn, apart from brightness: GlassCast's own look, Sea
 * Glass (paper grounds, serif titles, controls made of frosted glass pebbles),
 * or Glass (2.0: Apple's grounds and layout, Inter, and chrome made of
 * refracting glass, frosted or liquid; still LIQUID_GLASS in code and in the
 * stored setting). Brightness and the accent sit on top of any of them.
 * Stored by name, so the order here can change.
 */
enum class Look { ORIGINAL, SEA_GLASS, LIQUID_GLASS }

/**
 * What's behind the pages (2.7; Settings > Appearance > Background). Each
 * drawn one was made for a look, which offers it first, but any look can have
 * any of them.
 */
enum class Background(val look: Look?) {
    NONE(null), WEATHER(null),
    LEMON_GROVE(Look.ORIGINAL), PEACHES(Look.ORIGINAL), STRAWBERRIES(Look.ORIGINAL),
    GREEN_APPLES(Look.ORIGINAL), WILDFLOWERS(Look.ORIGINAL), ON_AIR(Look.ORIGINAL),
    TUMBLED(Look.SEA_GLASS), LOW_TIDE(Look.SEA_GLASS), KELP_GARDEN(Look.SEA_GLASS),
    COOKIES(Look.LIQUID_GLASS), DEWDROPS(Look.LIQUID_GLASS), GLASS_PETALS(Look.LIQUID_GLASS)
}
enum class EpisodeSort { NEWEST_FIRST, OLDEST_FIRST }
enum class ShowSort { RECENTLY_UPDATED, RECENTLY_PLAYED, A_TO_Z }

/**
 * Shows A to Z (2.3), as a person reads a shelf: case and accents aside,
 * and a leading "The", "A" or "An" skipped, so The Daily files under D.
 * Korean and other scripts sort by the phone's own rules.
 */
fun List<Feed>.aToZ(): List<Feed> {
    val collator = java.text.Collator.getInstance().apply { strength = java.text.Collator.PRIMARY }
    val article = Regex("^(the|a|an)\\s+", RegexOption.IGNORE_CASE)
    return sortedWith(compareBy(collator) { it.title.trim().replace(article, "") })
}

/** Library's covers (2.1): Large is two across on a phone, Small three. A pinch switches them too. */
enum class GridSize { LARGE, SMALL }

/**
 * How long a download is kept once its episode is played (2.3): for good,
 * not at all, a day or a week from when it was played.
 */
enum class KeepPlayed(val hours: Int) { FOREVER(-1), NONE(0), DAY(24), WEEK(24 * 7) }

/** How long any download is kept, played or not, from when it downloaded (2.3). */
enum class KeepDownloads(val days: Int) { FOREVER(-1), WEEK(7), TWO_WEEKS(14), MONTH(30) }

class Settings(context: Context) {

    private val appContext = context.applicationContext

    private val prefs = context.getSharedPreferences("glasscast_settings", Context.MODE_PRIVATE)

    /*
     * Stored values from the five-mode version are migrated rather than
     * dropped: Lights out becomes Dark, and Show colors becomes System with
     * dynamic color switched on — the closest equivalent of what each person
     * had chosen. Without this, anyone on either would silently fall back to
     * System and lose their setting.
     */
    private val storedTheme = prefs.getString(KEY_THEME, null)

    private val _theme = MutableStateFlow(
        when (val stored = storedTheme) {
            null, "SHOW_COLOURS" -> ThemeMode.SYSTEM
            "LIGHTS_OUT" -> ThemeMode.DARK
            // A `when` subject isn't narrowed by an earlier null branch, so the
            // non-null value is bound explicitly rather than assumed.
            else -> runCatching { ThemeMode.valueOf(stored) }.getOrDefault(ThemeMode.SYSTEM)
        }
    )
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _look = MutableStateFlow(
        runCatching { Look.valueOf(prefs.getString(KEY_LOOK, null) ?: "ORIGINAL") }.getOrDefault(Look.ORIGINAL)
    )
    val look: StateFlow<Look> = _look.asStateFlow()

    fun setLook(look: Look) {
        _look.value = look
        _background.value = backgroundOf(look)
        prefs.edit().putString(KEY_LOOK, look.name).apply()
    }

    /** What [look] has behind its pages: each keeps its own. */
    fun backgroundOf(look: Look): Background =
        runCatching { Background.valueOf(prefs.getString(KEY_BACKGROUND + look.name, null) ?: "NONE") }.getOrDefault(Background.NONE)

    private val _background = MutableStateFlow(backgroundOf(_look.value))

    /** The one behind the look that's on. */
    val background: StateFlow<Background> = _background.asStateFlow()

    fun setBackground(background: Background, look: Look = _look.value) {
        prefs.edit().putString(KEY_BACKGROUND + look.name, background.name).apply()
        if (look == _look.value) _background.value = background
    }

    private val _weatherSky = MutableStateFlow(
        prefs.getString(KEY_WEATHER_SKY, null)?.let { runCatching { Sky.valueOf(it) }.getOrNull() }
    )

    /** The weather background held to one sky, whatever it's doing outside. Null, and it follows the weather. */
    val weatherSky: StateFlow<Sky?> = _weatherSky.asStateFlow()

    fun setWeatherSky(sky: Sky?) {
        _weatherSky.value = sky
        prefs.edit().putString(KEY_WEATHER_SKY, sky?.name).apply()
    }

    private val _weatherReal = MutableStateFlow(prefs.getBoolean(KEY_WEATHER_REAL, true))

    /** The weather in pictures. Off, and it's drawn, like the other backgrounds. */
    val weatherReal: StateFlow<Boolean> = _weatherReal.asStateFlow()

    fun setWeatherReal(on: Boolean) {
        _weatherReal.value = on
        prefs.edit().putBoolean(KEY_WEATHER_REAL, on).apply()
    }

    private val _weatherColoring = MutableStateFlow(prefs.getBoolean(KEY_WEATHER_COLORING, true))

    /** The app takes its color from the sky while the weather is behind it, before the cover's or the one picked. */
    val weatherColoring: StateFlow<Boolean> = _weatherColoring.asStateFlow()

    fun setWeatherColoring(on: Boolean) {
        _weatherColoring.value = on
        prefs.edit().putBoolean(KEY_WEATHER_COLORING, on).apply()
    }

    private val _backgroundMotion = MutableStateFlow(prefs.getBoolean(KEY_BACKGROUND_MOTION, true))

    /** The background slides as the tabs change, and its rain and snow fall. */
    val backgroundMotion: StateFlow<Boolean> = _backgroundMotion.asStateFlow()

    fun setBackgroundMotion(on: Boolean) {
        _backgroundMotion.value = on
        prefs.edit().putBoolean(KEY_BACKGROUND_MOTION, on).apply()
    }

    private val _glassLiquid = MutableStateFlow(prefs.getBoolean(KEY_GLASS_LIQUID, false))
    /**
     * The Glass look's finish (2.0): frosted (the default, the glass well
     * blurred and tinted so anything on it reads) or liquid (clear glass,
     * barely blurred, the page showing through, as Apple's clear option).
     */
    val glassLiquid: StateFlow<Boolean> = _glassLiquid.asStateFlow()

    fun setGlassLiquid(on: Boolean) {
        _glassLiquid.value = on
        prefs.edit().putBoolean(KEY_GLASS_LIQUID, on).apply()
    }

    private val _dynamicColor = MutableStateFlow(
        if (prefs.contains(KEY_DYNAMIC)) prefs.getBoolean(KEY_DYNAMIC, false)
        else storedTheme == "SHOW_COLOURS"
    )
    /** Take the app's accent from the artwork that's playing, in any mode. */
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    init {
        if (storedTheme == "LIGHTS_OUT" || storedTheme == "SHOW_COLOURS") {
            prefs.edit()
                .putString(KEY_THEME, _theme.value.name)
                .putBoolean(KEY_DYNAMIC, _dynamicColor.value)
                .apply()
        }
    }

    private val _sort = MutableStateFlow(
        runCatching { EpisodeSort.valueOf(prefs.getString(KEY_SORT, null) ?: "NEWEST_FIRST") }
            .getOrDefault(EpisodeSort.NEWEST_FIRST)
    )
    val sort: StateFlow<EpisodeSort> = _sort.asStateFlow()

    private val _showSort = MutableStateFlow(
        runCatching { ShowSort.valueOf(prefs.getString(KEY_SHOW_SORT, null) ?: "RECENTLY_UPDATED") }
            .getOrDefault(ShowSort.RECENTLY_UPDATED)
    )
    val showSort: StateFlow<ShowSort> = _showSort.asStateFlow()

    private val _gridSize = MutableStateFlow(
        runCatching { GridSize.valueOf(prefs.getString(KEY_GRID_SIZE, null) ?: "LARGE") }
            .getOrDefault(GridSize.LARGE)
    )
    val gridSize: StateFlow<GridSize> = _gridSize.asStateFlow()

    fun setGridSize(size: GridSize) {
        _gridSize.value = size
        prefs.edit().putString(KEY_GRID_SIZE, size.name).apply()
    }

    /** The unplayed counts on Library's covers (2.2: they can be turned off). On unless turned off. */
    private val _unplayedCounts = MutableStateFlow(prefs.getBoolean(KEY_UNPLAYED_COUNTS, true))
    val unplayedCounts: StateFlow<Boolean> = _unplayedCounts.asStateFlow()

    fun setUnplayedCounts(on: Boolean) {
        _unplayedCounts.value = on
        prefs.edit().putBoolean(KEY_UNPLAYED_COUNTS, on).apply()
    }

    /**
     * Episodes tagged Heard before that the listener said weren't the same
     * (2.1): the tag stays off them. Kept by guid.
     */
    private val _notHeardBefore = MutableStateFlow(
        prefs.getStringSet(KEY_NOT_HEARD, emptySet())?.toSet() ?: emptySet()
    )
    val notHeardBefore: StateFlow<Set<String>> = _notHeardBefore.asStateFlow()

    /** Dismissals from a backup or the account (2.1): added to this device's. */
    fun addNotHeardBefore(guids: Collection<String>) {
        val next = _notHeardBefore.value + guids.filter { it.isNotBlank() }
        if (next.size == _notHeardBefore.value.size) return
        _notHeardBefore.value = next
        prefs.edit().putStringSet(KEY_NOT_HEARD, next).apply()
    }

    fun markNotHeardBefore(guid: String) {
        val next = _notHeardBefore.value + guid
        _notHeardBefore.value = next
        prefs.edit().putStringSet(KEY_NOT_HEARD, next).apply()
    }

    private val _hidePlayedInLatest = MutableStateFlow(prefs.getBoolean(KEY_HIDE_PLAYED, false))
    val hidePlayedInLatest: StateFlow<Boolean> = _hidePlayedInLatest.asStateFlow()

    /** Separate from the Latest filter: a show you're working through has its own state. */
    private val _hidePlayedInShows = MutableStateFlow(prefs.getBoolean(KEY_HIDE_PLAYED_SHOWS, false))
    val hidePlayedInShows: StateFlow<Boolean> = _hidePlayedInShows.asStateFlow()

    // Off by default: it registers a sensor listener, and most people never
    // want it. The ones who do go looking for it.
    private val _shakeToRestart = MutableStateFlow(prefs.getBoolean(KEY_SHAKE, false))
    val shakeToRestart: StateFlow<Boolean> = _shakeToRestart.asStateFlow()

    /**
     * How far the back and forward buttons skip: 15 or 30 seconds. The app's
     * buttons follow it, and so does anything that skips through the session
     * (the notification, Android Auto, a headset's rewind and fast-forward).
     */
    private val _skipSeconds = MutableStateFlow(if (prefs.getInt(KEY_SKIP_SECONDS, 30) == 15) 15 else 30)
    val skipSeconds: StateFlow<Int> = _skipSeconds.asStateFlow()

    fun setSkipSeconds(seconds: Int) {
        val s = if (seconds == 15) 15 else 30
        _skipSeconds.value = s
        prefs.edit().putInt(KEY_SKIP_SECONDS, s).apply()
    }

    /**
     * What a headset's next and previous buttons do: skip forward and back
     * (on), or change episode (off). On by default: earbuds mostly send next
     * and previous, and a double-tap that drops the episode you're in the
     * middle of is rarely what anyone listening to a podcast meant.
     */
    private val _headphoneSkip = MutableStateFlow(prefs.getBoolean(KEY_HEADPHONE_SKIP, true))
    val headphoneSkip: StateFlow<Boolean> = _headphoneSkip.asStateFlow()

    fun setHeadphoneSkip(on: Boolean) {
        _headphoneSkip.value = on
        prefs.edit().putBoolean(KEY_HEADPHONE_SKIP, on).apply()
    }

    /** On by default: it's what most people expect a podcast app to do. */
    private val _newEpisodeNotifications = MutableStateFlow(prefs.getBoolean(KEY_NEW_EPISODES, true))
    val newEpisodeNotifications: StateFlow<Boolean> = _newEpisodeNotifications.asStateFlow()

    fun setNewEpisodeNotifications(enabled: Boolean) {
        _newEpisodeNotifications.value = enabled
        prefs.edit().putBoolean(KEY_NEW_EPISODES, enabled).apply()
        // Turning it off cancels the background job outright rather than
        // leaving it running to do nothing (unless a show still downloads).
        com.glasscast.app.background.BackgroundRefresh.apply(appContext, backgroundRefreshWanted)
    }

    /**
     * Shows whose new episodes don't notify (2.5), by feed address. Every show
     * notifies unless it's here, so a show just followed does too.
     */
    private val _quietFeeds = MutableStateFlow(prefs.getStringSet(KEY_QUIET_FEEDS, emptySet()).orEmpty().toSet())
    val quietFeeds: StateFlow<Set<String>> = _quietFeeds.asStateFlow()

    fun setFeedNotifies(feedUrl: String, on: Boolean) {
        val next = if (on) _quietFeeds.value - feedUrl else _quietFeeds.value + feedUrl
        _quietFeeds.value = next
        prefs.edit().putStringSet(KEY_QUIET_FEEDS, next).apply()
    }

    /** Every show in [feedUrls] on, or off, at once. */
    fun setAllFeedsNotify(on: Boolean, feedUrls: Collection<String>) {
        val next = if (on) _quietFeeds.value - feedUrls.toSet() else _quietFeeds.value + feedUrls
        _quietFeeds.value = next
        prefs.edit().putStringSet(KEY_QUIET_FEEDS, next).apply()
    }

    /**
     * Shows that download new episodes on their own, by feed URL, with when
     * that was turned on. Only episodes published since then are downloaded
     * (see AutoDownload), so turning it on never pulls in a back catalog.
     */
    private val _autoDownload = MutableStateFlow(loadAutoDownload())
    val autoDownload: StateFlow<Map<String, Long>> = _autoDownload.asStateFlow()

    fun setAutoDownload(feedUrl: String, on: Boolean) {
        val current = _autoDownload.value
        if (on == (feedUrl in current)) return
        val next = if (on) current + (feedUrl to System.currentTimeMillis()) else current - feedUrl
        _autoDownload.value = next
        val json = org.json.JSONObject()
        next.forEach { (url, since) -> json.put(url, since) }
        prefs.edit().putString(KEY_AUTO_DOWNLOAD, json.toString()).apply()
        com.glasscast.app.background.BackgroundRefresh.apply(appContext, backgroundRefreshWanted)
    }

    private fun loadAutoDownload(): Map<String, Long> = runCatching {
        val json = org.json.JSONObject(prefs.getString(KEY_AUTO_DOWNLOAD, "{}") ?: "{}")
        json.keys().asSequence().associateWith { json.getLong(it) }
    }.getOrDefault(emptyMap())

    /** Other reasons for the background job, outside Settings (the Drive backup). Set by the app. */
    var alsoWantsBackground: () -> Boolean = { false }

    /** The background job runs for new-episode notifications, auto-download or the Drive backup. */
    val backgroundRefreshWanted: Boolean
        get() = _newEpisodeNotifications.value || _autoDownload.value.isNotEmpty() || alsoWantsBackground()

    /** Skip the silences between sentences — ExoPlayer does this natively. */
    private val _skipSilence = MutableStateFlow(prefs.getBoolean(KEY_SKIP_SILENCE, false))
    val skipSilence: StateFlow<Boolean> = _skipSilence.asStateFlow()
    fun setSkipSilence(on: Boolean) {
        _skipSilence.value = on
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, on).apply()
    }

    /** Lift quiet voices without clipping loud ones. */
    private val _voiceBoost = MutableStateFlow(prefs.getBoolean(KEY_VOICE_BOOST, false))
    val voiceBoost: StateFlow<Boolean> = _voiceBoost.asStateFlow()
    // Skip ads, back in 2.2 (data/AdPrints: ads found by hearing them again
    // in other downloaded episodes, plus AdFinder's chapters and
    // transcripts). Saved under a new key: a value left over from testing
    // the parked 1.4 version mustn't turn it on by itself.
    private val _skipAds = MutableStateFlow(prefs.getBoolean(KEY_SKIP_ADS_PRINTS, false))
    /** Skip ad breaks in downloaded episodes. Off unless turned on. */
    val skipAds: StateFlow<Boolean> = _skipAds.asStateFlow()
    fun setSkipAds(on: Boolean) {
        _skipAds.value = on
        prefs.edit().putBoolean(KEY_SKIP_ADS_PRINTS, on).apply()
    }

    // Skip intros and outros (2.6): the show's own theme at either end, found
    // by the same fingerprints as skip ads (AdRules.edges).
    private val _haptics = MutableStateFlow(prefs.getBoolean(KEY_HAPTICS, true))
    /** Taps and ticks under the finger (2.6.5). On unless turned off. */
    val haptics: StateFlow<Boolean> = _haptics.asStateFlow()
    fun setHaptics(on: Boolean) {
        _haptics.value = on
        prefs.edit().putBoolean(KEY_HAPTICS, on).apply()
    }

    private val _hapticStrength = MutableStateFlow(
        prefs.getString(KEY_HAPTIC_STRENGTH, null)?.let { runCatching { HapticStrength.valueOf(it) }.getOrNull() }
            ?: HapticStrength.MEDIUM
    )
    /** How hard they strike (2.6.5): some phones play the same haptics far softer than others. */
    val hapticStrength: StateFlow<HapticStrength> = _hapticStrength.asStateFlow()
    fun setHapticStrength(strength: HapticStrength) {
        _hapticStrength.value = strength
        prefs.edit().putString(KEY_HAPTIC_STRENGTH, strength.name).apply()
    }

    private val _storeRegion = MutableStateFlow(prefs.getString(KEY_STORE_REGION, null))
    /** The country Discover and Search ask (2.6.5): null for where the device is (StoreRegion). */
    val storeRegion: StateFlow<String?> = _storeRegion.asStateFlow()
    fun setStoreRegion(code: String?) {
        _storeRegion.value = code
        prefs.edit().putString(KEY_STORE_REGION, code).apply()
    }

    private val _skipIntros = MutableStateFlow(prefs.getBoolean(KEY_SKIP_INTROS, false))
    /** Skip a show's intro and outro in downloaded episodes. Off unless turned on. */
    val skipIntros: StateFlow<Boolean> = _skipIntros.asStateFlow()
    fun setSkipIntros(on: Boolean) {
        _skipIntros.value = on
        prefs.edit().putBoolean(KEY_SKIP_INTROS, on).apply()
    }

    /** Downloaded episodes are fingerprinted while either needs it. */
    val fingerprinting: Boolean get() = _skipAds.value || _skipIntros.value

    // Transcripts (2.5): the service a listener brings their own key for, or
    // none. The key itself is in SecretStore, never in these settings.
    private val _transcriptService = MutableStateFlow(
        prefs.getString(KEY_TRANSCRIPT_SERVICE, null)?.let { name ->
            runCatching { TranscriptService.valueOf(name) }.getOrNull()
        }
    )
    val transcriptService: StateFlow<TranscriptService?> = _transcriptService.asStateFlow()
    fun setTranscriptService(service: TranscriptService?, at: Long = System.currentTimeMillis()) {
        _transcriptService.value = service
        prefs.edit().putString(KEY_TRANSCRIPT_SERVICE, service?.name).putLong(KEY_TRANSCRIPT_SERVICE_AT, at).apply()
    }

    /** When the service was last chosen, so the account's choice and this phone's can be told apart (2.5). */
    val transcriptServiceAt: Long get() = prefs.getLong(KEY_TRANSCRIPT_SERVICE_AT, 0L)


    fun setVoiceBoost(on: Boolean) {
        _voiceBoost.value = on
        prefs.edit().putBoolean(KEY_VOICE_BOOST, on).apply()
    }

    /** Episode order chosen on a show's page, by feed URL. Shows not listed use [sort]. */
    private val _episodeOrder = MutableStateFlow(loadEpisodeOrder())
    val episodeOrder: StateFlow<Map<String, EpisodeSort>> = _episodeOrder.asStateFlow()
    fun setEpisodeOrder(feedUrl: String, order: EpisodeSort) {
        val next = _episodeOrder.value + (feedUrl to order)
        _episodeOrder.value = next
        val json = org.json.JSONObject()
        next.forEach { (url, o) -> json.put(url, o.name) }
        prefs.edit().putString(KEY_EPISODE_ORDER, json.toString()).apply()
    }
    private fun loadEpisodeOrder(): Map<String, EpisodeSort> = runCatching {
        val json = org.json.JSONObject(prefs.getString(KEY_EPISODE_ORDER, "{}") ?: "{}")
        json.keys().asSequence().mapNotNull { url ->
            runCatching { url to EpisodeSort.valueOf(json.getString(url)) }.getOrNull()
        }.toMap()
    }.getOrDefault(emptyMap())

    /** Shows marked "Not interested" in Discover — never suggested again. */
    private val _discoverHidden = MutableStateFlow(
        prefs.getStringSet(KEY_DISCOVER_HIDDEN, emptySet())?.toSet() ?: emptySet()
    )
    val discoverHidden: StateFlow<Set<String>> = _discoverHidden.asStateFlow()
    private val _discoverHiddenInfo = MutableStateFlow(loadHiddenInfo())
    /**
     * Name and cover of each show marked Not interested, so Settings can list
     * them. Shows hidden before 1.4 have none (only their address was kept).
     */
    val discoverHiddenInfo: StateFlow<Map<String, HiddenShow>> = _discoverHiddenInfo.asStateFlow()

    fun hideFromDiscover(feedUrl: String, title: String = "", artworkUrl: String = "") {
        val next = _discoverHidden.value + feedUrl
        _discoverHidden.value = next
        prefs.edit().putStringSet(KEY_DISCOVER_HIDDEN, next).apply()
        if (title.isNotBlank()) saveHiddenInfo(_discoverHiddenInfo.value + (feedUrl to HiddenShow(title, artworkUrl)))
    }

    /** Back into Discover, one show. */
    fun unhideFromDiscover(feedUrl: String) {
        val next = _discoverHidden.value - feedUrl
        _discoverHidden.value = next
        prefs.edit().putStringSet(KEY_DISCOVER_HIDDEN, next).apply()
        saveHiddenInfo(_discoverHiddenInfo.value - feedUrl)
    }

    private fun saveHiddenInfo(map: Map<String, HiddenShow>) {
        _discoverHiddenInfo.value = map
        val json = org.json.JSONObject()
        map.forEach { (url, show) ->
            json.put(url, org.json.JSONObject().put("title", show.title).put("art", show.artworkUrl))
        }
        prefs.edit().putString(KEY_DISCOVER_HIDDEN_INFO, json.toString()).apply()
    }

    private fun loadHiddenInfo(): Map<String, HiddenShow> = runCatching {
        val json = org.json.JSONObject(prefs.getString(KEY_DISCOVER_HIDDEN_INFO, "{}") ?: "{}")
        json.keys().asSequence().associateWith { url ->
            val o = json.getJSONObject(url)
            HiddenShow(o.optString("title"), o.optString("art"))
        }
    }.getOrDefault(emptyMap())
    fun clearDiscoverHidden() {
        _discoverHidden.value = emptySet()
        _discoverHiddenInfo.value = emptyMap()
        prefs.edit().remove(KEY_DISCOVER_HIDDEN).remove(KEY_DISCOVER_HIDDEN_INFO).apply()
    }

    /** The notification permission is asked for once, not on every launch. */
    val notificationPromptShown: Boolean get() = prefs.getBoolean(KEY_NOTIF_PROMPT, false)
    fun markNotificationPromptShown() {
        prefs.edit().putBoolean(KEY_NOTIF_PROMPT, true).apply()
    }

    fun setTheme(mode: ThemeMode) {
        _theme.value = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean(KEY_DYNAMIC, enabled).apply()
        // One accent at a time: the cover's, or the one picked.
        if (enabled && _customColorOn.value) setCustomColorOn(false)
    }

    /**
     * A color of the person's own for the accent (Settings > Appearance >
     * Custom color), as ARGB. Off by default; turning it on turns dynamic
     * color off, and the other way round.
     */
    private val _customColorOn = MutableStateFlow(prefs.getBoolean(KEY_CUSTOM_ON, false))
    val customColorOn: StateFlow<Boolean> = _customColorOn.asStateFlow()
    private val _customColor = MutableStateFlow(prefs.getInt(KEY_CUSTOM_COLOR, DEFAULT_CUSTOM))
    val customColor: StateFlow<Int> = _customColor.asStateFlow()

    fun setCustomColorOn(on: Boolean) {
        _customColorOn.value = on
        prefs.edit().putBoolean(KEY_CUSTOM_ON, on).apply()
        if (on && _dynamicColor.value) setDynamicColor(false)
    }

    fun setCustomColor(argb: Int) {
        _customColor.value = argb
        prefs.edit().putInt(KEY_CUSTOM_COLOR, argb).apply()
    }

    /**
     * The tab bar goes light over a dark page, as the mini player does. Off by
     * default: the bar stays dark, and only the mini player changes.
     */
    private val _adaptiveTabBar = MutableStateFlow(prefs.getBoolean(KEY_ADAPTIVE_BAR, false))
    val adaptiveTabBar: StateFlow<Boolean> = _adaptiveTabBar.asStateFlow()

    fun setAdaptiveTabBar(on: Boolean) {
        _adaptiveTabBar.value = on
        prefs.edit().putBoolean(KEY_ADAPTIVE_BAR, on).apply()
    }

    /**
     * Dark mode on pure black (2.5) for the Original and Sea Glass looks, for
     * OLED screens; Glass is already black. Off by default.
     */
    private val _amoledBlack = MutableStateFlow(prefs.getBoolean(KEY_AMOLED_BLACK, false))
    val amoledBlack: StateFlow<Boolean> = _amoledBlack.asStateFlow()

    fun setAmoledBlack(on: Boolean) {
        _amoledBlack.value = on
        prefs.edit().putBoolean(KEY_AMOLED_BLACK, on).apply()
    }

    fun setSort(sort: EpisodeSort) {
        _sort.value = sort
        prefs.edit().putString(KEY_SORT, sort.name).apply()
    }

    fun setShowSort(sort: ShowSort) {
        _showSort.value = sort
        prefs.edit().putString(KEY_SHOW_SORT, sort.name).apply()
    }

    fun setHidePlayedInLatest(on: Boolean) {
        _hidePlayedInLatest.value = on
        prefs.edit().putBoolean(KEY_HIDE_PLAYED, on).apply()
    }

    fun setHidePlayedInShows(on: Boolean) {
        _hidePlayedInShows.value = on
        prefs.edit().putBoolean(KEY_HIDE_PLAYED_SHOWS, on).apply()
    }

    fun setShakeToRestart(on: Boolean) {
        _shakeToRestart.value = on
        prefs.edit().putBoolean(KEY_SHAKE, on).apply()
    }

    /**
     * Keep playing (2.3, the ∞ in Up Next and the player's ⋯): when Up Next
     * runs out, the show goes on with its next episode. Off unless turned on.
     */
    private val _keepPlaying = MutableStateFlow(prefs.getBoolean(KEY_KEEP_PLAYING, false))
    val keepPlaying: StateFlow<Boolean> = _keepPlaying.asStateFlow()

    fun setKeepPlaying(on: Boolean) {
        _keepPlaying.value = on
        prefs.edit().putBoolean(KEY_KEEP_PLAYING, on).apply()
    }

    /** With [keepPlaying]: any unplayed episode of the show, at random, instead of the next one. */
    private val _shuffleShow = MutableStateFlow(prefs.getBoolean(KEY_SHUFFLE_SHOW, false))
    val shuffleShow: StateFlow<Boolean> = _shuffleShow.asStateFlow()

    fun setShuffleShow(on: Boolean) {
        // Turning shuffle on deals a new order (see keepPlayingLine).
        if (on && !_shuffleShow.value) {
            _shuffleSeed.value = kotlin.random.Random.nextLong()
            prefs.edit().putLong(KEY_SHUFFLE_SEED, _shuffleSeed.value).apply()
        }
        _shuffleShow.value = on
        prefs.edit().putBoolean(KEY_SHUFFLE_SHOW, on).apply()
    }

    /**
     * Episodes swiped out of keep playing's line in Up Next: the show goes on
     * without them. The latest 300, oldest first.
     */
    private val _keepSkipped = MutableStateFlow(
        runCatching {
            val arr = org.json.JSONArray(prefs.getString(KEY_KEEP_SKIPPED, "[]"))
            List(arr.length()) { arr.getString(it) }
        }.getOrDefault(emptyList())
    )
    val keepSkipped: StateFlow<List<String>> = _keepSkipped.asStateFlow()

    fun skipInKeepPlaying(guid: String) {
        val next = (_keepSkipped.value - guid + guid).takeLast(300)
        _keepSkipped.value = next
        prefs.edit().putString(KEY_KEEP_SKIPPED, org.json.JSONArray(next).toString()).apply()
    }

    /** The order shuffle plays the show in, kept so Up Next and the player agree on it. */
    private val _shuffleSeed = MutableStateFlow(prefs.getLong(KEY_SHUFFLE_SEED, 0x5EA61A55L))
    val shuffleSeed: StateFlow<Long> = _shuffleSeed.asStateFlow()

    /** The welcome tour has been seen, or skipped (2.3). */
    private val _onboarded = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDED, false))
    val onboarded: StateFlow<Boolean> = _onboarded.asStateFlow()

    fun setOnboarded(done: Boolean) {
        _onboarded.value = done
        prefs.edit().putBoolean(KEY_ONBOARDED, done).apply()
    }

    /** The player's progress line as a wave (2.3: it can be a plain line). On unless turned off. */
    private val _waveLine = MutableStateFlow(prefs.getBoolean(KEY_WAVE_LINE, true))
    val waveLine: StateFlow<Boolean> = _waveLine.asStateFlow()

    fun setWaveLine(on: Boolean) {
        _waveLine.value = on
        prefs.edit().putBoolean(KEY_WAVE_LINE, on).apply()
    }

    /**
     * Simple Menu (2.7): an episode's choices as round buttons fanned round
     * the finger, in place of a list. Off unless turned on.
     */
    private val _simpleMenu = MutableStateFlow(prefs.getBoolean(KEY_SIMPLE_MENU, false))
    val simpleMenu: StateFlow<Boolean> = _simpleMenu.asStateFlow()

    fun setSimpleMenu(on: Boolean) {
        _simpleMenu.value = on
        prefs.edit().putBoolean(KEY_SIMPLE_MENU, on).apply()
    }

    /**
     * The last piece of news that has been told (2.7.5: that GlassTV is out).
     * Each comes up once, after updating to the version that has it, and is
     * marked before it's shown, on disk, so nothing can bring it back.
     */
    val newsTold: Int get() = prefs.getInt(KEY_NEWS_TOLD, 0)

    fun markNewsTold(which: Int) {
        if (which > newsTold) prefs.edit().putInt(KEY_NEWS_TOLD, which).commit()
    }

    /** Settings › Covers: whether the prompt for a new cover asks for the show's name on it. On unless turned off. */
    private val _coverTitles = MutableStateFlow(prefs.getBoolean(KEY_COVER_TITLES, true))
    val coverTitles: StateFlow<Boolean> = _coverTitles.asStateFlow()

    fun setCoverTitles(on: Boolean) {
        _coverTitles.value = on
        prefs.edit().putBoolean(KEY_COVER_TITLES, on).apply()
    }

    /**
     * Simple Player: three big buttons under the title, and no volume line.
     * The pull-up tab stays. In every look. Off unless turned on.
     */
    private val _simplePlayer = MutableStateFlow(prefs.getBoolean(KEY_SIMPLE_PLAYER, false))
    val simplePlayer: StateFlow<Boolean> = _simplePlayer.asStateFlow()

    fun setSimplePlayer(on: Boolean) {
        _simplePlayer.value = on
        prefs.edit().putBoolean(KEY_SIMPLE_PLAYER, on).apply()
    }

    /**
     * The player's cover across the top of the screen, fading into its own
     * blur (2.3: it can be a card instead, whole, on the blur). On unless
     * turned off.
     */
    private val _fullCover = MutableStateFlow(prefs.getBoolean(KEY_FULL_COVER, true))
    val fullCover: StateFlow<Boolean> = _fullCover.asStateFlow()

    fun setFullCover(on: Boolean) {
        _fullCover.value = on
        prefs.edit().putBoolean(KEY_FULL_COVER, on).apply()
    }

    /** Deleting downloads by themselves (2.3; DownloadCleanup). Both off unless chosen. */
    private val _keepPlayed = MutableStateFlow(
        runCatching { KeepPlayed.valueOf(prefs.getString(KEY_KEEP_PLAYED, null) ?: "FOREVER") }.getOrDefault(KeepPlayed.FOREVER)
    )
    val keepPlayed: StateFlow<KeepPlayed> = _keepPlayed.asStateFlow()

    fun setKeepPlayed(keep: KeepPlayed) {
        _keepPlayed.value = keep
        prefs.edit().putString(KEY_KEEP_PLAYED, keep.name).apply()
    }

    private val _keepDownloads = MutableStateFlow(
        runCatching { KeepDownloads.valueOf(prefs.getString(KEY_KEEP_DOWNLOADS, null) ?: "FOREVER") }.getOrDefault(KeepDownloads.FOREVER)
    )
    val keepDownloads: StateFlow<KeepDownloads> = _keepDownloads.asStateFlow()

    fun setKeepDownloads(keep: KeepDownloads) {
        _keepDownloads.value = keep
        prefs.edit().putString(KEY_KEEP_DOWNLOADS, keep.name).apply()
    }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_LOOK = "look"
        const val KEY_BACKGROUND = "background_"
        const val KEY_WEATHER_SKY = "weather_sky"
        const val KEY_WEATHER_REAL = "weather_real"
        const val KEY_WEATHER_COLORING = "weather_coloring"
        const val KEY_BACKGROUND_MOTION = "background_motion"
        const val KEY_GLASS_LIQUID = "glass_liquid"
        const val KEY_DYNAMIC = "dynamic_color"
        const val KEY_NEW_EPISODES = "new_episode_notifications"
        const val KEY_QUIET_FEEDS = "quiet_feeds"
        const val KEY_SKIP_SILENCE = "skip_silence"
        const val KEY_VOICE_BOOST = "voice_boost"
        const val KEY_SKIP_ADS = "skip_ads"
        const val KEY_SKIP_ADS_PRINTS = "skip_ads_prints"
        const val KEY_SKIP_INTROS = "skip_intros"
        const val KEY_STORE_REGION = "store_region"
        const val KEY_HAPTICS = "haptics"
        const val KEY_HAPTIC_STRENGTH = "haptic_strength"
        const val KEY_TRANSCRIPT_SERVICE = "transcript_service"
        const val KEY_TRANSCRIPT_SERVICE_AT = "transcript_service_at"
        const val KEY_DISCOVER_HIDDEN_INFO = "discover_hidden_info"
        const val KEY_DISCOVER_HIDDEN = "discover_hidden"
        const val KEY_EPISODE_ORDER = "episode_order"
        const val KEY_NOTIF_PROMPT = "notification_prompt_shown"
        const val KEY_SORT = "sort"
        const val KEY_SHOW_SORT = "show_sort"
        const val KEY_GRID_SIZE = "grid_size"
        const val KEY_UNPLAYED_COUNTS = "unplayed_counts"
        const val KEY_NOT_HEARD = "not_heard_before"
        const val KEY_SHAKE = "shake_to_restart"
        const val KEY_SKIP_SECONDS = "skip_seconds"
        const val KEY_HEADPHONE_SKIP = "headphone_skip"
        const val KEY_AUTO_DOWNLOAD = "auto_download"
        const val KEY_CUSTOM_ON = "custom_color_on"
        const val KEY_CUSTOM_COLOR = "custom_color"
        const val KEY_ADAPTIVE_BAR = "adaptive_tab_bar"
        const val KEY_AMOLED_BLACK = "amoled_black"
        /** The picker's starting point: GlassCast's purple. */
        const val DEFAULT_CUSTOM = 0xFFAF52DE.toInt()
        const val KEY_HIDE_PLAYED = "hide_played_latest"
        const val KEY_HIDE_PLAYED_SHOWS = "hide_played_shows"
        const val KEY_WAVE_LINE = "wave_line"
        const val KEY_SIMPLE_PLAYER = "simple_player"
        const val KEY_SIMPLE_MENU = "simple_menu"
        const val KEY_COVER_TITLES = "cover_titles"
        const val KEY_NEWS_TOLD = "news_told"
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_KEEP_PLAYING = "keep_playing_show"
        const val KEY_SHUFFLE_SHOW = "shuffle_show"
        const val KEY_SHUFFLE_SEED = "shuffle_seed"
        const val KEY_KEEP_SKIPPED = "keep_playing_skipped"
        const val KEY_FULL_COVER = "full_cover"
        const val KEY_KEEP_PLAYED = "keep_played"
        const val KEY_KEEP_DOWNLOADS = "keep_downloads"
    }
}

/** A show marked Not interested, as Settings lists it. */
data class HiddenShow(val title: String, val artworkUrl: String)

/** Settings › Appearance › Haptics' strength (2.6.5). */
enum class HapticStrength { SOFT, MEDIUM, STRONG }
