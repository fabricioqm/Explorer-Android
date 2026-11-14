package dev.androidstorage.explorer

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList

/**
 * Per-app language (Android 13+). An empty tag means "follow the system language".
 * Android stores the choice itself and recreates the screen with the new language.
 */
object AppLanguage {
    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= 33

    fun current(ctx: Context): String {
        if (Build.VERSION.SDK_INT < 33) return ""
        val locales = ctx.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return ""
        return if (locales.isEmpty) "" else locales[0].language
    }

    fun set(ctx: Context, tag: String) {
        if (Build.VERSION.SDK_INT < 33) return
        ctx.getSystemService(LocaleManager::class.java)?.applicationLocales =
            if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }
}
