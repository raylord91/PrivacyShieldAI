package it.privacyshield

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import it.privacyshield.ui.screens.ConfigScreen
import it.privacyshield.ui.screens.HistoryScreen
import it.privacyshield.ui.screens.LockScreen
import it.privacyshield.ui.screens.OnboardingScreen
import it.privacyshield.ui.screens.RulesScreen
import it.privacyshield.ui.screens.WorkspaceScreen
import it.privacyshield.ui.theme.PrivacyShieldTheme
import it.privacyshield.ui.viewmodel.AuthGateState
import it.privacyshield.ui.viewmodel.MainViewModel
import kotlinx.serialization.Serializable

@Serializable object WorkspaceRoute
@Serializable object HistoryRoute
@Serializable object RulesRoute
@Serializable object ConfigRoute

private data class TopTabItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val authState by viewModel.authState.collectAsStateWithLifecycle()
            val lockError by viewModel.lockError.collectAsStateWithLifecycle()
            val workspace by viewModel.workspace.collectAsStateWithLifecycle()
            val sessions by viewModel.sessions.collectAsStateWithLifecycle()
            val rules by viewModel.globalRules.collectAsStateWithLifecycle()
            val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
            val slmStatus by viewModel.slmStatus.collectAsStateWithLifecycle()
            val autoWipeRemaining by viewModel.autoWipeRemainingSeconds.collectAsStateWithLifecycle()

            PrivacyShieldTheme(preferences = preferences) {
                when (authState) {
                    AuthGateState.ONBOARDING -> {
                        OnboardingScreen(
                            onPinCreated = { viewModel.saveInitialPin(it) },
                            onCompleted = { bio, overlay ->
                                viewModel.completeOnboarding(bio, overlay)
                            }
                        )
                    }

                    AuthGateState.LOCKED -> {
                        LockScreen(
                            biometricEnabled = preferences.biometricEnabled,
                            errorMessage = lockError,
                            onVerifyPin = { viewModel.unlockWithPin(it) },
                            onBiometricSuccess = { viewModel.unlockWithBiometricSuccess() },
                            onEmergencyWipe = { viewModel.wipeAllLocalData() }
                        )
                    }

                    AuthGateState.UNLOCKED -> {
                        val navController = rememberNavController()
                        val navBackStackEntry by navController.currentBackStackEntryAsState()
                        val currentDestination = navBackStackEntry?.destination

                        val tabs = listOf(
                            TopTabItem(WorkspaceRoute, R.string.tab_workspace, Icons.Filled.Shield, Icons.Outlined.Shield, "nav_workspace"),
                            TopTabItem(HistoryRoute, R.string.tab_history, Icons.Filled.History, Icons.Outlined.History, "nav_history"),
                            TopTabItem(RulesRoute, R.string.tab_rules, Icons.Filled.Rule, Icons.Outlined.Rule, "nav_rules"),
                            TopTabItem(ConfigRoute, R.string.tab_config, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_config")
                        )

                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            bottomBar = {
                                NavigationBar(windowInsets = WindowInsets.navigationBars) {
                                    tabs.forEach { tab ->
                                        val selected = when (tab.route) {
                                            is WorkspaceRoute -> currentDestination?.hasRoute<WorkspaceRoute>() == true
                                            is HistoryRoute -> currentDestination?.hasRoute<HistoryRoute>() == true
                                            is RulesRoute -> currentDestination?.hasRoute<RulesRoute>() == true
                                            is ConfigRoute -> currentDestination?.hasRoute<ConfigRoute>() == true
                                            else -> false
                                        }
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                navController.navigate(tab.route) {
                                                    popUpTo(navController.graph.findStartDestination().id) {
                                                        saveState = true
                                                    }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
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
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                NavHost(
                                    navController = navController,
                                    startDestination = WorkspaceRoute,
                                    enterTransition = { EnterTransition.None },
                                    exitTransition = { ExitTransition.None }
                                ) {
                                    composable<WorkspaceRoute> {
                                        WorkspaceScreen(
                                            state = workspace,
                                            preferences = preferences,
                                            autoWipeRemaining = autoWipeRemaining,
                                            viewModel = viewModel,
                                            onLockClick = { viewModel.lockNow() }
                                        )
                                    }
                                    composable<HistoryRoute> {
                                        HistoryScreen(
                                            sessions = sessions,
                                            onOpenInWorkspace = { session ->
                                                viewModel.openSessionInWorkspace(session)
                                                navController.navigate(WorkspaceRoute) {
                                                    popUpTo(navController.graph.findStartDestination().id) {
                                                        saveState = true
                                                    }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            onCloneSession = { session ->
                                                viewModel.cloneSessionForFollowUp(session, openInWorkspace = true)
                                                navController.navigate(WorkspaceRoute) {
                                                    popUpTo(navController.graph.findStartDestination().id) {
                                                        saveState = true
                                                    }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            onRenameSession = { id, title -> viewModel.renameSession(id, title) },
                                            onDeleteSession = { viewModel.deleteSession(it) },
                                            onUpdateDictionaryEntry = { session, entry ->
                                                viewModel.updateDictionaryEntry(session, entry)
                                            },
                                            onDeleteDictionaryEntry = { session, entryId ->
                                                viewModel.deleteDictionaryEntry(session, entryId)
                                            }
                                        )
                                    }
                                    composable<RulesRoute> {
                                        RulesScreen(
                                            rules = rules,
                                            preferences = preferences,
                                            slmStatus = slmStatus,
                                            onAddRule = { term, type, cat -> viewModel.addGlobalRule(term, type, cat) },
                                            onDeleteRule = { viewModel.deleteGlobalRule(it) },
                                            onDateShiftingChange = { enabled, days -> viewModel.setDateShifting(enabled, days) },
                                            onCustomCategoriesChange = { viewModel.setCustomCategories(it) },
                                            onRefreshSlm = { viewModel.refreshSlmStatus() }
                                        )
                                    }
                                    composable<ConfigRoute> {
                                        ConfigScreen(
                                            preferences = preferences,
                                            auditLogs = auditLogs,
                                            viewModel = viewModel,
                                            onLockNow = { viewModel.lockNow() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
