package com.filmritual.camera

import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlbumDeletionNativeTest {
    @Test fun batchDeletesOnlySelectedAlbumFixturesAndRejectsOtherDirectories() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val resolver=context.contentResolver
        val fixtures=mutableListOf<Uri>()
        fun fixture(directory: String): Uri {
            val values=ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME,"Curtayn_Delete_QA_${System.nanoTime()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH,directory)
                put(MediaStore.Images.Media.IS_PENDING,1)
            }
            val uri=checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values));fixtures+=uri
            val bitmap=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888)
            try { checkNotNull(resolver.openOutputStream(uri)).use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it)) } }finally{bitmap.recycle()}
            resolver.update(uri,ContentValues().apply{put(MediaStore.Images.Media.IS_PENDING,0)},null,null)
            return uri
        }
        try {
            val a=fixture(curtaynPhotoDirectory(context));val b=fixture(curtaynPhotoDirectory(context))
            val outside=fixture("Pictures/Curtayn Delete QA")
            assertTrue(readOwnAlbum(context).any{it.uri.lastPathSegment==a.lastPathSegment})
            val result=deleteAlbumPhotos(context,listOf(a,b,a,outside))
            assertEquals(setOf(a,b),result.deleted);assertTrue(result.consent.isEmpty());assertEquals(setOf(outside),result.failed)
            assertFalse(readOwnAlbum(context).any{it.uri.lastPathSegment in setOf(a.lastPathSegment,b.lastPathSegment)})
            resolver.query(outside,arrayOf(MediaStore.Images.Media._ID),null,null,null).use { assertEquals(1,it?.count) }
        }finally{fixtures.forEach { runCatching { resolver.delete(it,null,null) } }}
    }
}
