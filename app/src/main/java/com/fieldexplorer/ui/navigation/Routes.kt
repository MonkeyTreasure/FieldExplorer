package com.fieldexplorer.ui.navigation

sealed class FieldExplorerRoute(val route: String) {
    data object Map : FieldExplorerRoute("map")
    data object Gallery : FieldExplorerRoute("gallery")
    data object Add : FieldExplorerRoute("add")
    data object Recap : FieldExplorerRoute("recap")
    data object Settings : FieldExplorerRoute("settings")
}
