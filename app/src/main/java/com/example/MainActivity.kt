package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.PendingInviteStore
import com.example.data.model.AccountStatus
import com.example.data.model.PaperStatus
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.data.repository.ChatMediaRepository
import com.example.data.repository.ContactsInviteRepository
import com.example.data.repository.MessagingPaperRepository
import com.example.data.repository.UserAdminRepository
import com.example.data.security.E2eeCryptoManager
import com.example.data.security.InviteSecurityUtils
import com.example.ui.MainViewModel
import com.example.ui.UiState
import com.example.ui.auth.AccountStatusGateScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.OnboardingScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.RoleBadge
import com.example.ui.contacts.ContactsAndInvitesScreen
import com.example.ui.contacts.InviteAcceptAndOtpScreen
import com.example.ui.messaging.ChatThreadScreen
import com.example.ui.messaging.ChatsInboxScreen
import com.example.ui.messaging.GroupsScreen
import com.example.ui.notifications.NotificationsCenterScreen
import com.example.ui.notifications.ProfileAndSecurityScreen
import com.example.ui.papers.PaperTrackingDashboardScreen
import com.example.ui.papers.PapersVaultScreen
import com.example.ui.papers.SecureDocumentPreviewScreen
import com.example.ui.papers.StudentSecurityProfileScreen
import com.example.ui.security.AdminPortalScreen
import com.example.ui.security.FacultyInvestigationCenterScreen
import com.example.ui.security.SuperAdminControlCenterScreen
import com.example.ui.theme.ChampagneGoldBorder
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.ChampagneGoldSoft
import com.example.ui.theme.CreamBg
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.IvorySurface
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedSoft
import com.example.ui.theme.PaperGuardTheme
import com.example.ui.theme.SoftBeigeBorder
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

import kotlinx.coroutines.launch

