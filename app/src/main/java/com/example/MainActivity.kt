package com.example

import android.app.PendingIntent
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.components.CastFlameFlashOverlay
import com.example.ui.components.DoomSpeedFlashOverlay
import com.example.ui.components.ToolCutsIntroOverlay
import com.example.ui.components.ToolCutsLogoMark
import com.example.ui.components.themeAmbientBackdrop
import com.example.ui.navigation.AppRoute
import com.example.ui.navigation.TopDestination
import com.example.ui.screens.CastScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.QrScreen
import com.example.ui.screens.ShareScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.TranslateScreen
import com.example.ui.theme.ToolCutsTheme
import com.example.ui.viewmodel.CastViewModel
import com.example.ui.viewmodel.HubViewModel
import com.example.ui.viewmodel.ProSuiteViewModel
import com.example.ui.viewmodel.QrViewModel
import com.example.ui.viewmodel.ShareViewModel
import com.example.ui.viewmodel.ToolsLabViewModel
import com.example.ui.viewmodel.ToolsViewModel
import com.example.ui.viewmodel.TranslateViewModel
import com.example.ui.viewmodel.UltraSuiteViewModel

class MainActivity : ComponentActivity() {
    private val toolsLabViewModel: ToolsLabViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null
    private var nfcPendingIntent: PendingIntent? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcAdapter = runCatching { NfcAdapter.getDefaultAdapter(this) }.getOrNull()
        val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        nfcPendingIntent = runCatching {
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                piFlags
            )
        }.getOrNull()

        handleNfcIntent(intent)

        setContent {
            val hubViewModel: HubViewModel = viewModel()
            val themePreference by hubViewModel.themePreference.collectAsStateWithLifecycle()
            val labState by toolsLabViewModel.uiState.collectAsStateWithLifecycle()
            var showIntro by rememberSaveable { mutableStateOf(true) }
            var lastHandledDoomTrigger by rememberSaveable { mutableIntStateOf(0) }
            var showDoomFlash by rememberSaveable { mutableStateOf(false) }
            var castFlameTrigger by rememberSaveable { mutableIntStateOf(0) }
            var showCastFlameFlash by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(labState.speedTestDoomTrigger) {
                if (labState.speedTestDoomTrigger > lastHandledDoomTrigger) {
                    lastHandledDoomTrigger = labState.speedTestDoomTrigger
                    showDoomFlash = true
                }
            }

            ToolCutsTheme(themePreference = themePreference) {
                Box(modifier = Modifier.fillMaxSize()) {
                    ToolCutsRootApp(
                        hubViewModel = hubViewModel,
                        toolsLabViewModel = toolsLabViewModel,
                        onCastTabClicked = {
                            castFlameTrigger += 1
                            showCastFlameFlash = true
                        }
                    )
                    if (showDoomFlash) {
                        DoomSpeedFlashOverlay(
                            triggerKey = lastHandledDoomTrigger,
                            onFinished = { showDoomFlash = false }
                        )
                    }
                    if (showCastFlameFlash) {
                        CastFlameFlashOverlay(
                            triggerKey = castFlameTrigger,
                            onFinished = { showCastFlameFlash = false }
                        )
                    }
                    if (showIntro) {
                        ToolCutsIntroOverlay(
                            onFinished = { showIntro = false }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val adapter = nfcAdapter
        val pi = nfcPendingIntent
        if (adapter != null && pi != null && runCatching { adapter.isEnabled }.getOrDefault(false)) {
            runCatching { adapter.enableForegroundDispatch(this, pi, null, null) }
        }
        toolsLabViewModel.refreshNfcAvailability()
    }

    override fun onPause() {
        super.onPause()
        runCatching { nfcAdapter?.disableForegroundDispatch(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNfcIntent(intent)
    }

    private fun handleNfcIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action == NfcAdapter.ACTION_TAG_DISCOVERED ||
            action == NfcAdapter.ACTION_NDEF_DISCOVERED ||
            action == NfcAdapter.ACTION_TECH_DISCOVERED
        ) {
            val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            }
            if (tag != null) {
                toolsLabViewModel.onNfcTagDiscovered(tag)
            }
        }
    }
}

@Composable
fun ToolCutsRootApp(
    hubViewModel: HubViewModel,
    castViewModel: CastViewModel = viewModel(),
    qrViewModel: QrViewModel = viewModel(),
    translateViewModel: TranslateViewModel = viewModel(),
    shareViewModel: ShareViewModel = viewModel(),
    toolsViewModel: ToolsViewModel = viewModel(),
    toolsLabViewModel: ToolsLabViewModel = viewModel(),
    proSuiteViewModel: ProSuiteViewModel = viewModel(),
    ultraSuiteViewModel: UltraSuiteViewModel = viewModel(),
    onCastTabClicked: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val selectedTab = when {
        currentDest?.hasRoute<AppRoute.Cast>() == true -> TopDestination.CAST
        currentDest?.hasRoute<AppRoute.Qr>() == true -> TopDestination.QR
        currentDest?.hasRoute<AppRoute.Translate>() == true -> TopDestination.TRANSLATE
        currentDest?.hasRoute<AppRoute.Share>() == true -> TopDestination.SHARE
        currentDest?.hasRoute<AppRoute.Tools>() == true -> TopDestination.TOOLS
        else -> TopDestination.HUB
    }

    fun navigateToTop(dest: TopDestination, translatePrefill: String = "") {
        val route: AppRoute = when (dest) {
            TopDestination.HUB -> AppRoute.Hub
            TopDestination.CAST -> AppRoute.Cast
            TopDestination.QR -> AppRoute.Qr
            TopDestination.TRANSLATE -> AppRoute.Translate(initialText = translatePrefill)
            TopDestination.SHARE -> AppRoute.Share
            TopDestination.TOOLS -> AppRoute.Tools
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = translatePrefill.isBlank()
            }
            launchSingleTop = true
            restoreState = translatePrefill.isBlank()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            ToolCutsLogoMark(
                                size = 38.dp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    ) {
                        TopDestination.entries.forEach { dest ->
                            val selected = selectedTab == dest
                            val iconScale by animateFloatAsState(
                                targetValue = if (selected) 1.18f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "rail_icon_scale_${dest.name}"
                            )
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (dest == TopDestination.CAST) onCastTabClicked()
                                    navigateToTop(dest)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                        modifier = Modifier.scale(iconScale)
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .themeAmbientBackdrop(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        ToolCutsNavHost(
                            navController = navController,
                            hubViewModel = hubViewModel,
                            castViewModel = castViewModel,
                            qrViewModel = qrViewModel,
                            translateViewModel = translateViewModel,
                            shareViewModel = shareViewModel,
                            toolsViewModel = toolsViewModel,
                            toolsLabViewModel = toolsLabViewModel,
                            proSuiteViewModel = proSuiteViewModel,
                            ultraSuiteViewModel = ultraSuiteViewModel,
                            onNavigateTop = { dest, text -> navigateToTop(dest, text) }
                        )
                    }
                }
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TopDestination.entries.forEach { dest ->
                            val selected = selectedTab == dest
                            val iconScale by animateFloatAsState(
                                targetValue = if (selected) 1.18f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "nav_icon_scale_${dest.name}"
                            )
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (dest == TopDestination.CAST) onCastTabClicked()
                                    navigateToTop(dest)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                        modifier = Modifier.scale(iconScale)
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.shortLabel,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .themeAmbientBackdrop()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    ToolCutsNavHost(
                        navController = navController,
                        hubViewModel = hubViewModel,
                        castViewModel = castViewModel,
                        qrViewModel = qrViewModel,
                        translateViewModel = translateViewModel,
                        shareViewModel = shareViewModel,
                        toolsViewModel = toolsViewModel,
                        toolsLabViewModel = toolsLabViewModel,
                        proSuiteViewModel = proSuiteViewModel,
                        ultraSuiteViewModel = ultraSuiteViewModel,
                        onNavigateTop = { dest, text -> navigateToTop(dest, text) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolCutsNavHost(
    navController: androidx.navigation.NavHostController,
    hubViewModel: HubViewModel,
    castViewModel: CastViewModel,
    qrViewModel: QrViewModel,
    translateViewModel: TranslateViewModel,
    shareViewModel: ShareViewModel,
    toolsViewModel: ToolsViewModel,
    toolsLabViewModel: ToolsLabViewModel,
    proSuiteViewModel: ProSuiteViewModel,
    ultraSuiteViewModel: UltraSuiteViewModel,
    onNavigateTop: (TopDestination, String) -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = AppRoute.Hub,
        enterTransition = {
            fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.96f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        },
        exitTransition = {
            fadeOut(animationSpec = tween(150))
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.96f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(150))
        }
    ) {
        composable<AppRoute.Hub> {
            HubScreen(
                viewModel = hubViewModel,
                onNavigate = { dest -> onNavigateTop(dest, "") }
            )
        }
        composable<AppRoute.Cast> {
            CastScreen(viewModel = castViewModel)
        }
        composable<AppRoute.Qr> {
            QrScreen(
                viewModel = qrViewModel,
                onTranslateText = { text -> onNavigateTop(TopDestination.TRANSLATE, text) }
            )
        }
        composable<AppRoute.Translate> { backStackEntry ->
            val args = backStackEntry.toRoute<AppRoute.Translate>()
            TranslateScreen(
                viewModel = translateViewModel,
                initialText = args.initialText
            )
        }
        composable<AppRoute.Share> {
            ShareScreen(viewModel = shareViewModel)
        }
        composable<AppRoute.Tools> {
            ToolsScreen(
                viewModel = toolsViewModel,
                labViewModel = toolsLabViewModel,
                proSuiteViewModel = proSuiteViewModel,
                ultraSuiteViewModel = ultraSuiteViewModel,
                onTranslateText = { text -> onNavigateTop(TopDestination.TRANSLATE, text) }
            )
        }
    }
}
