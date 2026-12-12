package com.seuapp.videoeditor

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.seuapp.videoeditor.data.model.*
import com.seuapp.videoeditor.engine.media.VideoExportManager
import com.seuapp.videoeditor.ui.editor.CapCutStyleTimeline
import com.seuapp.videoeditor.ui.theme.*
import java.util.UUID
import android.content.Intent
import android.media.MediaMetadataRetriever
import com.seuapp.videoeditor.ui.editor.PreviewPlayer

@UnstableApi
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            VideoEditorTheme {
                EditorMainScreen()
            }
        }
    }
}

@UnstableApi
@Composable
fun EditorMainScreen() {
    val context = LocalContext.current
    val exportManager = remember { VideoExportManager(context) }

    var selectedRatio by remember { mutableStateOf(AspectRatio.RATIO_9_16) }
    var currentTimeMs by remember { mutableLongStateOf(0L) }
    var selectedClipId by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf("Pronto para editar") }

    var showExportDialog by remember { mutableStateOf(false) }
    var showTransitionsDialog by remember { mutableStateOf(false) }
    var showFontsDialog by remember { mutableStateOf(false) }

    val clips = remember { mutableStateListOf<ClipItem>() }

    // Mantém os vídeos principais encostados um no outro.
    fun ripple() {
        var t = 0L
        clips.indices.forEach { i ->
            if (clips[i].layerType == LayerType.MAIN_VIDEO) {
                clips[i] = clips[i].copy(startTimeMs = t)
                t += clips[i].durationMs
            }
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            val isAudio = context.contentResolver.getType(it)?.startsWith("audio") == true
            runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val duration = runCatching {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(context, it)
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()
                } finally { r.release() }
            }.getOrNull()
            if (duration == null || duration <= 0) {
                statusMessage = "Não foi possível ler essa mídia"
                return@let
            }
            val newId = UUID.randomUUID().toString()
            clips.add(
                ClipItem(
                    id = newId,
                    title = if (isAudio) "Áudio Importado" else "Clipe Importado",
                    uri = it.toString(),
                    layerType = if (isAudio) LayerType.AUDIO else LayerType.MAIN_VIDEO,
                    startTimeMs = currentTimeMs,
                    durationMs = duration
                )
            )
            ripple()
            selectedClipId = newId
            statusMessage = "Mídia adicionada à timeline"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                AspectRatio.entries.take(4).forEach { ratio ->
                    val active = ratio == selectedRatio
                    FilterChip(
                        selected = active,
                        onClick = { selectedRatio = ratio },
                        label = { Text(ratio.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VibrantOrange,
                            selectedLabelColor = PureWhite,
                            containerColor = DarkSurface,
                            labelColor = MutedGray
                        )
                    )
                }
            }

            Button(
                onClick = { showExportDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Exportar", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(selectedRatio.ratio)
                    .fillMaxHeight()
                    .background(Color.Black, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                val videos = clips.filter { it.layerType == LayerType.MAIN_VIDEO }
                if (videos.isEmpty()) {
                    Text("Toque em + Mídia", color = PureWhite)
                } else {
                    PreviewPlayer(
                        videos,
                        clips.filter { it.layerType == LayerType.AUDIO && it.uri.isNotBlank() },
                        clips.filter { it.layerType == LayerType.TEXT },
                        currentTimeMs, Modifier.fillMaxSize()
                    )
                }
            }
        }
        Text(
            text = "${"%.1f".format(currentTimeMs / 1000.0)}s • $statusMessage",
            color = VibrantOrange, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        clips.find { it.id == selectedClipId && it.layerType == LayerType.TEXT }?.let { selected ->
            OutlinedTextField(
                value = selected.textContent.orEmpty(),
                onValueChange = { clips[clips.indexOf(selected)] = selected.copy(textContent = it) },
                label = { Text("Texto") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            )
        }

        CapCutStyleTimeline(
            clips = clips,
            selectedClipId = selectedClipId,
            onSelectClip = { selectedClipId = it },
            onPositionChangeMs = { currentTimeMs = it }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkSurface)
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            TextButton(onClick = { mediaPicker.launch(arrayOf("video/*", "audio/*")) }) {
                Text("+ Mídia", color = VibrantOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = {
                val index = clips.indexOfFirst { it.id == selectedClipId }
                val target = clips.getOrNull(index)
                val offset = currentTimeMs - (target?.startTimeMs ?: 0L)
                if (target != null && offset >= 300 && offset <= target.durationMs - 300) {
                    clips[index] = target.copy(durationMs = offset)
                    clips.add(
                        index + 1,
                        target.copy(
                            id = UUID.randomUUID().toString(),
                            entryTransition = null,
                            startTimeMs = target.startTimeMs + offset,
                            trimStartMs = target.trimStartMs + offset,
                            durationMs = target.durationMs - offset
                        )
                    )
                    statusMessage = "Clipe dividido"
                } else {
                    statusMessage = "Selecione um clipe e posicione a linha dentro dele"
                }
            }) {
                Text("Dividir", color = PureWhite, fontSize = 11.sp)
            }
            TextButton(onClick = { showFontsDialog = true }) {
                Text("Texto", color = PureWhite, fontSize = 11.sp)
            }
            TextButton(onClick = { showTransitionsDialog = true }) {
                Text("Transição", color = PureWhite, fontSize = 11.sp)
            }
            TextButton(onClick = {
                val selected = clips.find { it.id == selectedClipId }
                if (selected != null && selected.layerType == LayerType.MAIN_VIDEO && selected.volume > 0f) {
                    clips[clips.indexOf(selected)] = selected.copy(volume = 0f)
                    clips.add(
                        ClipItem(
                            id = UUID.randomUUID().toString(),
                            title = "Áudio Extraído",
                            uri = selected.uri,
                            layerType = LayerType.AUDIO,
                            startTimeMs = selected.startTimeMs,
                            durationMs = selected.durationMs,
                            trimStartMs = selected.trimStartMs
                        )
                    )
                    statusMessage = "Áudio extraído para trilha"
                }
            }) {
                Text("Extrair Áudio", color = PureWhite, fontSize = 11.sp)
            }
        }
    }

    if (showTransitionsDialog) {
        AlertDialog(
            onDismissRequest = { showTransitionsDialog = false },
            containerColor = DarkSurface,
            title = { Text("15 Transições Estilo Premiere", color = PureWhite) },
            text = {
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(TransitionType.entries) { transition ->
                        Text(
                            text = transition.displayName,
                            color = PureWhite,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val idx = clips.indexOfFirst { it.id == selectedClipId }
                                    if (idx != -1) {
                                        clips[idx] = clips[idx].copy(
                                            entryTransition = TransitionConfig(transition)
                                        )
                                        statusMessage = "Transição na entrada do clipe: ${transition.displayName}"
                                    }
                                    showTransitionsDialog = false
                                }
                                .padding(vertical = 10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTransitionsDialog = false }) {
                    Text("Fechar", color = VibrantOrange)
                }
            }
        )
    }

    if (showFontsDialog) {
        AlertDialog(
            onDismissRequest = { showFontsDialog = false },
            containerColor = DarkSurface,
            title = { Text("15 Fontes Google Fonts", color = PureWhite) },
            text = {
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(DefaultGoogleFonts.top15Fonts) { font ->
                        Text(
                            text = font,
                            color = PureWhite,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clips.add(
                                        ClipItem(
                                            id = UUID.randomUUID().toString(),
                                            title = "Texto ($font)",
                                            uri = "",
                                            layerType = LayerType.TEXT,
                                            startTimeMs = currentTimeMs,
                                            durationMs = 3000L,
                                            textContent = "Novo Texto",
                                            fontFamilyName = font
                                        )
                                    )
                                    selectedClipId = clips.last().id
                                    statusMessage = "Texto adicionado; edite no campo acima da timeline"
                                    showFontsDialog = false
                                }
                                .padding(vertical = 10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFontsDialog = false }) {
                    Text("+ Google Fonts", color = VibrantOrange)
                }
            }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = DarkSurface,
            title = { Text("Exportar Projeto", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportResolution.entries.forEach { res ->
                        Button(
                            onClick = {
                                showExportDialog = false
                                statusMessage = "Exportando em ${res.label}..."
                                exportManager.exportProject(
                                    clips = clips,
                                    aspectRatio = selectedRatio,
                                    resolution = res,
                                    onComplete = { statusMessage = it },
                                    onError = { err -> statusMessage = err }
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Vídeo ${res.label} (${selectedRatio.label})", color = PureWhite)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showExportDialog = false
                            statusMessage = "Extraindo áudio..."
                            exportManager.exportProject(
                                clips = clips,
                                aspectRatio = selectedRatio,
                                resolution = ExportResolution.HD_720P,
                                audioOnly = true,
                                onComplete = { statusMessage = it },
                                onError = { err -> statusMessage = err }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Exportar Somente Áudio", color = PureWhite)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Cancelar", color = MutedGray)
                }
            }
        )
    }
}
