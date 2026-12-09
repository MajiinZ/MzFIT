package com.mlpt.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.mlpt.di.AppContainer
import com.mlpt.feature.training.*
import com.mlpt.navigation.Destination
import com.mlpt.shared.*
import kotlinx.coroutines.launch

@Composable
fun App(
    container: AppContainer = remember { AppContainer() },
    storageNotice: String = "Demo workspace · Changes reset when the app closes.",
    formatCompletedAt: (Long) -> String = { "Saved workout" },
    workoutTools: @Composable () -> Unit = {},
    dashboardContent: (@Composable (TrainingState, () -> Unit, (String) -> Unit) -> Unit)? = null,
    workoutsContent: (@Composable (TrainingState, String, () -> Unit) -> Unit)? = null,
    progressContent: (@Composable (TrainingState) -> Unit)? = null,
    startWorkout: ((String) -> Unit)? = null,
    showBottomNavigation: Boolean = false,
    platformBackHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    bottomContent: @Composable () -> Unit = {},
    toolsLabel: String = Destination.Tools.label,
    toolsContent: @Composable (TrainingState) -> Unit = { Text("Training tools are available in the Android app.") },
    poseContent: @Composable () -> Unit = {
        Text("ML · Pose detection", style = MaterialTheme.typography.headlineLarge)
        Text("Live Google ML Kit pose detection is available in the Android and iOS apps. Open this tab on your phone to use the camera.", color = SecondaryText)
    },
) {
    val repository = container.trainingRepository
    val state by repository.state.collectAsState()
    var destination by rememberSaveable { mutableStateOf(Destination.Home) }
    var workoutFocus by rememberSaveable { mutableStateOf("All") }
    var sidebarExpanded by rememberSaveable { mutableStateOf(true) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    TrainingTheme {
        platformBackHandler(drawer.isOpen || destination != Destination.Home) {
            if (drawer.isOpen) scope.launch { drawer.close() }
            else destination = Destination.Home
        }
        ModalNavigationDrawer(
            drawerState = drawer,
            gesturesEnabled = drawer.isOpen,
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = BrandNavy,
                    drawerContentColor = CardSurface,
                    drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                ) {
                    Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        NavigationHeader("Close navigation menu", close = true) { scope.launch { drawer.close() } }
                        Destination.entries.forEach { item ->
                            MzFitNavigationItem(item, if (item == Destination.Tools) toolsLabel else item.label, destination == item) {
                                destination = item
                                scope.launch { drawer.close() }
                            }
                        }
                    }
                }
            },
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().background(AppBackground).windowInsetsPadding(WindowInsets.safeDrawing)) {
                val wide = maxWidth >= 840.dp
                val showSidebar = wide && sidebarExpanded
                Row(Modifier.fillMaxSize()) {
                    if (showSidebar) {
                        Surface(Modifier.width(216.dp).fillMaxHeight(), color = BrandNavy, contentColor = CardSurface) {
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                NavigationHeader("Hide sidebar") { sidebarExpanded = false }
                                Destination.entries.forEach { item ->
                                    MzFitNavigationItem(item, wideNavigationLabel(item, toolsLabel), destination == item) {
                                        destination = item
                                    }
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        if (!showSidebar) {
                            Surface(color = CardSurface) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FilledTonalIconButton(onClick = {
                                        if (wide) sidebarExpanded = true
                                        else scope.launch { drawer.open() }
                                    }) {
                                        NavigationGlyph(if (wide) "Show sidebar" else "Open navigation menu", close = false)
                                    }
                                    Text("MzFit", Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.titleMedium, color = PerformanceBlue)
                                    Text(if (destination == Destination.Tools) toolsLabel else destination.label,
                                        Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Ink)
                                }
                            }
                            HorizontalDivider(color = Divider)
                        }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        key(destination) {
                            Column(Modifier.widthIn(max = 1120.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(horizontal = if (wide) 40.dp else 20.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                                if (destination == Destination.Privacy) {
                                    PrivacyScreen()
                                } else if (state.isLoading) {
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                    Text("Loading your saved workouts…")
                                } else if (!state.storageReady) {
                                    Text(state.storageError ?: "Workout history is unavailable.", color = MaterialTheme.colorScheme.error)
                                    Button(onClick = repository::retryLoading) { Text("Retry loading") }
                                } else {
                                state.storageError?.let { error ->
                                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) {
                                        Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                }
                                when (destination) {
                                    Destination.Home -> {
                                        val browse = { destination = Destination.Workouts }
                                        val start: (String) -> Unit = { id -> (startWorkout ?: repository::startWorkout)(id); destination = Destination.Workouts }
                                        if (dashboardContent != null) dashboardContent(state, browse, start)
                                        else Dashboard(state, wide, onBrowse = browse, onStart = start)
                                    }
                                    Destination.Workouts -> {
                                        if (workoutsContent != null) workoutsContent(state, workoutFocus) { destination = Destination.MuscleMap }
                                        else Workouts(state, repository, workoutFocus, onExploreMuscles = { destination = Destination.MuscleMap }, tools = workoutTools)
                                    }
                                    Destination.MuscleMap -> MuscleExplorer(onBrowseWorkouts = { bodyPart -> workoutFocus = bodyPart; destination = Destination.Workouts })
                                    Destination.Pose -> poseContent()
                                    Destination.Profile -> {
                                        if (progressContent != null) progressContent(state)
                                        ProfileProgress(state, formatCompletedAt)
                                        Profile(state.profile, repository::updateProfile)
                                    }
                                    Destination.Tools -> toolsContent(state)
                                    Destination.Privacy -> Unit
                                }
                                }
                                Text(storageNotice, color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    bottomContent()
                    if (showBottomNavigation && !wide) NavigationBar(containerColor = CardSurface, tonalElevation = 0.dp) {
                        listOf(Destination.Home to "Today", Destination.Workouts to "Train", Destination.MuscleMap to "Muscles", Destination.Profile to "Progress").forEach { (target, label) ->
                            NavigationBarItem(selected = destination == target, onClick = { destination = target }, icon = { TrainingNavIcon(target) }, label = { Text(label) })
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationHeader(action: String, close: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("MzFit", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = BrandLime)
        IconButton(onClick = onClick, colors = IconButtonDefaults.iconButtonColors(contentColor = CardSurface)) {
            NavigationGlyph(action, close)
        }
    }
    HorizontalDivider(Modifier.padding(bottom = 12.dp), color = CardSurface.copy(alpha = .18f))
}

@Composable
private fun NavigationGlyph(label: String, close: Boolean) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp).semantics { contentDescription = label }) {
        fun line(x1: Int, y1: Int, x2: Int, y2: Int) = drawLine(color,
            Offset(x1.dp.toPx(), y1.dp.toPx()), Offset(x2.dp.toPx(), y2.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        if (close) {
            line(6, 6, 18, 18)
            line(18, 6, 6, 18)
        } else {
            line(4, 6, 20, 6)
            line(4, 12, 20, 12)
            line(4, 18, 20, 18)
        }
    }
}

@Composable
private fun MzFitNavigationItem(item: Destination, label: String, selected: Boolean, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label) }, icon = { TrainingNavIcon(item) }, selected = selected, onClick = onClick,
        modifier = Modifier.padding(vertical = 2.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = BrandLime, selectedTextColor = BrandNavy, selectedIconColor = BrandNavy,
            unselectedContainerColor = BrandNavy, unselectedTextColor = CardSurface, unselectedIconColor = CardSurface,
        ),
    )
}

private fun wideNavigationLabel(destination: Destination, toolsLabel: String): String = when (destination) {
    Destination.Home -> "Today"
    Destination.Workouts -> "Workouts"
    Destination.MuscleMap -> "Muscle map"
    Destination.Pose -> "Pose coaching"
    Destination.Profile -> "Progress"
    Destination.Tools -> if (toolsLabel == Destination.Tools.label) "Tools" else "Trainers"
    Destination.Privacy -> "Privacy"
}
