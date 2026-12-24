package com.glasscast.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * More of Jonathan's own drawings (2.7), measured off his sheet and set down
 * on the 24dp grid: round-ended lines at the weight of the rest of the set.
 * Where one takes the place of a symbol the app already asked for by name,
 * [named] says so, and every screen has it ([MaterialGlyphs.named]).
 */
object OwnGlyphs {

    /** A way out of the app: the box and the arrow leaving it. */
    val ExternalLink: ImageVector by lazy {
        drawing(
            "ExternalLink",
            Line(2f, "M10.19,4.62 L7.31,4.62 C4.94,4.62 3.75,5.81 3.75,8.19 L3.75,16.62 C3.75,19 4.94,20.19 7.31,20.19 L15.75,20.19 C18.12,20.19 19.31,19 19.31,16.62 L19.31,13.81"),
            Line(2f, "M14.25,3.75 L20.25,3.75 L20.25,9.69"),
            Line(2f, "M10.19,13.81 L20.25,3.75")
        )
    }

    /** What has been listened to: the clock's arrow round a voice. */
    val ListeningHistory: ImageVector by lazy {
        drawing(
            "ListeningHistory",
            Line(2f, "M3.38,12 A8.62,8.62 0 1 0 4.56,7.62"),
            Line(2f, "M5.38,3.69 L4.56,7.62 L8.5,8.38"),
            Line(2f, "M8.94,11.69 L8.94,13.62"),
            Line(2f, "M12.44,8.38 L12.44,15.69"),
            Line(2f, "M15.94,10.25 L15.94,13.88")
        )
    }

    /** Finding shows: a voice under the glass. (Looking for something in what is already here, a library or a transcript, has the plain one.) */
    val SearchPodcasts: ImageVector by lazy {
        drawing(
            "SearchPodcasts",
            Line(2f, "M17.91,10.59 A7.31,7.31 0 1 0 3.28,10.59 A7.31,7.31 0 1 0 17.91,10.59Z"),
            Line(2f, "M15.78,15.78 L20.72,20.69"),
            Line(2f, "M7.34,9.44 L7.34,11.81"),
            Line(2f, "M10.62,7.38 L10.62,13.81"),
            Line(2f, "M13.91,9.44 L13.91,11.81")
        )
    }

    /** Again. Its circle is in the very middle, so that it spins without a wobble. */
    val Refresh: ImageVector by lazy {
        drawing(
            "Refresh",
            Line(2f, "M20.06,13.88 A8.22,8.22 0 1 1 19.47,8.44"),
            Line(2f, "M19.47,3.81 L19.47,8.44 L14.88,8.44")
        )
    }

    /** The ones that are ticked off, struck out. */
    val HidePlayed: ImageVector by lazy {
        drawing(
            "HidePlayed",
            Line(1.78f, "M6.75,3.81 L19.19,20.19"),
            Line(1.56f, "M2.42,8.31 L3.78,9.75 L6.25,7.42"),
            Line(1.56f, "M2.42,15.58 L3.78,17 L6.36,14.53"),
            Shape("M12.36,6.92 L21.03,6.92 A1,1 0 0 1 21.03,8.92 L13.69,8.92 C13.42,8.92 13.19,8.81 13.03,8.58 L12.08,7.42 C11.92,7.19 12.03,6.92 12.36,6.92Z"),
            Shape("M9.14,14.58 L12.31,14.58 C12.58,14.58 12.75,14.69 12.92,14.86 L13.78,16.08 C13.94,16.31 13.81,16.58 13.53,16.58 L9.14,16.58 A1,1 0 0 1 9.14,14.58Z"),
            Shape("M17.97,14.58 L21.36,14.58 A1,1 0 0 1 21.36,16.58 L19.31,16.58 C19.03,16.58 18.81,16.47 18.64,16.25 L17.69,15.08 C17.53,14.86 17.64,14.58 17.97,14.58Z")
        )
    }

    /** A page of lines. */
    val Transcript: ImageVector by lazy {
        drawing(
            "Transcript",
            Shape("M7.47,3.28 L16.5,3.28 C19.38,3.28 20.69,4.59 20.69,7.47 L20.69,16.5 C20.69,19.38 19.38,20.69 16.5,20.69 L7.47,20.69 C4.59,20.69 3.28,19.38 3.28,16.5 L3.28,7.47 C3.28,4.59 4.59,3.28 7.47,3.28ZM7.39,7.38 L16.11,7.38 A0.92,0.92 0 0 1 16.11,9.22 L7.39,9.22 A0.92,0.92 0 0 1 7.39,7.38ZM7.39,11.31 L16.11,11.31 A0.92,0.92 0 0 1 16.11,13.16 L7.39,13.16 A0.92,0.92 0 0 1 7.39,11.31ZM7.39,15.25 L12.92,15.25 A0.92,0.92 0 0 1 12.92,17.09 L7.39,17.09 A0.92,0.92 0 0 1 7.39,15.25Z", cut = true)
        )
    }

