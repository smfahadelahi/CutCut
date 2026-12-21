package com.cutcut.editor

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { CutCut() } }
    }
}

private fun timestamp(ms: Long): String = "%02d:%02d.%03d".format(ms / 60000, (ms / 1000) % 60, ms % 1000)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun CutCut() {
    val context = LocalContext.current
    val store = remember { ProjectStore(context) }
    var projects by remember { mutableStateOf(store.list()) }
    var selected by remember { mutableStateOf<Project?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var rename by remember { mutableStateOf<Project?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val retriever = MediaMetadataRetriever()
                val duration = try {
                    retriever.setDataSource(context, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                } finally { retriever.release() }
                require(duration > 0) { "Could not read video duration." }
                val project = Project(UUID.randomUUID().toString(), "Untitled project", uri.toString(), duration)
                store.save(project)
                projects = store.list()
                selected = project
            } catch (e: Exception) { error = "Could not import video: ${e.localizedMessage}" }
        }
    }
    if (selected != null) {
        Editor(selected!!, onSave = { p ->
            try { store.save(p); selected = p; projects = store.list() }
            catch (e: Exception) { error = "Save failed: ${e.localizedMessage}" }
        }, onBack = { selected = null; projects = store.list() }, onError = { error = it })
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            Text("CutCut", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { picker.launch(arrayOf("video/*")) }, modifier = Modifier.fillMaxWidth()) { Text("New project · Choose video") }
            Text("Projects", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(projects, key = { it.id }) { p ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text("${timestamp(p.endMs - p.startMs)} · single video")
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { selected = p }) { Text("Open") }
                                TextButton(onClick = { rename = p }) { Text("Rename") }
                                TextButton(onClick = {
                                    try { store.save(store.duplicate(p)); projects = store.list() }
                                    catch (e: Exception) { error = "Duplicate failed: ${e.localizedMessage}" }
                                }) { Text("Duplicate") }
                                TextButton(onClick = { store.delete(p.id); projects = store.list() }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }
    rename?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(onDismissRequest = { rename = null }, title = { Text("Rename project") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                if (name.isNotBlank()) {
                    try { store.save(p.copy(name = name.trim(), updatedAt = System.currentTimeMillis())); projects = store.list(); rename = null }
                    catch (e: Exception) { error = "Rename failed: ${e.localizedMessage}" }
                }
            }) { Text("Save") } }, dismissButton = { TextButton(onClick = { rename = null }) { Text("Cancel") } })
    }
    error?.let { message -> AlertDialog(onDismissRequest = { error = null }, title = { Text("CutCut") }, text = { Text(message) }, confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } }) }
}

