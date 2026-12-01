package com.matchday.tracker.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.matchday.tracker.app
import com.matchday.tracker.ui.leagues.LeaguesScreen
import com.matchday.tracker.ui.leagues.StandingsScreen
import com.matchday.tracker.ui.match.MatchScreen
import com.matchday.tracker.ui.matches.LiveScreen
import com.matchday.tracker.ui.matches.MatchesScreen
import com.matchday.tracker.ui.tactics.TacticsScreen
import com.matchday.tracker.ui.theme.Accent
import com.matchday.tracker.ui.theme.AccentInk
import com.matchday.tracker.ui.theme.Bg
import com.matchday.tracker.ui.theme.Muted
import com.matchday.tracker.ui.theme.Surface

private enum class Tab(val route: String, val label: String, val icon: ImageVector, val title: String) {
    MATCHES("matches", "Matches", Icons.Filled.CalendarMonth, "Matches"),
    LIVE("live", "Live", Icons.Filled.Sensors, "Live scores"),
    LEAGUES("leagues", "Leagues", Icons.Filled.EmojiEvents, "Leagues"),
    TACTICS("tactics", "Tactics", Icons.Filled.Dashboard, "Tactics board"),
}

const val TACTICS_ROUTE = "tactics"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNav(nav: NavHostController = rememberNavController()) {
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tab = Tab.entries.firstOrNull { it.route == route }
    val context = LocalContext.current

    fun goTab(t: Tab) = nav.navigate(t.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    val openMatch: (Long) -> Unit = { nav.navigate("match/$it") }
    val openStandings: (String) -> Unit = { nav.navigate("standings/$it") }

    Scaffold(
        containerColor = Bg,
        topBar = {
            if (tab != null && tab != Tab.TACTICS) {
                CenterAlignedTopAppBar(
                    title = { Text(tab.title, fontWeight = FontWeight.ExtraBold) },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Bg),
                )
            }
        },
        bottomBar = {
            if (tab != null) {
                NavigationBar(containerColor = Surface) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == tab,
                            onClick = { goTab(t) },
                            icon = { Icon(t.icon, null, Modifier.size(22.dp)) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AccentInk,
                                indicatorColor = Accent,
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted,
                            ),
                        )
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            NavHost(nav, startDestination = Tab.MATCHES.route) {
                composable(Tab.MATCHES.route) { MatchesScreen(openMatch, openStandings) }
                composable(Tab.LIVE.route) { LiveScreen(openMatch, openStandings) }
                composable(Tab.LEAGUES.route) { LeaguesScreen(openStandings) }
                composable(Tab.TACTICS.route) { TacticsScreen() }
                composable("match/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
                    MatchScreen(
                        id = e.arguments?.getLong("id") ?: 0L,
                        onBack = { nav.popBackStack() },
                        onOpenLineup = { name, sheet, kit ->
                            context.app.pendingLineup.value = context.app.codec.fromTeamSheet(name, sheet, kit)
                            goTab(Tab.TACTICS)
                        },
                    )
                }
                composable("standings/{code}") { e ->
                    StandingsScreen(code = e.arguments?.getString("code") ?: "PL", onBack = { nav.popBackStack() })
                }
            }
        }
    }
}

/** Switch to the tactics tab (used when a share link opens the app). */
fun NavHostController.openTactics() = navigate(TACTICS_ROUTE) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
}
