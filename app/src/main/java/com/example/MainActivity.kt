package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.PropertyFull
import com.example.data.model.UserRole
import com.example.ui.components.OutbrokerBrandWordmark
import com.example.ui.screens.AdminControlCenterScreen
import com.example.ui.screens.AuthGatewayScreen
import com.example.ui.screens.BlueprintExplorerScreen
import com.example.ui.screens.BuyerCompareScreen
import com.example.ui.screens.ForgotResetPasswordScreen
import com.example.ui.screens.MarketplaceDiscoverScreen
import com.example.ui.screens.NotificationsCenterScreen
import com.example.ui.screens.OtpVerificationScreen
import com.example.ui.screens.OwnerLeadsScreen
import com.example.ui.screens.OwnerMyPropertiesScreen
import com.example.ui.screens.OwnerPropertyFormScreen
import com.example.ui.screens.ProfileAndRoleHubScreen
import com.example.ui.screens.PropertyDetailScreen
import com.example.ui.screens.PropertyVerificationScreen
import com.example.ui.screens.SavedFavouritesScreen
import com.example.ui.screens.UserActivityScreen
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CanvasGrey
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OutbrokerRed
import com.example.ui.theme.OutbrokerRedContainer
import com.example.ui.theme.OutbrokerTheme
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.viewmodel.OutbrokerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OutbrokerTheme {
                OutbrokerAppRoot()
            }
        }
    }
}

