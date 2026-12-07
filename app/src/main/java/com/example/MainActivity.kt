package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AegisTab
import com.example.ui.VpnDashboardViewModel
import com.example.ui.VpnUiEffect
import com.example.ui.screens.SecurityScreen
import com.example.ui.screens.ServerConfigSheet
import com.example.ui.screens.ShieldDashboardScreen
import com.example.ui.screens.UsNodesScreen
import com.example.ui.theme.AegisTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TacticalEmeraldDim
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            AegisTheme {
                AegisUsApp()
            }
        }
    }
}

private data class NavItemSpec(
    val tab: AegisTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AegisUsApp(
    viewModel: VpnDashboardViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val vpnConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onVpnConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Proceed with VPN toggle regardless; VPN tunnel still operates if notifications are declined.
        viewModel.onToggleConnection()
    }

    val confFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = resolveFileName(context, uri) ?: "US_Tunnel.conf"
                    val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader().readText()
                    }.orEmpty()
                    raw to fileName
                }.getOrNull()
            }
            if (loaded != null) {
                viewModel.onImportConfFile(loaded.first, loaded.second)
            } else {
                snackbarHostState.showSnackbar("Unable to read selected configuration file.")
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is VpnUiEffect.RequestSystemConsent -> {
                    vpnConsentLauncher.launch(effect.intent)
                }
                is VpnUiEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
            }
        }
    }

    // Handle system back on secondary tabs by returning to the primary Shield dashboard
    BackHandler(enabled = uiState.selectedTab != AegisTab.SHIELD) {
        viewModel.selectTab(AegisTab.SHIELD)
    }

    val triggerConnectionToggle: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.onToggleConnection()
        }
    }

    val launchConfPicker: () -> Unit = {
        confFileLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
    }

    val navItems = remember {
        listOf(
            NavItemSpec(
                tab = AegisTab.SHIELD,
                labelRes = R.string.nav_shield,
                selectedIcon = Icons.Filled.Shield,
                unselectedIcon = Icons.Outlined.Shield,
                testTag = "nav_shield_tab"
            ),
            NavItemSpec(
                tab = AegisTab.US_NODES,
                labelRes = R.string.nav_nodes,
                selectedIcon = Icons.Filled.Public,
                unselectedIcon = Icons.Outlined.Public,
                testTag = "nav_nodes_tab"
            ),
            NavItemSpec(
                tab = AegisTab.SECURITY,
                labelRes = R.string.nav_security,
                selectedIcon = Icons.Filled.Security,
                unselectedIcon = Icons.Outlined.Security,
                testTag = "nav_security_tab"
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = SlateSurface,
                        tonalElevation = 4.dp
                    ) {
                        navItems.forEach { item ->
                            val selected = uiState.selectedTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                modifier = Modifier.testTag(item.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TacticalEmerald,
                                    selectedTextColor = TacticalEmerald,
                                    indicatorColor = TacticalEmeraldDim,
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
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = SlateSurface
                    ) {
                        navItems.forEach { item ->
                            val selected = uiState.selectedTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                modifier = Modifier.testTag(item.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = TacticalEmerald,
                                    selectedTextColor = TacticalEmerald,
                                    indicatorColor = TacticalEmeraldDim,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                when (uiState.selectedTab) {
                    AegisTab.SHIELD -> ShieldDashboardScreen(
                        uiState = uiState,
                        onToggleConnection = triggerConnectionToggle,
                        onOpenUsNodes = { viewModel.selectTab(AegisTab.US_NODES) },
                        onOpenSecurity = { viewModel.selectTab(AegisTab.SECURITY) },
                        modifier = Modifier.weight(1f)
                    )

                    AegisTab.US_NODES -> UsNodesScreen(
                        uiState = uiState,
                        onSelectFastestUs = viewModel::onSelectFastestUs,
                        onSelectServer = viewModel::onSelectServer,
                        onCityHubClick = viewModel::onCityHubClicked,
                        onClearCityFilter = viewModel::clearCityFilter,
                        onProbeLatency = viewModel::onProbeLatencies,
                        onOpenAddServer = { viewModel.openAddServerSheet() },
                        onOpenEditServer = viewModel::openEditServerSheet,
                        onDeleteServer = viewModel::deleteCustomServer,
                        onTriggerImportConf = launchConfPicker,
                        modifier = Modifier.weight(1f)
                    )

                    AegisTab.SECURITY -> SecurityScreen(
                        uiState = uiState,
                        onToggleAutoReconnect = viewModel::toggleAutoReconnect,
                        onToggleBlockIpv6 = viewModel::toggleBlockIpv6,
                        onSelectUsDns = viewModel::selectPreferredUsDns,
                        onOpenSystemVpnSettings = { viewModel.openSystemVpnSettings(context) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    ServerConfigSheet(
        sheetState = uiState.editorSheet,
        onDismiss = viewModel::dismissEditorSheet,
        onUpdateDraft = viewModel::updateDraft,
        onImportConfClick = launchConfPicker,
        onSave = viewModel::saveServerDraft
    )
}

private fun resolveFileName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }.getOrNull()
}
