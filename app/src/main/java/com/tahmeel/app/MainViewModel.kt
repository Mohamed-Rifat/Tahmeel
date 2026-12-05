package com.tahmeel.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface UiState {
    data object Idle : UiState
    data object Loading : UiState
    data class Error(val message: String) : UiState
    data class Ready(val info: MediaInfo) : UiState
}

/** عنصر في قائمة التحميلات. */
data class DownloadItem(
    val id: UUID,
    val title: String,
    val label: String,
    val time: Long,
    val state: WorkInfo.State,
    val progress: Int,
    val stage: String,
    val uri: String?,
    val mime: String?,
    val error: String?,
    val retryData: androidx.work.Data?,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    var url by mutableStateOf("")
    var state by mutableStateOf<UiState>(UiState.Idle)
        private set
    var message by mutableStateOf<String?>(null)
    var updating by mutableStateOf(false)
        private set

    private var fetchJob: Job? = null
    private val workManager = WorkManager.getInstance(app)

    val downloads: StateFlow<List<DownloadItem>> = workManager
        .getWorkInfosByTagFlow(DownloadWorker.TAG_ALL)
        .map { list -> list.map { it.toItem() }.sortedByDescending { it.time } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun fetch() {
        val link = extractUrl(url) ?: url.trim()
        if (link.isBlank()) {
            state = UiState.Error("الصق لينك الفيديو الأول.")
            return
        }
        url = link
        fetchJob?.cancel()
        state = UiState.Loading
        fetchJob = viewModelScope.launch {
            state = try {
                App.engineReady.await()
                val info = withContext(Dispatchers.IO) {
                    val request = YoutubeDLRequest(link).apply { addOption("--no-playlist") }
                    YoutubeDL.getInstance().getInfo(request)
                }
                UiState.Ready(info.toMediaInfo(link))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                UiState.Error(friendlyError(e))
            }
        }
    }

    fun clear() {
        fetchJob?.cancel()
        url = ""
        state = UiState.Idle
    }

    fun download(info: MediaInfo, option: DownloadOption) {
        DownloadWorker.enqueue(getApplication<Application>(), info, option)
        message = "بدأ التحميل: ${option.label}"
    }

    fun cancel(id: UUID) {
        workManager.cancelWorkById(id)
    }

    fun retry(item: DownloadItem) {
        val data = item.retryData ?: return
        DownloadWorker.enqueue(getApplication<Application>(), data)
    }

    fun clearFinished() {
        workManager.pruneWork()
    }

    fun updateEngine() {
        if (updating) return
        updating = true
        viewModelScope.launch {
            message = try {
                App.engineReady.await()
                val status = withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().updateYoutubeDL(getApplication<Application>(), YoutubeDL.UpdateChannel.STABLE)
                }
                val version = withContext(Dispatchers.IO) { YoutubeDL.getInstance().versionName(getApplication<Application>()) }
                if (status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) "المحرك محدّث بالفعل ($version)"
                else "تم تحديث المحرك ✅ ($version)"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                "فشل التحديث: ${friendlyError(e)}"
            } finally {
                updating = false
            }
        }
    }

    private fun WorkInfo.toItem(): DownloadItem {
        val w = this
        fun tag(prefix: String) = w.tags.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
        return DownloadItem(
            id = w.id,
            title = tag(DownloadWorker.TAG_TITLE) ?: "",
            label = tag(DownloadWorker.TAG_LABEL) ?: "",
            time = tag(DownloadWorker.TAG_TIME)?.toLongOrNull() ?: 0L,
            state = w.state,
            progress = w.progress.getInt(DownloadWorker.KEY_PROGRESS, -1),
            stage = w.progress.getString(DownloadWorker.KEY_STAGE) ?: "",
            uri = w.outputData.getString(DownloadWorker.KEY_URI),
            mime = w.outputData.getString(DownloadWorker.KEY_MIME),
            error = w.outputData.getString(DownloadWorker.KEY_ERROR),
            retryData = if (w.state == WorkInfo.State.FAILED && w.outputData.getString(DownloadWorker.KEY_URL) != null) w.outputData else null,
        )
    }
}
