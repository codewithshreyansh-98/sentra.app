package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.PreferencesManager
import com.example.data.local.SentraLocalDatabase
import com.example.data.model.ActivationMethod
import com.example.data.model.UiState
import com.example.data.remote.PoliceDiscoveryRepository
import com.example.data.remote.SentraAiRepository
import com.example.data.remote.SentraRepository
import com.example.data.remote.configureAppCheck
import com.example.location.LocationTracker
import com.example.sos.SosEngine
import com.example.ui.ai.SentraAiScreen
import com.example.ui.auth.AuthHelper
import com.example.ui.auth.AuthOnboardingScreen
import com.example.ui.auth.PostAuthOnboardingFlow
import com.example.ui.auth.SentraSplashScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.SentraMainViewModel
import com.example.ui.explore.ExploreScreen
import com.example.ui.history.HistoryScreen
import com.example.ui.profile.ProfileAndSettingsScreen
import com.example.ui.theme.SentraBgPrimary
import com.example.ui.theme.SentraBgSecondary
import com.example.ui.theme.SentraBrightCyan
import com.example.ui.theme.SentraCardBgElevated
import com.example.ui.theme.SentraTextPrimary
import com.example.ui.theme.SentraTextSecondary
import com.example.ui.theme.SentraTheme
import com.example.voice.SentraVoiceAssistantHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

sealed class SentraTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    data object Home : SentraTab("home", "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home")
    data object Explore : SentraTab("explore", "Explore", Icons.Filled.Explore, Icons.Outlined.Explore, "nav_explore")
    data object Ai : SentraTab("sentra_ai", "SENTRA AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai")
    data object History : SentraTab("history", "History", Icons.Filled.History, Icons.Outlined.History, "nav_history")
    data object Profile : SentraTab("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure App Check with launch intent before UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            SentraTheme {
                SentraRootApp()
            }
        }
    }
}

