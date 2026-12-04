package dev.androidstorage.explorer.data

import android.media.MediaMetadataRetriever
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the length of video and audio files, only for the rows on screen, and remembers it. */
object MediaInfo {
    /** Duration in ms, or -1 when the file has none (or can't be read). */
    private val cache = LruCache<String, Long>(4000)

    /** A couple at a time: fast scrolling must not flood the storage with reads. */
    private val reader = Dispatchers.IO.limitedParallelism(2)

    fun hasDuration(item: FileItem): Boolean =
        (item.kind == FileKind.VIDEO || item.kind == FileKind.AUDIO) && item.canRead && !item.viaRoot

    /** The duration if it was already read: null = not read yet, -1 = none. */
    fun known(item: FileItem): Long? = cache.get(key(item))

    suspend fun duration(item: FileItem): Long {
        val k = key(item)
        cache.get(k)?.let { return it }
        val ms = withContext(reader) { read(item.path) } ?: -1
        cache.put(k, ms)
        return ms
    }

    // Size and date are part of the key, so a file replaced from the PC is read again.
    private fun key(item: FileItem) = "${item.path}|${item.size}|${item.modified}"

    private fun read(path: String): Long? = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(path)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
        }
    }.getOrNull()
}
