package com.mlpt.app

import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    var syncAccess by remember {
        val hosted = parseTrainerSyncCode(System.getenv("MZFIT_TRAINER_CODE").orEmpty())
        val local = parseTrainerSyncCode(System.getenv("MZFIT_TRAINER_TOKEN").orEmpty(), allowLocal = true)
        mutableStateOf(hosted ?: local)
    }
    Window(onCloseRequest = ::exitApplication, title = "MzFit",
        icon = painterResource("mzfit-icon.png"),
        state = rememberWindowState(width = 1280.dp, height = 900.dp)) {
        App(
            storageNotice = "Workout changes reset when MzFit closes. Trainer rosters and assignments are saved.",
            toolsLabel = "Trainer dashboard",
            toolsContent = { training ->
                TrainerDashboard(training.plans, window, syncAccess) { syncAccess = it }
            },
        )
    }
}
