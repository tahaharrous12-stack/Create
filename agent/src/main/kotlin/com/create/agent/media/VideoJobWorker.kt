package com.create.agent.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.create.core.ai.VideoJobService
import com.create.core.common.result.getOrNull
import com.create.core.ai.VideoJobState
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay

/**
 * Worker Auto Video: consulta el job con reintentos y, al terminar, descarga
 * el resultado y notifica al usuario.
 */
@HiltWorker
class VideoJobWorker @AssistedInject constructor(
    @Assisted @dagger.hilt.android.qualifiers.ApplicationContext appContext: Context,
    @Assisted params: WorkerParameters,
    private val videoJobService: VideoJobService,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        ensureChannel(applicationContext)

        repeat(MAX_POLLS) {
            val state = runCatching { videoJobService.refresh(jobId) }.getOrNull()
            val info = state?.getOrNull()
            when (info?.state) {
                VideoJobState.DONE -> {
                    runCatching { videoJobService.download(jobId) }.onSuccess { path ->
                        notify(applicationContext, jobId, "Vídeo listo", path)
                    }
                    return Result.success()
                }
                VideoJobState.ERROR -> {
                    notify(applicationContext, jobId, "Vídeo falló", info.errorText ?: "")
                    return Result.failure()
                }
                VideoJobState.CANCELLED -> return Result.failure()
                else -> Unit
            }
            delay(POLL_INTERVAL_MILLIS)
        }
        return Result.retry()
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Auto Video", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    private fun notify(context: Context, jobId: String, title: String, text: String) {
        runCatching {
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(text.take(120))
                .build()
            NotificationManagerCompat.from(context).notify(jobId.hashCode(), notification)
        }
    }

    companion object {

        private const val CHANNEL_ID = "auto_video"
        private const val KEY_JOB_ID = "jobId"
        private const val POLL_INTERVAL_MILLIS = 15_000L
        private const val MAX_POLLS = 40

        fun enqueue(context: Context, jobId: String) {
            val request = OneTimeWorkRequestBuilder<VideoJobWorker>()
                .setInputData(androidx.work.Data.Builder().putString(KEY_JOB_ID, jobId).build())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30_000L, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("video-$jobId", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
