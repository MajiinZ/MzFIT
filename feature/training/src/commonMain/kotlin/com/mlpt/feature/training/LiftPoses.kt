package com.mlpt.feature.training

import com.mlpt.shared.LiftMotion

data class LiftPoint(val x: Float, val y: Float)
data class LiftPose(
    val head: LiftPoint, val shoulder: LiftPoint, val hip: LiftPoint,
    val elbow: LiftPoint, val wrist: LiftPoint, val knee: LiftPoint, val ankle: LiftPoint,
    val rearElbow: LiftPoint, val rearWrist: LiftPoint, val rearKnee: LiftPoint, val rearAnkle: LiftPoint,
) {
    fun points() = listOf(head, shoulder, hip, elbow, wrist, knee, ankle, rearElbow, rearWrist, rearKnee, rearAnkle)
}
private fun p(x: Int, y: Int) = LiftPoint(x.toFloat(), y.toFloat())
private fun LiftPoint.back() = copy(x = x - 10f)
private fun frame(head: LiftPoint, shoulder: LiftPoint, hip: LiftPoint, elbow: LiftPoint, wrist: LiftPoint,
    knee: LiftPoint = p(155, 191), ankle: LiftPoint = p(155, 237),
    rearElbow: LiftPoint = elbow.back(), rearWrist: LiftPoint = wrist.back(),
    rearKnee: LiftPoint = knee.back(), rearAnkle: LiftPoint = ankle.back(),
) = LiftPose(head, shoulder, hip, elbow, wrist, knee, ankle, rearElbow, rearWrist, rearKnee, rearAnkle)

