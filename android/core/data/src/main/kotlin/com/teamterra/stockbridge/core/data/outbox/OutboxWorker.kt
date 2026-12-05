package com.teamterra.stockbridge.core.data.outbox

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Background backstop for the outbox: runs when the network is up and retries with exponential backoff. */
@HiltWorker
class OutboxWorker
@AssistedInject
constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val outbox: Outbox,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val result = outbox.drainOnce()
        return when {
            result.needsSignIn -> Result.success()
            result.retryLater -> Result.retry()
            else -> Result.success()
        }
    }
}
