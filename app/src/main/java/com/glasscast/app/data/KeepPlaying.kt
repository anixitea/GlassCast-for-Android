package com.glasscast.app.data

/**
 * Keep playing's line (2.3): what the show plays, in order, once Up Next runs
 * out after [anchor] (the last thing queued, or what's playing). Up Next
 * shows it under the queued episodes and the player service plays its head,
 * so what you see is what you hear.
 *
 * In order: the unplayed episodes after [anchor], oldest first, then the
 * unplayed ones before it, newest first. That's the same order the service
 * gets to one episode at a time, so the line stays put as it plays down.
 *
 * With [shuffle], the unplayed episodes in an order fixed by [seed]: each
 * episode's place comes from its own guid, so one that's played or queued
 * drops out without reshuffling the rest. A new seed (shuffle turned on
 * again) deals a new order.
 *
 * [exclude]: guids already playing or queued, so nothing appears twice.
 */
fun keepPlayingLine(
    episodes: List<Episode>,
    anchor: Episode,
    exclude: Set<String>,
    shuffle: Boolean,
    seed: Long
): List<Episode> {
    val left = episodes.filter {
        it.guid != anchor.guid && it.guid !in exclude && !it.effectivelyPlayed && it.audioUrl.isNotBlank()
    }
    if (left.isEmpty()) return emptyList()
    if (shuffle) return left.sortedBy { shufflePlace(it.guid, seed) }
    val after = left.filter { it.pubDate > anchor.pubDate }.sortedBy { it.pubDate }
    val before = left.filter { it.pubDate <= anchor.pubDate }.sortedByDescending { it.pubDate }
    return after + before
}

/** A guid's place in a shuffle: a well-mixed 64-bit hash of the guid and the seed. */
private fun shufflePlace(guid: String, seed: Long): Long {
    var h = seed xor (guid.hashCode().toLong() * -0x61c8864680b583ebL)
    // splitmix64's finalizer: nearby guids land far apart.
    h = (h xor (h ushr 30)) * -0x40a7b892e31b1a47L
    h = (h xor (h ushr 27)) * -0x6b2fb644ecceee15L
    return h xor (h ushr 31)
}
