package com.tahmeel.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannels()

        // تجهيز محرك التحميل في الخلفية (أول مرة بياخد ثواني لأنه بيفك Python)
        appScope.launch(Dispatchers.IO) {
            try {
                YoutubeDL.getInstance().init(this@App)
                FFmpeg.getInstance().init(this@App)
                engineReady.complete(Unit)
            } catch (e: Throwable) {
                Log.e(TAG, "init failed", e)
                engineReady.completeExceptionally(e)
                return@launch
            }
            autoUpdateEngine()
        }
    }

    /** تحديث yt-dlp تلقائي مرة كل يوم، عشان المواقع بتغيّر طريقتها باستمرار. */
    private fun autoUpdateEngine() {
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        val last = prefs.getLong("last_update", 0L)
        if (System.currentTimeMillis() - last < 24L * 60 * 60 * 1000) return
        try {
            YoutubeDL.getInstance().updateYoutubeDL(this, YoutubeDL.UpdateChannel.STABLE)
            prefs.edit().putLong("last_update", System.currentTimeMillis()).apply()
        } catch (e: Throwable) {
            Log.w(TAG, "auto update failed", e)
        }
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, "التحميلات الجارية", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, "التحميلات المكتملة", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    companion object {
        const val TAG = "Tahmeel"
        const val CHANNEL_PROGRESS = "progress"
        const val CHANNEL_DONE = "done"

        lateinit var instance: App
            private set

        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** بيكتمل لما المحرك يبقى جاهز. */
        val engineReady = CompletableDeferred<Unit>()
    }
}
