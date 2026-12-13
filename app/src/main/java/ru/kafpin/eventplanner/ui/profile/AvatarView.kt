package ru.kafpin.eventplanner.ui.profile

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.AttributeSet
import android.util.LruCache
import androidx.appcompat.widget.AppCompatImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.kafpin.eventplanner.data.remote.ApiClient
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

class AvatarView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {
    private var path: String? = null
    private var scope: CoroutineScope? = null
    private var load: Job? = null

    init {
        scaleType = ScaleType.CENTER_CROP
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setImageResource(android.R.drawable.ic_menu_myplaces)
    }

    fun display(avatarUrl: String?) {
        if (path == avatarUrl) return
        path = avatarUrl
        refresh()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        refresh()
    }

    override fun onDetachedFromWindow() {
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    private fun refresh() {
        load?.cancel()
        setImageResource(android.R.drawable.ic_menu_myplaces)
        val url = path ?: return
        val match = avatarPath.matchEntire(url) ?: return
        val id = match.groupValues[1].toLongOrNull() ?: return
        val version = match.groupValues[2]
        avatars.get(url)?.let {
            setImageBitmap(it)
            return
        }
        load = scope?.launch {
            try {
                val api = ApiClient.getEventApi(context.applicationContext)
                val response = api.getAvatar(id, version)
                if (!response.isSuccessful) {
                    response.errorBody()?.close()
                    return@launch
                }
                val bitmap = response.body()?.use { body ->
                    withContext(Dispatchers.IO) { BitmapFactory.decodeStream(body.byteStream()) }
                }
                if (bitmap != null && path == url) {
                    avatars.put(url, bitmap)
                    setImageBitmap(bitmap)
                }
            } catch (_: IOException) {
                // На время сетевого сбоя остаётся стандартная пиктограмма.
            }
        }
    }

    private companion object {
        val avatarPath = Regex("/api/users/([0-9]+)/avatar\\?v=([a-f0-9-]{36})")
        val avatars = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
        }
    }
}

internal fun encodeAvatar(resolver: ContentResolver, uri: Uri): ByteArray {
    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val largest = max(info.size.width, info.size.height)
            val scale = (512.0 / largest).coerceAtMost(1.0)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1),
                (info.size.height * scale).roundToInt().coerceAtLeast(1))
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Unknown image dimensions")
        val options = BitmapFactory.Options()
        while (max(bounds.outWidth, bounds.outHeight) / options.inSampleSize.coerceAtLeast(1) > 1024) {
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Image is unavailable")
    }
    val side = minOf(bitmap.width, bitmap.height)
    val crop = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
    val avatar = if (side > 512) Bitmap.createScaledBitmap(crop, 512, 512, true) else crop
    return ByteArrayOutputStream().use { output ->
        if (!avatar.compress(Bitmap.CompressFormat.JPEG, 85, output)) throw IOException("Could not encode image")
        output.toByteArray()
    }.also {
        if (avatar !== crop) avatar.recycle()
        if (crop !== bitmap) crop.recycle()
        bitmap.recycle()
    }
}