private data class NavTabItem(val label: String, val icon: ImageVector, val testTag: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutbrokerAppRoot(vm: OutbrokerViewModel = viewModel()) {
    val isDbReady by vm.isDbReady.collectAsStateWithLifecycle()
    val sessionState by vm.activeSessionState.collectAsStateWithLifecycle()
    val currentUser = sessionState.user
    val isDebugAdminSandbox = sessionState.isDebugAdminSandbox
    val emailOtpUiState by vm.emailOtpUiState.collectAsStateWithLifecycle()
    val showEmailOtpScreen by vm.showEmailOtpScreen.collectAsStateWithLifecycle()
    val passwordResetUiState by vm.passwordResetUiState.collectAsStateWithLifecycle()
    val searchFilter by vm.searchFilter.collectAsStateWithLifecycle()
    val publicProperties by vm.publicDiscoveryProperties.collectAsStateWithLifecycle()
    val savedProperties by vm.savedProperties.collectAsStateWithLifecycle()
    val compareIds by vm.comparePropertyIds.collectAsStateWithLifecycle()
    val compareProperties by vm.compareProperties.collectAsStateWithLifecycle()
    val ownerProperties by vm.ownerProperties.collectAsStateWithLifecycle()
    val enquiries by vm.enquiriesWithDetails.collectAsStateWithLifecycle()
    val visits by vm.visitsWithDetails.collectAsStateWithLifecycle()
    val approvalHistory by vm.approvalHistoryList.collectAsStateWithLifecycle()
    val gpsLogs by vm.gpsLogs.collectAsStateWithLifecycle()
    val propertyDocuments by vm.propertyDocuments.collectAsStateWithLifecycle()
    val lastGpsEvaluation by vm.lastGpsEvaluation.collectAsStateWithLifecycle()
    val systemSettings by vm.systemSettings.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val unreadCount by vm.unreadNotificationCount.collectAsStateWithLifecycle()
    val blueprintProgress by vm.blueprintProgressMap.collectAsStateWithLifecycle()
    val backendBaseUrl by vm.backendBaseUrl.collectAsStateWithLifecycle()
    val backendHealthStatus by vm.backendHealthStatus.collectAsStateWithLifecycle()
    val hasBackendToken by vm.hasBackendToken.collectAsStateWithLifecycle()
    val isSyncingBackend by vm.isSyncingBackend.collectAsStateWithLifecycle()
    val activeAdminSection by vm.activeAdminSection.collectAsStateWithLifecycle()
    val adminAnalytics by vm.adminAnalytics.collectAsStateWithLifecycle()
    val allUsers by vm.allUsers.collectAsStateWithLifecycle()
    val adminAllProperties by vm.adminAllProperties.collectAsStateWithLifecycle()
    val locationHistory by vm.locationHistory.collectAsStateWithLifecycle()
    val reportsWithDetails by vm.reportsWithDetails.collectAsStateWithLifecycle()
    val adminActivityLogs by vm.adminActivityLogs.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var selectedTab by rememberSaveable(currentUser?.id, currentUser?.role) { mutableIntStateOf(0) }
    var openPropertyDetailId by rememberSaveable { mutableStateOf<Long?>(null) }
    var verifyPropertyId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var showBlueprintExplorer by rememberSaveable { mutableStateOf(false) }
    var showForgotPassword by rememberSaveable { mutableStateOf(false) }
    var ownerFormVisible by rememberSaveable { mutableStateOf(false) }
    var editingProperty by remember { mutableStateOf<PropertyFull?>(null) }

    if (!isDbReady) {
        Box(
            modifier = Modifier.fillMaxSize().background(PureWhite),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutbrokerBrandWordmark()
                CircularProgressIndicator(color = OutbrokerRed)
            }
        }
        return
    }

    // Fullscreen Interactive 18-Section Blueprint Explorer (Accessible before or after login)
    if (showBlueprintExplorer) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                BlueprintExplorerScreen(
                    progressMap = blueprintProgress,
                    onToggleTask = vm::toggleBlueprintTask,
                    onCopyFeedback = vm::emitMessage,
                    onBack = { showBlueprintExplorer = false }
                )
            }
        }
        return
    }

    // Auth Gateway if no active session, or if a non-sandbox/release Admin session was cached
    val activeUser = currentUser
    val isAllowedDebugAdminSandbox = BuildConfig.DEBUG && isDebugAdminSandbox && activeUser?.roleEnum == UserRole.ADMIN
    if (activeUser != null && activeUser.roleEnum == UserRole.ADMIN && !isAllowedDebugAdminSandbox) {
        LaunchedEffect(activeUser.id) {
            vm.logout()
            vm.emitMessage("Administrator access is only available on the OUTBROKER Admin Web Dashboard.")
        }
        Box(modifier = Modifier.fillMaxSize().background(PureWhite), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = OutbrokerRed)
        }
        return
    }
    if (activeUser == null) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (showForgotPassword) {
                    ForgotResetPasswordScreen(
                        uiState = passwordResetUiState,
                        onRequestCode = vm::requestPasswordResetCode,
                        onConfirmReset = vm::confirmPasswordReset,
                        onBack = {
                            showForgotPassword = false
                            vm.resetPasswordResetState()
                        }
                    )
                } else {
                    AuthGatewayScreen(
                        onLogin = vm::login,
                        onRegister = vm::registerAccount,
                        onOpenForgotPassword = { prefill ->
                            vm.resetPasswordResetState(prefill)
                            showForgotPassword = true
                        },
                        onOpenBlueprint = { showBlueprintExplorer = true },
                        onDevDummyLogin = vm::devDummyLogin,
                        onOpenDebugAdminSandbox = if (BuildConfig.DEBUG) vm::openDebugAdminSandbox else null,
                        backendBaseUrl = backendBaseUrl,
                        backendHealthStatus = backendHealthStatus,
                        onSaveBackendUrl = vm::updateBackendBaseUrl,
                        onCheckBackendHealth = vm::checkBackendHealth
                    )
                }
            }
        }
        return
    }

    if (showEmailOtpScreen) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                OtpVerificationScreen(
                    user = activeUser,
                    uiState = emailOtpUiState,
                    onSendEmailOtp = vm::sendEmailOtp,
                    onVerifyEmailOtp = vm::verifyEmailOtp,
                    onCheckPhoneStatus = vm::checkPhoneVerificationStatus,
                    onBack = vm::closeEmailOtpScreen
                )
            }
        }
        return
    }

    // Secondary Fullscreen Routes (with BackHandler inside each screen)
    if (showNotifications) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                NotificationsCenterScreen(
                    notifications = notifications,
                    onBack = { showNotifications = false },
                    onMarkRead = vm::markNotificationRead,
                    onMarkAllRead = vm::markAllNotificationsRead,
                    onOpenProperty = { propId ->
                        showNotifications = false
                        openPropertyDetailId = propId
                    }
                )
            }
        }
        return
    }

    if (ownerFormVisible && activeUser.roleEnum.canSubmitListings) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                OwnerPropertyFormScreen(
                    editingProperty = editingProperty,
                    ownerId = activeUser.id,
                    onBack = {
                        ownerFormVisible = false
                        editingProperty = null
                    },
                    onSubmitNew = vm::submitProperty,
                    onSubmitEdit = vm::editProperty
                )
            }
        }
        return
    }

    val verifyTarget = verifyPropertyId?.let { id -> ownerProperties.firstOrNull { it.property.id == id } }
    if (verifyTarget != null && activeUser.roleEnum.canSubmitListings) {
        val verificationUiState by vm.verificationUiState.collectAsStateWithLifecycle()
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                PropertyVerificationScreen(
                    propertyFull = verifyTarget,
                    gpsLogs = gpsLogs.filter { it.propertyId == verifyTarget.property.id },
                    uiState = verificationUiState,
                    onBack = {
                        vm.clearLastGpsEvaluation()
                        verifyPropertyId = null
                    },
                    onRefreshStatus = vm::refreshVerificationStatus,
                    onStartCapture = vm::startCameraVerificationFlow,
                    onCancelCapture = vm::cancelCameraCapture,
                    onSubmitCapturedPhoto = vm::submitCapturedLivePhoto
                )
            }
        }
        return
    }

    val detailProperty = openPropertyDetailId?.let { vm.findPropertyById(it) }
    if (detailProperty != null) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                PropertyDetailScreen(
                    propertyFull = detailProperty,
                    viewerRole = activeUser.roleEnum,
                    approvalHistory = approvalHistory.filter { it.propertyId == detailProperty.property.id },
                    onBack = { openPropertyDetailId = null },
                    onToggleFavourite = { vm.toggleFavourite(detailProperty.property.id) },
                    onSendEnquiry = { msg, done -> vm.sendEnquiry(detailProperty.property.id, msg, done) },
                    onScheduleVisit = { date, slot, notes, done -> vm.scheduleVisit(detailProperty.property.id, date, slot, notes, done) },
                    onReportProperty = { cat, details, done -> vm.reportProperty(detailProperty.property.id, cat, details, done) }
                )
            }
        }
        return
    }

    if (isAllowedDebugAdminSandbox) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = CanvasGrey,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = PureWhite),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutbrokerBrandWordmark()
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = OutbrokerRedContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = "ADMIN SANDBOX",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OutbrokerRed,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        },
                        actions = {
                            TextButton(
                                onClick = {
                                    openPropertyDetailId = null
                                    vm.logout()
                                },
                                modifier = Modifier.testTag("admin_sandbox_logout_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Sign Out of Debug Admin Sandbox",
                                    tint = OutbrokerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Sign Out", color = OutbrokerRed, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    )
                    Surface(color = StatusPendingBg, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Science,
                                contentDescription = null,
                                tint = StatusPendingText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "DEBUG EMULATOR SANDBOX • Review submitted photos & tap Approve to publish live",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusPendingText,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    HorizontalDivider(color = BorderHairline)
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                AdminControlCenterScreen(
                    activeSection = activeAdminSection,
                    analytics = adminAnalytics,
                    users = allUsers,
                    allProperties = adminAllProperties,
                    approvalHistory = approvalHistory,
                    gpsLogs = gpsLogs,
                    locationHistory = locationHistory,
                    documents = propertyDocuments,
                    reports = reportsWithDetails,
                    activityLogs = adminActivityLogs,
                    settings = systemSettings,
                    getDuplicateMatches = vm::getDuplicateMatchesFor,
                    onSelectSection = vm::selectAdminSection,
                    onOpenPropertyDetail = { openPropertyDetailId = it },
                    onDecideProperty = { id, status, reason ->
                        vm.debugSandboxDecideProperty(id, status, reason)
                    },
                    onVerifyDocument = vm::debugSandboxVerifyDocument,
                    onToggleUserStatus = vm::adminToggleUserStatus,
                    onResolveReport = vm::adminResolveReport,
                    onUpdateSetting = vm::adminUpdateSetting,
                    onDeleteProperty = vm::debugSandboxDeleteProperty,
                    backendHealthStatus = backendHealthStatus,
                    onTestBackendHealth = vm::checkBackendHealth
                )
            }
        }
        return
    }

    // Role-specific Bottom/Rail Navigation Tabs
    val tabs = remember(activeUser.roleEnum) {
        when (activeUser.roleEnum) {
            UserRole.TENANT -> listOf(
                NavTabItem("Rent", Icons.Filled.Search, "nav_tenant_discover"),
                NavTabItem("Saved", Icons.Filled.Favorite, "nav_tenant_saved"),
                NavTabItem("Activity", Icons.Filled.Forum, "nav_tenant_activity"),
                NavTabItem("Profile", Icons.Filled.Person, "nav_tenant_profile")
            )
            UserRole.BUYER -> listOf(
                NavTabItem("Buy", Icons.Filled.Search, "nav_buyer_discover"),
                NavTabItem("Compare", Icons.Filled.CompareArrows, "nav_buyer_compare"),
                NavTabItem("Saved", Icons.Filled.Favorite, "nav_buyer_saved"),
                NavTabItem("Activity", Icons.Filled.Forum, "nav_buyer_activity"),
                NavTabItem("Profile", Icons.Filled.Person, "nav_buyer_profile")
            )
            UserRole.OWNER, UserRole.SELLER, UserRole.BROKER -> listOf(
                NavTabItem("Listings", Icons.Filled.Apartment, "nav_owner_listings"),
                NavTabItem("Post", Icons.Filled.AddBusiness, "nav_owner_post"),
                NavTabItem("Leads", Icons.Filled.Forum, "nav_owner_leads"),
                NavTabItem("Profile", Icons.Filled.Person, "nav_owner_profile")
            )
            UserRole.ADMIN -> emptyList()
        }
    }
    val safeTab = selectedTab.coerceIn(0, tabs.lastIndex)

    LaunchedEffect(activeUser.id, safeTab) {
        if (safeTab == 0) {
            vm.syncWithBackendQuiet()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = CanvasGrey,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = PureWhite),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutbrokerBrandWordmark()
                                Spacer(Modifier.width(10.dp))
                                Surface(
                                    color = OutbrokerRedContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = activeUser.roleEnum.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OutbrokerRed,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        },
                        actions = {
                            if (BuildConfig.DEBUG) {
                                IconButton(
                                    onClick = { vm.openDebugAdminSandbox() },
                                    modifier = Modifier.testTag("topbar_debug_admin_button")
                                ) {
                                    Icon(
                                        Icons.Filled.VerifiedUser,
                                        contentDescription = "Preview Admin Approval Dashboard",
                                        tint = StatusPendingText
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showBlueprintExplorer = true },
                                modifier = Modifier.testTag("topbar_blueprint_button")
                            ) {
                                Icon(Icons.Filled.Architecture, contentDescription = "Open Blueprint Explorer", tint = OutbrokerRed)
                            }
                            IconButton(
                                onClick = { showNotifications = true },
                                modifier = Modifier.testTag("topbar_notifications_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadCount > 0) {
                                            Badge(containerColor = OutbrokerRed, contentColor = PureWhite) {
                                                Text(unreadCount.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Filled.Notifications, contentDescription = "Notifications", tint = InkSecondary)
                                }
                            }
                        }
                    )
                    HorizontalDivider(color = BorderHairline)
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(color = BorderHairline)
                        NavigationBar(containerColor = PureWhite, tonalElevation = 0.dp) {
                            tabs.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = safeTab == idx,
                                    onClick = {
                                        if (activeUser.roleEnum.canSubmitListings && idx == 1) {
                                            editingProperty = null
                                            ownerFormVisible = true
                                        } else {
                                            selectedTab = idx
                                        }
                                    },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = OutbrokerRed,
                                        selectedTextColor = OutbrokerRed,
                                        indicatorColor = OutbrokerRedContainer,
                                        unselectedIconColor = InkSecondary,
                                        unselectedTextColor = InkSecondary
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail(
                        containerColor = PureWhite,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        tabs.forEachIndexed { idx, tab ->
                            NavigationRailItem(
                                selected = safeTab == idx,
                                onClick = {
                                    if (activeUser.roleEnum.canSubmitListings && idx == 1) {
                                        editingProperty = null
                                        ownerFormVisible = true
                                    } else {
                                        selectedTab = idx
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = OutbrokerRed,
                                    selectedTextColor = OutbrokerRed,
                                    indicatorColor = OutbrokerRedContainer
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 900.dp).fillMaxSize()) {
                        when (activeUser.roleEnum) {
                            UserRole.TENANT -> when (safeTab) {
                                0 -> MarketplaceDiscoverScreen(
                                    role = UserRole.TENANT,
                                    properties = publicProperties,
                                    filter = searchFilter,
                                    comparedIds = emptySet(),
                                    onUpdateFilter = vm::updateSearchFilter,
                                    onResetFilter = vm::resetSearchFilter,
                                    onOpenProperty = { openPropertyDetailId = it },
                                    onToggleFavourite = vm::toggleFavourite,
                                    onToggleCompare = {},
                                    onOpenCompareScreen = {},
                                    onRefresh = vm::syncWithBackend,
                                    isRefreshing = isSyncingBackend
                                )
                                1 -> SavedFavouritesScreen(
                                    savedProperties = savedProperties,
                                    onOpenProperty = { openPropertyDetailId = it },
                                    onToggleFavourite = vm::toggleFavourite
                                )
                                2 -> UserActivityScreen(
                                    userId = activeUser.id,
                                    enquiries = enquiries,
                                    visits = visits,
                                    onOpenProperty = { openPropertyDetailId = it }
                                )
                                else -> ProfileAndRoleHubScreen(
                                    user = activeUser,
                                    backendBaseUrl = backendBaseUrl,
                                    backendHealthStatus = backendHealthStatus,
                                    hasBackendToken = hasBackendToken,
                                    isSyncingBackend = isSyncingBackend,
                                    onSaveBackendUrl = vm::updateBackendBaseUrl,
                                    onCheckBackendHealth = vm::checkBackendHealth,
                                    onSyncBackend = vm::syncWithBackend,
                                    onOpenEmailVerification = vm::openEmailOtpScreen,
                                    onOpenBlueprint = { showBlueprintExplorer = true },
                                    onOpenDebugAdminSandbox = if (BuildConfig.DEBUG) { { vm.openDebugAdminSandbox() } } else null,
                                    onLogout = vm::logout
                                )
                            }

                            UserRole.BUYER -> when (safeTab) {
                                0 -> MarketplaceDiscoverScreen(
                                    role = UserRole.BUYER,
                                    properties = publicProperties,
                                    filter = searchFilter,
                                    comparedIds = compareIds,
                                    onUpdateFilter = vm::updateSearchFilter,
                                    onResetFilter = vm::resetSearchFilter,
                                    onOpenProperty = { openPropertyDetailId = it },
                                    onToggleFavourite = vm::toggleFavourite,
                                    onToggleCompare = vm::toggleCompare,
                                    onOpenCompareScreen = { selectedTab = 1 },
                                    onRefresh = vm::syncWithBackend,
                                    isRefreshing = isSyncingBackend
                                )
                                1 -> BuyerCompareScreen(
                                    comparedProperties = compareProperties,
                                    onRemoveCompare = vm::toggleCompare,
                                    onOpenProperty = { openPropertyDetailId = it }
                                )
                                2 -> SavedFavouritesScreen(
                                    savedProperties = savedProperties,
                                    onOpenProperty = { openPropertyDetailId = it },
                                    onToggleFavourite = vm::toggleFavourite
                                )
                                3 -> UserActivityScreen(
                                    userId = activeUser.id,
                                    enquiries = enquiries,
                                    visits = visits,
                                    onOpenProperty = { openPropertyDetailId = it }
                                )
                                else -> ProfileAndRoleHubScreen(
                                    user = activeUser,
                                    backendBaseUrl = backendBaseUrl,
                                    backendHealthStatus = backendHealthStatus,
                                    hasBackendToken = hasBackendToken,
                                    isSyncingBackend = isSyncingBackend,
                                    onSaveBackendUrl = vm::updateBackendBaseUrl,
                                    onCheckBackendHealth = vm::checkBackendHealth,
                                    onSyncBackend = vm::syncWithBackend,
                                    onOpenEmailVerification = vm::openEmailOtpScreen,
                                    onOpenBlueprint = { showBlueprintExplorer = true },
                                    onOpenDebugAdminSandbox = if (BuildConfig.DEBUG) { { vm.openDebugAdminSandbox() } } else null,
                                    onLogout = vm::logout
                                )
                            }

                            UserRole.OWNER, UserRole.SELLER, UserRole.BROKER -> when (safeTab) {
                                0 -> OwnerMyPropertiesScreen(
                                    properties = ownerProperties,
                                    onAddNew = {
                                        editingProperty = null
                                        ownerFormVisible = true
                                    },
                                    onOpenProperty = { openPropertyDetailId = it },
                                    onEditProperty = { prop ->
                                        editingProperty = prop
                                        ownerFormVisible = true
                                    },
                                    onOpenVerification = {
                                        vm.clearLastGpsEvaluation()
                                        verifyPropertyId = it
                                    },
                                    onDeactivate = { vm.ownerRemoveProperty(it, deletePermanently = false) },
                                    onDelete = { vm.ownerRemoveProperty(it, deletePermanently = true) }
                                )
                                2 -> OwnerLeadsScreen(
                                    ownerId = activeUser.id,
                                    enquiries = enquiries,
                                    visits = visits,
                                    onReplyEnquiry = vm::replyToEnquiry,
                                    onUpdateVisitStatus = vm::updateVisitStatus
                                )
                                else -> ProfileAndRoleHubScreen(
                                    user = activeUser,
                                    backendBaseUrl = backendBaseUrl,
                                    backendHealthStatus = backendHealthStatus,
                                    hasBackendToken = hasBackendToken,
                                    isSyncingBackend = isSyncingBackend,
                                    onSaveBackendUrl = vm::updateBackendBaseUrl,
                                    onCheckBackendHealth = vm::checkBackendHealth,
                                    onSyncBackend = vm::syncWithBackend,
                                    onOpenEmailVerification = vm::openEmailOtpScreen,
                                    onOpenBlueprint = { showBlueprintExplorer = true },
                                    onOpenDebugAdminSandbox = if (BuildConfig.DEBUG) { { vm.openDebugAdminSandbox() } } else null,
                                    onLogout = vm::logout
                                )
                            }

                            UserRole.ADMIN -> Unit
                        }
                    }
                }
            }
        }
    }
}
