package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.example.data.demo.DemoErpSandbox
import com.example.data.remote.ErpBaseRepository
import com.example.data.remote.ErpFinanceRepository
import com.example.data.remote.ErpTradeRepository
import com.example.data.remote.FirebaseSessionStatus
import com.example.data.remote.authStateFlow
import com.example.data.remote.finalizeAccountSignOutAndClearCredentials
import com.example.data.remote.onGoogleSignInClicked
import com.example.data.remote.reauthenticateWithGoogle
import com.example.data.remote.signOutUser
import com.example.data.remote.verifyFirebaseUserStillValid
import com.example.data.update.AppUpdateController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.domain.AppLanguage
import com.example.domain.ErpStrings
import com.example.domain.UserRole
import com.example.ui.components.AppUpdateDialog
import com.example.ui.screens.AccountingScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.PurchaseScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShopCreationScreen
import com.example.ui.screens.UserAccessScreen
import com.example.ui.state.ErpViewModel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SmartShopErpTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppRoot()
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val updateController = remember(context) { AppUpdateController(context.applicationContext) }
    val rootUpdateState by updateController.uiState.collectAsStateWithLifecycle()
    val rootShowUpdateDialog by updateController.showDialog.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        delay(1_200L)
        updateController.checkForUpdates(scope, manual = false)
    }

    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    var isDemoMode by remember { mutableStateOf(false) }
    var isLoadingDemo by remember { mutableStateOf(false) }
    var preloadedDemoSandbox by remember { mutableStateOf<DemoErpSandbox?>(null) }
    var demoSessionNonce by remember { mutableIntStateOf(0) }
    var liveSessionNonce by remember { mutableIntStateOf(0) }
    var skipAutoSignIn by remember { mutableStateOf(false) }
    var authNoticeMessage by remember { mutableStateOf<String?>(null) }
    var authNoticeIsSuccess by remember { mutableStateOf(false) }
    var isSelfDeletingAccount by remember { mutableStateOf(false) }
    var lastExplicitSignInMs by remember { mutableStateOf(0L) }
    var hadSignedOutSinceLaunch by remember { mutableStateOf(auth.currentUser == null) }

    fun triggerFirebaseAccountValidation() {
        if (isSelfDeletingAccount) return
        // Avoid racing ON_RESUME immediately after the Google Sign-In sheet finishes
        if (System.currentTimeMillis() - lastExplicitSignInMs < 10_000L) return
        val activeUser = auth.currentUser ?: return
        val checkedUid = activeUser.uid
        scope.launch {
            if (!isSelfDeletingAccount &&
                verifyFirebaseUserStillValid(activeUser) == FirebaseSessionStatus.REVOKED_OR_DELETED &&
                auth.currentUser?.uid == checkedUid
            ) {
                skipAutoSignIn = true
                liveSessionNonce += 1
                authNoticeIsSuccess = false
                authNoticeMessage = "This account was deleted or disabled in Firebase. Please sign in with a valid account."
                signOutUser(credentialManager, scope)
            }
        }
    }

    LaunchedEffect(user?.uid, liveSessionNonce) {
        if (user == null) {
            hadSignedOutSinceLaunch = true
        } else {
            val sessionUid = user.uid
            isDemoMode = false
            isSelfDeletingAccount = false
            authNoticeMessage = null
            authNoticeIsSuccess = false
            // If user just signed in during this app session (null -> user), give a 10s grace window
            // before the first background reload check; if cached from cold start, verify immediately.
            if (hadSignedOutSinceLaunch || (System.currentTimeMillis() - lastExplicitSignInMs) in 0L..9_999L) {
                lastExplicitSignInMs = System.currentTimeMillis()
                hadSignedOutSinceLaunch = false
                delay(10_000L)
            }
            // Server-side check + gentle 30s background check while foregrounded
            while (true) {
                val activeUser = auth.currentUser
                if (activeUser == null || activeUser.uid != sessionUid) break
                if (!isSelfDeletingAccount &&
                    verifyFirebaseUserStillValid(activeUser) == FirebaseSessionStatus.REVOKED_OR_DELETED &&
                    auth.currentUser?.uid == sessionUid
                ) {
                    skipAutoSignIn = true
                    liveSessionNonce += 1
                    authNoticeIsSuccess = false
                    authNoticeMessage = "This account was deleted or disabled in Firebase. Please sign in with a valid account."
                    signOutUser(credentialManager, scope)
                    break
                }
                delay(30_000L)
            }
        }
    }

    DisposableEffect(lifecycleOwner, user?.uid, liveSessionNonce) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updateController.onAppResumed(context)
                if (auth.currentUser != null && !isSelfDeletingAccount) {
                    triggerFirebaseAccountValidation()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (user == null && !isDemoMode) {
        SmartShopErpTheme(darkTheme = false) {
            AuthScreen(
                onAuthSuccess = {
                    lastExplicitSignInMs = System.currentTimeMillis()
                    isDemoMode = false
                    isLoadingDemo = false
                    preloadedDemoSandbox = null
                    skipAutoSignIn = false
                    authNoticeMessage = null
                    authNoticeIsSuccess = false
                },
                onExploreDemo = {
                    if (!isLoadingDemo) {
                        isLoadingDemo = true
                        authNoticeMessage = null
                        authNoticeIsSuccess = false
                        scope.launch {
                            try {
                                val sandbox = withContext(Dispatchers.Default) {
                                    DemoErpSandbox()
                                }
                                preloadedDemoSandbox = sandbox
                                demoSessionNonce += 1
                                isDemoMode = true
                            } catch (e: Exception) {
                                authNoticeIsSuccess = false
                                authNoticeMessage = e.localizedMessage ?: "Failed to start Demo Mode. Please try again."
                            } finally {
                                isLoadingDemo = false
                            }
                        }
                    }
                },
                isDemoLoading = isLoadingDemo,
                allowAutoSignIn = !skipAutoSignIn,
                noticeMessage = authNoticeMessage,
                noticeIsSuccess = authNoticeIsSuccess
            )
            if (rootShowUpdateDialog) {
                AppUpdateDialog(
                    lang = AppLanguage.EN,
                    state = rootUpdateState,
                    onUpdateNow = { release -> updateController.startDownload(scope, context, release) },
                    onLater = updateController::dismissForSession,
                    onCancelDownload = updateController::cancelDownload,
                    onOpenPermissionSettings = { updateController.openInstallPermissionSettings(context) },
                    onInstallApk = { apk -> updateController.launchApkInstaller(context, apk) },
                    onRetryCheck = { updateController.checkForUpdates(scope, manual = true) },
                    onClose = updateController::closeDialog
                )
            }
        }
    } else if (user == null && isDemoMode) {
        val demoKey = "demo_local_session_$demoSessionNonce"
        key(demoKey) {
            AuthenticatedErpShell(
                currentUserId = "demo_local_user",
                isDemoMode = true,
                sessionKey = demoKey,
                preloadedDemoSandbox = preloadedDemoSandbox,
                updateController = updateController,
                onExitDemo = {
                    skipAutoSignIn = true
                    preloadedDemoSandbox = null
                    isDemoMode = false
                },
                onSignedOut = {
                    skipAutoSignIn = true
                    preloadedDemoSandbox = null
                    isDemoMode = false
                }
            )
        }
    } else if (user != null) {
        val uid = user.uid
        val liveKey = "live_${uid}_$liveSessionNonce"
        key(liveKey) {
            AuthenticatedErpShell(
                currentUserId = uid,
                isDemoMode = false,
                sessionKey = liveKey,
                updateController = updateController,
                onExitDemo = {},
                onSignedOut = {
                    skipAutoSignIn = true
                    liveSessionNonce += 1
                },
                onRequestAuthRevalidation = { triggerFirebaseAccountValidation() },
                onWorkspaceDeletedExternally = {
                    if (!isSelfDeletingAccount) {
                        skipAutoSignIn = true
                        liveSessionNonce += 1
                        authNoticeIsSuccess = false
                        authNoticeMessage = "Your user workspace was deleted from Firebase. Please sign in again."
                        signOutUser(credentialManager, scope)
                    }
                },
                onAccountDeletionStarted = {
                    isSelfDeletingAccount = true
                    skipAutoSignIn = true
                },
                onAccountDeletionFailed = {
                    isSelfDeletingAccount = false
                },
                onAccountDeletionCompleted = {
                    skipAutoSignIn = true
                    liveSessionNonce += 1
                    isDemoMode = false
                    authNoticeIsSuccess = true
                    authNoticeMessage = "Your account and all shop data were permanently deleted."
                    scope.launch {
                        finalizeAccountSignOutAndClearCredentials(credentialManager)
                        isSelfDeletingAccount = false
                    }
                }
            )
        }
    }
}

