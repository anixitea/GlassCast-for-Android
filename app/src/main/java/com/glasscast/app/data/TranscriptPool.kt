package com.glasscast.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

/**
 * GlassCast cloud's shared transcripts (server/ in the project): every
 * transcript a listener makes with their own key is shared there, and the app
 * looks there before anyone pays to make one. A transcript is found by its
 * episode key alone (TranscriptKeys), so looking one up says nothing else.
 *
 * Talks to the server and nothing more; Transcripts decides when.
 */
object TranscriptPool {

    /** The server, from PoolAddress.kt. Blank: nothing is looked up or shared. A variable so tests can point it elsewhere. */
    internal var address: String = POOL_ADDRESS

    val enabled: Boolean get() = address.isNotBlank()

    sealed interface Lookup {
        /** [version] is what a report names, so it can't hit a transcript that's since replaced this one. */
        data class Found(val transcript: Transcript, val version: String) : Lookup
        data object Missing : Lookup
        /** Couldn't ask (offline, or the server's down), which says nothing about whether there's one. */
        data object Unreachable : Lookup
    }

    enum class Outcome {
        /** Shared, or the pool already had it. */
        DONE,
        /** Worth trying again later: offline, busy, or the server had a problem. */
        RETRY,
        /** The pool won't take it, and won't if it's sent again. */
        REFUSED
    }

    /** The shared transcript filed under [key], as a COMMUNITY one. */
    suspend fun fetch(key: String): Lookup {
        if (!enabled) return Lookup.Missing
        val reply = call("GET", "${base()}/v1/transcripts/$key") ?: return Lookup.Unreachable
        return when (reply.status) {
            200 -> {
                val read = runCatching { TranscriptFile.read(reply.body) }.getOrNull() ?: return Lookup.Missing
                Lookup.Found(read.copy(source = TranscriptSource.COMMUNITY, version = reply.version), reply.version)
            }
            404 -> Lookup.Missing
            else -> Lookup.Unreachable
        }
    }

    /** Shares [body] (a TranscriptFile) under [name]. */
    suspend fun share(name: TranscriptKeys.PoolName, body: String): Outcome {
        if (!enabled) return Outcome.RETRY
        val url = "${base()}/v1/transcripts/${name.key}?show=${encode(name.show)}&episode=${encode(name.episode)}"
        val reply = call("PUT", url, body.toByteArray(Charsets.UTF_8)) ?: return Outcome.RETRY
        return when (reply.status) {
            200, 201, 202 -> Outcome.DONE
            408, 429 -> Outcome.RETRY
            in 500..599 -> Outcome.RETRY
            else -> Outcome.REFUSED
        }
    }

    /** Says the version of [key] that was handed out is wrong. False when it didn't get there. */
    suspend fun report(key: String, version: String): Boolean {
        if (!enabled || version.isBlank()) return false
        val reply = call("POST", "${base()}/v1/transcripts/$key/report?version=${encode(version)}", ByteArray(0))
        return reply != null && reply.status in 200..299
    }

    private fun base() = address.trimEnd('/')

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    private class Reply(val status: Int, val body: String, val version: String)

    /**
     * One request; null when it couldn't be made at all. Cancelling closes the
     * connection, since a blocking read can't otherwise be interrupted.
     */
    private suspend fun call(method: String, url: String, body: ByteArray? = null): Reply? = withContext(Dispatchers.IO) {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (_: IOException) {
            return@withContext null
        }
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { conn.disconnect() } }
            val reply = try {
                conn.requestMethod = method
                conn.connectTimeout = 10_000
                conn.readTimeout = 20_000
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("User-Agent", "GlassCast (Android)")
                conn.setRequestProperty("Accept", "text/vtt, application/json")
                if (body != null) {
                    conn.doOutput = true
                    conn.setFixedLengthStreamingMode(body.size)
                    conn.setRequestProperty("Content-Type", "text/vtt; charset=utf-8")
                    conn.outputStream.use { it.write(body) }
                }
                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                Reply(status, text, conn.getHeaderField("X-Version").orEmpty().trim())
            } catch (_: Exception) {
                null
            } finally {
                conn.disconnect()
            }
            cont.resume(reply)
        }
    }
}
