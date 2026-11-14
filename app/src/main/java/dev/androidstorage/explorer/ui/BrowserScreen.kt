package dev.androidstorage.explorer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.androidstorage.explorer.ExplorerViewModel
import dev.androidstorage.explorer.FileActions
import dev.androidstorage.explorer.R
import dev.androidstorage.explorer.SortBy
import dev.androidstorage.explorer.data.FileItem
import dev.androidstorage.explorer.data.FileRepo
import dev.androidstorage.explorer.data.Listing
import dev.androidstorage.explorer.data.RootShell
import java.io.File

private sealed interface Dlg {
    data object NewFolder : Dlg
    data class Rename(val item: FileItem) : Dlg
    data class Delete(val items: List<FileItem>) : Dlg
    data class Details(val item: FileItem) : Dlg
}

/** Android/data and Android/obb, which Android 11+ hides from every app. */
private fun isRestrictedAndroidDir(path: String) =
    Regex("^/storage/[^/]+(/0)?/Android/(data|obb)(/.*)?$").matches(path)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(vm: ExplorerViewModel, path: String, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    var dialog by remember { mutableStateOf<Dlg?>(null) }

    val items = remember(vm.listing, vm.showHidden, vm.sortBy, vm.sortDesc, vm.query) { vm.visibleItems() }
    val results = vm.searchResults
    val sortedResults = remember(results, vm.sortBy, vm.sortDesc) { results?.sortedWith(vm.comparator()) }
    val writable = remember(path, vm.listing) { File(path).canWrite() }
    val selecting = vm.selection.isNotEmpty()
    val selectedItems = remember(vm.selection, vm.listing, vm.searchResults) { vm.selectedItems() }

    val listState = remember(path) {
        val (i, o) = vm.scroll[path] ?: (0 to 0)
        LazyListState(i, o)
    }
    DisposableEffect(path) {
        onDispose { vm.scroll[path] = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
    }

    // Reads the selection when tapped (not when the list was drawn): once something is
    // selected, a tap selects/deselects instead of opening.
    val onItemClick: (FileItem) -> Unit = { item ->
        when {
            vm.selection.isNotEmpty() -> vm.toggleSelect(item)
            item.isDir -> vm.navigate(item.path)
            item.isTextLike || item.viaRoot -> vm.openText(item)
            else -> FileActions.open(ctx, item)
        }
    }

    Scaffold(
        topBar = {
            Column {
                when {
                    selecting -> SelectionBar(
                        vm = vm,
                        selected = selectedItems,
                        onDelete = { dialog = Dlg.Delete(selectedItems) },
                        onRename = { dialog = Dlg.Rename(it) },
                        onDetails = { dialog = Dlg.Details(it) },
                    )
                    vm.searchOpen -> SearchBar(vm)
                    else -> NormalBar(
                        vm = vm,
                        path = path,
                        writable = writable,
                        onNewFolder = { dialog = Dlg.NewFolder },
                        onDetails = { dialog = Dlg.Details(FileRepo.item(File(path), countChildren = false)) },
                    )
                }
                if (!vm.searchOpen) Breadcrumbs(path) { vm.navigate(it) }
                if (vm.loading || vm.busy || vm.searching) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    Spacer(Modifier.height(4.dp))
                }
            }
        },
        bottomBar = {
            vm.clip?.let { clip ->
                Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.ContentPaste, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            pluralStringResource(
                                if (clip.cut) R.plurals.clip_to_move else R.plurals.clip_to_copy,
                                clip.paths.size, clip.paths.size,
                            ),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = vm::cancelClip) { Text(stringResource(R.string.cancel)) }
                        Button(onClick = vm::paste, enabled = writable && !vm.busy && !vm.searchOpen) {
                            Text(stringResource(R.string.paste_here))
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (writable && !selecting && vm.clip == null && !vm.searchOpen) {
                FloatingActionButton(onClick = { dialog = Dlg.NewFolder }) {
                    Icon(Icons.Rounded.CreateNewFolder, stringResource(R.string.new_folder))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            val listing = vm.listing
            when {
                sortedResults != null -> {
                    if (sortedResults.isEmpty() && !vm.searching) {
                        EmptyState(
                            Icons.Rounded.SearchOff,
                            stringResource(R.string.no_results),
                            stringResource(R.string.no_results_body, vm.query),
                        )
                    } else {
                        FileList(
                            state = rememberLazyListState(),
                            items = sortedResults,
                            vm = vm,
                            showPath = true,
                            header = pluralStringResource(R.plurals.search_results, sortedResults.size, sortedResults.size) +
                                if (vm.searching) stringResource(R.string.searching_suffix) else "",
                            onClick = onItemClick,
                        )
                    }
                }
                listing is Listing.Denied -> {
                    val restricted = isRestrictedAndroidDir(path)
                    EmptyState(
                        icon = Icons.Rounded.Lock,
                        title = stringResource(R.string.no_access),
                        text = stringResource(if (restricted) R.string.android_blocks_dir else R.string.system_dir_denied),
                        actionLabel = if (!restricted && !RootShell.granted) stringResource(R.string.try_root) else null,
                        onAction = vm::tryRoot,
                    )
                }
                listing == null -> {}
                items.isEmpty() -> {
                    val hidden = vm.hiddenCount()
                    when {
                        vm.query.isNotBlank() -> EmptyState(
                            Icons.Rounded.Search,
                            stringResource(R.string.nothing_matches),
                            stringResource(R.string.nothing_matches_body),
                        )
                        hidden > 0 && !vm.showHidden -> EmptyState(
                            Icons.Rounded.FolderOpen,
                            stringResource(R.string.only_hidden),
                            pluralStringResource(R.plurals.only_hidden_body, hidden, hidden),
                            actionLabel = stringResource(R.string.show_hidden),
                            onAction = vm::toggleHidden,
                        )
                        isRestrictedAndroidDir(path) -> EmptyState(
                            Icons.Rounded.Lock,
                            stringResource(R.string.protected_title),
                            stringResource(R.string.protected_body),
                        )
                        else -> EmptyState(Icons.Rounded.FolderOpen, stringResource(R.string.empty_folder), "")
                    }
                }
                else -> FileList(
                    state = listState,
                    items = items,
                    vm = vm,
                    showPath = false,
                    header = null,
                    onClick = onItemClick,
                )
            }
        }
    }

    when (val d = dialog) {
        null -> {}
        Dlg.NewFolder -> NameDialog(
            stringResource(R.string.new_folder), "", stringResource(R.string.create),
            { vm.createFolder(it); dialog = null }, { dialog = null },
        )
        is Dlg.Rename -> NameDialog(
            stringResource(R.string.rename), d.item.name, stringResource(R.string.rename),
            { vm.rename(d.item, it); dialog = null }, { dialog = null },
        )
        is Dlg.Delete -> DeleteDialog(d.items, { vm.delete(d.items); dialog = null }, { dialog = null })
        is Dlg.Details -> DetailsDialog(d.item) { dialog = null }
    }
}

@Composable
private fun FileList(
    state: LazyListState,
    items: List<FileItem>,
    vm: ExplorerViewModel,
    showPath: Boolean,
    header: String?,
    onClick: (FileItem) -> Unit,
) {
    LazyColumn(state = state, contentPadding = PaddingValues(bottom = 96.dp), modifier = Modifier.fillMaxSize()) {
        if (header != null) item {
            Text(
                header,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        items(items, key = { it.path }) { item ->
            FileRow(
                item = item,
                selected = item.path in vm.selection,
                showPath = showPath,
                onClick = { onClick(item) },
                onLongClick = { vm.toggleSelect(item) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NormalBar(
    vm: ExplorerViewModel,
    path: String,
    writable: Boolean,
    onNewFolder: () -> Unit,
    onDetails: () -> Unit,
) {
    val ctx = LocalContext.current
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    val name = rememberCrumbs(path).last().first
    val pathLabel = stringResource(R.string.path)
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
            }
        },
        title = {
            Column {
                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!writable) Text(
                    stringResource(R.string.read_only),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        },
        actions = {
            IconButton(onClick = vm::openSearch) { Icon(Icons.Rounded.Search, stringResource(R.string.search)) }
            Box {
                IconButton(onClick = { sortMenu = true }) {
                    Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort))
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    SortBy.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(stringResource(s.label)) },
                            trailingIcon = { if (vm.sortBy == s) Icon(Icons.Rounded.Check, null) },
                            onClick = { vm.setSort(s); sortMenu = false },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.sort_desc)) },
                        trailingIcon = { Checkbox(checked = vm.sortDesc, onCheckedChange = null) },
                        onClick = { vm.toggleDesc() },
                    )
                }
            }
            Box {
                IconButton(onClick = { moreMenu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.show_hidden)) },
                        leadingIcon = { Icon(Icons.Rounded.Visibility, null) },
                        trailingIcon = { Checkbox(checked = vm.showHidden, onCheckedChange = null) },
                        onClick = { vm.toggleHidden() },
                    )
                    if (writable) MenuItem(stringResource(R.string.new_folder), Icons.Rounded.CreateNewFolder) {
                        moreMenu = false; onNewFolder()
                    }
                    MenuItem(stringResource(R.string.refresh), Icons.Rounded.Refresh) { moreMenu = false; vm.refresh() }
                    MenuItem(stringResource(R.string.folder_details), Icons.Rounded.Info) { moreMenu = false; onDetails() }
                    MenuItem(stringResource(R.string.copy_path), Icons.Rounded.Link) {
                        moreMenu = false; FileActions.copyText(ctx, pathLabel, path)
                    }
                    HorizontalDivider()
                    MenuItem(stringResource(R.string.go_root), Icons.Rounded.Memory) { moreMenu = false; vm.openRoot("/") }
                    MenuItem(stringResource(R.string.home), Icons.Rounded.Home) { moreMenu = false; vm.goHome() }
                }
            }
        },
    )
}

