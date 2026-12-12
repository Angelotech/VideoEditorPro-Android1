package com.seuapp.videoeditor.engine.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import androidx.media3.common.Effect
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import com.google.common.collect.ImmutableList
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import com.seuapp.videoeditor.data.model.*
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.roundToInt

@UnstableApi
class VideoExportManager(private val context: Context) {

    fun exportProject(
        clips: List<ClipItem>,
        aspectRatio: AspectRatio,
        resolution: ExportResolution,
        audioOnly: Boolean = false,
        onComplete: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val videos = clips.filter { it.layerType == LayerType.MAIN_VIDEO && it.uri.isNotBlank() }
            .sortedBy { it.startTimeMs }
        val audios = clips.filter { it.layerType == LayerType.AUDIO && it.uri.isNotBlank() }
            .sortedBy { it.startTimeMs }
        if (videos.isEmpty()) return onError("Adicione pelo menos um vídeo.")

        val totalMs = videos.sumOf { it.durationMs }
        val short = resolution.shortSide
        fun even(v: Float) = (v / 2).roundToInt() * 2
        val width = if (aspectRatio.ratio >= 1f) even(short * aspectRatio.ratio) else short
        val height = if (aspectRatio.ratio >= 1f) short else even(short / aspectRatio.ratio)

        val sequences = mutableListOf<EditedMediaItemSequence>()

        if (!audioOnly || videos.any { it.volume > 0f }) {
            val main = EditedMediaItemSequence.Builder(emptyList<EditedMediaItem>())
            val texts = clips.filter { it.layerType == LayerType.TEXT && !it.textContent.isNullOrBlank() }
            videos.forEachIndexed { index, clip ->
                if (audioOnly) {
                    if (clip.volume == 0f) main.addGap(clip.durationMs * 1000)
                    else main.addItem(EditedMediaItem.Builder(mediaItem(clip, clip.durationMs)).setRemoveVideo(true).build())
                    return@forEachIndexed
                }
                val transition = clip.entryTransition
                val fade = minOf(transition?.durationMs ?: 0L, clip.durationMs)
                val frame = if (transition != null) lastFrame(context, videos.getOrNull(index - 1), width, height, true) else null
                val start = clip.startTimeMs
                val end = start + clip.durationMs
                // Divide o clipe onde um texto ou a transição começa ou termina.
                val cuts = mutableListOf(start)
                (texts.flatMap { listOf(it.startTimeMs, it.startTimeMs + it.durationMs) } + (start + fade))
                    .sorted().forEach { if (it - cuts.last() >= 50 && end - it >= 50) cuts += it }
                cuts += end
                cuts.zipWithNext().forEach { (from, to) ->
                    val effects = mutableListOf<Effect>(
                        Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
                    )
                    val color = clip.colorGrading
                    if (color.contrast != 1f) effects += Contrast(color.contrast - 1f)
                    if (color.saturation != 1f) effects +=
                        HslAdjustment.Builder().adjustSaturation((color.saturation - 1f) * 100f).build()
                    if (frame != null && transition != null && from - start < fade) {
                        effects += TransitionEffect(frame, transition.type.shaderId, fade * 1000, (from - start) * 1000)
                    }
                    val visible = texts.filter { from + 25 >= it.startTimeMs && from + 25 < it.startTimeMs + it.durationMs }
                    if (visible.isNotEmpty()) effects += overlay(visible, minOf(width, height))
                    val piece = clip.copy(trimStartMs = clip.trimStartMs + from - start)
                    main.addItem(
                        EditedMediaItem.Builder(mediaItem(piece, to - from))
                            .setRemoveAudio(clip.volume == 0f)
                            .setEffects(Effects(emptyList(), effects))
                            .build()
                    )
                }
            }
            sequences += main.build()
        }

        // Áudios sobrepostos vão para trilhas separadas e são mixados.
        val lanes = mutableListOf<Pair<EditedMediaItemSequence.Builder, Long>>()
        audios.forEach { clip ->
            val duration = minOf(clip.durationMs, totalMs - clip.startTimeMs)
            if (duration <= 0) return@forEach
            var i = lanes.indexOfFirst { it.second <= clip.startTimeMs }
            if (i < 0) {
                lanes += EditedMediaItemSequence.Builder(emptyList<EditedMediaItem>()) to 0L
                i = lanes.lastIndex
            }
            val (track, cursor) = lanes[i]
            if (clip.startTimeMs > cursor) track.addGap((clip.startTimeMs - cursor) * 1000)
            track.addItem(EditedMediaItem.Builder(mediaItem(clip, duration)).setRemoveVideo(true).build())
            lanes[i] = track to clip.startTimeMs + duration
        }
        lanes.forEach { sequences += it.first.build() }

        val composition = Composition.Builder(sequences).experimentalSetForceAudioTrack(true).build()
        val extension = if (audioOnly) "m4a" else "mp4"
        val output = File(context.getExternalFilesDir(null), "export_${System.currentTimeMillis()}.$extension")

        val builder = Transformer.Builder(context).addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                thread {
                    val message = runCatching { publish(output, audioOnly) }
                        .getOrElse { "Exportado, mas não foi para a galeria: ${output.absolutePath}" }
                    Handler(Looper.getMainLooper()).post { onComplete(message) }
                }
            }

            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                onError(exportException.localizedMessage ?: "Erro na exportação")
            }
        })
        builder.setAudioMimeType(MimeTypes.AUDIO_AAC)
        if (!audioOnly) builder.setVideoMimeType(MimeTypes.VIDEO_H264)
        builder.build().start(composition, output.absolutePath)
    }

    private fun overlay(texts: List<ClipItem>, side: Int): OverlayEffect {
        val text = SpannableStringBuilder()
        texts.forEach {
            if (text.isNotEmpty()) text.append("\n")
            val from = text.length
            text.append(it.textContent)
            text.setSpan(FontSpan(typefaceFor(context, it.fontFamilyName)), from, text.length, 0)
        }
        text.setSpan(AbsoluteSizeSpan(side / 12), 0, text.length, 0)
        text.setSpan(ForegroundColorSpan(Color.WHITE), 0, text.length, 0)
        return OverlayEffect(ImmutableList.of<TextureOverlay>(TextOverlay.createStaticTextOverlay(SpannableString(text))))
    }

    private fun mediaItem(clip: ClipItem, durationMs: Long) = MediaItem.Builder()
        .setUri(Uri.parse(clip.uri))
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.trimStartMs)
                .setEndPositionMs(clip.trimStartMs + durationMs)
                .build()
        ).build()

    private fun publish(file: File, audio: Boolean): String {
        if (Build.VERSION.SDK_INT < 29) return "Salvo em ${file.absolutePath}"
        val collection = if (audio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val folder = if (audio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, if (audio) "audio/mp4" else "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/VideoEditorPro")
        }
        val uri = context.contentResolver.insert(collection, values)!!
        context.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        file.delete()
        return "Salvo em $folder/VideoEditorPro"
    }
}
