package dev.androidstorage.explorer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Optional root access (only on rooted phones, e.g. with Magisk).
 * Without root, everything here simply returns null/false.
 */
object RootShell {
    @Volatile
    var granted: Boolean = false
        private set

    suspend fun request(): Boolean = withContext(Dispatchers.IO) {
        val out = run("id")?.decodeToString()
        granted = out?.contains("uid=0") == true
        granted
    }

    private fun quote(s: String) = "'" + s.replace("'", "'\\''") + "'"

    private fun run(cmd: String, maxBytes: Int = 8 * 1024 * 1024): ByteArray? = try {
        val p = ProcessBuilder("su", "-c", "$cmd 2>/dev/null").start()
        p.outputStream.close()
        val bytes = p.inputStream.use { input ->
            val buf = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            while (buf.size() < maxBytes) {
                val n = input.read(chunk)
                if (n < 0) break
                buf.write(chunk, 0, n)
            }
            buf.toByteArray()
        }
        p.waitFor()
        bytes
    } catch (_: Exception) {
        null
    }

    fun list(path: String): List<FileItem>? {
        if (!granted) return null
        val dir = if (path == "/") "" else path
        val out = run("stat -L -c '%F|%s|%Y|%n' ${quote(dir)}/* ${quote(dir)}/.*")
            ?.decodeToString() ?: return null
        return out.lineSequence().mapNotNull { line ->
            val parts = line.split('|', limit = 4)
            if (parts.size < 4) return@mapNotNull null
            val name = parts[3].substringAfterLast('/')
            if (name.isEmpty() || name == "." || name == ".." || name == "*" || name == ".*") return@mapNotNull null
            FileItem(
                path = "$dir/$name",
                name = name,
                isDir = parts[0] == "directory",
                size = parts[1].toLongOrNull() ?: 0,
                modified = (parts[2].toLongOrNull() ?: 0) * 1000,
                canRead = false,
                viaRoot = true,
            )
        }.toList()
    }

    fun readBytes(path: String, max: Int): ByteArray? =
        if (granted) run("head -c $max ${quote(path)}", max) else null
}
