package com.seuapp.videoeditor

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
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
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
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

    val past = remember { mutableStateListOf<List<ClipItem>>() }
    val future = remember { mutableStateListOf<List<ClipItem>>() }
    fun snapshot() { past.add(clips.toList()); future.clear() }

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
            snapshot()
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

    var playing by remember { mutableStateOf(false) }
    var followMs by remember { mutableStateOf<Long?>(null) }
    var pendingTransition by remember { mutableStateOf<TransitionType?>(TransitionType.CROSS_DISSOLVE) }
    var applyAll by remember { mutableStateOf(false) }
    var showRatio by remember { mutableStateOf(false) }
    val videos = clips.filter { it.layerType == LayerType.MAIN_VIDEO }
    val totalMs = videos.sumOf { it.durationMs }
    fun time(ms: Long) = "%02d:%02d".format(ms / 60000, ms / 1000 % 60)

    fun restore(from: MutableList<List<ClipItem>>, to: MutableList<List<ClipItem>>) {
        if (from.isEmpty()) return
        playing = false
        to.add(clips.toList())
        clips.clear()
        clips.addAll(from.removeAt(from.lastIndex))
    }

    // Clipe selecionado ou, sem seleção, o vídeo sob a linha.
    fun aimed(): ClipItem? = clips.find { it.id == selectedClipId }
        ?: clips.filter { it.layerType == LayerType.MAIN_VIDEO }.let { main ->
            main.find { currentTimeMs >= it.startTimeMs && currentTimeMs < it.startTimeMs + it.durationMs }
                ?: main.lastOrNull()
        }

    fun split() {
        val target = aimed()
        val index = if (target == null) -1 else clips.indexOf(target)
        val offset = currentTimeMs - (target?.startTimeMs ?: 0L)
        if (target == null || offset < 300 || offset > target.durationMs - 300) {
            statusMessage = "Selecione um clipe e posicione a linha dentro dele"
            return
        }
        snapshot()
        clips[index] = target.copy(durationMs = offset)
        clips.add(index + 1, target.copy(
            id = UUID.randomUUID().toString(), entryTransition = null,
            startTimeMs = target.startTimeMs + offset,
            trimStartMs = target.trimStartMs + offset,
            durationMs = target.durationMs - offset
        ))
        statusMessage = "Clipe dividido"
    }

    fun extractAudio() {
        val selected = aimed()
        if (selected == null || selected.layerType != LayerType.MAIN_VIDEO || selected.volume == 0f) {
            statusMessage = "Selecione um vídeo com áudio"
            return
        }
        snapshot()
        clips[clips.indexOf(selected)] = selected.copy(volume = 0f)
        clips.add(ClipItem(
            id = UUID.randomUUID().toString(), title = "Áudio Extraído", uri = selected.uri,
            layerType = LayerType.AUDIO, startTimeMs = selected.startTimeMs,
            durationMs = selected.durationMs, trimStartMs = selected.trimStartMs
        ))
        statusMessage = "Áudio extraído"
    }

    fun delete() {
        val target = aimed()
        if (target == null) { statusMessage = "Nada para excluir"; return }
        snapshot()
        playing = false
        clips.remove(target)
        selectedClipId = null
        ripple()
        statusMessage = "Clipe excluído"
    }

    fun export(res: ExportResolution, audioOnly: Boolean) {
        showExportDialog = false
        playing = false
        statusMessage = "Exportando..."
        exportManager.exportProject(
            clips = clips.toList(), aspectRatio = selectedRatio, resolution = res, audioOnly = audioOnly,
            onComplete = { statusMessage = it }, onError = { statusMessage = it }
        )
    }

    Column(Modifier.fillMaxSize().background(DarkBackground).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Meu projeto", color = PureWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Button(onClick = { showExportDialog = true }) { Text("Exportar", color = DarkBackground, fontWeight = FontWeight.Bold) }
        }

        Box(Modifier.weight(1f).fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.aspectRatio(selectedRatio.ratio, matchHeightConstraintsFirst = selectedRatio.ratio < 1f)
                    .background(Color.Black, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (videos.isEmpty()) Text("Toque em Mídia", color = PureWhite)
                else PreviewPlayer(
                    videos,
                    clips.filter { it.layerType == LayerType.AUDIO && it.uri.isNotBlank() },
                    clips.filter { it.layerType == LayerType.TEXT },
                    currentTimeMs, playing,
                    onPlayback = { followMs = it },
                    onEnded = { playing = false },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${time(currentTimeMs)} / ${time(totalMs)}", color = MutedGray, fontSize = 13.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { if (videos.isNotEmpty()) playing = !playing }) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Reproduzir ou pausar", tint = PureWhite)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { restore(past, future) }, enabled = past.isNotEmpty()) { Icon(Icons.Default.Undo, "Desfazer") }
                IconButton(onClick = { restore(future, past) }, enabled = future.isNotEmpty()) { Icon(Icons.Default.Redo, "Refazer") }
            }
        }
        Text(statusMessage, color = VibrantOrange, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))

        clips.find { it.id == selectedClipId && it.layerType == LayerType.TEXT }?.let { selected ->
            OutlinedTextField(
                value = selected.textContent.orEmpty(),
                onValueChange = { clips[clips.indexOf(selected)] = selected.copy(textContent = it) },
                label = { Text("Texto") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
        }

        CapCutStyleTimeline(
            clips = clips,
            selectedClipId = selectedClipId,
            followMs = if (playing) followMs else null,
            onSelectClip = { selectedClipId = it },
            onPositionChangeMs = { currentTimeMs = it },
            onAddVideo = { playing = false; mediaPicker.launch(arrayOf("video/*")) },
            onAddAudio = { playing = false; mediaPicker.launch(arrayOf("audio/*")) },
            onAddText = { showFontsDialog = true }
        )

        Row(Modifier.fillMaxWidth().background(DarkSurface).horizontalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
            Tool("Dividir", Icons.Default.ContentCut) { split() }
            Tool("Áudio", Icons.Default.MusicNote) { playing = false; mediaPicker.launch(arrayOf("audio/*")) }
            Tool("Texto", Icons.Default.TextFields) { showFontsDialog = true }
            Tool("Transição", Icons.Default.SwapHoriz) { showTransitionsDialog = true }
            Tool("Extrair", Icons.Default.GraphicEq) { extractAudio() }
            Tool("Proporção", Icons.Default.Crop) { showRatio = true }
            Tool("Excluir", Icons.Default.Delete) { delete() }
        }
    }

    if (showRatio) Sheet("Proporção", { showRatio = false }) {
        AspectRatio.entries.forEach { r ->
            SheetRow(r.label, if (r == selectedRatio) "Atual" else "") { selectedRatio = r; showRatio = false }
        }
    }

    if (showTransitionsDialog) Sheet("Transição de entrada", { showTransitionsDialog = false }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(applyAll, { applyAll = it })
            Text("Aplicar a tudo", color = PureWhite)
        }
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.height(300.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(listOf<TransitionType?>(null) + TransitionType.entries) { t ->
                Box(
                    Modifier.height(72.dp).background(DarkSurfaceVariant, RoundedCornerShape(12.dp))
                        .border(2.dp, if (t == pendingTransition) VibrantOrange else DarkSurfaceVariant, RoundedCornerShape(12.dp))
                        .clickable { pendingTransition = t }.padding(6.dp),
                    contentAlignment = Alignment.Center
                ) { Text(t?.displayName ?: "Nenhuma", color = PureWhite, fontSize = 12.sp, textAlign = TextAlign.Center) }
            }
        }
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            val target = aimed()?.takeIf { it.layerType == LayerType.MAIN_VIDEO }
            if (target == null && !applyAll) statusMessage = "Adicione um vídeo primeiro"
            else {
                snapshot()
                val config = pendingTransition?.let { TransitionConfig(it) }
                clips.indices.forEach { i ->
                    val c = clips[i]
                    if (c.layerType == LayerType.MAIN_VIDEO && (applyAll || c.id == target?.id))
                        clips[i] = c.copy(entryTransition = config)
                }
                statusMessage = "Transição: ${pendingTransition?.displayName ?: "nenhuma"}"
            }
            showTransitionsDialog = false
        }) { Text("Aplicar", color = DarkBackground, fontWeight = FontWeight.Bold) }
    }

    if (showFontsDialog) Sheet("Escolha a fonte", { showFontsDialog = false }) {
        LazyColumn(Modifier.height(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DefaultGoogleFonts.top15Fonts) { font ->
                SheetRow(font, "") {
                    val id = UUID.randomUUID().toString()
                    snapshot()
                    clips.add(ClipItem(
                        id = id, title = "Texto ($font)", uri = "", layerType = LayerType.TEXT,
                        startTimeMs = currentTimeMs, durationMs = 3000L,
                        textContent = "Novo Texto", fontFamilyName = font
                    ))
                    selectedClipId = id
                    showFontsDialog = false
                }
            }
        }
    }

    if (showExportDialog) Sheet("Exportar vídeo", { showExportDialog = false }) {
        SheetRow("720p", "Arquivo menor") { export(ExportResolution.HD_720P, false) }
        SheetRow("1080p", "Recomendado") { export(ExportResolution.FHD_1080P, false) }
        SheetRow("4K", "Máxima qualidade") { export(ExportResolution.UHD_4K, false) }
        SheetRow("Somente áudio", "M4A") { export(ExportResolution.HD_720P, true) }
    }
}

@Composable
private fun RowScope.Tool(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        Modifier.width(76.dp).height(56.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = PureWhite)
        Text(label, color = PureWhite, fontSize = 11.sp, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = DarkSurface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = PureWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun SheetRow(title: String, note: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).background(DarkSurfaceVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = PureWhite, fontWeight = FontWeight.Bold)
        Text(note, color = MutedGray, fontSize = 13.sp)
    }
}
