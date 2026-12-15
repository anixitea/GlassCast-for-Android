package com.glasscast.app.background

import android.content.Context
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

/**
 * Transcripts (2.5): one episode sent to the listener's transcription service
 * (data/Transcripts). A worker, so a transcription that's been asked for
 * finishes when the app is swiped away partway, and waits for a connection
 * rather than failing without one. Never retried by itself: each try can
 * cost the listener money, so trying again is theirs to choose.
 */
class TranscribeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as GlassCastApp
        val request = Request.from(inputData) ?: return Result.success()
        app.transcripts.run(request)
        return Result.success()
    }

    /** What the work needs, carried in its input so it doesn't depend on the library being loaded. */
    data class Request(
        val key: String,
        val guid: String,
        val audioUrl: String,
        val title: String,
        val show: String,
        val language: String,
        /** Where the pool files the episode (TranscriptKeys.poolNames); blank in work queued before it existed. */
        val feedUrl: String = "",
        val showGuid: String = ""
    ) {
        fun toData(): Data = workDataOf(
            KEY to key,
            GUID to guid,
            AUDIO to audioUrl,
            TITLE to title.take(300),
            SHOW to show.take(300),
            LANGUAGE to language,
            FEED to feedUrl,
            SHOW_GUID to showGuid.take(200)
        )

        companion object {
            fun from(data: Data): Request? {
                val key = data.getString(KEY) ?: return null
                val audio = data.getString(AUDIO) ?: return null
                return Request(
                    key = key,
                    guid = data.getString(GUID).orEmpty(),
                    audioUrl = audio,
                    title = data.getString(TITLE).orEmpty(),
                    show = data.getString(SHOW).orEmpty(),
                    language = data.getString(LANGUAGE).orEmpty(),
                    feedUrl = data.getString(FEED).orEmpty(),
                    showGuid = data.getString(SHOW_GUID).orEmpty()
                )
            }
        }
    }

    companion object {
        private const val KEY = "key"
        private const val GUID = "guid"
        private const val AUDIO = "audio"
        private const val TITLE = "title"
        private const val SHOW = "show"
        private const val LANGUAGE = "language"
        private const val FEED = "feed"
        private const val SHOW_GUID = "show_guid"

        private fun name(key: String) = "glasscast-transcribe-$key"

        fun enqueue(context: Context, request: Request) {
            val work = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
            val job = OneTimeWorkRequestBuilder<TranscribeWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(request.toData())
                .build()
            // One per episode: asking twice while it runs is still one job.
            work.enqueueUniqueWork(name(request.key), ExistingWorkPolicy.KEEP, job)
        }

        fun cancel(context: Context, key: String) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(name(key)) }
        }
    }
}
