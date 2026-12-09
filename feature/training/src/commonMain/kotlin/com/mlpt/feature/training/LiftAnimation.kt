package com.mlpt.feature.training

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mlpt.shared.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.atan2

@Composable
fun LiftAnimation(motion: LiftMotion) {
    var playing by remember(motion) { mutableStateOf(false) }
    var slow by remember(motion) { mutableStateOf(false) }
    var position by remember(motion) { mutableStateOf(0f) }
    var direction by remember(motion) { mutableStateOf(1f) }
    val (start, end) = motion.positionLabels()
    var holdSeconds by remember(motion) { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, slow, motion) {
        if (playing) {
            var previous = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val delta = ((now - previous) / 1_000_000_000f).coerceAtMost(0.05f)
                previous = now
                val playbackDelta = delta * if (slow) 0.5f else 1f
                if (holdSeconds > 0f) {
                    holdSeconds = (holdSeconds - playbackDelta).coerceAtLeast(0f)
                    continue
                }
                val next = position + playbackDelta * 0.55f * direction
                position = next.coerceIn(0f, 1f)
                if (next >= 1f || next <= 0f) {
                    direction = -direction
                    holdSeconds = 0.22f
                }
            }
        }
    }
    val eased = ((1.0 - cos(position * PI)) / 2).toFloat()
    val pose = liftPoseAt(motion, eased)
    val floorExercise = motion in setOf(LiftMotion.PushUp, LiftMotion.FloorPress, LiftMotion.ProneW,
        LiftMotion.CurlUp, LiftMotion.Bridge, LiftMotion.DeadBug, LiftMotion.SidePlank)
    val sceneTop = if (floorExercise) 140f else 0f
    val sceneHeight = 260f - sceneTop
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Divider)) {
        Canvas(Modifier.fillMaxWidth().height(if (floorExercise) 160.dp else 260.dp).background(Brush.verticalGradient(listOf(CardSurface, SoftBlue)))
            .semantics { contentDescription = "Simplified ${motion.name} animation, ${if (playing) "playing" else "paused"}. $start to $end. Use the position slider to inspect movement." }) {
            val ratio = minOf(size.width / 320f, size.height / sceneHeight)
            translate((size.width - 320f * ratio) / 2, (size.height - sceneHeight * ratio) / 2 - sceneTop * ratio) {
                scale(ratio, ratio, Offset.Zero) { drawLiftScene(motion, pose) }
            }
        }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = { playing = !playing }) { Text(if (playing) "Pause" else "Play") }
            FilterChip(selected = slow, onClick = { slow = !slow }, label = { Text("0.5× speed") })
            TextButton(onClick = { playing = false; position = 0f; direction = 1f; holdSeconds = 0f }) { Text("Reset") }
        }
        Text("Position", style = MaterialTheme.typography.labelMedium)
        Slider(value = position, onValueChange = { playing = false; position = it; holdSeconds = 0f })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(start, style = MaterialTheme.typography.labelSmall)
            Text(end, style = MaterialTheme.typography.labelSmall)
        }
        Text("Simplified movement illustration · Not a personalized form assessment", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
    }
}

