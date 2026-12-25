package com.example.ui.messaging

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.ui.platform.LocalContext
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.example.data.model.CampusGroup
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.DeliveryStatus
import com.example.data.model.DirectoryEntry
import com.example.data.model.GroupCategory
import com.example.data.model.MediaAuditEntry
import com.example.data.model.MediaCategory
import com.example.data.model.MediaSecurityPolicy
import com.example.data.model.MediaUploadProgress
import com.example.data.model.MessageType
import com.example.data.model.NotificationItem
import com.example.data.model.QuestionPaper
import com.example.data.model.SecurityEvent
import com.example.data.model.SharingPermission
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.ui.components.AvatarImageOrInitials
import com.example.ui.components.encodeUriToCompactBase64
import com.example.ui.UiState
import com.example.ui.components.ContentProtectionPolicyBanner
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.RoleBadge
import com.example.ui.components.UserAvatarCircle
import com.example.ui.components.formatTimeOnly
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBorder
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.ChampagneGoldSoft
import com.example.ui.theme.CreamBg
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.IvorySurface
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedGreenSoft
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedSoft
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.SoftAmberBorder
import com.example.ui.theme.SoftAmberSoft
import com.example.ui.theme.SoftBeigeBorder
import com.example.ui.theme.SoftSand
import com.example.ui.theme.WarmGrey
import com.example.ui.theme.WarmWhiteCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Notifications

