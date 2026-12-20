package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.*

internal data class ReviewRegion(val source: Rect, val sample: Int)
internal data class ReviewView(val image: IntSize, val viewport: IntSize, val zoom: Float, val pan: Offset) {
    val fit = min(viewport.width.toFloat() / image.width, viewport.height.toFloat() / image.height)
    val scale = fit * zoom
    val center = Offset(viewport.width * .5f, viewport.height * .5f)
    val left = center.x + pan.x - image.width * scale * .5f
    val top = center.y + pan.y - image.height * scale * .5f
    fun adjust(point: Offset, drag: Offset, factor: Float): ReviewView {
        val next = (zoom * factor).coerceIn(1f, max(5f, 1f / fit))
        val moved = pan + drag + (point - center - pan) * (1f - next / zoom)
        val dx = max(0f, (image.width * fit * next - viewport.width) / 2)
        val dy = max(0f, (image.height * fit * next - viewport.height) / 2)
        return copy(zoom = next, pan = Offset(moved.x.coerceIn(-dx, dx), moved.y.coerceIn(-dy, dy)))
    }
    fun region(): ReviewRegion {
        val rect = Rect(floor(-left / scale).toInt().coerceAtLeast(0),
            floor(-top / scale).toInt().coerceAtLeast(0),
            ceil((viewport.width - left) / scale).toInt().coerceAtMost(image.width),
            ceil((viewport.height - top) / scale).toInt().coerceAtMost(image.height))
        var sample = 1
        while (sample * 2 * scale <= 1f || max(rect.width(), rect.height()) / sample > 3584 ||
            rect.width().toLong() * rect.height() / sample / sample > 5_000_000L) sample *= 2
        return ReviewRegion(rect, sample)
    }
}

private data class ReviewTile(val area: ReviewRegion, val bitmap: Bitmap)

// Curtayn publishes upright JPEG pixels. Never allocate a full sensor bitmap for a zoom gesture.
@Suppress("DEPRECATION")
@Composable
internal fun ReviewPhoto(uri: Uri, modifier: Modifier, toggle: () -> Unit) = key(uri) {
    val resolver = LocalContext.current.contentResolver
    val description = LocalTranslator.current("照片")
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var view by remember { mutableStateOf<ReviewView?>(null) }
    var base by remember { mutableStateOf<ReviewTile?>(null) }
    var detail by remember { mutableStateOf<ReviewTile?>(null) }
    var fallback by remember { mutableStateOf(false) }
    val tap by rememberUpdatedState(toggle)
    LaunchedEffect(uri) {
        try {
            val reader = withContext(Dispatchers.IO) {
                resolver.openInputStream(uri)?.use { BitmapRegionDecoder.newInstance(it, false) }
            } ?: error("No region decoder")
            try {
                val image = IntSize(reader.width, reader.height)
                suspend fun read(area: ReviewRegion) = withContext(Dispatchers.IO) {
                    val options = BitmapFactory.Options().apply { inSampleSize = area.sample }
                    ReviewTile(area, checkNotNull(reader.decodeRegion(area.source, options)))
                }
                snapshotFlow { viewport }.collectLatest { size ->
                    if (size.width <= 0 || size.height <= 0) return@collectLatest
                    val next = view?.copy(viewport = size)?.adjust(Offset.Zero, Offset.Zero, 1f)
                        ?: ReviewView(image, size, 1f, Offset.Zero)
                    view = next
                    val whole = ReviewView(image, size, 1f, Offset.Zero).region()
                    if (base?.area != whole) base = read(whole)
                    snapshotFlow { view?.region() }.collectLatest { area ->
                        if (area == null || area.sample >= whole.sample) {
                            detail = null
                        } else {
                            delay(95)
                            detail = read(area)
                        }
                    }
                }
            } finally { reader.recycle() }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) { fallback = true }
    }
    val panel = modifier.testTag("album-review").clipToBounds().background(Color.Black)
        .onSizeChanged { viewport = it }
        .semantics { contentDescription = description; onClick { tap(); true } }
        .pointerInput(uri) {
            detectTapGestures(onTap = { tap() }, onDoubleTap = { point ->
                view = view?.let { it.adjust(point, Offset.Zero, if (it.zoom > 1f) 1f / it.zoom else max(2f, 1f / it.fit)) }
            })
        }
    if (fallback) AlbumImage(uri, true, panel)
    else Canvas(panel.pointerInput(uri) {
        detectTransformGestures { point, drag, factor, _ -> view = view?.adjust(point, drag, factor) }
    }) {
        val v = view ?: return@Canvas
        fun drawTile(tile: ReviewTile) {
            val rect = tile.area.source
            drawImage(tile.bitmap.asImageBitmap(),
                dstOffset = IntOffset((v.left + rect.left * v.scale).roundToInt(), (v.top + rect.top * v.scale).roundToInt()),
                dstSize = IntSize((rect.width() * v.scale).roundToInt(), (rect.height() * v.scale).roundToInt()),
                filterQuality = FilterQuality.Low)
        }
        base?.let(::drawTile)
        detail?.let(::drawTile)
    }
}
