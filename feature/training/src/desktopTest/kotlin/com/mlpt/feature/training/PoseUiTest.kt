package com.mlpt.feature.training

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.mlpt.shared.*
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals

class PoseUiTest {
    @Test fun renderPortraitAndLandscapeFeedbackStatesForVisualReview() {
        val directory = File("build/reports/visuals").apply { mkdirs() }
        listOf(false, true).forEach { landscape ->
            listOf(PoseQuality.CameraAngle, PoseQuality.WithinChecks).forEach { quality ->
                val scene = ImageComposeScene(if (landscape) 900 else 420, if (landscape) 420 else 900) {
                    TrainingTheme {
                        PoseSessionView(PoseExercise.Squat, PoseAssessment(quality = quality, phase = PosePhase.TargetReached,
                            cues = if (quality == PoseQuality.CameraAngle) listOf(PoseCue.SideView) else emptyList(),
                            angle = if (quality == PoseQuality.WithinChecks) 95f else null, side = "Left", fullReps = 4, partialAttempts = 1, matchedReps = 3),
                            "8 / 12 body joints confidently located", {}, {}, {}) { modifier ->
                            Box(modifier.background(Color(0xFF26362F)), contentAlignment = Alignment.Center) { Text("Camera preview placeholder", color = Color.White) }
                        }
                    }
                }
                val file = File(directory, "pose-${if (landscape) "landscape" else "portrait"}-${quality.name}.png")
                try { scene.render().use { bitmap -> bitmap.encodeToData()!!.use { file.writeBytes(it.bytes) } } } finally { scene.close() }
                assertTrue(file.length() > 0)
            }
        }
    }
    @Test fun rotatingTheLayoutRetainsTheCameraComposition() {
        val landscape = mutableStateOf(false)
        var starts = 0; var stops = 0
        val scene = ImageComposeScene(900, 900) {
            TrainingTheme {
                Box(Modifier.size(if (landscape.value) 900.dp else 420.dp, if (landscape.value) 420.dp else 900.dp)) {
                    PoseSessionView(PoseExercise.Squat, PoseAssessment(), "Starting camera", {}, {}, {}) { modifier ->
                        DisposableEffect(Unit) { starts++; onDispose { stops++ } }
                        Box(modifier.background(Color.Black))
                    }
                }
            }
        }
        try {
            scene.render().close()
            assertEquals(1, starts)
            landscape.value = true
            scene.render(100_000_000).close(); scene.render(200_000_000).close()
            landscape.value = false
            scene.render(300_000_000).close(); scene.render(400_000_000).close()
            assertEquals(1, starts, "Rotating must not create another camera composition")
            assertEquals(0, stops, "Rotating must not dispose the active camera composition")
        } finally { scene.close() }
    }

    @Test fun changingFeedbackKeepsThePortraitCameraViewportStable() {
        val feedback = mutableStateOf(PoseAssessment(quality = PoseQuality.NotVisible))
        val cameraSizes = mutableListOf<IntSize>()
        val scene = ImageComposeScene(420, 900) {
            TrainingTheme {
                PoseSessionView(PoseExercise.Squat, feedback.value, "Camera ready", {}, {}, {}) { modifier ->
                    Box(modifier.onSizeChanged { cameraSizes += it })
                }
            }
        }
        try {
            scene.render().close()
            assertTrue(cameraSizes.single().height > 0)
            feedback.value = PoseAssessment(quality = PoseQuality.WithinChecks, phase = PosePhase.Moving,
                angle = 115f, side = "Left", cues = emptyList())
            scene.render(100_000_000).close()
            scene.render(200_000_000).close()
            assertEquals(1, cameraSizes.size)
        } finally { scene.close() }
    }
}
