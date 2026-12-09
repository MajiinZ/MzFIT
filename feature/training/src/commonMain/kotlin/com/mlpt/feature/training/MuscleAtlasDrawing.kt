package com.mlpt.feature.training

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import com.mlpt.shared.*

/** Original vector atlas. All selectable contours derive from the shared hit-region geometry. */
internal fun DrawScope.drawMuscleAtlas(back: Boolean, selected: MuscleGroup) {
    val contour = Color(0xFF8FA69B)
    val bodyLight = Color(0xFFE3EAE6)
    val bodyShadow = Color(0xFFB8C8BF)
    fun curve(x1: Float, y1: Float, cx: Float, cy: Float, x2: Float, y2: Float, color: Color, width: Float = 1f) {
        drawPath(Path().apply { moveTo(x1, y1); quadraticBezierTo(cx, cy, x2, y2) }, color, style = Stroke(width, cap = StrokeCap.Round))
    }
    fun body(path: Path) {
        drawPath(path, Brush.horizontalGradient(listOf(bodyShadow, bodyLight, Color(0xFFCFDCD4)), 65f, 235f))
        drawPath(path, contour.copy(alpha = 0.6f), style = Stroke(0.9f))
    }
    drawOval(Brush.radialGradient(listOf(Color(0xFFE1EEE4), Color.White.copy(alpha = 0f)), Offset(150f, 210f), 190f), Offset(10f, 24f), Size(280f, 380f))
    drawOval(Color(0xFF557563).copy(alpha = 0.12f), Offset(101f, 436f), Size(98f, 8f))
    // A connected neck, trapezius and torso silhouette forms the anatomical foundation.
    body(Path().apply {
        moveTo(140f, 58f); lineTo(140f, 70f)
        cubicTo(135f, 75f, 121f, 77f, 112f, 80f)
        cubicTo(112f, 98f, 120f, 123f, 120f, 145f)
        cubicTo(120f, 165f, 129f, 177f, 125f, 191f)
        cubicTo(118f, 205f, 115f, 217f, 119f, 230f)
        quadraticBezierTo(133f, 241f, 150f, 236f)
        quadraticBezierTo(167f, 241f, 181f, 230f)
        cubicTo(185f, 217f, 182f, 205f, 175f, 191f)
        cubicTo(171f, 177f, 180f, 165f, 180f, 145f)
        cubicTo(180f, 123f, 188f, 98f, 188f, 80f)
        cubicTo(179f, 77f, 165f, 75f, 160f, 70f)
        lineTo(160f, 58f); close()
    })
    val arm = Path().apply {
        moveTo(110f, 79f)
        cubicTo(97f, 80f, 91f, 92f, 90f, 112f)
        cubicTo(89f, 128f, 89f, 143f, 84f, 155f)
        cubicTo(78f, 171f, 74f, 186f, 70f, 201f)
        cubicTo(66f, 207f, 63f, 215f, 67f, 220f)
        quadraticBezierTo(70f, 225f, 74f, 219f)
        quadraticBezierTo(79f, 220f, 81f, 211f)
        cubicTo(87f, 193f, 96f, 176f, 103f, 159f)
        cubicTo(111f, 146f, 115f, 132f, 118f, 115f)
        quadraticBezierTo(127f, 89f, 110f, 79f); close()
    }
    body(arm); scale(-1f, 1f, Offset(150f, 230f)) { body(arm) }
    val leg = Path().apply {
        moveTo(119f, 214f)
        cubicTo(108f, 231f, 108f, 258f, 111f, 280f)
        cubicTo(112f, 294f, 118f, 307f, 117f, 323f)
        cubicTo(113f, 336f, 111f, 352f, 116f, 373f)
        cubicTo(119f, 389f, 122f, 407f, 117f, 420f)
        quadraticBezierTo(106f, 432f, 109f, 435f)
        quadraticBezierTo(122f, 441f, 140f, 430f)
        quadraticBezierTo(136f, 418f, 139f, 402f)
        cubicTo(142f, 385f, 148f, 367f, 146f, 350f)
        cubicTo(144f, 336f, 141f, 326f, 144f, 311f)
        cubicTo(148f, 288f, 148f, 248f, 149f, 227f)
        quadraticBezierTo(137f, 215f, 119f, 214f); close()
    }
    body(leg); scale(-1f, 1f, Offset(150f, 230f)) { body(leg) }
    // Head stays neutral so it cannot be mistaken for an interactive muscle group.
    val head = Path().apply {
        moveTo(132f, 40f)
        cubicTo(132f, 14f, 168f, 14f, 168f, 40f)
        lineTo(166f, 51f); quadraticBezierTo(163f, 63f, 150f, 66f)
        quadraticBezierTo(137f, 63f, 134f, 51f); close()
    }
    body(head)
    drawOval(bodyShadow, Offset(130f, 40f), Size(5f, 12f))
    drawOval(bodyShadow, Offset(165f, 40f), Size(5f, 12f))
    if (back) curve(145f, 55f, 150f, 59f, 155f, 55f, contour.copy(alpha = 0.4f))
    else {
        curve(139f, 44f, 142f, 42f, 145f, 44f, contour.copy(alpha = 0.65f))
        curve(155f, 44f, 158f, 42f, 161f, 44f, contour.copy(alpha = 0.65f))
        curve(145f, 56f, 150f, 59f, 155f, 56f, contour.copy(alpha = 0.55f))
    }
    muscleRegions(back).forEach { region ->
        val points = region.points
        val path = Path().apply {
            val last = points.last(); val first = points.first()
            moveTo((last.x + first.x) / 2, (last.y + first.y) / 2)
            points.forEachIndexed { index, point ->
                val next = points[(index + 1) % points.size]
                quadraticBezierTo(point.x, point.y, (point.x + next.x) / 2, (point.y + next.y) / 2)
            }
            close()
        }
        val active = region.muscle == selected
        val left = points.minOf { it.x }; val right = points.maxOf { it.x }
        val top = points.minOf { it.y }; val bottom = points.maxOf { it.y }
        if (active) drawPath(path, Color(0xFFC9F477).copy(alpha = 0.22f), style = Stroke(9f))
        drawPath(path, Brush.linearGradient(
            if (active) listOf(Color(0xFFE1FA9B), Color(0xFF91C855), Color(0xFF43793D))
            else listOf(Color(0xFFB3C6BA), Color(0xFF819E90), Color(0xFF516F62)),
            Offset(left, top), Offset(right, bottom)))
        drawPath(path, if (active) Color(0xFFE9FFAC) else Color(0xFFE8F2EA).copy(alpha = 0.75f), style = Stroke(if (active) 1.7f else 1.2f))
        // Fine fiber directions remain inside each selectable anatomical contour.
        clipPath(path) {
            val fiber = if (active) Color(0xFF25482A).copy(alpha = 0.38f) else Color(0xFF426B55).copy(alpha = 0.24f)
            val mirrored = (left + right) / 2 > 150f
            val outer = if (mirrored) right else left
            val inner = if (mirrored) left else right
            when (region.muscle) {
                MuscleGroup.Chest -> repeat(5) { line -> curve(inner, top + 8 + line * 6f, outer + (inner - outer) * 0.35f, top + 11 + line * 6f, outer, top + line * 5f, fiber) }
                MuscleGroup.Abs -> {
                    drawLine(fiber, Offset(150f, top), Offset(150f, bottom), 1.2f)
                    repeat(4) { row ->
                        val y = 141f + row * 12f
                        curve(137f, y, 150f, y + 4, 163f, y, fiber, 1.2f)
                    }
                }
                MuscleGroup.UpperBack -> {
                    drawLine(fiber, Offset(150f, top), Offset(150f, bottom), 1.1f)
                    repeat(4) { line ->
                        curve(150f, top + 8 + line * 9f, 135f, top + 13 + line * 6f, 121f, top + 17 + line * 5f, fiber)
                        curve(150f, top + 8 + line * 9f, 165f, top + 13 + line * 6f, 179f, top + 17 + line * 5f, fiber)
                    }
                }
                MuscleGroup.Lats, MuscleGroup.Obliques -> repeat(5) { line -> curve(outer, top + line * 10f, (left + right) / 2, top + 14 + line * 10f, inner, top + 22 + line * 10f, fiber) }
                MuscleGroup.Glutes -> repeat(3) { line -> curve(inner, top + 9 + line * 8f, outer, top + line * 8f, outer + (inner - outer) * 0.2f, bottom + 2f, fiber) }
                else -> repeat(3) { line ->
                    val x = left + (right - left) * (line + 1) / 4f
                    curve(x, top + 3, x + (if (mirrored) 3f else -3f), (top + bottom) / 2, (left + right) / 2 + (line - 1) * 3f, bottom - 3, fiber)
                }
            }
        }
    }
    // Tendons and joint landmarks add context without inventing extra selectable groups.
    repeat(2) { side ->
        scale(if (side == 0) 1f else -1f, 1f, Offset(150f, 230f)) {
            curve(88f, 160f, 90f, 182f, 76f, 204f, contour.copy(alpha = 0.65f), 1.2f)
            curve(116f, 318f, 130f, 326f, 143f, 316f, Color.White.copy(alpha = 0.8f), 1.5f)
            curve(129f, 398f, 127f, 414f, 128f, 426f, contour.copy(alpha = 0.55f), 1.2f)
        }
    }
}
