package com.frange.zigurat.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Tiny vector icons drawn on a Canvas (no icon-pack dependency). */
object AppIcons {
    @Composable
    fun Play(color: Color, size: Dp = 20.dp) = Canvas(Modifier.size(size)) {
        val p = Path().apply {
            moveTo(this@Canvas.size.width * 0.22f, this@Canvas.size.height * 0.12f)
            lineTo(this@Canvas.size.width * 0.88f, this@Canvas.size.height * 0.5f)
            lineTo(this@Canvas.size.width * 0.22f, this@Canvas.size.height * 0.88f)
            close()
        }
        drawPath(p, color)
    }

    @Composable
    fun Pause(color: Color, size: Dp = 20.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRect(color, Offset(w * 0.2f, h * 0.15f), Size(w * 0.2f, h * 0.7f))
        drawRect(color, Offset(w * 0.6f, h * 0.15f), Size(w * 0.2f, h * 0.7f))
    }

    @Composable
    fun Stop(color: Color, size: Dp = 20.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRect(color, Offset(w * 0.2f, h * 0.2f), Size(w * 0.6f, h * 0.6f))
    }

    @Composable
    fun Volume(color: Color, muted: Boolean, size: Dp = 20.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sp = Path().apply {
            moveTo(w * 0.1f, h * 0.38f); lineTo(w * 0.32f, h * 0.38f)
            lineTo(w * 0.55f, h * 0.15f); lineTo(w * 0.55f, h * 0.85f)
            lineTo(w * 0.32f, h * 0.62f); lineTo(w * 0.1f, h * 0.62f); close()
        }
        drawPath(sp, color)
        val st = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        if (muted) {
            drawLine(color, Offset(w * 0.68f, h * 0.38f), Offset(w * 0.92f, h * 0.62f), st.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.92f, h * 0.38f), Offset(w * 0.68f, h * 0.62f), st.width, StrokeCap.Round)
        } else {
            drawArc(color, -40f, 80f, false, Offset(w * 0.45f, h * 0.3f), Size(w * 0.35f, h * 0.4f), style = st)
            drawArc(color, -50f, 100f, false, Offset(w * 0.4f, h * 0.15f), Size(w * 0.5f, h * 0.7f), style = st)
        }
    }

    @Composable
    fun Fullscreen(color: Color, size: Dp = 20.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.09f
        val a = 0.12f
        val b = 0.38f
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(color, Offset(w * x, h * y), Offset(w * (x + dx), h * y), sw, StrokeCap.Round)
            drawLine(color, Offset(w * x, h * y), Offset(w * x, h * (y + dy)), sw, StrokeCap.Round)
        }
        corner(a, a, b, b); corner(1 - a, a, -b, b); corner(a, 1 - a, b, -b); corner(1 - a, 1 - a, -b, -b)
    }

    @Composable
    fun Star(color: Color, filled: Boolean, size: Dp = 20.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) 0.46f else 0.2f
            val ang = Math.toRadians((-90 + i * 36).toDouble())
            val x = w * 0.5f + (kotlin.math.cos(ang) * r * w).toFloat()
            val y = h * 0.53f + (kotlin.math.sin(ang) * r * h).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        if (filled) drawPath(path, color) else drawPath(path, color, style = Stroke(w * 0.08f))
    }

    @Composable
    fun Gear(color: Color, size: Dp = 18.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val c = Offset(w / 2, this.size.height / 2)
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val dx = kotlin.math.cos(a).toFloat(); val dy = kotlin.math.sin(a).toFloat()
            drawLine(color, Offset(c.x + dx * w * 0.34f, c.y + dy * w * 0.34f), Offset(c.x + dx * w * 0.46f, c.y + dy * w * 0.46f), w * 0.16f, StrokeCap.Round)
        }
        drawCircle(color, w * 0.31f, c, style = Stroke(w * 0.11f))
        drawCircle(color, w * 0.11f, c, style = Stroke(w * 0.09f))
    }

    @Composable
    fun Export(color: Color, size: Dp = 18.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.09f
        drawLine(color, Offset(w * 0.5f, h * 0.62f), Offset(w * 0.5f, h * 0.12f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.12f), Offset(w * 0.3f, h * 0.32f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.12f), Offset(w * 0.7f, h * 0.32f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.2f, h * 0.55f), Offset(w * 0.2f, h * 0.88f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.8f, h * 0.55f), Offset(w * 0.8f, h * 0.88f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.2f, h * 0.88f), Offset(w * 0.8f, h * 0.88f), sw, StrokeCap.Round)
    }

    /** Rounded box with a tick: "select several". */
    @Composable
    fun Select(color: Color, size: Dp = 18.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.09f
        drawRoundRect(color, Offset(w * 0.12f, h * 0.12f), androidx.compose.ui.geometry.Size(w * 0.76f, h * 0.76f),
            androidx.compose.ui.geometry.CornerRadius(w * 0.14f), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
        drawLine(color, Offset(w * 0.3f, h * 0.52f), Offset(w * 0.45f, h * 0.67f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.45f, h * 0.67f), Offset(w * 0.72f, h * 0.35f), sw, StrokeCap.Round)
    }

    @Composable
    fun Plus(color: Color, size: Dp = 18.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawLine(color, Offset(w * 0.5f, h * 0.15f), Offset(w * 0.5f, h * 0.85f), w * 0.11f, StrokeCap.Round)
        drawLine(color, Offset(w * 0.15f, h * 0.5f), Offset(w * 0.85f, h * 0.5f), w * 0.11f, StrokeCap.Round)
    }

    @Composable
    fun Close(color: Color, size: Dp = 16.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawLine(color, Offset(w * 0.2f, h * 0.2f), Offset(w * 0.8f, h * 0.8f), w * 0.11f, StrokeCap.Round)
        drawLine(color, Offset(w * 0.8f, h * 0.2f), Offset(w * 0.2f, h * 0.8f), w * 0.11f, StrokeCap.Round)
    }

    @Composable
    fun Back(color: Color, size: Dp = 20.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.1f
        drawLine(color, Offset(w * 0.8f, h * 0.5f), Offset(w * 0.2f, h * 0.5f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.45f, h * 0.22f), Offset(w * 0.2f, h * 0.5f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.45f, h * 0.78f), Offset(w * 0.2f, h * 0.5f), sw, StrokeCap.Round)
    }

    @Composable
    fun Edit(color: Color, size: Dp = 16.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawLine(color, Offset(w * 0.2f, h * 0.8f), Offset(w * 0.75f, h * 0.25f), w * 0.16f, StrokeCap.Round)
        drawLine(color, Offset(w * 0.15f, h * 0.88f), Offset(w * 0.45f, h * 0.88f), w * 0.07f, StrokeCap.Round)
    }

    @Composable
    fun Copy(color: Color, size: Dp = 16.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val st = Stroke(width = w * 0.09f)
        drawRoundRect(color, Offset(w * 0.12f, h * 0.12f), Size(w * 0.5f, h * 0.55f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), style = st)
        drawRoundRect(color, Offset(w * 0.38f, h * 0.33f), Size(w * 0.5f, h * 0.55f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), style = st)
    }

    @Composable
    fun Chevron(color: Color, expanded: Boolean, size: Dp = 14.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.14f
        if (expanded) {
            drawLine(color, Offset(w * 0.15f, h * 0.35f), Offset(w * 0.5f, h * 0.7f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.85f, h * 0.35f), Offset(w * 0.5f, h * 0.7f), sw, StrokeCap.Round)
        } else {
            drawLine(color, Offset(w * 0.35f, h * 0.15f), Offset(w * 0.7f, h * 0.5f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.35f, h * 0.85f), Offset(w * 0.7f, h * 0.5f), sw, StrokeCap.Round)
        }
    }

    @Composable
    fun Check(color: Color, size: Dp = 14.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.16f
        drawLine(color, Offset(w * 0.15f, h * 0.55f), Offset(w * 0.4f, h * 0.78f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.4f, h * 0.78f), Offset(w * 0.85f, h * 0.25f), sw, StrokeCap.Round)
    }

    @Composable
    fun Cast(color: Color, size: Dp = 18.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.09f
        // screen
        drawLine(color, Offset(w * 0.12f, h * 0.2f), Offset(w * 0.88f, h * 0.2f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.88f, h * 0.2f), Offset(w * 0.88f, h * 0.8f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.88f, h * 0.8f), Offset(w * 0.5f, h * 0.8f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.12f, h * 0.2f), Offset(w * 0.12f, h * 0.38f), sw, StrokeCap.Round)
        // signal waves in the bottom-left corner
        drawArc(color, 270f, 90f, false, Offset(w * -0.28f, h * 0.45f), androidx.compose.ui.geometry.Size(w * 0.56f, h * 0.7f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = StrokeCap.Round))
        drawArc(color, 270f, 90f, false, Offset(w * -0.5f, h * 0.2f), androidx.compose.ui.geometry.Size(w * 1.0f, h * 1.2f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = StrokeCap.Round))
        drawCircle(color, sw * 0.9f, Offset(w * 0.12f, h * 0.8f))
    }

    @Composable
    fun ChevronUp(color: Color, size: Dp = 14.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.14f
        drawLine(color, Offset(w * 0.15f, h * 0.65f), Offset(w * 0.5f, h * 0.3f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.85f, h * 0.65f), Offset(w * 0.5f, h * 0.3f), sw, StrokeCap.Round)
    }

    @Composable
    fun Refresh(color: Color, size: Dp = 16.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.12f
        drawArc(color, 40f, 280f, false, Offset(w * 0.15f, w * 0.15f), Size(w * 0.7f, w * 0.7f), style = Stroke(sw, cap = StrokeCap.Round))
        val p = Path().apply { moveTo(w * 0.78f, w * 0.05f); lineTo(w * 0.86f, w * 0.34f); lineTo(w * 0.58f, w * 0.27f); close() }
        drawPath(p, color)
    }

    @Composable
    fun MoreVert(color: Color, size: Dp = 16.dp) = Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        for (y in listOf(0.2f, 0.5f, 0.8f)) drawCircle(color, w * 0.09f, Offset(w * 0.5f, h * y))
    }
}
