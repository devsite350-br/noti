package dev.noti.app.util

import android.content.Context
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.util.concurrent.ConcurrentHashMap

/** App names and icons, cached in memory. */
class AppInfoCache(context: Context) {
    private val pm = context.applicationContext.packageManager
    private val labels = ConcurrentHashMap<String, String>()
    private val icons = LruCache<String, ImageBitmap>(150)
    private val missingIcons = ConcurrentHashMap.newKeySet<String>()

    fun label(pkg: String): String = labels.getOrPut(pkg) {
        runCatching {
            @Suppress("DEPRECATION")
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }

    fun cachedIcon(pkg: String): ImageBitmap? = icons.get(pkg)

    /** Blocking; call off the main thread. */
    fun loadIcon(pkg: String): ImageBitmap? {
        icons.get(pkg)?.let { return it }
        if (pkg in missingIcons) return null
        return runCatching {
            pm.getApplicationIcon(pkg).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
        }.onSuccess { icons.put(pkg, it) }
            .onFailure { missingIcons += pkg }
            .getOrNull()
    }

    private companion object {
        const val ICON_PX = 128
    }
}