internal fun DrawScope.drawLiftScene(motion: LiftMotion, pose: LiftPose) {
    fun LiftPoint.offset() = Offset(x, y)
    fun limb(a: LiftPoint, b: LiftPoint, color: Color, width: Float = 13f) = drawLine(color, a.offset(), b.offset(), width, StrokeCap.Round)
    drawLine(Divider, Offset(36f, 250f), Offset(284f, 250f), 2f)
    if (motion == LiftMotion.BenchPress) {
        drawLine(HeroAccent, Offset(76f, 191f), Offset(233f, 191f), 13f, StrokeCap.Round)
        drawLine(HeroAccent, Offset(97f, 194f), Offset(97f, 247f), 7f)
        drawLine(HeroAccent, Offset(218f, 194f), Offset(218f, 247f), 7f)
    }
    if (motion == LiftMotion.PullUp) {
        drawLine(HeroAccent, Offset(76f, 32f), Offset(238f, 32f), 7f, StrokeCap.Round)
        drawLine(HeroAccent, Offset(76f, 32f), Offset(76f, 248f), 5f)
        drawLine(HeroAccent, Offset(238f, 32f), Offset(238f, 248f), 5f)
    }
    when (motion) {
        LiftMotion.WallPushUp -> drawLine(Divider, Offset(241f, 38f), Offset(241f, 250f), 4f)
        LiftMotion.SeatedCalf, LiftMotion.SeatedRow, LiftMotion.LatPulldown -> {
            drawLine(HeroAccent, Offset(119f, 178f), Offset(179f, 178f), 8f, StrokeCap.Round)
            drawLine(HeroAccent, Offset(139f, 178f), Offset(139f, 248f), 5f)
        }
        else -> Unit
    }
    val skin = Color(0xFFE4BDA3)
    val skinLight = Color(0xFFF5D8C2)
    val rear = Color(0xFF896B62)
    val shorts = Color(0xFF263A56)
    fun mix(a: LiftPoint, b: LiftPoint, t: Float) = LiftPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    // Continuous curved silhouettes and cross-body lighting avoid visible joint seams.
    fun segment(a: LiftPoint, b: LiftPoint, start: Float, end: Float, color: Color) {
        val delta = b.offset() - a.offset()
        val length = delta.getDistance().coerceAtLeast(1f)
        val axis = delta / length
        val normal = Offset(-axis.y, axis.x)
        fun point(t: Float, width: Float) = a.offset() + delta * t + normal * width
        val outline = Path().apply {
            val p = point(0f, start); moveTo(p.x, p.y)
            val c1 = point(0.32f, start * 1.12f); val c2 = point(0.7f, end * 1.3f); val q = point(1f, end)
            cubicTo(c1.x, c1.y, c2.x, c2.y, q.x, q.y)
            val tip = b.offset() + axis * end
            val r = point(1f, -end)
            cubicTo(tip.x, tip.y, tip.x, tip.y, r.x, r.y)
            val c3 = point(0.7f, -end * 1.3f); val c4 = point(0.32f, -start * 1.12f); val t = point(0f, -start)
            cubicTo(c3.x, c3.y, c4.x, c4.y, t.x, t.y)
            val base = a.offset() - axis * start
            cubicTo(base.x, base.y, base.x, base.y, p.x, p.y); close()
        }
        drawPath(outline, Brush.linearGradient(
            listOf(color.copy(red = color.red * 0.76f, green = color.green * 0.76f, blue = color.blue * 0.76f), color, color),
            a.offset() + normal * start, a.offset() - normal * start))
    }
    fun leg(knee: LiftPoint, ankle: LiftPoint, back: Boolean) {
        segment(pose.hip, knee, 13f, 8f, skin)
        segment(pose.hip, mix(pose.hip, knee, 0.55f), 15f, 12f, if (back) Ink else shorts)
        segment(knee, ankle, 8f, 5f, skinLight)
        val toe = when (motion) {
            LiftMotion.PushUp -> LiftPoint(ankle.x + 2f, ankle.y + 12f)
            LiftMotion.CalfRaise, LiftMotion.SeatedCalf -> LiftPoint(ankle.x + 13f, 239f)
            else -> LiftPoint(ankle.x + 13f, ankle.y + 1f)
        }
        limb(LiftPoint(ankle.x, ankle.y - 6f), ankle, if (back) Color(0xFF91A1B5) else Color(0xFFDAE5EF), 9f)
        limb(ankle, toe, if (back) shorts else Ink, 11f)
        if (motion == LiftMotion.PushUp) return
        limb(LiftPoint(ankle.x + 1f, ankle.y - 2f), LiftPoint(toe.x - 3f, toe.y - 2f), if (back) Color(0xFF60738C) else Color(0xFF718AA9), 3f)
        limb(LiftPoint(ankle.x - 3f, ankle.y + 5f), LiftPoint(toe.x + 2f, toe.y + 4f), CardSurface, 3f)
    }
    fun arm(elbow: LiftPoint, wrist: LiftPoint, back: Boolean) {
        segment(pose.shoulder, elbow, 10f, 7f, skin)
        segment(elbow, wrist, 7.5f, 4.5f, skinLight)
        val hand = when (motion) {
            LiftMotion.PushUp -> LiftPoint(wrist.x + 9f, 244f)
            LiftMotion.WallPushUp -> LiftPoint(wrist.x - 2f, wrist.y - 8f)
            else -> LiftPoint(wrist.x + 2f, wrist.y + 3f)
        }
        segment(wrist, hand, 4.5f, 4f, skinLight)
        if (!back) {
            val highlight = mix(elbow, wrist, 0.4f)
            limb(mix(elbow, wrist, 0.15f), highlight, Color.White.copy(alpha = 0.18f), 2f)
            if (motion != LiftMotion.PushUp && motion != LiftMotion.WallPushUp) {
                limb(mix(elbow, wrist, 0.87f), mix(elbow, wrist, 0.96f), shorts, 10f)
            }
        }
    }
    drawOval(Ink.copy(alpha = 0.09f), Offset(95f, 242f), Size(135f, 10f))
    // Overlap the head and shoulder anchors so the neck stays connected even
    // in horizontal bench/hinge poses. Clothing and the face cover both ends.
    segment(pose.head, mix(pose.shoulder, pose.hip, 0.12f), 6.5f, 9f, skin)
    leg(pose.rearKnee, pose.rearAnkle, true)
    arm(pose.rearElbow, pose.rearWrist, true)
    val torso = pose.hip.offset() - pose.shoulder.offset()
    val torsoLength = torso.getDistance().coerceAtLeast(1f)
    val side = Offset(-torso.y / torsoLength, torso.x / torsoLength)
    fun body(t: Float, width: Float) = pose.shoulder.offset() + torso * t + side * width
    val jersey = Path().apply {
        val a = body(0f, 18f); moveTo(a.x, a.y)
        val b = body(0.3f, 22f); val c = body(0.65f, 11f); val d = body(1f, 14f)
        cubicTo(b.x, b.y, c.x, c.y, d.x, d.y)
        val e = body(1f, -14f); lineTo(e.x, e.y)
        val f = body(0.65f, -11f); val g = body(0.3f, -22f); val h = body(0f, -18f)
        cubicTo(f.x, f.y, g.x, g.y, h.x, h.y); close()
    }
    drawPath(jersey, Brush.linearGradient(listOf(Color(0xFF123E52), Color(0xFF238A98), Color(0xFF57B7B3)), body(0f, 20f), body(0f, -20f)))
    val seamStart = body(0.22f, -12f); val seamEnd = body(0.87f, -9f)
    drawLine(Color.White.copy(alpha = 0.22f), seamStart, seamEnd, 1.2f, StrokeCap.Round)
    val logo = body(0.27f, -5f)
    drawLine(Color(0xFFCBF2CD), logo, logo + torso / torsoLength * 8f, 3f, StrokeCap.Round)
    limb(mix(pose.shoulder, pose.hip, 0.94f), pose.hip, shorts, 27f)
    leg(pose.knee, pose.ankle, false)
    // The bench supports the back of the head while the face points upward.
    val headTilt = when (motion) {
        LiftMotion.BenchPress, LiftMotion.CurlUp, LiftMotion.Bridge, LiftMotion.DeadBug, LiftMotion.FloorPress -> -90f
        LiftMotion.PushUp, LiftMotion.ProneW -> 70f
        LiftMotion.SidePlank -> -45f
        LiftMotion.Deadlift, LiftMotion.RomanianDeadlift, LiftMotion.Row, LiftMotion.Squat ->
            (atan2(-torso.x, torso.y) * (180f / PI.toFloat()) * .65f).coerceIn(-32f, 32f)
        else -> 0f
    }
    rotate(headTilt, pivot = pose.head.offset()) {
        drawOval(skinLight, Offset(pose.head.x - 12f, pose.head.y - 15f), Size(26f, 32f))
        drawArc(Ink, 160f, 210f, true, Offset(pose.head.x - 13f, pose.head.y - 16f), Size(27f, 23f))
        drawCircle(skin, 4f, Offset(pose.head.x - 5f, pose.head.y + 2f))
        drawCircle(Ink, 1.3f, Offset(pose.head.x + 8f, pose.head.y - 1f))
        drawLine(Ink.copy(alpha = 0.6f), Offset(pose.head.x + 5f, pose.head.y - 5f), Offset(pose.head.x + 10f, pose.head.y - 4f), 1.3f, StrokeCap.Round)
        drawLine(Color(0xFF9A624E), Offset(pose.head.x + 7f, pose.head.y + 9f), Offset(pose.head.x + 11f, pose.head.y + 8f), 1.2f, StrokeCap.Round)
    }
    arm(pose.elbow, pose.wrist, false)
    if (motion in setOf(LiftMotion.Squat, LiftMotion.Deadlift, LiftMotion.RomanianDeadlift, LiftMotion.Row, LiftMotion.BenchPress, LiftMotion.OverheadPress)) {
        val center = if (motion == LiftMotion.OverheadPress) LiftPoint(155f, pose.wrist.y) else pose.wrist
        val plateHeight = if (motion == LiftMotion.Deadlift) 52f else 28f
        drawLine(Color(0xFF8C9BA9), Offset(center.x - 51f, center.y), Offset(center.x + 51f, center.y), 5f, StrokeCap.Round)
        drawLine(Color(0xFFD9E3EA), Offset(center.x - 50f, center.y - 1f), Offset(center.x + 50f, center.y - 1f), 1f)
        listOf(-37f, 32f).forEach { dx ->
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF1F3044), Color(0xFF4C6279), Color(0xFF172536))), Offset(center.x + dx - 5f, center.y - plateHeight / 2), Size(11f, plateHeight), androidx.compose.ui.geometry.CornerRadius(3f))
            drawLine(Color(0xFF7F94A8), Offset(center.x + dx - 2f, center.y - plateHeight / 2 + 4f), Offset(center.x + dx - 2f, center.y + plateHeight / 2 - 4f), 1f)
        }
    }
    when (motion) {
        LiftMotion.Curl, LiftMotion.HammerCurl, LiftMotion.LateralRaise, LiftMotion.TricepsExtension,
        LiftMotion.GobletSquat, LiftMotion.FloorPress, LiftMotion.DumbbellRow, LiftMotion.DumbbellRdl, LiftMotion.DumbbellOverhead -> {
            val single = motion == LiftMotion.GobletSquat || motion == LiftMotion.TricepsExtension
            val grips = if (single) listOf(pose.wrist) else listOf(pose.rearWrist, pose.wrist)
            for (grip in grips) {
                val ends = listOf(grip.x - 8f, grip.x + 8f)
                drawLine(SecondaryText, Offset(ends.first(), grip.y), Offset(ends.last(), grip.y), 4f)
                ends.forEach { x -> drawLine(Ink, Offset(x, grip.y - 5f), Offset(x, grip.y + 5f), 5f, StrokeCap.Round) }
            }
        }
        LiftMotion.Pressdown, LiftMotion.Pallof, LiftMotion.FacePull, LiftMotion.SeatedRow, LiftMotion.LatPulldown -> {
            val anchor = when (motion) {
                LiftMotion.LatPulldown -> Offset(155f, 8f)
                LiftMotion.Pressdown -> Offset(234f, 18f)
                LiftMotion.SeatedRow -> Offset(274f, 121f)
                LiftMotion.FacePull -> Offset(274f, 69f)
                else -> Offset(84f, 91f)
            }
            drawCircle(SecondaryText, 4f, anchor)
            val attachment = if (motion == LiftMotion.LatPulldown) mix(pose.wrist, pose.rearWrist, .5f) else pose.wrist
            drawLine(SecondaryText, anchor, attachment.offset(), 1.5f)
            limb(pose.wrist, pose.rearWrist, Ink, 3f)
        }
        else -> Unit
    }
}