private enum class AppTab(
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    CHATS("Chats", Icons.AutoMirrored.Filled.Chat, "nav_chats"),
    GROUPS("Groups", Icons.Default.Groups, "nav_groups"),
    CONTACTS("Contacts", Icons.Default.Contacts, "nav_contacts"),
    PAPERS("Vault", Icons.Default.Description, "nav_papers"),
    INVESTIGATE("Investigate", Icons.Default.Policy, "nav_investigate"),
    ADMIN_PORTAL("Admin", Icons.Default.AdminPanelSettings, "nav_admin_portal"),
    ADMIN("Owner", Icons.Default.AdminPanelSettings, "nav_admin"),
    ALERTS("Alerts", Icons.Default.Notifications, "nav_alerts"),
    PROFILE("Profile", Icons.Default.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    private val deepLinkTokenState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleInviteIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AppContent(
                incomingInviteToken = deepLinkTokenState.value,
                onConsumeIncomingInviteToken = { deepLinkTokenState.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleInviteIntent(intent)
    }

    private fun handleInviteIntent(intent: Intent?) {
        val uriString = intent?.dataString ?: return
        val extracted = InviteSecurityUtils.extractTokenFromUriString(uriString)
        if (!extracted.isNullOrBlank()) {
            deepLinkTokenState.value = extracted
        }
    }
}

@Composable
fun AppContent(
    incomingInviteToken: String? = null,
    onConsumeIncomingInviteToken: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val pendingInviteStore = remember(context) { PendingInviteStore(context.applicationContext) }
    val storedInviteToken by pendingInviteStore.pendingTokenFlow.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(incomingInviteToken) {
        if (!incomingInviteToken.isNullOrBlank()) {
            pendingInviteStore.savePendingToken(incomingInviteToken)
            onConsumeIncomingInviteToken()
        }
    }

    var firebaseUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            firebaseUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val activeUser = firebaseUser
    if (activeUser == null) {
        PaperGuardTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = {
                    firebaseUser = Firebase.auth.currentUser
                }
            )
        }
    } else {
        val uid = activeUser.uid
        key(uid) {
            val viewModel: MainViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = context.applicationContext
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        val cryptoManager = E2eeCryptoManager(app)
                        val userAdminRepo = UserAdminRepository(db, cryptoManager)
                        val messagingPaperRepo = MessagingPaperRepository(db, cryptoManager, userAdminRepo)
                        val contactsInviteRepo = ContactsInviteRepository(Firebase.auth, db)
                        val chatMediaRepo = ChatMediaRepository(db, cryptoManager)
                        MainViewModel(
                            currentUserId = uid,
                            userAdminRepo = userAdminRepo,
                            messagingPaperRepo = messagingPaperRepo,
                            cryptoManager = cryptoManager,
                            contactsInviteRepo = contactsInviteRepo,
                            chatMediaRepo = chatMediaRepo
                        )
                    }
                }
            )

            LaunchedEffect(storedInviteToken) {
                if (!storedInviteToken.isNullOrBlank()) {
                    viewModel.openPendingInvite(storedInviteToken)
                }
            }

            val darkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
            val currentUserState by viewModel.currentUserState.collectAsStateWithLifecycle()
            val systemSettings by viewModel.systemSettings.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
            val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

            val handleSignOut: () -> Unit = {
                signOutUser(credentialManager, scope) {
                    firebaseUser = null
                }
            }

            PaperGuardTheme(darkTheme = darkTheme) {
                when (val profileState = currentUserState) {
                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.5.dp, ChampagneGoldBorder),
                                    modifier = Modifier.size(92.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_elite_guard_logo),
                                        contentDescription = "ELITE GUARD Crown Emblem",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                }
                                CircularProgressIndicator(color = ChampagneGoldDeep)
                                Text(
                                    text = "Preparing ELITE GUARD...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, MutedRed.copy(alpha = 0.4f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        "Security Session Error",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MutedRed
                                    )
                                    Text(
                                        profileState.message,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    OutlinedButton(onClick = handleSignOut) {
                                        Text("Sign Out")
                                    }
                                }
                            }
                        }
                    }

                    is UiState.Success -> {
                        val user = profileState.data
                        if (user == null) {
                            OnboardingScreen(
                                email = activeUser.email.orEmpty(),
                                defaultName = activeUser.displayName.orEmpty(),
                                isBusy = isBusy,
                                onSubmit = { name, reg, dept, year, sec, reqRole ->
                                    viewModel.registerProfile(name, reg, dept, year, sec, reqRole)
                                },
                                onSignOut = handleSignOut
                            )
                        } else if (
                            user.parsedStatus != AccountStatus.ACTIVE ||
                            (systemSettings.emergencyLockActive && user.parsedRole != UserRole.SUPER_ADMIN)
                        ) {
                            AccountStatusGateScreen(
                                user = user,
                                isEmergencyLock = systemSettings.emergencyLockActive && user.parsedRole != UserRole.SUPER_ADMIN,
                                emergencyReason = systemSettings.emergencyLockReason,
                                onSignOut = handleSignOut
                            )
                        } else {
                            AuthenticatedVaultShell(
                                currentUser = user,
                                viewModel = viewModel,
                                darkTheme = darkTheme,
                                snackbarMessage = snackbarMessage,
                                onClearStoredInvite = {
                                    scope.launch { pendingInviteStore.clearPendingToken() }
                                },
                                onSignOut = handleSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedVaultShell(
    currentUser: UserAccount,
    viewModel: MainViewModel,
    darkTheme: Boolean,
    snackbarMessage: String?,
    onClearStoredInvite: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val activePreview by viewModel.activePreview.collectAsStateWithLifecycle()
    val selectedConversationId by viewModel.selectedConversationId.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val directoryState by viewModel.directoryState.collectAsStateWithLifecycle()
    val groupsState by viewModel.groupsState.collectAsStateWithLifecycle()
    val papersState by viewModel.papersState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val securityEventsState by viewModel.securityEventsState.collectAsStateWithLifecycle()
    val investigationsState by viewModel.investigationsState.collectAsStateWithLifecycle()
    val accessLogsState by viewModel.accessLogsState.collectAsStateWithLifecycle()
    val recipientTrackingState by viewModel.recipientTrackingState.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val departmentsState by viewModel.departmentsState.collectAsStateWithLifecycle()
    val allUsersState by viewModel.allUsersState.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val decryptedCache by viewModel.decryptedMessageCache.collectAsStateWithLifecycle()
    val systemSettings by viewModel.systemSettings.collectAsStateWithLifecycle()
    val selectedTrackingPaperId by viewModel.selectedTrackingPaperId.collectAsStateWithLifecycle()
    val selectedStudentProfileId by viewModel.selectedStudentProfileId.collectAsStateWithLifecycle()
    val latestAppRelease by viewModel.latestAppRelease.collectAsStateWithLifecycle()
    val invitationsState by viewModel.invitationsState.collectAsStateWithLifecycle()
    val invitationUsagesState by viewModel.invitationUsagesState.collectAsStateWithLifecycle()
    val membershipRequestsState by viewModel.membershipRequestsState.collectAsStateWithLifecycle()
    val phoneContacts by viewModel.phoneContacts.collectAsStateWithLifecycle()
    val contactsLoaded by viewModel.contactsLoaded.collectAsStateWithLifecycle()
    val lastCreatedInvite by viewModel.lastCreatedInvite.collectAsStateWithLifecycle()
    val pendingInviteToken by viewModel.pendingInviteToken.collectAsStateWithLifecycle()
    val pendingInvitation by viewModel.pendingInvitation.collectAsStateWithLifecycle()
    val pendingInviteError by viewModel.pendingInviteError.collectAsStateWithLifecycle()
    val otpVerificationId by viewModel.otpVerificationId.collectAsStateWithLifecycle()
    val otpStatusMessage by viewModel.otpStatusMessage.collectAsStateWithLifecycle()
    val mediaUploadProgress by viewModel.mediaUploadProgress.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        if (!snackbarMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(snackbarMessage)
            viewModel.clearSnackbar()
        }
    }

    val notifications = (notificationsState as? UiState.Success)?.data ?: emptyList()
    val unreadNotifCount = notifications.count { !it.read }
    val directory = (directoryState as? UiState.Success)?.data ?: emptyList()
    val groups = (groupsState as? UiState.Success)?.data ?: emptyList()
    val papers = (papersState as? UiState.Success)?.data ?: emptyList()
    val conversations = (conversationsState as? UiState.Success)?.data ?: emptyList()
    val accessLogs = (accessLogsState as? UiState.Success)?.data ?: emptyList()
    val recipientTrackings = (recipientTrackingState as? UiState.Success)?.data ?: emptyList()
    val securityEvents = (securityEventsState as? UiState.Success)?.data ?: emptyList()
    val devices = (devicesState as? UiState.Success)?.data ?: emptyList()
    val departments = (departmentsState as? UiState.Success)?.data ?: emptyList()
    val auditLogs = (auditLogsState as? UiState.Success)?.data ?: emptyList()
    val invitations = (invitationsState as? UiState.Success)?.data ?: emptyList()
    val invitationUsages = (invitationUsagesState as? UiState.Success)?.data ?: emptyList()
    val membershipRequests = (membershipRequestsState as? UiState.Success)?.data ?: emptyList()

    // Pending Invitation Acceptance & Phone OTP Verification Overlay
    val activeInviteToken = pendingInviteToken
    if (!activeInviteToken.isNullOrBlank()) {
        InviteAcceptAndOtpScreen(
            currentUser = currentUser,
            rawToken = activeInviteToken,
            invitation = pendingInvitation,
            lookupError = pendingInviteError,
            isLoading = isBusy,
            verificationId = otpVerificationId,
            otpStatusMessage = otpStatusMessage,
            onSendOtp = { activity, phone -> viewModel.sendPhoneOtp(activity, phone) },
            onVerifyOtpCode = { verId, code, phone -> viewModel.verifyPhoneOtpCode(verId, code, phone) },
            onAcceptInvitation = { token, verifiedPhone ->
                viewModel.redeemPendingInvitation(currentUser, token, verifiedPhone) { joinedGroupId ->
                    onClearStoredInvite()
                    viewModel.openConversation("conv_$joinedGroupId")
                }
            },
            onDismiss = {
                onClearStoredInvite()
                viewModel.openPendingInvite(null)
            }
        )
        return
    }

    // Full-screen protected document preview overlay (highest priority)
    val preview = activePreview
    if (preview != null) {
        val livePaper = papers.firstOrNull { it.id == preview.paper.id } ?: preview.paper
        val isRevokedOrExpired = currentUser.parsedRole != UserRole.FACULTY && (
            livePaper.parsedStatus != PaperStatus.ACTIVE ||
                livePaper.isCurrentlyExpired() ||
                recipientTrackings.any {
                    it.paperId == preview.paper.id && it.studentId == currentUser.userId && it.accessRevoked
                }
            )
        SecureDocumentPreviewScreen(
            previewState = preview,
            viewer = currentUser,
            emergencyLockActive = systemSettings.emergencyLockActive || isRevokedOrExpired,
            onClose = { elapsedSeconds, expiredByTimer ->
                viewModel.closeSecurePreview(currentUser, elapsedSeconds, expiredByTimer)
            },
            onPageChanged = { pageNumber, totalPages ->
                viewModel.recordPageNavigation(currentUser, pageNumber, totalPages)
            },
            onScreenshotDetected = {
                viewModel.recordScreenshotDetected(currentUser, preview.paper, preview.session.id)
            },
            onAttemptForwardFromPreview = {
                viewModel.triggerBlockedShareAttempt(
                    student = currentUser,
                    paper = preview.paper,
                    targetId = "EXTERNAL_SHARE",
                    targetName = "External Forward / Share",
                    action = "FORWARD_FROM_SECURE_VIEWER",
                    reason = "Attempted to forward or export restricted question paper during protected viewing session"
                )
            },
            onAttemptDownloadFromPreview = {
                viewModel.triggerBlockedDownloadAttempt(
                    student = currentUser,
                    paper = preview.paper,
                    action = "DOWNLOAD_FROM_SECURE_VIEWER",
                    reason = "Attempted to download, save, or print confidential question paper during protected viewing session"
                )
            }
        )
        return
    }

    // Student-Wise Security Profile Overlay
    val studentProfileId = selectedStudentProfileId
    if (studentProfileId != null) {
        StudentSecurityProfileScreen(
            studentId = studentProfileId,
            directory = directory,
            groups = groups,
            allTracking = recipientTrackings,
            accessLogs = accessLogs,
            securityEvents = securityEvents,
            onBack = { viewModel.openStudentSecurityProfile(null) },
            onOpenPaperTracking = { paperId ->
                viewModel.openStudentSecurityProfile(null)
                viewModel.openPaperTracking(paperId)
            }
        )
        return
    }

    // Individual PDF Recipient Tracking Dashboard Overlay
    val trackingPaperId = selectedTrackingPaperId
    if (trackingPaperId != null) {
        val trackedPaper = papers.firstOrNull { it.id == trackingPaperId }
        if (trackedPaper != null) {
            PaperTrackingDashboardScreen(
                currentUser = currentUser,
                paper = trackedPaper,
                allTracking = recipientTrackings,
                accessLogs = accessLogs,
                securityEvents = securityEvents,
                isBusy = isBusy,
                onBack = { viewModel.openPaperTracking(null) },
                onOpenStudentProfile = { studId -> viewModel.openStudentSecurityProfile(studId) },
                onRevokeRecipientAccess = { tracking -> viewModel.revokeRecipientAccess(currentUser, tracking) }
            )
            return
        }
    }

    // Active E2EE chat thread overlay
    val convId = selectedConversationId
    if (convId != null) {
        val activeConv = conversations.firstOrNull { it.id == convId }
        if (activeConv != null) {
            val activeGroup = activeConv.groupId?.let { gId -> groups.firstOrNull { it.id == gId } }
            ChatThreadScreen(
                currentUser = currentUser,
                conversation = activeConv,
                messagesState = activeMessagesState,
                decryptedCache = decryptedCache,
                directory = directory,
                availablePapers = papers,
                group = activeGroup,
                securityEvents = securityEvents,
                onBack = {
                    viewModel.setTypingStatus(activeConv, false)
                    viewModel.openConversation(null)
                },
                onDecryptBatch = { msgs -> viewModel.decryptMessagesIfNeeded(msgs, directory) },
                onSendMessage = { text, type, replyTo ->
                    viewModel.sendChatMessage(activeConv, currentUser, text, directory, type, replyTo)
                },
                onEditMessage = { msg, newText ->
                    viewModel.editChatMessage(activeConv, currentUser, msg, newText, directory)
                },
                onMarkMessagesRead = { msgs ->
                    viewModel.markMessagesRead(activeConv.id, msgs)
                },
                onTypingChanged = { typing ->
                    viewModel.setTypingStatus(activeConv, typing)
                },
                onToggleReaction = { msg, emoji -> viewModel.toggleReaction(activeConv.id, msg, emoji) },
                onDeleteMessage = { msgId -> viewModel.deleteMessage(activeConv.id, msgId) },
                onUpdateGroupSettings = { grp, name, desc, members, addAdmins, adminOnly, attachments, docSharing, restrictFwd, onDone ->
                    viewModel.updateGroupSettings(
                        actor = currentUser,
                        group = grp,
                        name = name,
                        description = desc,
                        memberUids = members,
                        additionalAdminUids = addAdmins,
                        adminOnlyMessaging = adminOnly,
                        allowAttachments = attachments,
                        allowDocumentSharing = docSharing,
                        restrictForwarding = restrictFwd,
                        onUpdated = onDone
                    )
                },
                onUpdateGroupSettingsV2 = { grp, name, desc, members, addAdmins, mode, attachments, docSharing, restrictFwd, avatarB64, archived, onDone ->
                    viewModel.updateGroupSettings(
                        actor = currentUser,
                        group = grp,
                        name = name,
                        description = desc,
                        memberUids = members,
                        additionalAdminUids = addAdmins,
                        adminOnlyMessaging = mode != com.example.data.model.SharingPermission.ALL_MEMBERS,
                        allowAttachments = attachments,
                        allowDocumentSharing = docSharing,
                        restrictForwarding = restrictFwd,
                        sharingPermission = mode,
                        avatarBase64 = avatarB64,
                        archived = archived,
                        onUpdated = onDone
                    )
                },
                onArchiveGroup = { grp, archived ->
                    viewModel.archiveGroup(currentUser, grp, archived)
                },
                onDeleteGroup = { grp ->
                    viewModel.deleteGroup(currentUser, grp) {
                        viewModel.openConversation(null)
                    }
                },
                onToggleBlockUser = { targetUid ->
                    viewModel.toggleBlockUser(currentUser, targetUid)
                },
                onAttemptRestrictedPaperShare = { paper ->
                    val targetName = activeConv.title.ifBlank { "Conversation" }
                    viewModel.triggerBlockedShareAttempt(
                        student = currentUser,
                        paper = paper,
                        targetId = activeConv.id,
                        targetName = targetName,
                        action = "ATTEMPTED_SHARE_IN_CHAT",
                        reason = "Student attempted to attach or forward restricted question paper inside chat conversation"
                    )
                },
                mediaUploadProgress = mediaUploadProgress,
                onUploadAttachmentUri = { uri, allowDownload, replyTo ->
                    viewModel.uploadChatAttachment(
                        context = context,
                        conversation = activeConv,
                        sender = currentUser,
                        uri = uri,
                        directory = directory,
                        allowDownload = allowDownload,
                        replyTo = replyTo
                    )
                },
                onUploadVoiceNote = { file, durationMs, allowDownload, replyTo, onDone ->
                    viewModel.uploadVoiceNote(
                        conversation = activeConv,
                        sender = currentUser,
                        audioFile = file,
                        durationMs = durationMs,
                        directory = directory,
                        allowDownload = allowDownload,
                        replyTo = replyTo,
                        onComplete = onDone
                    )
                },
                onFetchMediaFileForPreview = { msg ->
                    viewModel.fetchMediaFileForPreview(context, activeConv.id, msg, currentUser)
                },
                onFetchMediaBytesForDownload = { msg ->
                    viewModel.fetchMediaBytesForDownload(activeConv.id, msg, currentUser)
                },
                onToggleMediaAllowDownload = { msg, allow ->
                    viewModel.toggleMediaAllowDownload(activeConv.id, msg, currentUser, allow)
                },
                onDeleteSharedMedia = { msg ->
                    viewModel.deleteSharedMediaMessage(activeConv.id, msg, currentUser)
                },
                onFetchMediaAudit = { mediaId ->
                    viewModel.fetchMediaAudit(activeConv.id, mediaId)
                },
                onShowMessage = { text -> viewModel.showMessage(text) }
            )
            return
        }
    }

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.CHATS) }
    var investigateInitialTab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = selectedTab != AppTab.CHATS) {
        selectedTab = AppTab.CHATS
    }

    val isPrimaryOwner = currentUser.isPrimaryOwnerAccount
    LaunchedEffect(currentUser.userId, currentUser.email, currentUser.role) {
        if (com.example.data.model.OwnerConfig.isPrimaryOwnerEmail(currentUser.email) &&
            currentUser.parsedRole != UserRole.SUPER_ADMIN
        ) {
            viewModel.ensurePrimaryOwnerAccess()
        }
    }
    val compactTabs = remember(currentUser.parsedRole, isPrimaryOwner) {
        when {
            isPrimaryOwner -> listOf(AppTab.CHATS, AppTab.GROUPS, AppTab.CONTACTS, AppTab.PAPERS, AppTab.ADMIN)
            currentUser.parsedRole == UserRole.FACULTY -> listOf(AppTab.CHATS, AppTab.GROUPS, AppTab.CONTACTS, AppTab.ADMIN_PORTAL, AppTab.PAPERS)
            else -> listOf(AppTab.CHATS, AppTab.GROUPS, AppTab.CONTACTS, AppTab.PAPERS, AppTab.ALERTS)
        }
    }

    val railTabs = remember(currentUser.parsedRole, isPrimaryOwner) {
        when {
            isPrimaryOwner -> listOf(AppTab.CHATS, AppTab.GROUPS, AppTab.CONTACTS, AppTab.PAPERS, AppTab.INVESTIGATE, AppTab.ADMIN, AppTab.ALERTS, AppTab.PROFILE)
            currentUser.parsedRole == UserRole.FACULTY -> listOf(AppTab.CHATS, AppTab.GROUPS, AppTab.CONTACTS, AppTab.ADMIN_PORTAL, AppTab.PAPERS, AppTab.INVESTIGATE, AppTab.ALERTS, AppTab.PROFILE)
            else -> listOf(AppTab.CHATS, AppTab.GROUPS, AppTab.CONTACTS, AppTab.PAPERS, AppTab.ALERTS, AppTab.PROFILE)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.statusBars,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, ChampagneGoldBorder),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_elite_guard_logo),
                                    contentDescription = "ELITE GUARD logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                )
                            }
                            Column {
                                Text(
                                    text = "ELITE GUARD",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    RoleBadge(currentUser.parsedRole)
                                    if (systemSettings.emergencyLockActive) {
                                        Surface(
                                            color = MutedRedSoft,
                                            border = BorderStroke(1.dp, MutedRed.copy(alpha = 0.4f)),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.Lock,
                                                    contentDescription = "Emergency Lock Active",
                                                    tint = MutedRed,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    "LOCKED",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MutedRed
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { selectedTab = AppTab.ALERTS },
                            modifier = Modifier.testTag("topbar_alerts_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotifCount > 0) {
                                        Badge(containerColor = MutedRed) {
                                            Text(unreadNotifCount.coerceAtMost(99).toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Default.Notifications,
                                    contentDescription = "Security Alerts",
                                    tint = if (selectedTab == AppTab.ALERTS) ChampagneGoldDeep else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        IconButton(
                            onClick = { selectedTab = AppTab.PROFILE },
                            modifier = Modifier.testTag("topbar_profile_button")
                        ) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = "Profile and Device Security",
                                tint = if (selectedTab == AppTab.PROFILE) ChampagneGoldDeep else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            compactTabs.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (tab == AppTab.INVESTIGATE) investigateInitialTab = 0
                                        selectedTab = tab
                                    },
                                    modifier = Modifier.testTag(tab.testTag),
                                    icon = {
                                        if (tab == AppTab.ALERTS && unreadNotifCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = MutedRed) {
                                                        Text(unreadNotifCount.coerceAtMost(99).toString())
                                                    }
                                                }
                                            ) {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        railTabs.forEach { tab ->
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = {
                                    if (tab == AppTab.INVESTIGATE) investigateInitialTab = 0
                                    selectedTab = tab
                                },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    if (tab == AppTab.ALERTS && unreadNotifCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = MutedRed) {
                                                    Text(unreadNotifCount.coerceAtMost(99).toString())
                                                }
                                            }
                                        ) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label, maxLines = 1) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        AppTab.CHATS -> ChatsInboxScreen(
                            currentUser = currentUser,
                            conversationsState = conversationsState,
                            directoryState = directoryState,
                            groups = groups,
                            papers = papers,
                            unreadNotificationsCount = unreadNotifCount,
                            recentNotifications = notifications.take(2),
                            onOpenGroups = { selectedTab = AppTab.GROUPS },
                            onOpenVault = { selectedTab = AppTab.PAPERS },
                            onOpenAlerts = { selectedTab = AppTab.ALERTS },
                            onOpenConversation = { viewModel.openConversation(it) },
                            onStartDirectChat = { peer -> viewModel.startDirectChat(currentUser, peer) },
                            onAddContactToGroup = { peer, grp ->
                                viewModel.addDirectoryMemberToGroup(currentUser, grp, peer) { convId ->
                                    viewModel.openConversation(convId)
                                }
                            },
                            onTogglePin = { viewModel.toggleConversationPin(it) },
                            onToggleMute = { viewModel.toggleConversationMute(it) },
                            onToggleArchive = { viewModel.toggleConversationArchive(it) }
                        )

                        AppTab.GROUPS -> GroupsScreen(
                            currentUser = currentUser,
                            groupsState = groupsState,
                            directoryState = directoryState,
                            securityEvents = securityEvents,
                            onCreateGroup = { name, desc, cat, dept, members, restricted, adminOnly, onDone ->
                                viewModel.createGroup(currentUser, name, desc, cat, dept, members, restricted, adminOnly, onCreated = onDone)
                            },
                            onCreateGroupV2 = { name, desc, cat, dept, members, initAdmins, restricted, mode, avatarB64, onDone ->
                                viewModel.createGroup(
                                    creator = currentUser,
                                    name = name,
                                    description = desc,
                                    category = cat,
                                    department = dept,
                                    memberUids = members,
                                    restrictedOnly = restricted,
                                    adminOnlyMessaging = mode != com.example.data.model.SharingPermission.ALL_MEMBERS,
                                    sharingPermission = mode,
                                    initialAdminUids = initAdmins,
                                    avatarBase64 = avatarB64,
                                    onCreated = onDone
                                )
                            },
                            onUpdateGroupSettings = { grp, name, desc, members, addAdmins, adminOnly, attachments, docSharing, restrictFwd, onDone ->
                                viewModel.updateGroupSettings(
                                    actor = currentUser,
                                    group = grp,
                                    name = name,
                                    description = desc,
                                    memberUids = members,
                                    additionalAdminUids = addAdmins,
                                    adminOnlyMessaging = adminOnly,
                                    allowAttachments = attachments,
                                    allowDocumentSharing = docSharing,
                                    restrictForwarding = restrictFwd,
                                    onUpdated = onDone
                                )
                            },
                            onUpdateGroupSettingsV2 = { grp, name, desc, members, addAdmins, mode, attachments, docSharing, restrictFwd, avatarB64, archived, onDone ->
                                viewModel.updateGroupSettings(
                                    actor = currentUser,
                                    group = grp,
                                    name = name,
                                    description = desc,
                                    memberUids = members,
                                    additionalAdminUids = addAdmins,
                                    adminOnlyMessaging = mode != com.example.data.model.SharingPermission.ALL_MEMBERS,
                                    allowAttachments = attachments,
                                    allowDocumentSharing = docSharing,
                                    restrictForwarding = restrictFwd,
                                    sharingPermission = mode,
                                    avatarBase64 = avatarB64,
                                    archived = archived,
                                    onUpdated = onDone
                                )
                            },
                            onArchiveGroup = { grp, archived ->
                                viewModel.archiveGroup(currentUser, grp, archived)
                            },
                            onDeleteGroup = { grp ->
                                viewModel.deleteGroup(currentUser, grp)
                            },
                            onBlockGroupMember = { grp, memberUid, memberName ->
                                viewModel.removeOrBlockGroupMember(currentUser, grp, memberUid, memberName, block = true)
                            },
                            onLeaveGroup = { grp ->
                                viewModel.leaveGroup(currentUser, grp) {}
                            },
                            onInviteContacts = { selectedTab = AppTab.CONTACTS },
                            onOpenGroupChat = { groupId -> viewModel.openConversation("conv_$groupId") }
                        )

                        AppTab.CONTACTS -> ContactsAndInvitesScreen(
                            currentUser = currentUser,
                            groups = groups,
                            directory = directory,
                            invitationsState = invitationsState,
                            membershipRequestsState = membershipRequestsState,
                            phoneContacts = phoneContacts,
                            contactsLoaded = contactsLoaded,
                            dashboardStats = viewModel.computeMemberDashboardStats(
                                groups = groups,
                                directory = directory,
                                invitations = invitations,
                                requests = membershipRequests
                            ),
                            lastCreatedInvite = lastCreatedInvite,
                            isBusy = isBusy,
                            latestAppRelease = latestAppRelease,
                            onImportContacts = { ctx -> viewModel.importPhoneContacts(ctx) },
                            onCreateInvitation = { grp, name, phone, expHrs ->
                                viewModel.createInvitation(currentUser, grp, name, phone, expHrs)
                            },
                            onGenerateInvitation = { grp, name, phone, expHrs, maxUses, phoneRestricted ->
                                viewModel.createInvitation(currentUser, grp, name, phone, expHrs, maxUses, phoneRestricted)
                            },
                            onCreateBatchInvitations = { grp, contacts, expHrs ->
                                viewModel.createBatchInvitations(currentUser, grp, contacts, expHrs)
                            },
                            onRevokeInvitation = { inv -> viewModel.revokeInvitation(currentUser, inv) },
                            onReviewMembershipRequest = { req, approve ->
                                viewModel.reviewMembershipRequest(currentUser, req, approve)
                            },
                            onDismissLastCreatedInvite = { viewModel.dismissLastCreatedInvite() },
                            onShowMessage = { msg -> viewModel.showMessage(msg) },
                            onOpenManualInviteAccept = { token -> viewModel.openPendingInvite(token) },
                            onStartDirectChat = { peer -> viewModel.startDirectChat(currentUser, peer) },
                            onAddContactToGroup = { peer, grp ->
                                viewModel.addDirectoryMemberToGroup(currentUser, grp, peer) { convId ->
                                    viewModel.openConversation(convId)
                                }
                            }
                        )

                        AppTab.PAPERS -> PapersVaultScreen(
                            currentUser = currentUser,
                            papersState = papersState,
                            groups = groups,
                            directory = directory,
                            accessLogs = accessLogs,
                            isBusy = isBusy,
                            onOpenPreview = { paper -> viewModel.openSecurePreview(paper, currentUser) },
                            onOpenPaperTracking = { paper -> viewModel.openPaperTracking(paper.id) },
                            onRevokePaper = { paper -> viewModel.revokePaper(currentUser, paper) },
                            onAttemptForwardPaper = { paper, targetId, targetName, action ->
                                viewModel.triggerBlockedShareAttempt(
                                    student = currentUser,
                                    paper = paper,
                                    targetId = targetId,
                                    targetName = targetName,
                                    action = action,
                                    reason = "Attempted to forward or share confidential question paper ($targetName)"
                                )
                            },
                            onAttemptDownloadPaper = { paper, action, reason ->
                                viewModel.triggerBlockedDownloadAttempt(
                                    student = currentUser,
                                    paper = paper,
                                    action = action,
                                    reason = reason
                                )
                            },
                            onUploadPaper = { title, sub, code, dept, year, sem, exam, conf, selGroups, directUids, expHrs, text, pdfB64, fName, fSize, onDone ->
                                viewModel.uploadPaper(
                                    faculty = currentUser,
                                    title = title,
                                    subjectName = sub,
                                    subjectCode = code,
                                    department = dept,
                                    academicYear = year,
                                    semester = sem,
                                    examType = exam,
                                    confidentialityLevel = conf,
                                    selectedGroups = selGroups,
                                    directStudentUids = directUids,
                                    expiryHours = expHrs,
                                    structuredText = text,
                                    pdfBase64 = pdfB64,
                                    fileName = fName,
                                    fileSizeBytes = fSize,
                                    onUploaded = onDone
                                )
                            }
                        )

                        AppTab.INVESTIGATE -> FacultyInvestigationCenterScreen(
                            currentUser = currentUser,
                            securityEventsState = securityEventsState,
                            investigationsState = investigationsState,
                            papers = papers,
                            recipientTrackings = recipientTrackings,
                            accessLogs = accessLogs,
                            directory = directory,
                            initialTab = investigateInitialTab,
                            onOpenPaperTracking = { paperId -> viewModel.openPaperTracking(paperId) },
                            onOpenStudentProfile = { studId -> viewModel.openStudentSecurityProfile(studId) },
                            onUpdateInvestigation = { inv, st, note ->
                                viewModel.updateInvestigation(currentUser, inv, st, note)
                            }
                        )

                        AppTab.ADMIN_PORTAL -> AdminPortalScreen(
                            currentUser = currentUser,
                            groups = groups,
                            invitations = invitations,
                            onOpenGroupsTab = { selectedTab = AppTab.GROUPS },
                            onOpenContactsTab = { selectedTab = AppTab.CONTACTS },
                            onOpenGroupChat = { groupId -> viewModel.openConversation("conv_$groupId") },
                            onSendAnnouncement = { grp, text, onDone ->
                                val conv = conversations.firstOrNull { it.id == "conv_${grp.id}" }
                                if (conv != null) {
                                    viewModel.sendChatMessage(
                                        conversation = conv,
                                        sender = currentUser,
                                        text = "[ANNOUNCEMENT] $text",
                                        directory = directory
                                    )
                                    viewModel.showMessage("Announcement sent to ${grp.name}.")
                                    onDone()
                                } else {
                                    viewModel.showMessage("Open '${grp.name}' once to initialize its group chat.")
                                    onDone()
                                }
                            }
                        )

                        AppTab.ADMIN -> SuperAdminControlCenterScreen(
                            currentUser = currentUser,
                            systemSettings = systemSettings,
                            allUsersState = allUsersState,
                            groups = groups,
                            papers = papers,
                            securityEvents = securityEvents,
                            accessLogs = accessLogs,
                            devices = devices,
                            departments = departments,
                            auditLogs = auditLogs,
                            latestAppRelease = latestAppRelease,
                            invitations = invitations,
                            invitationUsages = invitationUsages,
                            onUpdateUserGovernance = { target, role, status ->
                                viewModel.updateUserGovernance(currentUser, target, role, status)
                            },
                            onToggleEmergencyLock = { activate, reason ->
                                viewModel.toggleEmergencyLock(currentUser, activate, reason)
                            },
                            onCreateDepartment = { name, code ->
                                viewModel.createDepartment(currentUser, name, code)
                            },
                            onSyncStandardDepartments = {
                                viewModel.syncStandardDepartments(currentUser)
                            },
                            onDeleteDepartment = { dept ->
                                viewModel.deleteDepartment(currentUser, dept)
                            },
                            onPublishAppRelease = { verName, verCode, apkUrl, sizeLabel, notes, sha, iosUrl, iosVer ->
                                viewModel.publishAppRelease(
                                    owner = currentUser,
                                    versionName = verName,
                                    versionCode = verCode,
                                    apkDownloadUrl = apkUrl,
                                    fileSizeLabel = sizeLabel,
                                    releaseNotes = notes,
                                    sha256Checksum = sha,
                                    iosDistributionUrl = iosUrl,
                                    iosVersionName = iosVer
                                )
                            },
                            onRevokeInvitation = { inv -> viewModel.revokeInvitation(currentUser, inv) },
                            onShowMessage = { msg -> viewModel.showMessage(msg) }
                        )

                        AppTab.ALERTS -> NotificationsCenterScreen(
                            currentUser = currentUser,
                            notificationsState = notificationsState,
                            onMarkRead = { viewModel.markNotificationRead(it) },
                            onOpenInvestigations = {
                                if (currentUser.parsedRole == UserRole.FACULTY || currentUser.parsedRole == UserRole.SUPER_ADMIN) {
                                    investigateInitialTab = 1
                                    selectedTab = AppTab.INVESTIGATE
                                }
                            },
                            onViewStudent = { studentId ->
                                viewModel.openStudentSecurityProfile(studentId)
                            },
                            onViewPdfActivity = { paperId ->
                                viewModel.openPaperTracking(paperId)
                            },
                            onViewSecurityHistory = { eventId ->
                                viewModel.focusSecurityEvent(eventId)
                                if (currentUser.parsedRole == UserRole.FACULTY || currentUser.parsedRole == UserRole.SUPER_ADMIN) {
                                    investigateInitialTab = 2
                                    selectedTab = AppTab.INVESTIGATE
                                }
                            }
                        )

                        AppTab.PROFILE -> ProfileAndSecurityScreen(
                            currentUser = currentUser,
                            devicesState = devicesState,
                            auditLogsState = auditLogsState,
                            darkTheme = darkTheme,
                            directory = directory,
                            onUpdateProfile = { targetUser, displayName, designation, department, year, sec, avatarB64, authEditors, onDone ->
                                viewModel.updateUserProfile(
                                    actor = currentUser,
                                    targetUser = targetUser,
                                    displayName = displayName,
                                    designation = designation,
                                    department = department,
                                    academicYear = year,
                                    section = sec,
                                    avatarBase64 = avatarB64,
                                    authorizedEditorUids = authEditors,
                                    onDone = onDone
                                )
                            },
                            onToggleTheme = { viewModel.toggleTheme() },
                            onRotateKeys = { viewModel.rotateKeys(currentUser) },
                            onRevokeDevice = { dev -> viewModel.revokeDevice(currentUser, dev) },
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}
