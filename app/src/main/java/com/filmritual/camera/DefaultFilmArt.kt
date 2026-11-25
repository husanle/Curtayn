package com.filmritual.camera

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object FilmShellBitmap {
    private var decoded: ImageBitmap? = null
    @Synchronized fun get(context: Context): ImageBitmap = decoded ?: BitmapFactory.decodeResource(
        context.resources, com.filmritual.camera.R.drawable.default_film_shell,
        BitmapFactory.Options().apply { inSampleSize = 4 }).asImageBitmap().also { decoded = it }
}

@Composable
internal fun DefaultFilmArt(key: String, description: String, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val bitmap = produceState<ImageBitmap?>(null) {
        value = withContext(Dispatchers.IO) { FilmShellBitmap.get(context) }
    }.value
    Box(modifier) {
        bitmap?.let { Image(it, description, Modifier.matchParentSize(), contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(Color(defaultFilmColor(key)), BlendMode.Modulate)) }
    }
}
