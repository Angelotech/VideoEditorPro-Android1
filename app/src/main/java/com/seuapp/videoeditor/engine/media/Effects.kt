package com.seuapp.videoeditor.engine.media

import android.content.Context
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.opengl.GLES20
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import androidx.media3.common.C
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.seuapp.videoeditor.data.model.ClipItem

fun typefaceFor(context: Context, font: String): Typeface = runCatching {
    Typeface.createFromAsset(context.assets, "fonts/${font.lowercase().replace(" ", "")}.ttf")
}.getOrDefault(Typeface.DEFAULT)

class FontSpan(private val face: Typeface) : MetricAffectingSpan() {
    override fun updateDrawState(paint: TextPaint) { paint.typeface = face }
    override fun updateMeasureState(paint: TextPaint) { paint.typeface = face }
}

/** Último quadro do clipe anterior (ou preto), cortado para o tamanho de saída. */
fun lastFrame(context: Context, clip: ClipItem?, width: Int, height: Int, flip: Boolean): Bitmap {
    val source = clip?.let {
        runCatching {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, Uri.parse(it.uri))
                r.getFrameAtTime((it.trimStartMs + it.durationMs - 50) * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
            } finally { r.release() }
        }.getOrNull()
    }
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(out).apply {
        drawColor(Color.BLACK)
        if (source != null) {
            if (flip) scale(1f, -1f, width / 2f, height / 2f)
            val s = maxOf(width / source.width.toFloat(), height / source.height.toFloat())
            translate((width - source.width * s) / 2, (height - source.height * s) / 2)
            scale(s, s)
            drawBitmap(source, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }
    return out
}

@UnstableApi
class TransitionEffect(
    private val from: Bitmap, private val type: Int,
    private val durationUs: Long, private val offsetUs: Long
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        object : BaseGlShaderProgram(useHdr, 1) {
            private val program = GlProgram(
                "attribute vec4 aPosition; varying vec2 vTexCoord; void main() { gl_Position = aPosition; vTexCoord = aPosition.xy * 0.5 + 0.5; }",
                context.assets.open("shaders/transitions_fragment.glsl").bufferedReader().use { it.readText() }
            ).apply {
                setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
            }
            private val texture = GlUtil.createTexture(from)
            private var first = C.TIME_UNSET

            override fun configure(inputWidth: Int, inputHeight: Int) = Size(inputWidth, inputHeight)

            override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
                if (first == C.TIME_UNSET) first = presentationTimeUs
                program.use()
                program.setSamplerTexIdUniform("uTextureFrom", texture, 0)
                program.setSamplerTexIdUniform("uTextureTo", inputTexId, 1)
                program.setFloatUniform("uProgress", (offsetUs + presentationTimeUs - first) / durationUs.toFloat())
                program.setIntUniform("uTransitionType", type)
                program.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }

            override fun release() {
                super.release()
                program.delete()
                GlUtil.deleteTexture(texture)
            }
        }
}
