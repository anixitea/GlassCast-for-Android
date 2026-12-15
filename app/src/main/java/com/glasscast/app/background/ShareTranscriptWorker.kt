package com.glasscast.app.background

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.TranscriptPool
import java.util.concurrent.TimeUnit

/**
 * Transcripts (2.5): one transcript made with the listener's key, sent to the
 * shared pool (data/TranscriptPool) so nobody pays for that episode again.
 * Every one is shared. A worker, so it goes when there's a connection and
 * survives the app closing; tried again, with growing waits, while the pool
 * is busy or out of reach. Sending costs the listener nothing.
 */
class ShareTranscriptWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as GlassCastApp
        val request = Request.from(inputData) ?: return Result.success()
        // No pool in this build: the backlog shares it once there is one.
        if (!TranscriptPool.enabled) return Result.success()
        return when (app.transcripts.share(request)) {
            TranscriptPool.Outcome.RETRY -> if (runAttemptCount < MAX_TRIES) Result.retry() else Result.success()
            else -> Result.success()
        }
    }

    /** The episode's local key, and what the pool files it under. */
    data class Request(val key: String, val feedUrl: String, val guid: String, val showGuid: String) {
        fun toData(): Data = workDataOf(KEY to key, FEED to feedUrl, GUID to guid, SHOW_GUID to showGuid.take(200))

        companion object {
            fun from(data: Data): Request? {
                val key = data.getString(KEY) ?: return null
                val feed = data.getString(FEED)?.takeIf { it.isNotBlank() } ?: return null
                val guid = data.getString(GUID)?.takeIf { it.isNotBlank() } ?: return null
                return Request(key, feed, guid, data.getString(SHOW_GUID).orEmpty())
            }
        }
    }

    companion object {
        private const val KEY = "key"
        private const val FEED = "feed"
        private const val GUID = "guid"
        private const val SHOW_GUID = "show_guid"
        /** About half a day of tries, with WorkManager's doubling waits from a minute. */
        private const val MAX_TRIES = 10

        private fun name(key: String) = "glasscast-share-$key"

        fun enqueue(context: Context, request: Request) {
            val work = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
            val job = OneTimeWorkRequestBuilder<ShareTranscriptWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .setInputData(request.toData())
                .build()
            work.enqueueUniqueWork(name(request.key), ExistingWorkPolicy.KEEP, job)
        }
    }
}