@Composable
fun ChatsInboxScreen(
    currentUser: UserAccount,
    conversationsState: UiState<List<Conversation>>,
    directoryState: UiState<List<DirectoryEntry>>,
    groups: List<CampusGroup> = emptyList(),
    papers: List<QuestionPaper> = emptyList(),
    unreadNotificationsCount: Int = 0,
    recentNotifications: List<NotificationItem> = emptyList(),
    onOpenGroups: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    onOpenAlerts: () -> Unit = {},
    onOpenConversation: (String) -> Unit,
    onStartDirectChat: (DirectoryEntry) -> Unit,
    onAddContactToGroup: (DirectoryEntry, CampusGroup) -> Unit = { _, _ -> },
    onTogglePin: (Conversation) -> Unit,
    onToggleMute: (Conversation) -> Unit,
    onToggleArchive: (Conversation) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var selectedActionPeer by remember { mutableStateOf<DirectoryEntry?>(null) }

    val conversations = (conversationsState as? UiState.Success)?.data ?: emptyList()
    val directory = (directoryState as? UiState.Success)?.data ?: emptyList()

    val filtered = remember(conversations, searchQuery, showArchived, currentUser.userId) {
        conversations.filter { conv ->
            val archived = currentUser.userId in conv.archivedByUids
            val matchesArchive = if (showArchived) archived else !archived
            val matchesSearch = searchQuery.isBlank() ||
                conv.title.contains(searchQuery, ignoreCase = true) ||
                conv.lastMessagePreview.contains(searchQuery, ignoreCase = true)
            matchesArchive && matchesSearch
        }
    }

    val firstName = currentUser.displayName.trim().substringBefore(" ").ifBlank { "Member" }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Immediate lightweight Welcome Dashboard Overview (first-open experience)
            item(key = "welcome_dashboard") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                        .testTag("welcome_dashboard_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Welcome back, $firstName",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${currentUser.department} • ${currentUser.registerNumber}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = MutedGreenSoft,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, MutedGreen.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = MutedGreen, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("E2EE", style = MaterialTheme.typography.labelSmall, color = MutedGreen)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DashboardQuickTile(
                                label = "Groups",
                                count = "${groups.size}",
                                icon = Icons.Default.Groups,
                                onClick = onOpenGroups,
                                modifier = Modifier.weight(1f).testTag("quick_tile_groups")
                            )
                            DashboardQuickTile(
                                label = "Papers",
                                count = "${papers.size}",
                                icon = Icons.Default.Description,
                                onClick = onOpenVault,
                                modifier = Modifier.weight(1f).testTag("quick_tile_papers")
                            )
                            DashboardQuickTile(
                                label = "Alerts",
                                count = "$unreadNotificationsCount",
                                icon = Icons.Default.Notifications,
                                onClick = onOpenAlerts,
                                accentColor = if (unreadNotificationsCount > 0) MutedRed else ChampagneGoldDeep,
                                modifier = Modifier.weight(1f).testTag("quick_tile_alerts")
                            )
                        }

                        recentNotifications.firstOrNull()?.let { latest ->
                            Surface(
                                onClick = onOpenAlerts,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Notifications,
                                        contentDescription = null,
                                        tint = ChampagneGoldDeep,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = latest.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Search & Filter Controls
            item(key = "search_and_filters") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search encrypted chats & groups...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_search_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showArchived,
                            onClick = { showArchived = false },
                            label = { Text("Active (${conversations.count { currentUser.userId !in it.archivedByUids }})") }
                        )
                        FilterChip(
                            selected = showArchived,
                            onClick = { showArchived = true },
                            label = { Text("Archived (${conversations.count { currentUser.userId in it.archivedByUids }})") }
                        )
                    }
                }
            }

            when (conversationsState) {
                is UiState.Loading -> {
                    item(key = "loading") {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.CircularProgressIndicator(color = ChampagneGoldDeep)
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "error") {
                        EmptyVaultState(
                            icon = Icons.Default.Security,
                            title = "Sync Notice",
                            subtitle = conversationsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        item(key = "empty") {
                            EmptyVaultState(
                                icon = Icons.Default.Forum,
                                title = if (showArchived) "No Archived Chats" else "No Active Channels",
                                subtitle = "Tap the + button below to start an end-to-end encrypted chat with Faculty or peers."
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { conv ->
                            val isPinned = currentUser.userId in conv.pinnedByUids
                            val isMuted = currentUser.userId in conv.mutedByUids
                            val isArchived = currentUser.userId in conv.archivedByUids
                            var menuOpen by remember { mutableStateOf(false) }

                            Card(
                                onClick = { onOpenConversation(conv.id) },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isPinned) ChampagneGoldSoft.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surfaceContainerLowest
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isPinned) ChampagneGoldBorder else MaterialTheme.colorScheme.outline
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("conversation_item_${conv.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatarCircle(
                                        name = conv.title,
                                        online = conv.type == "DIRECT",
                                        accentColor = if (conv.type == "GROUP") ChampagneGoldDeep else ChampagneGold
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = conv.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = formatTimeOnly(conv.updatedAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                val othersTyping = conv.typingUids.any { it != currentUser.userId }
                                                Icon(
                                                    imageVector = Icons.Default.Lock,
                                                    contentDescription = null,
                                                    tint = MutedGreen,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = if (othersTyping) "Typing..." else conv.lastMessagePreview.ifBlank { "E2EE channel ready" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (othersTyping) ChampagneGoldDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (conv.lastMessageSenderId.isNotBlank() && conv.lastMessageSenderId != currentUser.userId) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(ChampagneGoldDeep)
                                                    )
                                                }
                                                if (isPinned) {
                                                    Icon(Icons.Default.PushPin, contentDescription = "Pinned", tint = ChampagneGoldDeep, modifier = Modifier.size(14.dp))
                                                }
                                                if (isMuted) {
                                                    Icon(Icons.Default.NotificationsOff, contentDescription = "Muted", tint = WarmGrey, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }
                                        Box {
                                            IconButton(onClick = { menuOpen = true }) {
                                                Icon(
                                                    imageVector = if (isArchived) Icons.Default.Archive else Icons.Default.PushPin,
                                                    contentDescription = "Chat options",
                                                    tint = WarmGrey,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                                DropdownMenuItem(
                                                    text = { Text(if (isPinned) "Unpin Chat" else "Pin Chat") },
                                                    onClick = { menuOpen = false; onTogglePin(conv) }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (isMuted) "Unmute Notifications" else "Mute Chat") },
                                                    onClick = { menuOpen = false; onToggleMute(conv) }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (isArchived) "Unarchive" else "Archive Chat") },
                                                    onClick = { menuOpen = false; onToggleArchive(conv) }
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

        FloatingActionButton(
            onClick = { showNewChatDialog = true },
            containerColor = ChampagneGoldDeep,
            contentColor = WarmWhiteCard,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("new_chat_fab")
        ) {
            Icon(Icons.Default.AddComment, contentDescription = "Start new encrypted chat")
        }
    }

    if (showNewChatDialog) {
        val peers = directory.filter { it.userId != currentUser.userId }
        AlertDialog(
            onDismissRequest = { showNewChatDialog = false },
            title = { Text("Select Contact") },
            text = {
                if (peers.isEmpty()) {
                    Text("No other active verified campus accounts found in the directory yet.")
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(peers, key = { it.userId }) { peer ->
                            Surface(
                                onClick = {
                                    showNewChatDialog = false
                                    selectedActionPeer = peer
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_picker_contact_${peer.userId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatarCircle(name = peer.displayName, online = peer.online)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(peer.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${peer.department} • ${peer.registerNumber}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    RoleBadge(peer.parsedRole)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewChatDialog = false }) { Text("Close") }
            }
        )
    }

    selectedActionPeer?.let { peer ->
        val manageableGroups = remember(groups, currentUser.userId, currentUser.parsedRole) {
            groups.filter { grp ->
                currentUser.userId in grp.memberUids && grp.isGroupAdmin(currentUser.userId)
            }
        }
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
}

@Composable
fun ContactActionDialog(
    peer: DirectoryEntry,
    manageableGroups: List<CampusGroup>,
    onDismiss: () -> Unit,
    onNormalChat: () -> Unit,
    onSelectGroup: (CampusGroup) -> Unit
) {
    var showGroupPicker by remember(peer.userId) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("contact_action_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UserAvatarCircle(name = peer.displayName, online = peer.online)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = peer.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${peer.parsedRole.label} • ${peer.department}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            if (!showGroupPicker) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose how you want to connect with ${peer.displayName}:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        onClick = onNormalChat,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contact_action_normal_chat")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Forum,
                                contentDescription = "Normal Chat",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Normal Chat",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Open a private one-to-one encrypted chat",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = { showGroupPicker = true },
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contact_action_group")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = "Group",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Group",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Add to an authorized group and open its chat",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Select a group you manage to add ${peer.displayName}:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (manageableGroups.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "You don't manage any groups yet. Create a group in the Groups tab first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(220.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(manageableGroups, key = { it.id }) { grp ->
                                val alreadyInGroup = peer.userId in grp.memberUids
                                Surface(
                                    onClick = { onSelectGroup(grp) },
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (alreadyInGroup) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    ),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("contact_action_group_row_${grp.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (alreadyInGroup) Icons.Default.Check else Icons.Default.GroupAdd,
                                            contentDescription = if (alreadyInGroup) "Already member" else "Add to group",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = grp.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (alreadyInGroup) "${grp.memberUids.size} members • Already in group (open chat)"
                                                else "${grp.memberUids.size} members • Tap to add & open chat",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (showGroupPicker) {
                TextButton(
                    onClick = { showGroupPicker = false },
                    modifier = Modifier.testTag("contact_action_back_button")
                ) {
                    Text("Back")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun DashboardQuickTile(
    label: String,
    count: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    accentColor: androidx.compose.ui.graphics.Color = ChampagneGoldDeep,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = IvorySurface,
        border = BorderStroke(1.dp, SoftBeigeBorder),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(14.dp))
                Text(count, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = DeepCharcoal)
            }
            Text(label, style = MaterialTheme.typography.labelSmall, color = WarmGrey, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatThreadScreen(
    currentUser: UserAccount,
    conversation: Conversation,
    messagesState: UiState<List<ChatMessage>>,
    decryptedCache: Map<String, String>,
    directory: List<DirectoryEntry>,
    availablePapers: List<QuestionPaper>,
    group: CampusGroup? = null,
    securityEvents: List<SecurityEvent> = emptyList(),
    onBack: () -> Unit,
    onDecryptBatch: (List<ChatMessage>) -> Unit,
    onSendMessage: (String, MessageType, ChatMessage?) -> Unit,
    onEditMessage: (ChatMessage, String) -> Unit = { _, _ -> },
    onMarkMessagesRead: (List<ChatMessage>) -> Unit = {},
    onTypingChanged: (Boolean) -> Unit = {},
    onToggleReaction: (ChatMessage, String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onUpdateGroupSettings: (
        group: CampusGroup,
        name: String,
        description: String,
        memberUids: List<String>,
        additionalAdminUids: List<String>,
        adminOnlyMessaging: Boolean,
        allowAttachments: Boolean,
        allowDocumentSharing: Boolean,
        restrictForwarding: Boolean,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onUpdateGroupSettingsV2: ((
        group: CampusGroup,
        name: String,
        description: String,
        memberUids: List<String>,
        additionalAdminUids: List<String>,
        sharingPermission: SharingPermission,
        allowAttachments: Boolean,
        allowDocumentSharing: Boolean,
        restrictForwarding: Boolean,
        avatarBase64: String,
        archived: Boolean,
        onDone: () -> Unit
    ) -> Unit)? = null,
    onArchiveGroup: (CampusGroup, Boolean) -> Unit = { _, _ -> },
    onDeleteGroup: (CampusGroup) -> Unit = {},
    onToggleBlockUser: (String) -> Unit = {},
    onAttemptRestrictedPaperShare: (QuestionPaper) -> Unit,
    mediaUploadProgress: MediaUploadProgress? = null,
    onUploadAttachmentUri: (Uri, Boolean, ChatMessage?) -> Unit = { _, _, _ -> },
    onUploadVoiceNote: (File, Long, Boolean, ChatMessage?, () -> Unit) -> Unit = { _, _, _, _, done -> done() },
    onFetchMediaFileForPreview: suspend (ChatMessage) -> Result<File> = { Result.failure(IllegalStateException("Preview unavailable")) },
    onFetchMediaBytesForDownload: suspend (ChatMessage) -> Result<ByteArray> = { Result.failure(IllegalStateException("Download unavailable")) },
    onToggleMediaAllowDownload: (ChatMessage, Boolean) -> Unit = { _, _ -> },
    onDeleteSharedMedia: (ChatMessage) -> Unit = {},
    onFetchMediaAudit: suspend (String) -> List<MediaAuditEntry> = { emptyList() },
    onShowMessage: (String) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var messageText by remember { mutableStateOf("") }
    var searchInChat by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editingTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editDraft by remember { mutableStateOf("") }
    var showAttachSheet by remember { mutableStateOf(false) }
    var allowDownloadForNewAttachment by remember { mutableStateOf(false) }
    var selectedMessageForMenu by remember { mutableStateOf<ChatMessage?>(null) }
    var showPaperShareGuardDialog by remember { mutableStateOf(false) }
    var showGroupSettingsDialog by remember { mutableStateOf(false) }
    var showMicRationaleDialog by remember { mutableStateOf(false) }

    // Secure preview & authorized download state
    var previewMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var previewAudit by remember { mutableStateOf<List<MediaAuditEntry>>(emptyList()) }
    var pendingDownloadMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var loadingVoiceTrackId by remember { mutableStateOf<String?>(null) }

    // Real voice recorder & single-active playback manager
    val voiceRecorder = remember(context) { VoiceNoteRecorder(context.applicationContext) }
    val voicePlaybackManager = remember { VoicePlaybackManager() }
    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.release()
            voicePlaybackManager.stop()
        }
    }

    val isGroupChat = conversation.type == "GROUP" || group != null
    val isGroupAdmin = group?.isGroupAdmin(currentUser.userId) == true
    val sharingMode = group?.effectiveSharingPermission ?: SharingPermission.ALL_MEMBERS
    val isAdminOnlyRestricted = group != null && !group.canUserShare(currentUser.userId)
    val attachmentsAllowed = group?.allowAttachments != false || isGroupAdmin
    val directPeerUid = remember(conversation, currentUser.userId) {
        if (!isGroupChat) conversation.participantUids.firstOrNull { it != currentUser.userId } else null
    }
    val isPeerBlocked = directPeerUid != null && directPeerUid in currentUser.blockedUids
    val othersTyping = conversation.typingUids.filter { it != currentUser.userId }

    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()
    // Keep previewMessage synced with real-time Firestore allowDownload/deleted changes
    val livePreviewMessage = previewMessage?.let { target ->
        messages.firstOrNull { it.id == target.id } ?: target
    }

    LaunchedEffect(messages, directory) {
        if (messages.isNotEmpty()) {
            onDecryptBatch(messages)
            onMarkMessagesRead(messages)
        }
    }

    LaunchedEffect(messageText.isNotBlank()) {
        if (!isAdminOnlyRestricted && !isPeerBlocked) {
            onTypingChanged(messageText.isNotBlank())
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadAttachmentUri(uri, allowDownloadForNewAttachment, replyTarget)
            replyTarget = null
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onUploadAttachmentUri(uri, allowDownloadForNewAttachment, replyTarget)
            replyTarget = null
        }
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { targetUri ->
        val msg = pendingDownloadMessage
        pendingDownloadMessage = null
        if (targetUri == null || msg == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = onFetchMediaBytesForDownload(msg)
            res.onSuccess { bytes ->
                val writeRes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(targetUri)?.use { out ->
                            out.write(bytes)
                        } ?: throw IllegalStateException("Could not open save destination.")
                    }
                }
                writeRes.onSuccess {
                    onShowMessage("Saved authorized copy of ${msg.fileName ?: "file"}.")
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to save file.")
                }
            }.onFailure { err ->
                onShowMessage(err.message ?: "Download blocked by policy.")
            }
        }
    }

    val recordAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voicePlaybackManager.stop()
            val started = voiceRecorder.startRecording()
            if (!started) {
                onShowMessage(voiceRecorder.errorMessage ?: "Unable to start microphone.")
            }
        } else {
            onShowMessage("Microphone permission is required to record voice messages.")
        }
    }

    fun requestStartVoiceNote() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            voicePlaybackManager.stop()
            if (!voiceRecorder.startRecording()) {
                onShowMessage(voiceRecorder.errorMessage ?: "Unable to start microphone.")
            }
        } else {
            showMicRationaleDialog = true
        }
    }

    fun openAttachmentPreview(msg: ChatMessage) {
        previewMessage = msg
        previewFile = null
        previewError = null
        previewLoading = true
        previewAudit = emptyList()
        scope.launch {
            val fileRes = onFetchMediaFileForPreview(msg)
            fileRes.onSuccess { f ->
                previewFile = f
                previewLoading = false
            }.onFailure { err ->
                previewError = err.message ?: "Unable to load secure file preview."
                previewLoading = false
            }
            val mid = msg.mediaId
            if (!mid.isNullOrBlank()) {
                previewAudit = onFetchMediaAudit(mid)
            }
        }
    }

    fun triggerVoicePlayback(msg: ChatMessage) {
        val trackId = msg.mediaId ?: msg.id
        if (voicePlaybackManager.activeTrackId == trackId) {
            val existingFile = File(context.cacheDir, "eg_secure_media/$trackId.${msg.fileExtension ?: "m4a"}")
            if (existingFile.exists()) {
                voicePlaybackManager.togglePlay(trackId, existingFile)
                return
            }
        }
        loadingVoiceTrackId = trackId
        scope.launch {
            val res = onFetchMediaFileForPreview(msg)
            loadingVoiceTrackId = null
            res.onSuccess { audioFile ->
                voicePlaybackManager.togglePlay(trackId, audioFile)
            }.onFailure { err ->
                onShowMessage(err.message ?: "Unable to load voice message.")
            }
        }
    }

    val headerSubtitle = when {
        othersTyping.isNotEmpty() -> "Typing..."
        group != null && sharingMode != SharingPermission.ALL_MEMBERS -> "${sharingMode.shortLabel} • ${conversation.participantUids.size} members"
        else -> "E2EE • ${conversation.participantUids.size} members"
    }

    ChatScreenScaffold(
        header = {
            ChatThreadHeaderBar(
                title = group?.name ?: conversation.title,
                subtitle = headerSubtitle,
                isGroup = group != null,
                avatarBase64 = group?.avatarBase64,
                highlightSubtitle = othersTyping.isNotEmpty(),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showSearchBar = !showSearchBar }) {
                        Icon(Icons.Default.Search, contentDescription = "Search messages")
                    }
                    if (group != null) {
                        IconButton(
                            onClick = { showGroupSettingsDialog = true },
                            modifier = Modifier.testTag("group_settings_button")
                        ) {
                            Icon(
                                imageVector = if (isGroupAdmin) Icons.Default.Settings else Icons.Default.Info,
                                contentDescription = "Group Info and Settings",
                                tint = ChampagneGoldDeep
                            )
                        }
                    } else if (directPeerUid != null) {
                        IconButton(
                            onClick = { onToggleBlockUser(directPeerUid) },
                            modifier = Modifier.testTag("toggle_block_user_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = if (isPeerBlocked) "Unblock User" else "Block User",
                                tint = if (isPeerBlocked) MutedRed else WarmGrey
                            )
                        }
                    }
                }
            )
            if (showSearchBar) {
                OutlinedTextField(
                    value = searchInChat,
                    onValueChange = { searchInChat = it },
                    placeholder = { Text("Filter messages in thread...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        },
        bottomBar = {
            // Upload progress banner
            mediaUploadProgress?.let { progress ->
                MediaUploadProgressBanner(progress = progress)
            }

            // Reply banner
            if (replyTarget != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Reply, contentDescription = null, tint = ChampagneGoldDeep, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Replying to ${replyTarget!!.senderName}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { replyTarget = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel reply", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Composer Bar or Admins-Only / Blocked Banner / Active Voice Recorder
            if (isAdminOnlyRestricted) {
                Surface(
                    color = SoftAmberSoft,
                    border = BorderStroke(1.dp, SoftAmberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admins_only_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = SoftAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = sharingMode.restrictionBanner.ifBlank {
                                "Only Group Owner and Admins can share information in this group."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepCharcoal,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else if (isPeerBlocked && directPeerUid != null) {
                Surface(
                    color = MutedRedSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "You blocked this contact.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedRed
                        )
                        TextButton(onClick = { onToggleBlockUser(directPeerUid) }) {
                            Text("Unblock")
                        }
                    }
                }
            } else if (voiceRecorder.phase != VoiceRecordingPhase.IDLE) {
                VoiceRecordingBar(
                    recorder = voiceRecorder,
                    playbackManager = voicePlaybackManager,
                    onSendRecording = { file, durMs ->
                        val activeReply = replyTarget
                        replyTarget = null
                        onUploadVoiceNote(file, durMs, allowDownloadForNewAttachment, activeReply) {
                            voiceRecorder.finishAfterSend()
                        }
                    },
                    onCancel = {
                        voiceRecorder.cancelRecording()
                    }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (attachmentsAllowed) {
                        IconButton(
                            onClick = { showAttachSheet = true },
                            modifier = Modifier.testTag("chat_attach_button")
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Attach file", tint = ChampagneGoldDeep)
                        }
                    }
                    OutlinedTextField(
                        value = messageText,
                        onValueChange = { messageText = it },
                        placeholder = { Text("Encrypted message...") },
                        maxLines = 4,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    if (attachmentsAllowed && messageText.isBlank()) {
                        IconButton(
                            onClick = { requestStartVoiceNote() },
                            modifier = Modifier.testTag("chat_mic_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "Record voice note", tint = ChampagneGoldDeep)
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = {
                            if (messageText.isNotBlank()) {
                                onSendMessage(messageText, MessageType.E2EE_TEXT, replyTarget)
                                messageText = ""
                                replyTarget = null
                                onTypingChanged(false)
                            } else if (attachmentsAllowed) {
                                requestStartVoiceNote()
                            }
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ChampagneGoldDeep)
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = if (messageText.isNotBlank() || !attachmentsAllowed) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic,
                            contentDescription = if (messageText.isNotBlank() || !attachmentsAllowed) "Send" else "Record voice message",
                            tint = WarmWhiteCard
                        )
                    }
                }
            }
        }
    ) {
        Surface(
            color = ChampagneGoldSoft.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, SoftBeigeBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (group?.adminOnlyMessaging == true) {
                    "ELITE GUARD Content Protection • Admins-Only Channel • E2EE encrypted; forwarding & resharing of shared files disabled."
                } else {
                    "ELITE GUARD Content Protection • E2EE encrypted (ECDH P-256 + AES-GCM). Forwarding of shared files & voice notes is disabled."
                },
                style = MaterialTheme.typography.labelSmall,
                color = WarmGrey,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        val visibleMessages = remember(messages, decryptedCache, searchInChat) {
            if (searchInChat.isBlank()) messages
            else messages.filter { msg ->
                val body = decryptedCache[msg.id] ?: msg.fileName ?: msg.ciphertext
                body.contains(searchInChat, ignoreCase = true) ||
                    msg.senderName.contains(searchInChat, ignoreCase = true) ||
                    (msg.fileName?.contains(searchInChat, ignoreCase = true) == true)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(visibleMessages, key = { it.id }) { msg ->
                val isMine = msg.senderId == currentUser.userId
                val plainBody = decryptedCache[msg.id] ?: if (msg.deleted) "Message deleted" else "Decrypting..."
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    Surface(
                        color = if (isMine) ChampagneGoldSoft else MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isMine) 16.dp else 4.dp,
                            bottomEnd = if (isMine) 4.dp else 16.dp
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isMine) ChampagneGoldBorder else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .widthIn(max = 316.dp)
                            .combinedClickable(
                                onClick = {
                                    if (msg.hasAttachment && !msg.deleted && msg.parsedMediaCategory != MediaCategory.VOICE_NOTE) {
                                        openAttachmentPreview(msg)
                                    }
                                },
                                onLongClick = { selectedMessageForMenu = msg }
                            )
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            if (!isMine) {
                                Text(
                                    text = msg.senderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ChampagneGoldDeep
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                            if (!msg.replyPreview.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp)
                                ) {
                                    Text(
                                        text = "Replying to: ${msg.replyPreview}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarmGrey,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(6.dp)
                                    )
                                }
                            }
                            when {
                                msg.deleted -> {
                                    Text(
                                        text = "This message was deleted",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = WarmGrey
                                    )
                                }
                                msg.hasAttachment && msg.parsedMediaCategory == MediaCategory.VOICE_NOTE -> {
                                    val trackId = msg.mediaId ?: msg.id
                                    VoiceMessageBubbleContent(
                                        trackId = trackId,
                                        senderName = msg.senderName,
                                        durationMs = msg.audioDurationMs,
                                        isMine = isMine,
                                        isLoading = loadingVoiceTrackId == trackId,
                                        playbackManager = voicePlaybackManager,
                                        onRequestPlay = { triggerVoicePlayback(msg) }
                                    )
                                }
                                msg.hasAttachment -> {
                                    AttachmentMessageCard(
                                        message = msg,
                                        onOpenPreview = { openAttachmentPreview(msg) },
                                        onDownload = if (msg.allowDownload) {
                                            {
                                                pendingDownloadMessage = msg
                                                saveDocumentLauncher.launch(msg.fileName ?: "elite_guard_file")
                                            }
                                        } else null
                                    )
                                }
                                else -> {
                                    Text(
                                        text = plainBody,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = DeepCharcoal
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.align(Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (msg.reactions.isNotEmpty()) {
                                    Text(
                                        text = msg.reactions.values.groupingBy { it }.eachCount()
                                            .entries.joinToString(" ") { "${it.key}${it.value}" },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                if (msg.edited && !msg.deleted) {
                                    Text(
                                        text = "Edited",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChampagneGoldDeep
                                    )
                                }
                                Text(
                                    text = formatTimeOnly(msg.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmGrey
                                )
                                if (isMine) {
                                    val isSeen = msg.readByUids.size > 1 || msg.parsedDelivery == DeliveryStatus.READ
                                    Icon(
                                        imageVector = if (isSeen || msg.parsedDelivery == DeliveryStatus.DELIVERED) Icons.Default.DoneAll else Icons.Default.Check,
                                        contentDescription = if (isSeen) "Seen" else msg.deliveryStatus,
                                        tint = if (isSeen) MutedGreen else WarmGrey,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Action Dialog (Reply / React / Edit / Delete — strictly NO Forward/Reshare)
    selectedMessageForMenu?.let { msg ->
        val canManageAttachment = msg.senderId == currentUser.userId || isGroupAdmin
        AlertDialog(
            onDismissRequest = { selectedMessageForMenu = null },
            title = { Text("Message Actions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("👍", "🔒", "✅", "📌").forEach { emoji ->
                            OutlinedButton(onClick = {
                                onToggleReaction(msg, emoji)
                                selectedMessageForMenu = null
                            }) { Text(emoji) }
                        }
                    }
                    if (!isAdminOnlyRestricted) {
                        TextButton(onClick = {
                            replyTarget = msg
                            selectedMessageForMenu = null
                        }) {
                            Icon(Icons.Default.Reply, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Reply")
                        }
                    }
                    if (msg.hasAttachment && !msg.deleted) {
                        Text(
                            text = "Forwarding and resharing are permanently disabled for protected files and voice notes.",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGrey
                        )
                        if (canManageAttachment) {
                            TextButton(onClick = {
                                onToggleMediaAllowDownload(msg, !msg.allowDownload)
                                selectedMessageForMenu = null
                            }) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = ChampagneGoldDeep)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (msg.allowDownload) "Switch to View-Only" else "Allow Download",
                                    color = ChampagneGoldDeep
                                )
                            }
                        }
                    }
                    if (!isAdminOnlyRestricted && msg.senderId == currentUser.userId && !msg.deleted && !msg.hasAttachment && msg.parsedType != MessageType.PAPER_CARD) {
                        TextButton(onClick = {
                            editDraft = decryptedCache[msg.id] ?: msg.ciphertext
                            editingTarget = msg
                            selectedMessageForMenu = null
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = ChampagneGoldDeep)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Edit Message", color = ChampagneGoldDeep)
                        }
                    }
                    if (!msg.deleted && ((msg.hasAttachment && canManageAttachment) || (!isAdminOnlyRestricted && msg.senderId == currentUser.userId))) {
                        TextButton(onClick = {
                            if (msg.hasAttachment) onDeleteSharedMedia(msg) else onDeleteMessage(msg.id)
                            selectedMessageForMenu = null
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MutedRed)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (msg.hasAttachment) "Delete File" else "Delete Message", color = MutedRed)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMessageForMenu = null }) { Text("Close") }
            }
        )
    }

    // Edit Message Dialog
    editingTarget?.let { targetMsg ->
        AlertDialog(
            onDismissRequest = { editingTarget = null },
            title = { Text("Edit Encrypted Message") },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { editDraft = it },
                    label = { Text("Message") },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditMessage(targetMsg, editDraft)
                        editingTarget = null
                    },
                    enabled = editDraft.trim().isNotEmpty()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Microphone Permission Rationale Dialog
    if (showMicRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showMicRationaleDialog = false },
            title = { Text("Microphone Access") },
            text = {
                Text(
                    "ELITE GUARD requests microphone permission only while you record a voice message. Audio is uploaded securely to this private conversation and cannot be forwarded inside the app."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showMicRationaleDialog = false
                    recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text("Allow Microphone") }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationaleDialog = false }) { Text("Not Now") }
            }
        )
    }

    // 9-Option Secure Attachment Picker Dialog
    if (showAttachSheet) {
        AttachmentPickerDialog(
            hasPapers = availablePapers.isNotEmpty(),
            allowDownloadDefault = allowDownloadForNewAttachment,
            onToggleAllowDownload = { allowDownloadForNewAttachment = it },
            onPickCategory = { category ->
                showAttachSheet = false
                when (category) {
                    MediaCategory.PHOTO -> photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                    MediaCategory.DOCUMENT -> documentPickerLauncher.launch(MediaSecurityPolicy.DOCUMENT_MIME_TYPES)
                    MediaCategory.PDF -> documentPickerLauncher.launch(MediaSecurityPolicy.PDF_MIME_TYPES)
                    MediaCategory.WORD -> documentPickerLauncher.launch(MediaSecurityPolicy.WORD_MIME_TYPES)
                    MediaCategory.EXCEL -> documentPickerLauncher.launch(MediaSecurityPolicy.EXCEL_MIME_TYPES)
                    MediaCategory.POWERPOINT -> documentPickerLauncher.launch(MediaSecurityPolicy.PPT_MIME_TYPES)
                    MediaCategory.AUDIO -> documentPickerLauncher.launch(MediaSecurityPolicy.AUDIO_MIME_TYPES)
                    MediaCategory.VIDEO -> documentPickerLauncher.launch(MediaSecurityPolicy.VIDEO_MIME_TYPES)
                    MediaCategory.OTHER -> documentPickerLauncher.launch(MediaSecurityPolicy.OTHER_SAFE_MIME_TYPES)
                    MediaCategory.VOICE_NOTE -> requestStartVoiceNote()
                }
            },
            onAttachPaperGuard = {
                showAttachSheet = false
                showPaperShareGuardDialog = true
            },
            onDismiss = { showAttachSheet = false }
        )
    }

    // Inline Secure File Preview Dialog
    livePreviewMessage?.let { msg ->
        SecureFilePreviewDialog(
            message = msg,
            file = previewFile,
            isLoading = previewLoading,
            errorMessage = previewError,
            canManagePolicy = msg.senderId == currentUser.userId || isGroupAdmin,
            auditTrail = previewAudit,
            onToggleAllowDownload = { allow ->
                onToggleMediaAllowDownload(msg, allow)
            },
            onRequestDownloadSave = {
                pendingDownloadMessage = msg
                saveDocumentLauncher.launch(msg.fileName ?: "elite_guard_file")
            },
            onDeleteFile = {
                onDeleteSharedMedia(msg)
                previewMessage = null
            },
            onDismiss = {
                previewMessage = null
                previewFile = null
                previewError = null
            }
        )
    }

    // Leak Prevention Test / Guard when attempting to attach a restricted paper in chat
    if (showPaperShareGuardDialog) {
        AlertDialog(
            onDismissRequest = { showPaperShareGuardDialog = false },
            title = { Text("ELITE GUARD Policy Check") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Select a question paper to verify sharing policy for '${conversation.title}':",
                        style = MaterialTheme.typography.bodySmall
                    )
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(availablePapers, key = { it.id }) { paper ->
                            Surface(
                                onClick = {
                                    showPaperShareGuardDialog = false
                                    onAttemptRestrictedPaperShare(paper)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(paper.title, style = MaterialTheme.typography.titleSmall)
                                    Text("${paper.subjectCode} • ${paper.parsedConfidentiality.label}", style = MaterialTheme.typography.labelSmall, color = MutedRed)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPaperShareGuardDialog = false }) { Text("Close") }
            }
        )
    }

    if (showGroupSettingsDialog && group != null) {
        GroupInfoSettingsDialog(
            currentUser = currentUser,
            group = group,
            directory = directory,
            securityEvents = securityEvents,
            onDismiss = { showGroupSettingsDialog = false },
            onSave = { name, desc, members, addAdmins, adminOnly, attachments, docSharing, restrictFwd ->
                onUpdateGroupSettings(
                    group, name, desc, members, addAdmins, adminOnly, attachments, docSharing, restrictFwd
                ) { showGroupSettingsDialog = false }
            },
            onSaveV2 = if (onUpdateGroupSettingsV2 != null) {
                { name, desc, members, addAdmins, mode, attachments, docSharing, restrictFwd, avatarB64, archived ->
                    onUpdateGroupSettingsV2(
                        group, name, desc, members, addAdmins, mode, attachments, docSharing, restrictFwd, avatarB64, archived
                    ) { showGroupSettingsDialog = false }
                }
            } else null,
            onArchiveGroup = { archived ->
                onArchiveGroup(group, archived)
                showGroupSettingsDialog = false
            },
            onDeleteGroup = {
                onDeleteGroup(group)
                showGroupSettingsDialog = false
            }
        )
    }
}

@Composable
fun GroupInfoSettingsDialog(
    currentUser: UserAccount,
    group: CampusGroup,
    directory: List<DirectoryEntry>,
    securityEvents: List<SecurityEvent>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        description: String,
        memberUids: List<String>,
        additionalAdminUids: List<String>,
        adminOnlyMessaging: Boolean,
        allowAttachments: Boolean,
        allowDocumentSharing: Boolean,
        restrictForwarding: Boolean
    ) -> Unit,
    onSaveV2: ((
        name: String,
        description: String,
        memberUids: List<String>,
        additionalAdminUids: List<String>,
        sharingPermission: SharingPermission,
        allowAttachments: Boolean,
        allowDocumentSharing: Boolean,
        restrictForwarding: Boolean,
        avatarBase64: String,
        archived: Boolean
    ) -> Unit)? = null,
    onArchiveGroup: (Boolean) -> Unit = {},
    onDeleteGroup: () -> Unit = {},
    onBlockMember: (memberUid: String, memberName: String) -> Unit = { _, _ -> },
    onLeaveGroup: () -> Unit = {},
    onInviteContacts: () -> Unit = {}
) {
    val context = LocalContext.current
    val isGroupOwner = group.isGroupOwner(currentUser.userId)
    val canManage = group.isGroupAdmin(currentUser.userId)
    var name by remember(group.id) { mutableStateOf(group.name) }
    var description by remember(group.id) { mutableStateOf(group.description) }
    var memberUids by remember(group.id) { mutableStateOf(group.memberUids.toSet()) }
    var additionalAdminUids by remember(group.id) { mutableStateOf(group.effectiveAdminUids) }
    var sharingPermission by remember(group.id) { mutableStateOf(group.effectiveSharingPermission) }
    var allowAttachments by remember(group.id) { mutableStateOf(group.allowAttachments) }
    var allowDocumentSharing by remember(group.id) { mutableStateOf(group.allowDocumentSharing) }
    var restrictForwarding by remember(group.id) { mutableStateOf(group.restrictForwarding) }
    var avatarBase64 by remember(group.id) { mutableStateOf(group.avatarBase64) }
    var archived by remember(group.id) { mutableStateOf(group.archived) }
    var confirmDelete by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && canManage) {
            encodeUriToCompactBase64(context, uri)?.let { avatarBase64 = it }
        }
    }

    val dirById = remember(directory) { directory.associateBy { it.userId } }
    val groupEvents = remember(securityEvents, group.id) {
        securityEvents.filter { it.groupId == group.id || it.groupId == "conv_${group.id}" }.take(8)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (canManage) "Group Settings" else "Group Info") },
        text = {
            Column(
                modifier = Modifier
                    .height(480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AvatarImageOrInitials(name = name.ifBlank { group.name }, avatarBase64 = avatarBase64, size = 56.dp)
                    if (canManage) {
                        OutlinedButton(
                            onClick = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("group_change_image_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Change Group Image", maxLines = 1)
                        }
                    } else {
                        Text(
                            text = "Group ID: ${group.id}",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGrey
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { if (canManage) name = it },
                    readOnly = !canManage,
                    label = { Text("Group Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_settings_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (canManage) description = it },
                    readOnly = !canManage,
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Group ID: ${group.id} • ${group.department} • Created: ${formatTimestampShort(group.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmGrey
                )

                ContentProtectionPolicyBanner(compact = true)

                HorizontalDivider(color = SoftBeigeBorder)
                Text("Who Can Share Messages and Information?", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SharingPermission.entries.forEach { option ->
                        Surface(
                            onClick = { if (canManage) sharingPermission = option },
                            color = if (sharingPermission == option) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (sharingPermission == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("group_sharing_${option.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = sharingPermission == option,
                                    onClick = if (canManage) ({ sharingPermission = option }) else null,
                                    enabled = canManage
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(option.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    if (option.restrictionBanner.isNotBlank()) {
                                        Text(option.restrictionBanner, style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                    } else {
                                        Text("Every group member can post messages.", style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow Media & File Attachments", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = allowAttachments,
                        onCheckedChange = { if (canManage) allowAttachments = it },
                        enabled = canManage
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow Question Paper Distribution", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = allowDocumentSharing,
                        onCheckedChange = { if (canManage) allowDocumentSharing = it },
                        enabled = canManage
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Restrict Document Forwarding", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = restrictForwarding,
                        onCheckedChange = { if (canManage) restrictForwarding = it },
                        enabled = canManage
                    )
                }

                HorizontalDivider(color = SoftBeigeBorder)
                if (canManage) {
                    Text(
                        "Members (${memberUids.size}) • Group Admins (${additionalAdminUids.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    directory.forEach { entry ->
                        val isMember = entry.userId in memberUids
                        val isPrimaryGroupOwner = entry.userId == group.ownerUid
                        val isCoAdmin = entry.userId in additionalAdminUids
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (!isPrimaryGroupOwner) {
                                    Checkbox(
                                        checked = isMember,
                                        onCheckedChange = { checked ->
                                            memberUids = if (checked) memberUids + entry.userId else memberUids - entry.userId
                                            if (!checked) additionalAdminUids = additionalAdminUids - entry.userId
                                        }
                                    )
                                }
                                Column {
                                    Text(entry.displayName, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = buildString {
                                            append(entry.parsedRole.label)
                                            if (isPrimaryGroupOwner) append(" • Group Owner")
                                            else if (isCoAdmin) append(" • Group Admin")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isPrimaryGroupOwner || isCoAdmin) ChampagneGoldDeep else WarmGrey
                                    )
                                }
                            }
                            if (isMember && !isPrimaryGroupOwner) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(
                                        onClick = {
                                            additionalAdminUids = if (isCoAdmin) {
                                                additionalAdminUids - entry.userId
                                            } else {
                                                additionalAdminUids + entry.userId
                                            }
                                        },
                                        modifier = Modifier.testTag("toggle_group_admin_${entry.userId}")
                                    ) {
                                        Text(
                                            if (isCoAdmin) "Remove Admin" else "Make Admin",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    if (entry.userId != currentUser.userId) {
                                        TextButton(onClick = {
                                            memberUids = memberUids - entry.userId
                                            additionalAdminUids = additionalAdminUids - entry.userId
                                            onBlockMember(entry.userId, entry.displayName)
                                        }) {
                                            Text("Block", style = MaterialTheme.typography.labelSmall, color = MutedRed)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onInviteContacts()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(top = 4.dp)
                    ) {
                        Text("Invite Contact by Phone")
                    }

                    memberUids.filter { it !in dirById }.forEach { orphanUid ->
                        Text("• Member $orphanUid", style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                    }

                    HorizontalDivider(color = SoftBeigeBorder)
                    Text("Group Activity (${groupEvents.size})", style = MaterialTheme.typography.titleSmall)
                    if (groupEvents.isEmpty()) {
                        Text(
                            text = "No restricted security events recorded for this group.",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGrey
                        )
                    } else {
                        groupEvents.forEach { ev ->
                            Text(
                                text = "${ev.studentName}: ${ev.attemptedAction} (${ev.result})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedRed
                            )
                        }
                    }

                    if (isGroupOwner) {
                        HorizontalDivider(color = SoftBeigeBorder)
                        Text("Owner Controls", style = MaterialTheme.typography.titleSmall, color = MutedRed)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    archived = !archived
                                    onArchiveGroup(archived)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("group_archive_button")
                            ) {
                                Text(if (archived) "Restore" else "Archive", maxLines = 1)
                            }
                            Button(
                                onClick = { confirmDelete = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MutedRed, contentColor = WarmWhiteCard),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("group_delete_button")
                            ) {
                                Text("Delete Group", maxLines = 1)
                            }
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("private_member_directory_notice")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Private Group Member Directory",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Total members: ${memberUids.size} • Your role: Member",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChampagneGoldDeep
                            )
                            Text(
                                text = "For privacy, the full member list, phone numbers, and contact details are visible only to authorized group administrators.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarmGrey
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (canManage) {
                Button(
                    onClick = {
                        if (onSaveV2 != null) {
                            onSaveV2(
                                name,
                                description,
                                memberUids.toList(),
                                additionalAdminUids.toList(),
                                sharingPermission,
                                allowAttachments,
                                allowDocumentSharing,
                                restrictForwarding,
                                avatarBase64,
                                archived
                            )
                        } else {
                            onSave(
                                name,
                                description,
                                memberUids.toList(),
                                additionalAdminUids.toList(),
                                sharingPermission != SharingPermission.ALL_MEMBERS,
                                allowAttachments,
                                allowDocumentSharing,
                                restrictForwarding
                            )
                        }
                    },
                    enabled = name.trim().length >= 2,
                    modifier = Modifier.testTag("save_group_settings_button")
                ) { Text("Save Settings") }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isGroupOwner && currentUser.userId in group.memberUids) {
                    TextButton(onClick = {
                        onDismiss()
                        onLeaveGroup()
                    }) {
                        Text("Leave Group", color = MutedRed)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete '${group.name}'?") },
            text = { Text("This permanently deletes the group and its conversation for all members. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDeleteGroup()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MutedRed, contentColor = WarmWhiteCard),
                    modifier = Modifier.testTag("confirm_delete_group_button")
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupsScreen(
    currentUser: UserAccount,
    groupsState: UiState<List<CampusGroup>>,
    directoryState: UiState<List<DirectoryEntry>>,
    securityEvents: List<SecurityEvent> = emptyList(),
    onCreateGroup: (
        name: String,
        description: String,
        category: GroupCategory,
        department: String,
        memberUids: List<String>,
        restrictedOnly: Boolean,
        adminOnlyMessaging: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onCreateGroupV2: ((
        name: String,
        description: String,
        category: GroupCategory,
        department: String,
        memberUids: List<String>,
        initialAdminUids: List<String>,
        restrictedOnly: Boolean,
        sharingPermission: SharingPermission,
        avatarBase64: String,
        onDone: () -> Unit
    ) -> Unit)? = null,
    onUpdateGroupSettings: (
        group: CampusGroup,
        name: String,
        description: String,
        memberUids: List<String>,
        additionalAdminUids: List<String>,
        adminOnlyMessaging: Boolean,
        allowAttachments: Boolean,
        allowDocumentSharing: Boolean,
        restrictForwarding: Boolean,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onUpdateGroupSettingsV2: ((
        group: CampusGroup,
        name: String,
        description: String,
        memberUids: List<String>,
        additionalAdminUids: List<String>,
        sharingPermission: SharingPermission,
        allowAttachments: Boolean,
        allowDocumentSharing: Boolean,
        restrictForwarding: Boolean,
        avatarBase64: String,
        archived: Boolean,
        onDone: () -> Unit
    ) -> Unit)? = null,
    onArchiveGroup: (CampusGroup, Boolean) -> Unit = { _, _ -> },
    onDeleteGroup: (CampusGroup) -> Unit = {},
    onBlockGroupMember: (group: CampusGroup, memberUid: String, memberName: String) -> Unit = { _, _, _ -> },
    onLeaveGroup: (group: CampusGroup) -> Unit = {},
    onInviteContacts: () -> Unit = {},
    onOpenGroupChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var settingsGroup by remember { mutableStateOf<CampusGroup?>(null) }
    val allGroups = (groupsState as? UiState.Success)?.data ?: emptyList()
    val visibleGroups = remember(allGroups, showArchived) {
        allGroups.filter { it.archived == showArchived }
    }
    val archivedCount = remember(allGroups) { allGroups.count { it.archived } }
    val directory = (directoryState as? UiState.Success)?.data ?: emptyList()
    val canCreateGroup = currentUser.parsedRole == UserRole.FACULTY || currentUser.parsedRole == UserRole.SUPER_ADMIN

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Visible My Groups header with prominent Create Group button & Active/Archived filter
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "My Groups",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (canCreateGroup) {
                            Button(
                                onClick = { showCreateDialog = true },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("create_group_header_button")
                            ) {
                                Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Create Group", maxLines = 1)
                            }
                        }
                    }
                    if (archivedCount > 0 || showArchived) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !showArchived,
                                onClick = { showArchived = false },
                                label = { Text("Active (${allGroups.size - archivedCount})") }
                            )
                            FilterChip(
                                selected = showArchived,
                                onClick = { showArchived = true },
                                label = { Text("Archived ($archivedCount)") }
                            )
                        }
                    }
                }
            }

            when (groupsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyVaultState(icon = Icons.Default.Groups, title = "Groups Unavailable", subtitle = groupsState.message)
                }
                is UiState.Success -> {
                    if (visibleGroups.isEmpty()) {
                        EmptyVaultState(
                            icon = Icons.Default.Groups,
                            title = if (showArchived) "No Archived Groups" else "No Authorized Groups",
                            subtitle = if (showArchived) "Groups archived by their Group Owner appear here."
                            else if (canCreateGroup) "Tap Create Group to launch a secure private group with custom sharing controls."
                            else "The Owner or an Admin will add you to authorized private groups."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(visibleGroups, key = { it.id }) { group ->
                                val mode = group.effectiveSharingPermission
                                Card(
                                    onClick = { onOpenGroupChat(group.id) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                    border = BorderStroke(
                                        1.dp,
                                        if (group.restrictedOnly) MutedRed.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline
                                    ),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AvatarImageOrInitials(
                                                name = group.name,
                                                avatarBase64 = group.avatarBase64,
                                                size = 42.dp
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = group.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    if (group.archived) {
                                                        Surface(
                                                            color = MutedRedSoft,
                                                            shape = MaterialTheme.shapes.small
                                                        ) {
                                                            Text(
                                                                text = "ARCHIVED",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MutedRed,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                    if (mode != SharingPermission.ALL_MEMBERS) {
                                                        Surface(
                                                            color = SoftAmberSoft,
                                                            border = BorderStroke(1.dp, SoftAmberBorder),
                                                            shape = MaterialTheme.shapes.small
                                                        ) {
                                                            Text(
                                                                text = mode.shortLabel.uppercase(),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = SoftAmber,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                    Surface(
                                                        color = if (group.restrictedOnly) MutedRedSoft else ChampagneGoldSoft,
                                                        shape = MaterialTheme.shapes.small
                                                    ) {
                                                        Text(
                                                            text = group.parsedCategory.label.uppercase(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (group.restrictedOnly) MutedRed else ChampagneGoldDeep,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                            IconButton(
                                                onClick = { settingsGroup = group },
                                                modifier = Modifier.testTag("open_group_settings_${group.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (group.isGroupAdmin(currentUser.userId)) Icons.Default.Settings else Icons.Default.Info,
                                                    contentDescription = "Group Settings",
                                                    tint = ChampagneGoldDeep
                                                )
                                            }
                                        }
                                        if (group.description.isNotBlank()) {
                                            Text(group.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(
                                            text = "Group ID: ${group.id} • Created ${formatTimestampShort(group.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${group.department} • ${group.memberUids.size} members",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ChampagneGoldDeep
                                            )
                                            val roleText = when {
                                                group.isGroupOwner(currentUser.userId) -> "GROUP OWNER"
                                                group.isGroupAdmin(currentUser.userId) -> "GROUP ADMIN"
                                                else -> "MEMBER"
                                            }
                                            Text(
                                                text = roleText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (group.isGroupAdmin(currentUser.userId)) ChampagneGoldDeep else WarmGrey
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

        if (canCreateGroup) {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = ChampagneGoldDeep,
                contentColor = WarmWhiteCard,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("create_group_fab")
            ) {
                Icon(Icons.Default.GroupAdd, contentDescription = "Create Group")
            }
        }
    }

    settingsGroup?.let { target ->
        GroupInfoSettingsDialog(
            currentUser = currentUser,
            group = target,
            directory = directory,
            securityEvents = securityEvents,
            onDismiss = { settingsGroup = null },
            onSave = { name, desc, members, addAdmins, adminOnly, attachments, docSharing, restrictFwd ->
                onUpdateGroupSettings(
                    target, name, desc, members, addAdmins, adminOnly, attachments, docSharing, restrictFwd
                ) { settingsGroup = null }
            },
            onSaveV2 = if (onUpdateGroupSettingsV2 != null) {
                { name, desc, members, addAdmins, mode, attachments, docSharing, restrictFwd, avatarB64, archived ->
                    onUpdateGroupSettingsV2(
                        target, name, desc, members, addAdmins, mode, attachments, docSharing, restrictFwd, avatarB64, archived
                    ) { settingsGroup = null }
                }
            } else null,
            onArchiveGroup = { archived ->
                onArchiveGroup(target, archived)
                settingsGroup = null
            },
            onDeleteGroup = {
                onDeleteGroup(target)
                settingsGroup = null
            },
            onBlockMember = { uid, name -> onBlockGroupMember(target, uid, name) },
            onLeaveGroup = { onLeaveGroup(target) },
            onInviteContacts = onInviteContacts
        )
    }

    if (showCreateDialog) {
        val context = LocalContext.current
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(GroupCategory.ELITE_STUDENTS) }
        var restrictedOnly by remember { mutableStateOf(true) }
        var sharingPermission by remember { mutableStateOf(SharingPermission.OWNER_AND_ADMINS) }
        var avatarBase64 by remember { mutableStateOf("") }
        var selectedMembers by remember { mutableStateOf(setOf<String>()) }
        var initialAdminUids by remember { mutableStateOf(setOf<String>()) }
        val peers = directory.filter { it.userId != currentUser.userId }

        val createImagePicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                encodeUriToCompactBase64(context, uri)?.let { avatarBase64 = it }
            }
        }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Authorized Group") },
            text = {
                Column(
                    modifier = Modifier
                        .height(460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AvatarImageOrInitials(name = name.ifBlank { "EG" }, avatarBase64 = avatarBase64, size = 54.dp)
                        OutlinedButton(
                            onClick = {
                                createImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("create_group_image_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (avatarBase64.isBlank()) "Select Group Image" else "Change Image", maxLines = 1)
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_group_name_input")
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GroupCategory.entries.chunked(2).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowItems.forEach { cat ->
                                    FilterChip(
                                        selected = category == cat,
                                        onClick = { category = cat },
                                        label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Elite-Restricted Group", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = restrictedOnly, onCheckedChange = { restrictedOnly = it })
                    }

                    HorizontalDivider(color = SoftBeigeBorder)
                    Text("Who Can Share Messages and Information?", style = MaterialTheme.typography.labelLarge)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SharingPermission.entries.forEach { option ->
                            Surface(
                                onClick = { sharingPermission = option },
                                color = if (sharingPermission == option) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (sharingPermission == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("create_group_sharing_${option.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = sharingPermission == option,
                                        onClick = { sharingPermission = option }
                                    )
                                    Text(option.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    Text("Selected Members (${selectedMembers.size})", style = MaterialTheme.typography.labelLarge)
                    if (selectedMembers.isEmpty()) {
                        Text(
                            text = "No additional members selected yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("selected_members_container")
                        ) {
                            peers.filter { it.userId in selectedMembers }.forEach { selectedPeer ->
                                InputChip(
                                    selected = true,
                                    onClick = {
                                        selectedMembers = selectedMembers - selectedPeer.userId
                                        initialAdminUids = initialAdminUids - selectedPeer.userId
                                    },
                                    label = {
                                        Text(
                                            text = if (selectedPeer.userId in initialAdminUids) "${selectedPeer.displayName} (Admin)" else selectedPeer.displayName,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove ${selectedPeer.displayName}",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("remove_selected_member_${selectedPeer.userId}")
                                )
                            }
                        }
                    }
                    Text("Select Contacts to Add", style = MaterialTheme.typography.labelLarge)
                    peers.forEach { peer ->
                        val checked = peer.userId in selectedMembers
                        val isCoAdmin = peer.userId in initialAdminUids
                        Surface(
                            onClick = {
                                selectedMembers = if (checked) {
                                    initialAdminUids = initialAdminUids - peer.userId
                                    selectedMembers - peer.userId
                                } else selectedMembers + peer.userId
                            },
                            color = if (checked) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_group_member_row_${peer.userId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedMembers = if (it) selectedMembers + peer.userId else {
                                            initialAdminUids = initialAdminUids - peer.userId
                                            selectedMembers - peer.userId
                                        }
                                    },
                                    modifier = Modifier.testTag("create_group_member_checkbox_${peer.userId}")
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.displayName, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "${peer.parsedRole.label} • ${peer.registerNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (checked) {
                                    TextButton(
                                        onClick = {
                                            initialAdminUids = if (isCoAdmin) initialAdminUids - peer.userId else initialAdminUids + peer.userId
                                        },
                                        modifier = Modifier.testTag("create_group_admin_toggle_${peer.userId}")
                                    ) {
                                        Text(
                                            if (isCoAdmin) "Admin ✓" else "Make Admin",
                                            style = MaterialTheme.typography.labelSmall
                                        )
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
                        if (onCreateGroupV2 != null) {
                            onCreateGroupV2(
                                name,
                                desc,
                                category,
                                currentUser.department,
                                selectedMembers.toList(),
                                initialAdminUids.toList(),
                                restrictedOnly,
                                sharingPermission,
                                avatarBase64
                            ) { showCreateDialog = false }
                        } else {
                            onCreateGroup(
                                name,
                                desc,
                                category,
                                currentUser.department,
                                selectedMembers.toList(),
                                restrictedOnly,
                                sharingPermission != SharingPermission.ALL_MEMBERS
                            ) { showCreateDialog = false }
                        }
                    },
                    enabled = name.trim().length >= 2,
                    modifier = Modifier.testTag("confirm_create_group_button")
                ) { Text("Create Group") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}
