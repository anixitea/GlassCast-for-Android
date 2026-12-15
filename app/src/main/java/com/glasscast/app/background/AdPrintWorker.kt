package com.glasscast.app.background

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.glasscast.app.GlassCastApp

/**
 * Skip ads (2.2): fingerprints downloaded episodes in the background
 * (data/AdPrints). Runs when Skip ads (or, 2.6, Skip intros) is turned on, when a download
 * finishes, and when a downloaded episode that hasn't been done yet starts
 * playing (that one first). Not while the battery is low. A worker, so an
 * episode being read when the app is swiped away still finishes.
 */
class AdPrintWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as GlassCastApp
        if (!app.settings.fingerprinting) return Result.success()
        app.adPrints.analyzePending(first = inputData.getString(KEY_FIRST))
        return Result.success()
    }

    companion object {
        private const val NAME = "glasscast-adprints"
        private const val KEY_FIRST = "first"

        /** Queues a pass over the downloads; [first] (the episode playing) goes ahead of the rest. */
        fun enqueue(context: Context, first: String? = null) {
            val work = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
            val request = OneTimeWorkRequestBuilder<AdPrintWorker>()
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .setInputData(workDataOf(KEY_FIRST to first))
                .build()
            // Appended: a pass already running finishes, and this one picks
            // up whatever arrived meanwhile (it finds nothing if there's nothing).
            work.enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun cancel(context: Context) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(NAME) }
        }
    }
}
