package com.tahmeel.app.ui

import android.content.Context
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

/** مشغل المعاينة + هل فشل في التشغيل. */
class Preview(val player: ExoPlayer) {
    var failed by mutableStateOf(false)
}

/** بيعمل مشغل للمعاينة لما url ميبقاش null، وبيقفله لوحده لما الشاشة تختفي. */
@Composable
fun rememberPreview(url: String?, headers: Map<String, String>): Preview? {
    val context = LocalContext.current
    val preview = remember(url) { url?.let { Preview(buildPlayer(context, it, headers)) } }

    DisposableEffect(preview) {
        val p = preview
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                p?.failed = true
            }
        }
        p?.player?.addListener(listener)
        onDispose {
            p?.player?.removeListener(listener)
            p?.player?.release()
        }
    }
    // لو خرجت من التطبيق، المعاينة تقف
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { preview?.player?.pause() }
    return preview
}

@OptIn(UnstableApi::class)
private fun buildPlayer(context: Context, url: String, headers: Map<String, String>): ExoPlayer {
    val http = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setDefaultRequestProperties(headers)
    headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.let { http.setUserAgent(it.value) }

    val item = MediaItem.Builder().setUri(url).apply {
        if (url.contains("m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8)
    }.build()

    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(http))
        .build()
        .apply {
            setMediaItem(item)
            playWhenReady = false
            prepare()
        }
}

@Composable
fun PreviewPlayerView(preview: Preview, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                useController = true
                setShowNextButton(false)
                setShowPreviousButton(false)
                player = preview.player
            }
        },
        update = { it.player = preview.player },
        modifier = modifier,
    )
}
