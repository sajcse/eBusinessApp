package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StaffMember
import com.example.domain.ErpStrings
import com.example.domain.MoneyUtils
import com.example.domain.PasswordHasher
import com.example.domain.Permission
import com.example.domain.PermissionGuard
import com.example.domain.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LastUpdatedByTag
import com.example.ui.components.StatusPill
import com.example.ui.components.collectUpdatedByOptions
import com.example.ui.components.matchesUpdatedBy
import com.example.ui.state.ErpUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue

@Composable
fun UserAccessScreen(
    state: ErpUiState,
    onBack: () -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onUpdateRolePermissions: (UserRole, Set<Permission>) -> Unit,
    onResetRolePermissions: () -> Unit,
    onAddStaff: (name: String, email: String, phone: String, role: UserRole, initialPassword: String) -> Unit,
    onUpdateStaff: (staffId: String, name: String, email: String, phone: String, role: UserRole, active: Boolean) -> Unit,
    onChangeStaffPassword: (staffId: String, staffName: String, newPassword: String) -> Unit,
    onDeleteStaff: (staffId: String, staffName: String) -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val shop = state.activeShop
    val canManageUsers = PermissionGuard.hasPermission(state.activeRole, Permission.MANAGE_USERS, shop.rolePermissions)
    val deletePermissions = remember { Permission.entries.filter { it.deleteAccess } }
    val activeAdminCount = remember(state.staff) {
        state.staff.count { UserRole.fromRaw(it.role) == UserRole.ADMIN && it.active }
    }
    val activeUserCount = remember(state.staff) {
        state.staff.count { it.active }
    }
    val inactiveUserCount = remember(state.staff) {
        state.staff.count { !it.active }
    }
    val roleCounts = remember(state.staff) {
        UserRole.entries.associateWith { role ->
            state.staff.count { UserRole.fromRaw(it.role) == role }
        }
    }
    val sortedStaff = remember(state.staff) {
        state.staff.sortedWith(
            compareByDescending<StaffMember> { it.active }
                .thenBy { UserRole.fromRaw(it.role).ordinal }
                .thenBy { it.name.lowercase() }
        )
    }

    var searchQuery by remember { mutableStateOf("") }
    var roleFilter by remember { mutableStateOf("ALL") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var updatedByFilter by remember(state.activeShop.id) { mutableStateOf("ALL") }
    val updatedByOptions = remember(state.staff, state.activeUserDisplayName) {
        collectUpdatedByOptions(
            recordValues = state.staff.map { it.lastUpdatedBy },
            staffNames = state.staff.map { it.name },
            activeUserName = state.activeUserDisplayName
        )
    }
    val hasActiveFilters = searchQuery.isNotBlank() || roleFilter != "ALL" || statusFilter != "ALL" || updatedByFilter != "ALL"

    val filteredStaff = remember(sortedStaff, searchQuery, roleFilter, statusFilter, updatedByFilter) {
        val q = searchQuery.trim()
        val qDigits = q.filter { it.isDigit() }
        sortedStaff.filter { member ->
            val matchRole = roleFilter == "ALL" || UserRole.fromRaw(member.role).name == roleFilter
            val matchStatus = when (statusFilter) {
                "ACTIVE" -> member.active
                "DEACTIVE" -> !member.active
                else -> true
            }
            val matchUpdatedBy = matchesUpdatedBy(member.lastUpdatedBy, updatedByFilter)
            val matchQuery = q.isBlank() ||
                member.name.contains(q, ignoreCase = true) ||
                member.phone.contains(q, ignoreCase = true) ||
                member.lastUpdatedBy.contains(q, ignoreCase = true) ||
                (qDigits.isNotEmpty() && member.phone.filter { it.isDigit() }.contains(qDigits))
            matchRole && matchStatus && matchUpdatedBy && matchQuery
        }.sortedWith(
            compareByDescending<StaffMember> { it.active }
                .thenBy { UserRole.fromRaw(it.role).ordinal }
                .thenBy { it.name.lowercase() }
        )
    }
    val filteredActiveStaff = remember(filteredStaff) { filteredStaff.filter { it.active } }
    val filteredDeactiveStaff = remember(filteredStaff) { filteredStaff.filter { !it.active } }

    var configuringRole by remember { mutableStateOf<UserRole?>(null) }
    var showAddStaffDialog by remember { mutableStateOf(false) }
    var editingStaff by remember { mutableStateOf<StaffMember?>(null) }
    var changingPasswordStaff by remember { mutableStateOf<StaffMember?>(null) }

    Column(Modifier.fillMaxSize()) {
        SubScreenTopBar(title = ErpStrings.userAccess(lang), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Compact Executive Summary Banner (Total, Active/Inactive, Role Breakdown)
            item(key = "user_access_banner") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(RoyalBlue, CobaltBlue)))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Team & Role Access",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = "${state.staff.size} Users",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White.copy(alpha = 0.18f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Shield,
                                            contentDescription = null,
                                            tint = Color(0xFFFDE68A),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "Min 1 Admin",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            // Active / Inactive summary pills (tappable to quick-filter)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val activeSelected = statusFilter == "ACTIVE"
                                Surface(
                                    onClick = { statusFilter = if (activeSelected) "ALL" else "ACTIVE" },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (activeSelected) Color(0xFF34D399).copy(alpha = 0.30f) else Color.White.copy(alpha = 0.14f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (activeSelected) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.20f)
                                    ),
                                    modifier = Modifier.weight(1f).testTag("banner_active_count")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF34D399))
                                            )
                                            Text(
                                                text = "Active",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.92f),
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Text(
                                            text = "$activeUserCount",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White
                                        )
                                    }
                                }

                                val inactiveSelected = statusFilter == "DEACTIVE"
                                Surface(
                                    onClick = { statusFilter = if (inactiveSelected) "ALL" else "DEACTIVE" },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (inactiveSelected) Color(0xFFFCA5A5).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (inactiveSelected) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.20f)
                                    ),
                                    modifier = Modifier.weight(1f).testTag("banner_inactive_count")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFFCA5A5))
                                            )
                                            Text(
                                                text = "Inactive",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.92f),
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Text(
                                            text = "$inactiveUserCount",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            // Role-wise user counts strip (4 roles side by side, tappable to quick-filter)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                UserRole.entries.forEach { role ->
                                    val count = roleCounts[role] ?: 0
                                    val isSelected = roleFilter == role.name
                                    Surface(
                                        onClick = { roleFilter = if (isSelected) "ALL" else role.name },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.12f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) Color.White else Color.White.copy(alpha = 0.18f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("banner_role_count_${role.name.lowercase()}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = "$count",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = shortRoleLabel(role),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White.copy(alpha = 0.88f),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                onClick = { if (canManageUsers) showAddStaffDialog = true },
                                enabled = canManageUsers,
                                shape = RoundedCornerShape(10.dp),
                                color = if (canManageUsers) Color.White else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .testTag("add_staff_button")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.PersonAdd,
                                        contentDescription = null,
                                        tint = RoyalBlue,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (canManageUsers) "Add New User" else "Admin Access Required to Add Users",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = RoyalBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Side-by-Side Compact Search + Role Filter + Status Filter Row
            item(key = "users_filter_bar") {
                var roleMenuExpanded by remember { mutableStateOf(false) }
                var statusMenuExpanded by remember { mutableStateOf(false) }

                val roleChipText = if (roleFilter == "ALL") {
                    "Role"
                } else {
                    shortRoleLabel(UserRole.fromRaw(roleFilter))
                }
                val statusChipText = when (statusFilter) {
                    "ACTIVE" -> "Active"
                    "DEACTIVE" -> "Deactive"
                    else -> "Status"
                }
                val statusAccentColor = when (statusFilter) {
                    "ACTIVE" -> EmeraldSuccess
                    "DEACTIVE" -> CrimsonAlert
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                var updatedByMenuExpanded by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Compact Search Box (Name or Phone)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (searchQuery.isNotBlank()) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .width(155.dp)
                            .height(38.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search users",
                                tint = if (searchQuery.isNotBlank()) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Name or phone...",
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
                                        .testTag("user_search_input")
                                )
                            }
                            if (searchQuery.isNotBlank()) {
                                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Clear search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Compact Role Filter Dropdown Pill
                    Box {
                        val isRoleActive = roleFilter != "ALL"
                        Surface(
                            onClick = { roleMenuExpanded = true },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isRoleActive) RoyalBlue.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isRoleActive) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("user_role_filter")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = roleChipText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isRoleActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isRoleActive) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Filter by role",
                                    tint = if (isRoleActive) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = roleMenuExpanded,
                            onDismissRequest = { roleMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "All Roles (${state.staff.size})",
                                        fontWeight = if (roleFilter == "ALL") FontWeight.Bold else FontWeight.Normal,
                                        color = if (roleFilter == "ALL") RoyalBlue else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    roleFilter = "ALL"
                                    roleMenuExpanded = false
                                }
                            )
                            UserRole.entries.forEach { role ->
                                val selected = roleFilter == role.name
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${role.label} (${roleCounts[role] ?: 0})",
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        roleFilter = role.name
                                        roleMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Compact Status Filter Dropdown Pill (All / Active / Deactive)
                    Box {
                        val isStatusActive = statusFilter != "ALL"
                        Surface(
                            onClick = { statusMenuExpanded = true },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isStatusActive) statusAccentColor.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isStatusActive) statusAccentColor else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("user_status_filter")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = statusChipText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isStatusActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isStatusActive) statusAccentColor else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Filter by status",
                                    tint = if (isStatusActive) statusAccentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = statusMenuExpanded,
                            onDismissRequest = { statusMenuExpanded = false }
                        ) {
                            listOf(
                                Triple("ALL", "All Status (${state.staff.size})", MaterialTheme.colorScheme.onSurface),
                                Triple("ACTIVE", "Active ($activeUserCount)", EmeraldSuccess),
                                Triple("DEACTIVE", "Deactive ($inactiveUserCount)", CrimsonAlert)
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
                                    onClick = {
                                        statusFilter = key
                                        statusMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    // Compact Updated By Filter Dropdown Pill
                    Box {
                        val isUpdatedByActive = updatedByFilter != "ALL"
                        val updatedByChipText = if (isUpdatedByActive) updatedByFilter else "User"
                        Surface(
                            onClick = { updatedByMenuExpanded = true },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isUpdatedByActive) RoyalBlue.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isUpdatedByActive) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("user_updated_by_filter")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = "Filter by Updated By",
                                    tint = if (isUpdatedByActive) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = updatedByChipText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isUpdatedByActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isUpdatedByActive) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 92.dp)
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Select Updated By",
                                    tint = if (isUpdatedByActive) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = updatedByMenuExpanded,
                            onDismissRequest = { updatedByMenuExpanded = false }
                        ) {
                            updatedByOptions.forEach { (key, label) ->
                                val selected = updatedByFilter == key
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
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

            // 3. FIRST SECTION: User Accounts List View (Active First, Deactive After)
            item(key = "users_section_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.Groups,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "User List",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = if (hasActiveFilters) "${filteredStaff.size} of ${sortedStaff.size}" else "${sortedStaff.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (hasActiveFilters) {
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                            TextButton(
                                onClick = {
                                    searchQuery = ""
                                    roleFilter = "ALL"
                                    statusFilter = "ALL"
                                    updatedByFilter = "ALL"
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(26.dp).testTag("user_reset_filters")
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Reset", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        Text(
                            text = if (canManageUsers) "Tap a user to edit" else "Read-only (${state.activeRole.label})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (filteredStaff.isEmpty()) {
                item(key = "users_empty") {
                    EmptyStateCard(
                        Icons.Filled.Groups,
                        if (hasActiveFilters) "No matching users" else "No user accounts",
                        if (hasActiveFilters) "Try adjusting your search, role, or status filter."
                        else "Add admins, shop managers, salespersons, or accountants."
                    )
                }
            } else {
                items(filteredActiveStaff, key = { it.id }) { member ->
                    StaffUserCard(
                        member = member,
                        activeAdminCount = activeAdminCount,
                        canManageUsers = canManageUsers,
                        onEdit = { editingStaff = member },
                        onChangePassword = { changingPasswordStaff = member }
                    )
                }

                if (filteredDeactiveStaff.isNotEmpty()) {
                    if (filteredActiveStaff.isNotEmpty()) {
                        item(key = "deactive_users_divider") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp, start = 2.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                )
                                Text(
                                    text = "Deactive Users (${filteredDeactiveStaff.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CrimsonAlert
                                )
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                    items(filteredDeactiveStaff, key = { it.id }) { member ->
                        StaffUserCard(
                            member = member,
                            activeAdminCount = activeAdminCount,
                            canManageUsers = canManageUsers,
                            onEdit = { editingStaff = member },
                            onChangePassword = { changingPasswordStaff = member }
                        )
                    }
                }
            }

            // 4. Role Permissions & Module-Wise Delete Access
            item(key = "role_permissions_matrix") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = CrimsonAlert,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        "Role Access & Delete Rights",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Configure module permissions for each role",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                OutlinedButton(
                                    onClick = onResetRolePermissions,
                                    enabled = canManageUsers,
                                    shape = RoundedCornerShape(9.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(30.dp)
                                        .testTag("reset_role_permissions_button")
                                ) {
                                    Icon(
                                        Icons.Filled.RestartAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Reset",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        if (!canManageUsers) {
                            Surface(
                                color = AmberWarning.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Admin access is required to edit role permissions or user accounts.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        UserRole.entries.forEach { role ->
                            val granted = PermissionGuard.effectivePermissions(role, shop.rolePermissions)
                            val grantedDeletes = deletePermissions.filter { it in granted }
                            val roleColor = roleAccentColor(role)

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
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
                                        Row(
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                role.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = roleColor
                                            )
                                            StatusPill("${granted.size}/${Permission.entries.size}", CobaltBlue)
                                            StatusPill(
                                                "Del ${grantedDeletes.size}/${deletePermissions.size}",
                                                if (grantedDeletes.isNotEmpty()) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                            OutlinedButton(
                                                onClick = { configuringRole = role },
                                                enabled = canManageUsers,
                                                shape = RoundedCornerShape(9.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .testTag("configure_role_${role.name.lowercase()}")
                                            ) {
                                                Text(
                                                    "Configure",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }

                                    // Clean 2x3 grid for all 6 module delete rights (no horizontal scroll cutoff)
                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        deletePermissions.chunked(3).forEach { rowPerms ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                rowPerms.forEach { delPerm ->
                                                    val hasDel = delPerm in granted
                                                    val shortName = when (delPerm) {
                                                        Permission.DELETE_SALES -> "Sales"
                                                        Permission.DELETE_PURCHASES -> "Purchases"
                                                        Permission.DELETE_INVENTORY -> "Inventory"
                                                        Permission.DELETE_ACCOUNTING -> "Accounting"
                                                        Permission.DELETE_EXPENSES -> "Expenses"
                                                        Permission.DELETE_CLIENT_ACCOUNT -> "Account"
                                                        else -> delPerm.module
                                                    }
                                                    val tint = if (hasDel) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = if (hasDel) EmeraldSuccess.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                                                        border = BorderStroke(
                                                            0.8.dp,
                                                            if (hasDel) EmeraldSuccess.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                                        ),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.Center
                                                        ) {
                                                            Icon(
                                                                imageVector = if (hasDel) Icons.Filled.Check else Icons.Filled.Close,
                                                                contentDescription = null,
                                                                tint = tint,
                                                                modifier = Modifier.size(11.dp)
                                                            )
                                                            Spacer(Modifier.width(3.dp))
                                                            Text(
                                                                text = shortName,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = if (hasDel) FontWeight.SemiBold else FontWeight.Normal,
                                                                color = tint,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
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
                    }
                }
            }

            item { Spacer(Modifier.height(36.dp)) }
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
            shape = RoundedCornerShape(24.dp),
            title = {
                Column {
                    Text("Configure ${targetRole.label}", fontWeight = FontWeight.Bold)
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
                    shape = RoundedCornerShape(12.dp),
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

    // Add New User Dialog
    if (showAddStaffDialog) {
        var name by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var ph by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(UserRole.SALESPERSON) }
        var initialPassword by remember { mutableStateOf("") }
        var showInitialPassword by remember { mutableStateOf(false) }
        val roleOptions = remember { UserRole.entries.map { it.name to it.label } }
        val passwordError = if (initialPassword.isNotEmpty()) PasswordHasher.validatePassword(initialPassword) else null

        AlertDialog(
            onDismissRequest = { showAddStaffDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(19.dp))
                        }
                    }
                    Column {
                        Text("Add New User", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Create a staff account & assign role", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Full Name *") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("add_staff_name_input")
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ph,
                        onValueChange = { ph = it },
                        label = { Text("Phone") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    ReportFilterDropdown(
                        label = "Assign Role",
                        selectedValue = role.label,
                        selectedKey = role.name,
                        options = roleOptions,
                        icon = Icons.Filled.Badge,
                        onSelect = { role = UserRole.fromRaw(it) },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "add_staff_role_dropdown"
                    )
                    OutlinedTextField(
                        value = initialPassword,
                        onValueChange = { initialPassword = it },
                        label = { Text("Password (Optional, min 6 chars)") },
                        singleLine = true,
                        isError = passwordError != null,
                        supportingText = passwordError?.let { err -> { Text(err, color = CrimsonAlert) } },
                        visualTransformation = if (showInitialPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showInitialPassword = !showInitialPassword }) {
                                Icon(
                                    imageVector = if (showInitialPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showInitialPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("add_staff_password_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank() && passwordError == null,
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        onAddStaff(name.trim(), email.trim(), ph.trim(), role, initialPassword)
                        showAddStaffDialog = false
                    },
                    modifier = Modifier.testTag("confirm_add_staff_button")
                ) { Text("Add User", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { showAddStaffDialog = false }) { Text("Cancel") } }
        )
    }

    // Edit User Account Dialog with Strict Minimum-1-Admin Guard
    editingStaff?.let { member ->
        var name by remember(member.id) { mutableStateOf(member.name) }
        var email by remember(member.id) { mutableStateOf(member.email) }
        var ph by remember(member.id) { mutableStateOf(member.phone) }
        var role by remember(member.id) { mutableStateOf(UserRole.fromRaw(member.role)) }
        var active by remember(member.id) { mutableStateOf(member.active) }
        var guardError by remember(member.id) { mutableStateOf<String?>(null) }

        val isSoleActiveAdmin = UserRole.fromRaw(member.role) == UserRole.ADMIN && member.active && activeAdminCount <= 1
        val roleOptions = remember { UserRole.entries.map { it.name to it.label } }

        fun blockLastAdmin(reason: String) {
            guardError = reason
            Toast.makeText(context, reason, Toast.LENGTH_SHORT).show()
        }

        AlertDialog(
            onDismissRequest = { editingStaff = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Edit, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(19.dp))
                        }
                    }
                    Column {
                        Text("Edit User Account", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (isSoleActiveAdmin) "Primary Admin (Protected)" else "Update profile, role or status",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSoleActiveAdmin) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isSoleActiveAdmin) {
                        Surface(
                            color = AmberWarning.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Minimum 1 active Admin is required. Promote another user to Admin first before changing role, deactivating, or removing this account.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    guardError?.let { err ->
                        Surface(
                            color = CrimsonAlert.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("last_admin_guard_error")
                        ) {
                            Row(
                                modifier = Modifier.padding(9.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                                Text(err, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = CrimsonAlert)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Full Name *") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ph,
                        onValueChange = { ph = it },
                        label = { Text("Phone") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    ReportFilterDropdown(
                        label = "Assigned Role",
                        selectedValue = role.label,
                        selectedKey = role.name,
                        options = roleOptions,
                        icon = Icons.Filled.Badge,
                        onSelect = { newRoleKey ->
                            val targetRole = UserRole.fromRaw(newRoleKey)
                            if (isSoleActiveAdmin && targetRole != UserRole.ADMIN) {
                                blockLastAdmin("Blocked: Minimum 1 active Admin is required. Assign another Admin first.")
                            } else {
                                guardError = null
                                role = targetRole
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "edit_staff_role_dropdown"
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (active) "Status: Active" else "Status: Deactive",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) EmeraldSuccess else CrimsonAlert
                                )
                                Text(
                                    if (active) "User can access the shop" else "User account is deactivated",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = active,
                                onCheckedChange = { checked ->
                                    if (isSoleActiveAdmin && !checked) {
                                        blockLastAdmin("Blocked: Cannot deactivate the last active Admin.")
                                    } else {
                                        guardError = null
                                        active = checked
                                    }
                                },
                                modifier = Modifier.testTag("edit_staff_active_switch")
                            )
                        }
                    }

                    // Password Management Strip inside Edit User Dialog
                    Surface(
                        color = RoyalBlue.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.25f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Key, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(
                                        "User Password",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        if (member.passwordUpdatedAtEpochMs > 0L) {
                                            "Updated ${MoneyUtils.formatDateTime(member.passwordUpdatedAtEpochMs)}"
                                        } else {
                                            "No password set yet"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                OutlinedButton(
                                    onClick = {
                                        editingStaff = null
                                        changingPasswordStaff = member
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(30.dp)
                                        .testTag("edit_dialog_change_password_button")
                                ) {
                                    Text("Change", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        if (isSoleActiveAdmin && (role != UserRole.ADMIN || !active)) {
                            blockLastAdmin("Blocked: Minimum 1 active Admin is required.")
                        } else {
                            onUpdateStaff(member.id, name.trim(), email.trim(), ph.trim(), role, active)
                            editingStaff = null
                        }
                    },
                    modifier = Modifier.testTag("save_staff_button")
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            if (isSoleActiveAdmin) {
                                blockLastAdmin("Blocked: Cannot remove the last active Admin.")
                            } else {
                                onDeleteStaff(member.id, member.name)
                                editingStaff = null
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = if (isSoleActiveAdmin) MaterialTheme.colorScheme.onSurfaceVariant else CrimsonAlert
                        ),
                        modifier = Modifier.testTag("remove_staff_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Remove", maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = { editingStaff = null }) { Text("Cancel") }
                }
            }
        )
    }

    // Change User Password Dialog (Admin / MANAGE_USERS)
    changingPasswordStaff?.let { targetMember ->
        val memberRole = UserRole.fromRaw(targetMember.role)
        var newPassword by remember(targetMember.id) { mutableStateOf("") }
        var confirmPassword by remember(targetMember.id) { mutableStateOf("") }
        var showNewPassword by remember(targetMember.id) { mutableStateOf(false) }
        var showConfirmPassword by remember(targetMember.id) { mutableStateOf(false) }

        val lengthError = if (newPassword.isNotEmpty()) PasswordHasher.validatePassword(newPassword) else null
        val mismatchError = if (confirmPassword.isNotEmpty() && newPassword != confirmPassword) {
            "Passwords do not match."
        } else null
        val canSubmit = newPassword.isNotEmpty() &&
            confirmPassword.isNotEmpty() &&
            lengthError == null &&
            mismatchError == null

        AlertDialog(
            onDismissRequest = { changingPasswordStaff = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RoyalBlue.copy(alpha = 0.14f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Key, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(19.dp))
                        }
                    }
                    Column {
                        Text("Change Password", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${targetMember.name} • ${memberRole.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (targetMember.passwordUpdatedAtEpochMs > 0L) {
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Last changed: ${MoneyUtils.formatDateTime(targetMember.passwordUpdatedAtEpochMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldSuccess,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("New Password *") },
                        placeholder = { Text("Minimum 6 characters") },
                        singleLine = true,
                        isError = lengthError != null,
                        supportingText = lengthError?.let { err -> { Text(err, color = CrimsonAlert) } },
                        visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showNewPassword = !showNewPassword }) {
                                Icon(
                                    imageVector = if (showNewPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showNewPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("change_password_new_input")
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirm Password *") },
                        placeholder = { Text("Re-enter new password") },
                        singleLine = true,
                        isError = mismatchError != null,
                        supportingText = mismatchError?.let { err -> { Text(err, color = CrimsonAlert) } },
                        visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                                Icon(
                                    imageVector = if (showConfirmPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showConfirmPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("change_password_confirm_input")
                    )

                    Text(
                        "Passwords are protected with salted PBKDF2 hashing before saving.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = canSubmit,
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        onChangeStaffPassword(targetMember.id, targetMember.name, newPassword)
                        changingPasswordStaff = null
                    },
                    modifier = Modifier.testTag("confirm_change_password_button")
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Update Password", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { changingPasswordStaff = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StaffUserCard(
    member: StaffMember,
    activeAdminCount: Int,
    canManageUsers: Boolean,
    onEdit: () -> Unit,
    onChangePassword: () -> Unit
) {
    val memberRole = UserRole.fromRaw(member.role)
    val isSoleActiveAdmin = memberRole == UserRole.ADMIN && member.active && activeAdminCount <= 1
    val accentColor = if (!member.active) {
        MaterialTheme.colorScheme.outline
    } else {
        roleAccentColor(memberRole)
    }
    val statusColor = if (member.active) EmeraldSuccess else CrimsonAlert
    val statusLabel = if (member.active) "Active" else "Deactive"
    val initials = remember(member.name) {
        member.name.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "U" }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (member.active) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
        border = BorderStroke(
            1.dp,
            when {
                isSoleActiveAdmin -> RoyalBlue.copy(alpha = 0.35f)
                !member.active -> CrimsonAlert.copy(alpha = 0.25f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canManageUsers) { onEdit() }
            .testTag("staff_card_${member.id}")
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(if (member.active) accentColor else CrimsonAlert.copy(alpha = 0.65f))
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = member.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (member.active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isSoleActiveAdmin) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = RoyalBlue.copy(alpha = 0.12f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = "Protected Admin",
                                        tint = RoyalBlue,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = "Primary",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = RoyalBlue
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = listOf(member.email, member.phone)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                            .ifBlank { "No contact details" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = statusColor.copy(alpha = 0.13f),
                            modifier = Modifier.testTag("staff_status_${member.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor
                                )
                            }
                        }
                        StatusPill(memberRole.label, accentColor)
                    }
                    LastUpdatedByTag(member.lastUpdatedBy)
                }

                if (canManageUsers) {
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onChangePassword,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(28.dp)
                                    .testTag("change_password_staff_${member.id}")
                            ) {
                                Icon(
                                    Icons.Filled.Key,
                                    contentDescription = "Change password for ${member.name}",
                                    tint = if (member.passwordUpdatedAtEpochMs > 0L) EmeraldSuccess else RoyalBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            OutlinedButton(
                                onClick = onEdit,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(28.dp)
                                    .testTag("edit_staff_${member.id}")
                            ) {
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = "Edit ${member.name}",
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    "Edit",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun shortRoleLabel(role: UserRole): String = when (role) {
    UserRole.ADMIN -> "Admin"
    UserRole.SHOP_MANAGER -> "Manager"
    UserRole.SALESPERSON -> "Sales"
    UserRole.ACCOUNTANT -> "Accountant"
}

private fun roleAccentColor(role: UserRole): Color = when (role) {
    UserRole.ADMIN -> RoyalBlue
    UserRole.SHOP_MANAGER -> CobaltBlue
    UserRole.SALESPERSON -> EmeraldSuccess
    UserRole.ACCOUNTANT -> AmberWarning
}
