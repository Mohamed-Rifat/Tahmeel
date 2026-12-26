package com.tahmeel.app

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.util.concurrent.TimeUnit

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val notifId = id.hashCode()
    private val title by lazy { inputData.getString(KEY_TITLE) ?: "تحميل" }

    override suspend fun doWork(): Result {
        val url = inputData.getString(KEY_URL) ?: return Result.failure()
        val kind = inputData.getString(KEY_KIND) ?: Kind.VIDEO.name
        val quality = inputData.getInt(KEY_QUALITY, 0)
        val audioFormat = inputData.getString(KEY_AUDIO_FORMAT) ?: "mp3"
        val clipStart = inputData.getInt(KEY_CLIP_START, -1)
        val clipEnd = inputData.getInt(KEY_CLIP_END, -1)
        val clip = if (clipStart >= 0 && clipEnd > clipStart) Clip(clipStart, clipEnd) else null

        try {
            setForeground(foregroundInfo(-1, "جاري التحضير..."))
        } catch (e: Exception) {
            Log.w(App.TAG, "couldn't start foreground", e)
        }

        val tmpDir = File(applicationContext.cacheDir, "downloads/$id")
        try {
            App.engineReady.await()

            tmpDir.deleteRecursively()
            tmpDir.mkdirs()

            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-mtime")
                if (clip == null) {
                    addOption("-o", "${tmpDir.absolutePath}/%(title).90B.%(ext)s")
                } else {
                    // بيحمّل الجزء المحدد بس، مش الفيديو كله
                    addOption("--download-sections", "*${clip.startSec}-${clip.endSec}")
                    if (kind == Kind.VIDEO.name) addOption("--force-keyframes-at-cuts")
                    val tag = "${fileTime(clip.startSec)}-${fileTime(clip.endSec)}"
                    addOption("-o", "${tmpDir.absolutePath}/%(title).80B [$tag].%(ext)s")
                }
                if (kind == Kind.VIDEO.name) {
                    addOption("-f", "bv*+ba/b")
                    // نفضّل الجودة المطلوبة، وبعدين H.264/MP4 عشان يشتغل على أي موبايل
                    val sort = (if (quality > 0) "res:$quality," else "") + "vcodec:h264,ext:mp4:m4a"
                    addOption("-S", sort)
                    addOption("--merge-output-format", "mp4")
                } else if (audioFormat == "mp3") {
                    addOption("-f", "ba/b")
                    addOption("-x")
                    addOption("--audio-format", "mp3")
                    addOption("--audio-quality", "${if (quality > 0) quality else 192}K")
                } else {
                    addOption("-f", "ba[ext=m4a]/ba/b")
                    addOption("-x")
                    addOption("--audio-format", "m4a")
                }
            }

            var lastPct = -2
            var lastStage = ""
            runInterruptible(Dispatchers.IO) {
                YoutubeDL.getInstance().execute(request, id.toString()) { progress, eta, line ->
                    val pct = progress.toInt().coerceIn(-1, 100)
                    val stage = when {
                        line.contains("[Merger]") -> "بيدمج الصوت مع الفيديو..."
                        line.contains("[ExtractAudio]") -> "بيحوّل الصوت..."
                        else -> ""
                    }
                    if (pct != lastPct || stage != lastStage) {
                        lastPct = pct
                        lastStage = stage
                        val shownStage = if (stage.isEmpty() && pct < 0 && clip != null) "بيحمّل الجزء المحدد..." else stage
                        setProgressAsync(workDataOf(KEY_PROGRESS to pct, KEY_ETA to eta, KEY_STAGE to shownStage))
                        val text = stage.ifEmpty {
                        when {
                            pct >= 0 -> "$pct%" + etaText(eta)
                            clip != null -> "بيحمّل الجزء المحدد..."
                            else -> "جاري التحميل..."
                        }
                    }
                        try {
                            setForegroundAsync(foregroundInfo(if (stage.isEmpty()) pct else -1, text))
                        } catch (_: Exception) {
                        }
                    }
                }
            }

            setProgress(workDataOf(KEY_PROGRESS to -1, KEY_STAGE to "بيحفظ الملف..."))
            val output = tmpDir.listFiles()
                ?.filter { it.isFile && it.extension !in setOf("part", "ytdl", "temp", "tmp") }
                ?.maxByOrNull { it.length() }
                ?: return fail("التحميل خلص بس مالقيتش الملف.")

            val uri = MediaSaver.save(applicationContext, output)
            val mime = MediaSaver.mimeFor(output)
            showDoneNotification(output.name, uri, mime)

            return Result.success(
                workDataOf(
                    KEY_URI to uri?.toString(),
                    KEY_MIME to mime,
                    KEY_FILE_NAME to output.name,
                )
            )
        } catch (e: CancellationException) {
            YoutubeDL.getInstance().destroyProcessById(id.toString())
            throw e
        } catch (e: YoutubeDL.CanceledException) {
            return fail("اتلغى")
        } catch (e: Throwable) {
            Log.e(App.TAG, "download failed", e)
            return fail(friendlyError(e))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    /** بنرجّع بيانات الطلب الأصلية مع الخطأ عشان زرار "إعادة المحاولة". */
    private fun fail(message: String): Result =
        Result.failure(Data.Builder().putAll(inputData).putString(KEY_ERROR, message).build())

    /** 75 ثانية ← 1m15s (للاسم بتاع الملف) */
    private fun fileTime(sec: Int): String = "${sec / 60}m${"%02d".format(sec % 60)}s"

    private fun etaText(eta: Long): String {
        if (eta <= 0) return ""
        val m = eta / 60
        val s = eta % 60
        return if (m > 0) " • فاضل ${m}د ${s}ث" else " • فاضل ${s}ث"
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(applicationContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            applicationContext, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun foregroundInfo(pct: Int, text: String): ForegroundInfo {
        val cancel = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val notification = NotificationCompat.Builder(applicationContext, App.CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, pct.coerceAtLeast(0), pct < 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAppIntent())
            .addAction(R.drawable.ic_close, "إلغاء", cancel)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }
    }

    private fun showDoneNotification(fileName: String, uri: Uri?, mime: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val contentIntent = if (uri != null) {
            val view = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            PendingIntent.getActivity(
                applicationContext, notifId, view,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else openAppIntent()

        val n = NotificationCompat.Builder(applicationContext, App.CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle("تم التحميل ✅")
            .setContentText(fileName)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$fileName\nمحفوظ في: التنزيلات/${MediaSaver.FOLDER}"))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        applicationContext.getSystemService(NotificationManager::class.java).notify(notifId + 1, n)
    }

    companion object {
        const val TAG_ALL = "tahmeel_download"
        const val TAG_TITLE = "title:"
        const val TAG_LABEL = "label:"
        const val TAG_TIME = "time:"

        const val KEY_URL = "url"
        const val KEY_TITLE = "title"
        const val KEY_LABEL = "label"
        const val KEY_KIND = "kind"
        const val KEY_QUALITY = "quality"
        const val KEY_AUDIO_FORMAT = "audio_format"
        const val KEY_PROGRESS = "progress"
        const val KEY_ETA = "eta"
        const val KEY_STAGE = "stage"
        const val KEY_URI = "uri"
        const val KEY_MIME = "mime"
        const val KEY_FILE_NAME = "file_name"
        const val KEY_ERROR = "error"
        const val KEY_CLIP_START = "clip_start"
        const val KEY_CLIP_END = "clip_end"

        fun enqueue(context: Context, data: Data) {
            val title = data.getString(KEY_TITLE) ?: ""
            val label = data.getString(KEY_LABEL) ?: ""
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(data)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .addTag(TAG_ALL)
                .addTag(TAG_TITLE + title.take(200))
                .addTag(TAG_LABEL + label)
                .addTag(TAG_TIME + System.currentTimeMillis())
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }

        fun enqueue(context: Context, info: MediaInfo, option: DownloadOption, clip: Clip? = null) {
            val base = if (option.kind == Kind.VIDEO) "فيديو ${option.label}" else option.label
            val label = if (clip == null) base
            else "$base • ✂️ ${formatTime(clip.startSec)} ← ${formatTime(clip.endSec)}"
            enqueue(
                context,
                workDataOf(
                    KEY_URL to info.url,
                    KEY_TITLE to info.title,
                    KEY_LABEL to label,
                    KEY_KIND to option.kind.name,
                    KEY_QUALITY to option.quality,
                    KEY_AUDIO_FORMAT to option.audioFormat,
                    KEY_CLIP_START to (clip?.startSec ?: -1),
                    KEY_CLIP_END to (clip?.endSec ?: -1),
                )
            )
        }
    }
}
