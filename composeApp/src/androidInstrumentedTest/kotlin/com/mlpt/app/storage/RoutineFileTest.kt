package com.mlpt.app.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mlpt.data.*
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoutineFileTest {
    @Test fun portableRoutinePreservesTargetsButRegeneratesIdentityAndExcludesSchedule() {
        val original = suggestedRoutine(RoutinePreferences(), "original").copy(days = setOf(1, 3, 5))
        val imported = RoutineFile.read(RoutineFile.encode(original).byteInputStream(), "new")
        assertEquals("new", imported.plan.id)
        assertEquals(original.plan.exercises.map { it.name to it.reps }, imported.plan.exercises.map { it.name to it.reps })
        assertTrue(imported.days.isEmpty())
        assertTrue(imported.plan.exercises.none { e -> original.plan.exercises.any { it.id == e.id } })
    }
    @Test fun historyExportsUnsupportedVersionsAndOversizedFilesAreRejected() {
        listOf("{\"format\":\"mlpt-export-1\"}", "{\"format\":\"mzfit-routine-99\"}", "x".repeat(RoutineFile.maxBytes + 1)).forEach { raw ->
            var rejected = false
            try { RoutineFile.read(raw.byteInputStream(), "new") } catch (_: Exception) { rejected = true }
            assertTrue(rejected)
        }
    }
    @Test fun corruptNestedDataCannotBeUsedAsARoutine() {
        val raw = RoutineFile.encode(suggestedRoutine(RoutinePreferences(), "old"))
        val invalid = org.json.JSONObject(raw)
        invalid.getJSONObject("routine").getJSONObject("plan").put("minutes", -1)
        var rejected = false
        try { RoutineFile.decode(invalid.toString(), "new") } catch (_: Exception) { rejected = true }
        assertTrue(rejected)
    }
}
