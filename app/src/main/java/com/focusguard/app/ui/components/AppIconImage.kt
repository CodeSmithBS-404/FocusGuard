package com.focusguard.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections

/**
 * Singleton downsampled app icon cache (96x96px) shared across all LazyColumn screens.
 * Loads asynchronously on Dispatchers.IO and negatively caches missing packages so
 * uninstalled apps never hammer PackageManager during scroll recompositions.
 */
object AppIconCache {
    private const val MAX_ENTRIES = 120
    private const val ICON_PX = 96

    private val cache = LruCache<String, ImageBitmap>(MAX_ENTRIES)
    private val missingPackages: MutableSet<String> =
        Collections.synchronizedSet(mutableSetOf<String>())

    fun get(pkg: String): ImageBitmap? = cache.get(pkg)

    fun isKnownMissing(pkg: String): Boolean = pkg in missingPackages

    suspend fun loadOrGet(context: Context, packageName: String): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        if (packageName.isBlank() || packageName in missingPackages) return null
        return withContext(Dispatchers.IO) {
            cache.get(packageName)?.let { return@withContext it }
            runCatching {
                val drawable = context.applicationContext.packageManager.getApplicationIcon(packageName)
                val img = drawableToBitmap(drawable, ICON_PX).asImageBitmap()
                cache.put(packageName, img)
                img
            }.getOrElse {
                missingPackages.add(packageName)
                null
            }
        }
    }

    fun clearMissing(pkg: String) {
        missingPackages.remove(pkg)
    }

    fun evictAll() {
        cache.evictAll()
        missingPackages.clear()
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bmp
    }
}

@Composable
fun AppIconImage(
    packageName: String,
    appName: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmapState = produceState<ImageBitmap?>(
        initialValue = AppIconCache.get(packageName),
        key1 = packageName
    ) {
        if (value == null && !AppIconCache.isKnownMissing(packageName)) {
            value = AppIconCache.loadOrGet(context, packageName)
        }
    }

    val bmp = bitmapState.value
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = appName,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(11.dp))
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = appName.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
