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
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import com.cutcut.model.Clip
import com.cutcut.model.MediaType
import com.cutcut.model.AspectRatio
import com.cutcut.timeline.Timeline
import com.cutcut.timeline.ThumbnailSampling
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.effect.Presentation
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

private fun importClip(context: android.content.Context, uri: Uri): Clip {
    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val mime = context.contentResolver.getType(uri)
    val isImage = mime?.startsWith("image/") == true
    val duration = if (isImage) 3000L else {
        require(mime == null || mime.startsWith("video/")) { "Unsupported media type: $mime" }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally { retriever.release() }
    }
    require(duration > 0) { "Could not read media duration" }
    return Clip(UUID.randomUUID().toString(), uri.toString(), 0, duration,
        mediaType = if (isImage) MediaType.IMAGE else MediaType.VIDEO, mimeType = mime)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun CutCut() {
    val context = LocalContext.current
    val store = remember { ProjectStore(context) }
    var projects by remember { mutableStateOf(store.list()) }
    var selected by remember { mutableStateOf<Project?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var rename by remember { mutableStateOf<Project?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            try {
                val imported = uris.map { importClip(context, it) }
                var project = newProject(imported.first())
                imported.drop(1).forEach { clip -> project = project.copy(timeline = Timeline.append(project.timeline, MAIN_TRACK, clip)) }
                store.save(project)
                projects = store.list()
                selected = project
            } catch (e: Exception) { error = "Could not import media: ${e.localizedMessage}" }
        }
    }
    if (selected != null) {
        Editor(selected!!, store = store, onBack = { selected = null; projects = store.list() }, onError = { error = it })
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            Text("CutCut", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { picker.launch(arrayOf("video/*", "image/*")) }, modifier = Modifier.fillMaxWidth()) { Text("New project · Choose media") }
            Text("Projects", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(projects, key = { it.id }) { p ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text("${timestamp(p.durationMs)} · ${p.clips.size} clips")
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
                    try { store.save(p.copy(timeline = p.timeline.copy(name = name.trim()), updatedAt = System.currentTimeMillis())); projects = store.list(); rename = null }
                    catch (e: Exception) { error = "Rename failed: ${e.localizedMessage}" }
                }
            }) { Text("Save") } }, dismissButton = { TextButton(onClick = { rename = null }) { Text("Cancel") } })
    }
    error?.let { message -> AlertDialog(onDismissRequest = { error = null }, title = { Text("CutCut") }, text = { Text(message) }, confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } }) }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun clippedMedia(clip: Clip): MediaItem {
    val builder = MediaItem.Builder().setUri(clip.sourceUri).setMimeType(clip.mimeType)
    if (clip.mediaType == MediaType.IMAGE) builder.setImageDurationMs(clip.duration)
    else builder.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(clip.sourceIn)
        .setEndPositionMs(Math.addExact(clip.sourceIn, clip.duration)).build())
    return builder.build()
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun presentation(ratio: AspectRatio): Presentation =
    Presentation.createForWidthAndHeight(ratio.canvasWidth, ratio.canvasHeight, Presentation.LAYOUT_SCALE_TO_FIT)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun Editor(initial: Project, store: ProjectStore, onBack: () -> Unit, onError: (String) -> Unit) {
    val owner = remember(initial.id) { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    val vm: EditorViewModel = viewModel(viewModelStoreOwner = owner, key = "editor-${initial.id}", factory = EditorViewModel.Factory(initial, store))
    val project = vm.project
    val clips = project.clips
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val thumbnails = remember(context) { ThumbnailRepository(context) }
    val previewGain = remember { GainAudioProcessor() }
    val player = remember { ExoPlayer.Builder(context, PreviewRenderersFactory(context, previewGain)).build() }
    var position by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf(clips.firstOrNull()?.id) }
    var trimClip by remember { mutableStateOf<Clip?>(null) }
    var durationClip by remember { mutableStateOf<Clip?>(null) }
    var showRatios by remember { mutableStateOf(false) }
    var volumeClipId by remember { mutableStateOf<String?>(null) }
    var previewVolumeOverride by remember { mutableStateOf<Pair<String, Float>?>(null) }
    val latestClips by rememberUpdatedState(clips)
    val latestOverride by rememberUpdatedState(previewVolumeOverride)
    var transformer by remember { mutableStateOf<Transformer?>(null) }
    var exportFile by remember { mutableStateOf<File?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var sharedUri by remember { mutableStateOf<Uri?>(null) }
    val busy = transformer != null || status == "Saving to Gallery…"
    val selectedClip = clips.firstOrNull { it.id == selectedId }
    fun perform(edit: () -> Unit) {
        try { edit() } catch (e: Exception) { onError("Edit failed: ${e.localizedMessage}") }
    }
    fun seek(ms: Long) {
        if (clips.isEmpty()) return
        val target = ms.coerceIn(0L, project.durationMs)
        val index = clips.indexOfFirst { target < it.end }.let { if (it < 0) clips.lastIndex else it }
        previewGain.gain = clipGain(clips[index], previewVolumeOverride)
        player.seekTo(index, (target - clips[index].start).coerceIn(0L, clips[index].duration))
        position = target
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            try {
                val imported = uris.map { importClip(context, it) }
                vm.edit { timeline -> imported.fold(timeline) { result, clip -> Timeline.append(result, MAIN_TRACK, clip) } }
                selectedId = imported.last().id
            } catch (e: Exception) { onError("Could not import media: ${e.localizedMessage}") }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        status = if (granted) "Storage permission granted. Tap Export again." else "Storage permission is required on Android 8 and 9."
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { onError("Preview failed: ${error.message}") }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                previewGain.gain = clipGain(latestClips.getOrNull(player.currentMediaItemIndex), latestOverride)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release(); transformer?.cancel(); exportFile?.delete() }
    }
    // Gain edits must not rebuild or pause the playlist.
    val playbackClips = clips.map { it.copy(volume = 1f, isMuted = false) }
    LaunchedEffect(playbackClips, project.timeline.aspectRatio) {
        val target = position.coerceIn(0L, project.durationMs)
        player.setVideoEffects(listOf(presentation(project.timeline.aspectRatio)))
        player.setMediaItems(clips.map(::clippedMedia))
        if (clips.isNotEmpty()) {
            val index = clips.indexOfFirst { target < it.end }.let { if (it < 0) clips.lastIndex else it }
            previewGain.gain = clipGain(clips[index], previewVolumeOverride)
            player.seekTo(index, (target - clips[index].start).coerceIn(0L, clips[index].duration))
            player.prepare()
        }
        player.pause(); position = target; playing = false
        if (selectedId !in clips.map { it.id }) selectedId = clips.firstOrNull()?.id
    }
    LaunchedEffect(clips, previewVolumeOverride) {
        previewGain.gain = clipGain(clips.getOrNull(player.currentMediaItemIndex), previewVolumeOverride)
    }
    LaunchedEffect(player, project.timeline) {
        while (true) {
            val clip = clips.getOrNull(player.currentMediaItemIndex)
            if (clip != null) position = (clip.start + player.currentPosition).coerceAtMost(clip.end)
            playing = player.isPlaying
            delay(100)
        }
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
        if (clips.isEmpty()) return
        if (Build.VERSION.SDK_INT <= 28 && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE); return
        }
        val temp = File.createTempFile("cutcut-", ".mp4", context.cacheDir)
        temp.delete(); exportFile = temp; sharedUri = null; progress = 0; status = "Preparing export…"
        val exporter = Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    transformer = null; status = "Saving to Gallery…"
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
        try {
            val items = clips.map { clip ->
                val audio = if (clip.mediaType == MediaType.VIDEO)
                    listOf<androidx.media3.common.audio.AudioProcessor>(GainAudioProcessor(clipGain(clip))) else emptyList()
                val effects = Effects(audio, listOf(presentation(project.timeline.aspectRatio)))
                val builder = EditedMediaItem.Builder(clippedMedia(clip)).setEffects(effects)
                if (clip.mediaType == MediaType.IMAGE) builder.setFrameRate(30)
                builder.build()
            }
            val composition = Composition.Builder(EditedMediaItemSequence.Builder(items).build()).experimentalSetForceAudioTrack(true).build()
            exporter.start(composition, temp.absolutePath); status = "Exporting…"
        } catch (e: Exception) { transformer = null; temp.delete(); exportFile = null; status = "Export failed: ${e.localizedMessage}" }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack, enabled = !busy) { Text("‹ Projects") }
            Box {
                TextButton(onClick = { showRatios = true }, enabled = !busy) { Text(project.timeline.aspectRatio.label) }
                DropdownMenu(expanded = showRatios, onDismissRequest = { showRatios = false }) {
                    AspectRatio.entries.forEach { ratio -> DropdownMenuItem(text = { Text(ratio.label) }, onClick = {
                        perform { vm.edit { Timeline.setAspectRatio(it, ratio) } }; showRatios = false
                    }) }
                }
            }
            TextButton(onClick = { perform { vm.undo() } }, enabled = !busy && vm.canUndo) { Text("Undo") }
            TextButton(onClick = { perform { vm.redo() } }, enabled = !busy && vm.canRedo) { Text("Redo") }
            Button(onClick = { export() }, enabled = !busy && clips.isNotEmpty()) { Text("Export") }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).background(Color.Black), contentAlignment = Alignment.Center) {
            val ratio = project.timeline.aspectRatio.canvasWidth.toFloat() / project.timeline.aspectRatio.canvasHeight
            val width = minOf(maxWidth, maxHeight * ratio)
            AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = false } },
                modifier = Modifier.width(width).height(width / ratio))
        }
        Text("${timestamp(position)} / ${timestamp(project.durationMs)}")
        if (clips.isNotEmpty()) Slider(value = position.toFloat().coerceIn(0f, project.durationMs.toFloat()),
            onValueChange = { seek(it.toLong()) }, valueRange = 0f..project.durationMs.toFloat())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = { seek(position - 33) }, enabled = clips.isNotEmpty()) { Text("−33 ms") }
            Button(onClick = { if (player.isPlaying) player.pause() else player.play() }, enabled = clips.isNotEmpty()) { Text(if (playing) "Pause" else "Play") }
            TextButton(onClick = { seek(position + 33) }, enabled = clips.isNotEmpty()) { Text("+33 ms") }
            TextButton(onClick = { picker.launch(arrayOf("video/*", "image/*")) }, enabled = !busy) { Text("+ Media") }
        }
        Text("Clips · tap to select and seek", style = MaterialTheme.typography.labelMedium)
        LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(clips.size, key = { clips[it].id }) { index ->
                val clip = clips[index]
                Column(Modifier.width(156.dp)
                    .border(2.dp, if (clip.id == selectedId) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { selectedId = clip.id; seek(clip.start) }
                    .background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(Modifier.fillMaxWidth().height(50.dp)) {
                        val samples = if (clip.mediaType == MediaType.IMAGE) 1 else ThumbnailSampling.VIDEO_SAMPLES
                        repeat(samples) { sampleIndex ->
                            val bitmap by produceState<android.graphics.Bitmap?>(null, clip.sourceUri, clip.mediaType,
                                clip.sourceIn, clip.duration, sampleIndex) {
                                value = thumbnails.load(clip, sampleIndex)
                            }
                            Box(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center) {
                                bitmap?.let {
                                    Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                    val badge = when {
                        clip.mediaType == MediaType.IMAGE -> "Image"
                        clip.isMuted -> "Muted"
                        clip.volume != 1f -> "${(clip.volume * 100).toInt()}%"
                        else -> "Video"
                    }
                    Text("${index + 1} · $badge · ${timestamp(clip.duration)}",
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            TextButton(onClick = { selectedClip?.let { clip -> perform { vm.edit { Timeline.split(it, MAIN_TRACK, clip.id, position, UUID.randomUUID().toString()) } } } },
                enabled = !busy && selectedClip != null && position > selectedClip.start && position < selectedClip.end &&
                    (selectedClip.mediaType != MediaType.IMAGE || (position - selectedClip.start >= 500 && selectedClip.end - position >= 500))) { Text("Split") }
            TextButton(onClick = { trimClip = selectedClip }, enabled = !busy && selectedClip != null) { Text("Trim") }
            if (selectedClip?.mediaType == MediaType.IMAGE) TextButton(onClick = { durationClip = selectedClip }, enabled = !busy) { Text("Duration") }
            if (selectedClip?.mediaType == MediaType.VIDEO) TextButton(onClick = { volumeClipId = selectedClip.id }, enabled = !busy) { Text("Volume") }
            TextButton(onClick = { selectedClip?.let { clip -> perform { vm.edit { Timeline.rippleDelete(it, MAIN_TRACK, clip.id) } } } }, enabled = !busy && selectedClip != null) { Text("Delete") }
            TextButton(onClick = { selectedClip?.let { clip -> perform { vm.edit { Timeline.move(it, MAIN_TRACK, clip.id, -1) } } } }, enabled = !busy && selectedClip != null && clips.indexOf(selectedClip) > 0) { Text("← Move") }
            TextButton(onClick = { selectedClip?.let { clip -> perform { vm.edit { Timeline.move(it, MAIN_TRACK, clip.id, 1) } } } }, enabled = !busy && selectedClip != null && clips.indexOf(selectedClip) < clips.lastIndex) { Text("Move →") }
        }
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
    clips.firstOrNull { it.id == volumeClipId && it.mediaType == MediaType.VIDEO }?.let { clip ->
        var draft by remember(clip.id) { mutableFloatStateOf(clip.volume) }
        fun dismissVolume() { previewVolumeOverride = null; volumeClipId = null }
        AlertDialog(onDismissRequest = { dismissVolume() }, title = { Text("Clip volume") },
            text = { Column {
                Text("${(draft * 100).toInt()}%" + if (clip.isMuted) " · Muted" else "")
                Slider(value = draft, onValueChange = {
                    draft = it
                    previewVolumeOverride = clip.id to it
                }, onValueChangeFinished = {
                    perform { vm.edit { Timeline.setVolume(it, MAIN_TRACK, clip.id, draft) } }
                    previewVolumeOverride = null
                }, valueRange = 0f..2f)
                Row {
                    TextButton(onClick = { perform { vm.edit { Timeline.toggleMute(it, MAIN_TRACK, clip.id) } } }) {
                        Text(if (clip.isMuted) "Unmute" else "Mute")
                    }
                    TextButton(onClick = {
                        draft = 1f
                        perform { vm.edit { Timeline.setVolume(it, MAIN_TRACK, clip.id, 1f) } }
                        previewVolumeOverride = null
                    }) { Text("Reset 100%") }
                }
            } },
            confirmButton = { TextButton(onClick = { dismissVolume() }) { Text("Done") } })
    }
    durationClip?.let { clip ->
        var duration by remember(clip.id) { mutableFloatStateOf(clip.duration.toFloat()) }
        AlertDialog(onDismissRequest = { durationClip = null }, title = { Text("Image duration") },
            text = { Column {
                Text(timestamp(duration.toLong()))
                Slider(value = duration, onValueChange = { duration = it }, valueRange = 500f..30_000f)
            } },
            confirmButton = { TextButton(onClick = {
                perform { vm.edit { Timeline.resizeImage(it, MAIN_TRACK, clip.id, duration.toLong()) } }
                durationClip = null
            }) { Text("Apply") } }, dismissButton = { TextButton(onClick = { durationClip = null }) { Text("Cancel") } })
    }
    trimClip?.let { clip ->
        var start by remember(clip.id) { mutableFloatStateOf(0f) }
        var end by remember(clip.id) { mutableFloatStateOf(clip.duration.toFloat()) }
        val minimum = if (clip.mediaType == MediaType.IMAGE) 500f else 1f
        AlertDialog(onDismissRequest = { trimClip = null }, title = { Text("Trim clip") },
            text = { Column {
                Text("Start: ${timestamp(start.toLong())}")
                Slider(value = start, onValueChange = { start = it.coerceAtMost(end - minimum) }, valueRange = 0f..clip.duration.toFloat())
                Text("End: ${timestamp(end.toLong())}")
                Slider(value = end, onValueChange = { end = it.coerceAtLeast(start + minimum) }, valueRange = 0f..clip.duration.toFloat())
            } },
            confirmButton = { TextButton(onClick = {
                perform { vm.edit { Timeline.rippleTrim(it, MAIN_TRACK, clip.id, clip.start + start.toLong(), clip.start + end.toLong()) } }
                trimClip = null
            }) { Text("Apply") } }, dismissButton = { TextButton(onClick = { trimClip = null }) { Text("Cancel") } })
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
