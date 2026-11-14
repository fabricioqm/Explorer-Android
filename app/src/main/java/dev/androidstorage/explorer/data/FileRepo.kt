package dev.androidstorage.explorer.data

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.StatFs
import android.os.storage.StorageManager
import android.system.Os
import android.system.OsConstants
import dev.androidstorage.explorer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Listing {
    data class Ok(val items: List<FileItem>) : Listing
    data object Denied : Listing
}

data class Volume(val label: String, val path: String, val total: Long, val free: Long, val removable: Boolean)

data class FileDetails(
    val mode: String?,
    val uid: Int?,
    val gid: Int?,
    val linkTarget: String?,
    val bytes: Long,
    val files: Int,
    val dirs: Int,
    val partial: Boolean,
)

class TextContent(val text: String, val truncated: Boolean, val binary: Boolean)

/** The file is not readable without root. */
class NoReadAccessException : Exception()

object FileRepo {
    /** Huge pseudo file systems that should not be walked. */
    private val VIRTUAL = listOf("/proc", "/sys", "/dev")

    private fun isVirtual(path: String) = VIRTUAL.any { path == it || path.startsWith("$it/") }

    fun isSymlink(path: String): Boolean = try {
        OsConstants.S_ISLNK(Os.lstat(path).st_mode)
    } catch (_: Exception) {
        false
    }

    fun item(f: File, countChildren: Boolean = true): FileItem {
        val path = f.absolutePath
        val isDir = f.isDirectory
        val count = if (isDir && countChildren && !isVirtual(path)) f.list()?.size ?: -1 else null
        return FileItem(
            path = path,
            name = f.name.ifEmpty { "/" },
            isDir = isDir,
            size = if (isDir) 0 else f.length(),
            modified = f.lastModified(),
            isSymlink = isSymlink(path),
            canRead = f.canRead(),
            canWrite = f.canWrite(),
            childCount = count,
        )
    }

    suspend fun list(path: String): Listing = withContext(Dispatchers.IO) {
        val children = File(path).listFiles()
        when {
            children != null -> Listing.Ok(children.map { item(it) })
            else -> RootShell.list(path)?.let { Listing.Ok(it) } ?: Listing.Denied
        }
    }

    /** Storage volumes, labelled in the app language (not the system one). */
    fun volumes(ctx: Context): List<Volume> {
        val sm = ctx.getSystemService(StorageManager::class.java) ?: return emptyList()
        val stats = ctx.getSystemService(StorageStatsManager::class.java)
        return sm.storageVolumes.mapNotNull { v ->
            val dir = v.directory ?: return@mapNotNull null
            // For internal storage, the same total/free figures Android shows in Settings.
            val fromStats = if (v.isPrimary && stats != null) runCatching {
                stats.getTotalBytes(StorageManager.UUID_DEFAULT) to stats.getFreeBytes(StorageManager.UUID_DEFAULT)
            }.getOrNull() else null
            val st = if (fromStats == null) runCatching { StatFs(dir.path) }.getOrNull() else null
            Volume(
                label = ctx.getString(if (v.isRemovable) R.string.vol_external else R.string.vol_internal),
                path = dir.path,
                total = fromStats?.first ?: st?.totalBytes ?: 0,
                free = fromStats?.second ?: st?.availableBytes ?: 0,
                removable = v.isRemovable,
            )
        }
    }

    fun uniqueTarget(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val dot = name.lastIndexOf('.')
        val (base, ext) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
        var i = 1
        while (f.exists()) {
            f = File(dir, "$base ($i)$ext"); i++
        }
        return f
    }

    suspend fun createFolder(parent: String, name: String): Boolean = withContext(Dispatchers.IO) {
        val f = File(parent, name)
        !f.exists() && f.mkdir()
    }

    suspend fun rename(path: String, newName: String): Boolean = withContext(Dispatchers.IO) {
        val src = File(path)
        val dst = File(src.parentFile, newName)
        !dst.exists() && src.renameTo(dst)
    }

    /** Returns how many items failed. */
    suspend fun delete(paths: List<String>): Int = withContext(Dispatchers.IO) {
        paths.count { p ->
            val f = File(p)
            // A symlink deletes only itself, never what it points to.
            val ok = if (isSymlink(p)) f.delete() else f.deleteRecursively()
            !ok
        }
    }

