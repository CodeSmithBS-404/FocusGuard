package com.focusguard.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.ui.graphics.vector.ImageVector

sealed class NavRoute(val route: String) {
    data object Onboarding : NavRoute("onboarding")
    data object Home : NavRoute("home")
    data object Study : NavRoute("study")
    data object Notes : NavRoute("notes")
    data object Guard : NavRoute("guard")
    data object Insights : NavRoute("insights")
    data object Settings : NavRoute("settings")
}

data class BottomNavDestination(
    val route: NavRoute,
    val label: String,
    val icon: ImageVector
)

val bottomNavDestinations = listOf(
    BottomNavDestination(NavRoute.Home, "Home", Icons.Rounded.Home),
    BottomNavDestination(NavRoute.Study, "Study", Icons.Rounded.Timer),
    BottomNavDestination(NavRoute.Notes, "Notes", Icons.Rounded.Description),
    BottomNavDestination(NavRoute.Guard, "Guard", Icons.Rounded.Shield),
    BottomNavDestination(NavRoute.Insights, "Insights", Icons.Rounded.BarChart)
)
