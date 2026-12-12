package com.seuapp.videoeditor.ui.editor

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.seuapp.videoeditor.data.model.ClipItem
import com.seuapp.videoeditor.engine.media.lastFrame
import com.seuapp.videoeditor.engine.media.typefaceFor
import kotlinx.coroutines.delay

private fun item(c: ClipItem) = MediaItem.Builder().setUri(Uri.parse(c.uri))
    .setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(c.trimStartMs).setEndPositionMs(c.trimStartMs + c.durationMs).build()
    ).build()

@UnstableApi
@Composable
fun PreviewPlayer(
    videos: List<ClipItem>, audios: List<ClipItem>, texts: List<ClipItem>,
    currentTimeMs: Long, playing: Boolean,
    onPlayback: (Long) -> Unit, onEnded: () -> Unit, modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    // Um player por trilha de áudio, para permitir sobreposição.
    val extra = remember(audios) { audios.associate { it.id to ExoPlayer.Builder(context).build().apply { setMediaItem(item(it)); prepare() } } }
    var position by remember { mutableLongStateOf(0L) }
    val latestVideos by rememberUpdatedState(videos)

    DisposableEffect(Unit) { onDispose { player.release() } }
    DisposableEffect(extra) { onDispose { extra.values.forEach { it.release() } } }

    LaunchedEffect(videos) { player.setMediaItems(videos.map(::item)); player.prepare() }
    LaunchedEffect(playing, videos) {
        if (playing) {
            if (player.playbackState == androidx.media3.common.Player.STATE_ENDED) player.seekTo(0, 0L)
            player.play()
        } else player.pause()
    }
    LaunchedEffect(currentTimeMs, videos) {
        if (playing) return@LaunchedEffect
        val i = videos.indexOfLast { it.startTimeMs <= currentTimeMs }
        if (i >= 0) player.seekTo(i, currentTimeMs - videos[i].startTimeMs)
    }
    LaunchedEffect(extra) {
        while (true) {
            latestVideos.getOrNull(player.currentMediaItemIndex)?.let {
                position = it.startTimeMs + player.currentPosition
                player.volume = it.volume
                if (player.isPlaying) onPlayback(position)
            }
            audios.forEach { a ->
                val p = extra.getValue(a.id)
                val local = position - a.startTimeMs
                if (player.isPlaying && local >= 0 && local < a.durationMs) {
                    if (!p.playWhenReady) { p.seekTo(local); p.play() }
                } else p.pause()
            }
            if (player.playWhenReady && player.playbackState == androidx.media3.common.Player.STATE_ENDED) {
                player.pause()
                onEnded()
            }
            delay(50)
        }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        // Prévia simplificada da transição: o quadro anterior desaparece aos poucos.
        val index = videos.indexOfLast { it.startTimeMs <= position }
        val clip = videos.getOrNull(index)
        val transition = clip?.entryTransition
        if (clip != null && transition != null && position - clip.startTimeMs < transition.durationMs) {
            val previous = videos.getOrNull(index - 1)
            val frame = remember(previous) { lastFrame(context, previous, 360, 640, false).asImageBitmap() }
            Image(
                frame, null, Modifier.fillMaxSize(),
                alpha = 1f - (position - clip.startTimeMs) / transition.durationMs.toFloat(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            texts.filter { position >= it.startTimeMs && position < it.startTimeMs + it.durationMs }.forEach {
                val family = remember(it.fontFamilyName) { FontFamily(typefaceFor(context, it.fontFamilyName)) }
                Text(it.textContent.orEmpty(), color = Color.White, fontFamily = family, fontSize = 24.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
