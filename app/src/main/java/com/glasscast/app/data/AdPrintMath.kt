package com.glasscast.app.data

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

/*
 * Skip ads by repetition (2.2): the math, with nothing Android in it, so it
 * can be run and checked on its own.
 *
 * An inserted ad is the same recording played again and again: in other
 * episodes of the show, and in other shows on the same network. So an
 * episode's audio is reduced to a fingerprint, the way song recognition
 * does it: the strongest frequency in each of a few bands, sixteen times a
 * second, and pairs of those peaks turned into numbers ("this pitch, then
 * that pitch, this long after"). Two copies of the same recording share
 * most of those numbers at the same spacing, even re-encoded at another
 * bitrate, so stretches of one episode that line up with stretches of
 * another are found by counting shared numbers at a constant offset.
 *
 * Which repeats are ads, and which are the show's own theme, is AdRules.
 */

/**
 * One recording's fingerprint: (hash, frame) pairs sorted by hash, then
 * frame. A frame is [FRAME_MS] of audio.
 */
class AudioPrint(val hashes: IntArray, val times: IntArray, val frames: Int) {

    val size: Int get() = hashes.size

    /** The part from [from] to [to] (frames), with times counted from [from], sorted by hash. */
    fun slice(from: Int, to: Int): AudioPrint {
        var n = 0
        for (i in 0 until size) if (times[i] in from..to) n++
        val h = IntArray(n)
        val t = IntArray(n)
        var j = 0
        for (i in 0 until size) {
            if (times[i] in from..to) {
                h[j] = hashes[i]
                t[j] = times[i] - from
                j++
            }
        }
        return AudioPrint(h, t, to - from + 1)
    }

    fun write(file: File) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".part")
        DataOutputStream(BufferedOutputStream(tmp.outputStream(), 1 shl 16)).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(frames)
            out.writeInt(size)
            for (i in 0 until size) {
                out.writeInt(hashes[i])
                out.writeInt(times[i])
            }
        }
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        const val RATE = 8_000
        const val WINDOW = 1_024
        const val HOP = 512
        /** One frame: HOP samples at RATE. */
        const val FRAME_MS = 64L
        private const val MAGIC = 0x47435031 // "GCP1"

        fun read(file: File): AudioPrint? = runCatching {
            DataInputStream(BufferedInputStream(file.inputStream(), 1 shl 16)).use { input ->
                if (input.readInt() != MAGIC) return null
                val frames = input.readInt()
                val n = input.readInt()
                val h = IntArray(n)
                val t = IntArray(n)
                for (i in 0 until n) {
                    h[i] = input.readInt()
                    t[i] = input.readInt()
                }
                AudioPrint(h, t, frames)
            }
        }.getOrNull()

        /** Sorts (hash, time) pairs by hash, then time. */
        fun sorted(hashes: IntArray, times: IntArray, n: Int, frames: Int): AudioPrint {
            val packed = LongArray(n) { (hashes[it].toLong() shl 32) or (times[it].toLong() and 0xFFFFFFFFL) }
            packed.sort()
            return AudioPrint(
                IntArray(n) { (packed[it] ushr 32).toInt() },
                IntArray(n) { packed[it].toInt() },
                frames
            )
        }
    }
}

/**
 * Turns audio of any rate and channel count into the mono 8 kHz that
 * [PrintBuilder] reads: channels averaged, then each output sample the mean
 * of the input samples it covers (a box filter, enough against aliasing for
 * finding peaks).
 */
class MonoResampler(private val sourceRate: Int, private val sink: (FloatArray, Int) -> Unit) {
    private val step = sourceRate.toDouble() / AudioPrint.RATE
    private var boundary = step
    private var position = 0.0
    private var acc = 0f
    private var count = 0
    private val out = FloatArray(4_096)
    private var outCount = 0

    /** Input samples so far, per channel. */
    var sourceFrames = 0L
        private set

    /** Interleaved 16-bit samples, [channels] to a frame. */
    fun feedShorts(data: ShortArray, length: Int, channels: Int) {
        val ch = channels.coerceAtLeast(1)
        var i = 0
        while (i + ch <= length) {
            var sum = 0f
            for (c in 0 until ch) sum += data[i + c]
            push(sum / (ch * 32_768f))
            i += ch
        }
    }

