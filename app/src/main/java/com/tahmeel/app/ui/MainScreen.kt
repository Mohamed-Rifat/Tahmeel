@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.tahmeel.app.ui

import android.Manifest
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import coil.compose.AsyncImage
import com.tahmeel.app.BuildConfig
import com.tahmeel.app.DownloadItem
import com.tahmeel.app.DownloadOption
import com.tahmeel.app.Kind
import com.tahmeel.app.MainViewModel
import com.tahmeel.app.MediaInfo
import com.tahmeel.app.MediaSaver
import com.tahmeel.app.R
import com.tahmeel.app.UiState
import com.tahmeel.app.extractUrl
import com.tahmeel.app.formatDuration
import com.tahmeel.app.formatSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    // صلاحيات: الإشعارات (أندرويد 13+) والتخزين (أندرويد 9 وأقل)
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }
    LaunchedEffect(Unit) {
        val needed = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isNotEmpty()) permissionLauncher.launch(needed.toTypedArray())
    }

    LaunchedEffect(vm.message) {
        val msg = vm.message ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
        vm.message = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_download), null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("تحميل", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(painterResource(R.drawable.ic_more), "القائمة")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (vm.updating) "جاري التحديث..." else "تحديث محرك التحميل") },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_refresh), null) },
                                onClick = { menuOpen = false; vm.updateEngine() },
                            )
                            DropdownMenuItem(
                                text = { Text("فتح التنزيلات") },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_folder), null) },
                                onClick = {
                                    menuOpen = false
                                    safeStart(context, Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("عن التطبيق") },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_info), null) },
                                onClick = { menuOpen = false; showAbout = true },
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "input") { UrlCard(vm) }

            when (val s = vm.state) {
                UiState.Idle -> item(key = "hint") { HintCard() }
                UiState.Loading -> item(key = "loading") { LoadingCard() }
                is UiState.Error -> item(key = "error") { ErrorCard(s.message, onRetry = vm::fetch) }
                is UiState.Ready -> item(key = "result_${s.info.url}") {
                    ResultCard(s.info, onDownload = { vm.download(s.info, it) })
                }
            }

            if (downloads.isNotEmpty()) {
                item(key = "downloads_header") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "التحميلات",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (downloads.any { it.state.isFinished }) {
                            TextButton(onClick = vm::clearFinished) { Text("مسح المنتهية") }
                        }
                    }
                }
                items(downloads, key = { it.id.toString() }) { item ->
                    DownloadRow(
                        item = item,
                        onCancel = { vm.cancel(item.id) },
                        onRetry = { vm.retry(item) },
                        onOpen = { openFile(context, item.uri, item.mime) },
                    )
                }
            }
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("تمام") } },
            title = { Text("تحميل ${BuildConfig.VERSION_NAME}") },
            text = {
                Text(
                    "بيحمّل فيديو وصوت من يوتيوب وفيسبوك وانستجرام وتيك توك وتويتر ومواقع كتير تانية، " +
                        "باستخدام محرك yt-dlp مفتوح المصدر.\n\n" +
                        "الملفات بتتحفظ في: التنزيلات/${MediaSaver.FOLDER}\n\n" +
                        "لو موقع وقف يحمّل، جرّب «تحديث محرك التحميل» من القائمة.\n\n" +
                        "استخدمه لتحميل المحتوى اللي من حقك تحمّله بس."
                )
            },
        )
    }
}

@Composable
private fun UrlCard(vm: MainViewModel) {
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val loading = vm.state is UiState.Loading

    fun pasteAndFetch() {
        val text = clipboard.getText()?.text
        if (text.isNullOrBlank()) {
            vm.message = "الحافظة فاضية، انسخ لينك الفيديو الأول."
            return
        }
        vm.url = extractUrl(text) ?: text.trim()
        focus.clearFocus()
        vm.fetch()
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = vm.url,
                onValueChange = { vm.url = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("الصق لينك الفيديو هنا") },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                shape = RoundedCornerShape(14.dp),
                trailingIcon = {
                    if (vm.url.isNotEmpty()) {
                        IconButton(onClick = { vm.clear() }) {
                            Icon(painterResource(R.drawable.ic_close), "مسح")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); vm.fetch() }),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { pasteAndFetch() },
                    modifier = Modifier.weight(1f),
                    enabled = !loading,
                ) {
                    ButtonContent(R.drawable.ic_paste, "لصق وبحث")
                }
                Button(
                    onClick = { focus.clearFocus(); vm.fetch() },
                    modifier = Modifier.weight(1f),
                    enabled = !loading,
                ) {
                    ButtonContent(R.drawable.ic_search, "بحث")
                }
            }
        }
    }
}

