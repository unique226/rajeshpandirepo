package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.service.WakeWordService
import com.example.ui.JarvisViewModel
import com.example.ui.PermissionNeedReason
import com.example.ui.components.PermissionRationaleDialog
import com.example.ui.navigation.JarvisRoutes
import com.example.ui.screens.CommandHistoryScreen
import com.example.ui.screens.JarvisConsoleScreen
import com.example.ui.screens.SettingsPermissionsScreen
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisObsidian
import com.example.ui.theme.JarvisSurface
import com.example.ui.theme.JarvisTheme

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWakeIntent(intent)

        setContent {
            JarvisTheme {
                JarvisAppRoot(
                    viewModel = viewModel,
                    onOpenBatterySettings = { openBatteryOptimizationSettings() },
                    onOpenAppSystemSettings = { openAppDetailsSettings() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeIntent(intent)
    }

    private fun handleWakeIntent(intent: Intent?) {
        if (intent?.action == WakeWordService.ACTION_WAKE_TRIGGERED_UI) {
            val transcript = intent.getStringExtra(WakeWordService.EXTRA_WAKE_TRANSCRIPT).orEmpty()
            if (transcript.isNotBlank()) {
                viewModel.onWakeWordTriggered(transcript)
            }
            intent.action = null
        }
    }

    private fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}

@Composable
fun JarvisAppRoot(
    viewModel: JarvisViewModel,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSystemSettings: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.commandHistory.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: JarvisRoutes.ROUTE_CONSOLE

    var lastRequestedPermission by remember { mutableStateOf("") }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (lastRequestedPermission.isNotBlank()) {
            viewModel.onPermissionResult(lastRequestedPermission, granted)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val pendingPrompt = uiState.pendingPermissionPrompt
    if (pendingPrompt != null) {
        val secondaryLabel = if (pendingPrompt == PermissionNeedReason.CALL_PHONE) "Use Dialer" else null
        val secondaryAction: (() -> Unit)? = if (pendingPrompt == PermissionNeedReason.CALL_PHONE) {
            { viewModel.placeCallViaDialerFallback() }
        } else {
            null
        }
        PermissionRationaleDialog(
            reason = pendingPrompt,
            onGrantClick = {
                if (pendingPrompt.permission.isNotBlank()) {
                    lastRequestedPermission = pendingPrompt.permission
                    permissionLauncher.launch(pendingPrompt.permission)
                } else {
                    viewModel.dismissPermissionPrompt()
                }
            },
            onSecondaryActionClick = secondaryAction,
            secondaryActionLabel = secondaryLabel,
            onDismiss = { viewModel.dismissPermissionPrompt() }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = JarvisObsidian,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(
                containerColor = JarvisSurface,
                windowInsets = WindowInsets.navigationBars
            ) {
                val consoleSelected = currentRoute == JarvisRoutes.ROUTE_CONSOLE
                NavigationBarItem(
                    selected = consoleSelected,
                    onClick = {
                        navController.navigate(JarvisRoutes.ROUTE_CONSOLE) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = if (consoleSelected) Icons.Rounded.GraphicEq else Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.nav_console)
                        )
                    },
                    label = { Text(stringResource(R.string.nav_console)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = JarvisObsidian,
                        selectedTextColor = JarvisCyan,
                        indicatorColor = JarvisCyan,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )

                val historySelected = currentRoute == JarvisRoutes.ROUTE_HISTORY
                NavigationBarItem(
                    selected = historySelected,
                    onClick = {
                        navController.navigate(JarvisRoutes.ROUTE_HISTORY) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = if (historySelected) Icons.Rounded.History else Icons.Outlined.History,
                            contentDescription = stringResource(R.string.nav_history)
                        )
                    },
                    label = { Text(stringResource(R.string.nav_history)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = JarvisObsidian,
                        selectedTextColor = JarvisCyan,
                        indicatorColor = JarvisCyan,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )

                val settingsSelected = currentRoute == JarvisRoutes.ROUTE_SETTINGS
                NavigationBarItem(
                    selected = settingsSelected,
                    onClick = {
                        navController.navigate(JarvisRoutes.ROUTE_SETTINGS) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = if (settingsSelected) Icons.Rounded.Settings else Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.nav_settings)
                        )
                    },
                    label = { Text(stringResource(R.string.nav_settings)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = JarvisObsidian,
                        selectedTextColor = JarvisCyan,
                        indicatorColor = JarvisCyan,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = JarvisRoutes.ROUTE_CONSOLE,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(JarvisRoutes.ROUTE_CONSOLE) {
                JarvisConsoleScreen(
                    state = uiState,
                    onMicClick = { viewModel.onMicOrbTapped() },
                    onSubmitTextCommand = { viewModel.processCommandText(it) },
                    onSelectCandidate = { viewModel.selectCandidateContact(it) },
                    onUpdateSmsBody = { viewModel.updateSmsDraftBody(it) },
                    onDictateSmsBody = { viewModel.startVoiceListening("Dictate SMS message") },
                    onConfirmAction = { viewModel.confirmPendingAction() },
                    onCancelAction = { viewModel.cancelPendingAction() },
                    onToggleWakeStandby = { viewModel.enableWakeWordStandby(it) },
                    onDismissError = { viewModel.dismissError() }
                )
            }

            composable(JarvisRoutes.ROUTE_HISTORY) {
                CommandHistoryScreen(
                    history = history,
                    onReplayCommand = { command ->
                        navController.navigate(JarvisRoutes.ROUTE_CONSOLE) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                        viewModel.processCommandText(command)
                    },
                    onDeleteEntry = { viewModel.deleteHistoryEntry(it) },
                    onClearAll = { viewModel.clearCommandHistory() }
                )
            }

            composable(JarvisRoutes.ROUTE_SETTINGS) {
                SettingsPermissionsScreen(
                    state = uiState,
                    onUpdateAssistantName = { viewModel.updateAssistantName(it) },
                    onToggleWakeWord = { viewModel.enableWakeWordStandby(it) },
                    onToggleDirectCall = { viewModel.setUseDirectCall(it) },
                    onToggleVoiceConfirmation = { viewModel.setVoiceConfirmation(it) },
                    onToggleAutoSpeak = { viewModel.setAutoSpeak(it) },
                    onUpdateSpeechRate = { viewModel.setTtsSpeechRate(it) },
                    onTestVoice = { viewModel.testAssistantVoice() },
                    onRequestPermission = { permission ->
                        if (permission.isNotBlank()) {
                            lastRequestedPermission = permission
                            permissionLauncher.launch(permission)
                        }
                    },
                    onOpenBatterySettings = onOpenBatterySettings,
                    onOpenAppSystemSettings = onOpenAppSystemSettings
                )
            }
        }
    }
}
