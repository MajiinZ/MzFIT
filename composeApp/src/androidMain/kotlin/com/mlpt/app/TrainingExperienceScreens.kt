package com.mlpt.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mlpt.data.*
import com.mlpt.shared.*
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun RoutinePlanner(onReview: (SavedRoutine) -> Unit, onClose: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var equipment by rememberSaveable { mutableStateOf(TrainingEquipment.Bodyweight.name) }
    var experience by rememberSaveable { mutableStateOf(TrainingExperience.Starting.name) }
    var goal by rememberSaveable { mutableStateOf(TrainingGoal.Consistency.name) }
    var minutes by rememberSaveable { mutableIntStateOf(30) }
    val id = rememberSaveable { UUID.randomUUID().toString() }
    val preferences = RoutinePreferences(TrainingEquipment.valueOf(equipment), TrainingExperience.valueOf(experience), TrainingGoal.valueOf(goal), minutes)
    val routine = remember(preferences, id) { suggestedRoutine(preferences, id) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = AppBackground) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("YOUR STARTING POINT", modifier = Modifier.weight(1f), color = PerformanceBlue, style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = onClose) { Text("Close") }
                }
                LinearProgressIndicator(progress = { (step + 1) / 3f }, modifier = Modifier.fillMaxWidth())
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(listOf("Where will you train?", "Make it your own.", "A session that fits.")[step], style = MaterialTheme.typography.headlineLarge)
                    Text("Step ${step + 1} of 3 · No account required", color = SecondaryText)
                    when (step) {
                        0 -> {
                            Text("Choose what you actually have available. You can swap exercises before logging sets.", color = SecondaryText)
                            TrainingEquipment.entries.forEach { option ->
                                FilterChip(selected = equipment == option.name, onClick = { equipment = option.name }, label = { Text(option.label) })
                            }
                        }
                        1 -> {
                            Text("Your experience", style = MaterialTheme.typography.titleLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TrainingExperience.entries.forEach { option -> FilterChip(selected = experience == option.name, onClick = { experience = option.name }, label = { Text(option.label) }) }
                            }
                            Text("Your focus", style = MaterialTheme.typography.titleLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TrainingGoal.entries.forEach { option -> FilterChip(selected = goal == option.name, onClick = { goal = option.name }, label = { Text(option.label) }) }
                            }
                            Text("Starting out uses two working sets per movement. Strength-focused rep ranges apply only to practiced lifters with external loads. Your choices never prescribe a weight.", color = SecondaryText)
                        }
                        2 -> {
                            Text("Time available", style = MaterialTheme.typography.titleLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(15, 30, 45, 60).forEach { value -> FilterChip(selected = minutes == value, onClick = { minutes = value }, label = { Text("$value min") }) }
                            }
                            StudioCard {
                                Text(routine.plan.title, style = MaterialTheme.typography.titleLarge)
                                Text("${routine.plan.exercises.size} movements · ${routine.plan.exercises.sumOf { it.sets }} working sets", color = PerformanceBlue)
                                routine.plan.exercises.forEachIndexed { index, exercise -> Text("${index + 1}. ${exercise.name} · ${exercise.sets} × ${exercise.reps}") }
                            }
                            Text(routine.plan.description, color = SecondaryText)
                            Text("A starter template based on your choices, not a personalized medical program. Review movements, adjust targets and choose training days in the next screen. Nothing is saved until you tap Save routine.", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (step > 0) OutlinedButton(onClick = { step-- }) { Text("Back") }
                    Button(onClick = { if (step < 2) step++ else onReview(routine) }, modifier = Modifier.weight(1f)) { Text(if (step < 2) "Continue" else "Review & customize") }
                }
            }
        }
    }
}

@Composable internal fun WorkoutReviewCard(sets: List<PerformanceSet>, workoutId: Int, pounds: Boolean) {
    val review = remember(sets, workoutId) { sessionReview(sets, workoutId) } ?: return
    StudioCard {
        Text("YOUR SESSION, IN PERSPECTIVE", style = MaterialTheme.typography.labelLarge, color = PerformanceBlue)
        Text("${review.completedSets} sets. Progress recorded.", style = MaterialTheme.typography.headlineMedium)
        Text("Workout #${review.workoutId} · ${review.exerciseCount} movements · ${review.repetitions} recorded reps", color = SecondaryText)
        if (review.timedSeconds > 0) Text("${review.timedSeconds} seconds of timed work", color = SecondaryText)
        if (review.externalVolumeKg > 0) {
            Text(loadText(review.externalVolumeKg, pounds), style = MaterialTheme.typography.headlineLarge, color = PerformanceBlue)
            Text("External load × reps", style = MaterialTheme.typography.labelLarge)
            review.previousVolumeKg?.takeIf { it > 0 }?.let { previous ->
                val difference = (review.externalVolumeKg - previous) / previous * 100
                Text("${if (difference > 0) "+" else ""}${amountText(difference)}% recorded volume vs your previous session with the same movements", color = SecondaryText)
            }
            Text("Volume reflects recorded loads and reps, not workout quality. More sets or heavier loads are not always better. Bodyweight and timed work are excluded.", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
        }
        if (review.loadRecords.isNotEmpty()) Text("New recorded load best: ${review.loadRecords.joinToString()}", color = PerformanceBlue)
        Text("Next time: review your last session, choose manageable targets, and prioritize controlled movement.", color = SecondaryText)
    }
}

@Composable internal fun ExerciseSwapPicker(exercise: LiveExercise, excluded: Set<String>, onSelect: (Exercise) -> Unit, onClose: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<Exercise?>(null) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = AppBackground) {
            Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Find another movement", style = MaterialTheme.typography.headlineLarge)
                TextButton(onClick = onClose) { Text("Keep current exercise") }
                Text("Replacing ${exercise.prescription.name}. Choose equipment and a movement you can use comfortably. Library choices are not guaranteed equivalent substitutions.", color = SecondaryText)
                OutlinedTextField(query, { query = it }, label = { Text("Search name, muscle or equipment") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                val guides = exerciseLibrary.filter { exerciseKey(it.name) !in excluded && (it.name.contains(query, true) || it.equipment.contains(query, true) || it.primary.any { muscle -> muscle.label.contains(query, true) }) }
                if (guides.isEmpty()) Text("No matches. Try a different muscle or equipment name.", color = SecondaryText)
                guides.forEach { guide ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(guide.name, style = MaterialTheme.typography.titleMedium)
                            Text(guide.equipment, color = SecondaryText)
                            Text(guide.primary.joinToString { it.label }, style = MaterialTheme.typography.bodySmall, color = PerformanceBlue)
                            TextButton(onClick = {
                                val timed = guide.id == "side-plank"
                                selected = Exercise(UUID.randomUUID().toString(), guide.name, exercise.prescription.sets,
                                    if (timed) "30 seconds" else if (exercise.metric == SetMetric.Seconds) "8–12" else exercise.prescription.reps)
                            }) { Text("Choose movement") }
                        }
                    }
                }
            }
        }
    }
    selected?.let { replacement -> AlertDialog(onDismissRequest = { selected = null }, title = { Text("Replace this exercise?") },
        text = { Text("${exercise.prescription.name} will become ${replacement.name}. Unlogged values for this exercise will be cleared. Your saved routine and all completed history stay unchanged.") },
        confirmButton = { TextButton(onClick = { onSelect(replacement) }) { Text("Replace exercise") } },
        dismissButton = { TextButton(onClick = { selected = null }) { Text("Keep looking") } }) }
}