@Immutable
private data class NavTab(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedErpShell(
    currentUserId: String,
    isDemoMode: Boolean,
    sessionKey: String,
    preloadedDemoSandbox: DemoErpSandbox? = null,
    updateController: AppUpdateController,
    onExitDemo: () -> Unit,
    onSignedOut: () -> Unit,
    onRequestAuthRevalidation: () -> Unit = {},
    onWorkspaceDeletedExternally: () -> Unit = {},
    onAccountDeletionStarted: () -> Unit = {},
    onAccountDeletionFailed: () -> Unit = {},
    onAccountDeletionCompleted: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val updateState by updateController.uiState.collectAsStateWithLifecycle()
    val configuredUpdateRepo by updateController.configuredRepo.collectAsStateWithLifecycle()
    val showUpdateDialog by updateController.showDialog.collectAsStateWithLifecycle()

    val viewModel: ErpViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                if (isDemoMode) {
                    ErpViewModel(
                        baseRepo = null,
                        tradeRepo = null,
                        financeRepo = null,
                        currentUserId = currentUserId,
                        demoSandbox = preloadedDemoSandbox ?: DemoErpSandbox()
                    )
                } else {
                    val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    val baseRepo = ErpBaseRepository(db)
                    ErpViewModel(
                        baseRepo = baseRepo,
                        tradeRepo = ErpTradeRepository(baseRepo),
                        financeRepo = ErpFinanceRepository(baseRepo),
                        currentUserId = currentUserId,
                        demoSandbox = null
                    )
                }
            }
        }
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(sessionKey) {
        onDispose {
            viewModel.stopAllListeners()
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(state.authRevalidationNonce) {
        if (!isDemoMode && state.authRevalidationNonce > 0) {
            onRequestAuthRevalidation()
        }
    }

    LaunchedEffect(state.workspaceDeletedExternally) {
        if (!isDemoMode && state.workspaceDeletedExternally) {
            onWorkspaceDeletedExternally()
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeMoreSubRoute by remember { mutableStateOf<String?>(null) }
    var accountingInitialTab by remember { mutableIntStateOf(0) }
    var inventoryLowStockFilter by remember { mutableStateOf(false) }

    val isAdmin = state.activeRole == UserRole.ADMIN
    val adminOnlyRoutes = remember { setOf("accounting", "settings", "shop_creation", "user_access") }
    LaunchedEffect(isAdmin, activeMoreSubRoute) {
        if (!isAdmin && activeMoreSubRoute in adminOnlyRoutes) {
            activeMoreSubRoute = null
        }
    }

    // BackHandler returns from More sub-screens back to More Hub or Dashboard cleanly
    BackHandler(enabled = activeMoreSubRoute != null || selectedTab != 0) {
        if (activeMoreSubRoute != null) {
            activeMoreSubRoute = null
        } else {
            selectedTab = 0
        }
    }

    val lang = state.language
    val navTabs = remember(lang) {
        listOf(
            NavTab("home", ErpStrings.navHome(lang), Icons.Rounded.SpaceDashboard, Icons.Outlined.SpaceDashboard),
            NavTab("sales", ErpStrings.navSales(lang), Icons.Rounded.PointOfSale, Icons.Outlined.PointOfSale),
            NavTab("purchase", ErpStrings.navPurchase(lang), Icons.Rounded.ShoppingBag, Icons.Outlined.ShoppingBag),
            NavTab("inventory", ErpStrings.navInventory(lang), Icons.Rounded.Inventory2, Icons.Outlined.Inventory2),
            NavTab("more", ErpStrings.navMore(lang), Icons.Rounded.GridView, Icons.Outlined.GridView)
        )
    }

    SmartShopErpTheme(darkTheme = state.darkMode) {
        if (state.isStaffSessionLocked) {
            AuthScreen(
                onAuthSuccess = {
                    viewModel.resumeAsGoogleOwner()
                },
                onExploreDemo = {},
                allowAutoSignIn = false,
                linkedShopName = state.activeShop.shopName.ifBlank { "Your Shop" },
                availableShops = state.shops,
                selectedShopId = state.activeShop.id,
                onSelectShop = viewModel::switchShop,
                isDemoShopLinked = isDemoMode,
                onEmailPhoneLogin = viewModel::loginWithShopCredentials,
                onDisconnectWorkspace = {
                    onSignedOut()
                    if (isDemoMode) {
                        onExitDemo()
                    } else {
                        signOutUser(credentialManager, scope)
                    }
                },
                noticeMessage = state.sessionLockReason
            )
            return@SmartShopErpTheme
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail && activeMoreSubRoute == null) {
                        ModernCompactBottomBar(
                            tabs = navTabs,
                            selectedIndex = selectedTab,
                            onSelect = { idx ->
                                selectedTab = idx
                                activeMoreSubRoute = null
                                if (idx != 3) inventoryLowStockFilter = false
                            }
                        )
                    }
                }
            ) { innerPadding ->
                var demoSignInLoading by remember { mutableStateOf(false) }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isDemoMode) {
                        Surface(
                            color = if (state.darkMode) AmberWarning.copy(alpha = 0.18f) else Color(0xFFFFF8E1),
                            modifier = Modifier.fillMaxWidth().testTag("demo_mode_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Visibility,
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Demo Mode (Local Preview)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Like it? Sign in to save & sync your own shop.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    enabled = !demoSignInLoading,
                                    onClick = {
                                        demoSignInLoading = true
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = {
                                                demoSignInLoading = false
                                                onExitDemo()
                                            },
                                            onAuthError = { msg ->
                                                demoSignInLoading = false
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                            scope = scope,
                                            onAuthCancelled = {
                                                demoSignInLoading = false
                                            }
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp).testTag("demo_banner_sign_in_button")
                                ) {
                                    if (demoSignInLoading) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Login,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Sign In",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onExitDemo,
                                    modifier = Modifier.size(30.dp).testTag("demo_banner_exit_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Exit Demo Mode",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (useRail) {
                            NavigationRail {
                                navTabs.forEachIndexed { idx, tab ->
                                    val selected = selectedTab == idx
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            selectedTab = idx
                                            activeMoreSubRoute = null
                                            if (idx != 3) inventoryLowStockFilter = false
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("rail_tab_${tab.id}")
                                    )
                                }
                            }
                        }

                        PullToRefreshBox(
                            isRefreshing = state.refreshing,
                            onRefresh = viewModel::refreshWorkspace,
                            modifier = Modifier.weight(1f).fillMaxSize().testTag("app_pull_to_refresh")
                        ) {
                            if (state.loading) {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            } else if (activeMoreSubRoute != null) {
                                when (activeMoreSubRoute) {
                                    "accounting" -> if (isAdmin) {
                                        AccountingScreen(
                                            state = state,
                                            initialTab = accountingInitialTab,
                                            onBack = {
                                                accountingInitialTab = 0
                                                activeMoreSubRoute = null
                                            },
                                            onPostManualJournal = viewModel::postManualJournal,
                                            onReverseJournal = viewModel::reverseJournalEntry,
                                            onTransferFunds = viewModel::transferFunds,
                                            onAddAccount = viewModel::addLedgerAccount,
                                            onRenameAccount = viewModel::renameLedgerAccount,
                                            onDeleteAccount = viewModel::deleteLedgerAccount,
                                            onDeleteJournals = viewModel::deleteJournalEntries
                                        )
                                    }
                                    "expenses" -> ExpensesScreen(
                                        state = state,
                                        onBack = { activeMoreSubRoute = null },
                                        onCreateExpense = { cat, desc, amt, method, ref, payNow, initialPaid ->
                                            viewModel.createExpense(cat, desc, amt, method, ref, payNow, initialPaid)
                                        },
                                        onAdvanceExpense = { id, action, method, payAmt ->
                                            viewModel.advanceExpense(id, action, method, payAmt)
                                        },
                                        onUpdateExpense = viewModel::updateExpense,
                                        onDeleteExpenses = viewModel::deleteExpenses
                                    )
                                    "reports" -> ReportsScreen(
                                        state = state,
                                        onBack = { activeMoreSubRoute = null }
                                    )
                                    "customers" -> ContactsScreen(
                                        state = state,
                                        contactType = "CUSTOMER",
                                        onBack = { activeMoreSubRoute = null },
                                        onSaveContact = viewModel::saveContact,
                                        onSettleDue = { contact, methodCode, amount, note ->
                                            viewModel.collectCustomerPayment(contact.id, contact.name, null, methodCode, amount, note)
                                        }
                                    )
                                    "vendors" -> ContactsScreen(
                                        state = state,
                                        contactType = "VENDOR",
                                        onBack = { activeMoreSubRoute = null },
                                        onSaveContact = viewModel::saveContact,
                                        onSettleDue = { contact, methodCode, amount, note ->
                                            viewModel.payVendor(contact.id, contact.name, null, methodCode, amount, note)
                                        }
                                    )
                                    "shop_creation" -> if (isAdmin) {
                                        ShopCreationScreen(
                                            state = state,
                                            onBack = { activeMoreSubRoute = null },
                                            onSwitchShop = viewModel::switchShop,
                                            onCreateShop = viewModel::createNewShop,
                                            onDeleteShop = viewModel::deleteShop,
                                            onUpdateShopSettings = viewModel::updateShopSettings,
                                            onAddPaymentMethod = viewModel::addPaymentMethod,
                                            onRemovePaymentMethod = viewModel::removePaymentMethod,
                                            onAddUnitOfMeasure = viewModel::addUnitOfMeasure,
                                            onRemoveUnitOfMeasure = viewModel::removeUnitOfMeasure,
                                            onAddLocation = viewModel::addLocation,
                                            onRemoveLocation = viewModel::removeLocation
                                        )
                                    }
                                    "user_access" -> if (isAdmin) {
                                        UserAccessScreen(
                                            state = state,
                                            onBack = { activeMoreSubRoute = null },
                                            onSwitchRole = viewModel::switchRole,
                                            onUpdateRolePermissions = viewModel::updateRolePermissions,
                                            onResetRolePermissions = viewModel::resetRolePermissions,
                                            onAddStaff = viewModel::addStaffMember,
                                            onUpdateStaff = viewModel::updateStaffMember,
                                            onChangeStaffPassword = viewModel::changeStaffPassword,
                                            onDeleteStaff = viewModel::deleteStaffMember
                                        )
                                    }
                                    "settings" -> if (isAdmin) {
                                        SettingsScreen(
                                            state = state,
                                            onBack = { activeMoreSubRoute = null },
                                            onOpenShopCreation = { activeMoreSubRoute = "shop_creation" },
                                            onOpenUserAccess = { activeMoreSubRoute = "user_access" },
                                            onOpenAuditTrail = {
                                                accountingInitialTab = 3
                                                activeMoreSubRoute = "accounting"
                                            },
                                            onBuildBackupJson = viewModel::buildBackupJson,
                                            onSignOut = {
                                                onSignedOut()
                                                if (isDemoMode) {
                                                    onExitDemo()
                                                } else {
                                                    signOutUser(credentialManager, scope)
                                                }
                                            },
                                            onDeleteAccountPermanently = {
                                                if (isDemoMode) {
                                                    onSignedOut()
                                                    onExitDemo()
                                                } else {
                                                    viewModel.deleteAccountPermanently(
                                                        reauthenticateIfNeeded = {
                                                            reauthenticateWithGoogle(context, credentialManager)
                                                        },
                                                        onBeforeDelete = onAccountDeletionStarted,
                                                        onDeleteFailed = onAccountDeletionFailed,
                                                        onDeleted = {
                                                            onAccountDeletionCompleted()
                                                        }
                                                    )
                                                }
                                            },
                                            updateState = updateState,
                                            configuredUpdateRepo = configuredUpdateRepo,
                                            onCheckForUpdates = {
                                                updateController.checkForUpdates(scope, manual = true)
                                            },
                                            onOpenUpdateDialog = updateController::openUpdateDialog,
                                            onSaveUpdateRepo = updateController::saveConfiguredRepo
                                        )
                                    }
                                }
                            } else {
                                when (selectedTab) {
                                    0 -> DashboardScreen(
                                        state = state,
                                        onSelectPeriod = { viewModel.selectPeriod(it) },
                                        onOpenSales = { selectedTab = 1 },
                                        onOpenPurchases = { selectedTab = 2 },
                                        onOpenInventory = { lowOnly ->
                                            inventoryLowStockFilter = lowOnly
                                            selectedTab = 3
                                        },
                                        onOpenExpenses = {
                                            selectedTab = 4
                                            activeMoreSubRoute = "expenses"
                                        },
                                        onOpenAccounting = {
                                            if (isAdmin) {
                                                selectedTab = 4
                                                accountingInitialTab = 0
                                                activeMoreSubRoute = "accounting"
                                            } else {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Accounting is restricted to Admin accounts only.")
                                                }
                                            }
                                        },
                                        onOpenCustomers = {
                                            selectedTab = 4
                                            activeMoreSubRoute = "customers"
                                        },
                                        onOpenVendors = {
                                            selectedTab = 4
                                            activeMoreSubRoute = "vendors"
                                        }
                                    )
                                    1 -> SalesScreen(
                                        state = state,
                                        onCreateSale = viewModel::createSale,
                                        onAdvanceOrder = { id, action, qtys -> viewModel.advanceSalesOrder(id, action, qtys) },
                                        onReturnSale = viewModel::returnSale,
                                        onCollectPayment = viewModel::collectCustomerPayment,
                                        onDeleteSales = viewModel::deleteSales,
                                        onQuickCreateCustomer = { name, mobile, address ->
                                            viewModel.saveContact(null, "CUSTOMER", name, mobile, "", address, 0L, 0L)
                                        }
                                    )
                                    2 -> PurchaseScreen(
                                        state = state,
                                        onCreatePurchaseOrder = viewModel::createPurchaseOrder,
                                        onProcessPurchaseAction = { id, action, qtys -> viewModel.processPurchaseAction(id, action, qtys) },
                                        onPayVendor = viewModel::payVendor,
                                        onDeletePurchases = viewModel::deletePurchases,
                                        onQuickCreateVendor = { name, mobile, address ->
                                            viewModel.saveContact(null, "VENDOR", name, mobile, "", address, 0L, 0L)
                                        }
                                    )
                                    3 -> InventoryScreen(
                                        state = state,
                                        initialLowStockFilter = inventoryLowStockFilter,
                                        onSaveProduct = viewModel::saveProduct,
                                        onAddCategory = viewModel::addCategory,
                                        onAdjustOrTransfer = viewModel::adjustOrTransferStock,
                                        onAddUnitOfMeasure = viewModel::addUnitOfMeasure,
                                        onRemoveUnitOfMeasure = viewModel::removeUnitOfMeasure,
                                        onAddLocation = viewModel::addLocation,
                                        onRemoveLocation = viewModel::removeLocation
                                    )
                                    4 -> MoreHubScreen(
                                        state = state,
                                        onNavigate = { route ->
                                            if (!isAdmin && route in adminOnlyRoutes) return@MoreHubScreen
                                            if (route == "accounting") accountingInitialTab = 0
                                            activeMoreSubRoute = route
                                        },
                                        onSetLanguage = viewModel::setLanguage,
                                        onSetDarkMode = viewModel::setDarkMode,
                                        onSwitchUserLogout = {
                                            activeMoreSubRoute = null
                                            selectedTab = 0
                                            viewModel.lockSessionForUserSwitch()
                                        },
                                        onFullSignOut = {
                                            onSignedOut()
                                            if (isDemoMode) {
                                                onExitDemo()
                                            } else {
                                                signOutUser(credentialManager, scope)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (showUpdateDialog) {
                AppUpdateDialog(
                    lang = lang,
                    state = updateState,
                    onUpdateNow = { release -> updateController.startDownload(scope, context, release) },
                    onLater = updateController::dismissForSession,
                    onCancelDownload = updateController::cancelDownload,
                    onOpenPermissionSettings = {
                        updateController.openInstallPermissionSettings(context).onFailure { err ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    err.message ?: "Unable to open Android install settings."
                                )
                            }
                        }
                    },
                    onInstallApk = { apk ->
                        updateController.launchApkInstaller(context, apk).onFailure { err ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    err.message ?: "Unable to launch Android installer."
                                )
                            }
                        }
                    },
                    onRetryCheck = { updateController.checkForUpdates(scope, manual = true) },
                    onClose = updateController::closeDialog
                )
            }
        }
    }
}

@Composable
private fun ModernCompactBottomBar(
    tabs: List<NavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(
                thickness = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == selectedIndex
                    val pillWidth by animateDpAsState(
                        targetValue = if (selected) 44.dp else 28.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav_pill_w"
                    )
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (selected) 18.dp else 0.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "nav_top_ind_w"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "nav_icon_tint"
                    )
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                        label = "nav_pill_bg"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(idx) }
                            .testTag("nav_tab_${tab.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(indicatorWidth)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(pillWidth)
                                .height(26.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(pillBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = iconTint,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                lineHeight = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = iconTint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
