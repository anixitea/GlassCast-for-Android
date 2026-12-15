package com.glasscast.app.data

import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

/**
 * Names an episode the same way on every phone, so a transcript made on one
 * can be found from another (and found again on this one).
 *
 * A show is named by its Podcasting 2.0 podcast:guid: a UUIDv5 of the feed's
 * address with the scheme and trailing slashes taken off, in the namespace the
 * spec fixes. Feeds that declare a podcast:guid almost always declare exactly
 * this one, and for the rest it's what they would declare, so it can be worked
 * out for any show without asking anyone. An episode is its show's guid and
 * its own RSS <guid>, hashed together.
 *
 * Not the audio itself: with ads stitched in at download time, two listeners'
 * copies of the same episode are rarely the same bytes.
 */
object TranscriptKeys {

    /** The podcast:guid namespace, from the Podcasting 2.0 spec. */
    private val NAMESPACE: UUID = UUID.fromString("ead4c236-bf58-58c6-a2c6-a6b28d128cb6")

    /** The podcast:guid a feed at [feedUrl] would have. */
    fun podcastGuid(feedUrl: String): String {
        val name = feedUrl.trim()
            .replace(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://"), "")
            .trimEnd('/')
        return uuid5(NAMESPACE, name).toString()
    }

    /** The key for an episode of the show at [feedUrl]; [podcastGuid] when the feed declares one. */
    fun forEpisode(feedUrl: String, episodeGuid: String, podcastGuid: String = ""): String {
        val show = podcastGuid.trim().lowercase(Locale.ROOT).ifEmpty { podcastGuid(feedUrl) }
        return sha256("$show:${episodeGuid.trim()}")
    }

    fun forEpisode(episode: Episode, podcastGuid: String = ""): String =
        forEpisode(episode.feedUrl, episode.guid, podcastGuid)

    /** An episode's name in the shared pool: its key, and the two halves it's worked out from. */
    data class PoolName(val key: String, val show: String, val episode: String)

    /**
     * Where the shared pool (TranscriptPool) files an episode, in the order to
     * look: under the podcast:guid the feed declares, which is the same however
     * a listener subscribed; then under the one its address gives, for feeds
     * that don't declare one or that another listener read before they did.
     * Sharing files it under the first.
     */
    fun poolNames(feedUrl: String, episodeGuid: String, declared: String): List<PoolName> {
        val episode = episodeGuid.trim()
        val own = declared.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() && it.length <= 200 }
        return listOfNotNull(own, podcastGuid(feedUrl)).distinct().map { PoolName(sha256("$it:$episode"), it, episode) }
    }

    private fun uuid5(namespace: UUID, name: String): UUID {
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update(bytesOf(namespace))
        digest.update(name.toByteArray(Charsets.UTF_8))
        val hash = digest.digest()
        hash[6] = ((hash[6].toInt() and 0x0f) or 0x50).toByte()
        hash[8] = ((hash[8].toInt() and 0x3f) or 0x80).toByte()
        var msb = 0L
        var lsb = 0L
        for (i in 0 until 8) msb = (msb shl 8) or (hash[i].toLong() and 0xff)
        for (i in 8 until 16) lsb = (lsb shl 8) or (hash[i].toLong() and 0xff)
        return UUID(msb, lsb)
    }

    private fun bytesOf(uuid: UUID): ByteArray {
        val out = ByteArray(16)
        for (i in 0 until 8) out[i] = (uuid.mostSignificantBits ushr (56 - 8 * i)).toByte()
        for (i in 0 until 8) out[8 + i] = (uuid.leastSignificantBits ushr (56 - 8 * i)).toByte()
        return out
    }

    fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format(Locale.US, "%02x", it) }
}
