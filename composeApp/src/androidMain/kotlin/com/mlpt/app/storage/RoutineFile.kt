package com.mlpt.app.storage

import com.mlpt.data.SavedRoutine
import com.mlpt.data.validateRoutine
import org.json.JSONObject
import java.io.InputStream

/** Portable routines intentionally exclude personal schedules and all performance/history data. */
internal object RoutineFile {
    const val maxBytes = 256 * 1024
    fun encode(routine: SavedRoutine): String {
        validateRoutine(routine)
        return JSONObject().put("format", "mzfit-routine-1")
            .put("routine", JSONObject(StudioJson.routine(routine.copy(days = emptySet())))).toString(2)
    }
    fun read(input: InputStream, newId: String): SavedRoutine {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (output.size() <= maxBytes) {
            val count = input.read(buffer, 0, minOf(buffer.size, maxBytes + 1 - output.size()))
            if (count < 0) break
            if (count == 0) continue
            output.write(buffer, 0, count)
        }
        val bytes = output.toByteArray()
        require(bytes.size <= maxBytes) { "Routine file is too large" }
        return decode(bytes.toString(Charsets.UTF_8), newId)
    }
    fun decode(raw: String, newId: String): SavedRoutine {
        require(raw.toByteArray(Charsets.UTF_8).size <= maxBytes && newId.isNotBlank())
        val file = JSONObject(raw)
        require(file.getString("format") == "mzfit-routine-1") { "Unsupported routine format" }
        val routine = StudioJson.routine(file.getJSONObject("routine").toString())
        return routine.copy(plan = routine.plan.copy(id = newId, exercises = routine.plan.exercises.mapIndexed { index, e -> e.copy(id = "$newId-$index") }), days = emptySet()).also(::validateRoutine)
    }
}