private fun clippedMedia(project: Project): MediaItem = MediaItem.Builder().setUri(project.uri)
    .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(project.startMs).setEndPositionMs(project.endMs).build()).build()

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun Editor(project: Project, onSave: (Project) -> Unit, onBack: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { ExoPlayer.Builder(context).build() }
    var position by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var start by remember(project.id) { mutableFloatStateOf(project.startMs.toFloat()) }
    var end by remember(project.id) { mutableFloatStateOf(project.endMs.toFloat()) }
    var transformer by remember { mutableStateOf<Transformer?>(null) }
    var exportFile by remember { mutableStateOf<File?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var sharedUri by remember { mutableStateOf<Uri?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        status = if (granted) "Storage permission granted. Tap Export again." else "Storage permission is required on Android 8 and 9."
    }
    DisposableEffect(player) { onDispose { player.release(); transformer?.cancel(); exportFile?.delete() } }
    LaunchedEffect(project.id, project.startMs, project.endMs) {
        player.setMediaItem(clippedMedia(project)); player.prepare(); position = 0; playing = false
    }
    LaunchedEffect(player) {
        while (true) { position = player.currentPosition; playing = player.isPlaying; delay(100) }
    }
    LaunchedEffect(transformer) {
        val active = transformer ?: return@LaunchedEffect
        val holder = ProgressHolder()
        while (true) {
            if (active.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress = holder.progress
            delay(250)
        }
    }
    fun export() {
        if (Build.VERSION.SDK_INT <= 28 && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE); return
        }
        val temp = File.createTempFile("cutcut-", ".mp4", context.cacheDir)
        // Transformer requires a path that does not already exist.
        temp.delete()
        exportFile = temp
        sharedUri = null; progress = 0; status = "Preparing export…"
        val exporter = Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    transformer = null
                    status = "Saving to Gallery…"
                    scope.launch {
                        try {
                            val uri = withContext(Dispatchers.IO) { saveToGallery(context, temp) }
                            sharedUri = uri; status = "Saved to Gallery"; progress = 100
                        } catch (e: Exception) { status = "Save failed: ${e.localizedMessage}" }
                        finally { temp.delete(); exportFile = null }
                    }
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    transformer = null; temp.delete(); exportFile = null; status = "Export failed: ${exportException.message}"
                }
            }).build()
        transformer = exporter
        try { exporter.start(clippedMedia(project), temp.absolutePath); status = "Exporting…" }
        catch (e: Exception) { transformer = null; temp.delete(); exportFile = null; status = "Export failed: ${e.localizedMessage}" }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack, enabled = transformer == null && status != "Saving to Gallery…") { Text("‹ Projects") }
            Text(project.name, modifier = Modifier.padding(top = 14.dp))
            Button(onClick = { export() }, enabled = transformer == null && status != "Saving to Gallery…") { Text("Export") }
        }
        AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = false } }, modifier = Modifier.fillMaxWidth().weight(1f))
        Text("${timestamp(position)} / ${timestamp(project.endMs - project.startMs)}")
        Slider(value = position.toFloat().coerceIn(0f, (project.endMs - project.startMs).toFloat()),
            onValueChange = { player.seekTo(it.toLong()); position = it.toLong() }, valueRange = 0f..(project.endMs - project.startMs).toFloat())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = { player.seekTo((player.currentPosition - 33).coerceAtLeast(0)) }) { Text("−33 ms") }
            Button(onClick = { if (player.isPlaying) player.pause() else player.play() }) { Text(if (playing) "Pause" else "Play") }
            TextButton(onClick = { player.seekTo((player.currentPosition + 33).coerceAtMost(project.endMs - project.startMs)) }) { Text("+33 ms") }
        }
        Text("Trim start: ${timestamp(start.toLong())}")
        Slider(value = start, onValueChange = { start = it.coerceAtMost(end - 1) }, valueRange = 0f..project.durationMs.toFloat())
        Text("Trim end: ${timestamp(end.toLong())}")
        Slider(value = end, onValueChange = { end = it.coerceAtLeast(start + 1) }, valueRange = 0f..project.durationMs.toFloat())
        Button(onClick = { onSave(project.copy(startMs = start.toLong(), endMs = end.toLong(), updatedAt = System.currentTimeMillis())) },
            enabled = transformer == null && (start.toLong() != project.startMs || end.toLong() != project.endMs), modifier = Modifier.fillMaxWidth()) { Text("Apply trim") }
        status?.let { Text(it) }
        if (transformer != null) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            Text("$progress%")
            TextButton(onClick = { transformer?.cancel(); transformer = null; exportFile?.delete(); exportFile = null; status = "Export cancelled" }) { Text("Cancel export") }
        }
        sharedUri?.let { uri -> TextButton(onClick = {
            val intent = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, "Share video"))
        }) { Text("Share") } }
    }
}

private fun saveToGallery(context: android.content.Context, file: File): Uri {
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "CutCut_${System.currentTimeMillis()}.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CutCut")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore insert failed")
    try {
        val output = resolver.openOutputStream(uri) ?: error("Could not open Gallery file")
        output.use { out -> file.inputStream().use { it.copyTo(out) } }
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear(); values.put(MediaStore.Video.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1) { "Could not finish Gallery save" }
        }
        return uri
    } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
}
