package com.seuapp.videoeditor.ui.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seuapp.videoeditor.data.model.ClipItem
import com.seuapp.videoeditor.data.model.LayerType
import com.seuapp.videoeditor.ui.theme.*

@Composable
fun CapCutStyleTimeline(
    clips: List<ClipItem>,
    selectedClipId: String?,
    followMs: Long?,
    onSelectClip: (String) -> Unit,
    onPositionChangeMs: (Long) -> Unit,
    onAddVideo: () -> Unit,
    onAddAudio: () -> Unit,
    onAddText: () -> Unit
) {
    var pxPerSecond by remember { mutableFloatStateOf(60f) }
    val scrollState = rememberScrollState()
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val density = LocalDensity.current.density
    val halfScreen = screenWidthDp / 2

    val zoomState = rememberTransformableState { zoomChange, _, _ ->
        pxPerSecond = (pxPerSecond * zoomChange).coerceIn(20f, 300f)
    }

    LaunchedEffect(followMs) {
        followMs?.let { scrollState.scrollTo((it / 1000f * pxPerSecond * density).toInt()) }
    }

    LaunchedEffect(scrollState.value, pxPerSecond) {
        val currentMs = ((scrollState.value / density / pxPerSecond) * 1000).toLong()
        onPositionChangeMs(currentMs)
    }

    val endDp = ((clips.maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0L) / 1000f * pxPerSecond).dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .background(DarkBackground)
            .transformable(state = zoomState)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(scrollState)
                .padding(horizontal = halfScreen)
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                Triple(listOf(LayerType.MAIN_VIDEO), "+ Adicionar vídeo", onAddVideo),
                Triple(listOf(LayerType.AUDIO), "+ Adicionar áudio", onAddAudio),
                Triple(listOf(LayerType.TEXT, LayerType.OVERLAY), "+ Adicionar texto", onAddText)
            ).forEach { (types, hint, add) ->
                val track = clips.filter { it.layerType in types }
                if (track.isEmpty()) {
                    Box(
                        Modifier.width(maxOf(endDp, 180.dp)).height(42.dp).clip(RoundedCornerShape(6.dp))
                            .background(DarkSurface).clickable(onClick = add).padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) { Text(hint, color = MutedGray, fontSize = 12.sp) }
                } else TimelineTrackRow(track, pxPerSecond, endDp, selectedClipId, DarkSurfaceVariant, onSelectClip)
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(2.dp)
                .fillMaxHeight()
                .background(VibrantOrange)
        )
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 8.dp).size(42.dp)
                .background(PureWhite, RoundedCornerShape(8.dp)).clickable(onClick = onAddVideo),
            contentAlignment = Alignment.Center
        ) { Text("+", color = DarkBackground, fontSize = 24.sp) }
    }
}

@Composable
private fun TimelineTrackRow(
    clips: List<ClipItem>,
    pxPerSecond: Float,
    totalWidth: Dp,
    selectedClipId: String?,
    trackColor: Color,
    onSelectClip: (String) -> Unit
) {
    Box(modifier = Modifier.width(totalWidth).height(42.dp)) {
        clips.forEach { clip ->
            val widthDp = ((clip.durationMs / 1000f) * pxPerSecond).dp
            val isSelected = clip.id == selectedClipId

            Box(
                modifier = Modifier
                    .offset(x = (clip.startTimeMs / 1000f * pxPerSecond).dp)
                    .width(widthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(trackColor)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) VibrantOrange else Color.DarkGray,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onSelectClip(clip.id) }
                contentAlignment = Alignment.CenterStart
            ) {
                if (clip.layerType == LayerType.MAIN_VIDEO) Thumbnails(clip)
                else Text(
                    modifier = Modifier.padding(start = 6.dp),
                    text = clip.title,
                    color = PureWhite,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun Thumbnails(clip: ClipItem) {
    val context = LocalContext.current
    val frames by produceState(emptyList<Bitmap>(), clip.uri, clip.trimStartMs, clip.durationMs) {
        value = withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, Uri.parse(clip.uri))
                val count = (clip.durationMs / 1000).toInt().coerceIn(1, 20)
                (0 until count).mapNotNull { i ->
                    r.getFrameAtTime((clip.trimStartMs + clip.durationMs * i / count) * 1000)
                        ?.let { Bitmap.createScaledBitmap(it, 96, 96 * it.height / it.width, true) }
                }
            } catch (e: Exception) {
                emptyList()
            } finally {
                r.release()
            }
        }
    }
    Row(Modifier.fillMaxSize()) {
        frames.forEach {
            Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
        }
    }
}
