package dev.androidstorage.explorer.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.androidstorage.explorer.ExplorerViewModel
import dev.androidstorage.explorer.FileActions
import dev.androidstorage.explorer.R
import dev.androidstorage.explorer.data.FileItem
import dev.androidstorage.explorer.data.FileRepo
import dev.androidstorage.explorer.data.NoReadAccessException
import dev.androidstorage.explorer.data.TextContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextViewerScreen(vm: ExplorerViewModel, item: FileItem, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val content by produceState<Result<TextContent>?>(null, item.path) { value = FileRepo.readText(item) }
    var wrap by rememberSaveable { mutableStateOf(true) }
    val loaded = content?.getOrNull()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                    }
                },
                title = {
                    Column {
                        Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            item.parent,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { wrap = !wrap }) {
                        Icon(Icons.AutoMirrored.Rounded.WrapText, stringResource(R.string.line_wrap))
                    }
                    if (loaded != null) IconButton(onClick = { FileActions.copyText(ctx, item.name, loaded.text) }) {
                        Icon(Icons.Rounded.ContentCopy, stringResource(R.string.copy_all))
                    }
                    if (item.canRead) IconButton(onClick = { FileActions.open(ctx, item, chooser = true) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.open_with))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val r = content
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                r == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                r.isFailure -> {
                    val e = r.exceptionOrNull()
                    EmptyState(
                        Icons.Rounded.ErrorOutline,
                        stringResource(R.string.cannot_read),
                        if (e is NoReadAccessException) stringResource(R.string.read_needs_root) else e?.message.orEmpty(),
                    )
                }
                else -> {
                    val c = r.getOrThrow()
                    val lines = remember(c) { c.text.lines() }
                    val gutter = (lines.size.toString().length * 9 + 12).dp
                    LazyColumn(
                        Modifier.fillMaxSize().then(if (wrap) Modifier else Modifier.horizontalScroll(rememberScrollState())),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
                    ) {
                        if (c.binary) item { InfoBanner(stringResource(R.string.binary_warning)) }
                        if (c.truncated) item { InfoBanner(stringResource(R.string.truncated_warning)) }
                        itemsIndexed(lines) { i, line ->
                            Row {
                                Text(
                                    "${i + 1}",
                                    modifier = Modifier.width(gutter).padding(end = 8.dp),
                                    textAlign = TextAlign.End,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                )
                                Text(
                                    line,
                                    modifier = Modifier.padding(end = 16.dp),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    softWrap = wrap,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
