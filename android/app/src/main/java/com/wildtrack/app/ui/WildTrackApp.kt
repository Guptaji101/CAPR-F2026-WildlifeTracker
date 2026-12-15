package com.wildtrack.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wildtrack.app.ui.encyclopedia.EncyclopediaScreen
import com.wildtrack.app.ui.encyclopedia.EncyclopediaViewModel
import com.wildtrack.app.ui.sightings.SightingsScreen
import com.wildtrack.app.ui.sightings.SightingsViewModel
import com.wildtrack.app.ui.species.SpeciesScreen
import com.wildtrack.app.ui.species.SpeciesViewModel

/** The screens of the app and their navigation routes. */
private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    NEARBY("nearby", "Nearby", Icons.Outlined.Explore),
    ENCYCLOPEDIA("encyclopedia", "Encyclopedia", Icons.AutoMirrored.Outlined.MenuBook),
}

private const val SPECIES_ROUTE = "species/{${SpeciesViewModel.SPECIES_KEY_ARG}}"
private fun speciesRoute(key: Long) = "species/$key"

/** The whole app: a bottom bar with two tabs, and the Species Profile on top of them. */
@Composable
fun WildTrackApp(navController: NavHostController = rememberNavController()) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        // The screens draw their own top bars under the status bar, so no insets here
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (currentRoute != SPECIES_ROUTE) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    // One copy of each tab; its screen state is kept when switching
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Tab.NEARBY.route,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        ) {
            composable(Tab.NEARBY.route) {
                SightingsScreen(
                    viewModel = viewModel(factory = SightingsViewModel.Factory),
                    onSightingClick = { navController.navigate(speciesRoute(it)) },
                )
            }
            composable(Tab.ENCYCLOPEDIA.route) {
                EncyclopediaScreen(
                    viewModel = viewModel(factory = EncyclopediaViewModel.Factory),
                    onSpeciesClick = { navController.navigate(speciesRoute(it)) },
                )
            }
            composable(
                route = SPECIES_ROUTE,
                arguments = listOf(navArgument(SpeciesViewModel.SPECIES_KEY_ARG) { type = NavType.LongType }),
            ) {
                SpeciesScreen(
                    viewModel = viewModel(factory = SpeciesViewModel.Factory),
                    onBack = { navController.navigateUp() },
                )
            }
        }
    }
}
