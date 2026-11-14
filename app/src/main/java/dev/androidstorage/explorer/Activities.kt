package dev.androidstorage.explorer

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import coil3.serviceLoaderEnabled
import coil3.video.VideoFrameDecoder
import dev.androidstorage.explorer.ui.ExplorerApp
import dev.androidstorage.explorer.ui.ExplorerTheme

class App : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            // Thumbnails live in memory only; no copies are ever written to disk.
            .diskCache(null)
            // Don't auto-load extra components (e.g. Coil's network module, if someone added it).
            .serviceLoaderEnabled(false)
            .crossfade(true)
            .build()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ExplorerTheme { ExplorerApp() } }
    }
}

/** Optional "Files" launcher icon: opens Android's hidden file manager and closes. */
class SystemFilesActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FileActions.openSystemFileManager(this)
        finish()
    }
}
