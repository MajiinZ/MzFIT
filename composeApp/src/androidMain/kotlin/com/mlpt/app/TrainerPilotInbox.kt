package com.mlpt.app

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mlpt.app.storage.RoutineFile
import com.mlpt.data.SavedRoutine
import com.mlpt.shared.WorkoutPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI

internal fun pilotRequest(origin: String, path: String, token: String? = null, payload: JSONObject? = null,
    onHeaders: (HttpURLConnection) -> Unit = {},
): String {
    val connection = URI.create(origin + path).toURL().openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        connection.instanceFollowRedirects = false
        if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
        if (payload != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload.toString()) }
        }
        val status = connection.responseCode
        if (status == 404 && path == "/invitations/accept") throw PilotConnectionError("This invitation has expired or already been used. Ask your trainer for a new one.")
        if (status == 401) throw PilotConnectionError("This connection has expired. Disconnect and ask your trainer for a new invitation.")
        check(status == 200)
        onHeaders(connection)
        return connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val buffer = CharArray(8192)
            val result = StringBuilder()
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                check(result.length + count <= 1024 * 1024) { "Response is too large" }
                result.append(buffer, 0, count)
            }
            result.toString()
        }
    } finally {
        connection.disconnect()
    }
}

private class PilotConnectionError(message: String) : Exception(message)

internal data class TrainerInboxState(
    val loaded: Boolean = false,
    val access: TrainerSyncAccess? = null,
    val routines: List<SavedRoutine> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
    val recaps: Boolean = false,
    val usingCache: Boolean = false,
)

internal class TrainerAssignments(context: Context, private val scope: CoroutineScope) {
    private val preferences = context.getSharedPreferences("trainer-pilot", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(TrainerInboxState())
    val state = mutable.asStateFlow()

    fun loadAndRefresh() {
        if (state.value.loaded) {
            refresh()
            return
        }
        request("Couldn’t open the trainer inbox.") {
            val initial = withContext(Dispatchers.IO) {
                val code = preferences.getString("client-access", null) ?: preferences.getString("client-token", "").orEmpty()
                val access = parseTrainerSyncCode(code, allowLocal = true)
                val matching = access != null && preferences.getString("assignment-connection", null) == access.code()
                val cache = if (matching) runCatching {
                    decode(preferences.getString("cached-routines", null) ?: "[]")
                }.getOrDefault(emptyList()) else emptyList()
                TrainerInboxState(loaded = true, access = access, routines = cache, busy = true, usingCache = cache.isNotEmpty(),
                    recaps = matching && preferences.getBoolean("workout-recaps", false))
            }
            mutable.value = initial
            initial.access?.let { download(it) }
        }
    }

    fun refresh() {
        val access = state.value.access ?: return
        request("Couldn’t refresh assignments. Check your connection.") { download(access) }
    }

    fun accept(invite: TrainerSyncAccess) = request("Couldn’t connect to your trainer. Check your connection.") {
        val accepted = withContext(Dispatchers.IO) {
            val response = pilotRequest(invite.origin, "/invitations/accept", payload = JSONObject().put("invite", invite.credential))
            val credential = JSONObject(response).getString("token")
            check(trainerSyncCredential.matches(credential))
            val connection = TrainerSyncAccess(invite.origin, credential)
            check(preferences.edit().clear().putString("client-access", connection.code()).commit())
            connection
        }
        mutable.value = TrainerInboxState(loaded = true, access = accepted, busy = true)
        download(accepted)
    }

    fun disconnect(): TrainerSyncAccess? {
        val previous = state.value.access ?: return null
        if (state.value.busy) return null
        preferences.edit().clear().apply()
        mutable.value = TrainerInboxState(loaded = true)
        return previous
    }

    private fun request(message: String, action: suspend () -> Unit) {
        if (state.value.busy) return
        mutable.value = state.value.copy(busy = true, error = null)
        scope.launch {
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: PilotConnectionError) {
                mutable.value = state.value.copy(error = failure.message)
            } catch (_: Exception) {
                mutable.value = state.value.copy(error = message)
            } finally {
                mutable.value = state.value.copy(busy = false)
            }
        }
    }

