package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountStatus
import com.example.data.model.AuditLog
import com.example.data.model.CampusGroup
import com.example.data.model.ChatMessage
import com.example.data.model.ConfidentialityLevel
import com.example.data.model.Conversation
import com.example.data.model.Department
import com.example.data.model.DirectoryEntry
import com.example.data.model.GroupCategory
import com.example.data.model.Investigation
import com.example.data.model.InvestigationStatus
import com.example.data.model.MessageType
import com.example.data.model.NotificationItem
import com.example.data.model.PaperAccessLog
import com.example.data.model.PaperContent
import com.example.data.model.QuestionPaper
import com.example.data.model.RecipientTracking
import com.example.data.model.SecurityEvent
import com.example.data.model.SystemSettings
import com.example.data.model.UserAccount
import com.example.data.model.UserDevice
import com.example.data.model.UserRole
import com.example.data.model.ViewingSession
import android.app.Activity
import android.content.Context
import android.net.Uri
import com.example.data.model.AppRelease
import com.example.data.model.GroupInvitation
import com.example.data.model.InvitationStatus
import com.example.data.model.InvitationUsage
import com.example.data.model.MediaAuditEntry
import com.example.data.model.MediaSecurityPolicy
import com.example.data.model.MediaUploadProgress
import com.example.data.model.MemberDashboardStats
import com.example.data.model.MembershipRequest
import com.example.data.model.MembershipRequestStatus
import com.example.data.model.PhoneContactEntry
import com.example.data.repository.ChatMediaRepository
import com.example.data.repository.ContactsInviteRepository
import com.example.data.repository.CreatedInvitationResult
import com.example.data.repository.MessagingPaperRepository
import com.example.data.repository.PhoneOtpCallback
import com.example.data.repository.UserAdminRepository
import com.example.data.security.E2eeCryptoManager
import java.io.File
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ActivePreviewState(
    val paper: QuestionPaper,
    val session: ViewingSession,
    val content: PaperContent
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val currentUserId: String,
    private val userAdminRepo: UserAdminRepository,
    private val messagingPaperRepo: MessagingPaperRepository,
    private val cryptoManager: E2eeCryptoManager,
    private val contactsInviteRepo: ContactsInviteRepository? = null,
    private val chatMediaRepo: ChatMediaRepository? = null
) : ViewModel() {

    private fun <T> Flow<T>.toSafeUiState(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Stream error in $tag", root)
                emit(UiState.Error(root.message ?: "Unable to sync $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val currentUserState: StateFlow<UiState<UserAccount?>> =
        userAdminRepo.observeCurrentUser(currentUserId)
            .toSafeUiState("user_profile")

    val systemSettings: StateFlow<SystemSettings> =
        userAdminRepo.observeSystemSettings()
            .catch { error ->
                if (error is CancellationException) throw error
                emit(SystemSettings(id = "global"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = SystemSettings(id = "global")
            )

    private val activeProfileFlow: Flow<UserAccount?> = currentUserState.map {
        (it as? UiState.Success)?.data?.takeIf { u -> u.parsedStatus == AccountStatus.ACTIVE }
    }

    val directoryState: StateFlow<UiState<List<DirectoryEntry>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else userAdminRepo.observeActiveDirectory()
        }.toSafeUiState("directory")

    val allUsersState: StateFlow<UiState<List<UserAccount>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile?.isPrimaryOwnerAccount == true) userAdminRepo.observeAllUsersForAdmin()
            else flowOf(emptyList())
        }.toSafeUiState("all_users")

    val departmentsState: StateFlow<UiState<List<Department>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else userAdminRepo.observeDepartments()
        }.toSafeUiState("departments")

    val groupsState: StateFlow<UiState<List<CampusGroup>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else userAdminRepo.observeGroups(currentUserId, isAdmin = false)
        }.toSafeUiState("groups")

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else messagingPaperRepo.observeConversations(currentUserId)
        }.toSafeUiState("conversations")

    val papersState: StateFlow<UiState<List<QuestionPaper>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else messagingPaperRepo.observePapers(currentUserId, profile.parsedRole)
        }.toSafeUiState("papers")

    val notificationsState: StateFlow<UiState<List<NotificationItem>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else userAdminRepo.observeNotifications(currentUserId)
        }.toSafeUiState("notifications")

    val securityEventsState: StateFlow<UiState<List<SecurityEvent>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else messagingPaperRepo.observeSecurityEvents(currentUserId, profile.parsedRole)
        }.toSafeUiState("security_events")

    val investigationsState: StateFlow<UiState<List<Investigation>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile != null && (profile.parsedRole == UserRole.FACULTY || profile.parsedRole == UserRole.SUPER_ADMIN)) {
                messagingPaperRepo.observeInvestigations(currentUserId, profile.parsedRole)
            } else flowOf(emptyList())
        }.toSafeUiState("investigations")

    val accessLogsState: StateFlow<UiState<List<PaperAccessLog>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else messagingPaperRepo.observePaperAccessLogs(currentUserId, profile.parsedRole)
        }.toSafeUiState("paper_access")

    val recipientTrackingState: StateFlow<UiState<List<RecipientTracking>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else messagingPaperRepo.observeRecipientTracking(currentUserId, profile.parsedRole)
        }.toSafeUiState("recipient_tracking")

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else userAdminRepo.observeAuditLogs(currentUserId, profile.isPrimaryOwnerAccount)
        }.toSafeUiState("audit_logs")

    val devicesState: StateFlow<UiState<List<UserDevice>>> =
        activeProfileFlow.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList())
            else userAdminRepo.observeUserDevices(currentUserId, profile.isPrimaryOwnerAccount)
        }.toSafeUiState("devices")

    val latestAppRelease: StateFlow<AppRelease?> =
        (contactsInviteRepo?.observeLatestAppRelease() ?: flowOf(null))
            .catch { error ->
                if (error is CancellationException) throw error
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null
            )

    val invitationsState: StateFlow<UiState<List<GroupInvitation>>> =
        activeProfileFlow.flatMapLatest { profile ->
            val repo = contactsInviteRepo
            if (profile == null || repo == null) flowOf(emptyList())
            else repo.observeInvitations(currentUserId, isSuperAdmin = profile.isPrimaryOwnerAccount)
        }.toSafeUiState("invitations")

    val invitationUsagesState: StateFlow<UiState<List<InvitationUsage>>> =
        activeProfileFlow.flatMapLatest { profile ->
            val repo = contactsInviteRepo
            if (profile == null || repo == null) flowOf(emptyList())
            else repo.observeInvitationUsages(currentUserId, isOwner = profile.isPrimaryOwnerAccount)
        }.toSafeUiState("invitation_usages")

    val membershipRequestsState: StateFlow<UiState<List<MembershipRequest>>> =
        activeProfileFlow.flatMapLatest { profile ->
            val repo = contactsInviteRepo
            if (profile == null || repo == null) flowOf(emptyList())
            else repo.observeMembershipRequests(currentUserId, isSuperAdmin = false)
        }.toSafeUiState("membership_requests")

    private val _phoneContacts = MutableStateFlow<List<PhoneContactEntry>>(emptyList())
    val phoneContacts: StateFlow<List<PhoneContactEntry>> = _phoneContacts.asStateFlow()

    private val _contactsLoaded = MutableStateFlow(false)
    val contactsLoaded: StateFlow<Boolean> = _contactsLoaded.asStateFlow()

    private val _lastCreatedInvite = MutableStateFlow<CreatedInvitationResult?>(null)
    val lastCreatedInvite: StateFlow<CreatedInvitationResult?> = _lastCreatedInvite.asStateFlow()

    private val _pendingInviteToken = MutableStateFlow<String?>(null)
    val pendingInviteToken: StateFlow<String?> = _pendingInviteToken.asStateFlow()

    private val _pendingInvitation = MutableStateFlow<GroupInvitation?>(null)
    val pendingInvitation: StateFlow<GroupInvitation?> = _pendingInvitation.asStateFlow()

    private val _pendingInviteError = MutableStateFlow<String?>(null)
    val pendingInviteError: StateFlow<String?> = _pendingInviteError.asStateFlow()

    private val _otpVerificationId = MutableStateFlow<String?>(null)
    val otpVerificationId: StateFlow<String?> = _otpVerificationId.asStateFlow()

    private val _otpStatusMessage = MutableStateFlow<String?>(null)
    val otpStatusMessage: StateFlow<String?> = _otpStatusMessage.asStateFlow()

    private var lastOtpResendToken: PhoneAuthProvider.ForceResendingToken? = null

    private val _selectedConversationId = MutableStateFlow<String?>(null)
    val selectedConversationId: StateFlow<String?> = _selectedConversationId.asStateFlow()

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        _selectedConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else messagingPaperRepo.observeMessages(convId, currentUserId)
        }.toSafeUiState("messages")

    private val _decryptedMessageCache = MutableStateFlow<Map<String, String>>(emptyMap())
    val decryptedMessageCache: StateFlow<Map<String, String>> = _decryptedMessageCache.asStateFlow()
    private val decryptedCipherFingerprint = mutableMapOf<String, String>()

    private val _activePreview = MutableStateFlow<ActivePreviewState?>(null)
    val activePreview: StateFlow<ActivePreviewState?> = _activePreview.asStateFlow()

    private val _mediaUploadProgress = MutableStateFlow<MediaUploadProgress?>(null)
    val mediaUploadProgress: StateFlow<MediaUploadProgress?> = _mediaUploadProgress.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _selectedTrackingPaperId = MutableStateFlow<String?>(null)
    val selectedTrackingPaperId: StateFlow<String?> = _selectedTrackingPaperId.asStateFlow()

    private val _selectedStudentProfileId = MutableStateFlow<String?>(null)
    val selectedStudentProfileId: StateFlow<String?> = _selectedStudentProfileId.asStateFlow()

    private val _focusedEventId = MutableStateFlow<String?>(null)
    val focusedEventId: StateFlow<String?> = _focusedEventId.asStateFlow()

    fun toggleTheme() {
        _darkTheme.value = !_darkTheme.value
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun ensurePrimaryOwnerAccess() {
        viewModelScope.launch {
            userAdminRepo.ensureNewPrimaryOwnerElevated()
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun openConversation(convId: String?) {
        _selectedConversationId.value = convId
    }

    fun openPaperTracking(paperId: String?) {
        _selectedTrackingPaperId.value = paperId
    }

    fun openStudentSecurityProfile(studentId: String?) {
        _selectedStudentProfileId.value = studentId
    }

    fun focusSecurityEvent(eventId: String?) {
        _focusedEventId.value = eventId
    }

    fun registerProfile(
        displayName: String,
        registerNumber: String,
        department: String,
        academicYear: String,
        section: String,
        requestedRole: UserRole
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.completeRegistration(
                displayName, registerNumber, department, academicYear, section, requestedRole
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Institutional profile saved."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to save profile"
            }
        }
    }

    fun startDirectChat(currentUser: UserAccount, peer: DirectoryEntry) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = messagingPaperRepo.getOrCreateDirectConversation(currentUser, peer)
            _isBusy.value = false
            res.onSuccess { convId ->
                _selectedConversationId.value = convId
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to open chat"
            }
        }
    }

    fun addDirectoryMemberToGroup(
        actor: UserAccount,
        group: CampusGroup,
        peer: DirectoryEntry,
        onOpened: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.addDirectoryMemberToGroup(actor, group, peer)
            _isBusy.value = false
            res.onSuccess { added ->
                _snackbarMessage.value = if (added) {
                    "${peer.displayName} added to ${group.name}."
                } else {
                    "${peer.displayName} is already a member of ${group.name}."
                }
                val convId = "conv_${group.id}"
                _selectedConversationId.value = convId
                onOpened(convId)
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to add ${peer.displayName} to ${group.name}."
            }
        }
    }

    fun decryptMessagesIfNeeded(messages: List<ChatMessage>, directory: List<DirectoryEntry>) {
        val pubKeyMap = directory.associate { it.userId to it.publicKeyPem }
        viewModelScope.launch {
            val updates = mutableMapOf<String, String>()
            val existing = _decryptedMessageCache.value
            for (msg in messages) {
                val fingerprint = "${msg.deleted}_${msg.ciphertext}"
                if (existing.containsKey(msg.id) && decryptedCipherFingerprint[msg.id] == fingerprint) continue
                decryptedCipherFingerprint[msg.id] = fingerprint
                if (msg.deleted) {
                    updates[msg.id] = "This message was deleted"
                } else if (msg.parsedType == MessageType.PAPER_CARD) {
                    updates[msg.id] = "Confidential Paper: ${msg.paperTitle ?: msg.ciphertext}"
                } else if (msg.iv.isNotBlank() && msg.wrappedKeys.containsKey(currentUserId)) {
                    val senderPub = pubKeyMap[msg.senderId].orEmpty()
                    val decrypted = cryptoManager.decryptMessage(
                        currentUserId = currentUserId,
                        senderPublicKeyBase64 = senderPub,
                        ciphertextBase64 = msg.ciphertext,
                        ivBase64 = msg.iv,
                        wrappedKeys = msg.wrappedKeys
                    )
                    updates[msg.id] = decrypted ?: "[Encrypted on another key version]"
                } else {
                    updates[msg.id] = msg.ciphertext
                }
            }
            if (updates.isNotEmpty()) {
                _decryptedMessageCache.value = existing + updates
            }
        }
    }

    fun sendChatMessage(
        conversation: Conversation,
        sender: UserAccount,
        text: String,
        directory: List<DirectoryEntry>,
        messageType: MessageType = MessageType.E2EE_TEXT,
        replyTo: ChatMessage? = null
    ) {
        val pubKeys = directory
            .filter { it.userId in conversation.participantUids && it.publicKeyPem.isNotBlank() }
            .associate { it.userId to it.publicKeyPem }
        val replyPreview = replyTo?.let { _decryptedMessageCache.value[it.id] ?: it.ciphertext }
        viewModelScope.launch {
            val res = messagingPaperRepo.sendEncryptedMessage(
                conversation = conversation,
                sender = sender,
                plaintext = text,
                participantKeys = pubKeys,
                messageType = messageType,
                replyTo = replyTo,
                replyPlaintextPreview = replyPreview
            )
            res.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to send message"
            }
        }
    }

    fun editChatMessage(
        conversation: Conversation,
        sender: UserAccount,
        message: ChatMessage,
        newText: String,
        directory: List<DirectoryEntry>
    ) {
        val pubKeys = directory
            .filter { it.userId in conversation.participantUids && it.publicKeyPem.isNotBlank() }
            .associate { it.userId to it.publicKeyPem }
        viewModelScope.launch {
            val res = messagingPaperRepo.editOwnEncryptedMessage(
                conversation = conversation,
                sender = sender,
                message = message,
                newPlaintext = newText,
                participantKeys = pubKeys
            )
            res.onSuccess {
                _snackbarMessage.value = "Message updated"
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to edit message"
            }
        }
    }

    fun markMessagesRead(conversationId: String, messages: List<ChatMessage>) {
        viewModelScope.launch {
            messagingPaperRepo.markMessagesDeliveredAndRead(conversationId, messages, currentUserId)
        }
    }

    fun setTypingStatus(conversation: Conversation, isTyping: Boolean) {
        viewModelScope.launch {
            messagingPaperRepo.setTypingStatus(conversation, currentUserId, isTyping)
        }
    }

    fun toggleReaction(conversationId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            messagingPaperRepo.toggleMessageReaction(conversationId, message, emoji)
        }
    }

    fun deleteMessage(conversationId: String, messageId: String) {
        viewModelScope.launch {
            messagingPaperRepo.deleteOwnMessage(conversationId, messageId)
        }
    }

    fun uploadChatAttachment(
        context: Context,
        conversation: Conversation,
        sender: UserAccount,
        uri: Uri,
        directory: List<DirectoryEntry>,
        allowDownload: Boolean,
        replyTo: ChatMessage? = null
    ) {
        val repo = chatMediaRepo ?: run {
            _snackbarMessage.value = "Secure file storage is unavailable."
            return
        }
        val pubKeys = directory
            .filter { it.userId in conversation.participantUids && it.publicKeyPem.isNotBlank() }
            .associate { it.userId to it.publicKeyPem }
        val replyPreview = replyTo?.let { _decryptedMessageCache.value[it.id] ?: it.fileName ?: it.ciphertext }
        viewModelScope.launch {
            val readRes = repo.readUriSecurely(context, uri)
            val info = readRes.getOrElse {
                _snackbarMessage.value = it.message ?: "Unable to read selected file."
                return@launch
            }
            val category = MediaSecurityPolicy.classifyCategory(info.fileName, info.mimeType)
            _mediaUploadProgress.value = MediaUploadProgress(
                fileName = info.fileName,
                fileSizeBytes = info.sizeBytes,
                categoryLabel = category.label,
                progressFraction = 0.03f
            )
            val uploadRes = repo.uploadChatMedia(
                conversation = conversation,
                sender = sender,
                fileName = info.fileName,
                reportedMimeType = info.mimeType,
                bytes = info.bytes,
                participantKeys = pubKeys,
                allowDownload = allowDownload,
                isVoiceNote = false,
                replyTo = replyTo,
                replyPlaintextPreview = replyPreview,
                onProgress = { fraction ->
                    _mediaUploadProgress.value = _mediaUploadProgress.value?.copy(progressFraction = fraction)
                }
            )
            _mediaUploadProgress.value = null
            uploadRes.onSuccess {
                _snackbarMessage.value = "Shared ${info.fileName} securely."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "File upload failed."
            }
        }
    }

    fun uploadVoiceNote(
        conversation: Conversation,
        sender: UserAccount,
        audioFile: File,
        durationMs: Long,
        directory: List<DirectoryEntry>,
        allowDownload: Boolean = false,
        replyTo: ChatMessage? = null,
        onComplete: () -> Unit = {}
    ) {
        val repo = chatMediaRepo ?: run {
            _snackbarMessage.value = "Voice note storage is unavailable."
            onComplete()
            return
        }
        val pubKeys = directory
            .filter { it.userId in conversation.participantUids && it.publicKeyPem.isNotBlank() }
            .associate { it.userId to it.publicKeyPem }
        val replyPreview = replyTo?.let { _decryptedMessageCache.value[it.id] ?: it.fileName ?: it.ciphertext }
        viewModelScope.launch {
            val bytes = runCatching { audioFile.readBytes() }.getOrElse {
                _snackbarMessage.value = "Could not read voice recording."
                onComplete()
                return@launch
            }
            val safeName = "voice_${System.currentTimeMillis()}.m4a"
            _mediaUploadProgress.value = MediaUploadProgress(
                fileName = safeName,
                fileSizeBytes = bytes.size.toLong(),
                categoryLabel = "Voice Note",
                progressFraction = 0.05f,
                isVoiceNote = true
            )
            val uploadRes = repo.uploadChatMedia(
                conversation = conversation,
                sender = sender,
                fileName = safeName,
                reportedMimeType = "audio/mp4",
                bytes = bytes,
                participantKeys = pubKeys,
                allowDownload = allowDownload,
                isVoiceNote = true,
                audioDurationMs = durationMs,
                replyTo = replyTo,
                replyPlaintextPreview = replyPreview,
                onProgress = { fraction ->
                    _mediaUploadProgress.value = _mediaUploadProgress.value?.copy(progressFraction = fraction)
                }
            )
            _mediaUploadProgress.value = null
            onComplete()
            uploadRes.onSuccess {
                _snackbarMessage.value = "Voice note sent (${MediaSecurityPolicy.formatDuration(durationMs)})."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Voice note upload failed."
            }
        }
    }

    suspend fun fetchMediaFileForPreview(
        context: Context,
        conversationId: String,
        message: ChatMessage,
        actor: UserAccount
    ): Result<File> {
        val repo = chatMediaRepo ?: return Result.failure(IllegalStateException("Media repository unavailable."))
        val mediaId = message.mediaId ?: return Result.failure(IllegalArgumentException("No attachment ID found."))
        return repo.downloadMediaToCacheFile(
            context = context,
            conversationId = conversationId,
            mediaId = mediaId,
            extension = message.fileExtension ?: "bin",
            actor = actor,
            fileName = message.fileName ?: "attachment"
        )
    }

    suspend fun fetchMediaBytesForDownload(
        conversationId: String,
        message: ChatMessage,
        actor: UserAccount
    ): Result<ByteArray> {
        val repo = chatMediaRepo ?: return Result.failure(IllegalStateException("Media repository unavailable."))
        if (!message.allowDownload) {
            return Result.failure(IllegalStateException("Downloads are disabled (View-Only mode) for this file."))
        }
        val mediaId = message.mediaId ?: return Result.failure(IllegalArgumentException("No attachment ID found."))
        return repo.downloadMediaBytes(
            conversationId = conversationId,
            mediaId = mediaId,
            actor = actor,
            fileName = message.fileName ?: "attachment",
            auditAction = "DOWNLOADED"
        )
    }

    fun toggleMediaAllowDownload(
        conversationId: String,
        message: ChatMessage,
        actor: UserAccount,
        allowDownload: Boolean
    ) {
        val repo = chatMediaRepo ?: return
        viewModelScope.launch {
            val res = repo.toggleAllowDownload(conversationId, message, actor, allowDownload)
            res.onSuccess {
                _snackbarMessage.value = if (allowDownload) "Downloads enabled for this file." else "Switched file to View-Only mode."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Permission denied."
            }
        }
    }

    fun deleteSharedMediaMessage(
        conversationId: String,
        message: ChatMessage,
        actor: UserAccount
    ) {
        val repo = chatMediaRepo ?: return
        viewModelScope.launch {
            val res = repo.deleteSharedMedia(conversationId, message, actor)
            res.onSuccess {
                _snackbarMessage.value = "Shared file deleted."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Unable to delete shared file."
            }
        }
    }

    suspend fun fetchMediaAudit(conversationId: String, mediaId: String): List<MediaAuditEntry> {
        return chatMediaRepo?.fetchMediaAuditTrail(conversationId, mediaId).orEmpty()
    }

    fun toggleConversationPin(conversation: Conversation) {
        viewModelScope.launch {
            messagingPaperRepo.toggleConversationFlag(conversation, currentUserId, "pinnedByUids")
        }
    }

    fun toggleConversationMute(conversation: Conversation) {
        viewModelScope.launch {
            messagingPaperRepo.toggleConversationFlag(conversation, currentUserId, "mutedByUids")
        }
    }

    fun toggleConversationArchive(conversation: Conversation) {
        viewModelScope.launch {
            messagingPaperRepo.toggleConversationFlag(conversation, currentUserId, "archivedByUids")
        }
    }

    fun createGroup(
        creator: UserAccount,
        name: String,
        description: String,
        category: GroupCategory,
        department: String,
        memberUids: List<String>,
        restrictedOnly: Boolean,
        adminOnlyMessaging: Boolean = false,
        sharingPermission: com.example.data.model.SharingPermission = com.example.data.model.SharingPermission.OWNER_AND_ADMINS,
        initialAdminUids: List<String> = emptyList(),
        avatarBase64: String = "",
        onCreated: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.createGroup(
                creator = creator,
                name = name,
                description = description,
                category = category,
                department = department,
                memberUids = memberUids,
                restrictedOnly = restrictedOnly,
                adminOnlyMessaging = adminOnlyMessaging,
                sharingPermission = sharingPermission,
                initialAdminUids = initialAdminUids,
                avatarBase64 = avatarBase64
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Group '$name' created and synchronized."
                onCreated()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to create group"
            }
        }
    }

    fun updateGroupSettings(
        actor: UserAccount,
        group: CampusGroup,
        name: String,
        description: String,
        memberUids: List<String>,
        additionalAdminUids: List<String>,
        adminOnlyMessaging: Boolean,
        allowAttachments: Boolean,
        allowDocumentSharing: Boolean,
        restrictForwarding: Boolean,
        sharingPermission: com.example.data.model.SharingPermission = if (adminOnlyMessaging) com.example.data.model.SharingPermission.OWNER_AND_ADMINS else com.example.data.model.SharingPermission.ALL_MEMBERS,
        avatarBase64: String = group.avatarBase64,
        archived: Boolean = group.archived,
        onUpdated: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.updateGroupSettings(
                actor = actor,
                group = group,
                name = name,
                description = description,
                memberUids = memberUids,
                additionalAdminUids = additionalAdminUids,
                adminOnlyMessaging = adminOnlyMessaging,
                allowAttachments = allowAttachments,
                allowDocumentSharing = allowDocumentSharing,
                restrictForwarding = restrictForwarding,
                sharingPermission = sharingPermission,
                avatarBase64 = avatarBase64,
                archived = archived
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Group settings updated."
                onUpdated()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to update group settings"
            }
        }
    }

    fun archiveGroup(actor: UserAccount, group: CampusGroup, archived: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.archiveGroup(actor, group, archived)
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = if (archived) "Group '${group.name}' archived." else "Group '${group.name}' restored."
                onDone()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to update archive state"
            }
        }
    }

    fun deleteGroup(actor: UserAccount, group: CampusGroup, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.deleteGroup(actor, group)
            _isBusy.value = false
            res.onSuccess {
                if (_selectedConversationId.value == "conv_${group.id}") {
                    _selectedConversationId.value = null
                }
                _snackbarMessage.value = "Group '${group.name}' deleted."
                onDeleted()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to delete group"
            }
        }
    }

    fun updateUserProfile(
        actor: UserAccount,
        targetUser: UserAccount,
        displayName: String,
        designation: String,
        department: String,
        academicYear: String,
        section: String,
        avatarBase64: String,
        authorizedEditorUids: List<String>? = null,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.updateUserProfile(
                actor = actor,
                targetUser = targetUser,
                displayName = displayName,
                designation = designation,
                department = department,
                academicYear = academicYear,
                section = section,
                avatarBase64 = avatarBase64,
                authorizedEditorUids = authorizedEditorUids
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Profile saved securely."
                onDone()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to update profile"
            }
        }
    }

    fun toggleBlockUser(currentUser: UserAccount, targetUid: String) {
        viewModelScope.launch {
            val res = userAdminRepo.toggleBlockUser(currentUser, targetUid)
            res.onSuccess { blocked ->
                _snackbarMessage.value = if (blocked) "User blocked for direct messaging." else "User unblocked."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Unable to update block setting"
            }
        }
    }

    fun uploadPaper(
        faculty: UserAccount,
        title: String,
        subjectName: String,
        subjectCode: String,
        department: String,
        academicYear: String,
        semester: String,
        examType: String,
        confidentialityLevel: ConfidentialityLevel,
        selectedGroups: List<CampusGroup>,
        directStudentUids: List<String>,
        expiryHours: Int,
        structuredText: String,
        pdfBase64: String?,
        fileName: String?,
        fileSizeBytes: Long,
        onUploaded: () -> Unit
    ) {
        val groupMemberUids = selectedGroups.flatMap { it.memberUids }
        val combinedUids = (groupMemberUids + directStudentUids).distinct()
        val directoryList = (directoryState.value as? UiState.Success)?.data ?: emptyList()
        viewModelScope.launch {
            _isBusy.value = true
            val res = messagingPaperRepo.uploadQuestionPaper(
                faculty = faculty,
                title = title,
                subjectName = subjectName,
                subjectCode = subjectCode,
                department = department,
                academicYear = academicYear,
                semester = semester,
                examType = examType,
                confidentialityLevel = confidentialityLevel,
                authorizedGroupIds = selectedGroups.map { it.id },
                authorizedGroupNames = selectedGroups.map { it.name },
                authorizedStudentUids = combinedUids,
                recipientDirectory = directoryList,
                expiryHours = expiryHours,
                structuredText = structuredText,
                pdfBase64 = pdfBase64,
                fileName = fileName,
                fileSizeBytes = fileSizeBytes
            )
            _isBusy.value = false
            res.onSuccess { paperId ->
                _snackbarMessage.value = "Published Paper $paperId with Shield Track telemetry active"
                onUploaded()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Paper upload rejected"
            }
        }
    }

    fun openSecurePreview(paper: QuestionPaper, viewer: UserAccount) {
        viewModelScope.launch {
            _isBusy.value = true
            val locked = systemSettings.value.emergencyLockActive
            val res = messagingPaperRepo.openAuthorizedPreview(paper, viewer, locked)
            _isBusy.value = false
            res.onSuccess { (session, content) ->
                _activePreview.value = ActivePreviewState(paper, session, content)
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Access denied"
            }
        }
    }

    fun recordPageNavigation(viewer: UserAccount, pageNumber: Int, totalPages: Int) {
        val current = _activePreview.value ?: return
        viewModelScope.launch {
            messagingPaperRepo.recordPageNavigation(
                sessionId = current.session.id,
                paper = current.paper,
                viewer = viewer,
                pageNumber = pageNumber,
                totalPages = totalPages
            )
        }
    }

    fun closeSecurePreview(viewer: UserAccount, elapsedSeconds: Long = 0L, expiredByTimer: Boolean = false) {
        val current = _activePreview.value ?: return
        _activePreview.value = null
        viewModelScope.launch {
            messagingPaperRepo.closeViewingSession(
                sessionId = current.session.id,
                paper = current.paper,
                viewer = viewer,
                elapsedSeconds = elapsedSeconds,
                expiredByTimer = expiredByTimer
            )
        }
    }

    fun recordScreenshotDetected(viewer: UserAccount, paper: QuestionPaper, sessionId: String) {
        val adminUids = ((directoryState.value as? UiState.Success)?.data ?: emptyList())
            .filter { it.parsedRole == UserRole.SUPER_ADMIN }
            .map { it.userId }
        viewModelScope.launch {
            messagingPaperRepo.recordScreenshotDetectedEvent(viewer, paper, sessionId, adminUids)
            _snackbarMessage.value = "Screenshot detected by Android platform API & reported (capture blocked by FLAG_SECURE)."
        }
    }

    fun triggerBlockedDownloadAttempt(
        student: UserAccount,
        paper: QuestionPaper,
        action: String,
        reason: String
    ) {
        val adminUids = ((directoryState.value as? UiState.Success)?.data ?: emptyList())
            .filter { it.parsedRole == UserRole.SUPER_ADMIN }
            .map { it.userId }
        viewModelScope.launch {
            val res = messagingPaperRepo.reportBlockedDownloadOrExportAttempt(
                student = student,
                paper = paper,
                attemptedAction = action,
                reason = reason,
                adminUids = adminUids
            )
            res.onSuccess {
                _snackbarMessage.value = "BLOCKED: Download / export attempt blocked by Shield Track and reported to Faculty."
            }.onFailure {
                _snackbarMessage.value = "BLOCKED: Confidential papers cannot be downloaded, printed, or exported."
            }
        }
    }

    fun triggerBlockedShareAttempt(
        student: UserAccount,
        paper: QuestionPaper,
        targetId: String,
        targetName: String,
        action: String,
        reason: String
    ) {
        val adminUids = ((directoryState.value as? UiState.Success)?.data ?: emptyList())
            .filter { it.parsedRole == UserRole.SUPER_ADMIN }
            .map { it.userId }
        viewModelScope.launch {
            val res = messagingPaperRepo.reportBlockedSharingAttempt(
                student = student,
                paper = paper,
                targetRecipientId = targetId,
                targetRecipientName = targetName,
                attemptedAction = action,
                reason = reason,
                adminUids = adminUids
            )
            res.onSuccess {
                _snackbarMessage.value = "BLOCKED: Unauthorized sharing attempt detected and reported to Faculty."
            }.onFailure {
                _snackbarMessage.value = "BLOCKED: Restricted papers cannot be forwarded, downloaded, or shared externally."
            }
        }
    }

    fun revokeRecipientAccess(actor: UserAccount, tracking: RecipientTracking) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = messagingPaperRepo.revokeStudentPaperAccess(actor, tracking)
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Access revoked for ${tracking.studentName} (${tracking.registerNumber})."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to revoke recipient access"
            }
        }
    }

    fun revokePaper(actor: UserAccount, paper: QuestionPaper) {
        viewModelScope.launch {
            val res = messagingPaperRepo.revokePaper(actor, paper)
            res.onSuccess {
                _snackbarMessage.value = "Paper '${paper.title}' revoked immediately."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to revoke paper"
            }
        }
    }

    fun updateUserGovernance(
        admin: UserAccount,
        targetUser: UserAccount,
        newRole: UserRole,
        newStatus: AccountStatus
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.adminUpdateUserRoleAndStatus(admin, targetUser, newRole, newStatus)
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Updated ${targetUser.displayName} to ${newRole.label} (${newStatus.label})"
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Governance update failed"
            }
        }
    }

    fun toggleEmergencyLock(admin: UserAccount, activate: Boolean, reason: String) {
        val facultyUids = ((directoryState.value as? UiState.Success)?.data ?: emptyList())
            .filter { it.parsedRole == UserRole.FACULTY }
            .map { it.userId }
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.toggleEmergencyLock(admin, activate, reason, facultyUids)
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = if (activate) "EMERGENCY LOCK ACTIVATED & Faculty notified" else "Emergency Lock deactivated"
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Emergency Lock change failed"
            }
        }
    }

    fun createDepartment(admin: UserAccount, name: String, code: String) {
        viewModelScope.launch {
            val res = userAdminRepo.createDepartment(admin, name, code)
            res.onSuccess {
                _snackbarMessage.value = "Department '$name' added."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to add department"
            }
        }
    }

    fun updateInvestigation(
        actor: UserAccount,
        investigation: Investigation,
        status: InvestigationStatus,
        note: String
    ) {
        viewModelScope.launch {
            val res = messagingPaperRepo.updateInvestigation(actor, investigation, status, note)
            res.onSuccess {
                _snackbarMessage.value = "Investigation updated to ${status.label}"
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Investigation update failed"
            }
        }
    }

    fun syncStandardDepartments(owner: UserAccount) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.syncStandardDepartments(owner)
            _isBusy.value = false
            res.onSuccess { count ->
                _snackbarMessage.value = if (count > 0) "Synced $count missing standard department(s)." else "All 7 standard departments are already active."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to sync standard departments."
            }
        }
    }

    fun deleteDepartment(owner: UserAccount, department: Department) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userAdminRepo.deleteDepartment(owner, department)
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Removed department '${department.name}'."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to remove department."
            }
        }
    }

    fun revokeDevice(actor: UserAccount, device: UserDevice) {
        viewModelScope.launch {
            val res = userAdminRepo.revokeDevice(actor, device)
            res.onSuccess {
                _snackbarMessage.value = "Device ${device.deviceName} revoked."
            }
        }
    }

    fun rotateKeys(user: UserAccount) {
        viewModelScope.launch {
            val res = userAdminRepo.rotateE2eeKeys(user)
            res.onSuccess {
                _snackbarMessage.value = "ECDH P-256 device keys rotated."
            }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            userAdminRepo.markNotificationRead(notificationId)
        }
    }

    fun computeMemberDashboardStats(
        groups: List<CampusGroup>,
        directory: List<DirectoryEntry>,
        invitations: List<GroupInvitation>,
        requests: List<MembershipRequest>
    ): MemberDashboardStats {
        val uniqueMemberUids = groups.flatMap { it.memberUids }.toSet()
        val blockedCount = groups.flatMap { it.blockedMemberUids }.toSet().size
        val activeMembers = directory.count { it.parsedStatus == AccountStatus.ACTIVE }
        return MemberDashboardStats(
            totalMembers = maxOf(uniqueMemberUids.size, directory.size),
            pendingInvitations = invitations.count { it.effectiveStatus == InvitationStatus.PENDING },
            acceptedInvitations = invitations.count { it.effectiveStatus == InvitationStatus.ACCEPTED },
            activeMembers = activeMembers,
            blockedMembers = blockedCount,
            myGroupsCount = groups.size,
            pendingRequests = requests.count { it.parsedStatus == MembershipRequestStatus.PENDING }
        )
    }

    fun importPhoneContacts(context: Context) {
        val repo = contactsInviteRepo ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.loadLocalPhoneContacts(context)
            _isBusy.value = false
            res.onSuccess { list ->
                _phoneContacts.value = list
                _contactsLoaded.value = true
                _snackbarMessage.value = "Loaded ${list.size} contacts on-device (not uploaded)."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Unable to read phone contacts."
            }
        }
    }

    fun publishAppRelease(
        owner: UserAccount,
        versionName: String,
        versionCode: Long,
        apkDownloadUrl: String,
        fileSizeLabel: String,
        releaseNotes: String,
        sha256Checksum: String,
        iosDistributionUrl: String,
        iosVersionName: String,
        onDone: () -> Unit = {}
    ) {
        val repo = contactsInviteRepo ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.publishAppRelease(
                owner = owner,
                versionName = versionName,
                versionCode = versionCode,
                apkDownloadUrl = apkDownloadUrl,
                fileSizeLabel = fileSizeLabel,
                releaseNotes = releaseNotes,
                sha256Checksum = sha256Checksum,
                iosDistributionUrl = iosDistributionUrl,
                iosVersionName = iosVersionName
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Official ELITE GUARD v$versionName release saved."
                onDone()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to publish release."
            }
        }
    }

    fun createInvitation(
        admin: UserAccount,
        group: CampusGroup,
        contactName: String,
        rawPhone: String,
        expiryHours: Int = 72,
        maxUses: Int = 1,
        phoneRestricted: Boolean = true
    ) {
        val repo = contactsInviteRepo ?: return
        val release = latestAppRelease.value
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.createInvitation(
                admin = admin,
                group = group,
                contactName = contactName,
                rawPhone = rawPhone,
                expiryHours = expiryHours,
                maxUses = maxUses,
                phoneRestricted = phoneRestricted,
                apkDownloadUrl = release?.apkDownloadUrl.orEmpty(),
                iosDistributionUrl = release?.iosDistributionUrl.orEmpty()
            )
            _isBusy.value = false
            res.onSuccess { created ->
                _lastCreatedInvite.value = created
                _snackbarMessage.value = "Invitation created for ${created.invitation.invitedContactName}."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to create invitation."
            }
        }
    }

    fun createBatchInvitations(
        admin: UserAccount,
        group: CampusGroup,
        contacts: List<PhoneContactEntry>,
        expiryHours: Int = 72
    ) {
        val repo = contactsInviteRepo ?: return
        val release = latestAppRelease.value
        viewModelScope.launch {
            _isBusy.value = true
            var createdCount = 0
            var firstCreated: CreatedInvitationResult? = null
            var lastError: String? = null
            for (c in contacts) {
                val res = repo.createInvitation(
                    admin = admin,
                    group = group,
                    contactName = c.displayName,
                    rawPhone = c.normalizedPhoneE164,
                    expiryHours = expiryHours,
                    maxUses = 1,
                    phoneRestricted = true,
                    apkDownloadUrl = release?.apkDownloadUrl.orEmpty(),
                    iosDistributionUrl = release?.iosDistributionUrl.orEmpty()
                )
                res.onSuccess {
                    createdCount++
                    if (firstCreated == null) firstCreated = it
                }.onFailure {
                    lastError = it.message
                }
            }
            _isBusy.value = false
            if (firstCreated != null) {
                _lastCreatedInvite.value = firstCreated
            }
            _snackbarMessage.value = when {
                createdCount > 0 -> "Created $createdCount invitation(s) for ${group.name}."
                else -> lastError ?: "No new invitations created."
            }
        }
    }

    fun dismissLastCreatedInvite() {
        _lastCreatedInvite.value = null
    }

    fun revokeInvitation(admin: UserAccount, invitation: GroupInvitation) {
        val repo = contactsInviteRepo ?: return
        viewModelScope.launch {
            val res = repo.revokeInvitation(admin, invitation)
            res.onSuccess {
                _snackbarMessage.value = "Invitation ${invitation.tokenPrefix} revoked."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Unable to revoke invitation."
            }
        }
    }

    fun reviewMembershipRequest(admin: UserAccount, request: MembershipRequest, approve: Boolean) {
        val repo = contactsInviteRepo ?: return
        viewModelScope.launch {
            val res = repo.reviewMembershipRequest(admin, request, approve)
            res.onSuccess {
                _snackbarMessage.value = if (approve) "Approved ${request.userName}." else "Rejected ${request.userName}."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Unable to update membership request."
            }
        }
    }

    fun openPendingInvite(rawToken: String?) {
        _pendingInviteToken.value = rawToken
        _pendingInvitation.value = null
        _pendingInviteError.value = null
        _otpVerificationId.value = null
        _otpStatusMessage.value = null
        if (rawToken.isNullOrBlank()) return
        val repo = contactsInviteRepo ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.lookupInvitationByRawToken(rawToken)
            _isBusy.value = false
            res.onSuccess { _pendingInvitation.value = it }
                .onFailure { _pendingInviteError.value = it.message ?: "Invalid invitation link." }
        }
    }

    fun sendPhoneOtp(activity: Activity, phoneE164: String) {
        val repo = contactsInviteRepo ?: return
        _isBusy.value = true
        _otpStatusMessage.value = "Sending verification SMS..."
        repo.startPhoneOtpVerification(
            activity = activity,
            rawPhone = phoneE164,
            resendToken = lastOtpResendToken,
            callback = object : PhoneOtpCallback {
                override fun onCodeSent(verificationId: String, resendToken: PhoneAuthProvider.ForceResendingToken) {
                    _isBusy.value = false
                    _otpVerificationId.value = verificationId
                    lastOtpResendToken = resendToken
                    _otpStatusMessage.value = "OTP sent to $phoneE164."
                }

                override fun onAutoVerified(credential: PhoneAuthCredential) {
                    completeOtpWithCredential(credential, phoneE164)
                }

                override fun onFailed(message: String) {
                    _isBusy.value = false
                    _otpStatusMessage.value = message
                }
            }
        )
    }

    fun verifyPhoneOtpCode(verificationId: String, code: String, phoneE164: String) {
        val credential = PhoneAuthProvider.getCredential(verificationId, code)
        completeOtpWithCredential(credential, phoneE164)
    }

    private fun completeOtpWithCredential(credential: PhoneAuthCredential, phoneE164: String) {
        val repo = contactsInviteRepo ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.completePhoneVerificationWithCredential(credential, phoneE164)
            _isBusy.value = false
            res.onSuccess { verified ->
                _otpVerificationId.value = null
                _otpStatusMessage.value = "Phone verified: $verified"
                _snackbarMessage.value = "Phone number verified successfully."
            }.onFailure {
                _otpStatusMessage.value = it.message ?: "OTP verification failed."
            }
        }
    }

    fun redeemPendingInvitation(
        user: UserAccount,
        rawToken: String,
        verifiedPhoneE164: String,
        onJoinedGroup: (String) -> Unit
    ) {
        val repo = contactsInviteRepo ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.redeemInvitation(user, rawToken, verifiedPhoneE164)
            _isBusy.value = false
            res.onSuccess { groupId ->
                _pendingInviteToken.value = null
                _pendingInvitation.value = null
                _snackbarMessage.value = "Welcome! You have joined the private group."
                onJoinedGroup(groupId)
            }.onFailure {
                _pendingInviteError.value = it.message ?: "Could not redeem invitation."
            }
        }
    }

    fun removeOrBlockGroupMember(
        admin: UserAccount,
        group: CampusGroup,
        memberUid: String,
        memberName: String,
        block: Boolean
    ) {
        val repo = contactsInviteRepo ?: return
        viewModelScope.launch {
            val res = repo.removeOrBlockMember(admin, group, memberUid, memberName, block)
            res.onSuccess {
                _snackbarMessage.value = if (block) "$memberName blocked from ${group.name}." else "$memberName removed from ${group.name}."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to update group member."
            }
        }
    }

    fun leaveGroup(user: UserAccount, group: CampusGroup, onLeft: () -> Unit) {
        val repo = contactsInviteRepo ?: return
        viewModelScope.launch {
            val res = repo.leaveGroup(user, group)
            res.onSuccess {
                _snackbarMessage.value = "You left ${group.name}."
                onLeft()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Could not leave group."
            }
        }
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
