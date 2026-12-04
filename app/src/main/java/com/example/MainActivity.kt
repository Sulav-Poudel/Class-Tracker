package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.remote.attemptAutoSignIn
import com.example.ui.navigation.*
import com.example.ui.screens.*
import com.example.ui.theme.BeiRegisterTheme
import com.example.ui.viewmodel.*
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BeiRegisterTheme {
                BeiAppShell()
            }
        }
    }
}

private data class NavTabItem<T : Any>(
    val route: T,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun BeiAppShell() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val context = LocalContext.current

    // Non-blocking silent credential check on startup (never gates offline usage)
    LaunchedEffect(Unit) {
        val credentialManager = CredentialManager.create(context)
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = this,
            onAuthSuccess = {},
            onUnauthenticated = {}
        )
    }

    val navItems = remember {
        listOf(
            NavTabItem(RouteToday, "Today", Icons.Default.Today, "nav_today"),
            NavTabItem(RouteTimetable, "Timetable", Icons.Default.CalendarMonth, "nav_timetable"),
            NavTabItem(RouteTasks, "Tasks", Icons.AutoMirrored.Filled.Assignment, "nav_tasks"),
            NavTabItem(RouteAnalytics, "Analytics", Icons.Default.Analytics, "nav_analytics"),
            NavTabItem(RouteSettings, "More", Icons.Default.Settings, "nav_settings")
        )
    }

    fun <T : Any> navigateToTab(route: T) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = RouteToday,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    composable<RouteToday> {
                        val vm: TodayViewModel = hiltViewModel()
                        TodayScreen(viewModel = vm)
                    }
                    composable<RouteTimetable> {
                        val vm: TimetableViewModel = hiltViewModel()
                        TimetableScreen(viewModel = vm)
                    }
                    composable<RouteTasks> {
                        val vm: TasksExamsViewModel = hiltViewModel()
                        TasksExamsScreen(viewModel = vm)
                    }
                    composable<RouteAnalytics> {
                        val vm: AnalyticsViewModel = hiltViewModel()
                        AnalyticsScreen(viewModel = vm)
                    }
                    composable<RouteSettings> {
                        val vm: SettingsViewModel = hiltViewModel()
                        SettingsScreen(viewModel = vm)
                    }
                }
            }
        }
    }
}
