package com.tahmeel.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.tahmeel.app.DownloadOption
import com.tahmeel.app.MediaInfo
import com.tahmeel.app.QuickState
import com.tahmeel.app.R
import com.tahmeel.app.formatDuration

/** النافذة الصغيرة اللي بتطلع من تحت فوق أي تطبيق. */
@Composable
fun QuickSheet(
    state: QuickState,
    onDownload: (MediaInfo, DownloadOption) -> Unit,
    onRetry: (String) -> Unit,
    onOpenApp: (String?) -> Unit,
    onClose: () -> Unit,
) {
    val noRipple = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = noRipple, indication = null, onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                // الدوس جوه النافذة ميقفلهاش
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        ) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)
            ) {
                // مقبض صغير فوق
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_download), null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("تحميل سريع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), "قفل") }
                }

                when (state) {
                    QuickState.WaitingClipboard -> LoadingRow("بقرا اللينك المنسوخ...", null)
                    QuickState.NoLink -> NoLinkContent(onOpenApp = { onOpenApp(null) }, onClose = onClose)
                    is QuickState.Loading -> LoadingRow("بجيب الجودات...", state.url)
                    is QuickState.Error -> ErrorContent(
                        message = state.message,
                        onRetry = { onRetry(state.url) },
                        onOpenApp = { onOpenApp(state.url) },
                    )
                    is QuickState.Ready -> ReadyContent(
                        info = state.info,
                        onDownload = { onDownload(state.info, it) },
                        onOpenApp = { onOpenApp(state.info.url) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingRow(text: String, url: String?) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(text, fontWeight = FontWeight.SemiBold)
            if (url != null) {
                Text(
                    url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NoLinkContent(onOpenApp: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.padding(vertical = 12.dp)) {
        Text("مفيش لينك منسوخ", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "اعمل كوبي للينك الفيديو الأول (من يوتيوب مثلاً: مشاركة ← نسخ الرابط)، وبعدين دوس زرار «تحميل» تاني.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onClose) { Text("تمام") }
            OutlinedButton(onClick = onOpenApp) { Text("فتح التطبيق") }
        }
    }
}

@Composable
private fun ErrorContent(message: String, onRetry: () -> Unit, onOpenApp: () -> Unit) {
    Column(Modifier.padding(vertical = 12.dp)) {
        Text(message, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onRetry) { Text("جرّب تاني") }
            OutlinedButton(onClick = onOpenApp) { Text("فتح في التطبيق") }
        }
    }
}

@Composable
private fun ColumnScope.ReadyContent(info: MediaInfo, onDownload: (DownloadOption) -> Unit, onOpenApp: () -> Unit) {
    var tab by rememberSaveable(info.url) { mutableIntStateOf(if (info.videoOptions.isEmpty()) 1 else 0) }

    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(width = 112.dp, height = 63.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = info.thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            val d = formatDuration(info.durationSec)
            if (d.isNotEmpty()) {
                Text(
                    d,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            info.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KindToggle("فيديو", R.drawable.ic_video, tab == 0, Modifier.weight(1f)) { tab = 0 }
        KindToggle("صوت فقط", R.drawable.ic_music, tab == 1, Modifier.weight(1f)) { tab = 1 }
    }

    val options = if (tab == 0) info.videoOptions else info.audioOptions
    Column(
        Modifier
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState())
            .padding(top = 4.dp)
    ) {
        if (options.isEmpty()) {
            Text(
                "مفيش فيديو في اللينك ده، اختار «صوت فقط».",
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        options.forEachIndexed { i, option ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            OptionRow(option) { onDownload(option) }
        }
    }

    TextButton(onClick = onOpenApp, modifier = Modifier.align(Alignment.CenterHorizontally)) {
        Icon(painterResource(R.drawable.ic_cut), null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("عايز تقص جزء؟ افتح في التطبيق")
    }
}
