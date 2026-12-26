package com.tahmeel.app

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tahmeel.app.ui.QuickSheet
import com.tahmeel.app.ui.TahmeelTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** حالة النافذة الصغيرة. */
sealed interface QuickState {
    /** مستنيين نقرا الحافظة (لازم النافذة تاخد الفوكس الأول). */
    data object WaitingClipboard : QuickState
    data object NoLink : QuickState
    data class Loading(val url: String) : QuickState
    data class Error(val url: String, val message: String) : QuickState
    data class Ready(val info: MediaInfo) : QuickState
}

class QuickViewModel(app: Application) : AndroidViewModel(app) {
    var state by mutableStateOf<QuickState>(QuickState.WaitingClipboard)
        private set
    private var job: Job? = null
    var started = false
        private set

    fun start(url: String?) {
        started = true
        if (url == null) {
            state = QuickState.NoLink
            return
        }
        job?.cancel()
        state = QuickState.Loading(url)
        job = viewModelScope.launch {
            state = try {
                QuickState.Ready(loadMediaInfo(url))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                QuickState.Error(url, friendlyError(e))
            }
        }
    }

    fun download(info: MediaInfo, option: DownloadOption) {
        DownloadWorker.enqueue(getApplication<Application>(), info, option)
    }
}

/**
 * نافذة صغيرة بتظهر فوق التطبيق اللي إنت فيه:
 * - لما تعمل «مشاركة» للينك وتختار «تحميل».
 * - لما تدوس زرار «تحميل» من الإعدادات السريعة (بيقرا اللينك اللي عملتله كوبي).
 * تختار الجودة والتحميل يبدأ في الخلفية، من غير ما تفتح التطبيق.
 */
class QuickDownloadActivity : ComponentActivity() {

    private val vm: QuickViewModel by viewModels()

    /** true لو لازم نقرا اللينك من الحافظة (جاي من زرار الإعدادات السريعة). */
    private var fromClipboard = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        addOnNewIntentListener { handle(it) }

        setContent {
            TahmeelTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    QuickSheet(
                        state = vm.state,
                        onDownload = { info, option ->
                            vm.download(info, option)
                            Toast.makeText(this, "بدأ التحميل ⬇️ تابعه من الإشعارات", Toast.LENGTH_SHORT).show()
                            finish()
                        },
                        onRetry = { url -> vm.start(url) },
                        onOpenApp = { url -> openFullApp(url) },
                        onClose = { finish() },
                    )
                }
            }
        }
    }

    private fun handle(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                fromClipboard = false
                vm.start(extractUrl(intent.getStringExtra(Intent.EXTRA_TEXT)))
            }
            else -> {
                // جاي من زرار الإعدادات السريعة: نستنى الفوكس ونقرا الحافظة
                fromClipboard = true
                if (hasWindowFocus()) readClipboard()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // أندرويد بيسمح بقراية الحافظة بس لما نافذة التطبيق تبقى قدامك وواخدة الفوكس
        if (hasFocus && fromClipboard && !vm.started) readClipboard()
    }

    private fun readClipboard() {
        fromClipboard = false
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = try {
            cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        } catch (_: Exception) {
            null
        }
        vm.start(extractUrl(text))
    }

    private fun openFullApp(url: String?) {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (url != null) {
            intent.action = Intent.ACTION_SEND
            intent.type = "text/plain"
            intent.putExtra(Intent.EXTRA_TEXT, url)
        }
        startActivity(intent)
        finish()
    }
}
