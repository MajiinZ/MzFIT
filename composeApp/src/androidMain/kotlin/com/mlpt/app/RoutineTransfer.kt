package com.mlpt.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.mlpt.app.storage.RoutineFile
import com.mlpt.data.SavedRoutine
import kotlinx.coroutines.*
import java.util.UUID

@Composable internal fun ImportRoutineButton(enabled: Boolean, onImported: (SavedRoutine) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true; error = null
            try {
                val routine = withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openInputStream(uri)).use { RoutineFile.read(it, UUID.randomUUID().toString()) }
                }
                onImported(routine)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = "Couldn’t open this routine. Choose a MzFit routine JSON file smaller than 256 KB. Your existing routines haven’t changed."
            } finally { busy = false }
        }
    }
    Column {
        OutlinedButton(onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = enabled && !busy) { Text(if (busy) "Opening routine…" else "Import a routine") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable internal fun ExportRoutineButton(routine: SavedRoutine, enabled: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val raw = pending
        pending = null
        if (uri != null && raw != null) scope.launch {
            busy = true; message = null
            try {
                withContext(Dispatchers.IO) { checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use { it.write(raw) } }
                message = "Routine exported. It includes exercise targets and routine notes, but no workout history or schedule."
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message = "Export failed. Retry with another destination; a partial file may need deleting."
            } finally { busy = false }
        }
    }
    Column {
        TextButton(onClick = { pending = RoutineFile.encode(routine); picker.launch("MzFit-routine.json") }, enabled = enabled && !busy) { Text(if (busy) "Exporting…" else "Export routine") }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
