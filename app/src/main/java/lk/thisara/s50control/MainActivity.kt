package lk.thisara.s50control

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import lk.thisara.s50control.ads.Ads
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.rememberAppVisible
import lk.thisara.s50control.ui.GlassBackground
import lk.thisara.s50control.ui.UpdateDialog
import lk.thisara.s50control.ui.screens.AdvancedViewerScreen
import lk.thisara.s50control.ui.screens.BandLockScreen
import lk.thisara.s50control.ui.screens.BandScanScreen
import lk.thisara.s50control.ui.screens.InternetSourceScreen
import lk.thisara.s50control.ui.screens.DataScreen
import lk.thisara.s50control.ui.screens.HomeScreen
import lk.thisara.s50control.ui.screens.LoginScreen
import lk.thisara.s50control.ui.screens.MessagesScreen
import lk.thisara.s50control.ui.screens.MoreScreen
import lk.thisara.s50control.ui.screens.WebPanelScreen
import lk.thisara.s50control.ui.screens.WifiScreen
import lk.thisara.s50control.ui.screens.XrayScreen
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Emerald
import lk.thisara.s50control.ui.theme.S50Theme
import lk.thisara.s50control.ui.theme.Slate
import lk.thisara.s50control.ui.theme.Teal
import lk.thisara.s50control.ui.theme.Violet

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light status-bar icons, since every screen starts with a coloured header.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT))
        // Play build: asks for ad consent where required, then starts AdMob. GitHub build: does nothing.
        Ads.init(this)
        setContent {
            val vm: AppViewModel = viewModel()
            S50Theme(vm.themeMode) {
                if (!vm.loggedIn) LoginScreen(vm) else MainShell(vm)
                if (BuildConfig.SELF_UPDATE) UpdateDialog(vm)
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val color: Color)

private val tabs = listOf(
    Tab("home", "Home", Icons.Outlined.Dashboard, Indigo),
    Tab("bandlock", "Bands", Icons.Outlined.CellTower, Teal),
    Tab("xray", "Xray", Icons.Outlined.Shield, Violet),
    Tab("data", "Data", Icons.Outlined.DataUsage, Emerald),
    Tab("more", "Settings", Icons.Outlined.Settings, Slate),
)

@Composable
private fun MainShell(vm: AppViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val visible = rememberAppVisible()
    LaunchedEffect(visible) { vm.setAppVisible(visible) }
    val toast = vm.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            snackbar.showSnackbar(toast)
            vm.toast = null
        }
    }
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    GlassBackground {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tabs.any { it.route == current }) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                    tabs.forEach { t ->
                        val selected = current == t.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, t.label) },
                            label = { Text(t.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = t.color,
                                selectedTextColor = t.color,
                                indicatorColor = t.color.copy(alpha = 0.14f),
                            ),
                        )
                    }
                }
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(vm) }
            composable("wifi") { WifiScreen(vm, onBack = { nav.popBackStack() }) }
            composable("internet") { InternetSourceScreen(vm, onBack = { nav.popBackStack() }) }
            composable("xray") { XrayScreen(vm) }
            composable("data") { DataScreen(vm) }
            composable("messages") { MessagesScreen(vm, onBack = { nav.popBackStack() }) }
            composable("more") { MoreScreen(vm, nav) }
            composable("advanced") { AdvancedViewerScreen(vm, onBack = { nav.popBackStack() }) }
            composable("web") { WebPanelScreen(vm, onBack = { nav.popBackStack() }) }
            composable("bandlock") { BandLockScreen(vm, onFindBest = { nav.navigate("bandscan") }) }
            composable("bandscan") { BandScanScreen(vm, onBack = { nav.popBackStack() }) }
        }
    }
    }
}

