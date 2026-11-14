package dev.androidstorage.explorer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Storage categories, in the fixed order used by the storage bar.
 * Each folder-based category owns its folders (relative to the storage root);
 * a file belongs to the deepest category folder that contains it.
 */
enum class StorageCat(val folders: List<String>) {
    CAMERA(listOf("DCIM/Camera")),
    DOWNLOADS(listOf("Download")),
    WHATSAPP(listOf("Android/media/com.whatsapp")),
    DOCUMENTS(listOf("Documents")),
    PICTURES(listOf("Pictures", "DCIM/Screenshots")),
    ANDROID(listOf("Android")),
    MUSIC(listOf("Music")),
    MOVIES(listOf("Movies")),

    /** Any other file on the storage. */
    OTHER(emptyList()),

    /** Used space that is not visible as files: installed apps, their data and Android itself. */
    SYSTEM(emptyList()),
}

class StorageBreakdown(
    val root: String,
    val total: Long,
    val free: Long,
    private val sizes: Map<StorageCat, Long>,
) {
    val used: Long get() = (total - free).coerceAtLeast(0)
    fun size(cat: StorageCat): Long = sizes[cat] ?: 0
}

object StorageScanner {
    suspend fun scan(root: String, total: Long, free: Long): StorageBreakdown = withContext(Dispatchers.IO) {
        val owners = StorageCat.entries
            .flatMap { cat -> cat.folders.map { "$root/$it" to cat } }
            .toMap()
        val sizes = HashMap<StorageCat, Long>()
        val stack = ArrayDeque<Pair<File, StorageCat>>().apply { add(File(root) to StorageCat.OTHER) }
        while (stack.isNotEmpty()) {
            ensureActive()
            val (dir, cat) = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    if (!FileRepo.isSymlink(child.path)) stack.add(child to (owners[child.path] ?: cat))
                } else {
                    sizes[cat] = (sizes[cat] ?: 0) + child.length()
                }
            }
        }
        val files = sizes.values.sum()
        sizes[StorageCat.SYSTEM] = ((total - free) - files).coerceAtLeast(0)
        StorageBreakdown(root, total, free, sizes)
    }
}
