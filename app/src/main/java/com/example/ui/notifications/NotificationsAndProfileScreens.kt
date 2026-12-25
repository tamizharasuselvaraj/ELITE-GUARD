package com.example.ui.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.AuditLog
import com.example.data.model.DirectoryEntry
import com.example.data.model.InstitutionalDepartments
import com.example.data.model.NotificationItem
import com.example.data.model.UserAccount
import com.example.data.model.UserDevice
import com.example.data.model.UserRole
import com.example.ui.UiState
import com.example.ui.components.AvatarImageOrInitials
import com.example.ui.components.ContentProtectionPolicyBanner
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.RoleBadge
import com.example.ui.components.UserAvatarCircle
import com.example.ui.components.encodeUriToCompactBase64
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.ChampagneGoldBorder
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.ChampagneGoldSoft
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedBorder
import com.example.ui.theme.MutedRedSoft
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.WarmWhiteCard

@Composable
fun NotificationsCenterScreen(
    currentUser: UserAccount,
    notificationsState: UiState<List<NotificationItem>>,
    onMarkRead: (String) -> Unit,
    onOpenInvestigations: () -> Unit,
    onViewStudent: (String) -> Unit,
    onViewPdfActivity: (String) -> Unit,
    onViewSecurityHistory: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val notifications = (notificationsState as? UiState.Success)?.data ?: emptyList()

    when (notificationsState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ChampagneGoldDeep)
            }
        }
        is UiState.Error -> {
            EmptyVaultState(icon = Icons.Default.Notifications, title = "Notifications Error", subtitle = notificationsState.message, modifier = modifier)
        }
        is UiState.Success -> {
            if (notifications.isEmpty()) {
                EmptyVaultState(
                    icon = Icons.Default.NotificationsActive,
                    title = "All Clear",
                    subtitle = "Security alerts, new question paper notices, and governance updates will appear here.",
                    modifier = modifier
                )
            } else {
                LazyColumn(
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(notifications, key = { it.id }) { notif ->
                        val isAlert = notif.type == "SECURITY_ALERT" || notif.priority == "CRITICAL"
                        val borderColor = when {
                            isAlert -> MutedRedBorder
                            !notif.read -> ChampagneGoldBorder
                            else -> MaterialTheme.colorScheme.outline
                        }
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isAlert) MutedRedSoft else MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                            border = BorderStroke(1.dp, borderColor),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            imageVector = if (isAlert) Icons.Default.Warning else Icons.Default.Notifications,
                                            contentDescription = null,
                                            tint = if (isAlert) MutedRed else ChampagneGoldDeep,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = notif.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isAlert) MutedRed else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (!notif.read) {
                                        Surface(color = ChampagneGoldDeep, shape = MaterialTheme.shapes.small) {
                                            Text(
                                                "NEW",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = WarmWhiteCard,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = notif.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (isAlert && !notif.studentName.isNullOrBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("Student Name: ${notif.studentName}", style = MaterialTheme.typography.labelSmall, color = ChampagneGoldDeep)
                                            Text("Register Number: ${notif.studentRegisterNumber ?: "N/A"}", style = MaterialTheme.typography.labelSmall, color = ChampagneGoldDeep)
                                            Text("Paper: ${notif.paperTitle ?: "N/A"} [${notif.paperId ?: ""}]", style = MaterialTheme.typography.labelSmall)
                                            Text("Recipient: ${notif.targetRecipientName ?: "N/A"}", style = MaterialTheme.typography.labelSmall)
                                            Text("Attempt Type: ${notif.attemptedAction ?: "Unauthorized Action"}", style = MaterialTheme.typography.labelSmall, color = SoftAmber)
                                            Text("Result: ${notif.actionResult ?: "BLOCKED"}", style = MaterialTheme.typography.labelSmall, color = MutedRed)
                                        }
                                    }
                                }

                                if (isAlert && (currentUser.parsedRole == UserRole.FACULTY || currentUser.parsedRole == UserRole.SUPER_ADMIN)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            if (!notif.studentId.isNullOrBlank()) {
                                                OutlinedButton(
                                                    onClick = { onViewStudent(notif.studentId) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("View Student", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                            if (!notif.paperId.isNullOrBlank()) {
                                                OutlinedButton(
                                                    onClick = { onViewPdfActivity(notif.paperId) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("View PDF Activity", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(
                                                onClick = { onViewSecurityHistory(notif.eventId) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("View Security History", style = MaterialTheme.typography.labelSmall)
                                            }
                                            Button(
                                                onClick = onOpenInvestigations,
                                                colors = ButtonDefaults.buttonColors(containerColor = SoftAmber, contentColor = WarmWhiteCard),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Review Incident", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        formatTimestampShort(notif.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!notif.read) {
                                        TextButton(onClick = { onMarkRead(notif.id) }) {
                                            Text("Mark Read")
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileAndSecurityScreen(
    currentUser: UserAccount,
    devicesState: UiState<List<UserDevice>>,
    auditLogsState: UiState<List<AuditLog>>,
    darkTheme: Boolean,
    directory: List<DirectoryEntry> = emptyList(),
    onUpdateProfile: (
        targetUser: UserAccount,
        displayName: String,
        designation: String,
        department: String,
        academicYear: String,
        section: String,
        avatarBase64: String,
        authorizedEditorUids: List<String>?,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onToggleTheme: () -> Unit,
    onRotateKeys: () -> Unit,
    onRevokeDevice: (UserDevice) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showEditDialog by remember { mutableStateOf(false) }
    val devices = (devicesState as? UiState.Success)?.data ?: emptyList()
    val myDevices = devices.filter { it.userId == currentUser.userId }
    val logs = ((auditLogsState as? UiState.Success)?.data ?: emptyList()).filter { it.actorUid == currentUser.userId }.take(8)
    val canEditOwnProfile = currentUser.canEditProtectedProfile(
        actorUid = currentUser.userId,
        actorIsPrimaryOwner = currentUser.isPrimaryOwnerAccount
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Identity Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, ChampagneGoldBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (currentUser.isPrimaryOwnerAccount) {
                    Surface(
                        color = ChampagneGoldSoft,
                        border = BorderStroke(1.dp, ChampagneGoldBorder),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("protected_owner_profile_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = ChampagneGoldDeep, modifier = Modifier.size(14.dp))
                            Text(
                                text = "PROTECTED OWNER PROFILE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ChampagneGoldDeep
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarImageOrInitials(
                        name = currentUser.displayName,
                        avatarBase64 = currentUser.avatarBase64,
                        size = 52.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(currentUser.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (currentUser.designation.isNotBlank()) {
                            Text(currentUser.designation, style = MaterialTheme.typography.bodySmall, color = ChampagneGoldDeep)
                        }
                        Text(currentUser.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    RoleBadge(currentUser.parsedRole)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("REGISTER NO: ${currentUser.registerNumber}", style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                        Text("DEPARTMENT: ${currentUser.department} • ${currentUser.academicYear} (${currentUser.section})", style = MaterialTheme.typography.bodySmall)
                        Text("ACCOUNT STATUS: ${currentUser.status}", style = MaterialTheme.typography.labelSmall, color = MutedGreen)
                        if (currentUser.isPrimaryOwnerAccount) {
                            Text(
                                text = "AUTHORIZED EDITORS: ${currentUser.profileEditAuthorizedUids.size} appointed admin(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChampagneGoldDeep
                            )
                        }
                    }
                }
                if (canEditOwnProfile) {
                    OutlinedButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("edit_profile_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (currentUser.isPrimaryOwnerAccount) "Edit Protected Owner Profile" else "Edit Profile")
                    }
                }
            }
        }

        // E2EE Key & Security Preferences
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = MutedGreen)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("End-to-End Encryption Identity", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Algorithm: ECDH (P-256) + AES-256-GCM • Key Version v${currentUser.keyVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Public Key Fingerprint: ${currentUser.publicKeyPem.take(28)}...",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChampagneGoldDeep
                )
                OutlinedButton(
                    onClick = onRotateKeys,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("rotate_keys_button")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Rotate Device Encryption Keys")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Warm Dark Mode", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Switch between Light Cream and warm charcoal surfaces",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                }
            }
        }

        ContentProtectionPolicyBanner()

        // Device & Session Management
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Devices, contentDescription = null, tint = ChampagneGoldDeep)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Authorized Devices (${myDevices.size})", style = MaterialTheme.typography.titleMedium)
                }
                if (myDevices.isEmpty()) {
                    Text(
                        "Current device registered for session telemetry.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    myDevices.forEach { dev ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.deviceName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${dev.osVersion} • ${if (dev.revoked) "REVOKED" else "ACTIVE"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (dev.revoked) MutedRed else MutedGreen
                                    )
                                }
                                if (!dev.revoked) {
                                    TextButton(onClick = { onRevokeDevice(dev) }) {
                                        Text("Revoke", color = MutedRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Personal Activity Audit
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = ChampagneGoldDeep)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Recent Account Activity", style = MaterialTheme.typography.titleMedium)
                }
                if (logs.isEmpty()) {
                    Text(
                        "No recent activity recorded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    logs.forEach { log ->
                        Text(
                            text = "${formatTimestampShort(log.createdAt)} • ${log.action}: ${log.details}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Button(
            onClick = onSignOut,
            colors = ButtonDefaults.buttonColors(containerColor = MutedRed, contentColor = WarmWhiteCard),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("profile_sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sign Out & Clear Credential Session")
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showEditDialog) {
        EditProfileDialog(
            actor = currentUser,
            targetUser = currentUser,
            directory = directory,
            onDismiss = { showEditDialog = false },
            onSave = { name, designation, dept, year, sec, avatarB64, authEditors ->
                onUpdateProfile(
                    currentUser, name, designation, dept, year, sec, avatarB64, authEditors
                ) { showEditDialog = false }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileDialog(
    actor: UserAccount,
    targetUser: UserAccount,
    directory: List<DirectoryEntry>,
    onDismiss: () -> Unit,
    onSave: (
        displayName: String,
        designation: String,
        department: String,
        academicYear: String,
        section: String,
        avatarBase64: String,
        authorizedEditorUids: List<String>?
    ) -> Unit
) {
    val context = LocalContext.current
    var displayName by remember(targetUser.userId) { mutableStateOf(targetUser.displayName) }
    var designation by remember(targetUser.userId) { mutableStateOf(targetUser.designation) }
    var department by remember(targetUser.userId) {
        mutableStateOf(targetUser.department.ifBlank { InstitutionalDepartments.CSE })
    }
    var academicYear by remember(targetUser.userId) { mutableStateOf(targetUser.academicYear) }
    var section by remember(targetUser.userId) { mutableStateOf(targetUser.section) }
    var avatarBase64 by remember(targetUser.userId) { mutableStateOf(targetUser.avatarBase64) }
    var authorizedEditors by remember(targetUser.userId) { mutableStateOf(targetUser.profileEditAuthorizedUids.toSet()) }
    var deptExpanded by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodeUriToCompactBase64(context, uri)?.let { avatarBase64 = it }
        }
    }

    val isOwnerEditingOwnProtectedProfile = actor.isPrimaryOwnerAccount && targetUser.isPrimaryOwnerAccount
    val eligibleAdmins = remember(directory, targetUser.userId) {
        directory.filter { it.userId != targetUser.userId && it.parsedRole == UserRole.FACULTY }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (targetUser.isPrimaryOwnerAccount) "Edit Protected Owner Profile" else "Edit Profile")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AvatarImageOrInitials(name = displayName.ifBlank { "EG" }, avatarBase64 = avatarBase64, size = 56.dp)
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("profile_image_picker_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Change Photo")
                    }
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_display_name_input")
                )
                OutlinedTextField(
                    value = designation,
                    onValueChange = { designation = it },
                    label = { Text("Designation") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_designation_input")
                )
                ExposedDropdownMenuBox(
                    expanded = deptExpanded,
                    onExpandedChange = { deptExpanded = !deptExpanded }
                ) {
                    OutlinedTextField(
                        value = department,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Department") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = deptExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = deptExpanded,
                        onDismissRequest = { deptExpanded = false }
                    ) {
                        InstitutionalDepartments.STANDARD_NAMES.forEach { deptName ->
                            DropdownMenuItem(
                                text = { Text(deptName) },
                                onClick = {
                                    department = deptName
                                    deptExpanded = false
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = academicYear,
                        onValueChange = { academicYear = it },
                        label = { Text("Year") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = section,
                        onValueChange = { section = it },
                        label = { Text("Section") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isOwnerEditingOwnProtectedProfile) {
                    Text(
                        text = "Authorized Profile Editors (Admins Only)",
                        style = MaterialTheme.typography.titleSmall,
                        color = ChampagneGoldDeep
                    )
                    if (eligibleAdmins.isEmpty()) {
                        Text(
                            text = "Appoint Admins in the Owner Portal to delegate Owner profile editing.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        eligibleAdmins.forEach { admin ->
                            val checked = admin.userId in authorizedEditors
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        authorizedEditors = if (it) authorizedEditors + admin.userId else authorizedEditors - admin.userId
                                    }
                                )
                                Column {
                                    Text(admin.displayName, style = MaterialTheme.typography.bodySmall)
                                    Text(admin.department, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        displayName,
                        designation,
                        department,
                        academicYear,
                        section,
                        avatarBase64,
                        if (isOwnerEditingOwnProtectedProfile) authorizedEditors.toList() else null
                    )
                },
                enabled = displayName.trim().length >= 2,
                modifier = Modifier.testTag("save_profile_button")
            ) { Text("Save Profile") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
