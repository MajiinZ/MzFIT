package com.mlpt.feature.training

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mlpt.shared.*
import kotlin.math.roundToInt

@Composable
fun PoseSessionView(exercise: PoseExercise, feedback: PoseAssessment, cameraStatus: String,
    onStop: () -> Unit, onSwitch: () -> Unit, onReset: () -> Unit, lastRep: PoseRep? = null, camera: @Composable (Modifier) -> Unit) {
    val latestCamera by rememberUpdatedState(camera)
    // Keep the camera composition alive when it moves between portrait and landscape containers.
    val retainedCamera = remember { movableContentOf<Modifier> { cameraModifier -> latestCamera(cameraModifier) } }
    BoxWithConstraints(Modifier.fillMaxSize().background(BrandNavy).padding(12.dp)) {
        val landscape = maxWidth > maxHeight
        val feedbackHeight = maxHeight * 0.40f
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("LIVE MOVEMENT", color = BrandLime, style = MaterialTheme.typography.labelSmall)
                    Text(exercise.label, color = Color.White, style = MaterialTheme.typography.titleLarge)
                }
                Button(onClick = onStop, colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandNavy)) { Text("Stop & save") }
            }
            if (landscape) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    retainedCamera(Modifier.weight(1.5f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(Color.Black))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            LivePoseSummary(exercise, feedback, cameraStatus, lastRep)
                        }
                        CameraActions(onSwitch, onReset)
                    }
                }
            } else {
                retainedCamera(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.Black))
                // Feedback changes as joints come into view. Keep the camera viewport stable.
                Column(Modifier.height(feedbackHeight).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LivePoseSummary(exercise, feedback, cameraStatus, lastRep)
                }
                CameraActions(onSwitch, onReset)
            }
        }
    }
}

@Composable private fun LivePoseSummary(exercise: PoseExercise, feedback: PoseAssessment, cameraStatus: String, lastRep: PoseRep?) {
    val uncertain = feedback.quality == PoseQuality.NotVisible || feedback.quality == PoseQuality.CameraAngle
    val accent = if (uncertain || feedback.quality == PoseQuality.Adjust) Color(0xFFFFCC80) else BrandLime
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f)) {
            Text("${feedback.fullReps}", color = Color.White, style = MaterialTheme.typography.headlineLarge)
            Text("Full-range reps", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
        }
        Column(Modifier.weight(1f)) {
            Text("${feedback.partialAttempts}", color = Color.White, style = MaterialTheme.typography.headlineLarge)
            Text("Partial attempts", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
        }
    }
    Surface(color = Color.White.copy(alpha = 0.08f), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val phase = when {
                feedback.quality == PoseQuality.NotVisible && feedback.phase != PosePhase.FindStart -> "Tracking briefly paused"
                feedback.quality == PoseQuality.NotVisible -> "Find a clearer view"
                feedback.quality == PoseQuality.CameraAngle -> "Adjust camera position"
                feedback.quality == PoseQuality.Adjust -> "Adjustment observed"
                feedback.phase == PosePhase.FindStart -> "Hold the start position"
                feedback.phase == PosePhase.Ready -> "Ready for your next rep"
                feedback.phase == PosePhase.TargetReached -> "Return smoothly to start"
                else -> "Move with control"
            }
            Text(phase, color = accent, style = MaterialTheme.typography.titleMedium)
            Text(feedback.cues.firstOrNull()?.message ?: "A rep counts after returning to a stable start position.", color = Color.White, style = MaterialTheme.typography.bodyMedium)
            val angle = feedback.angle
            if (!uncertain && angle != null) {
                Text("Tracked joint angle ${angle.roundToInt()}° · ${feedback.side.orEmpty()} side", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(progress = { poseRangeProgress(exercise, feedback.angle) }, modifier = Modifier.fillMaxWidth(), color = accent, trackColor = Color.White.copy(alpha = 0.12f))
                Text("Tracked bend range · Not a form score", color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    lastRep?.let { rep ->
        val result = if (!rep.completedRange) "Partial range" else if (rep.matchedChecks) "Matched tracked checks" else "Adjustment flagged"
        Text("Last attempt: $result", color = if (rep.matchedChecks) BrandLime else Color(0xFFFFCC80), style = MaterialTheme.typography.labelLarge)
        rep.cues.firstOrNull()?.let { code ->
            Text(PoseCue.entries.firstOrNull { it.name == code }?.message ?: code, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
        }
    }
    Text(cameraStatus, color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
    Text("${feedback.matchedReps} reps matched tracked checks · Experimental guidance, not a safety assessment.", color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun CameraActions(onSwitch: () -> Unit, onReset: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onSwitch, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Switch camera") }
        TextButton(onClick = onReset, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("Reset tracking") }
    }
}
