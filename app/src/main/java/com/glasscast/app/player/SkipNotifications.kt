package com.glasscast.app.player

import android.content.Context
import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList

/**
 * The media notification's own buttons (2.4), where they're what's drawn:
 * Android 12 and older, and phones whose own panels read the notification
 * rather than the session. Back, play or pause, forward, all three in the
 * small view too: the same row the system's controls show from Android 13
 * on (see CarButtons). Media3's own row would put play first and the two
 * skips after it.
 *
 * Only for the phone's two buttons; anything else (a car's layout) is
 * Media3's row as it always was.
 */
internal class SkipNotifications(context: Context) : DefaultMediaNotificationProvider(context) {

    override fun getMediaButtons(
        session: MediaSession,
        playerCommands: Player.Commands,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        showPauseButton: Boolean
    ): ImmutableList<CommandButton> {
        val row = super.getMediaButtons(session, playerCommands, mediaButtonPreferences, showPauseButton)
        if (mediaButtonPreferences.size != 2) return row
        val back = mediaButtonPreferences.firstOrNull { it.sessionCommand?.customAction == CarButtons.SKIP_BACK.customAction }
        val forward = mediaButtonPreferences.firstOrNull { it.sessionCommand?.customAction == CarButtons.SKIP_FORWARD.customAction }
        val play = row.firstOrNull { it.playerCommand == Player.COMMAND_PLAY_PAUSE }
        if (back == null || forward == null || play == null) return row
        return ImmutableList.of(inSmallView(back, 0), inSmallView(play, 1), inSmallView(forward, 2))
    }

    /** The same button, at [index] in the notification's small view. */
    private fun inSmallView(button: CommandButton, index: Int): CommandButton {
        val extras = Bundle(button.extras).apply {
            putInt(DefaultMediaNotificationProvider.COMMAND_KEY_COMPACT_VIEW_INDEX, index)
        }
        val builder = CommandButton.Builder(button.icon)
            .setDisplayName(button.displayName)
            .setEnabled(button.isEnabled)
            .setExtras(extras)
        val command = button.sessionCommand
        if (command != null) builder.setSessionCommand(command) else builder.setPlayerCommand(button.playerCommand)
        return builder.build()
    }
}
