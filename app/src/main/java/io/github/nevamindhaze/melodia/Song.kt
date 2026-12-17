package io.github.nevamindhaze.melodia

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/** [playUri] is a content:// URI for local files or ytm://<videoId> for YouTube Music. */
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val artUri: String?,
    val playUri: String,
    val durationMs: Long,
)

fun Song.toMediaItem(): MediaItem {
    val uri = Uri.parse(playUri)
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(uri)
        // The controller strips the URI when sending items to the service; this copy survives.
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setArtworkUri(artUri?.let(Uri::parse))
                .build()
        )
        .build()
}

object LocalMusic {
    fun load(context: Context): List<Song> {
        val media = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
        )
        val songs = mutableListOf<Song>()
        context.contentResolver.query(
            media, columns, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                songs += Song(
                    id = "local:$id",
                    title = c.getString(1) ?: "Unknown",
                    artist = c.getString(2)?.takeUnless { it == MediaStore.UNKNOWN_STRING } ?: "Unknown artist",
                    artUri = "content://media/external/audio/albumart/${c.getLong(3)}",
                    playUri = ContentUris.withAppendedId(media, id).toString(),
                    durationMs = c.getLong(4),
                )
            }
        }
        return songs
    }
}
