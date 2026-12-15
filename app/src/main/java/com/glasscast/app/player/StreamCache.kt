package com.glasscast.app.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Streamed audio kept on the phone for a while (2.5), so what's been heard
 * can be heard again without fetching it twice, and so the next episode can
 * be fetched ahead (StreamAhead). The oldest goes first once it's past
 * 400 MB. Downloads don't pass through it; they're files of their own.
 */
object StreamCache {

    private const val MAX_BYTES = 400L * 1024 * 1024

    @Volatile
    private var cache: SimpleCache? = null

    fun get(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.applicationContext.cacheDir, "stream"),
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context.applicationContext)
        ).also { cache = it }
    }

    /** Reads through the cache: from the phone where it has it, from the address where it doesn't. */
    fun factory(context: Context): CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(get(context))
        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context.applicationContext))
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
}

/**
 * The next episode in Up Next made ready to play (2.5), Apple Music style:
 * while one plays, the start of the next is fetched into the stream cache,
 * so it starts at once and plays through a patch of bad signal. One episode
 * ahead only, and only the start: about 32 MB on Wi-Fi (half an hour or more
 * of most shows), 6 MB on mobile data. A downloaded episode needs none of it.
 */
class StreamAhead(private val context: Context, private val scope: CoroutineScope) {

    private var next: String? = null
    private var job: Job? = null
    @Volatile
    private var writer: CacheWriter? = null

    /** Fetches the start of [uri] ahead, unless it's already the one being fetched; null stops. */
    fun prepare(uri: Uri?) {
        val key = uri?.toString()
        if (key == next) return
        stop()
        next = key
        if (uri == null || (uri.scheme != "http" && uri.scheme != "https")) return
        job = scope.launch(Dispatchers.IO) {
            // The playing episode gets the connection first.
            delay(8_000)
            val bytes = if (metered()) 6L * 1024 * 1024 else 32L * 1024 * 1024
            val spec = DataSpec.Builder().setUri(uri).setPosition(0).setLength(bytes).build()
            val w = CacheWriter(StreamCache.factory(context).createDataSourceForDownloading(), spec, null, null)
            writer = w
            // Offline, a server that won't range, a cancel: the episode just streams as before.
            runCatching { w.cache() }
            writer = null
        }
    }

    fun stop() {
        writer?.cancel()
        writer = null
        job?.cancel()
        job = null
        next = null
    }

    private fun metered(): Boolean = runCatching {
        (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
    }.getOrDefault(true)
}

/**
 * What the player reads audio through: streams pass through [StreamCache], and
 * everything else (a downloaded file) is read as it is, so downloads aren't
 * copied into the cache as they play.
 */
class PlayerDataSourceFactory(context: Context) : androidx.media3.datasource.DataSource.Factory {
    private val plain = DefaultDataSource.Factory(context.applicationContext)
    private val cached = StreamCache.factory(context)

    override fun createDataSource(): androidx.media3.datasource.DataSource =
        Routed(plain.createDataSource(), cached.createDataSource())

    private class Routed(
        private val plain: androidx.media3.datasource.DataSource,
        private val cached: androidx.media3.datasource.DataSource
    ) : androidx.media3.datasource.DataSource {
        private var open: androidx.media3.datasource.DataSource? = null

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            plain.addTransferListener(transferListener)
            cached.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme
            val source = if (scheme == "http" || scheme == "https") cached else plain
            open = source
            return source.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            open?.read(buffer, offset, length) ?: androidx.media3.common.C.RESULT_END_OF_INPUT

        override fun getUri(): Uri? = open?.uri

        override fun getResponseHeaders(): Map<String, List<String>> = open?.responseHeaders ?: emptyMap()

        override fun close() {
            try {
                open?.close()
            } finally {
                open = null
            }
        }
    }
}
