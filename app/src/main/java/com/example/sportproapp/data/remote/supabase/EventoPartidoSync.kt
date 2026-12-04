package com.example.sportproapp.data.remote.supabase

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.sportproapp.data.worker.SyncEventosPartidoWorker

internal object EventoPartidoSync {
    private const val UNIQUE_WORK_NAME = "sync-eventos-partido"

    fun programar(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncEventosPartidoWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
}