    /** Interleaved float samples in -1..1. */
    fun feedFloats(data: FloatArray, length: Int, channels: Int) {
        val ch = channels.coerceAtLeast(1)
        var i = 0
        while (i + ch <= length) {
            var sum = 0f
            for (c in 0 until ch) sum += data[i + c]
            push(sum / ch)
            i += ch
        }
    }

    private fun push(sample: Float) {
        sourceFrames++
        acc += sample
        count++
        position += 1.0
        if (position >= boundary) {
            out[outCount++] = acc / count
            acc = 0f
            count = 0
            boundary += step
            if (outCount == out.size) flush()
        }
    }

    fun flush() {
        if (outCount > 0) sink(out, outCount)
        outCount = 0
    }
}

/**
 * Builds an [AudioPrint] from mono [AudioPrint.RATE] audio, fed in pieces.
 *
 * Every [AudioPrint.HOP] samples, a Hann-windowed FFT of the last
 * [AudioPrint.WINDOW]: in each of six octave bands (62 Hz to 4 kHz) the
 * loudest bin, and of those the (up to) two above the frame's average are
 * peaks. Silence has none. Each peak is then paired with the next two peaks
 * 3 to 24 frames later, and a pair is one hash: the first peak's bin (9
 * bits), the step to the second's (10 bits) and the frames between (5 bits).
 */
class PrintBuilder {

    private val window = FloatArray(AudioPrint.WINDOW) { 0.5f - 0.5f * cos(2.0 * PI * it / (AudioPrint.WINDOW - 1)).toFloat() }
    private val buffer = FloatArray(AudioPrint.WINDOW)
    private var filled = 0
    private var frame = 0
    private val re = FloatArray(AudioPrint.WINDOW)
    private val im = FloatArray(AudioPrint.WINDOW)
    private val fft = Fft(AudioPrint.WINDOW)
    private val power = FloatArray(AudioPrint.WINDOW / 2)

    private var peakTimes = IntArray(1 shl 16)
    private var peakBins = IntArray(1 shl 16)
    private var peaks = 0

    fun feed(samples: FloatArray, count: Int) {
        var i = 0
        while (i < count) {
            val take = minOf(count - i, AudioPrint.WINDOW - filled)
            System.arraycopy(samples, i, buffer, filled, take)
            filled += take
            i += take
            if (filled == AudioPrint.WINDOW) {
                analyze()
                // Keep the last WINDOW - HOP samples: frames overlap by half.
                System.arraycopy(buffer, AudioPrint.HOP, buffer, 0, AudioPrint.WINDOW - AudioPrint.HOP)
                filled = AudioPrint.WINDOW - AudioPrint.HOP
                frame++
            }
        }
    }

    private fun analyze() {
        var energy = 0f
        for (k in 0 until AudioPrint.WINDOW) {
            val s = buffer[k]
            energy += s * s
            re[k] = s * window[k]
            im[k] = 0f
        }
        // Below about -60 dBFS: silence, or near enough. No peaks.
        if (energy / AudioPrint.WINDOW < 1e-6f) return
        fft.transform(re, im)
        for (k in power.indices) power[k] = re[k] * re[k] + im[k] * im[k]

        var mean = 0f
        val bandBin = IntArray(BANDS.size - 1)
        val bandLevel = FloatArray(BANDS.size - 1)
        for (b in 0 until BANDS.size - 1) {
            var best = BANDS[b]
            for (k in BANDS[b] until BANDS[b + 1]) if (power[k] > power[best]) best = k
            bandBin[b] = best
            bandLevel[b] = ln(power[best] + 1e-12f)
            mean += bandLevel[b]
        }
        mean /= bandBin.size
        // The two strongest bands above the frame's average.
        var first = -1
        var second = -1
        for (b in bandBin.indices) {
            if (bandLevel[b] < mean) continue
            if (first < 0 || bandLevel[b] > bandLevel[first]) {
                second = first
                first = b
            } else if (second < 0 || bandLevel[b] > bandLevel[second]) {
                second = b
            }
        }
        if (first >= 0) addPeak(bandBin[first])
        if (second >= 0) addPeak(bandBin[second])
    }

