package com.rorn.editorpro.ui.editor

import android.content.Context
import android.net.Uri
import android.provider.MediaStore

data class DeviceAudio(
    val uri: Uri,
    val title: String,
    val artist: String,
    val durationMs: Long,
)

class DeviceAudioRepository(private val context: Context) {
    fun query(): List<DeviceAudio> {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        return context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durationIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIndex)
                    add(
                        DeviceAudio(
                            Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toString()),
                            cursor.getString(titleIndex).orEmpty().ifBlank { "Untitled" },
                            cursor.getString(artistIndex).orEmpty().ifBlank { "Unknown artist" },
                            cursor.getLong(durationIndex),
                        ),
                    )
                }
            }
        }.orEmpty()
    }
}
