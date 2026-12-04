package dev.androidstorage.explorer.data

import android.system.OsConstants
import android.webkit.MimeTypeMap
import java.text.DateFormat
import java.util.Date
import java.util.Locale

enum class FileKind { FOLDER, IMAGE, VIDEO, AUDIO, APK, ARCHIVE, PDF, DOCUMENT, SHEET, SLIDES, TEXT, CODE, OTHER }

data class FileItem(
    val path: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
    val isSymlink: Boolean = false,
    val canRead: Boolean = true,
    val canWrite: Boolean = false,
    /** Number of entries in a folder; -1 = not readable; null = not computed. */
    val childCount: Int? = null,
    /** Listed through a root shell. */
    val viaRoot: Boolean = false,
) {
    val isHidden: Boolean get() = name.startsWith(".")
    val extension: String get() = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val kind: FileKind get() = if (isDir) FileKind.FOLDER else kindOf(extension)
    val mime: String? get() = if (isDir) null else mimeOf(extension)
    val parent: String get() = path.substringBeforeLast('/').ifEmpty { "/" }

    /** Opened in the built-in text viewer instead of another app. */
    val isTextLike: Boolean
        get() = !isDir && (kind == FileKind.TEXT || kind == FileKind.CODE ||
            (extension.isEmpty() && !path.startsWith("/storage/")))
}

private val IMAGE = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "svg", "ico", "dng")
private val VIDEO = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v", "ts", "flv", "wmv")
private val AUDIO = setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "amr", "mid", "midi", "wma")
private val ARCHIVE = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "jar", "obb", "img")
private val DOCUMENT = setOf("doc", "docx", "odt", "rtf", "epub")
private val SHEET = setOf("xls", "xlsx", "ods")
private val SLIDES = setOf("ppt", "pptx", "odp")
private val TEXT = setOf(
    "txt", "log", "md", "prop", "conf", "cfg", "ini", "rc", "csv", "tsv", "properties",
    "list", "env", "toml", "yaml", "yml", "nomedia", "srt", "vtt", "pem", "cer",
)
private val CODE = setOf(
    "xml", "json", "html", "htm", "css", "js", "ts", "kt", "kts", "java", "c", "h", "cpp",
    "py", "sh", "bat", "gradle", "sql", "php", "rb", "go", "rs", "swift", "dart", "lua",
)

fun kindOf(ext: String): FileKind = when (ext) {
    in IMAGE -> FileKind.IMAGE
    in VIDEO -> FileKind.VIDEO
    in AUDIO -> FileKind.AUDIO
    "apk", "apks", "xapk" -> FileKind.APK
    in ARCHIVE -> FileKind.ARCHIVE
    "pdf" -> FileKind.PDF
    in DOCUMENT -> FileKind.DOCUMENT
    in SHEET -> FileKind.SHEET
    in SLIDES -> FileKind.SLIDES
    in TEXT -> FileKind.TEXT
    in CODE -> FileKind.CODE
    else -> FileKind.OTHER
}

fun mimeOf(ext: String): String? {
    if (ext.isEmpty()) return null
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
    return when (kindOf(ext)) {
        FileKind.TEXT, FileKind.CODE -> "text/plain"
        FileKind.APK -> "application/vnd.android.package-archive"
        else -> null
    }
}

object Fmt {
    fun size(bytes: Long): String {
        if (bytes < 1000) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var v = bytes / 1000.0
        var i = 0
        while (v >= 1000 && i < units.lastIndex) {
            v /= 1000; i++
        }
        return String.format(Locale.getDefault(), if (v < 10) "%.1f %s" else "%.0f %s", v, units[i])
    }

    /** "3:07" or "1:02:45". */
    fun duration(ms: Long): String {
        val total = ((ms + 500) / 1000).coerceAtLeast(1)
        val h = total / 3600
        val m = total % 3600 / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.ROOT, "%d:%02d", m, s)
    }

    private var dateLocale: Locale? = null
    private var dateFormat: DateFormat? = null

    /** Formats a date in the current app language (recreated when the language changes). */
    @Synchronized
    fun date(ms: Long): String {
        val locale = Locale.getDefault()
        val format = dateFormat?.takeIf { dateLocale == locale }
            ?: DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).also {
                dateFormat = it
                dateLocale = locale
            }
        return format.format(Date(ms))
    }

    /** Converts st_mode to the "drwxr-xr-x" form. */
    fun mode(mode: Int): String {
        val type = when (mode and OsConstants.S_IFMT) {
            OsConstants.S_IFDIR -> 'd'
            OsConstants.S_IFLNK -> 'l'
            OsConstants.S_IFCHR -> 'c'
            OsConstants.S_IFBLK -> 'b'
            OsConstants.S_IFIFO -> 'p'
            OsConstants.S_IFSOCK -> 's'
            else -> '-'
        }
        val sb = StringBuilder().append(type)
        val chars = "rwxrwxrwx"
        for (i in 0 until 9) sb.append(if (mode and (1 shl (8 - i)) != 0) chars[i] else '-')
        return sb.toString()
    }
}