@Composable
private fun MenuItem(text: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(
    vm: ExplorerViewModel,
    selected: List<FileItem>,
    onDelete: () -> Unit,
    onRename: (FileItem) -> Unit,
    onDetails: (FileItem) -> Unit,
) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val single = selected.singleOrNull()
    val pathLabel = stringResource(R.string.path)
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        navigationIcon = {
            IconButton(onClick = vm::clearSelection) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel)) }
        },
        title = { Text("${vm.selection.size}") },
        actions = {
            IconButton(onClick = vm::selectAll) { Icon(Icons.Rounded.SelectAll, stringResource(R.string.select_all)) }
            IconButton(onClick = { vm.copySelection(cut = false) }) {
                Icon(Icons.Rounded.ContentCopy, stringResource(R.string.copy))
            }
            IconButton(onClick = { vm.copySelection(cut = true) }) {
                Icon(Icons.Rounded.ContentCut, stringResource(R.string.cut))
            }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    MenuItem(stringResource(R.string.share), Icons.Rounded.Share) {
                        menu = false; FileActions.share(ctx, selected); vm.clearSelection()
                    }
                    if (single != null) {
                        MenuItem(stringResource(R.string.rename), Icons.Rounded.DriveFileRenameOutline) {
                            menu = false; onRename(single)
                        }
                        MenuItem(stringResource(R.string.details), Icons.Rounded.Info) { menu = false; onDetails(single) }
                        if (!single.isDir) {
                            MenuItem(stringResource(R.string.open_with), Icons.AutoMirrored.Rounded.OpenInNew) {
                                menu = false; vm.clearSelection(); FileActions.open(ctx, single, chooser = true)
                            }
                            MenuItem(stringResource(R.string.view_as_text), Icons.AutoMirrored.Rounded.Article) {
                                menu = false; vm.clearSelection(); vm.openText(single)
                            }
                        }
                        MenuItem(stringResource(R.string.copy_path), Icons.Rounded.Link) {
                            menu = false; FileActions.copyText(ctx, pathLabel, single.path)
                        }
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchBar(vm: ExplorerViewModel) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = vm::closeSearch) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.close_search))
            }
        },
        title = {
            TextField(
                value = vm.query,
                onValueChange = vm::updateQuery,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.deepSearch(); focusManager.clearFocus() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        actions = {
            if (vm.query.isNotEmpty()) IconButton(onClick = { vm.updateQuery("") }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.clear))
            }
            IconButton(onClick = { vm.deepSearch(); focusManager.clearFocus() }) {
                Icon(Icons.Rounded.TravelExplore, stringResource(R.string.search_subfolders))
            }
        },
    )
}
