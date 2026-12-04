package com.filmritual.camera

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun GalleryButton(onOpen: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val resources = LocalContext.current.resources
    val bitmap = remember(resources) { BitmapFactory.decodeResource(resources, R.drawable.gallery_wordmark,
        BitmapFactory.Options().apply { inSampleSize = 4 }) }
    Box(modifier.size(50.dp, 44.dp).testTag("gallery-button").clickable(enabled = enabled,
        role = Role.Button, onClickLabel = LocalTranslator.current("相册"), onClick = onOpen), contentAlignment = Alignment.Center) {
        Image(bitmap.asImageBitmap(), LocalTranslator.current("相册"), Modifier.size(40.dp, 40.dp), contentScale = ContentScale.Fit)
    }
}

internal fun galleryViewIntent(last: Uri?): Intent = Intent(Intent.ACTION_VIEW).apply {
    setDataAndType(last ?: MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
    if (last != null) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
