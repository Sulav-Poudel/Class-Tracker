package com.example.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.remote.FirestoreSyncManager
import com.google.firebase.auth.FirebaseAuth
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class CloudSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val auth: FirebaseAuth,
    private val syncManager: FirestoreSyncManager
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (auth.currentUser == null) return Result.success()
        val outcome = syncManager.syncAll()
        return if (outcome.isSuccess) Result.success() else Result.retry()
    }
}
