package eu.kanade.tachiyomi.data.library

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.util.AtomicFile
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit
import mihon.icons.materialsymbols.R as MaterialSymbolsR

/**
 * SY-specific file
 */
class LibraryDuplicatesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val context = applicationContext
    private var lastProgress: FindLibraryDuplicates.Progress? = null
    private var lastUpdate = 0L
    private var updateForeground = true

    override suspend fun doWork(): Result {
        return try {
            context.cancelNotification(Notifications.ID_LIBRARY_DUPLICATES_RESULT)
            setForegroundSafely()
            val finder = context.appGraph.findLibraryDuplicates
            publish(FindLibraryDuplicates.Progress(FindLibraryDuplicates.Stage.PREPARING))
            val scan = finder.prepare()
            val failedDownloads = if (inputData.getBoolean(DOWNLOAD, false) && scan.missingCoverCount > 0) {
                finder.downloadMissingCovers(scan, ::publish)
            } else {
                0
            }
            val matches = finder.await(scan, ::publish).copy(failedDownloads = failedDownloads)
            publish(FindLibraryDuplicates.Progress(FindLibraryDuplicates.Stage.SAVING))
            saveResult(context, SavedResult(id.toString(), matches))
            currentCoroutineContext().ensureActive()
            notifyFinished(
                context.stringResource(SYMR.strings.library_duplicates_matches_found, clusterDuplicates(matches.matches).size),
            )
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            notifyFinished(context.stringResource(SYMR.strings.library_duplicates_failed))
            Result.failure()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val progress = lastProgress ?: FindLibraryDuplicates.Progress(FindLibraryDuplicates.Stage.PREPARING)
        return ForegroundInfo(
            Notifications.ID_LIBRARY_DUPLICATES_PROGRESS,
            progressNotification(progress),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
    }

    private suspend fun publish(progress: FindLibraryDuplicates.Progress) {
        val now = SystemClock.elapsedRealtime()
        val previous = lastProgress
        if (previous == progress) return
        if (progress.stage == previous?.stage && progress.completed != progress.total && now - lastUpdate < 400) return
        lastProgress = progress
        lastUpdate = now
        setProgress(workDataOf(STAGE to progress.stage.name, COMPLETED to progress.completed, TOTAL to progress.total))
        if (updateForeground) {
            try {
                setForeground(getForegroundInfo())
            } catch (e: IllegalStateException) {
                logcat(LogPriority.WARN, e)
                updateForeground = false
            }
        }
    }

    private fun progressNotification(progress: FindLibraryDuplicates.Progress) =
        context.notificationBuilder(Notifications.CHANNEL_LIBRARY_DUPLICATES) {
            setSmallIcon(MaterialSymbolsR.drawable.rounded_refresh)
            setContentTitle(context.stringResource(SYMR.strings.library_find_duplicates))
            setContentText(progress.message(context))
            setContentIntent(openSearchIntent())
            setOnlyAlertOnce(true)
            setOngoing(true)
            val units = if (progress.total > 0) (progress.completed * 1_000 / progress.total).toInt() else 0
            setProgress(1_000, units, progress.total == 0L)
            addAction(
                MaterialSymbolsR.drawable.rounded_close,
                context.stringResource(MR.strings.action_cancel),
                context.workManager.createCancelPendingIntent(id),
            )
        }.build()

    private fun notifyFinished(message: String) {
        context.notify(Notifications.ID_LIBRARY_DUPLICATES_RESULT, Notifications.CHANNEL_LIBRARY_DUPLICATES) {
            setSmallIcon(MaterialSymbolsR.drawable.rounded_book)
            setContentTitle(context.stringResource(SYMR.strings.library_find_duplicates))
            setContentText(message)
            setContentIntent(openSearchIntent())
            setAutoCancel(true)
        }
    }

    private fun openSearchIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    @Serializable
    private data class SavedResult(val workId: String, val result: FindLibraryDuplicates.Result)

    companion object {
        const val ACTION_OPEN = "eu.kanade.tachiyomi.action.OPEN_LIBRARY_DUPLICATES"
        const val NAME = "LibraryDuplicates"
        private const val DOWNLOAD = "download"
        private const val STAGE = "stage"
        private const val COMPLETED = "completed"
        private const val TOTAL = "total"

        suspend fun enqueue(context: Context, download: Boolean) {
            val request = OneTimeWorkRequestBuilder<LibraryDuplicatesWorker>()
                .setInputData(workDataOf(DOWNLOAD to download))
                .keepResultsForAtLeast(7, TimeUnit.DAYS)
                .build()
            context.workManager.enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, request).await()
        }

        fun progress(data: Data): FindLibraryDuplicates.Progress {
            val stage = FindLibraryDuplicates.Stage.entries.firstOrNull { it.name == data.getString(STAGE) }
                ?: FindLibraryDuplicates.Stage.PREPARING
            return FindLibraryDuplicates.Progress(stage, data.getLong(COMPLETED, 0), data.getLong(TOTAL, 0))
        }

        @OptIn(ExperimentalSerializationApi::class)
        suspend fun readResult(context: Context, workId: String?): FindLibraryDuplicates.Result? =
            withContext(Dispatchers.IO) {
                try {
                    resultFile(context).openRead().use { input ->
                        Json.decodeFromStream<SavedResult>(input)
                            .takeIf { workId == null || it.workId == workId }
                            ?.result
                    }
                } catch (_: FileNotFoundException) {
                    null
                }
            }

        @OptIn(ExperimentalSerializationApi::class)
        private suspend fun saveResult(context: Context, result: SavedResult) = withContext(Dispatchers.IO) {
            val file = resultFile(context)
            val output = file.startWrite()
            try {
                Json.encodeToStream(result, output)
                ensureActive()
                file.finishWrite(output)
            } catch (e: Throwable) {
                file.failWrite(output)
                throw e
            }
        }

        private fun resultFile(context: Context): AtomicFile {
            return AtomicFile(File(context.noBackupFilesDir, "library-duplicates.json"))
        }
    }
}

internal fun FindLibraryDuplicates.Progress.message(context: Context): String {
    return when (stage) {
        FindLibraryDuplicates.Stage.PREPARING -> context.stringResource(SYMR.strings.library_duplicates_preparing)
        FindLibraryDuplicates.Stage.DOWNLOADING -> context.stringResource(SYMR.strings.library_duplicates_downloading, completed, total)
        FindLibraryDuplicates.Stage.HASHING -> context.stringResource(SYMR.strings.library_duplicates_hashing, completed, total)
        FindLibraryDuplicates.Stage.METADATA -> context.stringResource(SYMR.strings.library_duplicates_metadata, completed, total)
        FindLibraryDuplicates.Stage.COMPARING -> context.stringResource(SYMR.strings.library_duplicates_comparing, completed, total)
        FindLibraryDuplicates.Stage.SAVING -> context.stringResource(SYMR.strings.library_duplicates_saving)
    }
}
