package lk.thisara.s50control

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.screens.AdvancedViewerScreen
import lk.thisara.s50control.ui.screens.HomeScreen
import lk.thisara.s50control.ui.screens.LoginScreen
import lk.thisara.s50control.ui.screens.MessagesScreen
import lk.thisara.s50control.ui.screens.MoreScreen
import lk.thisara.s50control.ui.screens.WebPanelScreen
import lk.thisara.s50control.ui.screens.WifiScreen
import lk.thisara.s50control.ui.screens.XrayScreen
import lk.thisara.s50control.ui.theme.S50Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            S50Theme {
                val vm: AppViewModel = viewModel()
                if (!vm.loggedIn) LoginScreen(vm) else MainShell(vm)
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Default.Home),
    Tab("wifi", "Wi-Fi", Icons.Default.Wifi),
    Tab("xray", "Xray", Icons.Default.VpnLock),
    Tab("messages", "SMS/USSD", Icons.Default.Sms),
    Tab("more", "More", Icons.Default.Menu),
)

@Composable
private fun MainShell(vm: AppViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val toast = vm.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            snackbar.showSnackbar(toast)
            vm.toast = null
        }
    }
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tabs.any { it.route == current }) {
                NavigationBar {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = current == t.route,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, t.label) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(vm) }
            composable("wifi") { WifiScreen(vm) }
            composable("xray") { XrayScreen(vm) }
            composable("messages") { MessagesScreen(vm) }
            composable("more") { MoreScreen(vm, nav) }
            composable("advanced") { AdvancedViewerScreen(vm, onBack = { nav.popBackStack() }) }
            composable("web") { WebPanelScreen(vm, onBack = { nav.popBackStack() }) }
        }
    }
}
