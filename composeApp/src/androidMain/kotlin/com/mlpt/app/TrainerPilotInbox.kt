package com.mlpt.app

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mlpt.app.storage.RoutineFile
import com.mlpt.data.SavedRoutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI

internal fun pilotRequest(origin: String, path: String, token: String? = null, payload: JSONObject? = null): String {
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

@Composable
internal fun TrainerPilotInboxButton(enabled: Boolean, reviewRoutine: (SavedRoutine) -> Unit) {
    val context = LocalContext.current
    if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
    val preferences = remember(context) { context.getSharedPreferences("trainer-pilot", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var opened by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var invitation by remember { mutableStateOf("") }
    var access by remember {
        val code = preferences.getString("client-access", null) ?: preferences.getString("client-token", "").orEmpty()
        mutableStateOf(parseTrainerSyncCode(code, allowLocal = true))
    }
    var routines by remember { mutableStateOf<List<SavedRoutine>>(emptyList()) }

    fun runRequest(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: PilotConnectionError) {
                error = failure.message
            } catch (_: Exception) {
                error = "Couldn’t reach trainer sync. Check your connection and try again."
            } finally {
                busy = false
            }
        }
    }

    fun refresh() = runRequest {
        val current = checkNotNull(access)
        routines = withContext(Dispatchers.IO) {
            val assigned = JSONArray(pilotRequest(current.origin, "/routines", token = current.credential))
            val plans = List(assigned.length()) { index ->
                val item = assigned.getJSONObject(index)
                RoutineFile.decode(item.getJSONObject("routine").toString(), item.getString("id"))
            }
            check(preferences.edit().putStringSet("assignments", plans.map { it.plan.id }.toSet())
                .putString("assignment-connection", current.code()).commit())
            plans
        }
    }

    LaunchedEffect(opened, access) {
        if (opened && access != null) refresh()
    }

    OutlinedButton(onClick = { opened = true }, enabled = enabled) { Text("Trainer pilot inbox") }
    if (opened) AlertDialog(
        onDismissRequest = { if (!busy) opened = false },
        title = { Text("Trainer pilot inbox") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (access == null) {
                    Text("Paste the full one-time invitation code from your trainer.")
                    Text("Download assigned routines and choose whether to share the finish time when you save each workout. Sets, notes and camera data stay on your phone.",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(invitation, { invitation = it.trim().take(320) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Invitation code") },
                        visualTransformation = PasswordVisualTransformation(), enabled = !busy)
                    val parsed = parseTrainerSyncCode(invitation, allowLocal = true)
                    Button(enabled = !busy && parsed != null, onClick = {
                        runRequest {
                            val invite = checkNotNull(parsed)
                            val accepted = withContext(Dispatchers.IO) {
                                val response = pilotRequest(invite.origin, "/invitations/accept",
                                    payload = JSONObject().put("invite", invite.credential))
                                val credential = JSONObject(response).getString("token")
                                check(trainerSyncCredential.matches(credential))
                                val connection = TrainerSyncAccess(invite.origin, credential)
                                check(preferences.edit().remove("client-token").putString("client-access", connection.code()).commit())
                                connection
                            }
                            access = accepted
                            invitation = ""
                        }
                    }) { Text("Accept invitation") }
                } else {
                    Text("Open an assigned routine to review it before saving.")
                    Button(enabled = !busy, onClick = ::refresh) { Text("Refresh assignments") }
                    if (!busy && error == null && routines.isEmpty()) Text("No routines assigned yet.")
                    routines.forEach { routine ->
                        OutlinedButton(enabled = !busy, onClick = { opened = false; reviewRoutine(routine) }) {
                            Text(routine.plan.title)
                        }
                    }
                    TextButton(enabled = !busy, onClick = { confirmDisconnect = true }) { Text("Disconnect trainer") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = { opened = false }) { Text("Done") } },
    )
    if (confirmDisconnect) AlertDialog(
        onDismissRequest = { confirmDisconnect = false },
        title = { Text("Disconnect trainer?") },
        text = { Text("You’ll need a new invitation to reconnect. Routines you’ve already saved stay in MzFit.") },
        confirmButton = {
            TextButton(onClick = {
                val previous = access
                preferences.edit().clear().apply()
                if (previous != null) (context.applicationContext as TrainingApplication).completionReports.forget(previous)
                access = null
                routines = emptyList()
                error = null
                confirmDisconnect = false
            }) { Text("Disconnect") }
        },
        dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Cancel") } },
    )
}