    /** The same page being written. */
    val Transcribe: ImageVector by lazy {
        drawing(
            "Transcribe",
            Shape("M7.49,3.28 L13.97,3.28 C14.44,3.28 14.72,3.73 14.56,4.22 C13.97,5.88 14.78,7.48 16.28,7.96 C16.84,8.14 17.08,8.4 17.31,9.02 C17.6,9.79 17.97,10.25 18.47,10.56 C18.69,10.71 18.92,10.77 19.25,10.77 L20.04,10.77 C20.46,10.77 20.7,11.01 20.7,11.44 L20.7,16.49 C20.7,19.37 19.39,20.68 16.51,20.68 L7.49,20.68 C4.61,20.68 3.3,19.37 3.3,16.49 L3.3,7.47 C3.3,4.59 4.61,3.28 7.49,3.28ZM7.39,7.39 L12.67,7.39 A0.92,0.92 0 0 1 12.67,9.23 L7.39,9.23 A0.92,0.92 0 0 1 7.39,7.39ZM7.39,11.33 L16.8,11.33 A0.92,0.92 0 0 1 16.8,13.17 L7.39,13.17 A0.92,0.92 0 0 1 7.39,11.33ZM7.39,15.27 L13.61,15.27 A0.92,0.92 0 0 1 13.61,17.12 L7.39,17.12 A0.92,0.92 0 0 1 7.39,15.27Z", cut = true),
            Shape("M18.55,2.78 C18.75,1.76 19.5,1.76 19.7,2.78 C20.01,3.6 20.91,4.5 21.74,4.81 C22.75,5.01 22.75,5.77 21.74,5.96 C20.91,6.28 20.01,7.18 19.7,8 C19.5,9.02 18.75,9.02 18.55,8 C18.24,7.18 17.34,6.28 16.51,5.96 C15.5,5.77 15.5,5.01 16.51,4.81 C17.34,4.5 18.24,3.6 18.55,2.78Z")
        )
    }

    /** Up Next: what's playing, on top of the pile of what comes after it. */
    val UpNext: ImageVector by lazy {
        drawing(
            "UpNext",
            Shape("M4.12 2.3H15.82a3.03 3.03 0 0 1 3.03 3.03V10.35a3.03 3.03 0 0 1 -3.03 3.03H4.12a3.03 3.03 0 0 1 -3.03 -3.03V5.33a3.03 3.03 0 0 1 3.03 -3.03ZM5.825 6.856a0.965 0.965 0 0 1 1.93 0L7.755 8.824a0.965 0.965 0 0 1 -1.93 0ZM9.005 5.385a0.965 0.965 0 0 1 1.93 0L10.935 10.295a0.965 0.965 0 0 1 -1.93 0ZM12.185 6.308a0.965 0.965 0 0 1 1.93 0L14.115 9.372a0.965 0.965 0 0 1 -1.93 0Z", cut = true),
            Shape("M21.05 5.28C22.22 5.72 22.92 6.81 22.92 8.33V14.14C22.92 16.14 21.58 17.46 19.51 17.46H7.1C5.67 17.46 4.49 16.73 4.02 15.56C3.88 15.21 4.09 14.98 4.46 14.98H17.19C19.31 14.98 20.48 13.68 20.48 11.72V5.69Q20.48 5.06 21.05 5.28Z"),
            Shape("M7.82 19.03H19.44C20.43 19.03 21.03 18.82 21.75 18.56Q22.6 18.25 22.31 19.07C21.88 20.58 20.74 21.51 18.83 21.51H10.42C8.92 21.51 7.89 20.77 7.41 19.61Q7.17 19.03 7.82 19.03Z")
        )
    }

    /** How it sounds: its speed, and what's skipped and lifted. */
    val Pulse: ImageVector by lazy {
        drawing(
            "Pulse",
            Shape("M1.41 9.765a1.49 1.49 0 0 1 2.98 0L4.39 14.235a1.49 1.49 0 0 1 -2.98 0Z"),
            Shape("M5.96 4.76a1.49 1.49 0 0 1 2.98 0L8.94 19.24a1.49 1.49 0 0 1 -2.98 0Z"),
            Shape("M10.51 8.43a1.49 1.49 0 0 1 2.98 0L13.49 15.57a1.49 1.49 0 0 1 -2.98 0Z"),
            Shape("M15.06 6.94a1.49 1.49 0 0 1 2.98 0L18.04 17.06a1.49 1.49 0 0 1 -2.98 0Z"),
            Shape("M19.61 10.54a1.49 1.49 0 0 1 2.98 0L22.59 13.46a1.49 1.49 0 0 1 -2.98 0Z")
        )
    }

    /** Copy: a page, and a line past its corner for the one behind it, turning with the page's own radius. */
    val Copy: ImageVector by lazy {
        drawing(
            "Copy",
            Shape("M10.65 2.375L16.7 2.375A3.675 3.675 0 0 1 20.375 6.05L20.375 14.6A3.675 3.675 0 0 1 16.7 18.275L10.65 18.275A3.675 3.675 0 0 1 6.975 14.6L6.975 6.05A3.675 3.675 0 0 1 10.65 2.375Z"),
            Line(2.05f, "M4.65 7.4L4.65 16.925A3.675 3.675 0 0 0 8.325 20.6L15.35 20.6")
        )
    }

    /** The one drawn in place of the symbol called [key], if there is one. */
    fun named(key: String): ImageVector? = when (key) {
        "OpenInNew" -> ExternalLink
        "History" -> ListeningHistory
        "Refresh" -> Refresh
        "Transcript", "Subtitles" -> Transcript
        "PlaylistPlay" -> UpNext
        "ContentCopy" -> Copy
        else -> null
    }

    private sealed interface Part { val data: String }
    private class Line(val width: Float, override val data: String) : Part
    /** Filled; with [cut], what's drawn inside it is cut out of it. */
    private class Shape(override val data: String, val cut: Boolean = false) : Part

    private fun drawing(name: String, vararg parts: Part): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        val ink = SolidColor(Color.Black)
        parts.forEach { p ->
            when (p) {
                is Line -> addPath(addPathNodes(p.data), stroke = ink, strokeLineWidth = p.width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
                is Shape -> addPath(addPathNodes(p.data), pathFillType = if (p.cut) PathFillType.EvenOdd else PathFillType.NonZero, fill = ink)
            }
        }
    }.build()
}
