package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.Appointment
import com.example.data.BeautyDevice
import com.example.data.BeautyProduct
import com.example.data.DeviceScheduleLog
import com.example.data.Esthetician
import com.example.data.MemberProfile
import com.example.data.PortalMode
import com.example.data.SalonRepository
import com.example.data.ServiceItem
import com.example.data.UiState
import com.example.ui.AuthScreen
import com.example.ui.SalonViewModel
import com.example.ui.admin.AdminPortalContent
import com.example.ui.client.ClientPortalContent
import com.example.ui.components.StatusFeedbackBanner
import com.example.ui.components.TopPortalBar
import com.example.ui.signOut
import com.example.ui.theme.MyApplicationTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                AppNavigation()
            }
        }
    }
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            SalonWorkspaceScreen(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "爱秀尊享会员"
            )
        }
    }
}

private data class NavDestination(
    val labelRes: Int,
    val icon: ImageVector,
    val tag: String
)

@Composable
fun SalonWorkspaceScreen(
    currentUserId: String,
    userDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SalonViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SalonViewModel(
                    repository = SalonRepository(db),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName
                )
            }
        }
    )

    val portalMode by viewModel.portalMode.collectAsStateWithLifecycle()
    val clientTab by viewModel.clientTabIndex.collectAsStateWithLifecycle()
    val adminTab by viewModel.adminTabIndex.collectAsStateWithLifecycle()
    val preselectedServiceId by viewModel.preselectedServiceId.collectAsStateWithLifecycle()
    val preselectedEstheticianId by viewModel.preselectedEstheticianId.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val servicesState by viewModel.servicesState.collectAsStateWithLifecycle()
    val estheticiansState by viewModel.estheticiansState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val appointmentsState by viewModel.appointmentsState.collectAsStateWithLifecycle()
    val deviceLogsState by viewModel.deviceLogsState.collectAsStateWithLifecycle()

    if (portalMode == PortalMode.ADMIN && adminTab == 0) {
        BackHandler { viewModel.setPortalMode(PortalMode.CLIENT) }
    }

    val services = (servicesState as? UiState.Success<List<ServiceItem>>)?.data ?: emptyList()
    val estheticians = (estheticiansState as? UiState.Success<List<Esthetician>>)?.data ?: emptyList()
    val devices = (devicesState as? UiState.Success<List<BeautyDevice>>)?.data ?: emptyList()
    val products = (productsState as? UiState.Success<List<BeautyProduct>>)?.data ?: emptyList()
    val members = (membersState as? UiState.Success<List<MemberProfile>>)?.data ?: emptyList()
    val appointments = (appointmentsState as? UiState.Success<List<Appointment>>)?.data ?: emptyList()
    val deviceLogs = (deviceLogsState as? UiState.Success<List<DeviceScheduleLog>>)?.data ?: emptyList()

    val alertCount = remember(devices, products) {
        devices.count { it.needsMaintenanceSoon() } +
            products.count { it.isLowStock() || it.isHighShrinkage() }
    }

    val clientNavItems = remember {
        listOf(
            NavDestination(R.string.tab_client_book, Icons.Default.CalendarMonth, "nav_client_book"),
            NavDestination(R.string.tab_client_staff, Icons.Default.FaceRetouchingNatural, "nav_client_staff"),
            NavDestination(R.string.tab_client_member, Icons.Default.CardMembership, "nav_client_member")
        )
    }
    val adminNavItems = remember {
        listOf(
            NavDestination(R.string.tab_admin_overview, Icons.Default.Dashboard, "nav_admin_overview"),
            NavDestination(R.string.tab_admin_devices, Icons.Default.DevicesOther, "nav_admin_devices"),
            NavDestination(R.string.tab_admin_inventory, Icons.Default.Inventory2, "nav_admin_inventory"),
            NavDestination(R.string.tab_admin_members, Icons.Default.Groups, "nav_admin_members")
        )
    }

    val currentNavItems = if (portalMode == PortalMode.CLIENT) clientNavItems else adminNavItems
    val currentTabIndex = if (portalMode == PortalMode.CLIENT) clientTab else adminTab
    val onTabSelected: (Int) -> Unit = { idx ->
        if (portalMode == PortalMode.CLIENT) viewModel.selectClientTab(idx) else viewModel.selectAdminTab(idx)
    }

    val anyError = listOf(
        servicesState, estheticiansState, devicesState, productsState, membersState, appointmentsState
    ).filterIsInstance<UiState.Error>().firstOrNull()

    val isInitialLoading = servicesState is UiState.Loading && services.isEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedScreen = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopPortalBar(
                    portalMode = portalMode,
                    onPortalModeChanged = { viewModel.setPortalMode(it) },
                    alertCount = alertCount,
                    onAlertClicked = {
                        viewModel.setPortalMode(PortalMode.ADMIN)
                        viewModel.selectAdminTab(0)
                    },
                    onResetDemoData = { viewModel.resetDemoData() },
                    onSignOut = {
                        signOut(credentialManager = credentialManager, scope = scope)
                    }
                )
            },
            bottomBar = {
                if (!isExpandedScreen) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        currentNavItems.forEachIndexed { index, item ->
                            NavigationBarItem(
                                selected = currentTabIndex == index,
                                onClick = { onTabSelected(index) },
                                icon = {
                                    Icon(item.icon, contentDescription = stringResource(item.labelRes))
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.tag)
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
                if (isExpandedScreen) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        currentNavItems.forEachIndexed { index, item ->
                            NavigationRailItem(
                                selected = currentTabIndex == index,
                                onClick = { onTabSelected(index) },
                                icon = {
                                    Icon(item.icon, contentDescription = stringResource(item.labelRes))
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.tag)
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
                            .widthIn(max = 900.dp)
                    ) {
                        StatusFeedbackBanner(
                            message = statusBanner ?: anyError?.message,
                            onDismiss = { viewModel.clearBanner() }
                        )

                        if (isInitialLoading) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    Surface(modifier = Modifier.padding(top = 12.dp)) {
                                        Text(
                                            text = "正在连接爱秀云端数据库并同步排期...",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        } else if (portalMode == PortalMode.CLIENT) {
                            ClientPortalContent(
                                tabIndex = clientTab,
                                onSelectTab = { viewModel.selectClientTab(it) },
                                services = services,
                                estheticians = estheticians,
                                devices = devices,
                                products = products,
                                members = members,
                                appointments = appointments,
                                preselectedServiceId = preselectedServiceId,
                                preselectedEstheticianId = preselectedEstheticianId,
                                viewModel = viewModel,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            AdminPortalContent(
                                tabIndex = adminTab,
                                onSelectTab = { viewModel.selectAdminTab(it) },
                                services = services,
                                devices = devices,
                                products = products,
                                members = members,
                                appointments = appointments,
                                deviceLogs = deviceLogs,
                                viewModel = viewModel,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
