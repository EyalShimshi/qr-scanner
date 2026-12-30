package io.github.eyalshimshi.qrscanner.ui

import androidx.annotation.StringRes
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.eyalshimshi.qrscanner.R
import io.github.eyalshimshi.qrscanner.actions.Launcher
import io.github.eyalshimshi.qrscanner.create.Template
import io.github.eyalshimshi.qrscanner.data.AppSettings
import io.github.eyalshimshi.qrscanner.update.UpdateRules
import io.github.eyalshimshi.qrscanner.ui.components.AppIcons
import io.github.eyalshimshi.qrscanner.ui.components.findActivity
import io.github.eyalshimshi.qrscanner.ui.screens.CrashDialog
import io.github.eyalshimshi.qrscanner.ui.screens.CreateScreen
import io.github.eyalshimshi.qrscanner.ui.screens.DetailScreen
import io.github.eyalshimshi.qrscanner.ui.screens.EditorScreen
import io.github.eyalshimshi.qrscanner.ui.screens.FullScreenCodeView
import io.github.eyalshimshi.qrscanner.ui.screens.HistoryScreen
import io.github.eyalshimshi.qrscanner.ui.screens.LicensesScreen
import io.github.eyalshimshi.qrscanner.ui.screens.PlacePickerScreen
import io.github.eyalshimshi.qrscanner.ui.screens.ResultScreen
import io.github.eyalshimshi.qrscanner.ui.screens.ScanScreen
import io.github.eyalshimshi.qrscanner.ui.screens.SettingsScreen
import io.github.eyalshimshi.qrscanner.ui.theme.LocalAnimationsEnabled
import io.github.eyalshimshi.qrscanner.ui.theme.Motion
import io.github.eyalshimshi.qrscanner.ui.theme.isDarkTheme

private class TopLevelDestination(
    val route: Any,
    val matches: (NavDestination) -> Boolean,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    @StringRes val label: Int,
)

private val TOP_LEVEL = listOf(
    TopLevelDestination(ScanRoute, { it.hasRoute(ScanRoute::class) }, AppIcons.QrCodeScannerOutlined, AppIcons.QrCodeScanner, R.string.nav_scan),
    TopLevelDestination(HistoryRoute, { it.hasRoute(HistoryRoute::class) }, AppIcons.HistoryOutlined, AppIcons.History, R.string.nav_history),
    TopLevelDestination(CreateRoute, { it.hasRoute(CreateRoute::class) }, AppIcons.AddCircleOutline, AppIcons.AddCircle, R.string.nav_create),
)

/**
 * Space the screens leave at their bottom so their content clears the navigation bar (and the
 * system's), which is drawn over them.
 */
val LocalBottomBarPadding = staticCompositionLocalOf { 0.dp }

