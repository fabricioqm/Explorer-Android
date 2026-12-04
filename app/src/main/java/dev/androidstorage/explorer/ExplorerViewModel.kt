package dev.androidstorage.explorer

import android.app.Application
import android.content.Context
import android.database.ContentObserver
import android.os.FileObserver
import android.os.SystemClock
import android.provider.MediaStore
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.androidstorage.explorer.data.FileItem
import dev.androidstorage.explorer.data.FileRepo
import dev.androidstorage.explorer.data.Listing
import dev.androidstorage.explorer.data.RootShell
import dev.androidstorage.explorer.data.StorageBreakdown
import dev.androidstorage.explorer.data.StorageScanner
import dev.androidstorage.explorer.data.Volume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

enum class SortBy(@StringRes val label: Int) {
    NAME(R.string.sort_name),
    SIZE(R.string.sort_size),
    DATE(R.string.sort_date),
    TYPE(R.string.sort_type),
}

sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen
    data class Browse(val path: String) : Screen
    data class Text(val item: FileItem, val from: String) : Screen
}

data class Clip(val paths: List<String>, val cut: Boolean)

/** Changes to a folder's contents (not every write while a file is being copied). */
private const val FOLDER_EVENTS = FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or
    FileObserver.MOVED_TO or FileObserver.CLOSE_WRITE or FileObserver.DELETE_SELF or FileObserver.MOVE_SELF

private val VOLUME_ROOT = Regex("^/storage/(emulated/\\d+|[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})(?=/|$)")

/** The storage root that holds [path] (internal storage, an SD card…), or "/" for system folders. */
private fun volumeRoot(path: String): String = VOLUME_ROOT.find(path)?.value ?: "/"

class ExplorerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("explorer", Context.MODE_PRIVATE)

    var screen by mutableStateOf<Screen>(Screen.Home); private set
    var listing by mutableStateOf<Listing?>(null); private set
    var loading by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set

    var showHidden by mutableStateOf(prefs.getBoolean("hidden", false)); private set
    var sortBy by mutableStateOf(
        runCatching { SortBy.valueOf(prefs.getString("sort", null) ?: "NAME") }.getOrDefault(SortBy.NAME)
    ); private set
    var sortDesc by mutableStateOf(prefs.getBoolean("desc", false)); private set

    var selection by mutableStateOf<Set<String>>(emptySet()); private set
    var clip by mutableStateOf<Clip?>(null); private set

    var searchOpen by mutableStateOf(false); private set
    var query by mutableStateOf(""); private set
    var searchResults by mutableStateOf<List<FileItem>?>(null); private set
    var searching by mutableStateOf(false); private set

    val messages = Channel<String>(Channel.BUFFERED)
    /** Saved scroll position per folder, to return to the same place. */
    val scroll = mutableMapOf<String, Pair<Int, Int>>()

    private var baseRoot = "/"
    private var listingPath: String? = null
    private var loadGen = 0
    private var searchJob: Job? = null

    val currentPath: String? get() = (screen as? Screen.Browse)?.path

    // ---------- Navigation ----------

    fun openRoot(path: String) {
        baseRoot = path
        navigate(path)
    }

    fun openFolder(path: String, root: String) {
        baseRoot = root
        navigate(path)
    }

    /** Opens a Home shortcut: Back from that folder returns straight to Home. */
    fun openShortcut(path: String) = openFolder(path, path)

    fun navigate(path: String) {
        // Left the folder it was opened from (e.g. a breadcrumb above a shortcut): Back now walks
        // up to the storage root that holds the folder.
        if (path != baseRoot && !path.startsWith("${baseRoot.trimEnd('/')}/")) baseRoot = volumeRoot(path)
        selection = emptySet()
        closeSearch()
        screen = Screen.Browse(path)
        load(path)
    }

    fun goHome() {
        selection = emptySet()
        closeSearch()
        screen = Screen.Home
    }

    fun openSettings() {
        screen = Screen.Settings
    }

    // ---------- Storage breakdown ----------

    var breakdown by mutableStateOf<StorageBreakdown?>(null); private set
    var scanning by mutableStateOf(false); private set
    private var lastScan = 0L
    /** Files changed since the last analysis started. */
    private var scanDirty = false
    private var scanJob: Job? = null

    /** Analyzes what uses the space on a volume (cached for a minute, or until files change). */
    fun scanStorage(volume: Volume) {
        if (scanJob?.isActive == true) return // it analyzes again by itself if files changed meanwhile
        val fresh = breakdown?.root == volume.path && !scanDirty &&
            System.currentTimeMillis() - lastScan < 60_000
        if (fresh) return
        scanJob = viewModelScope.launch {
            scanning = true
            try {
                var v = volume
                while (true) {
                    scanDirty = false
                    breakdown = StorageScanner.scan(v.path, v.total, v.free)
                    lastScan = System.currentTimeMillis()
                    if (!scanDirty || screen != Screen.Home) break
                    // Files are still changing (e.g. a long copy from the PC): don't analyze nonstop.
                    delay(3_000)
                    v = FileRepo.volumes(getApplication()).firstOrNull { it.path == v.path } ?: v
                }
            } finally {
                scanning = false
            }
        }
    }

    // ---------- Live updates ----------

    /** Increases whenever files change outside the app (a PC over USB, other apps…). */
    var filesVersion by mutableIntStateOf(0); private set

    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val filesChanged = AtomicBoolean(false)
    private var resumed = false
    private var watchedPath: String? = null
    private var folderObserver: FileObserver? = null

    /** MediaStore is told about every change made over USB (MTP) and by most apps. */
    private val mediaObserver = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) = onFilesChanged()
    }

    /** Called from any thread. */
    private fun onFilesChanged() {
        filesChanged.set(true)
        changes.trySend(Unit)
    }

    init {
        runCatching {
            app.contentResolver.registerContentObserver(MediaStore.AUTHORITY_URI, true, mediaObserver)
        }
        viewModelScope.launch {
            var lastReload = 0L
            for (signal in changes) {
                if (!resumed) continue // onResume() sends a new signal
                // Groups a burst of events (e.g. many files copied from the PC) into one reload,
                // and never spends more than half the time reloading.
                delay(maxOf(400L, lastReload))
                changes.tryReceive()
                if (!resumed) continue
                if (filesChanged.getAndSet(false)) {
                    scanDirty = true
                    filesVersion++
                }
                val start = SystemClock.elapsedRealtime()
                reloadQuietly()
                lastReload = SystemClock.elapsedRealtime() - start
            }
        }
    }

    override fun onCleared() {
        runCatching { getApplication<Application>().contentResolver.unregisterContentObserver(mediaObserver) }
        folderObserver?.stopWatching()
    }

    /** The app is visible again: catch up with whatever changed while it was in the background. */
    fun onResume() {
        resumed = true
        changes.trySend(Unit)
    }

    fun onPause() {
        resumed = false
    }

    /** Watches the open folder, for changes that don't go through MediaStore. */
    private fun watch(path: String) {
        if (path == watchedPath) return
        folderObserver?.stopWatching()
        watchedPath = path
        folderObserver = object : FileObserver(File(path), FOLDER_EVENTS) {
            override fun onEvent(event: Int, name: String?) {
                if (event and FOLDER_EVENTS != 0) onFilesChanged()
            }
        }.also { it.startWatching() }
    }

    /** Re-reads the open folder without clearing it, so the list just updates in place. */
    private suspend fun reloadQuietly() {
        val path = listingPath ?: return
        val s = screen
        if (s !is Screen.Browse && s !is Screen.Text) return
        val gen = loadGen
        if (s is Screen.Browse) {
            // The open folder was deleted or renamed (e.g. from the PC): go to the closest one left.
            val existing = withContext(Dispatchers.IO) {
                val dir = File(path)
                if (dir.exists() || dir.parentFile?.list() == null) return@withContext path
                generateSequence(dir.parentFile) { it.parentFile }.firstOrNull { it.exists() }?.path
            }
            if (gen != loadGen) return
            if (existing != path) {
                if (existing == null) goHome() else navigate(existing)
                return
            }
        }
        val result = FileRepo.list(path)
        if (gen != loadGen || listingPath != path || result == listing) return
        listing = result
        // Forget selected files that no longer exist.
        if (selection.isNotEmpty()) {
            val alive = ((result as? Listing.Ok)?.items.orEmpty() + searchResults.orEmpty())
                .mapTo(HashSet()) { it.path }
            val kept = selection.filterTo(HashSet()) { it in alive }
            if (kept.size != selection.size) selection = kept
        }
    }

    fun openText(item: FileItem) {
        screen = Screen.Text(item, currentPath ?: item.parent)
    }

    /** Returns false when already on Home (lets the system close the app). */
    fun back(): Boolean {
        when (val s = screen) {
            Screen.Home -> return false
            Screen.Settings -> screen = Screen.Home
            is Screen.Text -> {
                screen = Screen.Browse(s.from)
                if (listingPath != s.from) load(s.from)
            }
            is Screen.Browse -> when {
                selection.isNotEmpty() -> selection = emptySet()
                searchOpen -> closeSearch()
                s.path == baseRoot || s.path == "/" -> goHome()
                else -> navigate(File(s.path).parent ?: "/")
            }
        }
        return true
    }

    fun refresh() {
        currentPath?.let { load(it) }
    }

    private fun load(path: String) {
        val gen = ++loadGen
        if (listingPath != path) listing = null
        listingPath = path
        watch(path)
        loading = true
        viewModelScope.launch {
            val result = FileRepo.list(path)
            if (gen == loadGen) {
                listing = result
                loading = false
            }
        }
    }

    // ---------- Sorting and filtering ----------

    fun visibleItems(): List<FileItem> {
        val items = (listing as? Listing.Ok)?.items ?: return emptyList()
        val q = query.trim()
        return items
            .filter { (showHidden || !it.isHidden) && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }
            .sortedWith(comparator())
    }

    fun hiddenCount(): Int = (listing as? Listing.Ok)?.items?.count { it.isHidden } ?: 0

    fun comparator(): Comparator<FileItem> {
        val byName: Comparator<FileItem> = compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        val base: Comparator<FileItem> = when (sortBy) {
            SortBy.NAME -> byName
            SortBy.SIZE -> compareBy<FileItem> { if (it.isDir) (it.childCount ?: 0).toLong() else it.size }.then(byName)
            SortBy.DATE -> compareBy<FileItem> { it.modified }.then(byName)
            SortBy.TYPE -> compareBy<FileItem> { it.extension }.then(byName)
        }
        return compareByDescending<FileItem> { it.isDir }.then(if (sortDesc) base.reversed() else base)
    }

    fun setSort(by: SortBy) {
        sortBy = by
        prefs.edit().putString("sort", by.name).apply()
    }

    fun toggleDesc() {
        sortDesc = !sortDesc
        prefs.edit().putBoolean("desc", sortDesc).apply()
    }

    fun toggleHidden() {
        showHidden = !showHidden
        prefs.edit().putBoolean("hidden", showHidden).apply()
    }

    // ---------- Selection ----------

    fun toggleSelect(item: FileItem) {
        selection = if (item.path in selection) selection - item.path else selection + item.path
    }

    fun selectAll() {
        selection = (searchResults ?: visibleItems()).map { it.path }.toSet()
    }

    fun clearSelection() {
        selection = emptySet()
    }

    fun selectedItems(): List<FileItem> {
        val all = (searchResults.orEmpty()) + ((listing as? Listing.Ok)?.items.orEmpty())
        return all.filter { it.path in selection }.distinctBy { it.path }
    }

    // ---------- Search ----------

    fun openSearch() {
        searchOpen = true
    }

    fun closeSearch() {
        searchJob?.cancel()
        searchOpen = false
        query = ""
        searchResults = null
        searching = false
    }

    fun updateQuery(q: String) {
        query = q
        if (searchResults != null) {
            searchJob?.cancel()
            searchResults = null
            searching = false
        }
    }

    /** Searches inside all subfolders too. */
    fun deepSearch() {
        val path = currentPath ?: return
        val q = query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searchResults = emptyList()
        searching = true
        searchJob = viewModelScope.launch {
            try {
                FileRepo.search(path, q, showHidden).collect { searchResults = it }
            } finally {
                searching = false
            }
        }
    }

    // ---------- File operations ----------

    private val res get() = getApplication<Application>().resources

    private fun str(@StringRes id: Int, vararg args: Any): String = res.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = res.getQuantityString(id, count, count)

    private fun msg(text: String) {
        messages.trySend(text)
    }

    private fun runOp(block: suspend () -> String) {
        viewModelScope.launch {
            busy = true
            val m = try {
                block()
            } catch (e: Exception) {
                str(R.string.msg_error, e.message ?: e.javaClass.simpleName)
            }
            busy = false
            scanDirty = true // files changed: re-analyze storage next time Home is shown
            msg(m)
            refresh()
        }
    }

    fun copySelection(cut: Boolean) {
        val paths = selection.toList()
        if (paths.isEmpty()) return
        clip = Clip(paths, cut)
        selection = emptySet()
        closeSearch()
        msg(plural(R.plurals.msg_clip_ready, paths.size))
    }

    fun cancelClip() {
        clip = null
    }

    fun paste() {
        val dest = currentPath ?: return
        val c = clip ?: return
        runOp {
            val fails = FileRepo.paste(c.paths, dest, c.cut)
            clip = null
            when {
                fails > 0 && c.cut -> str(R.string.msg_move_failed, fails, c.paths.size)
                fails > 0 -> str(R.string.msg_copy_failed, fails, c.paths.size)
                c.cut -> plural(R.plurals.msg_moved, c.paths.size)
                else -> plural(R.plurals.msg_copied, c.paths.size)
            }
        }
    }

    fun delete(items: List<FileItem>) {
        selection = emptySet()
        runOp {
            val fails = FileRepo.delete(items.map { it.path })
            searchResults = searchResults?.filterNot { r -> items.any { it.path == r.path } }
            if (fails == 0) plural(R.plurals.msg_deleted, items.size) else plural(R.plurals.msg_delete_failed, fails)
        }
    }

    fun rename(item: FileItem, newName: String) {
        selection = emptySet()
        runOp {
            if (FileRepo.rename(item.path, newName)) str(R.string.msg_renamed, newName)
            else str(R.string.msg_rename_failed)
        }
    }

    fun createFolder(name: String) {
        val dir = currentPath ?: return
        runOp {
            if (FileRepo.createFolder(dir, name)) str(R.string.msg_folder_created, name)
            else str(R.string.msg_folder_failed)
        }
    }

    fun tryRoot() {
        viewModelScope.launch {
            busy = true
            val ok = RootShell.request()
            busy = false
            if (ok) {
                msg(str(R.string.msg_root_granted))
                refresh()
            } else {
                msg(str(R.string.msg_root_denied))
            }
        }
    }
}