    private fun addPeak(bin: Int) {
        if (peaks == peakTimes.size) {
            peakTimes = peakTimes.copyOf(peaks * 2)
            peakBins = peakBins.copyOf(peaks * 2)
        }
        peakTimes[peaks] = frame
        peakBins[peaks] = bin
        peaks++
    }

    /** Frames read so far. */
    val frames: Int get() = frame

    fun finish(): AudioPrint {
        var hashes = IntArray(peaks * FAN_OUT)
        var times = IntArray(peaks * FAN_OUT)
        var n = 0
        for (i in 0 until peaks) {
            val t1 = peakTimes[i]
            val f1 = peakBins[i]
            var paired = 0
            var j = i + 1
            while (j < peaks && paired < FAN_OUT) {
                val dt = peakTimes[j] - t1
                if (dt > MAX_DT) break
                if (dt >= MIN_DT) {
                    val df = peakBins[j] - f1 + 512
                    hashes[n] = ((f1 and 0x1FF) shl 15) or ((df and 0x3FF) shl 5) or (dt and 0x1F)
                    times[n] = t1
                    n++
                    paired++
                }
                j++
            }
        }
        if (n < hashes.size) {
            hashes = hashes.copyOf(n)
            times = times.copyOf(n)
        }
        return AudioPrint.sorted(hashes, times, n, frame)
    }

    private companion object {
        /** Band edges in bins (7.8 Hz each): 62–125, 125–250, … 2–4 kHz. */
        val BANDS = intArrayOf(8, 16, 32, 64, 128, 256, 512)
        const val FAN_OUT = 2
        const val MIN_DT = 3
        const val MAX_DT = 24
    }
}

/** An in-place radix-2 complex FFT of a fixed size. */
private class Fft(private val n: Int) {
    private val cosTable = FloatArray(n / 2) { cos(2.0 * PI * it / n).toFloat() }
    private val sinTable = FloatArray(n / 2) { sin(2.0 * PI * it / n).toFloat() }
    private val reversed = IntArray(n).also { rev ->
        val bits = Integer.numberOfTrailingZeros(n)
        for (i in 0 until n) rev[i] = Integer.reverse(i) ushr (32 - bits)
    }

    fun transform(re: FloatArray, im: FloatArray) {
        for (i in 0 until n) {
            val j = reversed[i]
            if (j > i) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var start = 0
            while (start < n) {
                var k = 0
                for (j in start until start + half) {
                    val wr = cosTable[k]
                    val wi = -sinTable[k]
                    val l = j + half
                    val tr = re[l] * wr - im[l] * wi
                    val ti = re[l] * wi + im[l] * wr
                    re[l] = re[j] - tr
                    im[l] = im[j] - ti
                    re[j] += tr
                    im[j] += ti
                    k += step
                }
                start += size
            }
            size *= 2
        }
    }
}

/** A stretch of one recording that is also in another: frames in this one, and the other's offset. */
data class PrintMatch(val startFrame: Int, val endFrame: Int, val group: Long)

object PrintMatcher {

    /** Frames apart a run may have no shared hashes and still be one run: 3 s. */
    private const val GAP = 47
    /** Shortest and longest repeat worth keeping: 12 s and 3½ minutes. */
    const val MIN_FRAMES = 188
    const val MAX_FRAMES = 3_280
    /** A hash this common on either side (a held note, a hum) says nothing. */
    private const val COMMON = 24
    private const val BIAS = 1L shl 21