/** Original, simplified 2D movement illustrations in a 320 × 260 scene. */
fun liftKeyframes(motion: LiftMotion): Pair<LiftPose, LiftPose> {
    val standing = frame(p(155, 44), p(155, 73), p(155, 145), p(155, 111), p(155, 150))
    val hinge = frame(p(192, 72), p(178, 99), p(125, 150), p(178, 142), p(177, 188), p(159, 191))
    val supine = frame(p(80, 230), p(110, 229), p(162, 231), p(126, 238), p(151, 239), p(194, 195), p(216, 237))
    val prone = frame(p(245, 226), p(215, 229), p(145, 234), p(188, 218), p(222, 240), p(108, 239), p(72, 239))
    val seated = frame(p(147, 65), p(147, 94), p(147, 163), p(150, 128), p(182, 136), p(198, 166), p(206, 237))
    val sideSupported = frame(p(83, 170), p(111, 179), p(162, 205), p(111, 239), p(77, 239), p(195, 221), p(226, 238))
    return when (motion) {
        LiftMotion.Squat -> standing.copy(elbow = p(180, 96), wrist = p(155, 80), rearElbow = p(171, 96), rearWrist = p(145, 80)) to
            frame(p(154, 80), p(145, 107), p(120, 176), p(174, 130), p(146, 115), p(168, 195))
        LiftMotion.Deadlift -> frame(p(190, 104), p(176, 131), p(125, 170), p(175, 174), p(175, 217), p(159, 199)) to standing
        LiftMotion.RomanianDeadlift -> standing to
            frame(p(200, 76), p(185, 102), p(123, 143), p(184, 141), p(179, 181), p(151, 190))
        LiftMotion.BenchPress -> frame(p(88, 170), p(119, 170), p(215, 170), p(119, 130), p(119, 90), p(249, 201), p(249, 237)) to
            frame(p(88, 170), p(119, 170), p(215, 170), p(150, 189), p(150, 143), p(249, 201), p(249, 237))
        LiftMotion.OverheadPress -> standing.copy(elbow = p(119, 112), wrist = p(119, 76), rearElbow = p(191, 112), rearWrist = p(191, 76)) to
            standing.copy(elbow = p(122, 46), wrist = p(118, 18), rearElbow = p(188, 46), rearWrist = p(192, 18))
        LiftMotion.Row -> hinge to hinge.copy(elbow = p(143, 105), wrist = p(160, 131), rearElbow = p(133, 105), rearWrist = p(150, 131))
        LiftMotion.PullUp -> frame(p(155, 75), p(155, 104), p(155, 176), p(117, 68), p(110, 32), p(155, 212), p(155, 245),
            p(193, 68), p(200, 32), p(145, 212), p(145, 245)) to
            frame(p(155, 23), p(155, 52), p(155, 118), p(118, 65), p(110, 32), p(155, 158), p(155, 198),
                p(192, 65), p(200, 32), p(145, 158), p(145, 198))
        LiftMotion.SplitSquat -> standing.copy(knee = p(182, 187), ankle = p(200, 237), rearKnee = p(119, 186), rearAnkle = p(89, 237)) to
            frame(p(143, 76), p(143, 105), p(143, 177), p(143, 143), p(143, 182), p(201, 190), p(200, 237),
                p(133, 143), p(133, 182), p(122, 222), p(89, 237))
        LiftMotion.Curl, LiftMotion.HammerCurl -> standing to standing.copy(wrist = p(179, 82), rearWrist = p(169, 82))
        LiftMotion.Pressdown -> standing.copy(wrist = p(188, 108), rearWrist = p(178, 108)) to standing
        LiftMotion.LateralRaise -> standing to standing.copy(elbow = p(197, 78), wrist = p(231, 77), rearElbow = p(113, 78), rearWrist = p(79, 77))
        LiftMotion.CalfRaise -> standing to standing.copy(head = p(155, 36), shoulder = p(155, 65), hip = p(155, 137), elbow = p(155, 103), wrist = p(155, 142), knee = p(155, 183), ankle = p(155, 229), rearElbow = p(145, 103), rearWrist = p(145, 142), rearKnee = p(145, 183), rearAnkle = p(145, 229))
        LiftMotion.CurlUp -> supine to supine.copy(head = p(86, 194), shoulder = p(111, 210), elbow = p(126, 204), wrist = p(145, 209), rearElbow = p(116, 204), rearWrist = p(135, 209))
        LiftMotion.SidePlank -> sideSupported.copy(hip = p(162, 229)) to sideSupported
        LiftMotion.Bridge -> supine to supine.copy(hip = p(158, 192))
        LiftMotion.PushUp -> frame(p(241, 177), p(214, 186), p(147, 207), p(220, 212), p(225, 240),
            p(110, 219), p(72, 231), p(212, 212), p(217, 240), p(102, 219), p(64, 231)) to
            frame(p(254, 217), p(225, 220), p(153, 225), p(199, 208), p(225, 240),
                p(112, 228), p(72, 231), p(191, 208), p(217, 240), p(104, 228), p(64, 231))
        LiftMotion.TricepsExtension -> standing.copy(elbow = p(158, 38), wrist = p(138, 70), rearElbow = p(152, 38), rearWrist = p(138, 70)) to standing.copy(elbow = p(158, 38), wrist = p(156, 8), rearElbow = p(152, 38), rearWrist = p(156, 8))
        LiftMotion.SeatedCalf -> seated to seated.copy(ankle = p(206, 229), rearAnkle = p(196, 229))
        LiftMotion.DeadBug -> supine.copy(elbow = p(109, 196), wrist = p(109, 163), knee = p(164, 191), ankle = p(200, 191), rearElbow = p(101, 196), rearWrist = p(101, 163), rearKnee = p(154, 191), rearAnkle = p(190, 191)) to supine.copy(elbow = p(79, 205), wrist = p(52, 194), knee = p(164, 191), ankle = p(200, 191), rearElbow = p(101, 196), rearWrist = p(101, 163), rearKnee = p(193, 222), rearAnkle = p(228, 215))
        LiftMotion.Pallof -> standing.copy(elbow = p(158, 110), wrist = p(174, 91), rearElbow = p(151, 110), rearWrist = p(174, 91)) to standing.copy(elbow = p(188, 84), wrist = p(222, 88), rearElbow = p(184, 87), rearWrist = p(222, 88))
        LiftMotion.FacePull -> standing.copy(elbow = p(190, 73), wrist = p(224, 73), rearElbow = p(180, 76), rearWrist = p(219, 76)) to standing.copy(elbow = p(142, 78), wrist = p(174, 61), rearElbow = p(133, 81), rearWrist = p(164, 65))
        LiftMotion.BodyweightSquat, LiftMotion.GobletSquat -> {
            val (start, end) = liftKeyframes(LiftMotion.Squat)
            val reach = if (motion == LiftMotion.GobletSquat) 20 else 55
            fun arms(pose: LiftPose): LiftPose {
                val wrist = LiftPoint(pose.shoulder.x + reach, pose.shoulder.y + 8f)
                val elbow = LiftPoint(pose.shoulder.x + reach * .55f, pose.shoulder.y + 22f)
                return pose.copy(elbow = elbow, wrist = wrist, rearElbow = elbow.back(), rearWrist = wrist.back())
            }
            arms(start) to arms(end)
        }
        LiftMotion.WallPushUp -> frame(p(183, 53), p(174, 83), p(149, 151), p(208, 85), p(240, 88), p(132, 196), p(115, 237)) to
            frame(p(211, 70), p(198, 98), p(164, 155), p(212, 119), p(240, 88), p(140, 198), p(115, 237))
        LiftMotion.ReverseLunge -> standing to liftKeyframes(LiftMotion.SplitSquat).second
        LiftMotion.ProneW -> prone.copy(elbow = p(195, 238), wrist = p(225, 226), rearElbow = p(195, 220), rearWrist = p(221, 209)) to prone.copy(elbow = p(195, 221), wrist = p(225, 205), rearElbow = p(195, 207), rearWrist = p(221, 192))
        LiftMotion.FloorPress -> supine.copy(elbow = p(111, 193), wrist = p(110, 161), rearElbow = p(101, 193), rearWrist = p(100, 161)) to supine.copy(elbow = p(121, 239), wrist = p(122, 206), rearElbow = p(111, 233), rearWrist = p(112, 200))
        LiftMotion.DumbbellRow -> liftKeyframes(LiftMotion.Row)
        LiftMotion.DumbbellRdl -> liftKeyframes(LiftMotion.RomanianDeadlift)
        LiftMotion.DumbbellOverhead -> liftKeyframes(LiftMotion.OverheadPress)
        LiftMotion.SeatedRow -> seated.copy(elbow = p(176, 105), wrist = p(213, 110), rearElbow = p(166, 107), rearWrist = p(203, 112)) to seated.copy(elbow = p(126, 120), wrist = p(159, 119), rearElbow = p(116, 120), rearWrist = p(149, 119))
        LiftMotion.LatPulldown -> seated.copy(elbow = p(133, 58), wrist = p(123, 24), rearElbow = p(166, 58), rearWrist = p(181, 24)) to seated.copy(elbow = p(122, 111), wrist = p(121, 80), rearElbow = p(174, 111), rearWrist = p(182, 80))
    }
}

