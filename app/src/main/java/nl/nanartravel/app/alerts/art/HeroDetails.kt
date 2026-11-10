package nl.nanartravel.app.alerts.art

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import nl.nanartravel.app.alerts.art.VehiclePaint.fill
import nl.nanartravel.app.alerts.art.VehiclePaint.oval
import nl.nanartravel.app.alerts.art.VehiclePaint.polygon
import nl.nanartravel.app.alerts.art.VehiclePaint.shade

/** The details that make [HeroVehicle] read as a real vehicle: windows, a sheen, lights, a display, wheels. */
internal object HeroDetails {
    fun windows(canvas: Canvas, kind: VehicleKind, livery: Livery, b: HeroVehicle.Box) {
        val w = b.width
        val wy = b.y0 + b.bodyH * 0.14f
        val wh = b.bodyH * if (kind == VehicleKind.BUS) 0.4f else 0.34f
        canvas.drawRect(
            b.x0 + w * 0.015f, wy - b.bodyH * 0.04f, b.x1 - w * 0.01f, wy + wh + b.bodyH * 0.04f,
            fill(color = livery.stripe ?: shade(livery.body, -0.6f)),
        )
        val n = when (kind) { VehicleKind.BUS -> 4; VehicleKind.TRAM -> 6; else -> 5 }
        val gap = w * 0.012f
        val ww = (b.x1 - b.x0 - w * 0.04f - gap * (n - 1)) / n
        val reflection = fill(color = 0x38FFFFFF)
        for (i in 0 until n) {
            val wx = b.x0 + w * 0.02f + i * (ww + gap)
            canvas.drawRect(wx, wy, wx + ww, wy + wh, fill(VehiclePaint.glass(wx, wy, wx + ww, wy + wh)))
            canvas.drawPath(
                polygon(wx + ww * 0.15f, wy, wx + ww * 0.4f, wy, wx + ww * 0.1f, wy + wh, wx, wy + wh, wx, wy + wh * 0.7f),
                reflection,
            )
        }
    }

    /** A soft light sweeping across the side, as on a polished panel. */
    fun sheen(canvas: Canvas, side: Path, b: HeroVehicle.Box) {
        canvas.save()
        canvas.clipPath(side)
        canvas.drawRect(b.x0, b.y0, b.x1 + b.nose, b.y1, fill(LinearGradient(
            b.x0, b.y0, b.x0 + (b.x1 - b.x0) * 0.6f, b.y1,
            intArrayOf(0x00FFFFFF, 0x47FFFFFF, 0x00FFFFFF), floatArrayOf(0.3f, 0.45f, 0.6f), Shader.TileMode.CLAMP,
        )))
        canvas.restore()
    }

    /** The destination display above the windscreen and two headlights low on the front. */
    fun front(canvas: Canvas, b: HeroVehicle.Box) {
        val w = b.width
        canvas.drawPath(polygon(
            b.x1 + w * 0.015f, b.y0 + b.bodyH * 0.03f, b.x1 + b.ox - w * 0.012f, b.y0 + b.oy + b.bodyH * 0.03f,
            b.x1 + b.ox - w * 0.012f, b.y0 + b.oy + b.bodyH * 0.1f, b.x1 + w * 0.015f, b.y0 + b.bodyH * 0.1f,
        ), fill(color = 0xFF16181C.toInt()))
        canvas.drawPath(polygon(
            b.x1 + w * 0.03f, b.y0 + b.bodyH * 0.05f, b.x1 + b.ox * 0.7f, b.y0 + b.oy * 0.7f + b.bodyH * 0.05f,
            b.x1 + b.ox * 0.7f, b.y0 + b.oy * 0.7f + b.bodyH * 0.08f, b.x1 + w * 0.03f, b.y0 + b.bodyH * 0.08f,
        ), fill(color = 0xFFFFB300.toInt()))
        for (f in floatArrayOf(0.22f, 0.78f)) {
            val lx = b.x1 + b.nose * 0.8f + b.ox * f
            val ly = b.y1 + b.oy * f - b.bodyH * 0.16f
            val r = w * 0.02f
            canvas.drawCircle(lx, ly, r, fill(RadialGradient(
                lx, ly, r, intArrayOf(0xFFFFFBE6.toInt(), 0xD9FFF0BE.toInt(), 0x00FFF0BE), floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )))
        }
    }

    fun wheels(canvas: Canvas, kind: VehicleKind, b: HeroVehicle.Box) {
        val r = b.bodyH * 0.17f
        val at = when (kind) {
            VehicleKind.BUS -> floatArrayOf(0.2f, 0.78f)
            VehicleKind.TRAM -> floatArrayOf(0.15f, 0.5f, 0.85f)
            else -> floatArrayOf(0.12f, 0.27f, 0.72f, 0.87f)
        }
        val arch = fill(color = 0x8C000000.toInt())
        val tyre = fill(color = 0xFF141619.toInt())
        for (f in at) {
            val cx = b.x0 + (b.x1 - b.x0) * f
            canvas.drawArc(oval(cx, b.y1, r * 1.3f, r * 1.2f), 180f, 180f, true, arch)
            canvas.drawOval(oval(cx, b.y1, r, r * 0.95f), tyre)
            canvas.drawOval(oval(cx, b.y1, r * 0.5f, r * 0.48f), fill(RadialGradient(
                cx - r * 0.2f, b.y1 - r * 0.2f, r * 0.55f, 0xFFF2F4F7.toInt(), 0xFF6B7280.toInt(), Shader.TileMode.CLAMP,
            )))
        }
    }
}
