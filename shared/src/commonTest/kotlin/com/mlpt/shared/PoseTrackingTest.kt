package com.mlpt.shared

import kotlin.test.*

class PoseTrackingTest {
    @Test fun outOfFrameNonFiniteAndLowConfidencePredictionsAreNotUsable() {
        assertTrue(posePointUsable(PosePoint(50f, 100f, 0.9f), 100f, 200f))
        listOf(PosePoint(-1f, 100f, 0.99f), PosePoint(101f, 100f, 0.99f), PosePoint(50f, 201f, 0.99f),
            PosePoint(Float.NaN, 100f, 1f), PosePoint(50f, 100f, Float.NaN), PosePoint(50f, 100f, 0.5f), PosePoint(50f, 100f, 1.1f)).forEach {
            assertFalse(posePointUsable(it, 100f, 200f))
        }
        assertFalse(posePointUsable(PosePoint(50f, 100f, 1f), 0f, 200f))
    }
    @Test fun rangeIndicatorIsClampedAndNeverTreatsMissingMeasurementsAsProgress() {
        PoseExercise.entries.forEach { exercise ->
            assertEquals(0f, poseRangeProgress(exercise, null))
            assertEquals(0f, poseRangeProgress(exercise, Float.NaN))
            assertEquals(0f, poseRangeProgress(exercise, 180f))
            assertEquals(1f, poseRangeProgress(exercise, 0f))
            assertTrue(poseRangeProgress(exercise, 130f) in 0f..1f)
        }
    }
    @Test fun coachingJointSelectionMatchesTheExercise() {
        assertTrue(PoseJoint.LeftKnee in poseJointsFor(PoseExercise.Squat))
        assertFalse(PoseJoint.LeftKnee in poseJointsFor(PoseExercise.Curl))
        assertFalse(PoseJoint.LeftAnkle in poseJointsFor(PoseExercise.Curl))
        assertTrue(PoseJoint.LeftElbow in poseJointsFor(PoseExercise.Curl))
        assertTrue(PoseJoint.LeftAnkle in poseJointsFor(PoseExercise.PushUp))
    }
    private fun fullLeg() = CoachingFrame(100, 1000f, 1000f, mapOf(
        PoseJoint.LeftShoulder to PosePoint(400f, 160f, 0.97f), PoseJoint.LeftHip to PosePoint(400f, 420f, 0.97f),
        PoseJoint.LeftKnee to PosePoint(410f, 640f, 0.97f), PoseJoint.LeftAnkle to PosePoint(420f, 850f, 0.97f),
        PoseJoint.LeftHeel to PosePoint(400f, 870f, 0.97f), PoseJoint.LeftFoot to PosePoint(470f, 870f, 0.97f)))
    @Test fun aClearFullLegAndFootCanBeShownEvenWhenNotRequiredForTheExercise() {
        val visible = confidentlyVisibleLegJoints(fullLeg())
        assertTrue(PoseJoint.LeftFoot in visible)
        assertTrue(PoseJoint.LeftKnee in visible)
        assertFalse(PoseJoint.RightFoot in visible)
    }
    @Test fun missingCroppedOrUncertainFeetDisableTheOptionalLegChain() {
        val frame = fullLeg()
        listOf(frame.points - PoseJoint.LeftFoot,
            frame.points + (PoseJoint.LeftFoot to PosePoint(1001f, 870f, 0.99f)),
            frame.points + (PoseJoint.LeftFoot to PosePoint(470f, 870f, 0.7f))).forEach { points ->
            assertTrue(confidentlyVisibleLegJoints(frame.copy(points = points)).isEmpty())
        }
    }
    @Test fun collapsedOrImplausibleLegPredictionsDoNotBecomeOptionalTracking() {
        val frame = fullLeg()
        val collapsed = frame.points + mapOf(PoseJoint.LeftKnee to PosePoint(410f, 480f, 0.99f),
            PoseJoint.LeftAnkle to PosePoint(420f, 490f, 0.99f), PoseJoint.LeftHeel to PosePoint(400f, 500f, 0.99f),
            PoseJoint.LeftFoot to PosePoint(470f, 500f, 0.99f))
        assertTrue(confidentlyVisibleLegJoints(frame.copy(points = collapsed)).isEmpty())
    }
}
