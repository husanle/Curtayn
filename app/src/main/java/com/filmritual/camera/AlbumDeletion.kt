package com.filmritual.camera

import android.content.Context
import android.net.Uri
import android.provider.MediaStore

internal data class AlbumDeleteResult(val deleted: Set<Uri>, val consent: List<Uri>, val failed: Set<Uri>)

/** Only explicit selections from the app's album may enter a deletion request. */
internal fun deleteAlbumPhotos(context: Context, requested: Collection<Uri>): AlbumDeleteResult {
    val directory = curtaynPhotoDirectory(context).trimEnd('/') + "/"
    val deleted = mutableSetOf<Uri>(); val consent = mutableListOf<Uri>(); val failed = mutableSetOf<Uri>()
    for (uri in requested.distinct()) {
        val inAlbum = runCatching {
            if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY || uri.pathSegments.drop(1).take(2) != listOf("images", "media")) false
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
