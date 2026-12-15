package com.glasscast.app.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.DefaultRenderersFactory
import android.content.Context
import com.google.android.gms.cast.framework.CastContext
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.AdBreak
import com.glasscast.app.data.keepPlayingLine
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import com.glasscast.app.GlassCastActivity
import androidx.media3.session.MediaLibraryService
import androidx.media3.common.MediaItem
import com.glasscast.app.data.usable

/**
 * Single ExoPlayer behind a MediaSession, so playback survives the Activity and
 * the lock screen controls come for free.
 *
 * Milestone 1 plays one episode at a time. The queue in milestone 3 becomes an
 * ExoPlayer playlist on this same player instance rather than anything new.
 *
 * The sleep timer will live here too (lesson 6) — a timer in the Activity dies
 * when the screen locks, which is exactly when someone using one has fallen
 * asleep. It arrives in milestone 4 with the shake-to-restart detector.
 */
class PlaybackService : MediaLibraryService() {

    private val effectsScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
    )
    private var voiceBoost: VoiceBoost? = null

    /** Whichever player the session is driving right now: local or Cast. */
    private var player: Player? = null
    private var localPlayer: ExoPlayer? = null
    private var castPlayer: CastPlayer? = null
    private var session: MediaLibraryService.MediaLibrarySession? = null

    /** Guards against writing a position back before the item is actually prepared. */
    private var lastSavedPositionMs = 0L
    /** When a position was last written to the show's file (elapsedRealtime; see savePosition). */
    private var lastWrittenAt = 0L

    private var shakeDetector: ShakeDetector? = null
    private var shakeWindowOpen = false

    private val carButtons = CarButtons {
        (application as GlassCastApp).settings.skipSeconds.value
    }

    /** The browse tree for the car, and the session's callback (see AutoLibrary). */
    private var library: AutoLibrary? = null

    private companion object {
        const val FADE_MS = 15_000L
        /**
         * Skip silence tuned for speech, between ExoPlayer's music-oriented
         * defaults (0.1s / 20% kept / threshold 1024 — choppy on quiet
         * speakers) and 1.2's (0.3s / 40% / 512 — too gentle):
         *  - pauses over 0.2s are trimmed;
         *  - 30% of each is kept, never more than 1s;
         *  - threshold 768, so soft words still aren't counted as silence.
         */
        fun speechSilenceSkipper() = SilenceSkippingAudioProcessor(
            /* minimumSilenceDurationUs = */ 200_000L,
            /* silenceRetentionRatio = */ 0.3f,
            /* maxSilenceToKeepDurationUs = */ 1_000_000L,
            /* minVolumeToKeepPercentageWhenMuting = */ 10,
            /* silenceThresholdLevel = */ 768.toShort()
        )

        /** +7dB with limiting: noticeable on quiet voices, never harsh. */
        const val VOICE_BOOST_MB = 700
        const val SHAKE_GRACE_MS = 120_000L
    }

    override fun onCreate() {
        super.onCreate()
        // Back, play, forward in the notification's own row (see SkipNotifications).
        setMediaNotificationProvider(SkipNotifications(this))

        // The audio pipeline with one addition: a pass-through tap that
        // measures the voice's loudness for the wave (see VoiceLevel). It sits
        // ahead of skip-silence and speed, which ExoPlayer's chain still adds.
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessorChain(
                    DefaultAudioSink.DefaultAudioProcessorChain(
                        arrayOf<AudioProcessor>(TeeAudioProcessor(VoiceLevel)),
                        speechSilenceSkipper(),
                        SonicAudioProcessor()
                    )
                )
                .build()
        }

        /*
         * Buffering for long talk, mostly heard with the screen off. ExoPlayer's
         * default keeps 50 seconds ahead and tops it up as it plays, so a
         * streamed episode kept the network awake from start to end. Here it
         * fetches up to ten minutes in one go and lets the radio rest until
         * there's under a minute left, then does it again. ExoPlayer's own cap
         * for audio (about 13MB) still bounds the memory it takes, so a high
         * bitrate just holds fewer minutes. Downloads play from the phone and
         * aren't affected.
         */
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                60_000,
                10 * 60_000,
                DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
                DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
            )
            .build()

        val exo = ExoPlayer.Builder(this, renderers)
            .setLoadControl(loadControl)
            // Streams pass through the stream cache (2.5), so the next episode
            // can be fetched ahead and what's heard isn't fetched twice.
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(PlayerDataSourceFactory(this)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(30_000)
            .setSeekForwardIncrementMs(30_000)
            .build()

        /*
         * Skip silence and voice boost — the two features people switching apps
         * miss. Both follow the settings live, so a toggle in the player takes
         * effect mid-sentence.
         *
         * Skip silence is ExoPlayer's own: it drops the gaps between
         * sentences, and never the speech itself.
         *
         * Voice boost is a speech chain on the player's audio session — low
         * cut, presence lift, three-band compression, limiter; see VoiceBoost.
         * The session id is fixed up front so the effect can attach before
         * the first sound plays.
         */
        // A video podcast (PeerTube, Odysee; 2.5) is played for its sound:
        // the picture isn't decoded at all.
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()

        val audioSession = (getSystemService(AUDIO_SERVICE) as android.media.AudioManager)
            .generateAudioSessionId()
        exo.setAudioSessionId(audioSession)
        voiceBoost = VoiceBoost(audioSession)
        val settings = (application as GlassCastApp).settings
        effectsScope.launch {
            settings.skipSilence.collect { on -> exo.skipSilenceEnabled = on }
        }
        effectsScope.launch {
            settings.voiceBoost.collect { on ->
                voiceBoost?.setEnabled(on)
            }
        }
        // Skip ads: breaks are looked for only while it's on — turning it on
        // mid-episode reads the current one at once.
        effectsScope.launch {
            settings.skipAds.collect { on -> if (on) loadAdBreaks(player?.currentMediaItem?.mediaId) }
        }
        // Breaks found in the background (a download just fingerprinted, or
        // an ad heard again elsewhere) reach the episode that's playing.
        effectsScope.launch {
            (application as GlassCastApp).adPrints.changed.collect { guid ->
                if (settings.skipAds.value && player?.currentMediaItem?.mediaId == guid) loadAdBreaks(guid)
                if (settings.skipIntros.value && player?.currentMediaItem?.mediaId == guid) loadEdges(guid)
            }
        }
        // Skip intros and outros (2.6), the same way.
        effectsScope.launch {
            settings.skipIntros.collect { on -> if (on) loadEdges(player?.currentMediaItem?.mediaId) }
        }

        // A transcript that just arrived for the playing episode (2.5) can name its ad breaks.
        effectsScope.launch {
            val app = application as GlassCastApp
            app.transcripts.made.collect { key ->
                val guid = player?.currentMediaItem?.mediaId ?: return@collect
                val episode = app.feedStore.episodeByGuid(guid) ?: return@collect
                if (settings.skipAds.value && app.transcripts.keyFor(episode) == key) {
                    AdSkipper.forget(guid)
                    loadAdBreaks(guid)
                }
            }
        }

        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                lastAdCheckMs = -1L
                if ((application as GlassCastApp).settings.skipAds.value) loadAdBreaks(mediaItem?.mediaId)
                if ((application as GlassCastApp).settings.skipIntros.value) loadEdges(mediaItem?.mediaId)
                updateWidget()
            }

            // Play/pause as asked, not as heard: a buffering stall shouldn't
            // flip the widget's button back and forth.
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = updateWidget()

            // The car's speed button shows the speed it's at.
            override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) =
                carButtons.refresh()

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) reconcileDuration()
                if (state == Player.STATE_ENDED) {
                    savePosition(force = true)
                    // End-of-episode timer resolves here, so playback speed is
                    // accounted for without any wall-clock arithmetic. A timer
                    // that ends with the episode wins over keep playing.
                    if (SleepTimer.endOfEpisode.value) disarmAndPause() else keepPlayingShow()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    savePosition(force = true)
                    (application as GlassCastApp).stats.pause()
                } else {
                    sampleStats()
                    prepareAhead()
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                savePosition(force = true)
                // A seek or a new episode: listening time starts over from here.
                (application as GlassCastApp).stats.pause()
                if (player?.isPlaying == true) sampleStats()
            }

            // The queue moved on or changed: keep it when the app isn't
            // here to (see keepQueue), and the car's Home and Up Next follow.
            override fun onEvents(eventPlayer: Player, events: Player.Events) {
                if (eventPlayer !== player) return
                if (!events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) return
                keepQueue(eventPlayer, moved = events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION))
                session?.let { library?.queueChanged(it) }
                prepareAhead()
            }
        }
        exo.addListener(listener)

        val activityIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, GlassCastActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE
        )

        // A library session: the same session, plus a browsable library for
        // Android Auto and other media browsers (see AutoLibrary).
        val callback = AutoLibrary(this, effectsScope, carButtons).also { library = it }
        session = MediaLibraryService.MediaLibrarySession.Builder(this, skipping(exo), callback)
            .setSessionActivity(activityIntent)
            // The car's episode actions: Up Next and played (see AutoLibrary).
            .setCommandButtonsForMediaItems(AutoLibrary.itemButtons(this))
            .build()
            .also { carButtons.attach(it) }
        effectsScope.launch {
            settings.skipSeconds.collect {
                carButtons.refresh()
                com.glasscast.app.widget.NowPlayingWidget.refresh(this@PlaybackService)
            }
        }

        player = exo
        localPlayer = exo
        setUpCast(listener)
        shakeDetector = ShakeDetector(this) { onShake() }
        startPositionTicker()
        startSleepTicker()
        startAdTicker()
    }

    /**
     * Cast.
     *
     * A CastPlayer is a Player like any other, so casting is a swap rather than
     * a second code path: when a Cast session starts, the queue, the current
     * episode and its exact position move to the CastPlayer and the session is
     * pointed at it. Every control surface talks to the session — the app, the
     * notification, the lock screen, a watch — so they all keep working without
     * knowing the audio left the phone. When casting ends the same thing runs
     * in reverse, and the phone picks up where the TV stopped.
     *
     * No Play Services, no Cast: CastSupport never calls back, and the phone
     * player simply stays in charge. It calls back on the main thread once the
     * SDK has loaded off it, so the service's start doesn't wait on Cast.
     */
    private fun setUpCast(listener: Player.Listener) {
        CastSupport.whenReady(this) { context ->
            // The service may have ended while Cast was loading.
            if (session != null && castPlayer == null) attachCast(context, listener)
        }
    }

    private fun attachCast(context: CastContext, listener: Player.Listener) {
        val cast = CastPlayer(context, DefaultMediaItemConverter(), 30_000, 30_000)
        cast.addListener(listener)
        cast.setSessionAvailabilityListener(object : SessionAvailabilityListener {
            override fun onCastSessionAvailable() = handOverTo(cast)
            override fun onCastSessionUnavailable() {
                localPlayer?.let { handOverTo(it) }
            }
        })
        castPlayer = cast
        // Already casting when the service started (e.g. the app was reopened).
        if (cast.isCastSessionAvailable) handOverTo(cast)
    }

    private fun handOverTo(target: Player) {
        val current = player ?: return
        if (current === target) return

        // A Cast device can't read this phone's storage: downloaded items go
        // over as their online address instead.
        val items = List(current.mediaItemCount) { current.getMediaItemAt(it) }.map { item ->
            val remote = item.mediaMetadata.extras?.getString(PlayerConnection.REMOTE_URL)
            if (target is CastPlayer && item.localConfiguration?.uri?.scheme == "file" && remote != null) {
                item.buildUpon().setUri(remote).build()
            } else {
                item
            }
        }
        val index = current.currentMediaItemIndex.coerceAtLeast(0)
        val position = current.currentPosition.coerceAtLeast(0L)
        val playWhenReady = current.playWhenReady
        val speed = current.playbackParameters.speed

        savePosition(force = true)
        current.stop()
        current.clearMediaItems()

        if (items.isNotEmpty()) {
            target.setMediaItems(items, index, position)
            target.setPlaybackSpeed(speed)
            target.playWhenReady = playWhenReady
            target.prepare()
        }
        player = target
        session?.player = skipping(target)
    }

    /**
     * The queue, kept when the app isn't connected: a drive with the phone in
     * a pocket, or only the notification. While the app is open its player
     * connection does this (PlayerConnection.syncQueue), and doing it from
     * both sides at once would race: each would drop what it thinks is behind
     * the playhead. So the service steps in only when no controller of the
     * app's own is connected besides the media notification.
     *
     * Same rules as the app's: what's playing is first, and anything the
     * playhead has moved past is dropped. Before 2.0 nothing was kept without
     * the app, so after a drive the app came back to what had played before.
     * Never saves an empty player, which would wipe the queue being restored.
     */
    private fun keepQueue(p: Player, moved: Boolean) {
        if (p.mediaItemCount == 0 || appConnected()) return
        if (moved) {
            val behind = p.currentMediaItemIndex
            if (behind > 0) {
                p.removeMediaItems(0, behind)
                return // The removal comes back here as a timeline change.
            }
        }
        val current = p.currentMediaItemIndex.coerceAtLeast(0)
        val ids = (current until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }
        (application as GlassCastApp).queueStore.save(ids, 0)
    }

    private fun appConnected(): Boolean {
        val s = session ?: return false
        return s.connectedControllers.any { it.packageName == packageName && !s.isMediaNotificationController(it) }
    }

    /** [target] as the session sees it: back and forward follow the skip setting (see SkipPlayer). */
    private fun skipping(target: Player): Player {
        val settings = (application as GlassCastApp).settings
        return SkipPlayer(target) { settings.skipSeconds.value * 1_000L }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibraryService.MediaLibrarySession? = session

    /** The home-screen widget follows the episode and play/pause (see NowPlayingWidget). */
    private fun updateWidget() {
        val p = player ?: return
        com.glasscast.app.widget.NowPlayingWidget.onPlayer(this, p.currentMediaItem?.mediaId, p.playWhenReady)
    }

    /*
     * The last media browser has gone: the car's media app (Android Auto,
     * or a car running Android) has disconnected, so its skip buttons come
     * off the session (CarButtons). Returning true asks for onRebind next
     * time one connects, so this runs again after the next drive; Media3
     * hands out the same browser binder either way.
     */
    override fun onUnbind(intent: Intent?): Boolean {
        if (intent?.action == android.service.media.MediaBrowserService.SERVICE_INTERFACE) {
            carButtons.carGone()
            library?.carGone()
            super.onUnbind(intent)
            return true
        }
        return super.onUnbind(intent)
    }

    /*
     * Back and forward on the system's media controls (2.4, CarButtons and
     * SkipNotifications): the session's own two buttons, in the places of
     * previous and next, with Media3's 15 and 30 second icons. 2.0 had them
     * in the notification and HyperOS showed the glyphs swapped; that round's
     * fix gave each button the other's icon, which was never the problem
     * (Media3's drawables point the right way). Now the order and icons come
     * from Media3's own constants, nothing drawn or swapped by hand.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        // Nothing playing and the task is gone — don't leave a dead notification behind.
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            savePosition(force = true)
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    /** The next episode in Up Next, fetched ahead while this one plays (2.5). */
    private val streamAhead by lazy { StreamAhead(this, effectsScope) }

    private fun prepareAhead() {
        val p = player ?: return
        // Casting: the TV fetches its own.
        if (p !== localPlayer) {
            streamAhead.stop()
            return
        }
        val nextIndex = p.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) {
            streamAhead.stop()
            return
        }
        // Only while something plays: a paused queue isn't fetched on spec.
        if (p.isPlaying) streamAhead.prepare(p.getMediaItemAt(nextIndex).localConfiguration?.uri)
    }

    override fun onDestroy() {
        streamAhead.stop()
        player?.let { com.glasscast.app.widget.NowPlayingWidget.onPlayer(this, it.currentMediaItem?.mediaId, false) }
        effectsScope.cancel()
        runCatching { voiceBoost?.release() }
        voiceBoost = null
        savePosition(force = true)
        // Saves are coalesced a second behind; the service's process may not
        // live that long once it's destroyed, so the final position is written
        // now. A few hundred KB at most — one show's file.
        runCatching {
            kotlinx.coroutines.runBlocking { (application as GlassCastApp).feedStore.flushNow() }
        }
        SleepTimer.cancel()
        shakeDetector?.stop()
        shakeDetector = null
        castPlayer?.setSessionAvailabilityListener(null)
        castPlayer?.release()
        localPlayer?.release()
        carButtons.detach()
        library?.carGone()
        library = null
        session?.release()
        session = null
        player = null
        localPlayer = null
        castPlayer = null
        super.onDestroy()
    }

    /**
     * Lesson 4: MediaMetadataRetriever and itunes:duration both lie often enough
     * to matter, and a zero duration silently breaks the scrubber — the bar never
     * moves and remaining time shows -0:00. Once the item is prepared the player
     * knows the truth, so write it back.
     */
    private fun reconcileDuration() {
        val p = player ?: return
        val guid = p.currentMediaItem?.mediaId ?: return
        val real = p.duration
        if (real <= 0 || real == C.TIME_UNSET) return
        val store = (application as GlassCastApp).feedStore
        val ep = store.episodeByGuid(guid) ?: return
        if (ep.durationMs != real) store.updateEpisode(ep.copy(durationMs = real))
    }

    private fun savePosition(force: Boolean = false) {
        val p = player ?: return
        val guid = p.currentMediaItem?.mediaId ?: return
        val pos = p.currentPosition
        if (pos <= 0) return
        if (!force && kotlin.math.abs(pos - lastSavedPositionMs) < 5_000) return
        lastSavedPositionMs = pos
        val duration = if (p.duration > 0 && p.duration != C.TIME_UNSET) p.duration else 0L
        val app = application as GlassCastApp
        // Every save moves the place in memory, so what's on screen follows
        // it. The show's file (every episode, notes and all) is rewritten on
        // a pause, a seek, the end, the app or service going, and otherwise
        // once a minute while it plays on: rewriting it every five seconds
        // kept the phone busy the whole time a show played with the screen off.
        val now = android.os.SystemClock.elapsedRealtime()
        val write = force || now - lastWrittenAt >= 60_000L
        if (write) lastWrittenAt = now
        app.feedStore.savePosition(guid, pos, duration, persist = write)
        app.history.stamp(guid) { app.feedStore.episodeByGuid(guid) }
    }

    /**
     * The place, every five seconds while playing: in memory each time, on
     * disk once a minute (see savePosition), so a crash or a kill loses at
     * most that.
     */
    private fun startPositionTicker() {
        val handler = android.os.Handler(mainLooper)
        val tick = object : Runnable {
            override fun run() {
                if (player?.isPlaying == true) {
                    savePosition()
                    sampleStats()
                }
                handler.postDelayed(this, 5_000)
            }
        }
        handler.postDelayed(tick, 5_000)
    }

    /** History's listening time (ListenStats): where playback is now. */
    private fun sampleStats() {
        val p = player ?: return
        val guid = p.currentMediaItem?.mediaId ?: return
        val app = application as GlassCastApp
        app.stats.sample(guid, app.feedStore.episodeByGuid(guid)?.feedUrl.orEmpty(), p.currentPosition)
    }

    /**
     * Sleep timer. Runs here rather than in the UI (lesson 6). Fades over the
     * last 15 seconds instead of cutting mid-word — waking up because the audio
     * stopped abruptly defeats the point of the feature.
     */
    private fun startSleepTicker() {
        val handler = android.os.Handler(mainLooper)
        val tick = object : Runnable {
            override fun run() {
                val p = player
                if (p != null) {
                    val remaining = SleepTimer.remainingMs()
                    when {
                        remaining == null -> {
                            // Nothing armed by clock: make sure a canceled fade
                            // didn't leave the volume down.
                            if (!SleepTimer.endOfEpisode.value && p.canSetVolume() && p.volume < 1f) p.volume = 1f
                            if (!SleepTimer.isArmed && !shakeWindowOpen) shakeDetector?.stop()
                        }
                        remaining <= 0L -> disarmAndPause()
                        remaining <= FADE_MS -> if (p.canSetVolume()) p.volume = (remaining.toFloat() / FADE_MS).coerceIn(0f, 1f)
                        else -> {
                            if (p.canSetVolume() && p.volume < 1f) p.volume = 1f
                            if (SleepTimer.shakeEnabled.value) shakeDetector?.start()
                        }
                    }
                }
                handler.postDelayed(this, 250)
            }
        }
        handler.postDelayed(tick, 250)
    }

    private fun disarmAndPause() {
        val p = player ?: return
        p.pause()
        if (p.canSetVolume()) p.volume = 1f
        SleepTimer.cancel()
        savePosition(force = true)

        if (SleepTimer.shakeEnabled.value) {
            // Keep listening for a couple of minutes after the timer fires. The
            // whole point is the moment you realize you're still awake, which is
            // just after the audio stops — not while it's still playing.
            shakeWindowOpen = true
            shakeDetector?.start()
            android.os.Handler(mainLooper).postDelayed({
                if (!SleepTimer.isArmed) {
                    shakeWindowOpen = false
                    shakeDetector?.stop()
                }
            }, SHAKE_GRACE_MS)
        } else {
            shakeDetector?.stop()
        }
    }

    /**
     * Shake means "I'm still awake": re-arm the same duration and pick up where
     * the fade left off.
     *
     * Works during the fade as well as after the pause, so nobody has to wait
     * for silence before reaching for the phone.
     */
    private fun onShake() {
        val p = player ?: return
        shakeWindowOpen = false
        if (p.canSetVolume()) p.volume = 1f
        if (!p.isPlaying) p.play()
        SleepTimer.rearm()
    }

    /** The sleep fade needs player volume; a Cast receiver only has device volume. */
    // ------------------------------------------------------------ skip ads

    /** Where playback was at the last ad check; −1 after a pause or a new episode. */
    private var lastAdCheckMs = -1L

    private fun loadAdBreaks(guid: String?) {
        if (guid.isNullOrEmpty()) return
        effectsScope.launch {
            val app = application as GlassCastApp
            val store = app.feedStore
            store.awaitLoaded()
            val episode = store.episodeByGuid(guid) ?: return@launch
            app.adPrints.awaitLoaded()
            // Downloaded but not fingerprinted yet: to the front of the line.
            if (app.downloads.fileFor(guid) != null && !app.adPrints.analyzed(guid)) {
                com.glasscast.app.background.AdPrintWorker.enqueue(this@PlaybackService, first = guid)
            }
            // A transcript made with the listener's key, or shared by another (2.5), finds ads too:
            // one already on the phone or the show's own, never a fresh ask of the cloud (2.6).
            AdSkipper.load(episode, app.adPrints.breaksFor(guid)) { app.transcripts.load(it, askCloud = false) }
        }
    }

    /** The playing episode's intro and outro (2.6), from its fingerprint; a downloaded one not done yet goes first. */
    private fun loadEdges(guid: String?) {
        if (guid.isNullOrEmpty()) return
        effectsScope.launch {
            val app = application as GlassCastApp
            app.adPrints.awaitLoaded()
            if (app.downloads.fileFor(guid) != null && !app.adPrints.analyzed(guid)) {
                com.glasscast.app.background.AdPrintWorker.enqueue(this@PlaybackService, first = guid)
            }
            AdSkipper.setEdges(guid, app.adPrints.edgesFor(guid))
        }
    }

    private fun startAdTicker() {
        val handler = android.os.Handler(mainLooper)
        val tick = object : Runnable {
            override fun run() {
                checkAdBreak()
                handler.postDelayed(this, 500)
            }
        }
        handler.postDelayed(tick, 500)
    }

    /**
     * Skips a break that playback runs into — from before its start into it.
     * A break you land in by seeking, or were paused in, plays: you went
     * there on purpose. A jump bigger than half a second of playback at 2×
     * can explain is a seek, and just moves the reference point.
     */
    private fun checkAdBreak() {
        val p = player ?: return
        if (!p.isPlaying) {
            lastAdCheckMs = -1L
            return
        }
        val pos = p.currentPosition
        val prev = lastAdCheckMs
        lastAdCheckMs = pos
        val guid = p.currentMediaItem?.mediaId ?: return
        val settings = (application as GlassCastApp).settings
        val skipAds = settings.skipAds.value
        val skipIntros = settings.skipIntros.value
        if (!skipAds && !skipIntros) return
        val length = p.duration
        // Ad breaks, and (2.6) the show's intro and outro: skipped alike.
        val breaks = ArrayList<Pair<AdBreak, AdSkipper.Kind>>()
        if (skipAds) {
            val (forGuid, found) = AdSkipper.breaks.value
            if (forGuid == guid) found.usable(length).forEach { breaks += it to AdSkipper.Kind.AD }
        }
        if (skipIntros) {
            val (forGuid, found) = AdSkipper.edges.value
            if (forGuid == guid) found.usable(length).forEach {
                breaks += it to if (length > 0 && it.startMs > length / 2) AdSkipper.Kind.OUTRO else AdSkipper.Kind.INTRO
            }
        }
        if (breaks.isEmpty()) return
        if (prev >= 0 && (pos < prev - 250 || pos - prev > 2_500)) return
        val (hit, kind) = breaks.firstOrNull { (b, _) ->
            pos >= b.startMs && pos < b.endMs - 500 &&
                (if (prev >= 0) prev <= b.startMs + 1_500 else pos <= b.startMs + 1_500) &&
                // Undo asked to hear this one.
                !AdSkipper.isAllowed(guid, b.startMs)
        } ?: return
        p.seekTo(hit.endMs)
        lastAdCheckMs = hit.endMs
        AdSkipper.announceSkip(guid, hit.startMs, kind)
    }

    /**
     * Keep playing (2.3): Up Next has run out, so the show goes on. The next
     * episode after the one that ended (the next one out, or if it was the
     * newest, the newest one before it that hasn't been played), or with
     * shuffle any unplayed one. It joins the queue and plays from where it
     * was left, so the app's Up Next and the car see it like any other.
     */
    private fun keepPlayingShow() {
        val app = application as GlassCastApp
        if (!app.settings.keepPlaying.value) return
        val p = player ?: return
        val guid = p.currentMediaItem?.mediaId ?: return
        val store = app.feedStore
        val ended = store.episodeByGuid(guid) ?: return
        // The head of the same line Up Next shows.
        val next = keepPlayingLine(
            episodes = store.episodesFor(ended.feedUrl),
            anchor = ended,
            exclude = app.settings.keepSkipped.value.toHashSet(),
            shuffle = app.settings.shuffleShow.value,
            seed = app.settings.shuffleSeed.value
        ).firstOrNull() ?: return
        val feed = store.feeds.value.firstOrNull { it.url == ended.feedUrl }
        p.addMediaItem(EpisodeItems.playable(next, feed, app.downloads))
        p.seekTo(p.mediaItemCount - 1, if (next.effectivelyPlayed) 0L else next.positionMs)
        p.playWhenReady = true
    }

    private fun Player.canSetVolume() = isCommandAvailable(Player.COMMAND_SET_VOLUME)
}