fun liftPoseAt(motion: LiftMotion, fraction: Float): LiftPose {
    val (start, end) = liftKeyframes(motion)
    val t = fraction.coerceIn(0f, 1f)
    fun mix(a: LiftPoint, b: LiftPoint) = LiftPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    return LiftPose(mix(start.head, end.head), mix(start.shoulder, end.shoulder), mix(start.hip, end.hip),
        mix(start.elbow, end.elbow), mix(start.wrist, end.wrist), mix(start.knee, end.knee), mix(start.ankle, end.ankle),
        mix(start.rearElbow, end.rearElbow), mix(start.rearWrist, end.rearWrist), mix(start.rearKnee, end.rearKnee), mix(start.rearAnkle, end.rearAnkle))
}

fun LiftMotion.positionLabels() = when (this) {
    LiftMotion.Squat, LiftMotion.SplitSquat -> "Standing" to "Lowered"
    LiftMotion.Deadlift -> "Floor setup" to "Standing"
    LiftMotion.RomanianDeadlift -> "Standing" to "Hip hinge"
    LiftMotion.BenchPress -> "Arms extended" to "Bar lowered"
    LiftMotion.OverheadPress -> "Shoulder height" to "Overhead"
    LiftMotion.Row -> "Arms extended" to "Bar at ribs"
    LiftMotion.PullUp -> "Controlled hang" to "Pulled up"
    LiftMotion.SidePlank -> "Setup" to "Hold"
    LiftMotion.Bridge, LiftMotion.CalfRaise, LiftMotion.SeatedCalf, LiftMotion.ProneW -> "Lowered" to "Raised"
    LiftMotion.WallPushUp, LiftMotion.PushUp, LiftMotion.FloorPress -> "Arms extended" to "Lowered"
    else -> "Start" to "End position"
}
