package com.netpulse.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val GAUGE_MARKS = listOf(0, 5, 10, 20, 50, 100, 250, 500, 1000)

/** Đổi Mbps sang vị trí trên mặt đồng hồ (0..1); các mốc cách đều nhau. */
private fun gaugeFraction(v: Double): Float {
    val x = v.coerceIn(0.0, 1000.0)
    for (i in 1 until GAUGE_MARKS.size) {
        if (x <= GAUGE_MARKS[i]) {
            val a = GAUGE_MARKS[i - 1]
            val b = GAUGE_MARKS[i]
            return ((i - 1) + (x - a) / (b - a)).toFloat() / (GAUGE_MARKS.size - 1)
        }
    }
    return 1f
}

/** Đồng hồ kim chia số. [value] tính bằng Mbps, [label] là "Download" hoặc "Upload". */
@Composable
fun SpeedGauge(value: Double, label: String, modifier: Modifier = Modifier) {
    // Lò xo giữ được đà khi số đo đổi liên tục (tween bị khởi động lại mỗi lần đổi nên kim bò rất chậm).
    // Kim và số lớn ở giữa cùng lấy từ một giá trị nên luôn khớp nhau.
    val shown by animateFloatAsState(
        value.toFloat(),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "speed",
    )
    val frac = gaugeFraction(shown.toDouble())
    val track = MaterialTheme.colorScheme.surfaceVariant
    val active = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val needle = MaterialTheme.colorScheme.error
    val measurer = rememberTextMeasurer()
    val numStyle = TextStyle(fontSize = 11.sp, color = ink, fontWeight = FontWeight.Medium)

    Box(modifier.fillMaxWidth().aspectRatio(1.1f)) {
        Canvas(Modifier.fillMaxSize()) {
            val start = 150f
            val sweep = 240f
            val stroke = 12.dp.toPx()
            val cx = size.width / 2
            val cy = size.height * 0.48f
            val r = min(size.width, size.height) / 2 - 34.dp.toPx()
            val topLeft = Offset(cx - r, cy - r)
            val arcSize = Size(2 * r, 2 * r)

            drawArc(
                color = track, startAngle = start, sweepAngle = sweep, useCenter = false,
                topLeft = topLeft, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
            )
            if (frac > 0.002f) {
                drawArc(
                    color = active, startAngle = start, sweepAngle = sweep * frac, useCenter = false,
                    topLeft = topLeft, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }

            fun pt(f: Float, rad: Float): Offset {
                val a = Math.toRadians((start + sweep * f).toDouble())
                return Offset(cx + rad * cos(a).toFloat(), cy + rad * sin(a).toFloat())
            }

            val steps = GAUGE_MARKS.size - 1
            val minor = 4
            for (i in 0..steps * minor) {
                val f = i.toFloat() / (steps * minor)
                val major = i % minor == 0
                val inner = r - stroke / 2 - (if (major) 12.dp.toPx() else 7.dp.toPx())
                drawLine(
                    color = ink.copy(alpha = if (major) 0.9f else 0.4f),
                    start = pt(f, inner),
                    end = pt(f, r - stroke / 2 - 3.dp.toPx()),
                    strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx(),
                )
            }
            GAUGE_MARKS.forEachIndexed { i, m ->
                val t = measurer.measure(m.toString(), numStyle)
                val c = pt(i.toFloat() / steps, r + stroke / 2 + 14.dp.toPx())
                drawText(t, topLeft = Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f))
            }

            drawLine(
                color = needle, start = Offset(cx, cy), end = pt(frac, r - stroke / 2 - 16.dp.toPx()),
                strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round,
            )
            drawCircle(needle, 8.dp.toPx(), Offset(cx, cy))
            drawCircle(track, 3.dp.toPx(), Offset(cx, cy))
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(String.format("%.1f", shown), fontSize = 38.sp, fontWeight = FontWeight.Bold)
            Text("Mbps · $label", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
