package com.mlpt.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mlpt.feature.training.LiftAnimation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mlpt.data.*
import com.mlpt.shared.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.util.UUID

private data class RoutineRow(val id: String, val name: String, val sets: String = "3", val target: String = "8–12", val timed: Boolean = false)
private val numericRepTarget = Regex("\\d+(?:\\s*[-–—]\\s*\\d+)?")
private fun encodeRoutineRows(rows: List<RoutineRow>) = JSONArray().apply { rows.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("sets", it.sets).put("target", it.target).put("timed", it.timed)) } }.toString()
private fun decodeRoutineRows(raw: String): List<RoutineRow> = JSONArray(raw).let { j -> (0 until j.length()).map { j.getJSONObject(it).let { v -> RoutineRow(v.getString("id"), v.getString("name"), v.getString("sets"), v.getString("target"), v.getBoolean("timed")) } } }

@Composable internal fun RoutineEditor(initial: SavedRoutine, studio: TrainingStudio, onClose: () -> Unit) {
    val state by studio.state.collectAsState()
    val p = initial.plan
    var title by rememberSaveable(p.id) { mutableStateOf(p.title) }
    var minutes by rememberSaveable(p.id) { mutableStateOf(p.minutes.toString()) }
    var part by rememberSaveable(p.id) { mutableStateOf(p.bodyPart) }
    var description by rememberSaveable(p.id) { mutableStateOf(p.description) }
    var daysRaw by rememberSaveable(p.id) { mutableStateOf(initial.days.sorted().joinToString(",")) }
    var rowsRaw by rememberSaveable(p.id) { mutableStateOf(encodeRoutineRows(p.exercises.map { e ->
        val timed = e.reps.contains("second", true) || e.reps.contains("minute", true)
        val target = if (timed) ((Regex("\\d+").find(e.reps)?.value?.toIntOrNull() ?: 30) * if (e.reps.contains("minute", true)) 60 else 1).toString() else e.reps
        RoutineRow(e.id, e.name, e.sets.toString(), target, timed)
    })) }
    var search by rememberSaveable(p.id) { mutableStateOf("") }
    var libraryPart by rememberSaveable(p.id) { mutableStateOf("All") }
    var showLibrary by rememberSaveable(p.id) { mutableStateOf(false) }
    var previewId by rememberSaveable(p.id) { mutableStateOf<String?>(null) }
    var lastAdded by rememberSaveable(p.id) { mutableStateOf<String?>(null) }
    var customName by rememberSaveable(p.id) { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var discard by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf<SavedRoutine?>(null) }
    val rows = remember(rowsRaw) { decodeRoutineRows(rowsRaw) }
    val days = daysRaw.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    val originalSignature = remember(p.id) { "$title|$minutes|$part|$description|$daysRaw|$rowsRaw" }
    val dirty = originalSignature != "$title|$minutes|$part|$description|$daysRaw|$rowsRaw"
    fun close() { if (state.busy) return; if (dirty) discard = true else onClose() }
    fun update(index: Int, row: RoutineRow) { rowsRaw = encodeRoutineRows(rows.toMutableList().apply { set(index, row) }) }
    fun add(name: String) {
        if (rows.size >= 30) { error = "A routine supports up to 30 exercises."; return }
        if (rows.any { exerciseKey(it.name) == exerciseKey(name) }) { error = "That exercise is already in this routine."; return }
        rowsRaw = encodeRoutineRows(rows + RoutineRow(UUID.randomUUID().toString(), name)); error = null; lastAdded = name
    }
    LaunchedEffect(state.busy, state.routines, state.error, submitted) {
        submitted?.let { saved -> if (!state.busy && state.error == null && state.routines.any { it == saved }) onClose() }
    }
    val editorScroll = rememberScrollState()
    val libraryScroll = rememberScrollState()
    val setCount = rows.sumOf { it.sets.toIntOrNull()?.coerceIn(0, 20) ?: 0 }
    fun leaveLibrary() { showLibrary = false; previewId = null }
    Dialog(onDismissRequest = { if (showLibrary) leaveLibrary() else close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), color = AppBackground) {
          Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (showLibrary) "Exercise library" else "Build your routine", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { if (showLibrary) leaveLibrary() else close() }, enabled = !state.busy) {
                    Text(if (showLibrary) "Done" else "Close")
                }
            }
            Surface(Modifier.fillMaxWidth().padding(horizontal = 20.dp), shape = RoundedCornerShape(20.dp), color = BrandNavy, contentColor = CardSurface) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title.ifBlank { "Your new routine" }, style = MaterialTheme.typography.titleMedium)
                    Text("${rows.size} movements · $setCount sets · ${minutes.toIntOrNull() ?: 0} min planned", color = BrandLime, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (!showLibrary) {
            Column(Modifier.weight(1f).verticalScroll(editorScroll).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Button(onClick = { showLibrary = true }, enabled = !state.busy && rows.size < 30, modifier = Modifier.fillMaxWidth()) {
                    Text(if (rows.isEmpty()) "Choose your first exercise" else "+ Add exercises")
                }
                OutlinedTextField(title, { title = it.take(80) }, label = { Text("Routine name") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.busy)
                OutlinedTextField(minutes, { minutes = it.take(3) }, label = { Text("Planned minutes (1–240)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), enabled = !state.busy)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Full body", "Chest", "Back", "Legs", "Shoulders", "Arms", "Core").forEach { body -> FilterChip(selected = part == body, onClick = { part = body }, label = { Text(body) }, enabled = !state.busy) }
                }
                OutlinedTextField(description, { description = it.take(2000) }, label = { Text("Routine notes / equipment") }, modifier = Modifier.fillMaxWidth(), enabled = !state.busy)
                Text("Training days (optional)", style = MaterialTheme.typography.titleMedium)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { day -> FilterChip(selected = day in days, onClick = { daysRaw = (if (day in days) days - day else days + day).sorted().joinToString(",") }, label = { Text(DayOfWeek.of(day).name.take(3)) }, enabled = !state.busy) }
                }
                Text("Scheduled routines appear on Today. This does not create a notification.", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                Text("${rows.size} exercises", style = MaterialTheme.typography.headlineMedium)
                rows.forEachIndexed { index, row -> StudioCard {
                    key(row.id) {
                    Text("${index + 1}. ${row.name}", style = MaterialTheme.typography.titleLarge)
                    val target = row.target.trim()
                    val targetLabel = when {
                        target.isEmpty() -> "—"
                        row.timed -> "$target sec"
                        numericRepTarget.matches(target) -> "$target reps"
                        else -> target
                    }
                    Text("${row.sets} sets · $targetLabel", color = PerformanceBlue, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(row.sets, { update(index, row.copy(sets = it.take(2))) }, label = { Text("Sets (1–20)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), enabled = !state.busy)
                        OutlinedTextField(row.target, { update(index, row.copy(target = it.take(90))) }, label = { Text(if (row.timed) "Seconds / set" else "Rep target") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = if (row.timed) KeyboardType.Number else KeyboardType.Text), modifier = Modifier.weight(1f), enabled = !state.busy)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !row.timed, onClick = { update(index, row.copy(timed = false, target = "8–12")) }, label = { Text("Reps") }, enabled = !state.busy)
                        FilterChip(selected = row.timed, onClick = { update(index, row.copy(timed = true, target = "30")) }, label = { Text("Timed hold") }, enabled = !state.busy)
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(enabled = !state.busy && index > 0, onClick = { rowsRaw = encodeRoutineRows(rows.toMutableList().apply { val old = this[index - 1]; this[index - 1] = row; this[index] = old }) }) { Text("Move up") }
                        TextButton(enabled = !state.busy && index < rows.lastIndex, onClick = { rowsRaw = encodeRoutineRows(rows.toMutableList().apply { val old = this[index + 1]; this[index + 1] = row; this[index] = old }) }) { Text("Move down") }
                        TextButton(enabled = !state.busy, onClick = { rowsRaw = encodeRoutineRows(rows.filterIndexed { i, _ -> i != index }) }) { Text("Remove exercise") }
                    }
                    }
                } }
            }
            } else {
            Column(Modifier.weight(1f).verticalScroll(libraryScroll).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                lastAdded?.takeIf { added -> rows.any { it.name == added } }?.let { added ->
                    Surface(color = SoftBlue, shape = RoundedCornerShape(12.dp)) {
                        Text("Added $added", Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            color = PerformanceBlue, style = MaterialTheme.typography.labelLarge)
                    }
                }
                OutlinedTextField(search, { search = it }, label = { Text("Search name or equipment") }, modifier = Modifier.fillMaxWidth(), enabled = !state.busy)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf("All") + MuscleGroup.entries.map { it.bodyPart }.distinct()).forEach { body -> FilterChip(selected = libraryPart == body, onClick = { libraryPart = body }, label = { Text(body) }) }
                }
                val guides = exerciseLibrary.filter { (libraryPart == "All" || it.primary.any { m -> m.bodyPart == libraryPart }) && (it.name.contains(search, true) || it.equipment.contains(search, true) || it.primary.any { muscle -> muscle.label.contains(search, true) }) }
                if (guides.isEmpty()) Text("No exercises match. Search again or add your own below.")
                guides.forEach { guide -> OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(guide.name, style = MaterialTheme.typography.titleMedium)
                        Text(guide.equipment, color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                        Text(guide.primary.joinToString { it.label }, color = PerformanceBlue, style = MaterialTheme.typography.bodySmall)
                        val added = rows.any { exerciseKey(it.name) == exerciseKey(guide.name) }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { add(guide.name) }, enabled = !state.busy && rows.size < 30 && !added) {
                                Text(if (added) "Added ✓" else "+ Add")
                            }
                            if (guide.motion != null) TextButton(onClick = { previewId = if (previewId == guide.id) null else guide.id }) {
                                Text(if (previewId == guide.id) "Hide demo" else "Preview demo")
                            }
                        }
                        guide.motion?.takeIf { previewId == guide.id }?.let { LiftAnimation(it) }
                    }
                } }
                OutlinedTextField(customName, { customName = it.take(120) }, label = { Text("Or name your own exercise") }, modifier = Modifier.fillMaxWidth(), enabled = !state.busy)
                OutlinedButton(enabled = !state.busy && customName.isNotBlank() && rows.size < 30, onClick = { add(customName.trim()); customName = "" }) { Text("+ Add custom exercise") }
            }
            }
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (error ?: state.error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (showLibrary) Button(onClick = ::leaveLibrary, modifier = Modifier.fillMaxWidth()) {
                    Text("Review routine · ${rows.size} exercises")
                } else Button(enabled = !state.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val duration = minutes.toIntOrNull()
                    if (title.isBlank() || duration == null || duration !in 1..240 || rows.isEmpty() || rows.sumOf { it.sets.toIntOrNull() ?: 0 } > 500 || rows.any { (it.sets.toIntOrNull() ?: 0) !in 1..20 || it.target.isBlank() || it.timed && (it.target.toIntOrNull() ?: 0) !in 1..86400 }) {
                        error = "Add a name, 1–240 minutes, and at least one exercise. Check the sets and rep/second targets."
                    } else {
                        val routine = SavedRoutine(WorkoutPlan(p.id, title.trim(), "Custom", duration, description.trim(), rows.map { Exercise(it.id, it.name, it.sets.toInt(), if (it.timed) "${it.target} seconds" else it.target.trim()) }, part), days)
                        error = null; submitted = routine; studio.saveRoutine(routine)
                    }
                }) { Text(if (state.busy) "Saving routine…" else "Save routine") }
            }
          }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Discard routine edits?") }, text = { Text("Your unsaved changes will be lost.") },
        confirmButton = { TextButton(onClick = onClose) { Text("Discard edits") } }, dismissButton = { TextButton(onClick = { discard = false }) { Text("Keep editing") } })
}