@Composable
fun QrScannerApp(viewModel: MainViewModel, settings: AppSettings) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val currentTopLevel = TOP_LEVEL.firstOrNull { top -> destination?.hierarchy?.any(top.matches) == true }
    val onScan = destination?.hasRoute(ScanRoute::class) == true
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val showRail = wide && currentTopLevel != null
    val showBar = !wide && currentTopLevel != null
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val result by viewModel.result.collectAsStateWithLifecycle()
    val fullScreen by viewModel.fullScreen.collectAsStateWithLifecycle()
    val crashReport by viewModel.crashReport.collectAsStateWithLifecycle()
    val navRequest by viewModel.navRequest.collectAsStateWithLifecycle()
    val updateState by viewModel.updates.state.collectAsStateWithLifecycle()

    val dark = isDarkTheme(settings)
    val animations = LocalAnimationsEnabled.current
    SystemBarIcons(darkIcons = (!dark && !onScan) || fullScreen != null)

    val density = LocalDensity.current
    var measuredBarHeight by remember { mutableIntStateOf(0) }
    val systemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barHeight: Dp = if (measuredBarHeight > 0) with(density) { measuredBarHeight.toDp() } else NAVIGATION_BAR_HEIGHT + systemBottom
    val bottomPadding = if (showBar) barHeight else systemBottom

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (showRail) {
            NavigationRail {
                TOP_LEVEL.forEach { top ->
                    val selected = top == currentTopLevel
                    NavigationRailItem(
                        selected = selected,
                        onClick = { navController.navigateTopLevel(top) },
                        icon = { Icon(if (selected) top.selectedIcon else top.icon, contentDescription = null) },
                        label = { Text(stringResource(top.label)) },
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            CompositionLocalProvider(LocalBottomBarPadding provides bottomPadding) {
                NavHost(
                    navController = navController,
                    startDestination = ScanRoute,
                    modifier = Modifier.fillMaxSize(),
                    // Navigation's own default is a 700 ms fade.
                    enterTransition = { Motion.enter(animations) },
                    exitTransition = { Motion.exit(animations) },
                ) {
                    composable<ScanRoute> {
                        ScanScreen(
                            viewModel = viewModel,
                            settings = settings,
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            onOpenHistory = { navController.navigateTopLevel(TOP_LEVEL[1]) },
                        )
                    }
                    composable<ResultRoute>(
                        enterTransition = {
                            if (animations) {
                                fadeIn(tween(Motion.ENTER_MS)) + slideInVertically(tween(Motion.ENTER_MS)) { it / RESULT_SLIDE_FRACTION }
                            } else {
                                EnterTransition.None
                            }
                        },
                        popExitTransition = {
                            if (animations) {
                                fadeOut(tween(Motion.EXIT_MS)) + slideOutVertically(tween(Motion.EXIT_MS)) { it / RESULT_SLIDE_FRACTION }
                            } else {
                                ExitTransition.None
                            }
                        },
                    ) { entry ->
                        ResultScreen(viewModel = viewModel, onBack = { navController.popIfTop(entry) })
                    }
                    composable<HistoryRoute> {
                        HistoryScreen(
                            viewModel = viewModel,
                            settings = settings,
                            onOpenDetail = { id -> navController.navigate(DetailRoute(id)) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            onScan = { navController.navigateTopLevel(TOP_LEVEL[0]) },
                        )
                    }
                    composable<CreateRoute> {
                        CreateScreen(
                            onOpenTemplate = { template -> navController.navigate(EditorRoute(template.name)) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            updateWaiting = updateState.unseen,
                        )
                    }
                    composable<SettingsRoute> { entry ->
                        SettingsScreen(
                            viewModel = viewModel,
                            settings = settings,
                            onBack = { navController.popIfTop(entry) },
                            onOpenLicenses = { navController.navigate(LicensesRoute) },
                        )
                    }
                    composable<LicensesRoute> { entry ->
                        LicensesScreen(onBack = { navController.popIfTop(entry) })
                    }
                    composable<DetailRoute> { entry ->
                        val route = entry.toRoute<DetailRoute>()
                        DetailScreen(viewModel = viewModel, id = route.id, onBack = { navController.popIfTop(entry) })
                    }
                    composable<EditorRoute> { entry ->
                        val route = entry.toRoute<EditorRoute>()
                        EditorScreen(
                            viewModel = viewModel,
                            template = Template.fromName(route.template),
                            onBack = { navController.popIfTop(entry) },
                            onOpenMap = { latitude, longitude -> navController.navigate(PlacePickerRoute(latitude, longitude)) },
                        )
                    }
                    composable<PlacePickerRoute> { entry ->
                        PlacePickerScreen(
                            viewModel = viewModel,
                            route = entry.toRoute<PlacePickerRoute>(),
                            settings = settings,
                            onBack = { navController.popIfTop(entry) },
                        )
                    }
                }
            }
            if (showBar) {
                AppNavigationBar(
                    current = currentTopLevel,
                    onSelect = { top -> navController.navigateTopLevel(top) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { measuredBarHeight = it.height },
                )
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomPadding),
            )
        }
    }

    fullScreen?.let { code ->
        FullScreenCodeView(code = code, onClose = viewModel::closeFullScreen)
    }
    crashReport?.let { report ->
        CrashDialog(report = report, onDismiss = viewModel::dismissCrashReport)
    }

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.messages.collect { message ->
            val plural = message.plural
            val text = when {
                plural != null -> context.resources.getQuantityString(plural, message.count, message.count)
                message.args.isEmpty() -> context.getString(message.text)
                else -> context.getString(message.text, *message.args.toTypedArray())
            }
            val outcome = snackbarHostState.showSnackbar(
                message = text,
                actionLabel = message.action?.let { context.getString(it) },
                duration = if (message.action != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (outcome == SnackbarResult.ActionPerformed) message.onAction?.invoke()
        }
    }

    // A newer build is announced once; Settings keeps offering it (SPEC.md D-29).
    val newRelease = updateState.available?.takeIf { updateState.unannounced }
    LaunchedEffect(newRelease?.build) {
        val release = newRelease ?: return@LaunchedEffect
        viewModel.updates.announced(release.build)
        viewModel.showMessage(
            UiMessage(R.string.update_available, listOf(release.versionName), action = R.string.update_now, onAction = {
                Launcher.openInBrowser(context, UpdateRules.downloadUrl(release))
            }),
        )
    }

    // Navigation requests go first: an image shared from another app asks for the Scan screen and can
    // be read before the next frame, and the result screen must open after that navigation, not under it.
    LaunchedEffect(navRequest) {
        val request = navRequest ?: return@LaunchedEffect
        when (request) {
            NavRequest.Scan -> navController.navigateFresh(TOP_LEVEL[0])
            NavRequest.PickImage -> {
                navController.navigateFresh(TOP_LEVEL[0])
                viewModel.requestPickImage()
            }
            NavRequest.History -> navController.navigateFresh(TOP_LEVEL[1])
            NavRequest.Create -> navController.navigateFresh(TOP_LEVEL[2])
            is NavRequest.Editor -> {
                navController.navigateFresh(TOP_LEVEL[2])
                navController.navigate(EditorRoute(request.template.name))
            }
        }
        viewModel.consumeNavRequest()
    }

    // The result screen follows the view model: it opens for each new result, and leaving it (Back) ends
    // that result, which lets the camera start again. Only the live back stack is trusted here, since a
    // navigation request may have just changed it. The shown id isn't saved: ids start over when the app
    // restarts.
    val resultId = result?.id
    val onResultScreen = destination?.hasRoute(ResultRoute::class)
    var shownResultId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(resultId, onResultScreen) {
        val showing = navController.currentDestination?.hasRoute(ResultRoute::class) ?: return@LaunchedEffect
        if (resultId == null) {
            // Ended elsewhere: a shortcut, the tile or another app started something new.
            if (showing) navController.popBackStack()
        } else if (showing) {
            shownResultId = resultId
        } else if (resultId == shownResultId) {
            // Back from the result screen.
            viewModel.closeResult(resultId)
        } else {
            navController.navigate(ResultRoute) { launchSingleTop = true }
        }
    }
}

/** The bottom navigation bar, fading into the content above it (DESIGN-PHILOSOPHY §2.6). */
@Composable
private fun AppNavigationBar(
    current: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = MaterialTheme.colorScheme.surfaceContainer
    NavigationBar(
        modifier = modifier.background(
            Brush.verticalGradient(
                0f to container.copy(alpha = 0f),
                0.3f to container.copy(alpha = 0.94f),
                1f to container,
            ),
        ),
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
    ) {
        TOP_LEVEL.forEach { top ->
            val selected = top == current
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(top) },
                icon = { Icon(if (selected) top.selectedIcon else top.icon, contentDescription = null) },
                label = { Text(stringResource(top.label)) },
            )
        }
    }
}

/** Dark status and navigation bar icons on light screens; light ones over the camera and in dark theme. */
@Composable
private fun SystemBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = darkIcons
        controller.isAppearanceLightNavigationBars = darkIcons
    }
}

private val NAVIGATION_BAR_HEIGHT = 80.dp

/** The result screen slides in from this fraction of its height below. */
private const val RESULT_SLIDE_FRACTION = 12

/** The result screen never becomes part of a tab's saved state: it closes before the tab is left. */
private fun NavHostController.closeResultScreen() {
    if (currentDestination?.hasRoute(ResultRoute::class) == true) popBackStack()
}

/**
 * Closes the screen of [entry] only while it's on top: a second tap on a back arrow, or on *Scan again*,
 * while the screen is already leaving would otherwise close the screen below it too (an empty app).
 */
private fun NavHostController.popIfTop(entry: NavBackStackEntry) {
    if (currentBackStackEntry?.id == entry.id) popBackStack()
}

private fun NavHostController.navigateTopLevel(destination: TopLevelDestination) {
    closeResultScreen()
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Opens a tab at its first screen, as shortcuts, the tile and other apps expect: unlike a tap on the
 * navigation bar, it doesn't bring back the screens that were open there before.
 */
private fun NavHostController.navigateFresh(destination: TopLevelDestination) {
    closeResultScreen()
    clearBackStack(destination.route)
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
    }
}