    /** Copies or moves. Returns how many items failed. */
    suspend fun paste(paths: List<String>, destDir: String, move: Boolean): Int = withContext(Dispatchers.IO) {
        val dest = File(destDir)
        val destCanon = dest.canonicalPath
        var fails = 0
        for (p in paths) {
            ensureActive()
            val src = File(p)
            try {
                val srcCanon = src.canonicalPath
                if (src.isDirectory && (destCanon == srcCanon || destCanon.startsWith("$srcCanon/"))) {
                    fails++; continue // a folder cannot be copied into itself
                }
                if (move && src.parentFile?.canonicalPath == destCanon) continue
                val target = uniqueTarget(dest, src.name)
                val copy = { src.copyRecursively(target, false) { _, _ -> OnErrorAction.SKIP } }
                val ok = if (move) src.renameTo(target) || (copy() && src.deleteRecursively()) else copy()
                if (!ok) fails++
            } catch (_: Exception) {
                fails++
            }
        }
        fails
    }

    fun search(root: String, query: String, showHidden: Boolean, limit: Int = 500): Flow<List<FileItem>> = flow {
        val results = ArrayList<FileItem>()
        val stack = ArrayDeque<File>().apply { add(File(root)) }
        var lastEmit = 0L
        while (stack.isNotEmpty() && results.size < limit) {
            currentCoroutineContext().ensureActive()
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (c in children) {
                if (!showHidden && c.name.startsWith(".")) continue
                if (c.name.contains(query, ignoreCase = true)) {
                    results += item(c, countChildren = false)
                    if (results.size >= limit) break
                }
                if (c.isDirectory && !isVirtual(c.path) && !isSymlink(c.path)) stack.add(c)
            }
            val now = System.currentTimeMillis()
            if (now - lastEmit > 300) {
                emit(results.toList()); lastEmit = now
            }
        }
        emit(results.toList())
    }.flowOn(Dispatchers.IO)

    suspend fun details(item: FileItem): FileDetails = withContext(Dispatchers.IO) {
        val st = runCatching { Os.lstat(item.path) }.getOrNull()
        val link = if (item.isSymlink) runCatching { Os.readlink(item.path) }.getOrNull() else null
        var bytes = 0L
        var files = 0
        var dirs = 0
        var partial = false
        if (item.isDir && !item.viaRoot) {
            val stack = ArrayDeque<File>().apply { add(File(item.path)) }
            var seen = 0
            while (stack.isNotEmpty()) {
                ensureActive()
                val d = stack.removeLast()
                val children = d.listFiles()
                if (children == null) {
                    partial = true; continue
                }
                for (c in children) {
                    if (++seen > 300_000) {
                        partial = true; stack.clear(); break
                    }
                    if (isSymlink(c.path)) continue
                    if (c.isDirectory) {
                        dirs++
                        if (isVirtual(c.path)) partial = true else stack.add(c)
                    } else {
                        files++; bytes += c.length()
                    }
                }
            }
        } else {
            bytes = item.size
        }
        FileDetails(
            mode = st?.let { Fmt.mode(it.st_mode) },
            uid = st?.st_uid, gid = st?.st_gid,
            linkTarget = link,
            bytes = bytes, files = files, dirs = dirs, partial = partial,
        )
    }

    suspend fun readText(item: FileItem, max: Int = 512 * 1024): Result<TextContent> = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(item.path)
            val bytes: ByteArray = if (f.canRead()) {
                f.inputStream().use { input ->
                    val buf = ByteArray(max + 1)
                    var n = 0
                    while (n < buf.size) {
                        val r = input.read(buf, n, buf.size - n)
                        if (r < 0) break
                        n += r
                    }
                    buf.copyOf(n)
                }
            } else {
                RootShell.readBytes(item.path, max + 1)
                    ?: throw NoReadAccessException()
            }
            val truncated = bytes.size > max
            val data = if (truncated) bytes.copyOf(max) else bytes
            val binary = data.take(8000).any { it == 0.toByte() }
            TextContent(data.decodeToString(), truncated, binary)
        }
    }
}
