package com.mlpt.shared

/** SDK predictions are not proof of visibility; validate bounds and confidence before using them. */
fun posePointUsable(point: PosePoint, width: Float, height: Float, minimumConfidence: Float = 0.75f): Boolean =
    width.isFinite() && height.isFinite() && width > 0 && height > 0 && point.x.isFinite() && point.y.isFinite() &&
        point.confidence.isFinite() && point.confidence in minimumConfidence..1f && point.x in 0f..width && point.y in 0f..height

fun poseRangeProgress(exercise: PoseExercise, angle: Float?): Float {
    if (angle == null || !angle.isFinite()) return 0f
    val start = if (exercise == PoseExercise.Squat) 160f else 155f
    val target = when (exercise) { PoseExercise.Squat -> 100f; PoseExercise.PushUp -> 95f; PoseExercise.Curl -> 60f }
    return ((start - angle) / (start - target)).coerceIn(0f, 1f)
}

/** Only these joints support the selected exercise's checks; do not imply other joints are being assessed. */
fun poseJointsFor(exercise: PoseExercise): Set<PoseJoint> = when (exercise) {
    PoseExercise.Squat -> setOf(PoseJoint.LeftShoulder, PoseJoint.RightShoulder, PoseJoint.LeftHip, PoseJoint.RightHip,
        PoseJoint.LeftKnee, PoseJoint.RightKnee, PoseJoint.LeftAnkle, PoseJoint.RightAnkle)
    PoseExercise.PushUp -> setOf(PoseJoint.LeftShoulder, PoseJoint.RightShoulder, PoseJoint.LeftElbow, PoseJoint.RightElbow,
        PoseJoint.LeftWrist, PoseJoint.RightWrist, PoseJoint.LeftHip, PoseJoint.RightHip, PoseJoint.LeftAnkle, PoseJoint.RightAnkle)
    PoseExercise.Curl -> setOf(PoseJoint.LeftShoulder, PoseJoint.RightShoulder, PoseJoint.LeftElbow, PoseJoint.RightElbow,
        PoseJoint.LeftWrist, PoseJoint.RightWrist, PoseJoint.LeftHip, PoseJoint.RightHip)
}

/** Optional leg rendering requires the entire leg/foot chain, including heel and toe support.
 * These are conservative geometric/confidence checks, not proof that an object is unoccluded.
 */
fun confidentlyVisibleLegJoints(frame: CoachingFrame): Set<PoseJoint> = buildSet {
    listOf(true, false).forEach { left ->
        val shoulderId = if (left) PoseJoint.LeftShoulder else PoseJoint.RightShoulder
        val hipId = if (left) PoseJoint.LeftHip else PoseJoint.RightHip
        val kneeId = if (left) PoseJoint.LeftKnee else PoseJoint.RightKnee
        val ankleId = if (left) PoseJoint.LeftAnkle else PoseJoint.RightAnkle
        val heelId = if (left) PoseJoint.LeftHeel else PoseJoint.RightHeel
        val footId = if (left) PoseJoint.LeftFoot else PoseJoint.RightFoot
        val ids = listOf(shoulderId, hipId, kneeId, ankleId, heelId, footId)
        if (ids.any { id -> frame.points[id]?.let { point ->
                !posePointUsable(point, frame.width, frame.height, 0.85f) ||
                    point.x !in frame.width * 0.02f..frame.width * 0.98f || point.y !in frame.height * 0.02f..frame.height * 0.98f
            } != false }) return@forEach
        fun point(id: PoseJoint) = frame.points.getValue(id)
        fun distance(a: PosePoint, b: PosePoint) = kotlin.math.hypot(a.x - b.x, a.y - b.y)
        val shoulder = point(shoulderId); val hip = point(hipId); val knee = point(kneeId)
        val ankle = point(ankleId); val heel = point(heelId); val foot = point(footId)
        val torso = distance(shoulder, hip)
        if (torso < frame.height * 0.05f) return@forEach
        val thigh = distance(hip, knee); val shin = distance(knee, ankle)
        if (thigh !in torso * 0.35f..torso * 2.3f || shin !in torso * 0.35f..torso * 2.3f) return@forEach
        if (thigh / shin !in 0.4f..2.5f) return@forEach
        if (distance(heel, foot) !in shin * 0.12f..shin * 0.8f || distance(ankle, heel) > shin * 0.85f || distance(ankle, foot) > shin * 0.85f) return@forEach
        val projection = ((ankle.x - hip.x) * (hip.x - shoulder.x) + (ankle.y - hip.y) * (hip.y - shoulder.y)) / torso
        if (projection <= torso * 0.4f) return@forEach
        addAll(listOf(hipId, kneeId, ankleId, heelId, footId))
    }
}
