package com.glasscast.app.data

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An episode made small enough for a transcription service's size limit (2.5).
 *
 * Groq's free tier takes 25 MB per file, by upload or by address, whatever the
 * episode's length: a 19-minute episode at a high bitrate can be over it while
 * a 26-minute one at a low bitrate isn't, which is why "too long" seemed
 * random. Whisper listens at 16 kHz mono anyway, so the audio is decoded,
 * folded to mono, resampled to 16 kHz and encoded as 24 kbps AAC: about 10.5 MB
 * an hour, so a two-hour episode fits. Anything longer comes out in parts,
 * each cut at a quiet moment near its two-hour mark, so no word is split.
 *
 * Runs on the phone with the platform's own decoders and encoder.
 */
object AudioShrinker {

    const val RATE = 16_000
    private const val BITRATE = 24_000
    const val PART_MS = 2 * 60 * 60 * 1000L
    private const val MIME_AAC = MediaFormat.MIMETYPE_AUDIO_AAC
    private const val TIMEOUT_US = 10_000L

    data class Part(val file: File, val startMs: Long, val durationMs: Long)

    /**
     * Shrinks the audio at [source] (a file path or an http address, fetched
     * with [headers]) into [dir]. The caller deletes the parts.
     */
    suspend fun shrink(
        source: String,
        headers: Map<String, String>,
        dir: File,
        partMs: Long = PART_MS
    ): List<Part> = withContext(Dispatchers.Default) {
        dir.mkdirs()
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val writer = PartWriter(dir, partMs)
        try {
            if (source.startsWith("http://") || source.startsWith("https://")) {
                extractor.setDataSource(source, headers)
            } else {
                extractor.setDataSource(source)
            }
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw TranscriptionFailure(TranscriptionFailure.Reason.AUDIO_UNREACHABLE, "no audio track")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()

            var inRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var floats = false
            var resampler = Resampler(inRate, RATE)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var mono = FloatArray(0)

            while (!outputDone) {
                ensureActive()
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(index, 0, size, extractor.sampleTime.coerceAtLeast(0), 0)
                            extractor.advance()
                        }
                    }
                }
                val out = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        inRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        floats = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        resampler = Resampler(inRate, RATE)
                    }
                    out >= 0 -> {
                        if (info.size > 0) {
                            val buffer = codec.getOutputBuffer(out)!!
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            buffer.order(ByteOrder.nativeOrder())
                            val frames = info.size / (if (floats) 4 else 2) / channels
                            if (mono.size < frames) mono = FloatArray(frames)
                            AudioMath.downmix(buffer, floats, channels, frames, mono)
                            writer.write(resampler.process(mono, frames))
                        }
                        codec.releaseOutputBuffer(out, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            writer.write(resampler.flush())
            writer.finish()
        } catch (e: Exception) {
            writer.abandon()
            throw if (e is TranscriptionFailure || e is kotlinx.coroutines.CancellationException) e
            else TranscriptionFailure(TranscriptionFailure.Reason.AUDIO_UNREACHABLE, e.message.orEmpty())
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Writes 16 kHz mono samples as AAC into one .m4a per part, starting a new
     * part at the first quiet tenth of a second once a part is nearly
     * [partMs] long (or at [partMs] whatever the sound).
     */
    private class PartWriter(private val dir: File, private val partMs: Long) {
        val parts = ArrayList<Part>()
        private var encoder: MediaCodec? = null
        private var muxer: MediaMuxer? = null
        private var track = -1
        private var file: File? = null
        private var partStart = 0L
        private var inPart = 0L
        /** Samples handed to this part's encoder so far: their times. */
        private var queued16 = 0L
        private var total = 0L
        private val block = ShortArray(AudioMath.BLOCK)
        private var blockFill = 0
        private val cut = AudioMath.QuietCut(
            soonest = (partMs - 3 * 60_000L).coerceAtLeast(partMs / 2) * RATE / 1000,
            latest = partMs * RATE / 1000
        )
        private val bytes = ByteBuffer.allocate(AudioMath.BLOCK * 2).order(ByteOrder.LITTLE_ENDIAN)
        private val info = MediaCodec.BufferInfo()

        fun write(samples: FloatArray) {
            for (v in samples) {
                block[blockFill++] = (v.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                if (blockFill == block.size) {
                    flushBlock(block.size)
                    blockFill = 0
                }
            }
        }

        fun finish(): List<Part> {
            if (blockFill > 0) flushBlock(blockFill)
            blockFill = 0
            closePart()
            return parts
        }

        fun abandon() {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { muxer?.release() }
            encoder = null
            muxer = null
            parts.forEach { it.file.delete() }
            file?.delete()
        }

        private fun flushBlock(count: Int) {
            if (encoder != null && cut.shouldCut(inPart, AudioMath.rms(block, count))) closePart()
            if (encoder == null) openPart()
            bytes.clear()
            for (i in 0 until count) bytes.putShort(block[i])
            bytes.flip()
            feed(bytes, endOfStream = false)
            inPart += count
            total += count
        }

        private fun openPart() {
            val f = File(dir, "part${parts.size}.m4a")
            file = f
            val format = MediaFormat.createAudioFormat(MIME_AAC, RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
            }
            val codec = MediaCodec.createEncoderByType(MIME_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            encoder = codec
            muxer = MediaMuxer(f.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            track = -1
            partStart = total
            inPart = 0
            queued16 = 0
            cut.reset()
        }

        private fun closePart() {
            val codec = encoder ?: return
            feed(ByteBuffer.allocate(0), endOfStream = true)
            runCatching { codec.stop() }
            runCatching { codec.release() }
            encoder = null
            val m = muxer
            muxer = null
            if (m != null) {
                if (track >= 0) runCatching { m.stop() }
                runCatching { m.release() }
            }
            val f = file ?: return
            file = null
            if (track >= 0 && f.length() > 0) {
                parts += Part(f, partStart * 1000 / RATE, inPart * 1000 / RATE)
            } else {
                f.delete()
            }
        }

        /** Hands PCM to the encoder, draining what it's made into the file as it goes. */
        private fun feed(data: ByteBuffer, endOfStream: Boolean) {
            val codec = encoder ?: return
            var queued = false
            while (!queued) {
                val index = codec.dequeueInputBuffer(TIMEOUT_US)
                if (index >= 0) {
                    val input = codec.getInputBuffer(index)!!
                    input.clear()
                    val n = min(input.remaining(), data.remaining())
                    val slice = data.duplicate()
                    slice.limit(slice.position() + n)
                    input.put(slice)
                    data.position(data.position() + n)
                    val timeUs = queued16 * 1_000_000L / RATE
                    val last = endOfStream && !data.hasRemaining()
                    codec.queueInputBuffer(index, 0, n, timeUs, if (last) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    queued16 += n / 2
                    queued = !data.hasRemaining()
                }
                drain(untilEnd = false)
            }
            if (endOfStream) drain(untilEnd = true)
        }

        private fun drain(untilEnd: Boolean) {
            val codec = encoder ?: return
            while (true) {
                val out = codec.dequeueOutputBuffer(info, if (untilEnd) TIMEOUT_US else 0)
                when {
                    out == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!untilEnd) return
                    out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer!!.addTrack(codec.outputFormat)
                        muxer!!.start()
                    }
                    out >= 0 -> {
                        val buffer = codec.getOutputBuffer(out)!!
                        val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (!config && info.size > 0 && track >= 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            muxer!!.writeSampleData(track, buffer, info)
                        }
                        codec.releaseOutputBuffer(out, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }
    }
}

/** The arithmetic behind AudioShrinker, apart from the platform, so it's tested on the JVM. */
object AudioMath {

    /** A tenth of a second at 16 kHz: the unit a part is cut on. */
    const val BLOCK = AudioShrinker.RATE / 10

    /** Decoded PCM ([frames] frames of [channels], 16-bit or float) averaged to one channel. */
    fun downmix(buffer: ByteBuffer, floats: Boolean, channels: Int, frames: Int, out: FloatArray) {
        for (f in 0 until frames) {
            var sum = 0f
            for (c in 0 until channels) {
                sum += if (floats) buffer.float else buffer.short / 32768f
            }
            out[f] = sum / channels
        }
    }

    fun rms(samples: ShortArray, count: Int): Float {
        if (count <= 0) return 0f
        var sum = 0.0
        for (i in 0 until count) {
            val v = samples[i] / 32768.0
            sum += v * v
        }
        return sqrt(sum / count).toFloat()
    }

    /**
     * When to start a new part: from [soonest] samples into one, at the first
     * block much quieter than the part's typical level; at [latest], regardless.
     */
    class QuietCut(private val soonest: Long, private val latest: Long) {
        private var level = 0f
        private var blocks = 0

        fun reset() {
            level = 0f
            blocks = 0
        }

        fun shouldCut(samplesInPart: Long, rms: Float): Boolean {
            blocks++
            // A slow average of how loud this part is.
            level = if (blocks == 1) rms else level + (rms - level) * 0.002f
            if (samplesInPart >= latest) return true
            return samplesInPart >= soonest && rms < level * 0.2f
        }
    }
}

/**
 * Sample-rate conversion with a windowed-sinc low-pass, so nothing above the
 * new rate's limit folds back as noise. The kernel is looked up from a table
 * rather than computed per tap.
 */
class Resampler(inRate: Int, private val outRate: Int) {
    private val step = inRate.toDouble() / outRate
    private val passthrough = inRate == outRate
    /** Cutoff as a fraction of the input's Nyquist, a little under the output's. */
    private val cutoff = min(1.0, outRate.toDouble() / inRate) * 0.92
    private val zeros = 8
    private val halfWidth = zeros / cutoff
    private val table: FloatArray
    private val tableStep = 128
    private var buffer = FloatArray(0)
    private var count = 0
    private var position = 0.0

    init {
        val size = ceil(halfWidth * tableStep).toInt() + 2
        table = FloatArray(size) { i ->
            val x = i.toDouble() / tableStep
            if (x > halfWidth) 0f else {
                val arg = x * cutoff * PI
                val sinc = if (arg == 0.0) 1.0 else sin(arg) / arg
                val window = 0.5 + 0.5 * cos(PI * x / halfWidth)
                (sinc * window).toFloat()
            }
        }
    }

    fun process(input: FloatArray, n: Int): FloatArray {
        if (passthrough) return input.copyOf(n)
        if (buffer.size < count + n) buffer = buffer.copyOf(max(count + n, buffer.size * 2))
        System.arraycopy(input, 0, buffer, count, n)
        count += n
        return produce(final = false)
    }

    /** The last samples, once the input has ended. */
    fun flush(): FloatArray = if (passthrough) FloatArray(0) else produce(final = true)

    private fun produce(final: Boolean): FloatArray {
        val estimate = ((count - position) / step).toInt().coerceAtLeast(0) + 2
        val out = FloatArray(estimate)
        var produced = 0
        while (produced < out.size) {
            val center = position
            if (!final && center + halfWidth >= count) break
            if (final && center >= count) break
            val first = max(0, ceil(center - halfWidth).toInt())
            val last = min(count - 1, floor(center + halfWidth).toInt())
            var sum = 0f
            var weight = 0f
            for (i in first..last) {
                val w = table[(abs(i - center) * tableStep).toInt().coerceAtMost(table.size - 1)]
                sum += buffer[i] * w
                weight += w
            }
            out[produced++] = if (weight > 0f) sum / weight else 0f
            position += step
        }
        // Keep only what the next output still needs.
        val keep = max(0, min(count, floor(position - halfWidth).toInt()))
        if (keep > 0) {
            System.arraycopy(buffer, keep, buffer, 0, count - keep)
            count -= keep
            position -= keep
        }
        return out.copyOf(produced)
    }
}
