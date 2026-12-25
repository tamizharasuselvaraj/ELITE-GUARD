package com.example.ui.contacts

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.AppRelease
import com.example.data.model.CampusGroup
import com.example.data.model.DirectoryEntry
import com.example.data.model.GroupInvitation
import com.example.data.model.InstitutionalDepartments
import com.example.data.model.InvitationStatus
import com.example.data.model.MemberDashboardStats
import com.example.data.model.MembershipRequest
import com.example.data.model.MembershipRequestStatus
import com.example.data.model.PhoneContactEntry
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.data.repository.CreatedInvitationResult
import com.example.data.security.InviteSecurityUtils
import com.example.ui.UiState
import com.example.ui.components.RoleBadge
import com.example.ui.components.UserAvatarCircle
import com.example.ui.messaging.ContactActionDialog
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedGreenDarkSoft
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedDarkSoft
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.SoftAmberDarkSoft
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ContactsAndInvitesScreen(
    currentUser: UserAccount,
    groups: List<CampusGroup>,
    directory: List<DirectoryEntry> = emptyList(),
    invitationsState: UiState<List<GroupInvitation>>,
    membershipRequestsState: UiState<List<MembershipRequest>>,
    phoneContacts: List<PhoneContactEntry>,
    contactsLoaded: Boolean,
    dashboardStats: MemberDashboardStats,
    lastCreatedInvite: CreatedInvitationResult?,
    isBusy: Boolean,
    latestAppRelease: AppRelease? = null,
    onImportContacts: (Context) -> Unit,
    onCreateInvitation: (group: CampusGroup, contactName: String, rawPhone: String, expiryHours: Int) -> Unit,
    onGenerateInvitation: ((group: CampusGroup, contactName: String, rawPhone: String, expiryHours: Int, maxUses: Int, phoneRestricted: Boolean) -> Unit)? = null,
    onCreateBatchInvitations: (group: CampusGroup, contacts: List<PhoneContactEntry>, expiryHours: Int) -> Unit,
    onRevokeInvitation: (GroupInvitation) -> Unit,
    onReviewMembershipRequest: (MembershipRequest, Boolean) -> Unit,
    onDismissLastCreatedInvite: () -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenManualInviteAccept: (String) -> Unit,
    onStartDirectChat: (DirectoryEntry) -> Unit = {},
    onAddContactToGroup: (DirectoryEntry, CampusGroup) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val manageableGroups = remember(groups, currentUser.userId) {
        groups.filter { grp ->
            currentUser.userId in grp.memberUids && grp.isGroupAdmin(currentUser.userId)
        }
    }
    val isAdmin = currentUser.parsedRole == UserRole.FACULTY || manageableGroups.isNotEmpty()
    var activeSubTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var directorySearchQuery by remember { mutableStateOf("") }
    var selectedDeptFilter by remember { mutableStateOf("All") }
    var selectedActionPeer by remember { mutableStateOf<DirectoryEntry?>(null) }
    var manualName by remember { mutableStateOf("") }
    var manualPhone by remember { mutableStateOf("") }
    var selectedGroupId by remember(groups) { mutableStateOf(manageableGroups.firstOrNull()?.id ?: groups.firstOrNull()?.id.orEmpty()) }
    var selectedContactIds by remember { mutableStateOf(setOf<String>()) }
    var expiryHours by remember { mutableIntStateOf(72) }
    var maxUses by remember { mutableIntStateOf(1) }
    var phoneRestricted by remember { mutableStateOf(true) }
    var showTokenEntryDialog by remember { mutableStateOf(false) }

    val hasContactsPermission = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission.value = granted
        if (granted) {
            onImportContacts(context)
        } else {
            onShowMessage("Contacts permission denied. You can still enter phone numbers manually.")
        }
    }

    val invitations = (invitationsState as? UiState.Success)?.data ?: emptyList()
    val membershipRequests = (membershipRequestsState as? UiState.Success)?.data ?: emptyList()
    val selectedGroup = groups.firstOrNull { it.id == selectedGroupId } ?: groups.firstOrNull()

    val invitedPhoneHashesForSelectedGroup = remember(invitations, selectedGroup?.id) {
        if (selectedGroup == null) emptySet()
        else invitations
            .filter {
                it.groupId == selectedGroup.id &&
                    (it.effectiveStatus == InvitationStatus.PENDING || it.effectiveStatus == InvitationStatus.ACCEPTED)
            }
            .map { it.invitedPhoneHash }
            .toSet()
    }

    val filteredDirectory = remember(directory, directorySearchQuery, selectedDeptFilter, currentUser.userId) {
        val q = directorySearchQuery.trim().lowercase()
        directory
            .filter { it.userId != currentUser.userId }
            .filter {
                selectedDeptFilter == "All" || it.department.equals(selectedDeptFilter, ignoreCase = true)
            }
            .filter {
                q.isEmpty() ||
                    it.displayName.lowercase().contains(q) ||
                    it.department.lowercase().contains(q) ||
                    it.registerNumber.lowercase().contains(q)
            }
    }

    val filteredContacts = remember(phoneContacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) phoneContacts
        else phoneContacts.filter {
            it.displayName.lowercase().contains(q) ||
                it.normalizedPhoneE164.contains(q) ||
                it.rawPhoneNumber.contains(q)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        PrimaryTabRow(
            selectedTabIndex = activeSubTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = activeSubTab == 0,
                onClick = { activeSubTab = 0 },
                text = { Text("Dashboard", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("contacts_tab_dashboard")
            )
            Tab(
                selected = activeSubTab == 1,
                onClick = { activeSubTab = 1 },
                text = { Text("Contacts", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("contacts_tab_contacts")
            )
            Tab(
                selected = activeSubTab == 2,
                onClick = { activeSubTab = 2 },
                text = { Text("Invites (${invitations.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("contacts_tab_invites")
            )
        }

        when (activeSubTab) {
            0 -> MemberDashboardTab(
                stats = dashboardStats,
                isAdmin = isAdmin,
                latestAppRelease = latestAppRelease,
                membershipRequests = membershipRequests,
                onDownloadApk = { url -> openExternalUrl(context, url, onShowMessage) },
                onCopyApkLink = { url ->
                    copyToClipboard(context, "ELITE GUARD APK Download Link", url)
                    onShowMessage("Official APK download link copied.")
                },
                onAddContactsClick = { activeSubTab = 1 },
                onInviteMembersClick = { activeSubTab = 1 },
                onViewInvitesClick = { activeSubTab = 2 },
                onEnterInviteLinkClick = { showTokenEntryDialog = true },
                onReviewRequest = onReviewMembershipRequest
            )

            1 -> ContactsPickerTab(
                isAdmin = isAdmin,
                groups = manageableGroups.ifEmpty { groups },
                selectedGroup = selectedGroup,
                onSelectGroup = { selectedGroupId = it.id },
                directoryContacts = filteredDirectory,
                directorySearchQuery = directorySearchQuery,
                onDirectorySearchChange = { directorySearchQuery = it },
                selectedDeptFilter = selectedDeptFilter,
                onSelectDeptFilter = { selectedDeptFilter = it },
                onClickDirectoryContact = { selectedActionPeer = it },
                expiryHours = expiryHours,
                onSelectExpiry = { expiryHours = it },
                maxUses = maxUses,
                onSelectMaxUses = { maxUses = it },
                phoneRestricted = phoneRestricted,
                onTogglePhoneRestricted = { phoneRestricted = it },
                hasPermission = hasContactsPermission.value,
                contactsLoaded = contactsLoaded,
                filteredContacts = filteredContacts,
                invitedPhoneHashes = invitedPhoneHashesForSelectedGroup,
                selectedContactIds = selectedContactIds,
                onToggleSelectContact = { id ->
                    selectedContactIds = if (id in selectedContactIds) selectedContactIds - id else selectedContactIds + id
                },
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                manualName = manualName,
                onManualNameChange = { manualName = it },
                manualPhone = manualPhone,
                onManualPhoneChange = { manualPhone = it },
                isBusy = isBusy,
                onRequestOrImportContacts = {
                    if (hasContactsPermission.value) {
                        onImportContacts(context)
                    } else {
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }
                },
                onAddManualMember = {
                    val grp = selectedGroup
                    if (grp == null) {
                        onShowMessage("Create or select a private group first.")
                    } else {
                        if (onGenerateInvitation != null) {
                            onGenerateInvitation(grp, manualName, manualPhone, expiryHours, maxUses, phoneRestricted)
                        } else {
                            onCreateInvitation(grp, manualName, manualPhone, expiryHours)
                        }
                        manualName = ""
                        manualPhone = ""
                    }
                },
                onInviteSelectedContacts = {
                    val grp = selectedGroup
                    if (grp == null) {
                        onShowMessage("Create or select a private group first.")
                    } else {
                        val chosen = phoneContacts.filter { it.id in selectedContactIds && it.phoneHash !in invitedPhoneHashesForSelectedGroup }
                        if (chosen.isNotEmpty()) {
                            onCreateBatchInvitations(grp, chosen, expiryHours)
                            selectedContactIds = emptySet()
                        } else {
                            onShowMessage("Selected contacts are already invited or members.")
                        }
                    }
                }
            )

            2 -> InvitationsListTab(
                invitationsState = invitationsState,
                isAdmin = isAdmin,
                onRevokeInvitation = onRevokeInvitation,
                onEnterInviteLinkClick = { showTokenEntryDialog = true },
                onCopyTemplate = { inv ->
                    val template = InviteSecurityUtils.buildInvitationMessageFromLink(
                        "https://ais-dev-a7wi4bqv2ro3wcyivwpgqf-1040023673149.asia-northeast1.run.app/invite.html (Ref: ${inv.tokenPrefix})"
                    )
                    copyToClipboard(context, "Elite Guard Invite", template)
                    onShowMessage("Reference template copied. For security, full secret links are only shown once on creation.")
                }
            )
        }
    }

    // Share dialog shown immediately after creating a fresh cryptographically random invitation
    if (lastCreatedInvite != null) {
        val apkUrl = lastCreatedInvite.apkDownloadUrl.ifBlank { latestAppRelease?.apkDownloadUrl.orEmpty() }
        ShareInvitationDialog(
            result = lastCreatedInvite,
            apkDownloadUrl = apkUrl,
            onDismiss = onDismissLastCreatedInvite,
            onCopyLink = {
                copyToClipboard(context, "ELITE GUARD Invitation Link", lastCreatedInvite.inviteWebLink)
                onShowMessage("Invitation link copied.")
            },
            onCopyApkLink = {
                if (InviteSecurityUtils.isValidHttpsUrl(apkUrl)) {
                    copyToClipboard(context, "ELITE GUARD APK Link", apkUrl)
                    onShowMessage("Official APK download link copied.")
                } else {
                    onShowMessage("Owner has not published an official APK download URL yet.")
                }
            },
            onShareWhatsApp = {
                shareViaWhatsApp(context, lastCreatedInvite.shareMessage)
            },
            onShareEmail = {
                shareViaEmail(context, "ELITE GUARD – Private Group Invitation", lastCreatedInvite.shareMessage)
            },
            onShareBoth = {
                shareViaSystemSheet(context, lastCreatedInvite.shareMessage)
            }
        )
    }

    selectedActionPeer?.let { peer ->
        ContactActionDialog(
            peer = peer,
            manageableGroups = manageableGroups,
            onDismiss = { selectedActionPeer = null },
            onNormalChat = {
                selectedActionPeer = null
                onStartDirectChat(peer)
            },
            onSelectGroup = { grp ->
                selectedActionPeer = null
                onAddContactToGroup(peer, grp)
            }
        )
    }

    if (showTokenEntryDialog) {
        var rawInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTokenEntryDialog = false },
            title = { Text("Join via Invitation Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste the unique ELITE GUARD invitation URL or token you received.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = rawInput,
                        onValueChange = { rawInput = it },
                        label = { Text("Invitation Link or Token") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_invite_link_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val extracted = InviteSecurityUtils.extractTokenFromUriString(rawInput)
                            ?: rawInput.trim().takeIf { it.length >= 16 }
                        if (extracted != null) {
                            showTokenEntryDialog = false
                            onOpenManualInviteAccept(extracted)
                        } else {
                            onShowMessage("Please enter a valid invitation link or token.")
                        }
                    },
                    modifier = Modifier.testTag("manual_invite_continue_button")
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTokenEntryDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MemberDashboardTab(
    stats: MemberDashboardStats,
    isAdmin: Boolean,
    latestAppRelease: AppRelease?,
    membershipRequests: List<MembershipRequest>,
    onDownloadApk: (String) -> Unit,
    onCopyApkLink: (String) -> Unit,
    onAddContactsClick: () -> Unit,
    onInviteMembersClick: () -> Unit,
    onViewInvitesClick: () -> Unit,
    onEnterInviteLinkClick: () -> Unit,
    onReviewRequest: (MembershipRequest, Boolean) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("member_dashboard_list")
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "MEMBER & INVITATION COMMAND",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isAdmin) "Manage private groups, contacts, and smart invitation links."
                        else "View your private groups or redeem a verified invitation link.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Official ELITE GUARD APK Download Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("app_download_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = latestAppRelease?.appName?.ifBlank { "ELITE GUARD" } ?: "ELITE GUARD",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (latestAppRelease != null) {
                                    "Version ${latestAppRelease.versionName} (Build ${latestAppRelease.versionCode})" +
                                        if (latestAppRelease.fileSizeLabel.isNotBlank()) " • ${latestAppRelease.fileSizeLabel}" else ""
                                } else {
                                    "No official APK release configured yet"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = if (latestAppRelease?.hasValidApkUrl == true) MutedGreenDarkSoft else SoftAmberDarkSoft,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (latestAppRelease?.hasValidApkUrl == true) "VERIFIED HTTPS" else "NOT SET",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (latestAppRelease?.hasValidApkUrl == true) MutedGreen else SoftAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (!latestAppRelease?.releaseNotes.isNullOrBlank()) {
                        Text(
                            text = latestAppRelease?.releaseNotes.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (latestAppRelease?.hasValidApkUrl == true) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onDownloadApk(latestAppRelease.apkDownloadUrl) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("download_apk_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Download ELITE GUARD", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { onCopyApkLink(latestAppRelease.apkDownloadUrl) },
                                modifier = Modifier.height(48.dp).testTag("copy_official_apk_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy APK link", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else {
                        Text(
                            text = "The Owner can publish the official GitHub Releases or hosting APK URL in Owner Portal → Invites & APK.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (latestAppRelease?.hasValidIosUrl == true) {
                        OutlinedButton(
                            onClick = { onDownloadApk(latestAppRelease.iosDistributionUrl) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_ios_distribution_button")
                        ) {
                            Text("iOS App / TestFlight (${latestAppRelease.iosVersionName.ifBlank { "Official" }})")
                        }
                    }
                }
            }
        }

        // Dynamic Metrics Grid (2 per row)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                DashboardStatCard("Total Members", stats.totalMembers.toString(), Icons.Default.Groups, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                DashboardStatCard("Active Members", stats.activeMembers.toString(), Icons.Default.VerifiedUser, MutedGreen, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                DashboardStatCard("Pending Invites", stats.pendingInvitations.toString(), Icons.Default.HourglassTop, SoftAmber, Modifier.weight(1f))
                DashboardStatCard("Accepted Invites", stats.acceptedInvitations.toString(), Icons.Default.CheckCircle, MutedGreen, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                DashboardStatCard("Blocked Members", stats.blockedMembers.toString(), Icons.Default.Block, MutedRed, Modifier.weight(1f))
                DashboardStatCard("My Groups", stats.myGroupsCount.toString(), Icons.Default.Groups, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }
        }

        // Quick Action Controls
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (isAdmin) {
                    Button(
                        onClick = onAddContactsClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_add_contacts_button")
                    ) {
                        Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Contacts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onInviteMembersClick,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_invite_members_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Invite Members", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Button(
                        onClick = onEnterInviteLinkClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dashboard_join_invite_button")
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Redeem Invitation Link")
                    }
                }
            }
        }

        if (isAdmin) {
            item {
                OutlinedButton(
                    onClick = onViewInvitesClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("View Pending & Accepted Invitations")
                }
            }
        }

        // Membership Requests Approval Queue
        val pendingRequests = membershipRequests.filter { it.parsedStatus == MembershipRequestStatus.PENDING }
        if (pendingRequests.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Membership Requests (${pendingRequests.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(pendingRequests, key = { it.id }) { req ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, SoftAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(req.userName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Group: ${req.groupName} • Phone: ${req.phoneMasked}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isAdmin) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onReviewRequest(req, true) },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text("Approve") }
                                OutlinedButton(
                                    onClick = { onReviewRequest(req, false) },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text("Reject", color = MutedRed) }
                            }
                        } else {
                            Text("Awaiting administrator approval", style = MaterialTheme.typography.labelSmall, color = SoftAmber)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardStatCard(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ContactsPickerTab(
    isAdmin: Boolean,
    groups: List<CampusGroup>,
    selectedGroup: CampusGroup?,
    onSelectGroup: (CampusGroup) -> Unit,
    directoryContacts: List<DirectoryEntry>,
    directorySearchQuery: String,
    onDirectorySearchChange: (String) -> Unit,
    selectedDeptFilter: String,
    onSelectDeptFilter: (String) -> Unit,
    onClickDirectoryContact: (DirectoryEntry) -> Unit,
    expiryHours: Int,
    onSelectExpiry: (Int) -> Unit,
    maxUses: Int,
    onSelectMaxUses: (Int) -> Unit,
    phoneRestricted: Boolean,
    onTogglePhoneRestricted: (Boolean) -> Unit,
    hasPermission: Boolean,
    contactsLoaded: Boolean,
    filteredContacts: List<PhoneContactEntry>,
    invitedPhoneHashes: Set<String>,
    selectedContactIds: Set<String>,
    onToggleSelectContact: (String) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    manualName: String,
    onManualNameChange: (String) -> Unit,
    manualPhone: String,
    onManualPhoneChange: (String) -> Unit,
    isBusy: Boolean,
    onRequestOrImportContacts: () -> Unit,
    onAddManualMember: () -> Unit,
    onInviteSelectedContacts: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Verified ELITE GUARD Contacts (click for Normal Chat or Group)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ELITE GUARD Contacts (${directoryContacts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Tap any contact to open a Normal Chat or add them to an authorized Group.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = directorySearchQuery,
                        onValueChange = onDirectorySearchChange,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        placeholder = { Text("Search contacts by name, department, or ID") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("directory_contacts_search_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val chipOptions = listOf("All" to "All") +
                            InstitutionalDepartments.STANDARD_DEPARTMENTS.map { it.first to it.second }
                        items(chipOptions, key = { it.first }) { (deptVal, shortLabel) ->
                            FilterChip(
                                selected = selectedDeptFilter == deptVal,
                                onClick = { onSelectDeptFilter(deptVal) },
                                label = { Text(shortLabel, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }

        if (directoryContacts.isEmpty()) {
            item {
                Text(
                    text = "No matching verified contacts found.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        } else {
            items(directoryContacts, key = { "dir_${it.userId}" }) { peer ->
                Card(
                    onClick = { onClickDirectoryContact(peer) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("directory_contact_item_${peer.userId}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UserAvatarCircle(name = peer.displayName, online = peer.online)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = peer.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${peer.department} • ${peer.registerNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        RoleBadge(peer.parsedRole)
                    }
                }
            }
        }

        if (!isAdmin) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Contacts,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text("Admin-Only Phone Invitations", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Only authorized group administrators can import phone contacts and generate private invitation links.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return@LazyColumn
        }
        // Group Selector
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Target Private Group", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (groups.isEmpty()) {
                        Text(
                            "Create a private group in the Groups tab before inviting members.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            groups.take(3).forEach { grp ->
                                FilterChip(
                                    selected = selectedGroup?.id == grp.id,
                                    onClick = { onSelectGroup(grp) },
                                    label = { Text(grp.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        item {
                            Text("Expiry:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        items(listOf(24 to "24h", 72 to "3 days", 168 to "7 days", 720 to "30 days")) { (hrs, lbl) ->
                            FilterChip(
                                selected = expiryHours == hrs,
                                onClick = { onSelectExpiry(hrs) },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        item {
                            Text("Max Uses:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        items(listOf(1, 5, 10, 25, 50)) { count ->
                            FilterChip(
                                selected = maxUses == count,
                                onClick = { onSelectMaxUses(count) },
                                label = { Text("$count", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }

        // Generate Group Invitation Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Generate Group Invitation", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Restrict to Specific Phone Number", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = if (phoneRestricted) "Only this OTP-verified phone can join." else "Any OTP-verified user with the link can join up to Max Uses.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = phoneRestricted,
                            onCheckedChange = onTogglePhoneRestricted,
                            modifier = Modifier.testTag("invite_phone_restrict_switch")
                        )
                    }
                    OutlinedTextField(
                        value = manualName,
                        onValueChange = onManualNameChange,
                        label = { Text(if (phoneRestricted) "Contact Name (Optional)" else "Invitation Label (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("manual_contact_name_input")
                    )
                    if (phoneRestricted) {
                        OutlinedTextField(
                            value = manualPhone,
                            onValueChange = onManualPhoneChange,
                            label = { Text("Phone Number (e.g. +919876543210)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth().testTag("manual_phone_input")
                        )
                    }
                    val canGenerate = !isBusy && selectedGroup != null &&
                        (!phoneRestricted || InviteSecurityUtils.normalizePhoneToE164(manualPhone) != null)
                    Button(
                        onClick = onAddManualMember,
                        enabled = canGenerate,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_member_manual_button")
                    ) {
                        Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Group Invitation")
                    }
                }
            }
        }

        // On-Device Contacts Import Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Phone Contacts", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Contacts stay on your device. Only selected numbers receive an invitation.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onRequestOrImportContacts,
                            modifier = Modifier.height(48.dp).testTag("import_contacts_button")
                        ) {
                            Text(if (hasPermission && contactsLoaded) "Refresh" else "Import")
                        }
                    }

                    if (contactsLoaded) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            placeholder = { Text("Search name or phone number") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("contacts_search_input")
                        )
                    }
                }
            }
        }

        if (selectedContactIds.isNotEmpty()) {
            item {
                Button(
                    onClick = onInviteSelectedContacts,
                    enabled = !isBusy && selectedGroup != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("invite_selected_contacts_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send Invitations (${selectedContactIds.size} selected)")
                }
            }
        }

        if (contactsLoaded && filteredContacts.isEmpty()) {
            item {
                Text(
                    "No matching phone contacts found.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }

        items(filteredContacts, key = { it.id }) { contact ->
            val alreadyInvited = contact.phoneHash in invitedPhoneHashes
            val isSelected = contact.id in selectedContactIds
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !alreadyInvited) { onToggleSelectContact(contact.id) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Checkbox(
                        checked = isSelected || alreadyInvited,
                        enabled = !alreadyInvited,
                        onCheckedChange = { if (!alreadyInvited) onToggleSelectContact(contact.id) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(contact.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(contact.normalizedPhoneE164, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (alreadyInvited) {
                        Surface(
                            color = MutedGreenDarkSoft,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                "INVITED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InvitationsListTab(
    invitationsState: UiState<List<GroupInvitation>>,
    isAdmin: Boolean,
    onRevokeInvitation: (GroupInvitation) -> Unit,
    onEnterInviteLinkClick: () -> Unit,
    onCopyTemplate: (GroupInvitation) -> Unit
) {
    when (invitationsState) {
        is UiState.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MetallicGold)
        }

        is UiState.Error -> Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(invitationsState.message, color = MutedRed)
        }

        is UiState.Success -> {
            val list = invitationsState.data
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    OutlinedButton(
                        onClick = onEnterInviteLinkClick,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Have an Invite Link? Redeem Here")
                    }
                }

                if (list.isEmpty()) {
                    item {
                        Text(
                            "No invitations sent yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                }

                items(list, key = { it.id }) { inv ->
                    val status = inv.effectiveStatus
                    val (bg, fg) = when (status) {
                        InvitationStatus.PENDING -> SoftAmberDarkSoft to SoftAmber
                        InvitationStatus.ACCEPTED -> MutedGreenDarkSoft to MutedGreen
                        InvitationStatus.REVOKED, InvitationStatus.EXPIRED -> MutedRedDarkSoft to MutedRed
                    }
                    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(inv.invitedContactName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Surface(color = bg, shape = MaterialTheme.shapes.small) {
                                    Text(
                                        text = status.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                "Group: ${inv.groupName} • ${inv.invitedPhoneMasked} • Ref: ${inv.tokenPrefix}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            inv.expiresAt?.toDate()?.let { exp ->
                                Text(
                                    "Expires: ${dateFmt.format(exp)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isAdmin && status == InvitationStatus.PENDING) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onCopyTemplate(inv) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Template", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onRevokeInvitation(inv) },
                                        border = BorderStroke(1.dp, MutedRed.copy(alpha = 0.6f)),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, tint = MutedRed, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Revoke", color = MutedRed, maxLines = 1)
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

@Composable
private fun ShareInvitationDialog(
    result: CreatedInvitationResult,
    apkDownloadUrl: String,
    onDismiss: () -> Unit,
    onCopyLink: () -> Unit,
    onCopyApkLink: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onShareEmail: () -> Unit,
    onShareBoth: () -> Unit
) {
    val hasValidApk = InviteSecurityUtils.isValidHttpsUrl(apkDownloadUrl)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Secure Invitation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (result.invitation.phoneRestricted) {
                        "Restricted to ${result.invitation.invitedPhoneMasked} • Max ${result.invitation.effectiveMaxUses} use(s) • ${result.invitation.groupName}"
                    } else {
                        "Open verified link • Max ${result.invitation.effectiveMaxUses} use(s) • ${result.invitation.groupName}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = result.shareMessage,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onShareWhatsApp,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("share_whatsapp_button")
                    ) {
                        Text("Share via WhatsApp", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onShareEmail,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("share_email_button")
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Email", maxLines = 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onCopyLink,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("copy_invite_link_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy Invite", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onCopyApkLink,
                        enabled = hasValidApk,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("copy_apk_link_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy APK", maxLines = 1)
                    }
                }
                Button(
                    onClick = onShareBoth,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("share_both_links_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Both Links")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cb.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun openExternalUrl(context: Context, url: String, onError: (String) -> Unit) {
    if (!InviteSecurityUtils.isValidHttpsUrl(url)) {
        onError("Official download URL is not a valid HTTPS link.")
        return
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())))
    } catch (_: Exception) {
        onError("No browser available to open the download link.")
    }
}

private fun shareViaWhatsApp(context: Context, message: String) {
    val encoded = Uri.encode(message)
    val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=$encoded"))
    try {
        context.startActivity(waIntent)
    } catch (_: Exception) {
        shareViaSystemSheet(context, message)
    }
}

private fun shareViaEmail(context: Context, subject: String, body: String) {
    val emailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    try {
        context.startActivity(emailIntent)
    } catch (_: Exception) {
        shareViaSystemSheet(context, body)
    }
}

private fun shareViaSystemSheet(context: Context, message: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share ELITE GUARD Invitation"))
}

