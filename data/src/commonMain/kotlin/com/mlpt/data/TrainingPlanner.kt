package com.mlpt.data

import com.mlpt.shared.Exercise
import com.mlpt.shared.WorkoutPlan

enum class TrainingEquipment(val label: String) {
    Bodyweight("Bodyweight · no equipment"), Dumbbells("Dumbbells · floor space"), Gym("Gym · rack, bench & cable")
}
enum class TrainingExperience(val label: String) { Starting("Starting out"), Practiced("Already training") }
enum class TrainingGoal(val label: String) { Strength("Build strength"), Muscle("Build muscle"), Consistency("Build a habit") }

data class RoutinePreferences(
    val equipment: TrainingEquipment = TrainingEquipment.Bodyweight,
    val experience: TrainingExperience = TrainingExperience.Starting,
    val goal: TrainingGoal = TrainingGoal.Consistency,
    val minutes: Int = 30,
)

/** Transparent starter templates, not a medical or adaptive training prescription. */
fun suggestedRoutine(preferences: RoutinePreferences, id: String): SavedRoutine {
    require(id.isNotBlank() && preferences.minutes in listOf(15, 30, 45, 60))
    val movements = when (preferences.equipment) {
        TrainingEquipment.Bodyweight -> listOf("Bodyweight squat", if (preferences.experience == TrainingExperience.Starting) "Wall push-up" else "Push-up", "Glute bridge", "Dead bug", "Reverse lunge", "Prone W raise", "Standing calf raise")
        TrainingEquipment.Dumbbells -> listOf("Goblet squat", "Dumbbell floor press", "Bent-over dumbbell row", "Dumbbell Romanian deadlift", "Dead bug", "Dumbbell overhead press", "Hammer curl")
        TrainingEquipment.Gym -> listOf("Barbell back squat", "Barbell bench press", "Seated cable row", "Romanian deadlift", "Dead bug", "Lat pulldown", "Standing calf raise")
    }
    val count = when (preferences.minutes) { 15 -> 3; 30 -> 4; 45 -> 5; else -> 6 }
    val sets = when {
        preferences.minutes == 15 || preferences.experience == TrainingExperience.Starting -> 2
        preferences.goal == TrainingGoal.Consistency -> 2
        else -> 3
    }
    val target = when {
        preferences.equipment == TrainingEquipment.Bodyweight || preferences.goal == TrainingGoal.Consistency -> "6–12"
        preferences.goal == TrainingGoal.Strength && preferences.experience == TrainingExperience.Practiced -> "5–8"
        else -> "8–12"
    }
    val note = "${preferences.equipment.label}. ${preferences.experience.label}. ${preferences.goal.label}. " +
        "Allow time for a comfortable warm-up and rests; duration is a planning budget, not a guarantee. " +
        "Choose manageable variations and loads. Adjust or stop for discomfort. " +
        if (preferences.equipment == TrainingEquipment.Bodyweight) "No external pulling load is available; this template is not a replacement for a complete gym program." else "Review each movement and customize to your needs."
    return SavedRoutine(WorkoutPlan(id, "${preferences.minutes}-min ${if (preferences.equipment == TrainingEquipment.Bodyweight) "bodyweight" else if (preferences.equipment == TrainingEquipment.Dumbbells) "dumbbell" else "gym"} session",
        "Strength", preferences.minutes, note, movements.take(count).mapIndexed { index, name ->
            Exercise("$id-$index", name, sets, if (name == "Dead bug") "6–10 per side" else target)
        })).also(::validateRoutine)
}

data class SessionReview(
    val workoutId: Int, val exerciseCount: Int, val completedSets: Int, val repetitions: Int,
    val timedSeconds: Int, val externalVolumeKg: Double, val previousVolumeKg: Double?, val loadRecords: List<String>,
)

/** Compare only the same exercise selection; no inferred calories, readiness, or bodyweight load. */
fun sessionReview(sets: List<PerformanceSet>, workoutId: Int): SessionReview? {
    val current = sets.filter { it.workoutId == workoutId }
    if (current.isEmpty()) return null
    fun volume(rows: List<PerformanceSet>) = rows.sumOf { s ->
        if (s.reps != null && s.reps > 0 && s.weightKg != null && s.weightKg.isFinite() && s.weightKg > 0) s.reps * s.weightKg else 0.0
    }
    val keys = current.map { exerciseKey(it.exercise) }.toSet()
    val previous = sets.filter { it.workoutId < workoutId }.groupBy { it.workoutId }.filterValues { rows ->
        rows.map { exerciseKey(it.exercise) }.toSet() == keys
    }.maxByOrNull { it.key }?.value
    val records = current.filter { it.reps != null && it.reps > 0 && it.weightKg != null && it.weightKg.isFinite() && it.weightKg > 0 }
        .groupBy { exerciseKey(it.exercise) }.values.filter { rows ->
            val old = sets.filter { it.workoutId < workoutId && exerciseKey(it.exercise) == exerciseKey(rows.first().exercise) && it.reps != null && it.weightKg != null && it.weightKg.isFinite() && it.weightKg > 0 }
            old.isNotEmpty() && rows.maxOf { it.weightKg!! } > old.maxOf { it.weightKg!! }
        }.map { it.first().exercise }
    return SessionReview(workoutId, keys.size, current.size, current.sumOf { it.reps?.coerceAtLeast(0) ?: 0 },
        current.sumOf { it.seconds?.coerceAtLeast(0) ?: 0 }, volume(current), previous?.let(::volume), records)
}
