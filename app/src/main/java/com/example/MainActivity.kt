package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.example.data.demo.DemoErpSandbox
import com.example.data.remote.ErpBaseRepository
import com.example.data.remote.ErpFinanceRepository
import com.example.data.remote.ErpTradeRepository
import com.example.data.remote.authStateFlow
import com.example.data.remote.onGoogleSignInClicked
import com.example.data.remote.signOutUser
import kotlinx.coroutines.launch
import com.example.domain.ErpStrings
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
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    var isDemoMode by remember { mutableStateOf(false) }
    var demoSessionNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(user) {
        if (user != null) isDemoMode = false
    }

    if (user == null && !isDemoMode) {
        SmartShopErpTheme(darkTheme = false) {
            AuthScreen(
                onAuthSuccess = { isDemoMode = false },
                onExploreDemo = {
                    demoSessionNonce += 1
                    isDemoMode = true
                }
            )
        }
    } else if (user == null && isDemoMode) {
        val demoKey = "demo_local_session_$demoSessionNonce"
        key(demoKey) {
            AuthenticatedErpShell(
                currentUserId = "demo_local_user",
                isDemoMode = true,
                sessionKey = demoKey,
                onExitDemo = { isDemoMode = false }
            )
        }
    } else {
        val uid = user!!.uid
        key(uid) {
            AuthenticatedErpShell(
                currentUserId = uid,
                isDemoMode = false,
                sessionKey = uid,
                onExitDemo = {}
            )
        }
    }
}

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
    onExitDemo: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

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
                        demoSandbox = DemoErpSandbox()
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

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeMoreSubRoute by remember { mutableStateOf<String?>(null) }
    var accountingInitialTab by remember { mutableIntStateOf(0) }
    var inventoryLowStockFilter by remember { mutableStateOf(false) }

    // BackHandler returns from More sub-screens back to More Hub or Dashboard cleanly
    BackHandler(enabled = activeMoreSubRoute != null || selectedTab != 0) {
        if (activeMoreSubRoute != null) {
            activeMoreSubRoute = null
        } else {
            selectedTab = 0
        }
    }

    val lang = state.language
    val navTabs = listOf(
        NavTab("home", ErpStrings.navHome(lang), Icons.Filled.Home, Icons.Outlined.Home),
        NavTab("sales", ErpStrings.navSales(lang), Icons.Filled.PointOfSale, Icons.Outlined.PointOfSale),
        NavTab("purchase", ErpStrings.navPurchase(lang), Icons.Filled.ShoppingCart, Icons.Outlined.ShoppingCart),
        NavTab("inventory", ErpStrings.navInventory(lang), Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
        NavTab("more", ErpStrings.navMore(lang), Icons.Filled.GridView, Icons.Outlined.GridView)
    )

    SmartShopErpTheme(darkTheme = state.darkMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail && activeMoreSubRoute == null) {
                        NavigationBar {
                            navTabs.forEachIndexed { idx, tab ->
                                val selected = selectedTab == idx
                                NavigationBarItem(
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
                                    modifier = Modifier.testTag("nav_tab_${tab.id}")
                                )
                            }
                        }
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
                                    "accounting" -> AccountingScreen(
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
                                    "expenses" -> ExpensesScreen(
                                        state = state,
                                        onBack = { activeMoreSubRoute = null },
                                        onCreateExpense = viewModel::createExpense,
                                        onAdvanceExpense = viewModel::advanceExpense,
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
                                    "shop_creation" -> ShopCreationScreen(
                                        state = state,
                                        onBack = { activeMoreSubRoute = null },
                                        onSwitchShop = viewModel::switchShop,
                                        onCreateShop = viewModel::createNewShop,
                                        onUpdateShopSettings = viewModel::updateShopSettings,
                                        onAddPaymentMethod = viewModel::addPaymentMethod,
                                        onRemovePaymentMethod = viewModel::removePaymentMethod,
                                        onAddUnitOfMeasure = viewModel::addUnitOfMeasure,
                                        onRemoveUnitOfMeasure = viewModel::removeUnitOfMeasure,
                                        onAddLocation = viewModel::addLocation,
                                        onRemoveLocation = viewModel::removeLocation
                                    )
                                    "user_access" -> UserAccessScreen(
                                        state = state,
                                        onBack = { activeMoreSubRoute = null },
                                        onSwitchRole = viewModel::switchRole,
                                        onUpdateRolePermissions = viewModel::updateRolePermissions,
                                        onResetRolePermissions = viewModel::resetRolePermissions,
                                        onAddStaff = viewModel::addStaffMember,
                                        onUpdateStaff = viewModel::updateStaffMember,
                                        onDeleteStaff = viewModel::deleteStaffMember
                                    )
                                    "settings" -> SettingsScreen(
                                        state = state,
                                        onBack = { activeMoreSubRoute = null },
                                        onSetLanguage = viewModel::setLanguage,
                                        onSetDarkMode = viewModel::setDarkMode,
                                        onOpenShopCreation = { activeMoreSubRoute = "shop_creation" },
                                        onOpenUserAccess = { activeMoreSubRoute = "user_access" },
                                        onOpenAuditTrail = {
                                            accountingInitialTab = 3
                                            activeMoreSubRoute = "accounting"
                                        },
                                        onBuildBackupJson = viewModel::buildBackupJson,
                                        onSignOut = {
                                            if (isDemoMode) {
                                                onExitDemo()
                                            } else {
                                                signOutUser(credentialManager, scope)
                                            }
                                        },
                                        onDeleteAccountPermanently = {
                                            if (isDemoMode) {
                                                onExitDemo()
                                            } else {
                                                viewModel.deleteAccountPermanently {
                                                    signOutUser(credentialManager, scope)
                                                }
                                            }
                                        }
                                    )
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
                                            selectedTab = 4
                                            accountingInitialTab = 0
                                            activeMoreSubRoute = "accounting"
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
                                            if (route == "accounting") accountingInitialTab = 0
                                            activeMoreSubRoute = route
                                        }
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
