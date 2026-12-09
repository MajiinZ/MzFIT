package com.mlpt.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mlpt.data.SavedRoutine
import com.mlpt.data.encodePortableRoutine
import com.mlpt.shared.WorkoutPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.KeyStore
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManagerFactory

private data class SyncClient(val id: String, val name: String)

private data class AssignmentProgress(val title: String, val latest: Long?, val total: Int)

private class TrainerSync(private val access: TrainerSyncAccess) {
    private val windowsTls by lazy {
        val roots = KeyStore.getInstance("Windows-ROOT").apply { load(null, null) }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(roots) }
        SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }.socketFactory
    }

    private fun request(path: String, payload: String? = null): String {
        val connection = URI.create(access.origin + path).toURL().openConnection() as HttpURLConnection
        try {
            if (connection is HttpsURLConnection && System.getProperty("os.name").startsWith("Windows")) {
                connection.sslSocketFactory = windowsTls
            }
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Authorization", "Bearer ${access.credential}")
            if (payload != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            }
            val status = connection.responseCode
            if (status == 401) throw IOException("This trainer access code is no longer valid. Use a current code to reconnect.")
            if (status == 400) throw IOException("The sync service rejected the details. Check the client name or routine.")
            if (status !in 200..299) throw IOException("The trainer sync service could not complete the request.")
            return connection.inputStream.use { input ->
                val limit = 1024 * 1024
                val content = input.readNBytes(limit + 1)
                check(content.size <= limit)
                content.toString(Charsets.UTF_8)
            }
        } finally {
            connection.disconnect()
        }
    }

    fun clients(): List<SyncClient> {
        val response = JSONArray(request("/clients"))
        return List(response.length()) { index ->
            val client = response.getJSONObject(index)
            SyncClient(client.getString("id"), client.getString("name"))
        }
    }

    fun progress(client: SyncClient): List<AssignmentProgress> {
        val rows = JSONArray(request("/clients/${client.id}/routines"))
        return List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            AssignmentProgress(row.getString("title"), if (row.isNull("latest")) null else row.getLong("latest"), row.getInt("total"))
        }
    }

    fun addClient(name: String): Pair<SyncClient, String> {
        val response = JSONObject(request("/clients", JSONObject().put("name", name).toString()))
        return SyncClient(response.getString("id"), name) to response.getString("invite")
    }

    fun invite(client: SyncClient): String =
        JSONObject(request("/clients/${client.id}/invite", "{}")).getString("invite")

    fun assign(client: SyncClient, plan: WorkoutPlan) {
        request("/clients/${client.id}/routines", encodePortableRoutine(SavedRoutine(plan)))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainerSyncPanel(
    plans: List<WorkoutPlan>,
    access: TrainerSyncAccess?,
    onAccess: (TrainerSyncAccess?) -> Unit,
) {
    Text("Synced client routines", style = MaterialTheme.typography.headlineMedium)
    if (access == null) {
        var setupCode by remember { mutableStateOf("") }
        val parsed = parseTrainerSyncCode(setupCode)
        Text("Enter the trainer access code from MzFit to open your online roster.")
        OutlinedTextField(setupCode, { setupCode = it.take(320) },
            label = { Text("Trainer access code") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation())
        Button(enabled = parsed != null, onClick = { onAccess(parsed) }) { Text("Connect trainer sync") }
        return
    }
    key(access) { ConnectedTrainerSyncPanel(plans, access) { onAccess(null) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectedTrainerSyncPanel(plans: List<WorkoutPlan>, access: TrainerSyncAccess, disconnect: () -> Unit) {
    val api = remember(access) { TrainerSync(access) }
    val scope = rememberCoroutineScope()
    var clients by remember { mutableStateOf(emptyList<SyncClient>()) }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var invitation by remember { mutableStateOf<String?>(null) }

    fun runSync(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        status = null
        scope.launch {
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                status = if (failure is SSLException) {
                    "Windows couldn’t verify the sync server’s certificate."
                } else if (failure is java.net.SocketException || failure is java.net.SocketTimeoutException) {
                    "Couldn’t reach trainer sync. Check your connection and try again."
                } else if (failure is IOException) {
                    failure.message
                } else {
                    "Couldn’t complete the sync request. Try again."
                }
            } finally {
                busy = false
            }
        }
    }

    var revision by remember { mutableIntStateOf(0) }

    fun refresh() = runSync {
        clients = withContext(Dispatchers.IO) { api.clients() }
        if (clients.none { it.id == selectedId }) {
            selectedId = clients.firstOrNull()?.id
            invitation = null
        }
        revision++
        ready = true
    }
    LaunchedEffect(api) { refresh() }

    Text("Send a routine here. Your client can open it in Trainer pilot inbox on Android.")
    TextButton(enabled = !busy, onClick = disconnect) { Text("Change trainer connection") }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Client roster", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(name, { name = it.take(80) }, label = { Text("Client name or nickname") },
                singleLine = true, enabled = ready && !busy)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = ready && !busy && name.isNotBlank(), onClick = {
                    runSync {
                        val (client, code) = withContext(Dispatchers.IO) { api.addClient(name.trim()) }
                        clients = (clients + client).sortedBy { it.name }
                        selectedId = client.id
                        invitation = code
                        name = ""
                        status = "Client added. Copy the invitation code to connect their Android app."
                    }
                }) { Text("Add sync client") }
                TextButton(onClick = ::refresh, enabled = !busy) { Text("Refresh roster") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                clients.forEach { client ->
                    FilterChip(selected = selectedId == client.id, onClick = {
                        if (selectedId != client.id) invitation = null
                        selectedId = client.id
                    }, label = { Text(client.name) }, enabled = !busy)
                }
            }
            val client = clients.firstOrNull { it.id == selectedId }
            if (client != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = !busy, onClick = {
                    runSync {
                        invitation = withContext(Dispatchers.IO) { api.invite(client) }
                        status = "New invitation ready. Previous unused codes have expired."
                    }
                }) { Text("Generate new invitation") }
                invitation?.let { code ->
                    OutlinedButton(enabled = !busy, onClick = {
                        try {
                            val invitationCode = TrainerSyncAccess(access.origin, code).code()
                            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(invitationCode), null)
                            status = "Invitation copied. Enter it in Trainer pilot inbox on Android."
                        } catch (_: IllegalStateException) {
                            status = "The clipboard is busy. Try copying again."
                        }
                    }) { Text("Copy invitation code") }
                }
            }
        }
    }
    val client = clients.firstOrNull { it.id == selectedId } ?: return
    key(client.id) {
        var rows by remember { mutableStateOf<List<AssignmentProgress>?>(null) }
        var failed by remember { mutableStateOf(false) }
        LaunchedEffect(revision) {
            failed = false
            try {
                rows = withContext(Dispatchers.IO) { api.progress(client) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            }
        }
        Text("Workout completions · ${client.name}", style = MaterialTheme.typography.titleLarge)
        if (failed) Text("Couldn’t update completions. Refresh the roster to retry.")
        else if (rows == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (rows!!.isEmpty()) Text("No assignments yet.")
        rows.orEmpty().forEach { row ->
            val latest = row.latest?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) }
            Text(if (latest == null) "${row.title} · No completion reported" else
                "${row.title} · Last completed $latest · ${row.total} reported")
        }
    }
    Text("Assign to ${client.name}", style = MaterialTheme.typography.headlineMedium)
    if (plans.isEmpty()) Text("Create a routine to assign it to this client.")
    plans.forEach { plan ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(plan.title, style = MaterialTheme.typography.titleMedium)
                Text("${plan.exercises.size} exercises · ${plan.minutes} min")
                FilledTonalButton(enabled = !busy, onClick = {
                    runSync {
                        withContext(Dispatchers.IO) { api.assign(client, plan) }
                        revision++
                        status = "${plan.title} is available in ${client.name}’s Android inbox."
                    }
                }) { Text("Send to Android") }
            }
        }
    }
}
