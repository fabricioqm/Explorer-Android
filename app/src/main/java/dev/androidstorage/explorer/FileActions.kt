package dev.androidstorage.explorer

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import dev.androidstorage.explorer.data.FileItem
import java.io.File

object FileActions {

    private fun uriFor(ctx: Context, path: String): Uri =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(path))

    private fun toast(ctx: Context, @StringRes text: Int) =
        Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()

    fun open(ctx: Context, item: FileItem, chooser: Boolean = false) {
        val uri = runCatching { uriFor(ctx, item.path) }.getOrElse {
            toast(ctx, R.string.cannot_open); return
        }
        val title = ctx.getString(R.string.open_with)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, item.mime ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            ctx.startActivity(if (chooser) Intent.createChooser(intent, title) else intent)
        } catch (_: ActivityNotFoundException) {
            // No app recognises the type: let the user pick any app.
            try {
                val any = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "*/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(any, title))
            } catch (_: ActivityNotFoundException) {
                toast(ctx, R.string.no_app)
            }
        }
    }

    fun share(ctx: Context, items: List<FileItem>) {
        val files = items.filter { !it.isDir }
        if (files.isEmpty()) {
            toast(ctx, R.string.share_files_only); return
        }
        val uris = ArrayList(files.mapNotNull { runCatching { uriFor(ctx, it.path) }.getOrNull() })
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(files[0].mime ?: "*/*")
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).setType("*/*")
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        ctx.startActivity(Intent.createChooser(intent, ctx.getString(R.string.share)))
    }

    fun copyText(ctx: Context, label: String, text: String) {
        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun requestAllFilesAccess(ctx: Context) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
            )
        } catch (_: ActivityNotFoundException) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    /**
     * Opens the file manager Android ships hidden (DocumentsUI), the same one
     * reachable from Settings › Storage › Files.
     */
    @Suppress("DEPRECATION")
    fun openSystemFileManager(ctx: Context): Boolean {
        val root = DocumentsContract.buildRootUri("com.android.externalstorage.documents", "primary")
        fun view() = Intent(Intent.ACTION_VIEW)
            .setDataAndType(root, "vnd.android.document/root")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val resolved = ctx.packageManager
            .queryIntentActivities(view(), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }
            .filter { it.contains("documentsui") }
        val candidates = (resolved + listOf("com.google.android.documentsui", "com.android.documentsui")).distinct()

        val attempts = candidates.map { view().setPackage(it) } + listOf(
            view(),
            Intent("android.provider.action.BROWSE").setData(root).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        for (intent in attempts) {
            try {
                ctx.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        toast(ctx, R.string.system_fm_missing)
        return false
    }
}
