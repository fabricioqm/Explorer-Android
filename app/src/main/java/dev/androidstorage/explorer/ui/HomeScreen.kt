package dev.androidstorage.explorer.ui

import android.os.Environment
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.androidstorage.explorer.ExplorerViewModel
import dev.androidstorage.explorer.FileActions
import dev.androidstorage.explorer.R
import dev.androidstorage.explorer.data.FileRepo
import dev.androidstorage.explorer.data.Fmt
import dev.androidstorage.explorer.data.StorageBreakdown
import dev.androidstorage.explorer.data.StorageCat
import dev.androidstorage.explorer.data.Volume
import java.io.File

private data class QuickFolder(@StringRes val label: Int, val icon: ImageVector, val path: String, val cat: StorageCat)

private fun quickFolders(p: String): List<QuickFolder> {
    fun first(vararg paths: String) = paths.firstOrNull { File(it).isDirectory } ?: paths.first()
    return listOf(
        QuickFolder(R.string.q_downloads, Icons.Rounded.Download, "$p/Download", StorageCat.DOWNLOADS),
        QuickFolder(R.string.q_camera, Icons.Rounded.PhotoCamera, "$p/DCIM/Camera", StorageCat.CAMERA),
        // Screenshots live inside Pictures, so they share its color.
        QuickFolder(
            R.string.q_screenshots, Icons.Rounded.Screenshot,
            first("$p/Pictures/Screenshots", "$p/DCIM/Screenshots"), StorageCat.PICTURES,
        ),
        QuickFolder(R.string.q_pictures, Icons.Rounded.Image, "$p/Pictures", StorageCat.PICTURES),
        QuickFolder(R.string.q_documents, Icons.Rounded.Description, "$p/Documents", StorageCat.DOCUMENTS),
        QuickFolder(R.string.q_music, Icons.Rounded.MusicNote, "$p/Music", StorageCat.MUSIC),
        QuickFolder(R.string.q_movies, Icons.Rounded.Movie, "$p/Movies", StorageCat.MOVIES),
        QuickFolder(
            R.string.q_whatsapp, Icons.Rounded.Forum,
            "$p/Android/media/com.whatsapp/WhatsApp/Media", StorageCat.WHATSAPP,
        ),
        QuickFolder(R.string.q_android, Icons.Rounded.Android, "$p/Android", StorageCat.ANDROID),
    ).filter { File(it.path).isDirectory }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: ExplorerViewModel, hasAccess: Boolean, refreshKey: Int, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    // Re-read when files change (e.g. from a PC over USB), so free space stays current.
    val filesVersion = vm.filesVersion
    val volumes = remember(refreshKey, hasAccess, filesVersion) { FileRepo.volumes(ctx) }
    val primaryVolume = volumes.firstOrNull { !it.removable }
    val primary = primaryVolume?.path ?: Environment.getExternalStorageDirectory().path
    val quick = remember(primary, refreshKey, hasAccess, filesVersion) { quickFolders(primary) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var detailsFor by remember { mutableStateOf<Volume?>(null) }

    LaunchedEffect(primaryVolume?.path, refreshKey, hasAccess, filesVersion) {
        primaryVolume?.let { vm.scanStorage(it) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = vm::openSettings) {
                        Icon(Icons.Rounded.Settings, stringResource(R.string.settings))
                    }
                },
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
            items(volumes, key = { it.path }) { v ->
                val b = vm.breakdown?.takeIf { it.root == v.path }
                StorageCard(
                    v = v,
                    breakdown = b,
                    analyzing = !v.removable && vm.scanning && b == null,
                    onClick = { vm.openRoot(v.path) },
                    onDetails = { detailsFor = v },
                )
            }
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
                            QuickTile(q, Modifier.weight(1f)) { vm.openShortcut(q.path) }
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

    val shown = detailsFor
    val b = vm.breakdown
    if (shown != null && b != null && b.root == shown.path) {
        BreakdownSheet(
            title = shown.label,
            breakdown = b,
            onOpenFolder = { folder ->
                detailsFor = null
                vm.openFolder(folder, shown.path)
            },
            onDismiss = { detailsFor = null },
        )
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
private fun StorageCard(
    v: Volume,
    breakdown: StorageBreakdown?,
    analyzing: Boolean,
    onClick: () -> Unit,
    onDetails: () -> Unit,
) {
    val used = (v.total - v.free).coerceAtLeast(0)
    val cardColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val usage = stringResource(R.string.storage_usage, Fmt.size(used), Fmt.size(v.total), Fmt.size(v.free))
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(if (v.removable) Icons.Rounded.SdCard else Icons.Rounded.PhoneAndroid)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(v.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        usage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            SegmentedBar(
                parts = if (breakdown != null) breakdownParts(breakdown)
                else listOf(MaterialTheme.colorScheme.primary to used),
                total = breakdown?.total ?: v.total,
                gapColor = cardColor,
                description = usage,
            )
            Row(
                Modifier.fillMaxWidth().height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                when {
                    breakdown != null -> TextButton(onClick = onDetails) {
                        Text(stringResource(R.string.view_details))
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
                    }
                    analyzing -> Text(
                        stringResource(R.string.analyzing),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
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
            // Same color as this folder's segment in the storage bar.
            IconBubble(q.icon, size = 40, tint = catColor(q.cat))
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
