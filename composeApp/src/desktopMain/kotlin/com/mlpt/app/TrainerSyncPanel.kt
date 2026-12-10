package com.mlpt.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mlpt.data.SavedRoutine
import com.mlpt.data.encodePortableRoutine
import com.mlpt.shared.WorkoutPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
private data class ClientRecap(val title: String, val finished: Long, val note: String, val exercises: List<String>)

private const val WEEK_MILLIS = 7L * 24 * 60 * 60 * 1000

private fun List<AssignmentProgress>?.weeklyLabel(since: Long): String = when {
    this == null -> "Progress unavailable"
    isEmpty() -> "No workouts assigned"
    any { (it.latest ?: Long.MIN_VALUE) >= since } -> "Shared a completion in the past 7 days"
    else -> "No completion shared in the past 7 days"
}

private suspend fun TrainerSync.readRosterProgress(
    clients: List<SyncClient>,
): Map<String, List<AssignmentProgress>?> = coroutineScope {
    // Keep the Windows app responsive without firing every roster request at once.
    clients.chunked(4).flatMap { batch ->
        batch.map { client -> async(Dispatchers.IO) {
            client.id to try {
                progress(client)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        } }.awaitAll()
    }.toMap()
}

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

    fun recaps(client: SyncClient): List<ClientRecap> {
        val rows = JSONArray(request("/clients/${client.id}/recaps"))
        return List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            val recap = row.getJSONObject("recap")
            val moves = recap.getJSONArray("exercises")
            val exercises = List(moves.length()) { moveIndex ->
                val move = moves.getJSONObject(moveIndex)
                val sets = move.getJSONArray("sets")
                val details = (0 until sets.length()).joinToString(" · ") { setIndex ->
                    val set = sets.getJSONObject(setIndex)
                    if (set.has("seconds")) "${set.getInt("seconds")} sec"
                    else if (set.has("weightKg")) {
                        val weight = String.format(java.util.Locale.getDefault(), "%.2f", set.getDouble("weightKg"))
                        "${set.getInt("reps")} reps at $weight kg"
                    } else "${set.getInt("reps")} reps"
                }
                "${move.getString("name")}: $details"
            }
            ClientRecap(row.getString("title"), row.getLong("finished"), recap.getString("note"), exercises)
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
    var inviteQr by remember { mutableStateOf<Pair<String, TrainerSyncAccess>?>(null) }
    var progressByClient by remember { mutableStateOf(emptyMap<String, List<AssignmentProgress>?>()) }
    var checkedAt by remember { mutableLongStateOf(0L) }
    var batchPlan by remember { mutableStateOf<WorkoutPlan?>(null) }
    var recapDialog by remember { mutableStateOf<Pair<SyncClient, List<ClientRecap>>?>(null) }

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

    fun refresh() = runSync {
        val refreshed = withContext(Dispatchers.IO) { api.clients() }
        val progress = api.readRosterProgress(refreshed)
        clients = refreshed
        progressByClient = progress
        checkedAt = System.currentTimeMillis()
        if (clients.none { it.id == selectedId }) {
            selectedId = clients.firstOrNull()?.id
            invitation = null
        }
        ready = true
    }
    LaunchedEffect(api) { refresh() }

    fun selectClient(client: SyncClient) {
        if (selectedId != client.id) invitation = null
        selectedId = client.id
    }

    fun sendToClients(plan: WorkoutPlan, recipients: List<SyncClient>) = runSync {
        val unsent = withContext(Dispatchers.IO) {
            if (recipients.size == 1) {
                api.assign(recipients.single(), plan)
                return@withContext emptyList()
            }
            recipients.filter { client ->
                try {
                    api.assign(client, plan)
                    false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: IOException) {
                    true
                }
            }
        }
        val sent = recipients.filterNot { it in unsent }
        if (sent.isNotEmpty()) progressByClient = progressByClient + api.readRosterProgress(sent)
        status = when {
            unsent.isEmpty() && sent.size == 1 -> "${plan.title} is available in ${sent.single().name}’s Android inbox."
            unsent.isEmpty() -> "${plan.title} is available in ${sent.size} Android inboxes."
            else -> "Confirmed for ${sent.size} of ${recipients.size} clients. Retry for ${unsent.joinToString { it.name }}."
        }
    }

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
                        progressByClient = progressByClient + (client.id to emptyList())
                        selectedId = client.id
                        invitation = code
                        name = ""
                        status = "Client added. Show the invite QR or copy the code to connect their Android app."
                    }
                }) { Text("Add sync client") }
                TextButton(onClick = ::refresh, enabled = !busy) { Text("Refresh roster") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                clients.forEach { client ->
                    FilterChip(selected = selectedId == client.id, onClick = { selectClient(client) },
                        label = { Text(client.name) }, enabled = !busy)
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
                    Button(enabled = !busy, onClick = {
                        inviteQr = client.name to TrainerSyncAccess(access.origin, code)
                    }) { Text("Show invite QR") }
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
    inviteQr?.let { (name, invite) -> TrainerInviteQrDialog(name, invite) { inviteQr = null } }
    if (clients.isNotEmpty()) {
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Weekly check-in", style = MaterialTheme.typography.titleLarge)
                Text("Shows what clients chose to share. No report does not mean a workout was missed.",
                    style = MaterialTheme.typography.bodyMedium)
                if (busy && checkedAt > 0L) Text("Showing the last check while sync runs.",
                    style = MaterialTheme.typography.bodySmall)
                val since = checkedAt - WEEK_MILLIS
                clients.forEach { client ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(client.name, style = MaterialTheme.typography.titleSmall)
                            Text(progressByClient[client.id].weeklyLabel(since),
                                style = MaterialTheme.typography.bodyMedium)
                        }
                        TextButton(onClick = { selectClient(client) }, enabled = !busy && selectedId != client.id) {
                            Text(if (selectedId == client.id) "Selected" else "Select")
                        }
                    }
                }
            }
        }
    }
    val client = clients.firstOrNull { it.id == selectedId } ?: return
    val rows = progressByClient[client.id]
    Text("Workout completions · ${client.name}", style = MaterialTheme.typography.titleLarge)
    if (rows == null) Text("Couldn’t update completions. Refresh the roster to retry.")
    else if (rows.isEmpty()) Text("No assignments yet.")
    rows.orEmpty().forEach { row ->
        val latest = row.latest?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) }
        Text(if (latest == null) "${row.title} · No completion reported" else
            "${row.title} · Last shared finish $latest · ${row.total} reported")
    }
    TextButton(enabled = !busy, onClick = {
        runSync { recapDialog = client to withContext(Dispatchers.IO) { api.recaps(client) } }
    }) { Text("View shared recaps") }
    recapDialog?.let { (recipient, recaps) ->
        AlertDialog(
            onDismissRequest = { recapDialog = null },
            title = { Text("Shared recaps · ${recipient.name}") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (recaps.isEmpty()) Text("This client hasn’t shared any workout recaps.")
                    recaps.forEach { recap ->
                        Text(recap.title, style = MaterialTheme.typography.titleMedium)
                        Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(recap.finished)))
                        recap.exercises.forEach { Text(it) }
                        if (recap.note.isNotBlank()) Text(recap.note)
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { recapDialog = null }) { Text("Done") } },
        )
    }
    Text("Assign to ${client.name}", style = MaterialTheme.typography.headlineMedium)
    if (plans.isEmpty()) Text("Create a routine to assign it to this client.")
    plans.forEach { plan ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(plan.title, style = MaterialTheme.typography.titleMedium)
                Text("${plan.exercises.size} exercises · ${plan.minutes} min")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(enabled = !busy, onClick = { sendToClients(plan, listOf(client)) }) {
                        Text("Send to Android")
                    }
                    if (clients.size > 1) TextButton(enabled = !busy, onClick = { batchPlan = plan }) {
                        Text("Send to multiple clients")
                    }
                }
            }
        }
    }
    batchPlan?.let { plan ->
        var chosen by remember(plan.id) { mutableStateOf(setOf(client.id)) }
        AlertDialog(
            onDismissRequest = { batchPlan = null },
            title = { Text("Send ${plan.title}") },
            text = {
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    Text("Choose who should receive this workout in their Android inbox.")
                    clients.forEach { recipient ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = recipient.id in chosen, onCheckedChange = { selected ->
                                chosen = if (selected) chosen + recipient.id else chosen - recipient.id
                            })
                            Text(recipient.name)
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = !busy && chosen.isNotEmpty(), onClick = {
                    batchPlan = null
                    sendToClients(plan, clients.filter { it.id in chosen })
                }) { Text(if (chosen.size == 1) "Send to 1 client" else "Send to ${chosen.size} clients") }
            },
            dismissButton = { TextButton(onClick = { batchPlan = null }) { Text("Cancel") } },
        )
    }
}
