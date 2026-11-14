package dev.androidstorage.explorer.ui

import android.os.Environment
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.androidstorage.explorer.AppLanguage
import dev.androidstorage.explorer.ExplorerViewModel
import dev.androidstorage.explorer.FileActions
import dev.androidstorage.explorer.R
import dev.androidstorage.explorer.data.FileRepo
import dev.androidstorage.explorer.data.Fmt
import dev.androidstorage.explorer.data.Volume
import java.io.File

private data class QuickFolder(@StringRes val label: Int, val icon: ImageVector, val path: String)

private fun quickFolders(p: String): List<QuickFolder> {
    fun first(vararg paths: String) = paths.firstOrNull { File(it).isDirectory } ?: paths.first()
    return listOf(
        QuickFolder(R.string.q_downloads, Icons.Rounded.Download, "$p/Download"),
        QuickFolder(R.string.q_camera, Icons.Rounded.PhotoCamera, "$p/DCIM/Camera"),
        QuickFolder(R.string.q_screenshots, Icons.Rounded.Screenshot, first("$p/Pictures/Screenshots", "$p/DCIM/Screenshots")),
        QuickFolder(R.string.q_pictures, Icons.Rounded.Image, "$p/Pictures"),
        QuickFolder(R.string.q_documents, Icons.Rounded.Description, "$p/Documents"),
        QuickFolder(R.string.q_music, Icons.Rounded.MusicNote, "$p/Music"),
        QuickFolder(R.string.q_movies, Icons.Rounded.Movie, "$p/Movies"),
        QuickFolder(R.string.q_whatsapp, Icons.Rounded.Forum, "$p/Android/media/com.whatsapp/WhatsApp/Media"),
        QuickFolder(R.string.q_android, Icons.Rounded.Android, "$p/Android"),
    ).filter { File(it.path).isDirectory }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: ExplorerViewModel, hasAccess: Boolean, refreshKey: Int, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val volumes = remember(refreshKey, hasAccess) { FileRepo.volumes(ctx) }
    val primary = volumes.firstOrNull { !it.removable }?.path
        ?: Environment.getExternalStorageDirectory().path
    val quick = remember(primary, refreshKey, hasAccess) { quickFolders(primary) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = { LanguageMenu() },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = pad.calculateTopPadding() + 4.dp,
                bottom = pad.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!hasAccess) item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    onClick = { FileActions.requestAllFilesAccess(ctx) },
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            stringResource(R.string.home_no_access),
                            Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { FileActions.requestAllFilesAccess(ctx) }) {
                            Text(stringResource(R.string.action_enable))
                        }
                    }
                }
            }

            item { SectionTitle(stringResource(R.string.section_storage)) }
            items(volumes, key = { it.path }) { v -> StorageCard(v) { vm.openRoot(v.path) } }
            item {
                NavCard(
                    icon = Icons.Rounded.Memory,
                    title = stringResource(R.string.system_root),
                    subtitle = stringResource(R.string.system_root_sub),
                ) { vm.openRoot("/") }
            }

            if (quick.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.section_quick)) }
                items(quick.chunked(2)) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { q ->
                            QuickTile(q, Modifier.weight(1f)) { vm.openFolder(q.path, primary) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            item { SectionTitle(stringResource(R.string.section_other)) }
            item {
                NavCard(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    title = stringResource(R.string.hidden_fm),
                    subtitle = stringResource(R.string.hidden_fm_sub),
                ) { FileActions.openSystemFileManager(ctx) }
            }
        }
    }
}

/** Language picker: follow the system, English or Spanish (Android 13+). */
@Composable
private fun LanguageMenu() {
    if (!AppLanguage.isSupported) return
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val current = remember(open) { AppLanguage.current(ctx) }
    val options = listOf(
        "" to stringResource(R.string.language_system),
        "en" to stringResource(R.string.language_en),
        "es" to stringResource(R.string.language_es),
    )
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.Language, stringResource(R.string.language)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (tag, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = { if (current == tag) Icon(Icons.Rounded.Check, null) },
                    onClick = {
                        open = false
                        if (current != tag) AppLanguage.set(ctx, tag)
                    },
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun StorageCard(v: Volume, onClick: () -> Unit) {
    val used = (v.total - v.free).coerceAtLeast(0)
    val fraction = if (v.total > 0) used.toFloat() / v.total else 0f
    Card(onClick = onClick, shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBubble(if (v.removable) Icons.Rounded.SdCard else Icons.Rounded.PhoneAndroid)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(v.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.storage_usage, Fmt.size(used), Fmt.size(v.total), Fmt.size(v.free)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NavCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(onClick = onClick, shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun QuickTile(q: QuickFolder, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBubble(q.icon, size = 40)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(q.label),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