    /**
     * Every hash [a] and [b] share, as (group, frame in [a]). The group is
     * [b]'s frame minus [a]'s, biased; for a clip library [b]'s times are
     * clip id << 12 | frame, and the group keeps the clip apart.
     */
    fun pairs(a: AudioPrint, b: AudioPrint, clips: Boolean = false): LongArray {
        var out = LongArray(4_096)
        var n = 0
        var i = 0
        var j = 0
        while (i < a.size && j < b.size) {
            val ha = a.hashes[i]
            val hb = b.hashes[j]
            if (ha < hb) { i++; continue }
            if (hb < ha) { j++; continue }
            var iEnd = i
            while (iEnd < a.size && a.hashes[iEnd] == ha) iEnd++
            var jEnd = j
            while (jEnd < b.size && b.hashes[jEnd] == hb) jEnd++
            if (iEnd - i <= COMMON && jEnd - j <= COMMON) {
                for (x in i until iEnd) {
                    val ta = a.times[x]
                    for (y in j until jEnd) {
                        val tb = b.times[y]
                        val group = if (clips) {
                            ((tb ushr 12).toLong() shl 22) or ((tb and 0xFFF) - ta + BIAS)
                        } else {
                            tb - ta + BIAS
                        }
                        if (n == out.size) out = out.copyOf(n * 2)
                        out[n++] = (group shl 20) or ta.toLong()
                    }
                }
            }
            i = iEnd
            j = jEnd
        }
        return out.copyOf(n)
    }

    /**
     * The runs in [pairs]: for each offset with enough shared hashes (and
     * its neighbors, as peaks wobble a frame), the stretches of [a] where
     * they fall no more than 3 s apart, 12 s to 3½ minutes long, dense enough
     * not to be chance.
     */
    fun runs(pairs: LongArray): List<PrintMatch> {
        if (pairs.isEmpty()) return emptyList()
        pairs.sort()
        // Frames in a by group, for groups with a few hits at least.
        val byGroup = HashMap<Long, IntArray>()
        var s = 0
        while (s < pairs.size) {
            val g = pairs[s] ushr 20
            var e = s
            while (e < pairs.size && (pairs[e] ushr 20) == g) e++
            if (e - s >= 3) byGroup[g] = IntArray(e - s) { (pairs[s + it] and 0xFFFFF).toInt() }
            s = e
        }
        val found = ArrayList<PrintMatch>()
        for ((g, hits) in byGroup) {
            if (hits.size < 12) continue
            // Seeds only at local maxima, so a run isn't found three times.
            val left = byGroup[g - 1]?.size ?: 0
            val right = byGroup[g + 1]?.size ?: 0
            if (left > hits.size || right > hits.size || (right == hits.size && right > 0)) continue
            val frames = (hits + (byGroup[g - 1] ?: IntArray(0)) + (byGroup[g + 1] ?: IntArray(0)))
            frames.sort()
            var start = 0
            for (k in 1..frames.size) {
                if (k == frames.size || frames[k] - frames[k - 1] > GAP) {
                    val first = frames[start]
                    val last = frames[k - 1]
                    val length = last - first + 1
                    val count = k - start
                    if (length in MIN_FRAMES..MAX_FRAMES && count >= maxOf(20, length / 10)) {
                        found += PrintMatch(first, last, g)
                    }
                    start = k
                }
            }
        }
        return found
    }

    /** The clip a library group points at. */
    fun clipOf(group: Long): Int = (group ushr 22).toInt()

    /** How far into the other recording the match sits, in frames, for an episode group. */
    fun offsetOf(group: Long): Int = (group - BIAS).toInt()
}

/**
 * Which repeats are ads (AdPrints keeps the repeats; this decides).
 *
 * A stretch found in another show, or in the library of ads already caught,
 * is an ad: shows don't share audio except what's sold into them. A stretch
 * only in this show's other episodes could be its theme, a recurring bit,
 * or an ad running for a few weeks, so it counts as an ad only when it's
 * in three episodes or more and either (with four or more of the show's
 * episodes to compare) missing from a quarter of them, or (with fewer)
 * away from the first and last minute and a half, where themes play.
 * Unsure means it plays: skipping the show itself is the worse mistake.
 */
object AdRules {

    /** One repeat: where it is in this episode, and where else it was heard. */
    data class Repeat(val startMs: Long, val endMs: Long, val other: String, val otherShow: String) {
        val clip: Boolean get() = otherShow == CLIP_SHOW
    }

    const val CLIP_SHOW = "*"
    private const val EDGE_MS = 90_000L
    private const val JOIN_MS = 2_000L
    const val MIN_AD_MS = 10_000L

