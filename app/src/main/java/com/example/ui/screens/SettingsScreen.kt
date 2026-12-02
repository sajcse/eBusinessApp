package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.ExportManager
import com.example.data.update.UpdateUiState
import com.example.domain.ErpStrings
import com.example.domain.MoneyUtils
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.ui.components.AppUpdatesSettingsCard
import com.example.ui.components.LastUpdatedByTag
import com.example.ui.components.StatusPill
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoyalBlue

@Composable
fun SettingsScreen(
    state: ErpUiState,
    onBack: () -> Unit,
    onOpenShopCreation: () -> Unit,
    onOpenUserAccess: () -> Unit,
    onOpenAuditTrail: () -> Unit,
    onBuildBackupJson: () -> String,
    onSignOut: () -> Unit,
    onDeleteAccountPermanently: () -> Unit,
    updateState: UpdateUiState = UpdateUiState.Idle,
    configuredUpdateRepo: String = "",
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onSaveUpdateRepo: (String) -> Result<String> = { Result.success(it) }
) {
    val context = LocalContext.current
    val lang = state.language
    val shop = state.activeShop
    val canDeleteClientAccount = PermissionGuard.hasPermission(state.activeRole, Permission.DELETE_CLIENT_ACCOUNT, shop.rolePermissions)

    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(title = ErpStrings.settings(lang), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. Cloud Sync / Demo Mode Status Card
            item {
                val statusAccent = if (state.isDemoMode) AmberWarning else EmeraldSuccess
                Surface(
                    color = statusAccent.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.3f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("cloud_sync_status_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isDemoMode) Icons.Filled.Visibility else Icons.Filled.CloudDone,
                            contentDescription = if (state.isDemoMode) "Demo Mode Active" else "Online Cloud Sync Active",
                            tint = statusAccent,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (state.isDemoMode) "Demo Mode (Local Preview)" else "Online Cloud Sync Active",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusPill(if (state.isDemoMode) "DEMO" else "LIVE", statusAccent)
                            }
                            Text(
                                text = state.userProfile?.email?.ifBlank { state.userNameWithRole } ?: state.userNameWithRole,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (state.isDemoMode) {
                                    "You are exploring a local interactive demo sandbox. Sign in with Google to save & sync your real shop online."
                                } else {
                                    "All shops, sales, purchases, inventory, accounting ledgers, staff, and audit logs are saved online in real time."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 1. Quick Links to Dedicated Administration Menus
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenShopCreation() }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_open_shop_creation_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.Storefront, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(22.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(ErpStrings.shopCreation(lang), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${state.shops.size} shop(s) • Active: ${shop.shopName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LastUpdatedByTag(shop.lastUpdatedBy)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open Shop Creation")
                        }
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUserAccess() }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_open_user_access_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(22.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ErpStrings.userAccess(lang), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${state.staff.size} user(s) • Session: ${state.activeRole.label} • Roles & Delete Access",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open User Access")
                        }
                    }
                }
            }

            // 2. Free In-App APK Updates (GitHub Releases)
            item {
                AppUpdatesSettingsCard(
                    lang = lang,
                    updateState = updateState,
                    configuredRepo = configuredUpdateRepo,
                    onCheckForUpdates = onCheckForUpdates,
                    onOpenUpdateDialog = onOpenUpdateDialog,
                    onSaveRepo = onSaveUpdateRepo
                )
            }

            // 3. Immutable Audit Trail & JSON Backup
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Immutable Audit Trail (${state.auditLogs.size})", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(
                                onClick = {
                                    ExportManager.exportJsonBackupAndShare(context, shop.shopName, onBuildBackupJson())
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Backup JSON", maxLines = 1, softWrap = false)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenAuditTrail,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("settings_view_full_audit_trail_button")
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("View Full Accounting Audit Trail & History")
                        }
                        state.auditLogs.take(6).forEach { log ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${log.module} • ${log.action}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    StatusPill(log.actorRole, EmeraldSuccess)
                                }
                                Text(log.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }

            // 4. Account Session & Danger Zone Permanent Account Deletion
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { showSignOutConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (state.isDemoMode) "Exit Demo & Sign In with Google"
                            else "Sign Out (${state.userProfile?.email.orEmpty()})"
                        )
                    }

                    // Danger Zone: Permanent Account Deletion (Gated by DELETE_CLIENT_ACCOUNT, live accounts only)
                    if (!state.isDemoMode) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CrimsonAlert.copy(alpha = 0.08f)),
                        border = CardDefaults.outlinedCardBorder(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(20.dp))
                                Text("Danger Zone", style = MaterialTheme.typography.titleMedium, color = CrimsonAlert, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "Permanently delete your eBusinessApp account, all shops, products, sales, purchases, expenses, and accounting ledgers. This action cannot be undone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!canDeleteClientAccount) {
                                Text(
                                    "Locked for ${state.activeRole.label}. Grant 'Delete Client Account' permission under User Access & Permissions to enable.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarning
                                )
                            }
                            Button(
                                enabled = canDeleteClientAccount && !state.isDeletingAccount,
                                onClick = { showDeleteAccountDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("delete_account_permanently_button")
                            ) {
                                if (state.isDeletingAccount) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("Deleting Account & Data...")
                                } else {
                                    Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Delete Account Permanently")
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

    // 2-Step Permanent Client Account Deletion Confirmation Dialog
    if (showDeleteAccountDialog) {
        var confirmWord by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("Permanently Delete Account?", color = CrimsonAlert) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "This will permanently erase your profile (${state.userProfile?.email.orEmpty()}), ALL shops, inventory, sales, purchases, contacts, and accounting journals, and delete your login account.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Type DELETE below to confirm:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = confirmWord,
                        onValueChange = { confirmWord = it },
                        placeholder = { Text("DELETE") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("delete_account_confirm_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = confirmWord.trim() == "DELETE",
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccountPermanently()
                    },
                    modifier = Modifier.testTag("confirm_permanent_delete_button")
                ) { Text("Delete Forever") }
            },
            dismissButton = { TextButton(onClick = { showDeleteAccountDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(22.dp))
                    Text(if (state.isDemoMode) "Exit Demo Mode?" else "Confirm Log Out", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    text = if (state.isDemoMode) {
                        "Are you sure you want to exit Demo Mode and return to the Sign-In screen?"
                    } else {
                        "Are you sure you want to sign out${state.userProfile?.email?.takeIf { it.isNotBlank() }?.let { " of $it" }.orEmpty()}? You can sign in again with another account."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("settings_confirm_logout_button")
                ) {
                    Text(if (state.isDemoMode) "Exit Demo" else "Log Out", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
