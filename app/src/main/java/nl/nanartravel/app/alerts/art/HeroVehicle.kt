package nl.nanartravel.app.alerts.art

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import nl.nanartravel.app.alerts.art.VehiclePaint.fill
import nl.nanartravel.app.alerts.art.VehiclePaint.polygon
import nl.nanartravel.app.alerts.art.VehiclePaint.shade
import nl.nanartravel.app.alerts.art.VehiclePaint.vertical

/**
 * The vehicle in a 3/4 view for the Live Update's header (as a ride app shows the car): the long side in the livery,
 * the front going back into depth, the roof seen from above, lit from the top left so each face has its own shade.
 * An oblique projection: [Box] holds the side face and the offset of the far edge.
 */
internal object HeroVehicle {
    class Box(
        val x0: Float, val x1: Float, val y0: Float, val y1: Float,
        val ox: Float, val oy: Float, val nose: Float, val width: Float, val height: Float,
    ) {
        val bodyH get() = y1 - y0
    }

    fun draw(canvas: Canvas, kind: VehicleKind, livery: Livery, width: Float, height: Float) {
        val long = if (kind == VehicleKind.BUS) 0.62f else 0.7f
        val x0 = width * 0.05f
        val bodyH = height * if (kind == VehicleKind.TRAM) 0.36f else 0.42f
        val y1 = height * 0.78f
        val b = Box(
            x0, x0 + width * long, y1 - bodyH, y1, width * 0.2f, -height * 0.16f,
            if (kind == VehicleKind.TRAIN) width * 0.05f else 0f, width, height,
        )
        VehiclePaint.shadow(canvas, polygon(b.x0, b.y1, b.x1, b.y1, b.x1 + b.ox, b.y1 + b.oy, b.x0 + b.ox, b.y1 + b.oy), height * 0.04f, 128)
        // Roof, lit most.
        canvas.drawPath(
            polygon(b.x0, b.y0, b.x1, b.y0, b.x1 + b.ox, b.y0 + b.oy, b.x0 + b.ox, b.y0 + b.oy),
            fill(vertical(b.y0 + b.oy, b.y0, intArrayOf(shade(livery.roof, 0.3f), shade(livery.roof, -0.05f)))),
        )
        // Front, in shade.
        canvas.drawPath(
            polygon(b.x1, b.y0, b.x1 + b.ox, b.y0 + b.oy, b.x1 + b.ox + b.nose, b.y1 + b.oy, b.x1 + b.nose, b.y1),
            fill(LinearGradient(b.x1, 0f, b.x1 + b.ox, 0f, shade(livery.body, -0.3f), shade(livery.body, -0.5f), Shader.TileMode.CLAMP)),
        )
        canvas.drawPath(
            polygon(
                b.x1 + width * 0.012f, b.y0 + bodyH * 0.12f, b.x1 + b.ox - width * 0.01f, b.y0 + b.oy + bodyH * 0.12f,
                b.x1 + b.ox + b.nose * 0.5f - width * 0.008f, b.y0 + b.oy + bodyH * 0.52f, b.x1 + b.nose * 0.5f + width * 0.014f, b.y0 + bodyH * 0.52f,
            ),
            fill(VehiclePaint.glass(b.x1, b.y0 + b.oy, b.x1 + b.ox, b.y0 + bodyH * 0.5f)),
        )
        // Side, the livery, lit from above.
        val side = polygon(b.x0, b.y0, b.x1, b.y0, b.x1 + b.nose, b.y1, b.x0, b.y1)
        canvas.drawPath(side, fill(vertical(b.y0, b.y1, intArrayOf(
            shade(livery.body, 0.18f), livery.body, shade(livery.body, -0.28f),
        ), floatArrayOf(0f, 0.5f, 1f))))
        livery.stripe?.let {
            canvas.drawRect(b.x0, b.y1 - bodyH * 0.16f, b.x1 + b.nose * 0.8f, b.y1 - bodyH * 0.08f, fill(color = it))
        }
        HeroDetails.windows(canvas, kind, livery, b)
        HeroDetails.sheen(canvas, side, b)
        HeroDetails.front(canvas, b)
        if (kind == VehicleKind.TRAIN || kind == VehicleKind.TRAM) {
            val px = b.x0 + (b.x1 - b.x0) * 0.4f + b.ox * 0.5f
            val py = b.y0 + b.oy * 0.5f
            canvas.drawPath(android.graphics.Path().apply {
                moveTo(px - width * 0.04f, py); lineTo(px, py - height * 0.1f); lineTo(px + width * 0.05f, py - height * 0.1f)
            }, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = (height * 0.012f).coerceAtLeast(1.5f); color = 0xFF2A2F36.toInt()
            })
        }
        canvas.drawPath(android.graphics.Path().apply {
            moveTo(b.x0 + 2f, b.y0 + 1f); lineTo(b.x1, b.y0 + 1f); lineTo(b.x1 + b.ox, b.y0 + b.oy + 1f)
        }, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = (height * 0.008f).coerceAtLeast(1f); color = 0x99FFFFFF.toInt()
        })
        HeroDetails.wheels(canvas, kind, b)
    }
}
