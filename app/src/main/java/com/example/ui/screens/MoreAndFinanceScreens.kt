package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ExpenseRecord
import com.example.data.model.JournalEntry
import com.example.data.model.LedgerAccount
import com.example.data.remote.ExportManager
import com.example.domain.AccountType
import com.example.domain.AppLanguage
import com.example.domain.ChartOfAccountsDefaults
import com.example.domain.DashboardPeriod
import com.example.domain.ErpStrings
import com.example.domain.ExpenseStatus
import com.example.domain.FinancialStatementEngine
import com.example.domain.InventoryReportEngine
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.UserRole
import com.example.ui.components.CompactSearchBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LastUpdatedByTag
import com.example.ui.components.StatusPill
import com.example.ui.components.collectUpdatedByOptions
import com.example.ui.components.matchesUpdatedBy
import com.example.ui.components.statusColorFor
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue

private data class MoreMenuTileData(
    val route: String,
    val title: String,
    val subtitle: String,
    val badgeText: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val accent: Color
)

@Composable
fun MoreHubScreen(
    state: ErpUiState,
    onNavigate: (String) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit = {},
    onSetDarkMode: (Boolean) -> Unit = {},
    onSwitchUserLogout: () -> Unit = {},
    onFullSignOut: () -> Unit = {}
) {
    val lang = state.language
    val isAdmin = state.activeRole == UserRole.ADMIN
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showPreferencesDialog by remember { mutableStateOf(false) }
    val activeContact = state.activeUserContact.takeIf { it.isNotBlank() }

    val pendingExpensesCount = remember(state.expenses) {
        state.expenses.count {
            it.status == ExpenseStatus.SUBMITTED.name ||
                it.status == ExpenseStatus.DRAFT.name ||
                it.status == ExpenseStatus.APPROVED.name ||
                it.status == ExpenseStatus.UNPAID.name ||
                it.status == ExpenseStatus.PARTIAL_PAID.name
        }
    }

    val moduleTiles = remember(
        lang, isAdmin, state.darkMode, state.accounts.size, state.expenses.size, pendingExpensesCount,
        state.customers.size, state.vendors.size, state.shops.size
    ) {
        buildList {
            // Row 1: Accounting + Expenses
            if (isAdmin) {
                add(
                    MoreMenuTileData(
                        route = "accounting",
                        title = ErpStrings.accounting(lang),
                        subtitle = ErpStrings.tr(lang, "Ledgers, Journals & P&L", "লেজার, জার্নাল ও লাভ-ক্ষতি"),
                        badgeText = "${state.accounts.size} accts",
                        icon = Icons.Filled.AccountBalance,
                        accent = RoyalBlue
                    )
                )
            }
            add(
                MoreMenuTileData(
                    route = "expenses",
                    title = ErpStrings.expenses(lang),
                    subtitle = ErpStrings.tr(lang, "Bills, Rent & Approvals", "দৈনিক খরচ ও অনুমোদন"),
                    badgeText = if (pendingExpensesCount > 0) "$pendingExpensesCount pending" else "${state.expenses.size} items",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    accent = CrimsonAlert
                )
            )
            // Row 2: Customers + Vendors
            add(
                MoreMenuTileData(
                    route = "customers",
                    title = ErpStrings.customers(lang),
                    subtitle = ErpStrings.tr(lang, "Dues & Statements", "বাকি ও কাস্টমার বিবরণী"),
                    badgeText = "${state.customers.size} total",
                    icon = Icons.Filled.Groups,
                    accent = CobaltBlue
                )
            )
            add(
                MoreMenuTileData(
                    route = "vendors",
                    title = ErpStrings.vendors(lang),
                    subtitle = ErpStrings.tr(lang, "Payables & Settlements", "সাপ্লায়ার ও বকেয়া পরিশোধ"),
                    badgeText = "${state.vendors.size} total",
                    icon = Icons.Filled.LocalShipping,
                    accent = AmberWarning
                )
            )
            // Row 3: Reports & Analytics + Preferences
            add(
                MoreMenuTileData(
                    route = "reports",
                    title = ErpStrings.reports(lang),
                    subtitle = ErpStrings.tr(lang, "Stock, Sales & PDF/CSV", "স্টক, বিক্রয় ও রিপোর্ট"),
                    badgeText = "PDF / CSV",
                    icon = Icons.Filled.Analytics,
                    accent = EmeraldSuccess
                )
            )
            add(
                MoreMenuTileData(
                    route = "preferences",
                    title = ErpStrings.tr(lang, "Preferences", "পছন্দসমূহ"),
                    subtitle = ErpStrings.tr(lang, "Language & Dark Mode", "ভাষা ও ডার্ক মোড"),
                    badgeText = "${if (lang == AppLanguage.EN) "EN" else "বাংলা"} • ${if (state.darkMode) "Dark" else "Light"}",
                    icon = Icons.Filled.Tune,
                    accent = RoyalBlue
                )
            )
            // Row 4+: Others (App Settings & Account)
            if (isAdmin) {
                add(
                    MoreMenuTileData(
                        route = "settings",
                        title = ErpStrings.settings(lang),
                        subtitle = ErpStrings.tr(lang, "Shops, Users & Backup", "দোকান, ইউজার ও ব্যাকআপ"),
                        badgeText = "${state.shops.size} shop${if (state.shops.size == 1) "" else "s"}",
                        icon = Icons.Filled.Settings,
                        accent = IndigoAccent
                    )
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Modules Section Header + 2-Column Interactive Grid
        item(key = "more_modules_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = ErpStrings.tr(lang, "MODULES & TOOLS", "মডিউল ও টুলস"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                moduleTiles.chunked(2).forEach { rowTiles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTiles.forEach { tile ->
                            MoreModuleGridCard(
                                tile = tile,
                                onClick = {
                                    if (tile.route == "preferences") {
                                        showPreferencesDialog = true
                                    } else {
                                        onNavigate(tile.route)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowTiles.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 2. Account & Session Card (Log Out / Switch User)
        item(key = "more_logout_card") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = ErpStrings.tr(lang, "ACCOUNT", "অ্যাকাউন্ট"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Surface(
                    onClick = { showLogoutConfirm = true },
                    color = CrimsonAlert.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("more_tile_logout")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CrimsonAlert.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Log Out",
                                tint = CrimsonAlert,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = ErpStrings.tr(lang, "Log Out / Switch User", "লগ আউট / ইউজার পরিবর্তন"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = CrimsonAlert
                            )
                            Text(
                                text = buildString {
                                    append(state.userNameWithRole)
                                    if (activeContact != null) append(" • $activeContact")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = CrimsonAlert.copy(alpha = 0.75f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showPreferencesDialog) {
        AlertDialog(
            onDismissRequest = { showPreferencesDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = ErpStrings.tr(lang, "Preferences", "পছন্দসমূহ"),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("more_appearance_localization_card"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Language Row
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(RoyalBlue.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Language,
                                        contentDescription = "Language",
                                        tint = RoyalBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = ErpStrings.tr(lang, "Language", "ভাষা"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (lang == AppLanguage.EN) "English" else "বাংলা",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = lang == AppLanguage.EN,
                                    onClick = { onSetLanguage(AppLanguage.EN) },
                                    label = { Text("English (EN)", fontWeight = FontWeight.SemiBold) },
                                    modifier = Modifier.weight(1f).testTag("more_lang_en_chip")
                                )
                                FilterChip(
                                    selected = lang == AppLanguage.BN,
                                    onClick = { onSetLanguage(AppLanguage.BN) },
                                    label = { Text("বাংলা", fontWeight = FontWeight.SemiBold) },
                                    modifier = Modifier.weight(1f).testTag("more_lang_bn_chip")
                                )
                            }
                        }
                    }

                    // Dark Mode Row
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetDarkMode(!state.darkMode) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(IndigoAccent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (state.darkMode) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                                        contentDescription = "Theme Mode",
                                        tint = IndigoAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = ErpStrings.tr(lang, "Dark Mode", "ডার্ক মোড"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (state.darkMode) {
                                            ErpStrings.tr(lang, "Dark theme enabled", "ডার্ক থিম চালু আছে")
                                        } else {
                                            ErpStrings.tr(lang, "Light theme enabled", "লাইট থিম চালু আছে")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = state.darkMode,
                                onCheckedChange = onSetDarkMode,
                                modifier = Modifier.testTag("dark_mode_switch")
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPreferencesDialog = false },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("preferences_done_button")
                ) {
                    Text(ErpStrings.tr(lang, "Done", "সম্পন্ন"))
                }
            }
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = CrimsonAlert,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Confirm Log Out",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = state.userNameWithRole,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            if (activeContact != null) {
                                Text(
                                    text = activeContact,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Text(
                        text = "Are you sure you want to log out? You will return to the Sign-In screen to log in with Email/Phone + Password or Google.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(
                        onClick = {
                            showLogoutConfirm = false
                            onFullSignOut()
                        },
                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_full_signout_button")
                    ) {
                        Text(
                            text = if (state.isDemoMode) "Exit Demo Mode Completely" else "Disconnect Google Account",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirm = false
                        onSwitchUserLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Log Out", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLogoutConfirm = false },
                    modifier = Modifier.testTag("cancel_logout_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MoreModuleGridCard(
    tile: MoreMenuTileData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag("more_tile_${tile.route}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(tile.accent.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tile.icon,
                        contentDescription = tile.title,
                        tint = tile.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = tile.accent.copy(alpha = 0.11f)
                ) {
                    Text(
                        text = tile.badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = tile.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tile.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = tile.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AccountingScreen(
    state: ErpUiState,
    initialTab: Int = 0,
    onBack: () -> Unit,
    onPostManualJournal: (debitCode: String, creditCode: String, amountPaisa: Long, description: String) -> Unit,
    onReverseJournal: (JournalEntry) -> Unit,
    onTransferFunds: (fromMethodCode: String, toMethodCode: String, amountPaisa: Long, note: String) -> Unit,
    onAddAccount: (code: String, name: String, accountType: AccountType, subType: String) -> Unit,
    onRenameAccount: (accountId: String, newName: String, reason: String) -> Unit = { _, _, _ -> },
    onDeleteAccount: (accountId: String) -> Unit,
    onDeleteJournals: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val canDeleteAccounting = PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_ACCOUNTING, state.activeShop.rolePermissions)
    var tab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var showJournalDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var accountPendingDelete by remember { mutableStateOf<LedgerAccount?>(null) }
    var blockedDeleteAccount by remember { mutableStateOf<LedgerAccount?>(null) }

    var accountsUpdatedByFilter by remember { mutableStateOf("ALL") }
    val accountsUpdatedByOptions = remember(state.accounts, state.staff, state.activeUserDisplayName) {
        collectUpdatedByOptions(
            recordValues = state.accounts.map { it.lastUpdatedBy },
            staffNames = state.staff.map { it.name },
            activeUserName = state.activeUserDisplayName
        )
    }

    val sortedAccounts = remember(state.accounts, accountsUpdatedByFilter) {
        state.accounts
            .filter { matchesUpdatedBy(it.lastUpdatedBy, accountsUpdatedByFilter) }
            .sortedWith(compareBy<LedgerAccount> { it.systemAccount }.thenBy { it.code })
    }

    val usedAccountCodes = remember(state.journalEntries, state.payments) {
        buildSet {
            state.journalEntries.forEach { je ->
                je.lines.forEach { line ->
                    if (line.accountCode.isNotBlank()) add(line.accountCode.uppercase())
                }
            }
            state.payments.forEach { pay ->
                if (pay.fromAccountCode.isNotBlank()) add(pay.fromAccountCode.uppercase())
                if (pay.toAccountCode.isNotBlank()) add(pay.toAccountCode.uppercase())
            }
        }
    }

    // Multi-Select & Single Delete for Journals
    var journalSelectionMode by remember { mutableStateOf(false) }
    var selectedJournalIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteJournalIds by remember { mutableStateOf<List<String>>(emptyList()) }

    // Journal Filters & Search
    var selectedJournalFilter by remember { mutableStateOf(JournalFilterCategory.ALL) }
    var journalSearchQuery by remember { mutableStateOf("") }
    var journalUpdatedByFilter by remember { mutableStateOf("ALL") }

    val journalUpdatedByOptions = remember(state.journalEntries, state.staff, state.activeUserDisplayName) {
        collectUpdatedByOptions(
            recordValues = state.journalEntries.map { it.lastUpdatedBy },
            staffNames = state.staff.map { it.name },
            activeUserName = state.activeUserDisplayName
        )
    }

    val filteredJournals = remember(state.journalEntries, selectedJournalFilter, journalSearchQuery, journalUpdatedByFilter) {
        val q = journalSearchQuery.trim()
        state.journalEntries.filter { je ->
            val matchesCat = selectedJournalFilter.matches(je.referenceType)
            val matchesUser = matchesUpdatedBy(je.lastUpdatedBy, journalUpdatedByFilter)
            val matchesQuery = q.isBlank() ||
                je.entryNumber.contains(q, ignoreCase = true) ||
                je.referenceType.contains(q, ignoreCase = true) ||
                je.description.contains(q, ignoreCase = true) ||
                je.lastUpdatedBy.contains(q, ignoreCase = true) ||
                je.lines.any { it.accountCode.contains(q, ignoreCase = true) || it.accountName.contains(q, ignoreCase = true) }
            matchesCat && matchesUser && matchesQuery
        }
    }

    val journalCountsByCategory = remember(state.journalEntries) {
        JournalFilterCategory.entries.associateWith { cat ->
            state.journalEntries.count { cat.matches(it.referenceType) }
        }
    }

    // Audit Trail Filter
    var auditUpdatedByFilter by remember { mutableStateOf("ALL") }
    val auditUpdatedByOptions = remember(state.auditLogs, state.staff, state.activeUserDisplayName) {
        collectUpdatedByOptions(
            recordValues = state.auditLogs.map { it.lastUpdatedBy },
            staffNames = state.staff.map { it.name },
            activeUserName = state.activeUserDisplayName
        )
    }
    val filteredAuditLogs = remember(state.auditLogs, auditUpdatedByFilter) {
        state.auditLogs.filter { log ->
            matchesUpdatedBy(log.lastUpdatedBy, auditUpdatedByFilter)
        }
    }

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = ErpStrings.accounting(lang),
            onBack = onBack,
            actions = {
                IconButton(onClick = { showTransferDialog = true }, modifier = Modifier.testTag("fund_transfer_button")) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = "Internal Fund Transfer")
                }
                IconButton(onClick = { showJournalDialog = true }, modifier = Modifier.testTag("new_journal_button")) {
                    Icon(Icons.Filled.Add, contentDescription = "New Manual Journal")
                }
            }
        )
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Accounts", maxLines = 1) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Journals", maxLines = 1) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Statements", maxLines = 1) })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Audit", maxLines = 1) })
        }

        when (tab) {
            0 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (accountsUpdatedByFilter == "ALL") "Chart of Accounts (${state.accounts.size})"
                                else "Showing ${sortedAccounts.size} of ${state.accounts.size}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Button(
                                onClick = { showAddAccountDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("add_ledger_account_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Account")
                            }
                        }
                        ReportFilterDropdown(
                            label = "Updated By",
                            selectedValue = if (accountsUpdatedByFilter == "ALL") "All Users" else accountsUpdatedByFilter,
                            icon = Icons.Filled.Person,
                            options = accountsUpdatedByOptions,
                            selectedKey = accountsUpdatedByFilter,
                            isActive = accountsUpdatedByFilter != "ALL",
                            onSelect = { accountsUpdatedByFilter = it },
                            testTag = "accounts_updated_by_filter",
                            compact = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (sortedAccounts.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmptyStateCard(
                                Icons.Filled.AccountBalance,
                                "No matching accounts",
                                "No ledger accounts matched Updated By: $accountsUpdatedByFilter."
                            )
                            if (accountsUpdatedByFilter != "ALL") {
                                OutlinedButton(onClick = { accountsUpdatedByFilter = "ALL" }) {
                                    Text("Show All Accounts")
                                }
                            }
                        }
                    }
                } else {
                    items(sortedAccounts, key = { it.id }) { acct ->
                        val hasTransactions = acct.code.uppercase() in usedAccountCodes || acct.balancePaisa != 0L
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = CardDefaults.outlinedCardBorder(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("${acct.code} • ${acct.name}", style = MaterialTheme.typography.titleSmall)
                                        if (!acct.systemAccount) {
                                            StatusPill("CUSTOM", CobaltBlue)
                                        }
                                    }
                                    Text("${acct.accountType} (${acct.subType})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    LastUpdatedByTag(acct.lastUpdatedBy)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        MoneyUtils.formatBdt(acct.balancePaisa, lang),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                        color = if (acct.balancePaisa >= 0L) MaterialTheme.colorScheme.onSurface else CrimsonAlert
                                    )
                                    if (canDeleteAccounting) {
                                        IconButton(
                                            onClick = {
                                                if (hasTransactions) blockedDeleteAccount = acct
                                                else accountPendingDelete = acct
                                            },
                                            modifier = Modifier.size(40.dp).testTag("delete_account_${acct.code}")
                                        ) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = if (hasTransactions) "Cannot delete ${acct.name} (has transactions)" else "Delete ${acct.name}",
                                                tint = if (hasTransactions) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f) else CrimsonAlert,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item(key = "journals_search_and_filters_row") {
                    val categoryOptions = remember(journalCountsByCategory) {
                        JournalFilterCategory.entries.map { cat ->
                            val count = journalCountsByCategory[cat] ?: 0
                            val label = if (cat == JournalFilterCategory.ALL || count > 0) "${cat.label} ($count)" else cat.label
                            cat.name to label
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactSearchBar(
                            value = journalSearchQuery,
                            onValueChange = { journalSearchQuery = it },
                            placeholder = "Search entry, account...",
                            contentDescription = "Search journals",
                            testTag = "journals_search_input",
                            modifier = Modifier.width(165.dp)
                        )
                        ReportFilterDropdown(
                            label = "Category",
                            selectedValue = selectedJournalFilter.label,
                            icon = Icons.Filled.FilterList,
                            options = categoryOptions,
                            selectedKey = selectedJournalFilter.name,
                            isActive = selectedJournalFilter != JournalFilterCategory.ALL,
                            onSelect = { key ->
                                selectedJournalFilter = JournalFilterCategory.entries.firstOrNull { it.name == key }
                                    ?: JournalFilterCategory.ALL
                            },
                            testTag = "journal_category_filter",
                            compact = true,
                            inline = true
                        )
                        ReportFilterDropdown(
                            label = "Updated By",
                            selectedValue = if (journalUpdatedByFilter == "ALL") "All" else journalUpdatedByFilter,
                            icon = Icons.Filled.Person,
                            options = journalUpdatedByOptions,
                            selectedKey = journalUpdatedByFilter,
                            isActive = journalUpdatedByFilter != "ALL",
                            onSelect = { journalUpdatedByFilter = it },
                            testTag = "journals_updated_by_filter",
                            compact = true,
                            inline = true
                        )
                    }
                }
                if (state.journalEntries.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val headerLabel = if (selectedJournalFilter == JournalFilterCategory.ALL && journalSearchQuery.isBlank() && journalUpdatedByFilter == "ALL") {
                                "Journal Entries (${filteredJournals.size})"
                            } else {
                                "Showing ${filteredJournals.size} of ${state.journalEntries.size}"
                            }
                            Text(headerLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            if (canDeleteAccounting && filteredJournals.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        journalSelectionMode = !journalSelectionMode
                                        if (!journalSelectionMode) selectedJournalIds = emptySet()
                                    },
                                    modifier = Modifier.testTag("journals_select_mode_button")
                                ) {
                                    Icon(Icons.Filled.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (journalSelectionMode) "Done" else "Select")
                                }
                            }
                        }
                    }
                }
                if (journalSelectionMode && canDeleteAccounting) {
                    item {
                        Surface(
                            color = CrimsonAlert.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${selectedJournalIds.size} selected", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val visibleIds = filteredJournals.map { it.id }.toSet()
                                    val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedJournalIds }
                                    TextButton(onClick = {
                                        selectedJournalIds = if (allVisibleSelected) selectedJournalIds - visibleIds
                                        else selectedJournalIds + visibleIds
                                    }) {
                                        Text(if (allVisibleSelected) "Clear" else "Select All")
                                    }
                                    Button(
                                        enabled = selectedJournalIds.isNotEmpty(),
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                                        onClick = { pendingDeleteJournalIds = selectedJournalIds.toList() },
                                        modifier = Modifier.testTag("journals_bulk_delete_button")
                                    ) {
                                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Delete (${selectedJournalIds.size})")
                                    }
                                }
                            }
                        }
                    }
                }
                if (state.journalEntries.isEmpty()) {
                    item {
                        EmptyStateCard(Icons.Filled.AccountBalance, "No journal entries", "Every sale, purchase, payment, and expense posts balanced double-entry journals automatically.")
                    }
                } else if (filteredJournals.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmptyStateCard(
                                Icons.Filled.AccountBalance,
                                "No matching journal entries",
                                "No ${selectedJournalFilter.label.lowercase()} journal entries matched your filter."
                            )
                            OutlinedButton(
                                onClick = {
                                    selectedJournalFilter = JournalFilterCategory.ALL
                                    journalSearchQuery = ""
                                    journalUpdatedByFilter = "ALL"
                                },
                                modifier = Modifier.testTag("journals_reset_filter_button")
                            ) {
                                Text("Show All Journals")
                            }
                        }
                    }
                } else {
                    items(filteredJournals, key = { it.id }) { je ->
                        val isChecked = je.id in selectedJournalIds
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isChecked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surface
                            ),
                            border = CardDefaults.outlinedCardBorder(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().clickable(enabled = journalSelectionMode) {
                                selectedJournalIds = if (isChecked) selectedJournalIds - je.id else selectedJournalIds + je.id
                            }
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    if (journalSelectionMode) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                selectedJournalIds = if (checked) selectedJournalIds + je.id else selectedJournalIds - je.id
                                            }
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text("${je.entryNumber} • ${je.referenceType}", style = MaterialTheme.typography.titleSmall)
                                        Text(je.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        StatusPill(je.status, statusColorFor(je.status))
                                        if (!journalSelectionMode && canDeleteAccounting) {
                                            IconButton(
                                                onClick = { pendingDeleteJournalIds = listOf(je.id) },
                                                modifier = Modifier.size(36.dp).testTag("delete_journal_${je.id}")
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete Journal", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider()
                                je.lines.forEach { l ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${l.accountCode} ${l.accountName}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                        if (l.debitPaisa > 0L) {
                                            Text("DR ${MoneyUtils.formatBdt(l.debitPaisa, lang)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = CobaltBlue)
                                        } else {
                                            Text("CR ${MoneyUtils.formatBdt(l.creditPaisa, lang)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = EmeraldSuccess)
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Balanced: DR = CR = ${MoneyUtils.formatBdt(je.totalDebitPaisa, lang)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = EmeraldSuccess
                                    )
                                    if (!journalSelectionMode && je.status == "POSTED" && je.referenceType != "REVERSAL" && je.referenceType != "OPENING") {
                                        TextButton(onClick = { onReverseJournal(je) }) {
                                            Text("Reverse Entry", color = CrimsonAlert)
                                        }
                                    }
                                }
                                LastUpdatedByTag(je.lastUpdatedBy)
                            }
                        }
                    }
                }
            }
            2 -> {
                val sections = remember(state.statements, lang) {
                    FinancialStatementEngine.toDisplaySections(state.statements, lang)
                }
                val trialBalanceSection = sections[0]
                val pnlSection = sections[1]
                val balanceSheetSection = sections[2]
                val cashFlowSection = sections[3]

                fun exportPdf(title: String, exportSections: List<Pair<String, List<Pair<String, String>>>>) {
                    ExportManager.exportFinancialStatementsPdfAndShare(
                        context = context,
                        shop = state.activeShop,
                        reportTitle = title,
                        sections = exportSections
                    ).onFailure { err ->
                        Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
                }

                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Button(
                            onClick = {
                                exportPdf(
                                    title = "Financial Statements",
                                    exportSections = sections
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("export_all_statements_pdf_button")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export All Statements (PDF)", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    item {
                        StatementCard(
                            title = trialBalanceSection.first,
                            rows = trialBalanceSection.second,
                            onExportPdf = { exportPdf("Trial Balance", listOf(trialBalanceSection)) },
                            exportTestTag = "export_trial_balance_pdf"
                        )
                    }
                    item {
                        StatementCard(
                            title = pnlSection.first,
                            rows = pnlSection.second,
                            onExportPdf = { exportPdf("Profit and Loss Statement", listOf(pnlSection)) },
                            exportTestTag = "export_pnl_pdf"
                        )
                    }
                    item {
                        StatementCard(
                            title = balanceSheetSection.first,
                            rows = balanceSheetSection.second,
                            onExportPdf = { exportPdf("Balance Sheet", listOf(balanceSheetSection)) },
                            exportTestTag = "export_balance_sheet_pdf"
                        )
                    }
                    item {
                        StatementCard(
                            title = cashFlowSection.first,
                            rows = cashFlowSection.second,
                            onExportPdf = { exportPdf("Cash Flow Summary", listOf(cashFlowSection)) },
                            exportTestTag = "export_cash_flow_pdf"
                        )
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
            3 -> {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (auditUpdatedByFilter == "ALL") "Accounting & System Audit Trail (${state.auditLogs.size})"
                                else "Showing ${filteredAuditLogs.size} of ${state.auditLogs.size} Audit Logs",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            ReportFilterDropdown(
                                label = "Updated By",
                                selectedValue = if (auditUpdatedByFilter == "ALL") "All Users" else auditUpdatedByFilter,
                                icon = Icons.Filled.Person,
                                options = auditUpdatedByOptions,
                                selectedKey = auditUpdatedByFilter,
                                isActive = auditUpdatedByFilter != "ALL",
                                onSelect = { auditUpdatedByFilter = it },
                                testTag = "audit_updated_by_filter",
                                compact = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (state.auditLogs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                Icons.Filled.AccountBalance,
                                "No audit logs yet",
                                "Every transaction, edit, and deletion is recorded here."
                            )
                        }
                    } else if (filteredAuditLogs.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EmptyStateCard(
                                    Icons.Filled.AccountBalance,
                                    "No matching audit logs",
                                    "No audit entries matched Updated By: $auditUpdatedByFilter."
                                )
                                OutlinedButton(onClick = { auditUpdatedByFilter = "ALL" }) {
                                    Text("Show All Audit Logs")
                                }
                            }
                        }
                    } else {
                        items(filteredAuditLogs, key = { it.id }) { log ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = CardDefaults.outlinedCardBorder(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${log.module} • ${log.action}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        StatusPill(log.actorRole, CobaltBlue)
                                    }
                                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                                    if (log.reason.isNotBlank()) {
                                        Text("Reason: ${log.reason}", style = MaterialTheme.typography.labelSmall, color = RoyalBlue)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        LastUpdatedByTag(log.lastUpdatedBy)
                                        log.createdAt?.toDate()?.time?.let { t ->
                                            Text(MoneyUtils.formatDateTime(t), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

    // Add Custom Ledger Account Dialog
    if (showAddAccountDialog) {
        var code by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var acctType by remember { mutableStateOf(AccountType.ASSET) }
        var subType by remember { mutableStateOf("BANK") }
        AlertDialog(
            onDismissRequest = { showAddAccountDialog = false },
            title = { Text("Add Ledger Account") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = code, onValueChange = { code = it },
                        label = { Text("Account Code * (e.g., 1025)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_account_code_input")
                    )
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("Account Name * (e.g., City Bank)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_account_name_input")
                    )
                    Text("Account Type", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccountType.entries.forEach { t ->
                            FilterChip(selected = acctType == t, onClick = { acctType = t }, label = { Text(t.name) })
                        }
                    }
                    OutlinedTextField(
                        value = subType, onValueChange = { subType = it },
                        label = { Text("Sub-Type (e.g., BANK, MFS, CASH, EXPENSE)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = code.isNotBlank() && name.isNotBlank(),
                    onClick = {
                        onAddAccount(code, name, acctType, subType)
                        showAddAccountDialog = false
                    },
                    modifier = Modifier.testTag("confirm_add_account_button")
                ) { Text("Create Account") }
            },
            dismissButton = { TextButton(onClick = { showAddAccountDialog = false }) { Text("Cancel") } }
        )
    }

    // Confirm Delete Ledger Account (only when 0 transactions & 0 balance)
    accountPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { accountPendingDelete = null },
            title = { Text("Delete Account ${target.code}?") },
            text = {
                Text("Permanently remove '${target.name}' from the Chart of Accounts? This account has zero transactions and a ৳0.00 balance.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        onDeleteAccount(target.id)
                        accountPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { accountPendingDelete = null }) { Text("Cancel") } }
        )
    }

    // Informative Dialog when Account Already Has Transactions
    blockedDeleteAccount?.let { target ->
        AlertDialog(
            onDismissRequest = { blockedDeleteAccount = null },
            title = { Text("Cannot Delete ${target.code}") },
            text = {
                Text("'${target.name}' already has recorded transactions or a non-zero balance (${MoneyUtils.formatBdt(target.balancePaisa, lang)}). Only accounts with zero transactions can be deleted.")
            },
            confirmButton = {
                Button(onClick = { blockedDeleteAccount = null }) { Text("OK") }
            }
        )
    }

    // Confirm Single / Bulk Journal Deletion
    if (pendingDeleteJournalIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteJournalIds = emptyList() },
            title = { Text("Delete ${pendingDeleteJournalIds.size} Journal Entry(ies)?") },
            text = {
                Text("Deleting posted journal entries automatically rolls back their debit/credit impact on ledger account balances so the Trial Balance remains balanced.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        onDeleteJournals(pendingDeleteJournalIds)
                        selectedJournalIds = selectedJournalIds - pendingDeleteJournalIds.toSet()
                        if (selectedJournalIds.isEmpty()) journalSelectionMode = false
                        pendingDeleteJournalIds = emptyList()
                    },
                    modifier = Modifier.testTag("confirm_delete_journals_button")
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteJournalIds = emptyList() }) { Text("Cancel") } }
        )
    }

    if (showJournalDialog) {
        var debitCode by remember { mutableStateOf(ChartOfAccountsDefaults.CASH) }
        var creditCode by remember { mutableStateOf(ChartOfAccountsDefaults.EQUITY) }
        var amountText by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJournalDialog = false },
            title = { Text("Post Balanced Journal Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Debit Account", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.accounts.forEach { a ->
                            FilterChip(selected = debitCode == a.code, onClick = { debitCode = a.code }, label = { Text("${a.code} ${a.name.take(12)}") })
                        }
                    }
                    Text("Credit Account", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.accounts.forEach { a ->
                            FilterChip(selected = creditCode == a.code, onClick = { creditCode = a.code }, label = { Text("${a.code} ${a.name.take(12)}") })
                        }
                    }
                    OutlinedTextField(
                        value = amountText, onValueChange = { amountText = it },
                        label = { Text("Amount (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Narration / Description") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyUtils.bdtToPaisa(amountText)
                    if (amt > 0L && desc.isNotBlank() && debitCode != creditCode) {
                        onPostManualJournal(debitCode, creditCode, amt, desc)
                        showJournalDialog = false
                    }
                }) { Text("Post Entry") }
            },
            dismissButton = { TextButton(onClick = { showJournalDialog = false }) { Text("Cancel") } }
        )
    }

    if (showTransferDialog) {
        var fromCode by remember { mutableStateOf(paymentMethods.firstOrNull()?.code ?: "CASH") }
        var toCode by remember { mutableStateOf(paymentMethods.getOrNull(1)?.code ?: paymentMethods.firstOrNull()?.code ?: "BANK") }
        var amtText by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("Internal fund transfer") }
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Internal Fund Transfer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("From Payment Method", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        paymentMethods.forEach { pm ->
                            FilterChip(selected = fromCode == pm.code, onClick = { fromCode = pm.code }, label = { Text(pm.label) })
                        }
                    }
                    Text("To Payment Method", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        paymentMethods.forEach { pm ->
                            FilterChip(selected = toCode == pm.code, onClick = { toCode = pm.code }, label = { Text(pm.label) })
                        }
                    }
                    OutlinedTextField(
                        value = amtText, onValueChange = { amtText = it },
                        label = { Text("Amount (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyUtils.bdtToPaisa(amtText)
                    if (amt > 0L && fromCode != toCode) {
                        onTransferFunds(fromCode, toCode, amt, note)
                        showTransferDialog = false
                    }
                }) { Text("Transfer") }
            },
            dismissButton = { TextButton(onClick = { showTransferDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpensesScreen(
    state: ErpUiState,
    onBack: () -> Unit,
    onCreateExpense: (category: String, desc: String, amountPaisa: Long, method: String, receiptRef: String, payNow: Boolean, initialPaidPaisa: Long?) -> Unit,
    onAdvanceExpense: (expenseId: String, action: String, methodCode: String, payAmountPaisa: Long?) -> Unit,
    onUpdateExpense: (expenseId: String, description: String, receiptRef: String, paymentMethod: String, reason: String) -> Unit = { _, _, _, _, _ -> },
    onDeleteExpenses: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val paymentMethods = remember(state.activeShop.paymentMethods) { state.activeShop.effectivePaymentMethods() }
    val canDeleteExpenses = PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_EXPENSES, state.activeShop.rolePermissions)
    var showAddDialog by remember { mutableStateOf(false) }
    var payingExpense by remember { mutableStateOf<ExpenseRecord?>(null) }

    // Single & Multi-Select Delete for Expenses
    var selectionMode by remember { mutableStateOf(false) }
    var selectedExpenseIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteIds by remember { mutableStateOf<List<String>>(emptyList()) }

    // Mini Dashboard & Filter State
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var monthFilter by remember { mutableStateOf("ALL") }
    var categoryFilter by remember { mutableStateOf("ALL") }
    var updatedByFilter by remember { mutableStateOf("ALL") }

    val updatedByOptions = remember(state.expenses, state.staff, state.activeUserDisplayName) {
        collectUpdatedByOptions(
            recordValues = state.expenses.map { it.lastUpdatedBy },
            staffNames = state.staff.map { it.name },
            activeUserName = state.activeUserDisplayName
        )
    }

    val monthOptions = remember(state.expenses) {
        InventoryReportEngine.collectMonthOptions(state.expenses.map { it.dateEpochMs })
    }
    val categoryCounts = remember(state.expenses) {
        state.expenses
            .groupBy { it.category.ifBlank { "General" } }
            .mapValues { it.value.size }
            .toList()
            .sortedByDescending { it.second }
    }
    val nonRejectedExpenses = remember(state.expenses) {
        state.expenses.filter { it.status != ExpenseStatus.REJECTED.name }
    }
    val todayExpenses = remember(nonRejectedExpenses) {
        val (todayStart, todayEnd) = MoneyUtils.dateRangeForPeriod(DashboardPeriod.TODAY)
        nonRejectedExpenses.filter { it.dateEpochMs in todayStart..todayEnd }
    }
    val todayExpensePaisa = remember(todayExpenses) { todayExpenses.sumOf { it.amountPaisa } }
    val thisMonthExpensePaisa = remember(nonRejectedExpenses) {
        val (monthStart, monthEnd) = MoneyUtils.dateRangeForPeriod(DashboardPeriod.THIS_MONTH)
        nonRejectedExpenses.filter { it.dateEpochMs in monthStart..monthEnd }.sumOf { it.amountPaisa }
    }
    val paidExpenses = remember(state.expenses) { state.expenses.filter { it.status == ExpenseStatus.PAID.name } }
    val paidExpensePaisa = remember(nonRejectedExpenses) { nonRejectedExpenses.sumOf { it.effectivePaidPaisa() } }
    val pendingExpenses = remember(state.expenses) {
        state.expenses.filter {
            it.status == ExpenseStatus.SUBMITTED.name ||
                it.status == ExpenseStatus.DRAFT.name ||
                it.status == ExpenseStatus.APPROVED.name ||
                it.status == ExpenseStatus.UNPAID.name ||
                it.status == ExpenseStatus.PARTIAL_PAID.name
        }
    }
    val pendingExpensePaisa = remember(pendingExpenses) { pendingExpenses.sumOf { it.effectiveDuePaisa() } }

    val hasActiveFilters = searchQuery.isNotBlank() ||
        statusFilter != "ALL" ||
        monthFilter != "ALL" ||
        categoryFilter != "ALL" ||
        updatedByFilter != "ALL"

    val filteredExpenses = remember(state.expenses, state.activeShop.paymentMethods, searchQuery, statusFilter, monthFilter, categoryFilter, updatedByFilter) {
        val q = searchQuery.trim()
        state.expenses.filter { exp ->
            val matchStatus = when (statusFilter) {
                "ALL" -> true
                "PENDING" -> exp.status == ExpenseStatus.SUBMITTED.name ||
                    exp.status == ExpenseStatus.DRAFT.name ||
                    exp.status == ExpenseStatus.APPROVED.name ||
                    exp.status == ExpenseStatus.UNPAID.name ||
                    exp.status == ExpenseStatus.PARTIAL_PAID.name
                else -> exp.status == statusFilter
            }
            val matchMonth = InventoryReportEngine.matchesMonth(exp.dateEpochMs, monthFilter)
            val matchCategory = categoryFilter == "ALL" ||
                exp.category.ifBlank { "General" }.equals(categoryFilter, ignoreCase = true)
            val matchUpdatedBy = matchesUpdatedBy(exp.lastUpdatedBy, updatedByFilter)
            val resolvedMethodLabel = when (exp.paymentMethod.uppercase()) {
                "UNPAID" -> "Unpaid"
                "SPLIT" -> "Split"
                "" -> "Cash"
                else -> state.activeShop.resolvePaymentMethod(exp.paymentMethod).label
            }
            val matchQuery = q.isBlank() ||
                exp.expenseNumber.contains(q, ignoreCase = true) ||
                exp.category.contains(q, ignoreCase = true) ||
                exp.description.contains(q, ignoreCase = true) ||
                exp.receiptRef.contains(q, ignoreCase = true) ||
                exp.paymentMethod.contains(q, ignoreCase = true) ||
                resolvedMethodLabel.contains(q, ignoreCase = true) ||
                exp.lastUpdatedBy.contains(q, ignoreCase = true)
            matchStatus && matchMonth && matchCategory && matchUpdatedBy && matchQuery
        }
    }
    val filteredTotalPaisa = remember(filteredExpenses) {
        filteredExpenses.filter { it.status != ExpenseStatus.REJECTED.name }.sumOf { it.amountPaisa }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            SubScreenTopBar(
                title = ErpStrings.expenses(lang),
                onBack = onBack,
                actions = {
                    if (state.expenses.isNotEmpty() && canDeleteExpenses) {
                        TextButton(
                            onClick = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedExpenseIds = emptySet()
                            },
                            modifier = Modifier.testTag("expenses_select_mode_button")
                        ) {
                            Icon(Icons.Filled.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (selectionMode) "Done" else "Select")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!selectionMode) {
                SmallFloatingActionButton(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_expense_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Add Expense",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 5.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // 1. Mini Dashboard Banner (Today, This Month, Paid & Pending Breakdown)
            item(key = "expense_mini_dashboard") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth().testTag("expense_mini_dashboard")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(RoyalBlue, CobaltBlue)))
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Today's Expenses",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.82f)
                                    )
                                    Text(
                                        text = MoneyUtils.formatBdt(todayExpensePaisa, lang),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${todayExpenses.size} Today • ${state.expenses.size} Total Records",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.86f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val isPendingSelected = statusFilter == "PENDING"
                                Surface(
                                    onClick = {
                                        if (pendingExpenses.isNotEmpty()) {
                                            statusFilter = if (isPendingSelected) "ALL" else "PENDING"
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (pendingExpenses.isNotEmpty()) {
                                        if (isPendingSelected) Color(0xFFF59E0B).copy(alpha = 0.40f) else Color.White.copy(alpha = 0.18f)
                                    } else {
                                        Color(0xFF34D399).copy(alpha = 0.25f)
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (pendingExpenses.isNotEmpty()) Color(0xFFFDE68A) else Color(0xFF34D399)
                                                )
                                        )
                                        Text(
                                            text = if (pendingExpenses.isNotEmpty()) "${pendingExpenses.size} Pending" else "All Paid",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            // 3-Column Mini KPI Strip (This Month, Paid, Pending — tappable to quick-filter)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    onClick = {
                                        statusFilter = "ALL"
                                        categoryFilter = "ALL"
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.13f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                    modifier = Modifier.weight(1f).testTag("expense_kpi_month")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = MoneyUtils.formatBdt(thisMonthExpensePaisa, lang, compact = true),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "This Month",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                val paidSelected = statusFilter == ExpenseStatus.PAID.name
                                Surface(
                                    onClick = {
                                        statusFilter = if (paidSelected) "ALL" else ExpenseStatus.PAID.name
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (paidSelected) Color(0xFF34D399).copy(alpha = 0.30f) else Color.White.copy(alpha = 0.13f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (paidSelected) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.18f)
                                    ),
                                    modifier = Modifier.weight(1f).testTag("expense_kpi_paid")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = MoneyUtils.formatBdt(paidExpensePaisa, lang, compact = true),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color(0xFFA7F3D0),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Paid (${paidExpenses.size})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                val pendingSelected = statusFilter == "PENDING"
                                Surface(
                                    onClick = {
                                        statusFilter = if (pendingSelected) "ALL" else "PENDING"
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (pendingSelected) Color(0xFFF59E0B).copy(alpha = 0.32f) else Color.White.copy(alpha = 0.13f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (pendingSelected) Color(0xFFFDE68A) else Color.White.copy(alpha = 0.18f)
                                    ),
                                    modifier = Modifier.weight(1f).testTag("expense_kpi_pending")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = MoneyUtils.formatBdt(pendingExpensePaisa, lang, compact = true),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color(0xFFFDE68A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Pending (${pendingExpenses.size})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Single-Line Search + Status + Month + Category + Updated By Filters
            item(key = "expenses_filter_bar") {
                var statusMenuExpanded by remember { mutableStateOf(false) }
                var monthMenuExpanded by remember { mutableStateOf(false) }
                var categoryMenuExpanded by remember { mutableStateOf(false) }
                var updatedByMenuExpanded by remember { mutableStateOf(false) }

                val statusChipText = when (statusFilter) {
                    "ALL" -> "Status"
                    "PENDING" -> "Pending"
                    ExpenseStatus.PAID.name -> "Paid"
                    ExpenseStatus.PARTIAL_PAID.name -> "Partial"
                    ExpenseStatus.SUBMITTED.name -> "Submitted"
                    ExpenseStatus.APPROVED.name -> "Approved"
                    ExpenseStatus.UNPAID.name -> "Unpaid"
                    ExpenseStatus.REJECTED.name -> "Rejected"
                    else -> statusFilter
                }
                val statusAccent = when (statusFilter) {
                    ExpenseStatus.PAID.name -> EmeraldSuccess
                    ExpenseStatus.REJECTED.name -> CrimsonAlert
                    "PENDING", ExpenseStatus.SUBMITTED.name, ExpenseStatus.UNPAID.name, ExpenseStatus.PARTIAL_PAID.name -> AmberWarning
                    ExpenseStatus.APPROVED.name -> CobaltBlue
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val monthChipText = if (monthFilter == "ALL") {
                    "Month"
                } else {
                    InventoryReportEngine.formatMonthLabel(monthFilter)
                }
                val categoryChipText = if (categoryFilter == "ALL") "Category" else categoryFilter
                val updatedByChipText = if (updatedByFilter == "ALL") "User" else updatedByFilter

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Compact Search Input
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (searchQuery.isNotBlank()) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .width(142.dp)
                            .height(36.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search expenses",
                                tint = if (searchQuery.isNotBlank()) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(RoyalBlue),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("expense_search_input")
                                )
                            }
                            if (searchQuery.isNotBlank()) {
                                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Clear search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Status Dropdown Pill
                    Box {
                        val isStatusActive = statusFilter != "ALL"
                        Surface(
                            onClick = { statusMenuExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isStatusActive) statusAccent.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isStatusActive) statusAccent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("expense_status_filter")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = statusChipText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isStatusActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isStatusActive) statusAccent else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Filter by status",
                                    tint = if (isStatusActive) statusAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = statusMenuExpanded,
                            onDismissRequest = { statusMenuExpanded = false }
                        ) {
                            listOf(
                                Triple("ALL", "All Status (${state.expenses.size})", MaterialTheme.colorScheme.onSurface),
                                Triple(ExpenseStatus.PAID.name, "Paid (${paidExpenses.size})", EmeraldSuccess),
                                Triple("PENDING", "Pending (${pendingExpenses.size})", AmberWarning),
                                Triple(ExpenseStatus.PARTIAL_PAID.name, "Partial Paid", AmberWarning),
                                Triple(ExpenseStatus.SUBMITTED.name, "Submitted", AmberWarning),
                                Triple(ExpenseStatus.APPROVED.name, "Approved", CobaltBlue),
                                Triple(ExpenseStatus.UNPAID.name, "Unpaid", AmberWarning),
                                Triple(ExpenseStatus.REJECTED.name, "Rejected", CrimsonAlert)
                            ).forEach { (key, label, tint) ->
                                val selected = statusFilter == key
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) tint else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    trailingIcon = if (selected) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp)) }
                                    } else null,
                                    onClick = {
                                        statusFilter = key
                                        statusMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Month Dropdown Pill
                    Box {
                        val isMonthActive = monthFilter != "ALL"
                        Surface(
                            onClick = { monthMenuExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isMonthActive) RoyalBlue.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isMonthActive) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("expense_month_filter")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = monthChipText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isMonthActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isMonthActive) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Filter by month",
                                    tint = if (isMonthActive) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = monthMenuExpanded,
                            onDismissRequest = { monthMenuExpanded = false }
                        ) {
                            monthOptions.forEach { (monthKey, monthLabel) ->
                                val selected = monthFilter == monthKey
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            monthLabel,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    trailingIcon = if (selected) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(15.dp)) }
                                    } else null,
                                    onClick = {
                                        monthFilter = monthKey
                                        monthMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Category Dropdown Pill
                    Box {
                        val isCatActive = categoryFilter != "ALL"
                        Surface(
                            onClick = { categoryMenuExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCatActive) RoyalBlue.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isCatActive) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("expense_category_filter")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = categoryChipText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isCatActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCatActive) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 96.dp)
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Filter by category",
                                    tint = if (isCatActive) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = categoryMenuExpanded,
                            onDismissRequest = { categoryMenuExpanded = false }
                        ) {
                            val allSelected = categoryFilter == "ALL"
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "All Categories (${state.expenses.size})",
                                        fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (allSelected) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                trailingIcon = if (allSelected) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(15.dp)) }
                                } else null,
                                onClick = {
                                    categoryFilter = "ALL"
                                    categoryMenuExpanded = false
                                }
                            )
                            categoryCounts.forEach { (catName, count) ->
                                val selected = categoryFilter.equals(catName, ignoreCase = true)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "$catName ($count)",
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    trailingIcon = if (selected) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(15.dp)) }
                                    } else null,
                                    onClick = {
                                        categoryFilter = catName
                                        categoryMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Updated By Dropdown Pill
                    Box {
                        val isUserActive = updatedByFilter != "ALL"
                        Surface(
                            onClick = { updatedByMenuExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isUserActive) RoyalBlue.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isUserActive) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("expense_updated_by_filter")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = "Filter by updated user",
                                    tint = if (isUserActive) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = updatedByChipText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isUserActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isUserActive) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 92.dp)
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = if (isUserActive) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = updatedByMenuExpanded,
                            onDismissRequest = { updatedByMenuExpanded = false }
                        ) {
                            updatedByOptions.forEach { (key, label) ->
                                val selected = key == updatedByFilter
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    trailingIcon = if (selected) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(15.dp)) }
                                    } else null,
                                    onClick = {
                                        updatedByFilter = key
                                        updatedByMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (selectionMode && canDeleteExpenses) {
                item {
                    Surface(
                        color = CrimsonAlert.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${selectedExpenseIds.size} selected", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = {
                                    val visibleIds = filteredExpenses.map { it.id }.toSet()
                                    selectedExpenseIds = if (visibleIds.isNotEmpty() && visibleIds.all { it in selectedExpenseIds }) {
                                        selectedExpenseIds - visibleIds
                                    } else {
                                        selectedExpenseIds + visibleIds
                                    }
                                }) {
                                    val allVisibleSelected = filteredExpenses.isNotEmpty() && filteredExpenses.all { it.id in selectedExpenseIds }
                                    Text(if (allVisibleSelected) "Clear" else "Select All")
                                }
                                Button(
                                    enabled = selectedExpenseIds.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                                    onClick = { pendingDeleteIds = selectedExpenseIds.toList() },
                                    modifier = Modifier.testTag("expenses_bulk_delete_button")
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete (${selectedExpenseIds.size})")
                                }
                            }
                        }
                    }
                }
            }

            // 3. List Header with Count + Filtered Sum + Reset
            item(key = "expenses_list_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Expenses",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = if (hasActiveFilters) "${filteredExpenses.size} of ${state.expenses.size}" else "${state.expenses.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (hasActiveFilters) {
                            Text(
                                text = MoneyUtils.formatBdt(filteredTotalPaisa, lang, compact = true),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = CrimsonAlert
                            )
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                TextButton(
                                    onClick = {
                                        searchQuery = ""
                                        statusFilter = "ALL"
                                        monthFilter = "ALL"
                                        categoryFilter = "ALL"
                                        updatedByFilter = "ALL"
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.height(26.dp).testTag("expense_reset_filters")
                                ) {
                                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("Reset", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            Text(
                                text = "Total: ${MoneyUtils.formatBdt(filteredTotalPaisa, lang, compact = true)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (filteredExpenses.isEmpty()) {
                item {
                    EmptyStateCard(
                        Icons.AutoMirrored.Filled.ReceiptLong,
                        if (hasActiveFilters) "No matching expenses" else "No expenses logged",
                        if (hasActiveFilters) "Try adjusting your search, status, month, or category filter."
                        else "Record shop rent, electricity, salary, or transport expenses with automatic double-entry posting."
                    )
                }
            } else {
                items(filteredExpenses, key = { it.id }) { exp ->
                    val isChecked = exp.id in selectedExpenseIds
                    val accentColor = statusColorFor(exp.status)
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = if (isChecked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = selectionMode) {
                                selectedExpenseIds = if (isChecked) selectedExpenseIds - exp.id else selectedExpenseIds + exp.id
                            }
                            .testTag("expense_card_${exp.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            // Left color-coded status accent bar
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .fillMaxHeight()
                                    .background(accentColor)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                // Row 1: Expense # + Category | Status + Delete
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selectionMode) {
                                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { checked ->
                                                    selectedExpenseIds = if (checked) selectedExpenseIds + exp.id else selectedExpenseIds - exp.id
                                                },
                                                modifier = Modifier.size(28.dp).padding(end = 4.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${exp.expenseNumber} • ${exp.category}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 16.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        StatusPill(exp.status.replace("_", " "), accentColor)
                                        if (!selectionMode && canDeleteExpenses) {
                                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                                IconButton(
                                                    onClick = { pendingDeleteIds = listOf(exp.id) },
                                                    modifier = Modifier.size(24.dp).testTag("delete_expense_${exp.id}")
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Expense", tint = CrimsonAlert, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                        }
                                    }
                                }

                                // Row 2: Ref & Description (if present)
                                val metaNotes = buildString {
                                    if (exp.receiptRef.isNotBlank()) {
                                        append("Ref: ")
                                        append(exp.receiptRef)
                                    }
                                    if (exp.description.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(exp.description)
                                    }
                                }
                                if (metaNotes.isNotBlank()) {
                                    Text(
                                        text = metaNotes,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                // Row 3: Paid • Due • Date
                                val paidAmt = exp.effectivePaidPaisa()
                                val dueAmt = exp.effectiveDuePaisa()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Paid ${MoneyUtils.formatBdt(paidAmt, lang, compact = true)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (paidAmt > 0L) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "Due ${MoneyUtils.formatBdt(dueAmt, lang, compact = true)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.5.sp,
                                            fontWeight = if (dueAmt > 0L) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (dueAmt > 0L) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "• ${MoneyUtils.formatDateTime(exp.dateEpochMs)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Row 3: Updated By (Left) + Compact Action Buttons (Right)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                                    ) {
                                        if (exp.lastUpdatedBy.isNotBlank()) {
                                            Icon(
                                                imageVector = Icons.Filled.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = exp.lastUpdatedBy,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (!selectionMode) {
                                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                val compactPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                                                val btnShape = RoundedCornerShape(7.dp)
                                                if (exp.status == ExpenseStatus.SUBMITTED.name || exp.status == ExpenseStatus.DRAFT.name) {
                                                    Button(
                                                        onClick = { onAdvanceExpense(exp.id, "APPROVE", "CASH", null) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(24.dp)
                                                    ) { Text("Approve", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) }
                                                    OutlinedButton(
                                                        onClick = { onAdvanceExpense(exp.id, "REJECT", "CASH", null) },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(24.dp)
                                                    ) { Text("Reject", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) }
                                                }
                                                if (
                                                    exp.status == ExpenseStatus.APPROVED.name ||
                                                    exp.status == ExpenseStatus.UNPAID.name ||
                                                    exp.status == ExpenseStatus.PARTIAL_PAID.name
                                                ) {
                                                    Button(
                                                        onClick = { payingExpense = exp },
                                                        shape = btnShape,
                                                        contentPadding = compactPadding,
                                                        modifier = Modifier.height(24.dp).testTag("pay_expense_${exp.id}")
                                                    ) {
                                                        Text(
                                                            if (exp.status == ExpenseStatus.PARTIAL_PAID.name) "Pay Due" else "Pay",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        ExportManager.exportExpensePdfAndShare(context, state.activeShop, exp, lang).onFailure { err ->
                                                            Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                                        }
                                                    },
                                                    shape = btnShape,
                                                    contentPadding = compactPadding,
                                                    modifier = Modifier.height(24.dp).testTag("pdf_expense_${exp.id}")
                                                ) {
                                                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(12.dp))
                                                    Spacer(Modifier.width(3.dp))
                                                    Text("PDF", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    // Confirm Single / Bulk Expense Deletion
    if (pendingDeleteIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = emptyList() },
            title = { Text("Delete ${pendingDeleteIds.size} Expense Record(s)?") },
            text = {
                Text("This permanently deletes the selected expense(s) along with ALL related journal entries and payments — automatically rolling back Cash/Bank/MFS and expense ledger balances.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        onDeleteExpenses(pendingDeleteIds)
                        selectedExpenseIds = selectedExpenseIds - pendingDeleteIds.toSet()
                        if (selectedExpenseIds.isEmpty()) selectionMode = false
                        pendingDeleteIds = emptyList()
                    },
                    modifier = Modifier.testTag("confirm_delete_expenses_button")
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteIds = emptyList() }) { Text("Cancel") } }
        )
    }

    payingExpense?.let { exp ->
        val alreadyPaidPaisa = exp.effectivePaidPaisa()
        val remainingDuePaisa = exp.effectiveDuePaisa().coerceAtLeast(1L)
        var methodCode by remember(exp.id) {
            val initialMethod = exp.paymentMethod
                .takeIf { code -> paymentMethods.any { it.code.equals(code, ignoreCase = true) } }
                ?: paymentMethods.firstOrNull()?.code
                ?: "CASH"
            mutableStateOf(initialMethod)
        }
        var amountText by remember(exp.id) { mutableStateOf(MoneyUtils.paisaToEditableBdt(remainingDuePaisa)) }

        val enteredPaisa = MoneyUtils.bdtToPaisa(amountText)
        val isValidAmount = enteredPaisa in 1L..remainingDuePaisa
        val isPartialPay = isValidAmount && enteredPaisa < remainingDuePaisa
        val isOverDue = enteredPaisa > remainingDuePaisa

        Dialog(
            onDismissRequest = { payingExpense = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 440.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(RoyalBlue.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = RoyalBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Pay Expense",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${exp.expenseNumber} • ${exp.category}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { payingExpense = null },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", modifier = Modifier.size(19.dp))
                        }
                    }

                    // Scrollable Body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Amount Summary Strip
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Total Bill",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        MoneyUtils.formatBdt(exp.amountPaisa, lang),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                                if (alreadyPaidPaisa > 0L) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            "Paid",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            MoneyUtils.formatBdt(alreadyPaidPaisa, lang),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = EmeraldSuccess,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        "Payable Due",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        MoneyUtils.formatBdt(remainingDuePaisa, lang),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = CrimsonAlert,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Clean Amount Input Field (supports full or partial amount directly)
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("Payment Amount (BDT)") },
                            prefix = {
                                Text(
                                    "৳ ",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = RoyalBlue
                                )
                            },
                            trailingIcon = {
                                if (amountText.isNotEmpty()) {
                                    IconButton(onClick = { amountText = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear amount", modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            placeholder = { Text("0.00") },
                            supportingText = if (isOverDue) {
                                {
                                    Text(
                                        "Cannot exceed payable due (${MoneyUtils.formatBdt(remainingDuePaisa, lang)})",
                                        color = CrimsonAlert
                                    )
                                }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            isError = isOverDue,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("expense_pay_amount_input")
                        )

                        // Payment Method Grid (All visible without horizontal scrolling)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Payment Method",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                paymentMethods.forEach { pm ->
                                    val selected = methodCode == pm.code
                                    Surface(
                                        onClick = { methodCode = pm.code },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) RoyalBlue.copy(alpha = 0.14f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        border = BorderStroke(
                                            if (selected) 1.4.dp else 1.dp,
                                            if (selected) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier.testTag("expense_pay_method_${pm.code}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = RoyalBlue,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            Text(
                                                text = pm.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Action Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { payingExpense = null },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            enabled = isValidAmount,
                            onClick = {
                                if (isValidAmount) {
                                    onAdvanceExpense(exp.id, "PAY", methodCode, enteredPaisa)
                                    payingExpense = null
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPartialPay) AmberWarning else RoyalBlue
                            ),
                            modifier = Modifier
                                .weight(1.5f)
                                .height(48.dp)
                                .testTag("confirm_expense_pay_button")
                        ) {
                            Text(
                                text = if (isValidAmount) {
                                    "Pay ${MoneyUtils.formatBdt(enteredPaisa, lang)}"
                                } else {
                                    "Pay Expense"
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var category by remember { mutableStateOf(ChartOfAccountsDefaults.EXPENSE_CATEGORIES.first()) }
        var amountText by remember { mutableStateOf("") }
        var paymentType by remember { mutableStateOf("FULL") } // "FULL", "PARTIAL", "UNPAID"
        var partialAmountText by remember { mutableStateOf("") }
        var method by remember { mutableStateOf(paymentMethods.firstOrNull()?.code ?: "CASH") }
        var desc by remember { mutableStateOf("") }
        var receiptRef by remember { mutableStateOf("") }
        var payNow by remember { mutableStateOf(true) }

        val totalPaisa = MoneyUtils.bdtToPaisa(amountText)
        val partialPaisa = MoneyUtils.bdtToPaisa(partialAmountText)
        val partialValid = paymentType != "PARTIAL" || (totalPaisa > 0L && partialPaisa in 1L until totalPaisa)
        val canSave = totalPaisa > 0L && partialValid

        Dialog(
            onDismissRequest = { showAddDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "New Shop Expense",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { showAddDialog = false },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", modifier = Modifier.size(19.dp))
                        }
                    }

                    // Body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Category", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChartOfAccountsDefaults.EXPENSE_CATEGORIES.forEach { cat ->
                                FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                            }
                        }

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("Total Amount (BDT)") },
                            prefix = {
                                Text(
                                    "৳ ",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = RoyalBlue
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_expense_amount_input")
                        )

                        // Clean 3-way Payment Type Segmented Control
                        Text("Payment Option", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val options = listOf(
                                    Triple("FULL", "Full Paid", EmeraldSuccess),
                                    Triple("PARTIAL", "Partial", AmberWarning),
                                    Triple("UNPAID", "Unpaid", CrimsonAlert)
                                )
                                options.forEach { (key, label, activeColor) ->
                                    val selected = paymentType == key
                                    Surface(
                                        onClick = {
                                            paymentType = key
                                            if (key == "PARTIAL" && partialAmountText.isBlank() && totalPaisa >= 200L) {
                                                partialAmountText = MoneyUtils.paisaToEditableBdt(totalPaisa / 2L)
                                            }
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (selected) activeColor else Color.Transparent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .testTag(
                                                when (key) {
                                                    "FULL" -> "new_expense_type_full"
                                                    "PARTIAL" -> "new_expense_type_partial"
                                                    else -> "new_expense_type_unpaid"
                                                }
                                            )
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (paymentType == "PARTIAL") {
                            OutlinedTextField(
                                value = partialAmountText,
                                onValueChange = { partialAmountText = it },
                                label = { Text("Paid Now (BDT)") },
                                prefix = {
                                    Text(
                                        "৳ ",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = AmberWarning
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                isError = partialAmountText.isNotBlank() && totalPaisa > 0L && !partialValid,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("new_expense_partial_amount_input")
                            )
                            if (totalPaisa >= 400L) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        "25%" to (totalPaisa / 4L),
                                        "50%" to (totalPaisa / 2L),
                                        "75%" to ((totalPaisa * 3L) / 4L)
                                    ).forEach { (pctLabel, pctVal) ->
                                        val isChosen = partialPaisa == pctVal
                                        Surface(
                                            onClick = { partialAmountText = MoneyUtils.paisaToEditableBdt(pctVal) },
                                            shape = RoundedCornerShape(9.dp),
                                            color = if (isChosen) AmberWarning.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isChosen) AmberWarning else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = pctLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isChosen) AmberWarning else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (totalPaisa > 0L) {
                                val rem = maxOf(0L, totalPaisa - partialPaisa)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = (if (partialValid) AmberWarning else CrimsonAlert).copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (partialValid) {
                                            "Partial Paid • Remaining Due: ${MoneyUtils.formatBdt(rem, lang)}"
                                        } else {
                                            "Enter amount less than ${MoneyUtils.formatBdt(totalPaisa, lang)}"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (partialValid) AmberWarning else CrimsonAlert,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        if (paymentType != "UNPAID") {
                            Text("Payment Method", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                paymentMethods.forEach { pm ->
                                    val selected = method == pm.code
                                    Surface(
                                        onClick = { method = pm.code },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) RoyalBlue.copy(alpha = 0.14f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        border = BorderStroke(
                                            if (selected) 1.4.dp else 1.dp,
                                            if (selected) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (selected) {
                                                Icon(Icons.Filled.Check, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(14.dp))
                                            }
                                            Text(
                                                text = pm.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = desc,
                            onValueChange = { desc = it },
                            label = { Text("Description") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = receiptRef,
                            onValueChange = { receiptRef = it },
                            label = { Text("Receipt / Voucher Ref") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = payNow, onCheckedChange = { payNow = it })
                            Text("Approve & Post Immediately (if authorized)", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    // Bottom Action Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showAddDialog = false },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            enabled = canSave,
                            onClick = {
                                if (canSave) {
                                    val finalMethod = if (paymentType == "UNPAID") "UNPAID" else method
                                    val initialPaid = when (paymentType) {
                                        "UNPAID" -> 0L
                                        "PARTIAL" -> partialPaisa
                                        else -> totalPaisa
                                    }
                                    onCreateExpense(category, desc, totalPaisa, finalMethod, receiptRef, payNow, initialPaid)
                                    showAddDialog = false
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("save_expense_button")
                        ) {
                            Text("Save Expense", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SubScreenTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("subscreen_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        Row(verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

@Composable
private fun StatementCard(
    title: String,
    rows: List<Pair<String, String>>,
    onExportPdf: (() -> Unit)? = null,
    exportTestTag: String? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                if (onExportPdf != null) {
                    TextButton(
                        onClick = onExportPdf,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = if (exportTestTag != null) Modifier.testTag(exportTestTag) else Modifier
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export $title PDF", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            HorizontalDivider()
            rows.forEachIndexed { idx, (label, value) ->
                val isLast = idx == rows.lastIndex
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        label,
                        style = if (isLast) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                        fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal
                    )
                    Text(
                        value,
                        style = (if (isLast) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall)
                            .copy(fontFamily = MonoFontFamily, fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium)
                    )
                }
            }
        }
    }
}

private enum class JournalFilterCategory(val label: String) {
    ALL("All"),
    SALES("Sales"),
    PURCHASE("Purchase"),
    EXPENSES("Expenses"),
    PAYMENTS("Payments"),
    OPENING("Opening"),
    INVENTORY("Inventory"),
    MANUAL("Manual");

    fun matches(referenceType: String): Boolean {
        val ref = referenceType.trim().uppercase()
        return when (this) {
            ALL -> true
            SALES -> ref == "POS_SALE" || ref == "SALES_DELIVERY" || ref == "SALES_INVOICE" || ref == "SALES_RETURN" || ref.startsWith("SALE")
            PURCHASE -> ref == "PURCHASE_RECEIPT" || ref == "VENDOR_BILL" || ref == "PURCHASE_RETURN" || ref.startsWith("PURCHASE")
            EXPENSES -> ref == "EXPENSE" || ref == "EXPENSE_PAYMENT" || ref.startsWith("EXPENSE")
            PAYMENTS -> ref == "CUSTOMER_PAYMENT" || ref == "VENDOR_PAYMENT" || ref == "INTERNAL_TRANSFER"
            OPENING -> ref == "OPENING" || ref == "OPENING_STOCK" || ref == "OPENING_CONTACT" || ref.startsWith("OPENING")
            INVENTORY -> ref == "STOCK_ADJUSTMENT" || ref == "ADJUSTMENT" || ref == "TRANSFER"
            MANUAL -> ref == "MANUAL" || ref == "REVERSAL"
        }
    }
}
