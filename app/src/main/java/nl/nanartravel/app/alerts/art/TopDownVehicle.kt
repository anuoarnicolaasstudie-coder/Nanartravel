package nl.nanartravel.app.alerts.art

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import nl.nanartravel.app.alerts.art.VehiclePaint.capsule
import nl.nanartravel.app.alerts.art.VehiclePaint.fill
import nl.nanartravel.app.alerts.art.VehiclePaint.shade
import nl.nanartravel.app.alerts.art.VehiclePaint.vertical

/**
 * A vehicle seen from above, nose to the right, as it moves along the Live Update's line (like the car in a ride app):
 * a body shaded like a rounded roof, the livery's side stripes, roof equipment as raised boxes with their own shadows,
 * a pantograph on rail vehicles, tinted glass and a specular highlight. Drawn in a 2:1 box, the tracker's shape.
 */
internal object TopDownVehicle {
    fun draw(canvas: Canvas, kind: VehicleKind, livery: Livery, width: Float, height: Float) {
        val x = width * 0.06f; val w = width * 0.88f; val y = height * 0.2f; val h = height * 0.6f
        val nose = h * when (kind) { VehicleKind.TRAIN -> 0.5f; VehicleKind.BUS -> 0.22f; else -> 0.3f }
        VehiclePaint.shadow(canvas, capsule(x + width * 0.01f, y + height * 0.08f, w, h, h * 0.2f, nose), height * 0.06f, 115)
        val body = capsule(x, y, w, h, h * 0.2f, nose)
        canvas.drawPath(body, fill(vertical(y, y + h, intArrayOf(
            shade(livery.body, -0.35f), shade(livery.body, 0.12f), livery.body, shade(livery.body, -0.45f),
        ), floatArrayOf(0f, 0.3f, 0.55f, 1f))))
        canvas.drawPath(body, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = (height * 0.012f).coerceAtLeast(1f); color = shade(livery.body, -0.55f)
        })
        livery.stripe?.let { stripe ->
            val paint = fill(color = stripe)
            canvas.drawRect(x + h * 0.15f, y + h * 0.04f, x + w - nose, y + h * 0.13f, paint)
            canvas.drawRect(x + h * 0.15f, y + h * 0.87f, x + w - nose, y + h * 0.96f, paint)
        }
        roof(canvas, kind, livery, x + h * 0.22f, y + h * 0.16f, w - nose - h * 0.3f, h * 0.68f, x, y, w, h, height)
        windscreen(canvas, kind, x, y, w, h, nose)
        canvas.drawPath(capsule(x + w * 0.1f, y + h * 0.16f, w * 0.7f, h * 0.05f, 2f, 2f), fill(LinearGradient(
            x, 0f, x + w, 0f, intArrayOf(0x00FFFFFF, 0x8CFFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )))
    }

    private fun roof(
        canvas: Canvas, kind: VehicleKind, livery: Livery,
        rx: Float, ry: Float, rw: Float, rh: Float, x: Float, y: Float, w: Float, h: Float, height: Float,
    ) {
        val roof = capsule(rx, ry, rw, rh, rh * 0.3f, rh * 0.3f)
        canvas.drawPath(roof, fill(vertical(ry, ry + rh, intArrayOf(
            shade(livery.roof, 0.35f), livery.roof, shade(livery.roof, -0.28f),
        ), floatArrayOf(0f, 0.45f, 1f))))
        if (kind == VehicleKind.TRAM) {
            canvas.drawRect(x + w * 0.48f, y + h * 0.02f, x + w * 0.515f, y + h * 0.98f, fill(color = shade(livery.body, -0.55f)))
        }
        val boxes = when (kind) {
            VehicleKind.BUS -> listOf(0.15f to 0.32f)
            VehicleKind.METRO -> listOf(0.1f to 0.22f, 0.62f to 0.22f)
            else -> listOf(0.08f to 0.18f, 0.7f to 0.16f)
        }
        for ((at, length) in boxes) {
            val bx = rx + rw * at; val bw = rw * length; val by = ry + rh * 0.24f; val bh = rh * 0.52f
            VehiclePaint.shadow(canvas, capsule(bx + 1f, by + height * 0.02f, bw, bh, 2f, 2f), height * 0.02f, 77)
            canvas.drawPath(capsule(bx, by, bw, bh, 2f, 2f), fill(vertical(by, by + bh, intArrayOf(
                0xFFFBFBFD.toInt(), 0xFFA9ADB6.toInt(),
            ))))
        }
        if (kind == VehicleKind.TRAIN || kind == VehicleKind.TRAM) {
            val cx = rx + rw * 0.45f; val cy = ry + rh * 0.5f; val dx = rw * 0.09f; val dy = rh * 0.32f
            canvas.drawPath(VehiclePaint.polygon(cx - dx, cy, cx, cy - dy, cx + dx, cy, cx, cy + dy), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = (height * 0.018f).coerceAtLeast(1f); color = 0xFF30353D.toInt()
            })
        }
    }

    private fun windscreen(canvas: Canvas, kind: VehicleKind, x: Float, y: Float, w: Float, h: Float, nose: Float) {
        val wx = x + w - nose - w * 0.07f
        val glass = android.graphics.Path().apply {
            moveTo(wx, y + h * 0.12f); lineTo(wx + w * 0.08f, y + h * 0.1f)
            quadTo(x + w - nose * 0.25f, y + h * 0.5f, wx + w * 0.08f, y + h * 0.9f); lineTo(wx, y + h * 0.88f)
            quadTo(wx + w * 0.03f, y + h * 0.5f, wx, y + h * 0.12f); close()
        }
        canvas.drawPath(glass, fill(VehiclePaint.glass(wx, y, x + w, y + h)))
        if (kind == VehicleKind.BUS) {
            canvas.drawPath(capsule(x + w * 0.02f, y + h * 0.18f, w * 0.04f, h * 0.64f, 2f, 2f), fill(VehiclePaint.glass(x, y, x + w * 0.1f, y + h)))
        }
    }
}
