package jr.brian.thorsm.ui.tools

import androidx.collection.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.graphics.drawable.toBitmap
import jr.brian.thorsm.ui.theme.PreviewSurface
import jr.brian.thorsm.ui.theme.ThemePreviews
import jr.brian.thorsm.ui.theme.ThorSmTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app's launcher icon, loaded off the main thread at the size shown. Empty space while loading or if unknown. */
@Composable
fun AppIcon(packageName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val size = ThorSmTheme.spacing.appIcon
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val iconKey = "$packageName@$sizePx"
    // Cached, so an icon seen before draws in the first frame instead of popping in when a section opens again. The
    // state is made again per key: a changed app never keeps the previous app's icon.
    val icon by key(iconKey) {
        produceState(iconCache[iconKey]) {
            if (value != null) return@produceState
            value = withContext(Dispatchers.IO) {
                runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(sizePx, sizePx).asImageBitmap() }
                    .getOrNull()
                    ?.also { iconCache.put(iconKey, it) }
            }
        }
    }
    Box(modifier.size(size)) {
        // Decorative: the app's name is next to it.
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(size)) }
    }
}

private const val ICON_CACHE_SIZE = 64
private val iconCache = LruCache<String, ImageBitmap>(ICON_CACHE_SIZE)

@ThemePreviews
@Composable
private fun AppIconPreview() {
    PreviewSurface { AppIcon("com.android.settings") }
}
