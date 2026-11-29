package com.glasscast.app.player

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import com.glasscast.app.ui.tr

/**
 * Back and forward on every system control (2.4): the phone's media
 * controls (the notification, the lock screen, quick settings), a car, and
 * the notification's own buttons on Android 12 and older.
 *
 * The system draws those controls from its own copy of the session: play
 * or pause, with previous and next on either side, or, where the session
 * offers no previous or next, its first two buttons of its own in those
 * places. So on the phone, the session offers that copy no previous or next
 * (the app's own player keeps both) and back and forward are its two
 * buttons, in that order: back on the left of play, forward on the right.
 * The copy follows the media notification's controller, so that's whose
 * commands are set here (Media3 1.5.1, MediaSessionImpl.onConnectOnHandler).
 *
 * The icons are Media3's own for 15 and 30 seconds (ICON_SKIP_BACK_15 and
 * so on), which point the way they go: rendered from Media3 1.5.1's
 * drawables, back turns counter-clockwise and forward clockwise. 2.0 once
 * gave each button the other's icon, on a reading of the drawables that had
 * them backwards; they never were. That was a lead to nothing, and it's why
 * this uses the icon constants and never a drawable by name.
 *
 * In a car, previous and next keep their places: while a car's media app is
 * connected the session offers both again, reserves their slots, and back,
 * forward and speed sit beside them. Connections are counted from the car's
 * side: a car app connecting turns that on, and the last media browser
 * unbinding from the service turns it off ([PlaybackService.onUnbind]).
 * Media3 doesn't report a browser disconnecting, and drops idle car
 * controllers after five minutes, so its own callbacks can't be used for
 * the "off" half.
 */
internal class CarButtons(private val skipSeconds: () -> Int) {

    private val main = Handler(Looper.getMainLooper())
    private var session: MediaSession? = null
    private var connected = false

    fun attach(session: MediaSession) {
        this.session = session
        apply()
    }

    fun detach() {
        main.removeCallbacksAndMessages(null)
        session = null
        connected = false
    }

    /** From onConnect, before the controller is connected: applied just after. */
    fun carConnected() {
        if (connected) return
        connected = true
        main.post { apply() }
    }

    fun carGone() {
        if (!connected) return
        connected = false
        main.post { apply() }
    }

    /** Re-labels the buttons when the skip setting changes. */
    fun refresh() {
        apply()
    }

    private fun apply() {
        val s = session ?: return
        s.setSessionExtras(if (connected) reserved() else Bundle.EMPTY)
        s.setCustomLayout(row())
        // The system's copy of the session follows the notification's controller.
        s.mediaNotificationControllerInfo?.let { s.setAvailableCommands(it, sessionCommands(), playerCommands()) }
    }

    /** The session's own buttons, in order: back and forward on the phone; speed, back and forward in a car. */
    fun row(): List<CommandButton> = if (connected) listOf(speedButton(), backButton(), forwardButton()) else listOf(backButton(), forwardButton())

    /**
     * What the media notification's controller may do, which is what the
     * system's controls offer: everything, less previous and next on the
     * phone, so back and forward take their places.
     */
    fun playerCommands(): Player.Commands =
        if (connected) {
            MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
        } else {
            MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                .removeAll(
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
                )
                .build()
        }

    private fun reserved() = Bundle().apply {
        putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV, true)
        putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT, true)
    }

    private fun backButton(): CommandButton {
        val seconds = skipSeconds()
        return CommandButton.Builder(if (seconds <= 15) CommandButton.ICON_SKIP_BACK_15 else CommandButton.ICON_SKIP_BACK_30)
            .setSessionCommand(SKIP_BACK)
            .setDisplayName(tr("Back {0} seconds", seconds))
            .build()
    }

    private fun forwardButton(): CommandButton {
        val seconds = skipSeconds()
        return CommandButton.Builder(if (seconds <= 15) CommandButton.ICON_SKIP_FORWARD_15 else CommandButton.ICON_SKIP_FORWARD_30)
            .setSessionCommand(SKIP_FORWARD)
            .setDisplayName(tr("Forward {0} seconds", seconds))
            .build()
    }

    // Speed, tapped round the app's presets; its icon shows the speed it's
    // at (Auto shows it beside the skips, or in the overflow).
    private fun speedButton(): CommandButton {
        val speed = session?.player?.playbackParameters?.speed ?: 1f
        return CommandButton.Builder(speedIcon(speed))
            .setSessionCommand(SPEED)
            .setDisplayName(tr("Speed {0}", com.glasscast.app.ui.formatSpeed(speed)))
            .build()
    }

    companion object {
        val SKIP_BACK = SessionCommand("com.glasscast.app.SKIP_BACK", Bundle.EMPTY)
        val SKIP_FORWARD = SessionCommand("com.glasscast.app.SKIP_FORWARD", Bundle.EMPTY)
        val SPEED = SessionCommand("com.glasscast.app.SPEED", Bundle.EMPTY)

        /**
         * What every controller may ask of the session besides the player's
         * own commands: the skips and speed, and the car's episode actions.
         */
        fun sessionCommands(): SessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
            .add(SKIP_BACK)
            .add(SKIP_FORWARD)
            .add(SPEED)
            .apply { AutoLibrary.ITEM_ACTIONS.forEach { add(SessionCommand(it, Bundle.EMPTY)) } }
            .build()

        /** The speeds the car's button steps through: the speed panel's presets, in order. */
        private val SPEEDS = floatArrayOf(0.8f, 1f, 1.2f, 1.5f, 1.8f, 2f)

        /** The speed after [now]: the next preset up, round to the slowest after the fastest. */
        fun nextSpeed(now: Float): Float = SPEEDS.firstOrNull { it > now + 0.01f } ?: SPEEDS.first()

        private fun speedIcon(speed: Float): Int = when {
            kotlin.math.abs(speed - 0.8f) < 0.01f -> CommandButton.ICON_PLAYBACK_SPEED_0_8
            kotlin.math.abs(speed - 1f) < 0.01f -> CommandButton.ICON_PLAYBACK_SPEED_1_0
            kotlin.math.abs(speed - 1.2f) < 0.01f -> CommandButton.ICON_PLAYBACK_SPEED_1_2
            kotlin.math.abs(speed - 1.5f) < 0.01f -> CommandButton.ICON_PLAYBACK_SPEED_1_5
            kotlin.math.abs(speed - 1.8f) < 0.01f -> CommandButton.ICON_PLAYBACK_SPEED_1_8
            kotlin.math.abs(speed - 2f) < 0.01f -> CommandButton.ICON_PLAYBACK_SPEED_2_0
            else -> CommandButton.ICON_PLAYBACK_SPEED
        }
    }
}
