package nl.nanartravel.app.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/** Stop marker palette shared by Google Maps bitmap markers and the schematic canvas. */
internal val OriginStopColor = Color(0xFF10B981)
internal val DestinationStopColor = Color(0xFFEF4444)

/**
 * Pre-renders crisp, density-scaled circular stop markers (origin, transfer, destination) for Google Maps
 * so markers draw as cached flat bitmaps with zero per-frame ComposeView overhead.
 */
internal object MapStopBitmaps {
    private data class Key(
        val kind: RouteStopKind,
        val accentArgb: Int,
        val isDark: Boolean,
        val focused: Boolean,
    )

    private val cache = ConcurrentHashMap<Key, BitmapDescriptor>()

    @Volatile
    private var cachedDensityDpi: Int = 0

    private fun ensureDensityDpi(densityDpi: Int) {
        if (cachedDensityDpi == densityDpi) return
        synchronized(this) {
            if (cachedDensityDpi == densityDpi) return
            cache.clear()
            cachedDensityDpi = densityDpi
        }
    }

    fun descriptor(
        context: Context,
        kind: RouteStopKind,
        accentColor: Color,
        isDark: Boolean,
        focused: Boolean,
    ): BitmapDescriptor? {
        val metrics = context.resources.displayMetrics
        ensureDensityDpi(metrics.densityDpi)
        val key = Key(kind, accentColor.toArgb(), isDark, focused)
        return cache[key] ?: runCatching {
            val bitmap = renderBitmap(kind, accentColor.toArgb(), isDark, focused, metrics.density)
            BitmapDescriptorFactory.fromBitmap(bitmap).also { cache[key] = it }
        }.getOrNull()
    }

    private fun renderBitmap(
        kind: RouteStopKind,
        accentArgb: Int,
        isDark: Boolean,
        focused: Boolean,
        density: Float,
    ): Bitmap {
        val dp = density.coerceAtLeast(1f)
        val diameterDp = when (kind) {
            RouteStopKind.ORIGIN -> 20f
            RouteStopKind.TRANSFER -> if (focused) 16f else 14f
            RouteStopKind.DESTINATION -> 22f
        }
        val sizePx = ceil((diameterDp + 4f) * dp).toInt().coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val alphaScale = if (focused || kind != RouteStopKind.TRANSFER) 1f else 0.72f
        val rimColor = if (isDark) 0xD9070B14.toInt() else 0x4D0F172A
        val outerRadius = (diameterDp / 2f) * dp

        // Subtle outer contrast rim / shadow halo.
        paint.style = Paint.Style.FILL
        paint.color = applyAlpha(rimColor, alphaScale)
        canvas.drawCircle(cx, cy + 0.75f * dp, outerRadius + 1.25f * dp, paint)

        when (kind) {
            RouteStopKind.ORIGIN -> {
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(cx, cy, outerRadius, paint)
                paint.color = OriginStopColor.toArgb()
                canvas.drawCircle(cx, cy, outerRadius - 2.6f * dp, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(cx, cy, 2.2f * dp, paint)
            }
            RouteStopKind.TRANSFER -> {
                paint.color = applyAlpha(accentArgb, alphaScale)
                canvas.drawCircle(cx, cy, outerRadius, paint)
                paint.color = applyAlpha(0xFFFFFFFF.toInt(), alphaScale)
                canvas.drawCircle(cx, cy, outerRadius - 2.5f * dp, paint)
            }
            RouteStopKind.DESTINATION -> {
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(cx, cy, outerRadius, paint)
                paint.color = DestinationStopColor.toArgb()
                canvas.drawCircle(cx, cy, outerRadius - 2.6f * dp, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(cx, cy, 2.8f * dp, paint)
            }
        }
        return bitmap
    }

    private fun applyAlpha(argb: Int, factor: Float): Int {
        if (factor >= 0.999f) return argb
        val a = ((argb ushr 24) * factor).toInt().coerceIn(0, 255)
        return (argb and 0x00FFFFFF) or (a shl 24)
    }
}
