package com.shortuploader.app.upload

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shortuploader.app.ShortUploaderApp
import com.shortuploader.app.data.UploadStatus
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

object WorkScheduler {
    const val WORK_NAME = "daily_upload"

    /** रोज़ 6:00 AM (डिवाइस के स्थानीय समय) पर एक वीडियो अपलोड करने का शेड्यूल सेट करता है। */
    fun scheduleDaily(context: Context, time: String = "06:00") {
        val parts = time.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 6
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0

        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
        }
        val delay = next.timeInMillis - now.timeInMillis

        val request = PeriodicWorkRequestBuilder<UploadWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}

class UploadWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ShortUploaderApp
        val dao = app.db.videoDao()
        val ctx = applicationContext

        val pending = dao.pending().firstOrNull() ?: return Result.success()
        dao.update(pending.copy(status = UploadStatus.UPLOADING, error = ""))

        val errors = mutableListOf<String>()
        var item = pending

        // YouTube
        try {
            val s = app.settings.flow.first()
            if (s.ytRefreshToken.isNotBlank() && s.ytClientId.isNotBlank()) {
                val id = YouTubeUploader.upload(ctx, s, item)
                item = item.copy(ytVideoId = id)
            } else {
                errors += "YouTube: settings missing"
            }
        } catch (e: Exception) {
            errors += "YouTube: ${e.message}"
        }

        // Facebook
        try {
            val s = app.settings.flow.first()
            if (s.fbPageToken.isNotBlank() && s.fbPageId.isNotBlank()) {
                val id = MetaUploader.uploadFacebookPage(ctx, s, item)
                item = item.copy(fbPostId = id)
            } else {
                errors += "Facebook: settings missing"
            }
        } catch (e: Exception) {
            errors += "Facebook: ${e.message}"
        }

        // Instagram
        try {
            val s = app.settings.flow.first()
            if (s.igAccessToken.isNotBlank() && s.igUserId.isNotBlank()) {
                val id = MetaUploader.uploadInstagramReel(ctx, s, item)
                item = item.copy(igPostId = id)
            } else {
                errors += "Instagram: settings missing"
            }
        } catch (e: Exception) {
            errors += "Instagram: ${e.message}"
        }

        val success = item.ytVideoId.isNotEmpty() || item.fbPostId.isNotEmpty() || item.igPostId.isNotEmpty()
        dao.update(
            item.copy(
                status = if (success) UploadStatus.DONE else UploadStatus.FAILED,
                uploadedAt = if (success) System.currentTimeMillis() else item.uploadedAt,
                error = errors.joinToString("; ")
            )
        )
        return Result.success()
    }
}
