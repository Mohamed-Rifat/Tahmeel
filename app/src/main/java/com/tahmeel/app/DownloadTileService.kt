package com.tahmeel.app

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.content.ContextCompat

/**
 * زرار «تحميل» في الإعدادات السريعة (الستارة اللي بتنزلها من فوق).
 * تعمل كوبي للينك ← تنزل الستارة ← تدوس «تحميل» ← تطلعلك نافذة الجودات علطول.
 */
class DownloadTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "تحميل"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) subtitle = "اللينك المنسوخ"
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, QuickDownloadActivity::class.java)
            .setAction(ACTION_FROM_TILE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        const val ACTION_FROM_TILE = "com.tahmeel.app.FROM_TILE"

        /** أندرويد 13 وطالع: نافذة من النظام تضيف الزرار بضغطة. */
        fun requestAdd(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(
                    context,
                    "نزّل الستارة ← دوس القلم (تعديل) ← اسحب زرار «تحميل» لفوق",
                    Toast.LENGTH_LONG,
                ).show()
                return
            }
            val sbm = context.getSystemService(StatusBarManager::class.java)
            sbm.requestAddTileService(
                ComponentName(context, DownloadTileService::class.java),
                "تحميل",
                Icon.createWithResource(context, R.drawable.ic_download),
                ContextCompat.getMainExecutor(context),
            ) { result ->
                val msg = when (result) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "اتضاف ✅ انزل الستارة هتلاقي زرار «تحميل»"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "الزرار موجود بالفعل في الإعدادات السريعة"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> null
                    else -> "مقدرتش أضيفه. نزّل الستارة ← تعديل ← اسحب «تحميل» لفوق"
                }
                if (msg != null) Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }
}
