package com.focusguard.app.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.ui.guard.GuardScreen
import com.focusguard.app.ui.home.HomeScreen
import com.focusguard.app.ui.insights.InsightsScreen
import com.focusguard.app.ui.notes.NotesScreen
import com.focusguard.app.ui.onboarding.OnboardingScreen
import com.focusguard.app.ui.onboarding.OnboardingViewModel
import com.focusguard.app.ui.settings.SettingsScreen
import com.focusguard.app.ui.study.StudyScreen

@Composable
fun FocusGuardNavHost(
    container: AppContainer,
    onboardingCompleted: Boolean,
    pendingDestination: String?,
    onDestinationConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute != null &&
        currentRoute != NavRoute.Onboarding.route &&
        currentRoute != NavRoute.Settings.route

    val startDestination = if (onboardingCompleted) NavRoute.Home.route else NavRoute.Onboarding.route
    var showAiPlanner by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    LaunchedEffect(pendingDestination, onboardingCompleted) {
        if (!pendingDestination.isNullOrBlank() && onboardingCompleted) {
            val dest = pendingDestination.lowercase()
            if (dest == "study_start") {
                container.pomodoroTimerManager.selectPreset(25, 5)
                container.pomodoroTimerManager.startOrResume()
            }
            val target = when (dest) {
                "study", "study_start", "focus" -> NavRoute.Study.route
                "notes" -> NavRoute.Notes.route
                "guard" -> NavRoute.Guard.route
                "insights", "insights_today" -> NavRoute.Insights.route
                "settings" -> NavRoute.Settings.route
                else -> NavRoute.Home.route
            }
            navController.navigate(target) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            onDestinationConsumed()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets.safeDrawing,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp
                ) {
                    bottomNavDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route.route ||
                            (dest.route == NavRoute.Study && currentRoute == NavRoute.Notes.route)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(imageVector = dest.icon, contentDescription = dest.label) },
                            label = { Text(text = dest.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .padding(innerPadding)
                .then(Modifier.clipToBounds()),
            enterTransition = { fadeIn(tween(180)) },
            exitTransition = { fadeOut(tween(140)) }
        ) {
            composable(NavRoute.Onboarding.route) {
                val onboardingViewModel: OnboardingViewModel = viewModel(
                    factory = OnboardingViewModel.factory(container.preferencesRepository)
                )
                OnboardingScreen(
                    viewModel = onboardingViewModel,
                    onFinished = {
                        navController.navigate(NavRoute.Home.route) {
                            popUpTo(NavRoute.Onboarding.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(NavRoute.Home.route) {
                HomeScreen(
                    container = container,
                    onOpenPermissions = { navController.navigate(NavRoute.Onboarding.route) },
                    onOpenSettings = { navController.navigate(NavRoute.Settings.route) },
                    onNavigateToStudy = {
                        navController.navigate(NavRoute.Study.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToNotes = {
                        navController.navigate(NavRoute.Notes.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToInsights = {
                        navController.navigate(NavRoute.Insights.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToGuard = {
                        navController.navigate(NavRoute.Guard.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenAiPlanner = { showAiPlanner = true }
                )
            }

            composable(NavRoute.Study.route) {
                StudyScreen(container = container, onOpenAiPlanner = { showAiPlanner = true })
            }
            composable(NavRoute.Notes.route) {
                NotesScreen(container = container, onOpenAiPlanner = { showAiPlanner = true })
            }

            composable(NavRoute.Guard.route) {
                GuardScreen(
                    container = container,
                    onOpenPermissions = { navController.navigate(NavRoute.Onboarding.route) },
                    onOpenSettings = { navController.navigate(NavRoute.Settings.route) }
                )
            }

            composable(NavRoute.Insights.route) { InsightsScreen(container = container) }

            composable(NavRoute.Settings.route) {
                SettingsScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenPermissions = { navController.navigate(NavRoute.Onboarding.route) }
                )
            }
        }
    }

    if (showAiPlanner) {
        com.focusguard.app.ui.ai.AiPlannerSheet(
            container = container,
            onDismiss = { showAiPlanner = false },
            onNavigateToDestination = { tab ->
                val target = when (tab) {
                    "notes" -> NavRoute.Notes.route
                    "guard" -> NavRoute.Guard.route
                    "insights" -> NavRoute.Insights.route
                    else -> NavRoute.Study.route
                }
                navController.navigate(target) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        )
    }
}