    private suspend fun download(access: TrainerSyncAccess) {
        val downloaded = try {
            withContext(Dispatchers.IO) {
                var recaps = false
                val raw = pilotRequest(access.origin, "/routines", token = access.credential,
                    onHeaders = { recaps = it.getHeaderField("X-MzFit-Workout-Recaps") == "1" })
                val plans = decode(raw)
                check(preferences.edit().putString("cached-routines", raw)
                    .putStringSet("assignments", plans.map { it.plan.id }.toSet())
                    .putString("assignment-connection", access.code()).putBoolean("workout-recaps", recaps).commit())
                plans to recaps
            }
        } catch (failure: PilotConnectionError) {
            withContext(Dispatchers.IO) {
                preferences.edit().remove("cached-routines").remove("assignments").remove("assignment-connection").remove("workout-recaps").commit()
            }
            mutable.value = state.value.copy(routines = emptyList(), recaps = false, usingCache = false)
            throw failure
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            mutable.value = state.value.copy(usingCache = state.value.routines.isNotEmpty())
            throw failure
        }
        mutable.value = state.value.copy(routines = downloaded.first, recaps = downloaded.second, usingCache = false)
    }

    private fun decode(raw: String): List<SavedRoutine> {
        val assigned = JSONArray(raw)
        return List(assigned.length()) { index ->
            val item = assigned.getJSONObject(index)
            RoutineFile.decode(item.getJSONObject("routine").toString(), item.getString("id"))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainerPilotInboxButton(
    enabled: Boolean,
    startWorkout: (WorkoutPlan) -> Unit,
    reviewRoutine: (SavedRoutine) -> Unit,
) {
    val context = LocalContext.current
    if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
    val app = context.applicationContext as TrainingApplication
    val inbox = app.trainerAssignments
    val state by inbox.state.collectAsState()
    val access = state.access
    val busy = state.busy
    var opened by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }
    var invitation by remember { mutableStateOf("") }
    var scanInvite by remember { mutableStateOf(false) }
    var scannedInvite by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { opened = true; inbox.loadAndRefresh() }, enabled = enabled) { Text("Trainer pilot inbox") }
    if (opened) AlertDialog(
        onDismissRequest = { if (!busy) opened = false },
        title = { Text("Trainer pilot inbox") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (access == null) {
                    Text("Scan your trainer’s QR or paste their one-time invitation code.")
                    Text("Start workouts from your trainer and choose what to share when you finish. Private workout notes and camera data stay on your phone.",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(enabled = state.loaded && !busy, onClick = { scanInvite = true }) { Text("Scan invite") }
                    OutlinedTextField(invitation, { invitation = it.trim().take(320); scannedInvite = false },
                        modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Invitation code") },
                        visualTransformation = PasswordVisualTransformation(), enabled = !busy)
                    if (scannedInvite) Text("Invite scanned. Tap Accept invitation to connect.")
                    val parsed = parseTrainerSyncCode(invitation, allowLocal = true)
                    Button(enabled = state.loaded && !busy && parsed != null, onClick = {
                        parsed?.let(inbox::accept)
                    }) { Text("Accept invitation") }
                } else {
                    Button(enabled = !busy, onClick = inbox::refresh) { Text("Refresh assignments") }
                    if (state.usingCache) Text("Showing downloaded workouts.", style = MaterialTheme.typography.bodySmall)
                    if (!busy && state.error == null && state.routines.isEmpty()) Text("No routines assigned yet.")
                    state.routines.forEach { routine ->
                        val plan = routine.plan
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(plan.title, style = MaterialTheme.typography.titleMedium)
                                Text("${plan.exercises.size} exercises · ${plan.minutes} min",
                                    style = MaterialTheme.typography.bodySmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        enabled = enabled,
                                        modifier = Modifier.semantics { contentDescription = "Start ${plan.title}" },
                                        onClick = {
                                            startWorkout(plan)
                                            opened = false
                                        },
                                    ) { Text("Start workout") }
                                    TextButton(enabled = enabled, onClick = {
                                        opened = false
                                        reviewRoutine(routine)
                                    }) { Text("Review & save") }
                                }
                            }
                        }
                    }
                    TextButton(enabled = !busy, onClick = { confirmDisconnect = true }) { Text("Disconnect trainer") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = { opened = false }) { Text("Done") } },
    )
    if (opened && access == null && scanInvite) TrainerInviteScanner(
        onScan = { invite ->
            invitation = invite.code()
            scannedInvite = true
            scanInvite = false
        },
        onClose = { scanInvite = false },
    )
    if (confirmDisconnect) AlertDialog(
        onDismissRequest = { confirmDisconnect = false },
        title = { Text("Disconnect trainer?") },
        text = { Text("You’ll need a new invitation to reconnect. Routines you’ve already saved stay in MzFit.") },
        confirmButton = {
            TextButton(onClick = {
                inbox.disconnect()?.let(app.completionReports::forget)
                invitation = ""
                scannedInvite = false
                confirmDisconnect = false
            }) { Text("Disconnect") }
        },
        dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Cancel") } },
    )
}
