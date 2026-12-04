package dev.androidstorage.explorer.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndSelectAll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.androidstorage.explorer.FileActions
import dev.androidstorage.explorer.R
import dev.androidstorage.explorer.data.FileDetails
import dev.androidstorage.explorer.data.FileItem
import dev.androidstorage.explorer.data.FileKind
import dev.androidstorage.explorer.data.FileRepo
import dev.androidstorage.explorer.data.Fmt
import dev.androidstorage.explorer.data.MediaInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// ---------- Icons and colors per file type ----------

fun kindIcon(kind: FileKind): ImageVector = when (kind) {
    FileKind.FOLDER -> Icons.Rounded.Folder
    FileKind.IMAGE -> Icons.Rounded.Image
    FileKind.VIDEO -> Icons.Rounded.Movie
    FileKind.AUDIO -> Icons.Rounded.MusicNote
    FileKind.APK -> Icons.Rounded.Android
    FileKind.ARCHIVE -> Icons.Rounded.FolderZip
    FileKind.PDF -> Icons.Rounded.PictureAsPdf
    FileKind.DOCUMENT -> Icons.Rounded.Description
    FileKind.SHEET -> Icons.Rounded.TableChart
    FileKind.SLIDES -> Icons.Rounded.Slideshow
    FileKind.TEXT -> Icons.AutoMirrored.Rounded.Article
    FileKind.CODE -> Icons.Rounded.Code
    FileKind.OTHER -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

@Composable
fun kindColor(kind: FileKind): Color = when (kind) {
    FileKind.FOLDER -> MaterialTheme.colorScheme.primary
    FileKind.IMAGE -> Color(0xFFE5508C)
    FileKind.VIDEO -> Color(0xFFEF5350)
    FileKind.AUDIO -> Color(0xFFAB47BC)
    FileKind.APK -> Color(0xFF2DBE6C)
    FileKind.ARCHIVE -> Color(0xFFA1887F)
    FileKind.PDF -> Color(0xFFE53935)
    FileKind.DOCUMENT -> Color(0xFF1E88E5)
    FileKind.SHEET -> Color(0xFF43A047)
    FileKind.SLIDES -> Color(0xFFFB8C00)
    FileKind.TEXT -> Color(0xFF78909C)
    FileKind.CODE -> Color(0xFF26A69A)
    FileKind.OTHER -> Color(0xFF90A4AE)
}

@Composable
fun IconBubble(icon: ImageVector, size: Int = 48, tint: Color = MaterialTheme.colorScheme.primary) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size((size * 0.5f).dp))
    }
}

// ---------- File row ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(
    item: FileItem,
    selected: Boolean,
    showPath: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val res = LocalContext.current.resources
    val duration = rememberDuration(item)
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileThumb(item, selected)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (item.isHidden) 0.6f else 1f),
            )
            Text(
                subtitle(res, item, showPath, duration),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.isSymlink) {
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.Link, stringResource(R.string.link),
                Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun subtitle(res: Resources, item: FileItem, showPath: Boolean, duration: Long?): String {
    val parts = mutableListOf<String>()
    if (showPath) parts += item.parent
    if (item.isDir) {
        when (val c = item.childCount) {
            null -> {}
            -1 -> parts += res.getString(R.string.no_access)
            else -> parts += res.getQuantityString(R.plurals.items_count, c, c)
        }
    } else {
        if (duration != null) parts += Fmt.duration(duration)
        parts += Fmt.size(item.size)
    }
    if (item.modified > 0) parts += Fmt.date(item.modified)
    return parts.joinToString(" · ")
}

/** Length of a video or audio file in ms (read in the background), or null. */
@Composable
fun rememberDuration(item: FileItem): Long? {
    val wanted = MediaInfo.hasDuration(item)
    val ms by produceState(if (wanted) MediaInfo.known(item) else -1L, item.path, item.size, item.modified, wanted) {
        // Instant when already read; otherwise read now (also after the file was replaced).
        value = if (wanted) MediaInfo.duration(item) else -1L
    }
    return ms?.takeIf { it >= 0 }
}

@Composable
private fun FileThumb(item: FileItem, selected: Boolean) {
    val ctx = LocalContext.current
    val color = kindColor(item.kind)
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else color.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected -> Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary)
            (item.kind == FileKind.IMAGE || item.kind == FileKind.VIDEO) && item.canRead -> {
                Icon(kindIcon(item.kind), null, tint = color)
                // Size and date in the cache key: a file replaced from the PC gets a new thumbnail.
                val request = remember(item.path, item.size, item.modified) {
                    ImageRequest.Builder(ctx)
                        .data(File(item.path))
                        .memoryCacheKeyExtra("v", "${item.size}:${item.modified}")
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
            item.kind == FileKind.APK && item.canRead -> ApkIcon(item.path, color)
            else -> Icon(kindIcon(item.kind), null, tint = color)
        }
    }
}

