package com.filmritual.camera

import android.content.Context
import android.net.Uri
import android.provider.MediaStore

internal data class AlbumDeleteResult(val deleted: Set<Uri>, val consent: List<Uri>, val failed: Set<Uri>)

/** Only explicit selections from the app's album may enter a deletion request. */
internal fun deleteAlbumPhotos(context: Context, requested: Collection<Uri>): AlbumDeleteResult {
    val deleted = mutableSetOf<Uri>(); val consent = mutableListOf<Uri>(); val failed = mutableSetOf<Uri>()
    for (uri in requested.distinct()) {
        val inAlbum = runCatching {
            val kind = uri.pathSegments.drop(1)
            val directory = when (kind.firstOrNull()) {
                "video" -> movieDirectory(context)
                "images" -> curtaynPhotoDirectory(context)
                else -> null
            }?.trimEnd('/')?.plus("/")
            if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY || directory == null ||
                kind.size != 3 || kind[1] != "media" || kind[2].toLongOrNull() == null) false
            else context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media.RELATIVE_PATH), null, null, null)?.use {
                it.moveToFirst() && it.getString(0)?.trimEnd('/') + "/" == directory
            } == true
        }.getOrDefault(false)
        if (!inAlbum) { failed += uri; continue }
        try {
            if (context.contentResolver.delete(uri, null, null) > 0) deleted += uri else failed += uri
        } catch (_: SecurityException) { consent += uri }
        catch (_: Exception) { failed += uri }
    }
    return AlbumDeleteResult(deleted, consent, failed)
}
