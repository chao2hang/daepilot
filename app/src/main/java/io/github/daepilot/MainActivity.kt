package io.github.daepilot

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import io.github.daepilot.core.model.ConnectionPhase
import io.github.daepilot.ui.AppViewModel
import io.github.daepilot.ui.Format
import io.github.daepilot.ui.components.AmbientBackground
import io.github.daepilot.ui.components.ConfirmDialog
import io.github.daepilot.ui.components.ConnectionBanner
import io.github.daepilot.ui.components.RepairDialog
import io.github.daepilot.ui.components.liquidGlassLens
import io.github.daepilot.ui.screens.HomeScreen
import io.github.daepilot.ui.screens.LogsScreen
import io.github.daepilot.ui.screens.NodesScreen
import io.github.daepilot.ui.screens.RoutingScreen
import io.github.daepilot.ui.screens.SettingsScreen
import io.github.daepilot.ui.screens.SubscriptionsScreen
import io.github.daepilot.ui.theme.AmbientMode
import io.github.daepilot.ui.theme.DaePilotTheme
import io.github.daepilot.ui.theme.LocalDaeGlassPalette
import io.github.daepilot.ui.theme.LocalHazeState
import io.github.daepilot.ui.theme.LocalLiquidBlurEnabled

class MainActivity : ComponentActivity() {
    companion object {
        /** Set by the island/notification action that re-reads the exit IP. */
        const val EXTRA_REFRESH_EXIT = "extra_refresh_exit"
    }