@Composable
fun SentraRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        AuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = {}
        )
    }

    if (showSplash) {
        SentraSplashScreen(onFinished = { showSplash = false })
    } else {
        val user = currentUser
        if (user == null) {
            AuthOnboardingScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        } else {
            key(user.uid) {
                SentraAuthenticatedShell(
                    user = user,
                    onSignOut = {
                        AuthHelper.signOut(credentialManager, scope) {
                            currentUser = null
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SentraAuthenticatedShell(
    user: FirebaseUser,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uid = user.uid

    val databaseId = remember(context) { context.getString(R.string.firestore_database_id) }
    val db = remember(databaseId) { FirebaseFirestore.getInstance(databaseId) }
    val sentraRepo = remember(db) { SentraRepository(db) }
    val locationTracker = remember(context) { LocationTracker(context) }
    val cacheDao = remember(context) { SentraLocalDatabase.getInstance(context).cacheDao() }
    val prefsManager = remember(context) { PreferencesManager(context) }
    val sosEngine = remember(context, locationTracker, cacheDao, sentraRepo, prefsManager) {
        SosEngine(context, locationTracker, cacheDao, sentraRepo, prefsManager)
    }

    val viewModel: SentraMainViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                SentraMainViewModel(
                    currentUserId = uid,
                    defaultDisplayName = user.displayName.orEmpty(),
                    defaultEmail = user.email,
                    defaultPhotoUrl = user.photoUrl?.toString(),
                    sentraRepository = sentraRepo,
                    aiRepository = SentraAiRepository(),
                    policeRepository = PoliceDiscoveryRepository(),
                    locationTracker = locationTracker,
                    sosEngine = sosEngine,
                    cacheDao = cacheDao,
                    preferencesManager = prefsManager,
                    voiceAssistantHelper = SentraVoiceAssistantHelper(app),
                    appContext = app.applicationContext
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val incidents by viewModel.incidentsState.collectAsStateWithLifecycle()
    val checkInsState by viewModel.checkInsState.collectAsStateWithLifecycle()
    val checkInRemaining by viewModel.checkInRemainingSeconds.collectAsStateWithLifecycle()
    val location by viewModel.locationState.collectAsStateWithLifecycle()
    val isLocationRefreshing by viewModel.isLocationRefreshing.collectAsStateWithLifecycle()
    val stationsState by viewModel.policeStationsState.collectAsStateWithLifecycle()
    val localPrefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val voiceGuardStatus by viewModel.voiceGuardStatus.collectAsStateWithLifecycle()
    val voiceCountdown by viewModel.voiceCountdown.collectAsStateWithLifecycle()
    val activeSosPlan by viewModel.activeSosPlan.collectAsStateWithLifecycle()
    val isSosTriggering by viewModel.isSosTriggering.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val aiStreamState by viewModel.aiStreamState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()

    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().background(SentraBgPrimary)
            ) {
                CircularProgressIndicator(color = SentraBrightCyan)
            }
        }

        is UiState.Error -> {
            // If offline on very first launch or profile load error, still allow onboarding or offline shell
            PostAuthOnboardingFlow(
                initialProfile = null,
                defaultName = user.displayName.orEmpty(),
                defaultEmail = user.email,
                defaultPhoto = user.photoUrl?.toString(),
                contacts = contacts,
                onSaveProfile = viewModel::ensureInitialProfile,
                onAddContact = viewModel::saveContact,
                onDeleteContact = viewModel::deleteContact,
                onComplete = viewModel::completeOnboarding
            )
        }

        is UiState.Success -> {
            val profile = pState.data
            if (profile == null || !profile.onboardingCompleted) {
                PostAuthOnboardingFlow(
                    initialProfile = profile,
                    defaultName = user.displayName.orEmpty(),
                    defaultEmail = user.email,
                    defaultPhoto = user.photoUrl?.toString(),
                    contacts = contacts,
                    onSaveProfile = viewModel::ensureInitialProfile,
                    onAddContact = viewModel::saveContact,
                    onDeleteContact = viewModel::deleteContact,
                    onComplete = {
                        viewModel.completeOnboarding()
                        viewModel.refreshLocationAndStationsIfPermitted()
                    }
                )
            } else {
                val tabs = remember {
                    listOf(
                        SentraTab.Home,
                        SentraTab.Explore,
                        SentraTab.Ai,
                        SentraTab.History,
                        SentraTab.Profile
                    )
                }
                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination

                val navigateToTab: (SentraTab) -> Unit = { tab ->
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize().background(SentraBgPrimary)) {
                    val useRail = maxWidth >= 720.dp
                    Scaffold(
                        containerColor = SentraBgPrimary,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar(
                                    containerColor = SentraBgSecondary,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    tabs.forEach { tab ->
                                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateToTab(tab) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = SentraBrightCyan,
                                                selectedTextColor = SentraBrightCyan,
                                                indicatorColor = SentraCardBgElevated,
                                                unselectedIconColor = SentraTextSecondary,
                                                unselectedTextColor = SentraTextSecondary
                                            ),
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
                            if (useRail) {
                                NavigationRail(
                                    containerColor = SentraBgSecondary,
                                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                                ) {
                                    tabs.forEach { tab ->
                                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateToTab(tab) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = SentraBrightCyan,
                                                selectedTextColor = SentraBrightCyan,
                                                indicatorColor = SentraCardBgElevated,
                                                unselectedIconColor = SentraTextSecondary,
                                                unselectedTextColor = SentraTextSecondary
                                            ),
                                            modifier = Modifier.testTag(tab.testTag)
                                        )
                                    }
                                }
                            }

                            NavHost(
                                navController = navController,
                                startDestination = SentraTab.Home.route,
                                modifier = Modifier.weight(1f).fillMaxSize()
                            ) {
                                composable(SentraTab.Home.route) {
                                    DashboardScreen(
                                        profile = profile,
                                        contacts = contacts,
                                        incidents = incidents,
                                        checkInsState = checkInsState,
                                        checkInRemainingSeconds = checkInRemaining,
                                        location = location,
                                        isLocationRefreshing = isLocationRefreshing,
                                        stationsState = stationsState,
                                        localPrefs = localPrefs,
                                        voiceGuardStatus = voiceGuardStatus,
                                        voiceCountdown = voiceCountdown,
                                        activeSosPlan = activeSosPlan,
                                        isSosTriggering = isSosTriggering,
                                        isOnline = isOnline,
                                        sosEngine = sosEngine,
                                        onTriggerSos = { viewModel.triggerSos(ActivationMethod.MANUAL_HOLD) },
                                        onCancelVoiceCountdown = viewModel::cancelVoiceCountdown,
                                        onConfirmVoiceCountdownNow = viewModel::confirmVoiceCountdownNow,
                                        onToggleVoiceGuard = { enable ->
                                            viewModel.toggleVoiceGuardService(
                                                enable = enable,
                                                phrase = localPrefs.voicePhrase,
                                                language = localPrefs.preferredLanguage
                                            )
                                        },
                                        onMarkSmsOpened = viewModel::markSmsComposerOpened,
                                        onMarkShared = viewModel::markShareSheetOpened,
                                        onMarkAttemptAcknowledged = viewModel::markAttemptAcknowledged,
                                        onResolveIncident = viewModel::resolveOrCancelIncident,
                                        onRefreshLocation = viewModel::refreshLocationAndStations,
                                        onStartCheckIn = viewModel::startSafetyCheckIn,
                                        onCompleteCheckIn = viewModel::completeSafetyCheckIn,
                                        onNavigateExplore = { navigateToTab(SentraTab.Explore) },
                                        onNavigateAi = { navigateToTab(SentraTab.Ai) },
                                        onNavigateHistory = { navigateToTab(SentraTab.History) },
                                        onNavigateProfile = { navigateToTab(SentraTab.Profile) },
                                        onShowMessage = viewModel::showMessage
                                    )
                                }

                                composable(SentraTab.Explore.route) {
                                    BackHandler { navigateToTab(SentraTab.Home) }
                                    ExploreScreen(
                                        location = location,
                                        isLocationRefreshing = isLocationRefreshing,
                                        stationsState = stationsState,
                                        activeSosPlan = activeSosPlan,
                                        isOnline = isOnline,
                                        sosEngine = sosEngine,
                                        onRefreshLocation = viewModel::refreshLocationAndStations,
                                        onShowMessage = viewModel::showMessage
                                    )
                                }

                                composable(SentraTab.Ai.route) {
                                    BackHandler { navigateToTab(SentraTab.Home) }
                                    SentraAiScreen(
                                        messages = chatMessages,
                                        streamState = aiStreamState,
                                        spokenResponsesEnabled = localPrefs.aiSpokenResponses,
                                        isOnline = isOnline,
                                        sosEngine = sosEngine,
                                        onSendMessage = viewModel::sendAiMessage,
                                        onVoiceInput = viewModel::listenVoiceForAi,
                                        onToggleSpokenResponses = { enabled ->
                                            viewModel.updateSafetySettings(
                                                voiceSosEnabled = voiceGuardStatus.isServiceActive,
                                                voicePhrase = localPrefs.voicePhrase,
                                                preferredLanguage = localPrefs.preferredLanguage,
                                                customEmergencyMessage = localPrefs.customEmergencyMessage,
                                                checkInReminderMinutes = localPrefs.checkInReminderMinutes,
                                                aiSpokenResponses = enabled,
                                                locationSharingEnabled = localPrefs.locationSharingEnabled
                                            )
                                        },
                                        onQuickSos = {
                                            viewModel.triggerSos(ActivationMethod.MANUAL_HOLD)
                                            navigateToTab(SentraTab.Home)
                                        },
                                        onShowMessage = viewModel::showMessage
                                    )
                                }

                                composable(SentraTab.History.route) {
                                    BackHandler { navigateToTab(SentraTab.Home) }
                                    HistoryScreen(
                                        incidents = incidents,
                                        checkInsState = checkInsState,
                                        observeAttempts = viewModel::observeAttemptsForIncident,
                                        onMarkAttemptAcknowledged = viewModel::markAttemptAcknowledged,
                                        onResolveIncident = viewModel::resolveOrCancelIncident
                                    )
                                }

                                composable(SentraTab.Profile.route) {
                                    BackHandler { navigateToTab(SentraTab.Home) }
                                    ProfileAndSettingsScreen(
                                        profile = profile,
                                        contacts = contacts,
                                        localPrefs = localPrefs,
                                        voiceGuardStatus = voiceGuardStatus,
                                        onSaveProfile = viewModel::ensureInitialProfile,
                                        onUpdateSafetySettings = viewModel::updateSafetySettings,
                                        onToggleVoiceGuard = viewModel::toggleVoiceGuardService,
                                        onTestVoicePhrase = viewModel::testVoicePhrase,
                                        onSaveContact = viewModel::saveContact,
                                        onDeleteContact = viewModel::deleteContact,
                                        onMoveContact = viewModel::moveContactPriority,
                                        onSignOut = onSignOut,
                                        onDeleteAccountAndData = {
                                            scope.launch {
                                                viewModel.deleteAccountAndAllLocalData()
                                                    .onSuccess { onSignOut() }
                                                    .onFailure {
                                                        viewModel.showMessage(
                                                            it.localizedMessage ?: "Failed to delete cloud data."
                                                        )
                                                    }
                                            }
                                        },
                                        onShowMessage = viewModel::showMessage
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
