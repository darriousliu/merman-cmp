package io.merman.compose

import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Appends an SVG 2 endpoint-parameterized elliptical arc (`A rx ry xAxisRotationDeg largeArc sweep x2 y2`)
 * onto a Compose [Path] as exact cubic Bézier segments (max sweep $\pi/2$ per segment), following
 * SVG 2 Appendix F.6.5 and F.6.6.
 */
internal fun Path.svgArcTo(
    x1: Double,
    y1: Double,
    rawRx: Double,
    rawRy: Double,
    xAxisRotationDeg: Double,
    largeArc: Boolean,
    clockwise: Boolean,
    x2: Double,
    y2: Double,
) {
    emitSvgArcCubics(
        x1 = x1,
        y1 = y1,
        rawRx = rawRx,
        rawRy = rawRy,
        xAxisRotationDeg = xAxisRotationDeg,
        largeArc = largeArc,
        clockwise = clockwise,
        x2 = x2,
        y2 = y2,
        onLineTo = { lx, ly -> lineTo(lx.toFloat(), ly.toFloat()) },
        onCubicTo = { c1x, c1y, c2x, c2y, ex, ey ->
            cubicTo(
                c1x.toFloat(),
                c1y.toFloat(),
                c2x.toFloat(),
                c2y.toFloat(),
                ex.toFloat(),
                ey.toFloat(),
            )
        },
    )
}

internal inline fun emitSvgArcCubics(
    x1: Double,
    y1: Double,
    rawRx: Double,
    rawRy: Double,
    xAxisRotationDeg: Double,
    largeArc: Boolean,
    clockwise: Boolean,
    x2: Double,
    y2: Double,
    onLineTo: (x: Double, y: Double) -> Unit,
    onCubicTo: (
        c1x: Double,
        c1y: Double,
        c2x: Double,
        c2y: Double,
        endX: Double,
        endY: Double,
    ) -> Unit,
) {
    if (x1 == x2 && y1 == y2) return

    var rx = abs(rawRx)
    var ry = abs(rawRy)
    if (rx == 0.0 || ry == 0.0 || !rx.isFinite() || !ry.isFinite()) {
        onLineTo(x2, y2)
        return
    }

    val phi = xAxisRotationDeg * PI / 180.0
    val cosPhi = cos(phi)
    val sinPhi = sin(phi)

    // F.6.5.1: Compute (x1', y1')
    val dx2 = (x1 - x2) / 2.0
    val dy2 = (y1 - y2) / 2.0
    val x1p = cosPhi * dx2 + sinPhi * dy2
    val y1p = -sinPhi * dx2 + cosPhi * dy2

    // F.6.6.2: Ensure radii are large enough
    val x1pSq = x1p * x1p
    val y1pSq = y1p * y1p
    val lambda = x1pSq / (rx * rx) + y1pSq / (ry * ry)
    if (lambda > 1.0) {
        val scale = sqrt(lambda)
        rx *= scale
        ry *= scale
    }

    // F.6.5.2: Compute (cx', cy')
    val rxSq = rx * rx
    val rySq = ry * ry
    val num = max(0.0, rxSq * rySq - rxSq * y1pSq - rySq * x1pSq)
    val den = rxSq * y1pSq + rySq * x1pSq
    val sign = if (largeArc == clockwise) -1.0 else 1.0
    val factor = if (den == 0.0) 0.0 else sign * sqrt(num / den)

    val cxp = factor * ((rx * y1p) / ry)
    val cyp = factor * (-(ry * x1p) / rx)

    // F.6.5.3: Compute (cx, cy) from (cx', cy')
    val cx = cosPhi * cxp - sinPhi * cyp + (x1 + x2) / 2.0
    val cy = sinPhi * cxp + cosPhi * cyp + (y1 + y2) / 2.0

    // F.6.5.5 & F.6.5.6: Compute theta1 and dtheta
    val ux = (x1p - cxp) / rx
    val uy = (y1p - cyp) / ry
    val vx = (-x1p - cxp) / rx
    val vy = (-y1p - cyp) / ry

    val theta1 = vectorAngle(1.0, 0.0, ux, uy)
    var dtheta = vectorAngle(ux, uy, vx, vy)
    if (!clockwise && dtheta > 0.0) {
        dtheta -= 2.0 * PI
    } else if (clockwise && dtheta < 0.0) {
        dtheta += 2.0 * PI
    }

    if (abs(dtheta) < 1e-12) {
        onLineTo(x2, y2)
        return
    }

    val segments = max(1, ceil(abs(dtheta) / (PI / 2.0)).toInt())
    val delta = dtheta / segments
    val alpha = (4.0 / 3.0) * tan(delta / 4.0)

    var t1 = theta1
    var cosT1 = cos(t1)
    var sinT1 = sin(t1)

    for (i in 0 until segments) {
        val t2 = t1 + delta
        val cosT2 = cos(t2)
        val sinT2 = sin(t2)

        val q1x = rx * (cosT1 - alpha * sinT1)
        val q1y = ry * (sinT1 + alpha * cosT1)
        val q2x = rx * (cosT2 + alpha * sinT2)
        val q2y = ry * (sinT2 - alpha * cosT2)

        val c1x = cosPhi * q1x - sinPhi * q1y + cx
        val c1y = sinPhi * q1x + cosPhi * q1y + cy
        val c2x = cosPhi * q2x - sinPhi * q2y + cx
        val c2y = sinPhi * q2x + cosPhi * q2y + cy

        val endX: Double
        val endY: Double
        if (i == segments - 1) {
            endX = x2
            endY = y2
        } else {
            val px = rx * cosT2
            val py = ry * sinT2
            endX = cosPhi * px - sinPhi * py + cx
            endY = sinPhi * px + cosPhi * py + cy
        }

        onCubicTo(c1x, c1y, c2x, c2y, endX, endY)

        t1 = t2
        cosT1 = cosT2
        sinT1 = sinT2
    }
}

private fun vectorAngle(ux: Double, uy: Double, vx: Double, vy: Double): Double {
    val len = hypot(ux, uy) * hypot(vx, vy)
    if (len == 0.0) return 0.0
    val ratio = ((ux * vx + uy * vy) / len).coerceIn(-1.0, 1.0)
    val angle = acos(ratio)
    return if (ux * vy - uy * vx < 0.0) -angle else angle
}