    private val viewModel: AppViewModel by viewModels {
        AppViewModel.Factory(application)
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
            DaePilotTheme(
                themeMode = snapshot.settings.themeMode,
                accentColor = snapshot.settings.accentColor,
            ) {
                DaePilotRoot(viewModel)
            }
        }
        requestNotificationPermission()
        viewModel.ensureForegroundService()
    }

    override fun onStart() {
        super.onStart()
        viewModel.onUiStarted()
        intent?.let(::consumeRefreshIntent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeRefreshIntent(intent)
    }

    private fun consumeRefreshIntent(intent: Intent) {
        if (!intent.getBooleanExtra(EXTRA_REFRESH_EXIT, false)) return
        intent.removeExtra(EXTRA_REFRESH_EXIT)
        viewModel.refreshExit()
    }

    override fun onStop() {
        viewModel.onUiStopped()
        super.onStop()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private data class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val tabs = listOf(
    Tab("home", "首页", Icons.Outlined.Home, Icons.Filled.Home),
    Tab("nodes", "节点", Icons.Outlined.Dns, Icons.Filled.Dns),
    Tab("routing", "分流", Icons.AutoMirrored.Outlined.AltRoute, Icons.AutoMirrored.Filled.AltRoute),
    Tab("settings", "设置", Icons.Outlined.Settings, Icons.Filled.Settings),
)

private val tabRoutes = tabs.map { it.route }.toSet()

@Composable
private fun DaePilotRoot(viewModel: AppViewModel) {
    val navController = rememberNavController()
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val compatibility by viewModel.compatibility.collectAsStateWithLifecycle()
    val repair by viewModel.repair.collectAsStateWithLifecycle()
    val certFix by viewModel.certFix.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val upload by viewModel.logUpload.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val bgHazeState = remember { HazeState() }
    val dockHazeState = remember { HazeState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            val result = snackbar.showSnackbar(message.text, message.actionLabel)
            if (result == SnackbarResult.ActionPerformed) viewModel.toggleProxy(true)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val openLogs = {
        navController.navigate("logs") { launchSingleTop = true }
    }
    val ambientMode = when {
        status.running -> AmbientMode.Running
        status.mode == "no-root" || status.mode == "module-missing" -> AmbientMode.Setup
        else -> AmbientMode.Idle
    }

    CompositionLocalProvider(
        LocalHazeState provides bgHazeState,
        LocalLiquidBlurEnabled provides snapshot.settings.liquidBlur,
    ) {
        Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 92.dp),
            )
        },
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .haze(dockHazeState),
            ) {
                AmbientBackground(
                    mode = ambientMode,
                    modifier = Modifier.haze(bgHazeState),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = "home",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                    composable("home") {
                        HomeScreen(
                            viewModel = viewModel,
                            snapshot = snapshot,
                            status = status,
                            busy = busy,
                            compatibility = compatibility,
                            onOpenNodes = { navController.navigateToTab("nodes") },
                            onOpenLogs = openLogs,
                            onOpenSettings = { navController.navigateToTab("settings") },
                        )
                    }
                    composable("subscriptions") {
                        SubscriptionsScreen(
                            viewModel = viewModel,
                            snapshot = snapshot,
                            busy = busy,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable("nodes") {
                        NodesScreen(
                            viewModel = viewModel,
                            snapshot = snapshot,
                            busy = busy,
                            onOpenSubscriptions = {
                                navController.navigate("subscriptions") { launchSingleTop = true }
                            },
                        )
                    }
                    composable("routing") {
                        RoutingScreen(viewModel = viewModel, snapshot = snapshot, busy = busy)
                    }
                    composable("logs") {
                        LogsScreen(
                            viewModel = viewModel,
                            logs = logs,
                            upload = upload,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            viewModel = viewModel,
                            snapshot = snapshot,
                            status = status,
                            compatibility = compatibility,
                            onOpenLogs = openLogs,
                        )
                    }
                    }
                }
            }

            // Off home there is no hero to carry the exit state, so a switch in
            // flight or a failure floats as a dynamic pill below the status bar.
            if (status.running && currentRoute != "home" &&
                (connection.phase == ConnectionPhase.APPLYING ||
                    connection.phase == ConnectionPhase.VERIFYING ||
                    connection.phase == ConnectionPhase.FAILED)
            ) {
                ConnectionBanner(
                    state = connection,
                    running = true,
                    onRefresh = viewModel::refreshExit,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp),
                )
            }

            if (currentRoute in tabRoutes) {
                DaeBottomBar(
                    currentRoute = currentRoute,
                    hazeState = dockHazeState,
                    onNavigate = { navController.navigateToTab(it) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
    }
    }

    RepairDialog(state = repair, onDismiss = viewModel::dismissRepair)
    certFix?.let { request ->
        val expired = Format.rfc3339(request.expiredAt)
        ConfirmDialog(
            title = "节点证书无法校验",
            message = buildString {
                if (expired != null) {
                    append("节点证书已于 $expired 过期。\n\n")
                } else {
                    append("节点证书是自签名或名称不匹配。\n\n")
                }
                append("跳过校验只影响该节点；确认后会重新下发配置并验证出口。")
            },
            confirmLabel = "跳过校验并重连",
            onConfirm = viewModel::applyCertSkipAndRetry,
            onDismiss = viewModel::dismissCertFix,
        )
    }
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun DaeBottomBar(
    currentRoute: String?,
    hazeState: HazeState,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDaeGlassPalette.current
    val blurEnabled = LocalLiquidBlurEnabled.current
    val shape = CircleShape
    val selectedIndex = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    val style = HazeStyle(
        backgroundColor = MaterialTheme.colorScheme.surface,
        tints = listOf(HazeTint(palette.dockTint)),
        blurRadius = 32.dp,
        noiseFactor = 0.03f,
        fallbackTint = HazeTint(palette.fallbackTint),
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 20.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.shadow,
                spotColor = palette.shadow,
            )
            .clip(shape)
            .then(
                if (blurEnabled) {
                    Modifier.hazeChild(hazeState, style)
                } else {
                    Modifier.background(palette.fallbackTint)
                },
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(palette.borderTop, palette.borderMid, palette.borderBottom)),
                shape,
            )
            .padding(5.dp)
            .height(54.dp),
    ) {
        val tabWidth = maxWidth / tabs.size
        val pillOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.74f, stiffness = 380f),
            label = "dockPillOffset",
        )

        // Sliding convex liquid-glass pill behind the active tab.
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .liquidGlassLens(cornerRadius = 27.dp, refraction = 3.dp, rimStrength = 0.12f)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (palette.isDark) 0.14f else 0.78f),
                            Color.White.copy(alpha = if (palette.isDark) 0.05f else 0.48f),
                        ),
                    ),
                )
                .border(
                    0.75.dp,
                    Brush.linearGradient(
                        listOf(
                            palette.borderTop,
                            palette.borderMid,
                            palette.borderBottom,
                        ),
                    ),
                    CircleShape,
                ),
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                DockItem(
                    tab = tab,
                    selected = currentRoute == tab.route,
                    onClick = { onNavigate(tab.route) },
                )
            }
        }
    }
}

@Composable
private fun RowScope.DockItem(
    tab: Tab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val foreground by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "dockItemForeground",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.05f else 0.94f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
        label = "dockIconScale",
    )
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) tab.selectedIcon else tab.icon,
            contentDescription = tab.label,
            tint = foreground,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall,
            color = foreground,
        )
    }
}
