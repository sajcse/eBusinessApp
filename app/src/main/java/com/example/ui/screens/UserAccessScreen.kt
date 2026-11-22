package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.StaffMember
import com.example.domain.ErpStrings
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.UserRole
import com.example.ui.components.StatusPill
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoyalBlue

@Composable
fun UserAccessScreen(
    state: ErpUiState,
    onBack: () -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onUpdateRolePermissions: (UserRole, Set<Permission>) -> Unit,
    onResetRolePermissions: () -> Unit,
    onAddStaff: (name: String, email: String, phone: String, role: UserRole) -> Unit,
    onUpdateStaff: (staffId: String, name: String, email: String, phone: String, role: UserRole, active: Boolean) -> Unit,
    onDeleteStaff: (staffId: String, staffName: String) -> Unit
) {
    val lang = state.language
    val shop = state.activeShop
    val canManageUsers = PermissionGuard.hasPermission(state.activeRole, Permission.MANAGE_USERS, shop.rolePermissions)
    val deletePermissions = remember { Permission.entries.filter { it.deleteAccess } }

    var configuringRole by remember { mutableStateOf<UserRole?>(null) }
    var showAddStaffDialog by remember { mutableStateOf(false) }
    var editingStaff by remember { mutableStateOf<StaffMember?>(null) }

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(title = ErpStrings.userAccess(lang), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Active Session Role Switcher
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(22.dp))
                            Text("Active Session Role", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Switch active role anytime to preview module permissions and module-wise delete controls live:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            UserRole.entries.forEach { role ->
                                FilterChip(
                                    selected = state.activeRole == role,
                                    onClick = { onSwitchRole(role) },
                                    label = { Text(role.label) },
                                    modifier = Modifier.testTag("role_chip_${role.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // 2. Module-Wise Delete Access & Role Permission Matrix
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Security, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(20.dp))
                                Column {
                                    Text("Module-Wise Delete & Role Access", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Grant or revoke delete rights per module for each role",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(
                                onClick = onResetRolePermissions,
                                enabled = canManageUsers,
                                modifier = Modifier.testTag("reset_role_permissions_button")
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }

                        if (!canManageUsers) {
                            Text(
                                "Switch active role to Admin (or grant 'Configure Roles & Staff') to edit role permissions and delete access.",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarning
                            )
                        }

                        UserRole.entries.forEach { role ->
                            val granted = PermissionGuard.effectivePermissions(role, shop.rolePermissions)
                            val grantedDeletes = deletePermissions.filter { it in granted }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(role.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            StatusPill("${granted.size}/${Permission.entries.size}", if (role == UserRole.ADMIN) RoyalBlue else CobaltBlue)
                                            StatusPill("Del: ${grantedDeletes.size}/${deletePermissions.size}", if (grantedDeletes.isNotEmpty()) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        OutlinedButton(
                                            onClick = { configuringRole = role },
                                            enabled = canManageUsers,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("configure_role_${role.name.lowercase()}")
                                        ) {
                                            Text("Configure", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }

                                    // Module-wise Delete Access overview pills
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        deletePermissions.forEach { delPerm ->
                                            val hasDel = delPerm in granted
                                            val shortName = when (delPerm) {
                                                Permission.DELETE_SALES -> "Sales"
                                                Permission.DELETE_PURCHASES -> "Purchases"
                                                Permission.DELETE_INVENTORY -> "Inventory"
                                                Permission.DELETE_ACCOUNTING -> "Accounting"
                                                Permission.DELETE_EXPENSES -> "Expenses"
                                                Permission.DELETE_CLIENT_ACCOUNT -> "Client Acct"
                                                else -> delPerm.module
                                            }
                                            StatusPill(
                                                text = if (hasDel) "✓ $shortName" else "✕ $shortName",
                                                color = if (hasDel) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Staff & Team Accounts Directory
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Staff & Team Accounts (${state.staff.size})", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(
                                onClick = { showAddStaffDialog = true },
                                enabled = canManageUsers,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("add_staff_button")
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Staff")
                            }
                        }
                        state.staff.forEach { member ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(member.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        if (!member.active) {
                                            StatusPill("INACTIVE", CrimsonAlert)
                                        }
                                    }
                                    Text(
                                        member.email.ifBlank { member.phone }.ifBlank { "No contact info" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StatusPill(UserRole.fromRaw(member.role).label, CobaltBlue)
                                    IconButton(
                                        onClick = { editingStaff = member },
                                        enabled = canManageUsers,
                                        modifier = Modifier.testTag("edit_staff_${member.id}")
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit Staff", modifier = Modifier.size(18.dp))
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

    // Role Permission & Module-Wise Delete Access Configurator Modal
    configuringRole?.let { targetRole ->
        var selectedPerms by remember(targetRole, shop.rolePermissions) {
            mutableStateOf(PermissionGuard.effectivePermissions(targetRole, shop.rolePermissions))
        }
        val grouped = remember { Permission.entries.groupBy { it.module } }

        AlertDialog(
            onDismissRequest = { configuringRole = null },
            title = {
                Column {
                    Text("Configure ${targetRole.label}")
                    Text(
                        "${selectedPerms.size} of ${Permission.entries.size} permissions • ${selectedPerms.count { it.deleteAccess }}/${deletePermissions.size} delete rights",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick module-wise delete grant/revoke helpers
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = false,
                            onClick = { selectedPerms = selectedPerms + deletePermissions },
                            label = { Text("Grant All Delete") },
                            modifier = Modifier.testTag("grant_all_delete_chip")
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                val lockedPerms = deletePermissions.filter { PermissionGuard.isLockedForRole(targetRole, it) }.toSet()
                                selectedPerms = (selectedPerms - deletePermissions.toSet()) + lockedPerms
                            },
                            label = { Text("Revoke All Delete") },
                            modifier = Modifier.testTag("revoke_all_delete_chip")
                        )
                    }
                    HorizontalDivider()

                    grouped.forEach { (moduleName, perms) ->
                        Text(
                            moduleName.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = RoyalBlue,
                            fontWeight = FontWeight.Bold
                        )
                        perms.forEach { perm ->
                            val locked = PermissionGuard.isLockedForRole(targetRole, perm)
                            val checked = perm in selectedPerms
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            if (locked) "${perm.label} (Required)" else perm.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (perm.deleteAccess) {
                                            StatusPill("DELETE", CrimsonAlert)
                                        }
                                    }
                                    Text(
                                        perm.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = checked,
                                    enabled = !locked,
                                    onCheckedChange = { isChecked ->
                                        selectedPerms = if (isChecked) selectedPerms + perm else selectedPerms - perm
                                    },
                                    modifier = Modifier.testTag("perm_switch_${perm.name.lowercase()}")
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateRolePermissions(targetRole, selectedPerms)
                        configuringRole = null
                    },
                    modifier = Modifier.testTag("save_role_permissions_button")
                ) { Text("Save Access") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { selectedPerms = PermissionGuard.defaultPermissionsFor(targetRole) }) {
                        Text("Default")
                    }
                    TextButton(onClick = { configuringRole = null }) { Text("Cancel") }
                }
            }
        )
    }

    if (showAddStaffDialog) {
        var name by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var ph by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(UserRole.SALESPERSON) }
        AlertDialog(
            onDismissRequest = { showAddStaffDialog = false },
            title = { Text("Add Staff Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                    OutlinedTextField(value = ph, onValueChange = { ph = it }, label = { Text("Phone") }, singleLine = true)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UserRole.entries.forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddStaff(name, email, ph, role)
                        showAddStaffDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddStaffDialog = false }) { Text("Cancel") } }
        )
    }

    editingStaff?.let { member ->
        var name by remember(member.id) { mutableStateOf(member.name) }
        var email by remember(member.id) { mutableStateOf(member.email) }
        var ph by remember(member.id) { mutableStateOf(member.phone) }
        var role by remember(member.id) { mutableStateOf(UserRole.fromRaw(member.role)) }
        var active by remember(member.id) { mutableStateOf(member.active) }
        AlertDialog(
            onDismissRequest = { editingStaff = null },
            title = { Text("Configure Staff Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                    OutlinedTextField(value = ph, onValueChange = { ph = it }, label = { Text("Phone") }, singleLine = true)
                    Text("Assigned Role", style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UserRole.entries.forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.label) })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Account Active", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onUpdateStaff(member.id, name, email, ph, role, active)
                        editingStaff = null
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            onDeleteStaff(member.id, member.name)
                            editingStaff = null
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = CrimsonAlert)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Remove")
                    }
                    TextButton(onClick = { editingStaff = null }) { Text("Cancel") }
                }
            }
        )
    }
}
