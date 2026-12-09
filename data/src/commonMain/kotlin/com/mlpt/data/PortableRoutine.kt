package com.mlpt.data

/** Matches the Android routine-file format. Client identity, schedule, and history stay out of the file. */
fun encodePortableRoutine(routine: SavedRoutine): String {
    validateRoutine(routine)
    fun quoted(value: String) = buildString {
        append('"')
        value.forEach { char ->
            when (char) {
                '"', '\\' -> { append('\\'); append(char) }
                in '\u0000'..'\u001f' -> { append("\\u"); append(char.code.toString(16).padStart(4, '0')) }
                else -> append(char)
            }
        }
        append('"')
    }
    val plan = routine.plan
    val exercises = plan.exercises.joinToString(",") { exercise ->
        """{"id":${quoted(exercise.id)},"name":${quoted(exercise.name)},"sets":${exercise.sets},"reps":${quoted(exercise.reps)}}"""
    }
    return """
        {"format":"mzfit-routine-1","routine":{"version":1,"days":[],"plan":{
          "id":${quoted(plan.id)},"title":${quoted(plan.title)},"category":${quoted(plan.category)},
          "minutes":${plan.minutes},"description":${quoted(plan.description)},"bodyPart":${quoted(plan.bodyPart)},
          "exercises":[$exercises]
        }}}
    """.trimIndent()
}