@Composable
private fun RowScope.ButtonContent(@DrawableRes icon: Int, text: String) {
    Icon(painterResource(icon), null, Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(text)
}

@Composable
private fun HintCard() {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("إزاي تستخدمه؟", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("١. انسخ لينك الفيديو من يوتيوب، فيسبوك، انستجرام، تيك توك، تويتر...")
            Text("٢. دوس «لصق وبحث».")
            Text("٣. اختار فيديو أو صوت، والجودة اللي تعجبك، والتحميل يبدأ على طول.")
            Text(
                "أو من أي تطبيق: دوس «مشاركة» ← اختار «تحميل».",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun LoadingCard() {
    Card {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text("بجيب معلومات الفيديو...", fontWeight = FontWeight.SemiBold)
                Text(
                    "أول مرة بعد التثبيت ممكن تاخد ثواني زيادة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry) { Text("جرّب تاني") }
        }
    }
}

@Composable
private fun ResultCard(info: MediaInfo, onDownload: (DownloadOption) -> Unit) {
    var tab by rememberSaveable(info.url) { mutableIntStateOf(if (info.videoOptions.isEmpty()) 1 else 0) }

    Card {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = info.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                val duration = formatDuration(info.durationSec)
                if (duration.isNotEmpty()) {
                    Text(
                        duration,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Column(Modifier.padding(16.dp)) {
                Text(
                    info.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                info.uploader?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KindToggle("فيديو", R.drawable.ic_video, tab == 0, Modifier.weight(1f)) { tab = 0 }
                    KindToggle("صوت فقط", R.drawable.ic_music, tab == 1, Modifier.weight(1f)) { tab = 1 }
                }
                Spacer(Modifier.height(8.dp))

                val options = if (tab == 0) info.videoOptions else info.audioOptions
                if (options.isEmpty()) {
                    Text(
                        "مفيش فيديو في اللينك ده، اختار «صوت فقط».",
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                options.forEachIndexed { index, option ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    OptionRow(option) { onDownload(option) }
                }
            }
        }
    }
}

@Composable
private fun KindToggle(text: String, @DrawableRes icon: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) { ButtonContent(icon, text) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { ButtonContent(icon, text) }
    }
}

@Composable
private fun OptionRow(option: DownloadOption, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (option.kind == Kind.VIDEO) R.drawable.ic_video else R.drawable.ic_music),
            null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(option.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                if (option.badge.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            option.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            val size = formatSize(option.sizeBytes)
            if (size.isNotEmpty()) {
                Text(
                    "الحجم تقريباً: $size",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FilledTonalIconButton(onClick = onClick) {
            Icon(painterResource(R.drawable.ic_download), "تحميل")
        }
    }
}

@Composable
private fun DownloadRow(item: DownloadItem, onCancel: () -> Unit, onRetry: () -> Unit, onOpen: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title.ifEmpty { "تحميل" },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(item.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when (item.state) {
                    WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
                        IconButton(onClick = onCancel) { Icon(painterResource(R.drawable.ic_close), "إلغاء") }
                    WorkInfo.State.SUCCEEDED ->
                        FilledTonalButton(onClick = onOpen, enabled = item.uri != null) {
                            ButtonContent(R.drawable.ic_play, "فتح")
                        }
                    WorkInfo.State.FAILED ->
                        if (item.retryData != null) TextButton(onClick = onRetry) { Text("إعادة") }
                    WorkInfo.State.CANCELLED ->
                        Text("اتلغى", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when (item.state) {
                WorkInfo.State.RUNNING -> {
                    Spacer(Modifier.height(6.dp))
                    if (item.progress >= 0 && item.stage.isEmpty()) {
                        LinearProgressIndicator(progress = { item.progress / 100f }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        item.stage.ifEmpty { if (item.progress >= 0) "${item.progress}%" else "جاري التحميل..." },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
                    Text("في الانتظار...", style = MaterialTheme.typography.bodySmall)
                WorkInfo.State.SUCCEEDED ->
                    Text(
                        "✅ اتحفظ في التنزيلات/${MediaSaver.FOLDER}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                WorkInfo.State.FAILED ->
                    Text(
                        item.error ?: "فشل التحميل",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                WorkInfo.State.CANCELLED -> Unit
            }
        }
    }
}

private fun openFile(context: Context, uri: String?, mime: String?) {
    if (uri == null) return
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(Uri.parse(uri), mime ?: "*/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    safeStart(context, intent)
}

private fun safeStart(context: Context, intent: Intent) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "مفيش تطبيق يفتح ده", Toast.LENGTH_SHORT).show()
    } catch (e: SecurityException) {
        Toast.makeText(context, "الملف اتنقل أو اتمسح", Toast.LENGTH_SHORT).show()
    }
}