@Composable
private fun ApkIcon(path: String, fallbackTint: Color) {
    val ctx = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = ctx.packageManager
                val appInfo = pm.getPackageArchiveInfo(path, 0)?.applicationInfo ?: return@runCatching null
                appInfo.sourceDir = path
                appInfo.publicSourceDir = path
                val d = appInfo.loadIcon(pm)
                val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                d.setBounds(0, 0, 96, 96)
                d.draw(Canvas(b))
                b.asImageBitmap()
            }.getOrNull()
        }
    }
    val b = bitmap
    if (b != null) Image(b, null, Modifier.size(36.dp))
    else Icon(Icons.Rounded.Android, null, tint = fallbackTint)
}

// ---------- Breadcrumbs ----------

private val SD_ROOT = Regex("^/storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")

/** Splits a path into (label, path) pairs, showing friendly names for storage roots. */
fun crumbsFor(path: String, internalLabel: String, sdLabel: String): List<Pair<String, String>> {
    val (start, label) = when {
        path.startsWith("/storage/emulated/0") -> "/storage/emulated/0" to internalLabel
        SD_ROOT.containsMatchIn(path) -> SD_ROOT.find(path)!!.value to sdLabel
        else -> "/" to "/"
    }
    val list = mutableListOf(label to start)
    var acc = start.trimEnd('/')
    path.removePrefix(start).split('/').filter { it.isNotEmpty() }.forEach { seg ->
        acc = "$acc/$seg"
        list += seg to acc
    }
    return list
}

@Composable
fun rememberCrumbs(path: String): List<Pair<String, String>> {
    val internal = stringResource(R.string.crumb_internal)
    val sd = stringResource(R.string.crumb_sd)
    return remember(path, internal, sd) { crumbsFor(path, internal, sd) }
}

@Composable
fun Breadcrumbs(path: String, onClick: (String) -> Unit) {
    val crumbs = rememberCrumbs(path)
    val state = rememberLazyListState()
    LaunchedEffect(path) { state.scrollToItem(crumbs.lastIndex.coerceAtLeast(0)) }
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().height(40.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(crumbs) { i, (label, p) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (i > 0) Icon(
                    Icons.Rounded.ChevronRight, null,
                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val last = i == crumbs.lastIndex
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (last) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !last) { onClick(p) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
}

// ---------- Empty states and banners ----------

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        IconBubble(icon, size = 80, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (text.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null) {
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun InfoBanner(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(12.dp),
        )
    }
}

// ---------- Dialogs ----------

private fun validName(n: String) = n.isNotBlank() && '/' !in n && n != "." && n != ".."

@Composable
fun NameDialog(title: String, initial: String, confirmLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTextFieldState(initial)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Select the name without its extension, like any file manager does.
        val dot = initial.lastIndexOf('.')
        if (dot > 0) state.edit { selection = TextRange(0, dot) } else state.setTextAndSelectAll(initial)
        focus.requestFocus()
    }
    val name = state.text.toString().trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                state = state,
                lineLimits = TextFieldLineLimits.SingleLine,
                label = { Text(stringResource(R.string.name)) },
                isError = name.isNotEmpty() && !validName(name),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = validName(name) && name != initial) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun DeleteDialog(items: List<FileItem>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (items.size == 1) stringResource(R.string.delete_one_title, items[0].name)
                else stringResource(R.string.delete_many_title, items.size)
            )
        },
        text = {
            Column {
                Text(stringResource(R.string.cannot_undo))
                if (items.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    items.take(5).forEach {
                        Text("• ${it.name}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                    if (items.size > 5) {
                        Text(stringResource(R.string.and_more, items.size - 5), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun DetailsDialog(item: FileItem, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val details by produceState<FileDetails?>(null, item.path) { value = FileRepo.details(item) }
    val d = details
    val yes = stringResource(R.string.yes)
    val no = stringResource(R.string.no)
    val pathLabel = stringResource(R.string.path)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailRow(pathLabel, item.path, mono = true)
                DetailRow(
                    stringResource(R.string.type),
                    if (item.isDir) stringResource(R.string.folder)
                    else item.mime ?: stringResource(R.string.unknown_type, item.extension),
                )
                val sizeText = when {
                    d == null -> stringResource(R.string.calculating)
                    d.partial -> stringResource(R.string.size_partial, Fmt.size(d.bytes))
                    else -> Fmt.size(d.bytes)
                }
                DetailRow(stringResource(R.string.size), sizeText)
                rememberDuration(item)?.let { DetailRow(stringResource(R.string.duration), Fmt.duration(it)) }
                if (item.isDir && d != null && !item.viaRoot) {
                    DetailRow(stringResource(R.string.contents), stringResource(R.string.contents_value, d.files, d.dirs))
                }
                if (item.modified > 0) DetailRow(stringResource(R.string.modified), Fmt.date(item.modified))
                DetailRow(stringResource(R.string.permissions), d?.mode ?: "—", mono = true)
                if (d?.uid != null) DetailRow(stringResource(R.string.owner), "${d.uid}:${d.gid}", mono = true)
                d?.linkTarget?.let { DetailRow(stringResource(R.string.link_target), it, mono = true) }
                DetailRow(
                    stringResource(R.string.app_access),
                    stringResource(R.string.app_access_value, if (item.canRead) yes else no, if (item.canWrite) yes else no),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            TextButton(onClick = { FileActions.copyText(ctx, pathLabel, item.path) }) {
                Text(stringResource(R.string.copy_path))
            }
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String, mono: Boolean = false) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        )
    }
}
