package com.mlpt.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mlpt.data.SavedRoutine
import com.mlpt.data.encodePortableRoutine
import com.mlpt.data.exerciseKey
import com.mlpt.data.validateRoutine
import com.mlpt.shared.Exercise
import com.mlpt.shared.WorkoutPlan
import org.json.JSONObject
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

internal class TrainerTemplateStore(private val directory: Path) {
    fun load(): List<WorkoutPlan> {
        if (!Files.exists(directory)) return emptyList()
        return Files.list(directory).use { entries ->
            entries.filter { it.fileName.toString().endsWith(".json") }.map { path ->
                require(Files.size(path) <= 256 * 1024)
                val file = JSONObject(Files.readString(path))
                require(file.getString("format") == "mzfit-routine-1")
                val routine = file.getJSONObject("routine")
                require(routine.getInt("version") == 1)
                val plan = routine.getJSONObject("plan")
                val id = plan.getString("id")
                require(path.fileName.toString() == "${UUID.fromString(id)}.json")
                val exercises = plan.getJSONArray("exercises")
                WorkoutPlan(id, plan.getString("title"), plan.getString("category"), plan.getInt("minutes"),
                    plan.getString("description"), List(exercises.length()) { index ->
                        val exercise = exercises.getJSONObject(index)
                        Exercise(exercise.getString("id"), exercise.getString("name"), exercise.getInt("sets"), exercise.getString("reps"))
                    }, plan.getString("bodyPart")).also { validateRoutine(SavedRoutine(it)) }
            }.toList().sortedBy { it.title.lowercase() }
        }
    }

    fun save(plan: WorkoutPlan) {
        val id = UUID.fromString(plan.id).toString()
        val content = encodePortableRoutine(SavedRoutine(plan))
        Files.createDirectories(directory)
        val temporary = Files.createTempFile(directory, "template-", ".tmp")
        try {
            Files.writeString(temporary, content)
            Files.move(temporary, directory.resolve("$id.json"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}

private data class TemplateExercise(val id: String, val name: String, val sets: String, val target: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainerTemplates(
    templates: List<WorkoutPlan>,
    starters: List<WorkoutPlan>,
    ready: Boolean,
    busy: Boolean,
    error: String?,
    editing: WorkoutPlan?,
    onEdit: (WorkoutPlan?) -> Unit,
    onSave: (WorkoutPlan) -> Unit,
) {
    var showStarters by remember { mutableStateOf(false) }

    fun duplicate(plan: WorkoutPlan) = onEdit(plan.copy(
        id = UUID.randomUUID().toString(),
        title = "Copy of ${plan.title}".take(80),
    ))

    Text("Workout templates", style = MaterialTheme.typography.headlineMedium)
    Text("Saved templates are available when you assign workouts from the roster.")
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (!ready && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = ready && !busy, onClick = {
            onEdit(WorkoutPlan(UUID.randomUUID().toString(), "", "Strength", 45, "", emptyList()))
        }) { Text("New template") }
        TextButton(enabled = ready && !busy, onClick = { showStarters = !showStarters }) {
            Text(if (showStarters) "Hide starters" else "Copy a starter workout")
        }
    }
    if (showStarters) starters.forEach { plan ->
        TextButton(enabled = !busy, onClick = { duplicate(plan) }) { Text("Copy ${plan.title}") }
    }
    templates.forEach { plan ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(plan.title, style = MaterialTheme.typography.titleLarge)
                Text("${plan.exercises.size} exercises · ${plan.minutes} min", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = !busy, onClick = { onEdit(plan) }) { Text("Edit") }
                    TextButton(enabled = !busy, onClick = { duplicate(plan) }) { Text("Duplicate") }
                }
            }
        }
    }
    editing?.let { plan ->
        key(plan.id) { TrainerTemplateEditor(plan, busy, error, onClose = { onEdit(null) }, onSave = onSave) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrainerTemplateEditor(initial: WorkoutPlan, busy: Boolean, saveError: String?, onClose: () -> Unit, onSave: (WorkoutPlan) -> Unit) {
    var title by remember { mutableStateOf(initial.title) }
    var minutes by remember { mutableStateOf(initial.minutes.toString()) }
    var notes by remember { mutableStateOf(initial.description) }
    var rows by remember { mutableStateOf(initial.exercises.map { TemplateExercise(it.id, it.name, it.sets.toString(), it.reps) }) }
    var inputError by remember { mutableStateOf<String?>(null) }

    fun update(index: Int, row: TemplateExercise) {
        rows = rows.toMutableList().apply { set(index, row) }
        inputError = null
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Workout template") },
        text = {
            Column(Modifier.heightIn(max = 530.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(80) }, label = { Text("Name") }, enabled = !busy,
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(minutes, { minutes = it.take(3) }, label = { Text("Minutes") }, enabled = !busy, singleLine = true)
                OutlinedTextField(notes, { notes = it.take(2000) }, label = { Text("Workout instructions") }, enabled = !busy,
                    maxLines = 3, modifier = Modifier.fillMaxWidth())
                rows.forEachIndexed { index, row -> key(row.id) {
                    HorizontalDivider()
                    OutlinedTextField(row.name, { update(index, row.copy(name = it.take(120))) },
                        label = { Text("Exercise ${index + 1}") }, enabled = !busy, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(row.sets, { update(index, row.copy(sets = it.take(2))) }, label = { Text("Sets") },
                            enabled = !busy, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(row.target, { update(index, row.copy(target = it.take(90))) }, label = { Text("Reps or time") },
                            enabled = !busy, singleLine = true, modifier = Modifier.weight(2f))
                    }
                    TextButton(enabled = !busy, onClick = { rows = rows.filterNot { it.id == row.id } }) { Text("Remove exercise") }
                } }
                TextButton(enabled = !busy && rows.size < 30, onClick = {
                    rows = rows + TemplateExercise(UUID.randomUUID().toString(), "", "3", "8–12")
                }) { Text("Add exercise") }
                (inputError ?: saveError)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                val duration = minutes.toIntOrNull()
                if (title.isBlank() || duration == null || duration !in 1..240 ||
                    rows.isEmpty() || rows.any { it.name.isBlank() || it.target.isBlank() || (it.sets.toIntOrNull() ?: 0) !in 1..20 } ||
                    rows.map { exerciseKey(it.name) }.distinct().size != rows.size || rows.sumOf { it.sets.toInt() } > 500) {
                    inputError = "Enter a name, 1–240 minutes and distinct exercises with targets and 1–20 sets each (500 sets total maximum)."
                } else {
                    inputError = null
                    onSave(initial.copy(title = title.trim(), minutes = duration, description = notes.trim(),
                        exercises = rows.map { Exercise(it.id, it.name.trim(), it.sets.toInt(), it.target.trim()) }))
                }
            }) { Text(if (busy) "Saving…" else "Save template") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancel") } },
    )
}
