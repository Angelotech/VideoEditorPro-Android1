package com.seuapp.videoeditor.ui.editor

import androidx.compose.foundation.background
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
    onSelectClip: (String) -> Unit,
    onPositionChangeMs: (Long) -> Unit
) {
    var pxPerSecond by remember { mutableFloatStateOf(60f) }
    val scrollState = rememberScrollState()
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val density = LocalDensity.current.density
    val halfScreen = screenWidthDp / 2

    val zoomState = rememberTransformableState { zoomChange, _, _ ->
        pxPerSecond = (pxPerSecond * zoomChange).coerceIn(20f, 300f)
    }

    LaunchedEffect(scrollState.value, pxPerSecond) {
        val currentMs = ((scrollState.value / density / pxPerSecond) * 1000).toLong()
        onPositionChangeMs(currentMs)
    }

    val endDp = ((clips.maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0L) / 1000f * pxPerSecond).dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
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
            TimelineTrackRow(
                clips = clips.filter { it.layerType == LayerType.OVERLAY || it.layerType == LayerType.TEXT },
                pxPerSecond = pxPerSecond,
                totalWidth = endDp,
                selectedClipId = selectedClipId,
                trackColor = Color(0xFF332940),
                onSelectClip = onSelectClip
            )

            TimelineTrackRow(
                clips = clips.filter { it.layerType == LayerType.MAIN_VIDEO },
                pxPerSecond = pxPerSecond,
                totalWidth = endDp,
                selectedClipId = selectedClipId,
                trackColor = DarkSurface,
                onSelectClip = onSelectClip
            )

            TimelineTrackRow(
                clips = clips.filter { it.layerType == LayerType.BACKGROUND },
                pxPerSecond = pxPerSecond,
                totalWidth = endDp,
                selectedClipId = selectedClipId,
                trackColor = DarkSurfaceVariant,
                onSelectClip = onSelectClip
            )

            TimelineTrackRow(
                clips = clips.filter { it.layerType == LayerType.AUDIO },
                pxPerSecond = pxPerSecond,
                totalWidth = endDp,
                selectedClipId = selectedClipId,
                trackColor = Color(0xFF1A3A3A),
                onSelectClip = onSelectClip
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(2.dp)
                .fillMaxHeight()
                .background(VibrantOrange)
        )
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
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = clip.title,
                    color = PureWhite,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
    }
}
