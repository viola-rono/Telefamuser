package com.developersforrum.company.app.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.developersforrum.company.app.data.repository.AuthRepository
import com.developersforrum.company.app.data.repository.QueueSyncOutcome
import com.developersforrum.company.app.security.StoredSession
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.TimeUnit

object SessionSyncBus {
    private val _sessionUpdates = MutableSharedFlow<StoredSession>(replay = 1, extraBufferCapacity = 8)
    val sessionUpdates: SharedFlow<StoredSession> = _sessionUpdates.asSharedFlow()

    fun emit(session: StoredSession) {
        _sessionUpdates.tryEmit(session)
    }
}

class ProfileSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repository = AuthRepository(applicationContext)
        return when (repository.processPendingSyncQueue()) {
            is QueueSyncOutcome.Completed -> Result.success()
            is QueueSyncOutcome.SessionRevoked -> Result.failure()
            is QueueSyncOutcome.RetryLater -> Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "telefam_profile_background_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<ProfileSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
