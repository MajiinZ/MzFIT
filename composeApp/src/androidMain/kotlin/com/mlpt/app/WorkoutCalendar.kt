package com.mlpt.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mlpt.data.PerformanceSet
import com.mlpt.shared.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun WorkoutCalendar(calendar: TrainingCalendar, training: TrainingState, performances: List<PerformanceSet>, pounds: Boolean, now: Instant) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val zone = ZoneId.systemDefault()
    val today = now.atZone(zone).toLocalDate()
    StudioCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("YOUR CONSISTENCY", style = MaterialTheme.typography.labelSmall, color = PerformanceBlue)
                Text("Training calendar", style = MaterialTheme.typography.titleLarge)
            }
            Surface(color = SoftBlue, shape = RoundedCornerShape(12.dp)) {
                Text("${calendar.thisWeek} / ${training.profile.weeklyTarget} this week", Modifier.padding(10.dp), style = MaterialTheme.typography.labelMedium, color = PerformanceBlue)
            }
        }
        LinearProgressIndicator(progress = { (calendar.thisWeek.toFloat() / training.profile.weeklyTarget.coerceAtLeast(1)).coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth().height(6.dp), gapSize = 0.dp)
        Text("${calendar.days.first().date.format(DateTimeFormatter.ofPattern("MMM d"))} – ${today.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            calendar.days.take(7).forEach { day ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = SecondaryText)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            calendar.days.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { day ->
                        val logged = day.count > 0
                        Surface(modifier = Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { selected = day.date.toString() }
                            .semantics { contentDescription = "${day.date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy"))}, ${day.count} completed workouts. View details." },
                            color = if (logged) PerformanceBlue else AppBackground,
                            shape = RoundedCornerShape(12.dp),
                            border = if (day.date == today) BorderStroke(2.dp, if (logged) BrandLime else PerformanceBlue) else null) {
                            Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(day.date.dayOfMonth.toString(), color = if (logged) CardSurface else Ink, style = MaterialTheme.typography.labelMedium)
                                Box(Modifier.size(4.dp).background(if (logged) BrandLime else Divider, CircleShape))
                            }
                        }
                    }
                }
            }
        }
        Text("Tap a date to review your workouts. Outlined date is today.", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
        if (calendar.undated > 0) Text("${calendar.undated} older sessions have no recorded date and appear only in history.", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
    }
    selected?.let { value ->
        val date = LocalDate.parse(value)
        WorkoutDayDetails(date, sessionsOnDate(training.sessions, date, now, zone), performances, pounds, zone) { selected = null }
    }
}

@Composable
internal fun WorkoutDayDetails(date: LocalDate, sessions: List<TrainingSession>, performances: List<PerformanceSet>, pounds: Boolean, zone: ZoneId, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = AppBackground) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("WORKOUT JOURNAL", style = MaterialTheme.typography.labelSmall, color = PerformanceBlue)
                        Text(date.format(DateTimeFormatter.ofPattern("EEE, MMM d")), style = MaterialTheme.typography.headlineMedium)
                        Text(date.year.toString(), style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                    }
                    TextButton(onClick = onClose) { Text("Done") }
                }
                HorizontalDivider(color = Divider)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (sessions.isEmpty()) StudioCard {
                        Text("An open page.", style = MaterialTheme.typography.headlineMedium)
                        Text("No completed workouts were recorded on this date. Rest days are part of training, too.", color = SecondaryText)
                    } else {
                        Text("${sessions.size} ${if (sessions.size == 1) "workout" else "workouts"} recorded", style = MaterialTheme.typography.labelLarge, color = SecondaryText)
                        sessions.forEach { session ->
                            val sets = performances.filter { it.workoutId == session.id }
                            StudioCard {
                                Text(session.completedAtEpochMillis?.let { Instant.ofEpochMilli(it).atZone(zone).format(DateTimeFormatter.ofPattern("h:mm a")) }.orEmpty(), style = MaterialTheme.typography.labelMedium, color = PerformanceBlue)
                                Text(session.title, style = MaterialTheme.typography.headlineMedium)
                                Text(listOfNotNull(session.bodyPart, "${session.exerciseCount} exercises", session.plannedMinutes?.let { "$it min planned" }).joinToString(" · "), color = SecondaryText)
                                if (sets.isNotEmpty()) {
                                    HorizontalDivider(color = Divider)
                                    Text("${sets.size} logged sets", style = MaterialTheme.typography.titleMedium)
                                    sets.groupBy { it.exercise }.forEach { (exercise, logged) ->
                                        Text(exercise, style = MaterialTheme.typography.titleMedium)
                                        logged.sortedBy { it.number }.forEach { set ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Text("Set ${set.number}", Modifier.widthIn(min = 52.dp), style = MaterialTheme.typography.bodyMedium, color = SecondaryText)
                                                Text(listOfNotNull(set.reps?.let { "$it reps" }, set.seconds?.let { "$it sec" }, set.weightKg?.let { loadText(it,pounds) }).joinToString(" · ").ifEmpty { "Completed" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                } else {
                                    HorizontalDivider(color = Divider)
                                    Text("Saved exercise plan", style = MaterialTheme.typography.titleMedium)
                                    session.exercises.forEach { exercise ->
                                        Text(exercise.name, style = MaterialTheme.typography.titleSmall)
                                        Text("${exercise.sets} planned sets · ${exercise.reps}", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("Individual set results were not recorded for this workout.", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
