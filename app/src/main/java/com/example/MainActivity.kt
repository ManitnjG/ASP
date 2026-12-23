package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ScreenshotMonitor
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.firebase.attemptAutoSignIn
import com.example.core.firebase.onGoogleSignInClicked
import com.example.core.firebase.signOut
import com.example.core.screen.ScreenCaptureService
import com.example.core.security.configureAppCheck
import com.example.ui.MainViewModel
import com.example.ui.components.SafetyConfirmationDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutomationSettingsScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.LiveScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.ScreenControlScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.VoiceSettingsScreen
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FreefallTheme
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val LIVE = "live"
    const val SCREEN = "screen"
    const val TASKS = "tasks"
    const val HUB = "hub"
    const val MODELS = "models"
    const val AUTOMATION = "automation"
    const val VOICE = "voice"
    const val PRIVACY = "privacy"
    const val DIAGNOSTICS = "diagnostics"
}

private data class NavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val primaryTabs = listOf(
    NavTab(Routes.HOME, "Home", Icons.Rounded.Dashboard, "nav_home"),
    NavTab(Routes.LIVE, "Live", Icons.Rounded.GraphicEq, "nav_live"),
    NavTab(Routes.SCREEN, "Screen", Icons.Rounded.ScreenshotMonitor, "nav_screen"),
    NavTab(Routes.TASKS, "Tasks", Icons.Rounded.History, "nav_tasks"),
    NavTab(Routes.HUB, "Hub", Icons.Rounded.AutoAwesome, "nav_hub")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE Compose / ViewModels / AI calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            FreefallTheme {
                FreefallAuthGate()
            }
        }
    }
}

@Composable
private fun FreefallAuthGate() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember(context) {
        if (FirebaseApp.getApps(context).isNotEmpty()) {
            runCatching { Firebase.auth }.getOrNull()
        } else {
            null
        }
    }

    if (auth == null) {
        // Firebase is not bundled in this APK (e.g. CI build without google-services.json).
        // Launch cleanly into Local Studio Mode instead of crashing with IllegalStateException.
        key("local_mode") {
            val app = context.applicationContext as android.app.Application
            val vm: MainViewModel = viewModel(
                key = "local_mode",
                factory = MainViewModel.factory(
                    application = app,
                    userId = "",
                    email = "",
                    displayName = ""
                )
            )
            FreefallApp(
                viewModel = vm,
                onSignOut = {}
            )
        }
        return
    }

    var currentUser by remember(auth) { mutableStateOf(auth.currentUser) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(auth) {
        if (currentUser == null) {
            isSigningIn = true
            attemptAutoSignIn(context, auth)
            isSigningIn = false
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            isLoading = isSigningIn,
            errorMessage = authError,
            onGoogleSignIn = {
                authError = null
                isSigningIn = true
                scope.launch {
                    val result = onGoogleSignInClicked(context, auth)
                    result.onFailure { error ->
                        if (error !is GetCredentialCancellationException) {
                            authError = error.localizedMessage ?: "Sign-in failed. Please try again."
                        }
                    }
                    isSigningIn = false
                }
            }
        )
    } else {
        key(user.uid) {
            val app = context.applicationContext as android.app.Application
            val vm: MainViewModel = viewModel(
                key = user.uid,
                factory = MainViewModel.factory(
                    application = app,
                    userId = user.uid,
                    email = user.email.orEmpty(),
                    displayName = user.displayName.orEmpty()
                )
            )
            FreefallApp(
                viewModel = vm,
                onSignOut = {
                    scope.launch {
                        signOut(context, auth)
                    }
                }
            )
        }
    }
}

@Composable
private fun FreefallApp(
    viewModel: MainViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Routes.HOME

    val pendingConfirmation by viewModel.orchestrator.pendingConfirmation.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.statusBanner.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
        if (granted) viewModel.startVoiceCapture()
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val serviceIntent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(context, serviceIntent)
        }
    }

    val requestMicAndListen = {
        if (micGranted) {
            viewModel.startVoiceCapture()
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val requestScreenCapture = {
        val mgr = context.getSystemService(MediaProjectionManager::class.java)
        mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val navigateTab = { route: String ->
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val selectedTabRoute = when (currentRoute) {
        Routes.MODELS, Routes.AUTOMATION, Routes.VOICE, Routes.PRIVACY, Routes.DIAGNOSTICS -> Routes.HUB
        else -> currentRoute
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = GraphiteSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        primaryTabs.forEach { tab ->
                            val selected = selectedTabRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag(tab.testTag),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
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
                        containerColor = GraphiteSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        primaryTabs.forEach { tab ->
                            val selected = selectedTabRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME
                    ) {
                        composable(Routes.HOME) {
                            HomeScreen(
                                viewModel = viewModel,
                                onRequestMicAndListen = requestMicAndListen,
                                onOpenLive = { navigateTab(Routes.LIVE) },
                                onOpenModels = { navController.navigate(Routes.MODELS) },
                                onOpenScreen = { navigateTab(Routes.SCREEN) },
                                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) }
                            )
                        }
                        composable(Routes.LIVE) {
                            LiveScreen(
                                viewModel = viewModel,
                                onRequestMicAndListen = requestMicAndListen,
                                onOpenModels = { navController.navigate(Routes.MODELS) }
                            )
                        }
                        composable(Routes.SCREEN) {
                            ScreenControlScreen(
                                viewModel = viewModel,
                                onRequestScreenCapture = requestScreenCapture
                            )
                        }
                        composable(Routes.TASKS) {
                            TasksScreen(viewModel = viewModel)
                        }
                        composable(Routes.HUB) {
                            HubScreen(
                                viewModel = viewModel,
                                onOpenModels = { navController.navigate(Routes.MODELS) },
                                onOpenAutomation = { navController.navigate(Routes.AUTOMATION) },
                                onOpenVoice = { navController.navigate(Routes.VOICE) },
                                onOpenPrivacy = { navController.navigate(Routes.PRIVACY) },
                                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) }
                            )
                        }
                        composable(Routes.MODELS) {
                            ModelsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.AUTOMATION) {
                            AutomationSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.VOICE) {
                            VoiceSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.PRIVACY) {
                            PrivacySecurityScreen(
                                viewModel = viewModel,
                                micGranted = micGranted,
                                notificationsGranted = notificationsGranted,
                                onSignOut = onSignOut,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Routes.DIAGNOSTICS) {
                            DiagnosticsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }

    pendingConfirmation?.let { confirmation ->
        SafetyConfirmationDialog(
            confirmation = confirmation,
            onApprove = { viewModel.resolveConfirmation(approved = true) },
            onDecline = { viewModel.resolveConfirmation(approved = false) }
        )
    }
}
