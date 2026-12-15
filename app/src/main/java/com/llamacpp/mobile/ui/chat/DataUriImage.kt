package com.llamacpp.mobile.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import com.llamacpp.mobile.ui.components.AppIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Longest edge, in pixels, that attached and displayed images are bounded to. */
internal const val MAX_IMAGE_EDGE_PX = 1024
private const val JPEG_QUALITY = 85

/** In-memory LRU cache keyed by data-URI hash + length so scrolling never re-decodes bitmaps. */
private object DataUriBitmapCache {
    // Cap at 16 MB of decoded bitmaps.
    private val cache = object : LruCache<String, ImageBitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
    }

    fun keyFor(dataUri: String): String = "${dataUri.length}:${dataUri.hashCode()}"
    fun get(dataUri: String): ImageBitmap? = cache.get(keyFor(dataUri))
    fun put(dataUri: String, bitmap: ImageBitmap) {
        cache.put(keyFor(dataUri), bitmap)
    }
}

/**
 * Renders a `data:` image with off-main-thread decoding and LRU caching.
 * When [allowFullscreen] is true, tapping opens a full-screen preview dialog.
 */
@Composable
fun DataUriImage(
    dataUri: String,
    modifier: Modifier = Modifier,
    allowFullscreen: Boolean = false,
) {
    val cached = remember(dataUri) { DataUriBitmapCache.get(dataUri) }
    val bitmap by produceState<ImageBitmap?>(initialValue = cached, dataUri) {
        value = cached
        if (cached != null) return@produceState
        val decoded = withContext(Dispatchers.Default) {
            runCatching {
                val encoded = dataUri.substringAfter("base64,", "")
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, MAX_IMAGE_EDGE_PX)
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            }.getOrNull()
        }
        if (decoded != null) DataUriBitmapCache.put(dataUri, decoded)
        value = decoded
    }

    var previewOpen by remember(dataUri) { mutableStateOf(false) }

    bitmap?.let { img ->
        Image(
            bitmap = img,
            contentDescription = "Attached image",
            contentScale = ContentScale.Fit,
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .then(if (allowFullscreen) Modifier.clickable { previewOpen = true } else Modifier),
        )

        if (previewOpen) {
            Dialog(
                onDismissRequest = { previewOpen = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.92f))
                        .clickable { previewOpen = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = img,
                        contentDescription = "Image preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                    )
                    IconButton(
                        onClick = { previewOpen = false },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.55f),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.align(Alignment.TopEnd).padding(20.dp),
                    ) {
                        Icon(AppIcons.Close, contentDescription = "Close preview")
                    }
                }
            }
        }
    }
}

/**
 * Decodes a picked image using [ImageDecoder] (API 29+), which applies EXIF
 * orientation automatically and downscales to at most [MAX_IMAGE_EDGE_PX] on
 * the longest edge, returning a `data:` URI.
 */
internal fun encodeAttachment(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val source = ImageDecoder.createSource(resolver, uri)
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val w = info.size.width
        val h = info.size.height
        val longest = maxOf(w, h)
        if (longest > MAX_IMAGE_EDGE_PX && longest > 0) {
            val scale = MAX_IMAGE_EDGE_PX.toFloat() / longest.toFloat()
            decoder.setTargetSize(
                (w * scale).toInt().coerceAtLeast(1),
                (h * scale).toInt().coerceAtLeast(1),
            )
        }
    }
    try {
        val keepPng = resolver.getType(uri) == "image/png" && bitmap.hasAlpha()
        val mime = if (keepPng) "image/png" else "image/jpeg"
        val out = ByteArrayOutputStream()
        if (keepPng) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } else {
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        return "data:$mime;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    } finally {
        bitmap.recycle()
    }
}

/** Power-of-two `inSampleSize` that brings the longest edge to at most `maxEdge`. */
internal fun sampleSizeFor(width: Int, height: Int, maxEdge: Int): Int {
    var sample = 1
    var longest = maxOf(width, height)
    while (longest / 2 >= maxEdge) {
        longest /= 2
        sample *= 2
    }
    return sample
}