    /**
     * This episode's ad breaks (start to end, ms), joined where they touch.
     * [showEpisodes] is how many of this show's episodes have prints to
     * compare against, this one included.
     */
    fun ads(show: String, durationMs: Long, repeats: List<Repeat>, showEpisodes: Int): List<LongRange> {
        val evidence = ArrayList<LongRange>()
        for (r in repeats) {
            if (r.clip || r.otherShow != show) {
                evidence += r.startMs..r.endMs
                continue
            }
            // In how many of this show's episodes: this one, and the others
            // whose repeat covers most of the same stretch.
            val others = repeats.filter { o ->
                !o.clip && o.otherShow == show && overlap(o, r) >= 0.5 * minOf(o.endMs - o.startMs, r.endMs - r.startMs)
            }.map { it.other }.toSet()
            val k = others.size + 1
            if (k < 3) continue
            val n = maxOf(showEpisodes, k)
            val ad = if (n >= 4) k.toFloat() / n < 0.75f
            else r.startMs > EDGE_MS && (durationMs <= 0 || r.endMs < durationMs - EDGE_MS)
            if (ad) evidence += r.startMs..r.endMs
        }
        if (evidence.isEmpty()) return emptyList()
        evidence.sortBy { it.first }
        val joined = ArrayList<LongRange>()
        for (e in evidence) {
            val last = joined.lastOrNull()
            if (last != null && e.first <= last.last + JOIN_MS) {
                joined[joined.lastIndex] = last.first..maxOf(last.last, e.last)
            } else {
                joined += e
            }
        }
        return joined.filter { it.last - it.first >= MIN_AD_MS }
    }

    private fun overlap(a: Repeat, b: Repeat): Long =
        (minOf(a.endMs, b.endMs) - maxOf(a.startMs, b.startMs)).coerceAtLeast(0L)

    // ---------------------------------------------------------- intros and outros (2.6)

    /** An intro starts within this much of the start; an outro ends within this much of the end. */
    private const val EDGE_WINDOW_MS = 180_000L
    /** Longer than this, a repeat at the edge isn't a theme (a rerun, a long recurring bit). */
    const val MAX_EDGE_MS = 150_000L
    const val MIN_EDGE_MS = 4_000L

    /**
     * The show's own intro and outro in this episode: what [ads] leaves
     * alone, named. A stretch heard only in this show, in at least one other
     * of its episodes and (with four or more to compare) in half of them,
     * starting in the first three minutes or ending in the last three, not
     * an ad, and between 4 seconds and 2½ minutes once joined. At most one
     * of each: the first at the start, the last at the end. Same rule of
     * doubt as ads: unsure means it plays.
     */
    fun edges(show: String, durationMs: Long, repeats: List<Repeat>, showEpisodes: Int, ads: List<LongRange>): List<LongRange> {
        if (durationMs <= 0) return emptyList()
        val found = ArrayList<LongRange>()
        for (r in repeats) {
            if (r.clip || r.otherShow != show) continue
            val nearStart = r.startMs < EDGE_WINDOW_MS
            val nearEnd = r.endMs > durationMs - EDGE_WINDOW_MS
            if (!nearStart && !nearEnd) continue
            val others = repeats.filter { o ->
                !o.clip && o.otherShow == show && overlap(o, r) >= 0.5 * minOf(o.endMs - o.startMs, r.endMs - r.startMs)
            }.map { it.other }.toSet()
            val k = others.size + 1
            val n = maxOf(showEpisodes, k)
            if (k < 2 || (n >= 4 && k.toFloat() / n < 0.5f)) continue
            if (ads.any { minOf(it.last, r.endMs) > maxOf(it.first, r.startMs) }) continue
            found += r.startMs..r.endMs
        }
        if (found.isEmpty()) return emptyList()
        found.sortBy { it.first }
        val joined = ArrayList<LongRange>()
        for (e in found) {
            val last = joined.lastOrNull()
            if (last != null && e.first <= last.last + JOIN_MS) {
                joined[joined.lastIndex] = last.first..maxOf(last.last, e.last)
            } else {
                joined += e
            }
        }
        val fit = joined.filter { it.last - it.first in MIN_EDGE_MS..MAX_EDGE_MS }
        val intro = fit.firstOrNull { it.first < EDGE_WINDOW_MS }
        val outro = fit.lastOrNull { it.last > durationMs - EDGE_WINDOW_MS && it != intro }
        return listOfNotNull(intro, outro)
    }
}
