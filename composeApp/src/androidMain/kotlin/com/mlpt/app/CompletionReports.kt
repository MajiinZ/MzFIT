package com.mlpt.app

import android.content.Context
import com.mlpt.app.storage.WorkoutDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.security.MessageDigest

internal class CompletionReports(context: Context, private val database: WorkoutDatabase, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("trainer-pilot", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private var retryJob: Job? = null

    private fun active() = parseTrainerSyncCode(
        prefs.getString("client-access", null) ?: prefs.getString("client-token", "").orEmpty(), allowLocal = true
    )

    // Keep credentials out of the workout database and bind queued reports to their original connection.
    private fun connectionId(access: TrainerSyncAccess): String =
        MessageDigest.getInstance("SHA-256").digest(access.code().toByteArray()).joinToString("") { "%02x".format(it) }

    fun connectionFor(planId: String): String? {
        val access = active() ?: return null
        if (prefs.getString("assignment-connection", null) != access.code()) return null
        return if (planId in prefs.getStringSet("assignments", emptySet()).orEmpty()) connectionId(access) else null
    }

    fun forget(access: TrainerSyncAccess) {
        retryJob?.cancel()
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                database.writableDatabase.delete("pending_completions", "connection=?", arrayOf(connectionId(access)))
            }
        }
    }

    fun retry() {
        val access = active() ?: return
        retryJob?.cancel()
        retryJob = scope.launch(Dispatchers.IO) {
            var backoff = 5_000L
            while (isActive && active() == access) {
                try {
                    lock.withLock { flush(access) }
                    return@launch
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    delay(backoff)
                    backoff = (backoff * 2).coerceAtMost(300_000L)
                }
            }
        }
    }

    private fun flush(access: TrainerSyncAccess) {
        val db = database.writableDatabase
        val connection = connectionId(access)
        db.rawQuery("""SELECT w.id, w.plan_id, w.completed_at, d.draft_id, r.document FROM pending_completions p
            JOIN completed_workouts w ON w.id=p.workout_id JOIN workout_details d ON d.workout_id=w.id
            LEFT JOIN pending_completion_recaps r ON r.workout_id=p.workout_id
            WHERE p.connection=? ORDER BY w.id""", arrayOf(connection)).use { rows ->
            while (rows.moveToNext() && active() == access) {
                val payload = JSONObject().put("session", rows.getString(3)).put("finished", rows.getLong(2))
                val recap = if (rows.isNull(4)) null else JSONObject(rows.getString(4))
                if (recap != null) payload.put("recap", recap)
                val result = pilotRequest(access.origin, "/routines/${rows.getString(1)}/completions", access.credential, payload)
                if (recap != null) check(JSONObject(result).optBoolean("recapReceived")) { "Recap was not acknowledged" }
                db.delete("pending_completions", "workout_id=? AND connection=?", arrayOf(rows.getString(0), connection))
            }
        }
    }
}
