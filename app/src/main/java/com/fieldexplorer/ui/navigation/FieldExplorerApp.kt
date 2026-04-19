package com.fieldexplorer.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fieldexplorer.AppContainer
import com.fieldexplorer.LaunchRequest
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.ui.screens.AddReportScreen
import com.fieldexplorer.ui.screens.GalleryScreen
import com.fieldexplorer.ui.screens.MapReportsScreen
import com.fieldexplorer.ui.screens.RecapScreen
import com.fieldexplorer.ui.screens.SettingsScreen

@Composable
fun FieldExplorerApp(
    container: AppContainer,
    launchRequest: LaunchRequest? = null,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    var pendingLaunchRequest by remember(launchRequest?.token) { mutableStateOf(launchRequest) }
    val mainDestinations = listOf(
        BottomDestination(FieldExplorerRoute.Map, "Maps", Icons.Default.Map),
        BottomDestination(FieldExplorerRoute.Gallery, "Galeri", Icons.Default.Collections),
        BottomDestination(FieldExplorerRoute.Add, "Add", Icons.Default.AddCircle),
        BottomDestination(FieldExplorerRoute.Recap, "Rekap", Icons.Default.Summarize),
        BottomDestination(FieldExplorerRoute.Settings, "Settings", Icons.Default.Settings),
    )

    LaunchedEffect(pendingLaunchRequest?.token) {
        val request = pendingLaunchRequest ?: return@LaunchedEffect
        when {
            request.photoKind != null -> {
                navController.navigate("${FieldExplorerRoute.Add.route}?photoKind=${request.photoKind.name}") {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = false
                }
            }
            !request.route.isNullOrBlank() -> {
                navController.navigate(request.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            else -> Unit
        }
        pendingLaunchRequest = null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
            ) {
                NavigationBar(
                    containerColor = Color.Transparent,
                    tonalElevation = 0.dp,
                ) {
                    mainDestinations.forEach { destination ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == destination.route.route ||
                                (destination.route == FieldExplorerRoute.Add && it.route == addRoutePattern)
                        } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = FieldExplorerRoute.Map.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(FieldExplorerRoute.Map.route) {
                val entry = requireNotNull(navController.currentBackStackEntry)
                val selectedPendingReportId by entry.savedStateHandle
                    .getStateFlow<String?>("selected_pending_report_id", null)
                    .collectAsStateWithLifecycle()
                val selectedPendingPhotoKind by entry.savedStateHandle
                    .getStateFlow<String?>("selected_pending_photo_kind", null)
                    .collectAsStateWithLifecycle()
                MapReportsScreen(
                    container = container,
                    selectedPendingReportId = selectedPendingReportId,
                    selectedPendingPhotoKind = selectedPendingPhotoKind
                        ?.let { value -> runCatching { PhotoKind.valueOf(value) }.getOrNull() },
                    onPendingSelectionConsumed = {
                        entry.savedStateHandle["selected_pending_report_id"] = null
                        entry.savedStateHandle["selected_pending_photo_kind"] = null
                    },
                    onOpenGallery = { requestedKind ->
                        navController.navigate("${FieldExplorerRoute.Gallery.route}?selectKind=${requestedKind.name}")
                    },
                    onOpenEdit = { reportId, photoKind ->
                        val photoQuery = photoKind?.let { "&photoKind=${it.name}" }.orEmpty()
                        navController.navigate("${FieldExplorerRoute.Add.route}?reportId=$reportId$photoQuery")
                    },
                )
            }
            composable(
                route = galleryRoutePattern,
                arguments = listOf(
                    navArgument("selectKind") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val selectKind = entry.arguments
                    ?.getString("selectKind")
                    ?.let { value -> runCatching { PhotoKind.valueOf(value) }.getOrNull() }
                GalleryScreen(
                    container = container,
                    selectionPhotoKind = selectKind,
                    onOpenPendingReport = { pendingReportId ->
                        navController.navigate("${FieldExplorerRoute.Add.route}?reportId=$pendingReportId")
                    },
                    onSelectPendingPhoto = { pendingReportId, selectedKind ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            "selected_pending_report_id",
                            pendingReportId,
                        )
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            "selected_pending_photo_kind",
                            selectedKind.name,
                        )
                        navController.popBackStack()
                    },
                )
            }
            composable(
                route = addRoutePattern,
                arguments = listOf(
                    navArgument("reportId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("photoKind") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val reportId = entry.arguments?.getString("reportId")
                val photoKind = entry.arguments
                    ?.getString("photoKind")
                    ?.let { value -> runCatching { PhotoKind.valueOf(value) }.getOrNull() }
                val selectedPendingReportId by entry.savedStateHandle
                    .getStateFlow<String?>("selected_pending_report_id", null)
                    .collectAsStateWithLifecycle()
                val selectedPendingPhotoKind by entry.savedStateHandle
                    .getStateFlow<String?>("selected_pending_photo_kind", null)
                    .collectAsStateWithLifecycle()
                AddReportScreen(
                    container = container,
                    reportId = reportId,
                    initialPhotoKind = photoKind,
                    selectedPendingReportId = selectedPendingReportId,
                    selectedPendingPhotoKind = selectedPendingPhotoKind
                        ?.let { value -> runCatching { PhotoKind.valueOf(value) }.getOrNull() },
                    onPendingSelectionConsumed = {
                        entry.savedStateHandle["selected_pending_report_id"] = null
                        entry.savedStateHandle["selected_pending_photo_kind"] = null
                    },
                    onOpenGallery = { requestedKind ->
                        navController.navigate("${FieldExplorerRoute.Gallery.route}?selectKind=${requestedKind.name}")
                    },
                    onSaved = { wasEdit ->
                        if (wasEdit) {
                            navController.popBackStack()
                        } else {
                            navController.navigate(FieldExplorerRoute.Map.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                )
            }
            composable(FieldExplorerRoute.Settings.route) {
                SettingsScreen(
                    container = container,
                )
            }
            composable(FieldExplorerRoute.Recap.route) {
                val entry = requireNotNull(navController.currentBackStackEntry)
                val selectedPendingReportId by entry.savedStateHandle
                    .getStateFlow<String?>("selected_pending_report_id", null)
                    .collectAsStateWithLifecycle()
                val selectedPendingPhotoKind by entry.savedStateHandle
                    .getStateFlow<String?>("selected_pending_photo_kind", null)
                    .collectAsStateWithLifecycle()
                RecapScreen(
                    container = container,
                    selectedPendingReportId = selectedPendingReportId,
                    selectedPendingPhotoKind = selectedPendingPhotoKind
                        ?.let { value -> runCatching { PhotoKind.valueOf(value) }.getOrNull() },
                    onPendingSelectionConsumed = {
                        entry.savedStateHandle["selected_pending_report_id"] = null
                        entry.savedStateHandle["selected_pending_photo_kind"] = null
                    },
                    onOpenGallery = { requestedKind ->
                        navController.navigate("${FieldExplorerRoute.Gallery.route}?selectKind=${requestedKind.name}")
                    },
                    onOpenEdit = { reportId, photoKind ->
                        val photoQuery = photoKind?.let { "&photoKind=${it.name}" }.orEmpty()
                        navController.navigate("${FieldExplorerRoute.Add.route}?reportId=$reportId$photoQuery")
                    },
                )
            }
        }
    }
}

private data class BottomDestination(
    val route: FieldExplorerRoute,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)
private const val addRoutePattern = "add?reportId={reportId}&photoKind={photoKind}"
private const val galleryRoutePattern = "gallery?selectKind={selectKind}"
