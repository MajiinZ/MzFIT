package com.mlpt.data

import kotlin.test.*

class TrainingPlannerTest {
    @Test fun everyCombinationProducesAValidRoutineWithoutSavingOrAssigningLoads() {
        TrainingEquipment.entries.forEach { equipment -> TrainingExperience.entries.forEach { experience ->
            TrainingGoal.entries.forEach { goal -> listOf(15, 30, 45, 60).forEach { minutes ->
                val routine = suggestedRoutine(RoutinePreferences(equipment, experience, goal, minutes), "routine")
                validateRoutine(routine)
                assertEquals(minutes, routine.plan.minutes)
                assertEquals(routine.plan.exercises.size, routine.plan.exercises.map { exerciseKey(it.name) }.distinct().size)
                assertTrue(routine.days.isEmpty())
                assertTrue(routine.plan.exercises.all { e -> com.mlpt.shared.exerciseLibrary.any { it.name == e.name } })
                if (experience == TrainingExperience.Starting) assertTrue(routine.plan.exercises.all { it.sets == 2 })
                if (equipment == TrainingEquipment.Bodyweight) assertTrue(routine.plan.exercises.none { it.name.contains("barbell", true) || it.name.contains("dumbbell", true) || it.name.contains("cable", true) })
            } }
        } }
    }
    @Test fun beginnerAndShortSessionOptionsHaveLowerComplexity() {
        val short = suggestedRoutine(RoutinePreferences(minutes = 15), "short")
        val long = suggestedRoutine(RoutinePreferences(minutes = 60), "long")
        assertTrue(short.plan.exercises.size < long.plan.exercises.size)
        assertTrue(short.plan.exercises.any { it.name == "Wall push-up" })
        assertFailsWith<IllegalArgumentException> { suggestedRoutine(RoutinePreferences(minutes = 0), "bad") }
        assertFailsWith<IllegalArgumentException> { suggestedRoutine(RoutinePreferences(), "") }
    }
    private fun set(id: Int, name: String, reps: Int? = 8, load: Double? = 10.0, seconds: Int? = null) = PerformanceSet(id, name, null, 1, reps, seconds, load)
    @Test fun reviewComparesMatchingMovementsAndDoesNotCallBaselineARecord() {
        val baseline = listOf(set(1, "Press"))
        assertTrue(sessionReview(baseline, 1)!!.loadRecords.isEmpty())
        val rows = baseline + set(2, "Row", load = 200.0) + set(3, " PRESS ", reps = 10, load = 12.0)
        val review = sessionReview(rows, 3)!!
        assertEquals(80.0, review.previousVolumeKg)
        assertEquals(120.0, review.externalVolumeKg)
        assertEquals(listOf(" PRESS "), review.loadRecords)
        assertNull(sessionReview(rows, 99))
    }
    @Test fun bodyweightTimedAndInvalidLoadsDoNotInflateExternalVolume() {
        val rows = listOf(set(1, "Squat", load = null), set(1, "Plank", reps = null, load = null, seconds = 30),
            set(1, "Curl", load = Double.NaN), set(1, "Press", load = 0.0))
        val review = sessionReview(rows, 1)!!
        assertEquals(0.0, review.externalVolumeKg)
        assertEquals(30, review.timedSeconds)
        assertNull(review.previousVolumeKg)
    }
}
