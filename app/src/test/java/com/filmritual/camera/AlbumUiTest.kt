package com.filmritual.camera

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.setContent
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rCN-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlbumUiTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    private class Photos: ContentProvider() {
        val ids=mutableSetOf(101L,102L,103L)
        override fun onCreate()=true
        override fun getType(uri: Uri)="image/jpeg"
        override fun insert(uri: Uri,values: ContentValues?): Uri?=null
        override fun update(uri: Uri,values: ContentValues?,selection: String?,args: Array<out String>?)=0
        override fun delete(uri: Uri,selection: String?,args: Array<out String>?)=if(ids.remove(uri.lastPathSegment?.toLongOrNull()))1 else 0
        override fun query(uri: Uri,projection: Array<out String>?,selection: String?,args: Array<out String>?,sort: String?): MatrixCursor {
            val columns=projection ?: arrayOf(MediaStore.Images.Media._ID)
            return MatrixCursor(columns).apply {
                val only=uri.lastPathSegment?.toLongOrNull()
                ids.filter{only==null || it==only}.forEach { id -> addRow(columns.map<String,Any?> { when(it) {
                    MediaStore.Images.Media._ID->id
                    MediaStore.Images.Media.DISPLAY_NAME->"Fixture $id"
                    MediaStore.Images.Media.RELATIVE_PATH->curtaynPhotoDirectory(context!!)+"/"
                    else->null
                } }.toTypedArray()) }
            }
        }
    }
    @Test fun cancelIsSafeThenBulkAndSingleDeletionRefreshTheAlbum() {
        val app = compose.activity
        compose.waitUntil(30000) { app.libraryReady }
        val provider=Photos()
        compose.runOnIdle {
            provider.attachInfo(compose.activity,ProviderInfo().apply{authority="media"})
            ShadowContentResolver.registerProviderInternal("media",provider)
            compose.activity.setContent { CurtaynTheme(darkColorScheme(surface=deck,onSurface=paper)) { PhotoAlbum(null,{},app=app) } }
        }
        compose.waitUntil(15000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("album-photo-101").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("导入照片").assertIsDisplayed()
        compose.onNodeWithText("选择").performClick()
        compose.onNodeWithTag("album-photo-101").performClick();compose.onNodeWithTag("album-photo-102").performClick()
        compose.onNodeWithText("套用 LUT").assertIsDisplayed()
        compose.onNodeWithText("删除所选 (2)").performClick()
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(3,provider.ids.size) }
        compose.onNodeWithText("删除所选 (2)").performClick();compose.onNodeWithTag("album-delete-confirm").performClick()
        compose.waitUntil(10000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); provider.ids==setOf(103L) }
        compose.onNodeWithText("取消选择").performClick();compose.onNodeWithTag("album-photo-103").performClick()
        compose.onNodeWithText("删除").performClick();compose.onNodeWithTag("album-delete-confirm").performClick()
        compose.waitUntil(10000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); provider.ids.isEmpty() }
        compose.onNodeWithText("还没有照片").assertIsDisplayed()
    }
}
