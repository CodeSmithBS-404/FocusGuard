package com.focusguard.app.ui.navigation

import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.ui.guard.GuardScreen
import com.focusguard.app.ui.home.HomeScreen
import com.focusguard.app.ui.notes.NotesScreen
import com.focusguard.app.ui.onboarding.OnboardingScreen
import com.focusguard.app.ui.onboarding.OnboardingViewModel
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
    val showBottomBar = currentRoute != null && currentRoute != NavRoute.Onboarding.route

    val startDestination = if (onboardingCompleted) {
        NavRoute.Home.route
    } else {
        NavRoute.Onboarding.route
    }

    LaunchedEffect(pendingDestination, onboardingCompleted) {
        if (!pendingDestination.isNullOrBlank() && onboardingCompleted) {
            val target = when (pendingDestination.lowercase()) {
                "study" -> NavRoute.Study.route
                "notes" -> NavRoute.Notes.route
                "guard" -> NavRoute.Guard.route
                else -> NavRoute.Home.route
            }
            navController.navigate(target) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            onDestinationConsumed()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    bottomNavDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = dest.icon,
                                    contentDescription = dest.label
                                )
                            },
                            label = {
                                Text(
                                    text = dest.label,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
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
            modifier = Modifier.padding(innerPadding)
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
                    onOpenPermissions = {
                        navController.navigate(NavRoute.Onboarding.route)
                    },
                    onNavigateToStudy = {
                        navController.navigate(NavRoute.Study.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToNotes = {
                        navController.navigate(NavRoute.Notes.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(NavRoute.Study.route) {
                StudyScreen(container = container)
            }

            composable(NavRoute.Notes.route) {
                NotesScreen(container = container)
            }

            composable(NavRoute.Guard.route) {
                GuardScreen(
                    container = container,
                    onOpenPermissions = {
                        navController.navigate(NavRoute.Onboarding.route)
                    },
                    extraBottomContent = {
                        com.focusguard.app.ui.guard.TestModeSection(
                            container = container,
                            onOpenPermissions = {
                                navController.navigate(NavRoute.Onboarding.route)
                            }
                        )
                    }
                )
            }
        }
    }
}
