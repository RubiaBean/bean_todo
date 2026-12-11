package app.todo.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import androidx.exifinterface.media.ExifInterface
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppGlyph(packageName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var image by remember(packageName) { mutableStateOf(IconCache.get(packageName)) }
    LaunchedEffect(packageName) {
        if (image != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { IconCache.load(context, packageName) }
        image = loaded
    }
    if (image != null) {
        Image(
            bitmap = image!!,
            contentDescription = null,
            modifier = modifier
                .size(22.dp)
                .clip(RoundedCornerShape(5.dp)),
        )
    }
}

@Composable
fun TodoThumb(path: String, modifier: Modifier = Modifier) {
    var image by remember(path) { mutableStateOf(ThumbCache.get(path)) }
    LaunchedEffect(path) {
        if (image != null) return@LaunchedEffect
        image = withContext(Dispatchers.IO) { ThumbCache.load(path) }
    }
    val bitmap = image ?: return
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp)),
    )
}

fun decodeSampledBitmap(path: String, maxDimensionPx: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val max = maxOf(bounds.outWidth, bounds.outHeight)
    while (max / sample > maxDimensionPx) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = BitmapFactory.decodeFile(path, options) ?: return null
    val oriented = applyExifOrientation(path, decoded)
    return oriented.asImageBitmap()
}

private fun applyExifOrientation(path: String, bitmap: Bitmap): Bitmap {
    val orientation = runCatching {
        ExifInterface(path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.preScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.preScale(-1f, 1f)
        }
        else -> return bitmap
    }
    return runCatching {
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        rotated
    }.getOrDefault(bitmap)
}

private object IconCache {
    private val cache = object : LinkedHashMap<String, ImageBitmap?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>?) = size > 64
    }

    fun get(packageName: String): ImageBitmap? = synchronized(cache) { cache[packageName] }

    fun load(context: android.content.Context, packageName: String): ImageBitmap? {
        synchronized(cache) { cache[packageName] }?.let { return it }
        val bitmap = runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawable.toBitmap(64).asImageBitmap()
        }.getOrNull()
        synchronized(cache) { cache[packageName] = bitmap }
        return bitmap
    }
}

private object ThumbCache {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 48
    }

    fun get(path: String): ImageBitmap? = synchronized(cache) { cache[path] }

    fun load(path: String): ImageBitmap? {
        synchronized(cache) { cache[path] }?.let { return it }
        val bitmap = decodeSampledBitmap(path, 160) ?: return null
        synchronized(cache) { cache[path] = bitmap }
        return bitmap
    }
}

private fun Drawable.toBitmap(size: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    setBounds(0, 0, size, size)
    draw(canvas)
    return bitmap
}
