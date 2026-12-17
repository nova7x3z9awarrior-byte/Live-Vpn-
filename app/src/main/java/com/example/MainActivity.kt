package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainViewModel
import com.example.ui.screens.CountriesScreen
import com.example.ui.screens.ControlsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.PulseGateTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
object OnboardingRoute

@Serializable
object HomeRoute

@Serializable
object CountriesRoute

@Serializable
object ControlsRoute

private data class NavTab(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val darkThemeEnabled by remember(viewModel) {
                viewModel.uiState.map { it.darkThemeEnabled }.distinctUntilChanged()
            }.collectAsStateWithLifecycle(initialValue = true)

            PulseGateTheme(darkTheme = darkThemeEnabled) {
                PulseGateRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun PulseGateRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val countries by viewModel.filteredCountries.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val tileMessage by viewModel.tilePromptMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingConnectAfterPerm by remember { mutableStateOf(false) }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.connect()
        } else {
            pendingConnectAfterPerm = false
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Proceed with VPN preparation regardless of notification grant
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else if (pendingConnectAfterPerm) {
            pendingConnectAfterPerm = false
            viewModel.connect()
        }
    }

    val triggerVpnConnect: () -> Unit = {
        val needsNotifPrompt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

        if (needsNotifPrompt) {
            pendingConnectAfterPerm = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                viewModel.connect()
            }
        }
    }

    LaunchedEffect(tileMessage) {
        val msg = tileMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearTilePromptMessage()
        }
    }

    if (!uiState.setupLoaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val navController = rememberNavController()
    val startDestination: Any = remember(uiState.setupLoaded) {
        if (uiState.hasCompletedSetup) HomeRoute else OnboardingRoute
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isOnOnboarding = currentDestination?.hasRoute<OnboardingRoute>() == true || !uiState.hasCompletedSetup

    val tabs = remember {
        listOf(
            NavTab(
                route = HomeRoute,
                labelRes = R.string.tab_home,
                selectedIcon = Icons.Rounded.Shield,
                unselectedIcon = Icons.Outlined.Shield,
                testTag = "nav_tab_home"
            ),
            NavTab(
                route = CountriesRoute,
                labelRes = R.string.tab_countries,
                selectedIcon = Icons.Rounded.Public,
                unselectedIcon = Icons.Outlined.Public,
                testTag = "nav_tab_countries"
            ),
            NavTab(
                route = ControlsRoute,
                labelRes = R.string.tab_settings,
                selectedIcon = Icons.Rounded.Tune,
                unselectedIcon = Icons.Outlined.Tune,
                testTag = "nav_tab_controls"
            )
        )
    }

    val navigateToTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useNavigationRail = maxWidth >= 600.dp && !isOnOnboarding

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = if (isOnOnboarding) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            bottomBar = {
                if (!isOnOnboarding && !useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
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
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 700.dp)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = startDestination,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable<OnboardingRoute> {
                                OnboardingScreen(
                                    uiState = uiState,
                                    countries = countries,
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onRefresh = viewModel::refreshDirectory,
                                    onCompleteSetup = { code, name, addControlPanelShortcut ->
                                        viewModel.completeInitialSetup(code, name)
                                        viewModel.updateSearchQuery("")
                                        navController.navigate(HomeRoute) {
                                            popUpTo<OnboardingRoute> { inclusive = true }
                                        }
                                        if (addControlPanelShortcut) {
                                            viewModel.requestAddControlPanelTile(context)
                                        }
                                    }
                                )
                            }

                            composable<HomeRoute> {
                                val trafficStats by viewModel.trafficStats.collectAsStateWithLifecycle()
                                HomeScreen(
                                    uiState = uiState,
                                    trafficStats = trafficStats,
                                    onConnectClick = triggerVpnConnect,
                                    onDisconnectClick = viewModel::disconnect,
                                    onSwitchNextClick = viewModel::switchToNextFastest,
                                    onChangeCountryClick = { navigateToTab(CountriesRoute) },
                                    onRefreshDirectory = viewModel::refreshDirectory,
                                    onAddControlPanelTile = {
                                        viewModel.requestAddControlPanelTile(context)
                                    }
                                )
                            }

                            composable<CountriesRoute> {
                                CountriesScreen(
                                    uiState = uiState,
                                    countries = countries,
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onRefresh = viewModel::refreshDirectory,
                                    onSelectCountry = { code, name ->
                                        val prepareIntent = VpnService.prepare(context)
                                        if (prepareIntent == null) {
                                            viewModel.selectCountry(code, name, connectNow = true)
                                            navigateToTab(HomeRoute)
                                        } else {
                                            viewModel.selectCountry(code, name, connectNow = false)
                                            navigateToTab(HomeRoute)
                                            vpnPermissionLauncher.launch(prepareIntent)
                                        }
                                    }
                                )
                            }

                            composable<ControlsRoute> {
                                ControlsScreen(
                                    uiState = uiState,
                                    onAddControlPanelTile = {
                                        viewModel.requestAddControlPanelTile(context)
                                    },
                                    onAutoFailoverChanged = viewModel::setAutoFailoverEnabled,
                                    onStrictProbeChanged = viewModel::setStrictLatencyProbe,
                                    onDarkThemeChanged = viewModel::setDarkThemeEnabled
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
