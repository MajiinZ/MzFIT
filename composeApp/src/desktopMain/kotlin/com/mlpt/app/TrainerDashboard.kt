package com.mlpt.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mlpt.data.SavedRoutine
import com.mlpt.data.encodePortableRoutine
import com.mlpt.shared.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.UUID

private data class TrainerClient(val id: String, val name: String, val planIds: Set<String> = emptySet())

private class TrainerRoster(private val file: Path) {
    fun load(): List<TrainerClient> {
        if (!Files.exists(file)) return emptyList()
        val values = Properties().apply { Files.newInputStream(file).use(::load) }
        return values.getProperty("clients", "").split(',').filter { it.isNotBlank() }.map { id ->
            TrainerClient(id, requireNotNull(values.getProperty("$id.name")),
                values.getProperty("$id.plans", "").split(',').filter { it.isNotBlank() }.toSet())
        }
    }

    fun save(clients: List<TrainerClient>) {
        Files.createDirectories(file.parent)
        val values = Properties()
        values.setProperty("clients", clients.joinToString(",") { it.id })
        clients.forEach {
            values.setProperty("${it.id}.name", it.name)
            values.setProperty("${it.id}.plans", it.planIds.sorted().joinToString(","))
        }
        val temporary = Files.createTempFile(file.parent, "roster-", ".tmp")
        try {
            Files.newOutputStream(temporary).use { values.store(it, null) }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainerDashboard(
    plans: List<WorkoutPlan>,
    parent: Frame?,
    syncAccess: TrainerSyncAccess?,
    onSyncAccess: (TrainerSyncAccess?) -> Unit,
) {
    var tab by remember { mutableStateOf("Sync roster") }
    val store = remember { TrainerTemplateStore(Path.of(System.getProperty("user.home"), ".mzfit", "trainer-templates")) }
    val scope = rememberCoroutineScope()
    var templates by remember { mutableStateOf(emptyList<WorkoutPlan>()) }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<WorkoutPlan?>(null) }
    LaunchedEffect(store) {
        try {
            templates = withContext(Dispatchers.IO) { store.load() }
            ready = true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Couldn’t open your workout templates."
        }
    }
    fun save(plan: WorkoutPlan) {
        if (busy || !ready) return
        busy = true
        error = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.save(plan) }
                templates = (templates.filterNot { it.id == plan.id } + plan).sortedBy { it.title.lowercase() }
                editing = null
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Couldn’t save this template. Your edits are still here."
            } finally {
                busy = false
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Sync roster", "Local roster", "Templates").forEach { name ->
            FilterChip(selected = tab == name, onClick = { tab = name }, enabled = !busy, label = { Text(name) })
        }
    }
    when (tab) {
        "Sync roster" -> TrainerSyncPanel(templates + plans, syncAccess, onSyncAccess)
        "Local roster" -> LocalTrainerDashboard(templates + plans, parent)
        "Templates" -> TrainerTemplates(templates, plans, ready, busy, error, editing,
            onEdit = { editing = it; if (ready) error = null }, onSave = ::save)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalTrainerDashboard(plans: List<WorkoutPlan>, parent: Frame?) {
    val roster = remember { TrainerRoster(Path.of(System.getProperty("user.home"), ".mzfit", "trainer-roster.properties")) }
    val scope = rememberCoroutineScope()
    var clients by remember { mutableStateOf<List<TrainerClient>>(emptyList()) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(roster) {
        try {
            clients = withContext(Dispatchers.IO) { roster.load() }
            selectedId = clients.firstOrNull()?.id
            ready = true
        } catch (error: java.io.IOException) {
            status = "The client roster could not be opened. Close and reopen MzFit to retry."
        } catch (error: IllegalArgumentException) {
            status = "The client roster could not be read."
        }
    }

    fun update(next: List<TrainerClient>, afterSave: () -> Unit = {}) {
        if (busy || !ready) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { roster.save(next) }
                clients = next
                status = null
                afterSave()
            } catch (error: java.io.IOException) {
                status = "Could not save the client roster. Try again."
            } finally {
                busy = false
            }
        }
    }

    val clientCount = clients.size
    val assignmentCount = clients.sumOf { it.planIds.size }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = BrandNavy, contentColor = CardSurface) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Client training plans", style = MaterialTheme.typography.headlineMedium)
            Text("${clientCount} ${if (clientCount == 1) "client" else "clients"} · ${assignmentCount} assigned ${if (assignmentCount == 1) "routine" else "routines"}",
                style = MaterialTheme.typography.labelLarge, color = BrandLime)
            Text("Assign a routine and export it for your client to open in MzFit on Android.", style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (!ready && status == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Client roster", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(name, { name = it.take(80) }, label = { Text("Client name or nickname") }, singleLine = true, enabled = ready && !busy)
            Button(enabled = ready && !busy && name.isNotBlank(), onClick = {
                val client = TrainerClient(UUID.randomUUID().toString(), name.trim())
                update(clients + client) { selectedId = client.id; name = "" }
            }) { Text("Add client") }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                clients.forEach { client ->
                    FilterChip(selected = selectedId == client.id, onClick = { selectedId = client.id }, label = { Text(client.name) }, enabled = !busy)
                }
            }
        }
    }
    val client = clients.firstOrNull { it.id == selectedId }
    if (client != null) {
        Text("${client.name}’s routines", style = MaterialTheme.typography.headlineMedium)
        Text("Add a template to this client’s plan, then export the routine to share it.", color = SecondaryText)
        plans.forEach { plan ->
            val assigned = plan.id in client.planIds
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(plan.title, style = MaterialTheme.typography.titleLarge)
                    Text("${plan.exercises.size} exercises · ${plan.minutes} min · ${plan.bodyPart}", color = SecondaryText)
                    if (assigned) Text("Assigned", color = PerformanceBlue, style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(enabled = !busy, onClick = {
                            val ids = if (assigned) client.planIds - plan.id else client.planIds + plan.id
                            update(clients.map { if (it.id == client.id) it.copy(planIds = ids) else it })
                        }) { Text(if (assigned) "Remove assignment" else "Assign routine") }
                        if (assigned) Button(enabled = !busy, onClick = {
                            val picker = FileDialog(parent, "Export MzFit routine", FileDialog.SAVE)
                            picker.file = "MzFit-routine.json"
                            picker.isVisible = true
                            val destination = picker.file?.let { Path.of(picker.directory, it) }
                            picker.dispose()
                            if (destination != null) {
                                busy = true
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) { Files.writeString(destination, encodePortableRoutine(SavedRoutine(plan))) }
                                        status = "Routine exported. The client can import it from Training tools on Android."
                                    } catch (error: Exception) {
                                        if (error is kotlinx.coroutines.CancellationException) throw error
                                        status = "Could not export this routine."
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        }) { Text("Export for Android") }
                    }
                }
            }
        }
    }
}
