package com.filmritual.camera

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal data class AlbumPhoto(val uri: Uri, val name: String)
internal val Context.isDuoXiaomi get() = packageName.removeSuffix(".dev") == "org.codeaurora.snapcam"
internal fun curtaynPhotoDirectory(context: Context): String = when (context.packageName.removeSuffix(".dev")) {
    "com.filmritual.camera.duo" -> "Pictures/Curtayn Duo"
    "org.codeaurora.snapcam" -> "Pictures/Curtayn Duo Xiaomi"
    "com.filmritual.camera.cube" -> "Pictures/Curtayn CUBE"
    else -> "Pictures/过片"
}

/** Android 10+ grants access to this app's own MediaStore images without a broad library permission. */
internal fun readOwnAlbum(context: Context): List<AlbumPhoto> {
    val rows = mutableListOf<Pair<Long, AlbumPhoto>>()
    fun read(collection: Uri, directory: String) {
        val fields = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.RELATIVE_PATH)
        context.contentResolver.query(collection, fields, "is_pending = 0 AND relative_path = ?",
            arrayOf("$directory/"), "date_added DESC, _id DESC")?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(3)?.trimEnd('/') != directory) continue
                rows += cursor.getLong(2) to AlbumPhoto(ContentUris.withAppendedId(collection, cursor.getLong(0)),
                    cursor.getString(1).orEmpty())
            }
        }
    }
    read(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, curtaynPhotoDirectory(context))
    read(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, movieDirectory(context))
    return rows.sortedByDescending { it.first }.map { it.second }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhotoAlbum(start: Uri?, close: () -> Unit, onDeleted: (Set<Uri>) -> Unit = {}, app: MainActivity? = null, pickOnOpen: Boolean = false) {
    val context = LocalContext.current
    var photos by remember { mutableStateOf<List<AlbumPhoto>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var selected by remember(start) { mutableStateOf(start) }
    var selecting by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(emptySet<Uri>()) }
    var confirm by remember { mutableStateOf(emptyList<Uri>()) }
    var deleting by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var consentUris by remember { mutableStateOf(emptyList<Uri>()) }
    val scope = rememberCoroutineScope()
    var sources by remember { mutableStateOf(emptyList<Uri>()) }
    var opening by rememberSaveable { mutableStateOf(pickOnOpen) }
    var requestedPicker by rememberSaveable { mutableStateOf(false) }
    var returnHome by rememberSaveable { mutableStateOf(pickOnOpen) }
    var movieUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    fun route(requested: List<Uri>) {
        notice = null
        scope.launch {
            val videoCount = withContext(Dispatchers.IO) {
                requested.count { uri -> uri.isAlbumMovie || runCatching {
                    context.contentResolver.getType(uri)?.startsWith("video/") == true
                }.getOrDefault(false) }
            }
            when {
                videoCount > 0 && requested.size != 1 -> notice = "请选择一段视频，或单独选择照片"
                videoCount == 1 -> movieUri = requested.single()
                requested.size > MAX_IMPORT -> notice = "一次最多选择 12 张，请重新选择"
                requested.isNotEmpty() -> sources = requested
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_IMPORT)) { uris ->
        if (opening && uris.isEmpty()) close()
        opening = false
        route(uris.distinct())
    }
    val movies = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { movieUri = uri; notice = null }
    }
    fun pickPhotos() {
        val type = if (opening) ActivityResultContracts.PickVisualMedia.ImageAndVideo else ActivityResultContracts.PickVisualMedia.ImageOnly
        runCatching { picker.launch(PickVisualMediaRequest(type)) }
            .onFailure { opening = false; notice = "无法打开选图器" }
    }
    if (opening) {
        LaunchedEffect(Unit) {
            if (!requestedPicker) {
                requestedPicker = true
                pickPhotos()
            }
        }
        return
    }
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) onDeleted(consentUris.toSet())
        else notice = "已取消删除"
        consentUris = emptyList(); deleting = false; checked = emptySet(); retry++
    }
    LaunchedEffect(retry) {
        failed = false
        val result = withContext(Dispatchers.IO) { runCatching { readOwnAlbum(context) } }
        photos = result.getOrElse { failed = true; emptyList() }
        val remaining = photos.orEmpty().mapTo(mutableSetOf()) { it.uri }
        checked = checked.intersect(remaining)
        if (selected !in remaining) selected = photos.orEmpty().firstOrNull { it.uri.lastPathSegment == selected?.lastPathSegment }?.uri
    }
    val clip = movieUri
    if (app != null && clip != null) {
        MovieLab(app, clip, { if (returnHome) close() else movieUri = null }) { output, film ->
            app.lookArrangement.used(film.key)
            app.movie.last = output
            movieUri = null
            returnHome = false
            selected = output
            checked = emptySet()
            selecting = false
            notice = "已另存视频副本"
            retry++
        }
        return
    }
    if (app != null && sources.isNotEmpty()) {
        ImportPhotosDialog(app, sources, { if (returnHome) close() else sources = emptyList() }) { result, film ->
            returnHome = false
            val total = sources.size
            sources = emptyList()
            selecting = false
            checked = emptySet()
            if (result.saved.isNotEmpty()) {
                app.lookArrangement.used(film.key)
                selected = result.saved.last().uri.takeIf { result.saved.size == 1 }
                retry++
            }
            notice = listOfNotNull(
                app.text("已另存") + " " + result.saved.size + " / " + total,
                if (result.failed.isEmpty()) null else app.text("未处理的序号") + " " + result.failed.joinToString(", "),
                if (result.stopped) app.text("已停止") else null
            ).joinToString("  ·  ")
        }
        return
    }
    var immersive by remember(selected) { mutableStateOf(false) }
    fun back() { if (deleting) return; if (immersive) immersive = false else if (selected != null) selected = null else if (selecting) { selecting = false; checked = emptySet() } else close() }
    Dialog(::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler(onBack = ::back)
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()
            .padding(if (selected == null) 10.dp else 0.dp).testTag("photo-album")) {
            if (!immersive) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Control("相册", { selected = null })
                Spacer(Modifier.weight(1f))
                if (selected == null) Control(if (selecting) "取消选择" else "选择", {
                    selecting = !selecting; checked = emptySet()
                }, enabled = !deleting && !photos.isNullOrEmpty())
                Spacer(Modifier.width(10.dp))
                Control("关闭", close, enabled = !deleting)
            }
            if (app != null && !selecting && selected == null) {
                Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Control("导入照片", ::pickPhotos, selected = true, enabled = !deleting && !app.busy)
                    Control("导入视频", {
                        runCatching { movies.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
                            .onFailure { notice = "无法打开选图器" }
                    }, enabled = !deleting && !app.movie.busy)
                }
            }
            if (selecting && selected == null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FilmText("已选择 ${checked.size} / ${photos?.size ?: 0}", Modifier.weight(1f), color = paper, fontSize = 13.sp)
                Control(if (checked.size == photos?.size) "取消全选" else "全选", {
                    checked = if (checked.size == photos?.size) emptySet() else photos.orEmpty().mapTo(mutableSetOf()) { it.uri }
                }, enabled = !deleting)
            }
            if (!immersive) notice?.let { FilmText(it, color = brass, fontSize = 12.sp) }
            val current = selected
            if (current != null) {
                if (current.isAlbumMovie) MoviePlayer(current, Modifier.weight(1f).fillMaxWidth())
                else ReviewPhoto(current, Modifier.weight(1f).fillMaxWidth()) { immersive = !immersive }
                if (!immersive) {
                    val index = photos?.indexOfFirst { it.uri == current } ?: -1
                    Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Control("上一张", { photos?.getOrNull(index - 1)?.let { selected = it.uri } }, enabled = index > 0)
                        if (app != null) Control("影像暗房", { if (current.isAlbumMovie) movieUri = current else sources = listOf(current) }, enabled = !deleting)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            FilmText(if (index >= 0) "${index + 1}/${photos?.size}" else "",
                                color = muted, fontSize = 11.sp, maxLines = 1)
                        }
                        Control("删除", { confirm = listOf(current) }, enabled = !deleting, selected = true)
                        Control("下一张", { photos?.getOrNull(index + 1)?.let { selected = it.uri } }, enabled = index >= 0 && index < (photos?.lastIndex ?: 0))
                    }
                }
            } else if (photos.isNullOrEmpty()) {
                Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    FilmText(when { failed -> "相册暂时无法读取"; photos == null -> "正在读取照片…"; else -> "还没有照片" }, color = paper)
                    if (failed) Control("重试", { photos = null; retry++ })
                }
            } else LazyVerticalGrid(GridCells.Adaptive(92.dp), Modifier.weight(1f).padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(photos.orEmpty(), key = { it.uri.toString() }) { photo ->
                    Box(Modifier.aspectRatio(1f).testTag("album-photo-${photo.uri.lastPathSegment}")
                        .border(if (photo.uri in checked) 3.dp else 0.dp, brass)
                        .combinedClickable(role = Role.Button, onClickLabel = photo.name,
                            onLongClick = { selecting = true; checked = checked + photo.uri },
                            onClick = { if (selecting) checked = if (photo.uri in checked) checked - photo.uri else checked + photo.uri else selected = photo.uri })) {
                        AlbumImage(photo.uri, false, Modifier.fillMaxSize())
                        if (photo.uri.isAlbumMovie) FilmText("▶  MP4", Modifier.align(Alignment.BottomStart)
                            .background(ink.copy(alpha = .8f)).padding(4.dp), color = paper, fontSize = 11.sp)
                        if (selecting) FilmText(if (photo.uri in checked) "✓" else "○", Modifier.align(Alignment.TopEnd).background(ink).padding(5.dp), color = brass, fontSize = 19.sp)
                    }
                }
            }
            if (selecting && selected == null && app != null) {
                Control("影像暗房", {
                    route(checked.toList())
                }, enabled = !deleting && checked.isNotEmpty())
            }
            if (selecting && selected == null) Control(if (deleting) "正在删除…" else "删除所选 (${checked.size})",
                { confirm = checked.toList() }, selected = true, enabled = !deleting && checked.isNotEmpty())
        }
        if (confirm.isNotEmpty()) AlertDialog(onDismissRequest = { if (!deleting) confirm = emptyList() },
            title = { FilmText(if (confirm.any { it.isAlbumMovie }) "删除所选文件" else "删除照片", color = paper) },
            text = { FilmText(if (confirm.any { it.isAlbumMovie }) {
                if (app?.uiLanguage == UiLanguage.EN) "Delete ${confirm.size} file(s) permanently?" else "删除 ${confirm.size} 个文件？此操作无法撤销。"
            } else "删除 ${confirm.size} 张照片？此操作无法撤销。", color = paper) },
            confirmButton = { TextButton({
                val requested = confirm; confirm = emptyList(); deleting = true; notice = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) { runCatching { deleteAlbumPhotos(context, requested) } }
                    result.onSuccess { removed ->
                        onDeleted(removed.deleted)
                        if (removed.failed.isNotEmpty()) notice = "部分照片未能删除，请重试"
                        if (removed.consent.isNotEmpty()) {
                            consentUris = removed.consent
                            runCatching { consentLauncher.launch(IntentSenderRequest.Builder(MediaStore.createDeleteRequest(context.contentResolver, removed.consent).intentSender).build()) }
                                .onFailure { notice = "删除需要系统授权，请重试"; consentUris = emptyList(); deleting = false }
                        } else deleting = false
                    }.onFailure { notice = "删除失败，请重试"; deleting = false }
                    checked = emptySet(); retry++
                }
            }, enabled = !deleting, modifier = Modifier.testTag("album-delete-confirm")) { FilmText("删除") } },
            dismissButton = { TextButton({ confirm = emptyList() }) { FilmText("取消") } })
    }
}

@Composable
internal fun AlbumImage(uri: Uri, full: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, uri, full) {
        value = withContext(Dispatchers.IO) { runCatching {
            if (!full) context.contentResolver.loadThumbnail(uri, Size(192, 192), null)
            else ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val scale = minOf(1f, 2304f / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull() }
    }
    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var x by remember(uri) { mutableFloatStateOf(0f) }; var y by remember(uri) { mutableFloatStateOf(0f) }
    Box(modifier.clipToBounds().background(Color(0xff20211e)).then(if (full) Modifier.pointerInput(uri) {
        detectTransformGestures { _, pan, factor, _ ->
            zoom = (zoom * factor).coerceIn(1f, 5f)
            x = (x + pan.x).coerceIn(-size.width * (zoom - 1f) / 2, size.width * (zoom - 1f) / 2)
            y = (y + pan.y).coerceIn(-size.height * (zoom - 1f) / 2, size.height * (zoom - 1f) / 2)
        }
    } else Modifier), contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(), LocalTranslator.current("照片"), Modifier.fillMaxSize().graphicsLayer {
            scaleX = zoom; scaleY = zoom; translationX = x; translationY = y; clip = true
        }, contentScale = if (full) ContentScale.Fit else ContentScale.Crop) }
    }
}
