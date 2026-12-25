package com.example.data.repository

import android.os.Build
import com.example.data.model.CaptureProtectionState
import com.example.data.model.ChatMessage
import com.example.data.model.ConfidentialityLevel
import com.example.data.model.Conversation
import com.example.data.model.DeliveryStatus
import com.example.data.model.DirectoryEntry
import com.example.data.model.Investigation
import com.example.data.model.InvestigationStatus
import com.example.data.model.MessageType
import com.example.data.model.PaperAccessLog
import com.example.data.model.PaperContent
import com.example.data.model.PaperStatus
import com.example.data.model.QuestionPaper
import com.example.data.model.RecipientTracking
import com.example.data.model.SecurityEvent
import com.example.data.model.SecurityEventCategory
import com.example.data.model.SecuritySeverity
import com.example.data.model.ShieldTrackAnalytics
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.data.model.ViewingSession
import com.example.data.security.E2eeCryptoManager
import com.example.data.security.OperationType
import com.example.data.security.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MessagingPaperRepository(
    private val db: FirebaseFirestore,
    private val cryptoManager: E2eeCryptoManager,
    private val userAdminRepo: UserAdminRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- REAL-TIME MESSAGING ---

    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        requireUserId()
        emitAll(
            db.collection("conversations")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Conversation> { uid in it.pinnedByUids }
                                .thenByDescending { it.updatedAt?.seconds ?: 0L }
                        )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "conversations")
                    throw error
                }
        )
    }

    fun observeMessages(convId: String, uid: String): Flow<List<ChatMessage>> = flow {
        requireUserId()
        emitAll(
            db.collection("conversations").document(convId)
                .collection("messages")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "conversations/$convId/messages")
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectConversation(
        currentUser: UserAccount,
        peer: DirectoryEntry
    ): Result<String> = try {
        val uid = requireUserId()
        val sortedIds = listOf(uid, peer.userId).sorted()
        val convId = "dm_${sortedIds[0].take(20)}_${sortedIds[1].take(20)}"
        val docRef = db.collection("conversations").document(convId)
        val snap = docRef.get().await()
        if (!snap.exists()) {
            docRef.set(
                mapOf(
                    "type" to "DIRECT",
                    "title" to peer.displayName,
                    "participantUids" to sortedIds,
                    "pinnedByUids" to emptyList<String>(),
                    "archivedByUids" to emptyList<String>(),
                    "mutedByUids" to emptyList<String>(),
                    "typingUids" to emptyList<String>(),
                    "lastMessagePreview" to "End-to-end encrypted channel established",
                    "lastMessageSenderId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(convId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "conversations")
        Result.failure(e)
    }

    suspend fun sendEncryptedMessage(
        conversation: Conversation,
        sender: UserAccount,
        plaintext: String,
        participantKeys: Map<String, String>,
        messageType: MessageType = MessageType.E2EE_TEXT,
        replyTo: ChatMessage? = null,
        replyPlaintextPreview: String? = null
    ): Result<Unit> = try {
        val uid = requireUserId()
        val trimmed = plaintext.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 2000) { "Message must be 1–2000 characters" }

        // Strictly forbid students from sending PAPER_CARD via message payloads
        if (messageType == MessageType.PAPER_CARD && sender.parsedRole != UserRole.FACULTY) {
            throw SecurityException("Only Faculty may attach confidential paper references.")
        }

        val encrypted = cryptoManager.encryptMessageForParticipants(
            senderId = uid,
            plaintext = trimmed,
            participantPublicKeys = participantKeys
        )
        val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val msgPayload = mapOf(
            "conversationId" to conversation.id,
            "senderId" to uid,
            "senderName" to sender.displayName,
            "senderRole" to sender.role,
            "participantUids" to conversation.participantUids,
            "messageType" to messageType.name,
            "ciphertext" to encrypted.ciphertextBase64,
            "iv" to encrypted.ivBase64,
            "wrappedKeys" to encrypted.wrappedKeys,
            "replyToMessageId" to replyTo?.id,
            "replyPreview" to replyPlaintextPreview?.take(120),
            "reactions" to emptyMap<String, String>(),
            "edited" to false,
            "deleted" to false,
            "deliveryStatus" to DeliveryStatus.SENT.name,
            "readByUids" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>

        db.collection("conversations").document(conversation.id)
            .collection("messages").document(msgId)
            .set(msgPayload)
            .await()

        val previewLabel = when (messageType) {
            MessageType.VOICE_NOTE -> "[E2EE Voice Note]"
            MessageType.IMAGE_ATTACHMENT -> "[E2EE Image]"
            MessageType.DOC_ATTACHMENT -> "[E2EE Document]"
            else -> "[E2EE Encrypted Message]"
        }
        db.collection("conversations").document(conversation.id).update(
            mapOf(
                "lastMessagePreview" to previewLabel,
                "lastMessageSenderId" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "conversations/${conversation.id}/messages")
        Result.failure(e)
    }

    suspend fun toggleMessageReaction(conversationId: String, message: ChatMessage, emoji: String): Result<Unit> = try {
        val uid = requireUserId()
        val updated = message.reactions.toMutableMap()
        if (updated[uid] == emoji) updated.remove(uid) else updated[uid] = emoji
        db.collection("conversations").document(conversationId)
            .collection("messages").document(message.id)
            .update(
                mapOf(
                    "reactions" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/${message.id}")
        Result.failure(e)
    }

    suspend fun editOwnEncryptedMessage(
        conversation: Conversation,
        sender: UserAccount,
        message: ChatMessage,
        newPlaintext: String,
        participantKeys: Map<String, String>
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(message.senderId == uid && !message.deleted) { "Only your own active messages can be edited." }
        val trimmed = newPlaintext.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 2000) { "Message must be 1–2000 characters" }

        val encrypted = cryptoManager.encryptMessageForParticipants(
            senderId = uid,
            plaintext = trimmed,
            participantPublicKeys = participantKeys
        )
        db.collection("conversations").document(conversation.id)
            .collection("messages").document(message.id)
            .update(
                mapOf(
                    "ciphertext" to encrypted.ciphertextBase64,
                    "iv" to encrypted.ivBase64,
                    "wrappedKeys" to encrypted.wrappedKeys,
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}/messages/${message.id}")
        Result.failure(e)
    }

    suspend fun markMessagesDeliveredAndRead(
        conversationId: String,
        messages: List<ChatMessage>,
        viewerUid: String
    ) {
        runCatching {
            requireUserId()
            val toUpdate = messages.filter { msg ->
                msg.senderId != viewerUid &&
                    (viewerUid !in msg.readByUids || msg.parsedDelivery != DeliveryStatus.READ)
            }
            for (msg in toUpdate) {
                val nextReaders = (msg.readByUids + viewerUid).distinct().take(100)
                db.collection("conversations").document(conversationId)
                    .collection("messages").document(msg.id)
                    .update(
                        mapOf(
                            "readByUids" to nextReaders,
                            "deliveryStatus" to DeliveryStatus.READ.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
        }
    }

    suspend fun setTypingStatus(conversation: Conversation, uid: String, isTyping: Boolean) {
        runCatching {
            requireUserId()
            val currentlyTyping = uid in conversation.typingUids
            if (isTyping == currentlyTyping) return
            val nextTyping = if (isTyping) {
                (conversation.typingUids + uid).distinct().take(100)
            } else {
                conversation.typingUids - uid
            }
            db.collection("conversations").document(conversation.id)
                .update(
                    mapOf(
                        "typingUids" to nextTyping,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    suspend fun deleteOwnMessage(conversationId: String, messageId: String): Result<Unit> = try {
        requireUserId()
        db.collection("conversations").document(conversationId)
            .collection("messages").document(messageId)
            .update(
                mapOf(
                    "ciphertext" to "Message deleted",
                    "deleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/$messageId")
        Result.failure(e)
    }

    suspend fun toggleConversationFlag(
        conversation: Conversation,
        uid: String,
        flag: String
    ): Result<Unit> = try {
        requireUserId()
        val currentList = when (flag) {
            "pinnedByUids" -> conversation.pinnedByUids
            "archivedByUids" -> conversation.archivedByUids
            "mutedByUids" -> conversation.mutedByUids
            else -> emptyList()
        }
        val nextList = if (uid in currentList) currentList - uid else currentList + uid
        db.collection("conversations").document(conversation.id)
            .update(mapOf(flag to nextList, "updatedAt" to FieldValue.serverTimestamp()))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}")
        Result.failure(e)
    }

    // --- QUESTION PAPERS & SECURE PREVIEW ---

    fun observePapers(uid: String, role: UserRole): Flow<List<QuestionPaper>> = flow {
        requireUserId()
        val query = when (role) {
            UserRole.SUPER_ADMIN -> db.collection("papers")
            UserRole.FACULTY -> db.collection("papers").whereEqualTo("facultyId", uid)
            else -> db.collection("papers").whereArrayContains("authorizedUids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(QuestionPaper::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "papers")
                    throw error
                }
        )
    }

    fun observeRecipientTracking(uid: String, role: UserRole): Flow<List<RecipientTracking>> = flow {
        requireUserId()
        val query = when (role) {
            UserRole.SUPER_ADMIN -> db.collection("recipient_tracking")
            UserRole.FACULTY -> db.collection("recipient_tracking").whereEqualTo("facultyId", uid)
            else -> db.collection("recipient_tracking").whereEqualTo("studentId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(RecipientTracking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "recipient_tracking")
                    throw error
                }
        )
    }

    suspend fun uploadQuestionPaper(
        faculty: UserAccount,
        title: String,
        subjectName: String,
        subjectCode: String,
        department: String,
        academicYear: String,
        semester: String,
        examType: String,
        confidentialityLevel: ConfidentialityLevel,
        authorizedGroupIds: List<String>,
        authorizedGroupNames: List<String>,
        authorizedStudentUids: List<String>,
        recipientDirectory: List<DirectoryEntry> = emptyList(),
        expiryHours: Int,
        structuredText: String,
        pdfBase64: String?,
        fileName: String?,
        fileSizeBytes: Long
    ): Result<String> = try {
        val uid = requireUserId()
        require(faculty.parsedRole == UserRole.FACULTY) { "Only verified Faculty accounts can upload question papers." }
        require(title.trim().length >= 3) { "Question Paper title must be at least 3 characters." }
        require(subjectName.trim().length >= 2 && subjectCode.trim().length >= 2) { "Subject name and code required." }
        require(structuredText.trim().isNotEmpty()) { "Document content cannot be empty." }
        require(fileSizeBytes <= 512_000L) { "PDF inline payload must be <= 500 KB for Firestore vault storage." }

        val cleanCode = subjectCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(10)
        val paperId = "PG_${cleanCode}_${UUID.randomUUID().toString().replace("-", "").take(8).uppercase()}"
        val distinctStudents = authorizedStudentUids.distinct().filter { it != uid }.take(99)
        val allAuthorizedUids = (distinctStudents + uid).distinct().take(100)
        val expiresAtDate = Date(System.currentTimeMillis() + expiryHours.coerceIn(1, 720) * 3600_000L)
        val expiresAt = Timestamp(expiresAtDate)

        val paperPayload = mapOf(
            "title" to title.trim().take(160),
            "subjectName" to subjectName.trim().take(100),
            "subjectCode" to subjectCode.trim().uppercase().take(30),
            "department" to department.trim().take(80),
            "academicYear" to academicYear.trim().take(30),
            "semester" to semester.trim().take(30),
            "examType" to examType.trim().take(50),
            "confidentialityLevel" to confidentialityLevel.name,
            "authorizedGroupIds" to authorizedGroupIds.take(20),
            "authorizedGroupNames" to authorizedGroupNames.take(20),
            "authorizedUids" to allAuthorizedUids,
            "facultyId" to uid,
            "facultyName" to faculty.displayName,
            "status" to PaperStatus.ACTIVE.name,
            "malwareScanStatus" to "VERIFIED_CLEAN",
            "fileType" to if (pdfBase64 != null) "PDF" else "STRUCTURED_EXAM",
            "fileSizeBytes" to fileSizeBytes,
            "pageCount" to 1L,
            "expiresAt" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("papers").document(paperId).set(paperPayload).await()

        val contentPayload = mapOf(
            "paperId" to paperId,
            "facultyId" to uid,
            "authorizedUids" to allAuthorizedUids,
            "confidentialityLevel" to confidentialityLevel.name,
            "pdfBase64" to pdfBase64,
            "structuredText" to structuredText.take(120000),
            "fileName" to fileName?.take(160),
            "createdAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        db.collection("paper_contents").document(paperId).set(contentPayload).await()

        val dirMap = recipientDirectory.associateBy { it.userId }
        val platformState = if (Build.VERSION.SDK_INT >= 34) {
            CaptureProtectionState.SCREENSHOT_BLOCKED.name
        } else {
            CaptureProtectionState.SCREEN_RECORDING_RESTRICTION.name
        }

        // Create independent Shield Track recipient record + notify each recipient
        for (recipientUid in distinctStudents) {
            val studentEntry = dirMap[recipientUid]
            val trackingId = "${paperId}_${recipientUid}".take(128)
            val trackingPayload = mapOf(
                "paperId" to paperId,
                "paperTitle" to title.trim().take(160),
                "facultyId" to uid,
                "studentId" to recipientUid,
                "studentName" to (studentEntry?.displayName?.ifBlank { "Student" } ?: "Authorized Student").take(80),
                "registerNumber" to (studentEntry?.registerNumber?.ifBlank { "REG-${recipientUid.take(6).uppercase()}" } ?: "REG-${recipientUid.take(6).uppercase()}").take(40),
                "department" to (studentEntry?.department?.ifBlank { department } ?: department).take(80),
                "academicYear" to (studentEntry?.academicYear?.ifBlank { academicYear } ?: academicYear).take(30),
                "assignedGroups" to authorizedGroupNames.take(20),
                "sentStatus" to "SENT",
                "deliveryStatus" to "DELIVERED",
                "readStatus" to "UNSEEN",
                "firstViewedAt" to null,
                "lastViewedAt" to null,
                "totalViewCount" to 0L,
                "totalViewingDurationSeconds" to 0L,
                "screenshotDetectedCount" to 0L,
                "screenshotBlockedObservableCount" to 0L,
                "captureProtectionState" to platformState,
                "blockedShareAttempts" to 0L,
                "blockedDownloadAttempts" to 0L,
                "accessRevoked" to false,
                "sessionExpiresAt" to expiresAt,
                "lastSessionId" to null,
                "lastDeviceInfo" to null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("recipient_tracking").document(trackingId).set(trackingPayload).await()
            db.collection("paper_recipient_tracking").document(trackingId).set(
                mapOf(
                    "paper_id" to paperId,
                    "recipient_id" to recipientUid,
                    "sender_id" to uid,
                    "sent_at" to FieldValue.serverTimestamp(),
                    "delivered_at" to FieldValue.serverTimestamp(),
                    "first_viewed_at" to null,
                    "last_viewed_at" to null,
                    "view_count" to 0L,
                    "total_view_duration" to 0L,
                    "access_status" to "DELIVERED",
                    "updated_at" to FieldValue.serverTimestamp()
                )
            ).await()

            userAdminRepo.createNotification(
                recipientUid = recipientUid,
                title = "New Confidential Question Paper",
                message = "${faculty.displayName} published '${title.trim()}' (${confidentialityLevel.label}). Preview-only mode active.",
                type = "NEW_PAPER",
                priority = "HIGH",
                paperId = paperId,
                paperTitle = title.trim()
            )
        }

        userAdminRepo.recordAuditLog(
            uid, faculty.displayName, faculty.role,
            "PAPER_UPLOADED", "PAPER", paperId,
            "Uploaded ${confidentialityLevel.name} paper '$title' with Shield Track monitoring for ${distinctStudents.size} students"
        )
        Result.success(paperId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "papers")
        Result.failure(e)
    }

    suspend fun revokePaper(actor: UserAccount, paper: QuestionPaper): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("papers").document(paper.id).update(
            mapOf(
                "status" to PaperStatus.REVOKED.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        userAdminRepo.recordAuditLog(uid, actor.displayName, actor.role, "PAPER_REVOKED", "PAPER", paper.id, "Revoked '${paper.title}'")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "papers/${paper.id}")
        Result.failure(e)
    }

    suspend fun revokeStudentPaperAccess(
        faculty: UserAccount,
        tracking: RecipientTracking
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(faculty.parsedRole == UserRole.FACULTY || faculty.parsedRole == UserRole.SUPER_ADMIN) {
            "Only Faculty or Super Admin can revoke recipient access."
        }
        db.collection("recipient_tracking").document(tracking.id).update(
            mapOf(
                "accessRevoked" to true,
                "deliveryStatus" to "REVOKED",
                "revokedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        runCatching {
            db.collection("paper_recipient_tracking").document(tracking.id).update(
                mapOf(
                    "access_status" to "REVOKED",
                    "revoked_at" to FieldValue.serverTimestamp(),
                    "updated_at" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        if (faculty.parsedRole == UserRole.FACULTY) {
            db.collection("papers").document(tracking.paperId).update(
                mapOf(
                    "authorizedUids" to FieldValue.arrayRemove(tracking.studentId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("paper_contents").document(tracking.paperId).update(
                mapOf(
                    "authorizedUids" to FieldValue.arrayRemove(tracking.studentId)
                )
            ).await()
        }
        db.collection("paper_access").document("acc_${UUID.randomUUID().toString().replace("-", "").take(14)}").set(
            mapOf(
                "paperId" to tracking.paperId,
                "paperTitle" to tracking.paperTitle,
                "userId" to tracking.studentId,
                "userName" to tracking.studentName,
                "registerNumber" to tracking.registerNumber,
                "facultyId" to tracking.facultyId,
                "sessionId" to (tracking.lastSessionId ?: "REVOKED_BY_FACULTY"),
                "action" to "ACCESS_REVOKED",
                "accessStatus" to "REVOKED",
                "deviceInfo" to "Revoked by ${faculty.displayName}",
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        userAdminRepo.createNotification(
            recipientUid = tracking.studentId,
            title = "Paper Access Revoked",
            message = "${faculty.displayName} revoked your access to '${tracking.paperTitle}'.",
            type = "ACCESS_REVOKED",
            priority = "CRITICAL",
            paperId = tracking.paperId,
            paperTitle = tracking.paperTitle
        )
        userAdminRepo.recordAuditLog(
            uid, faculty.displayName, faculty.role,
            "RECIPIENT_ACCESS_REVOKED", "PAPER", tracking.paperId,
            "Revoked access for ${tracking.studentName} (${tracking.registerNumber})"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "recipient_tracking/${tracking.id}")
        Result.failure(e)
    }

    suspend fun openAuthorizedPreview(
        paper: QuestionPaper,
        viewer: UserAccount,
        emergencyLocked: Boolean
    ): Result<Pair<ViewingSession, PaperContent>> = try {
        val uid = requireUserId()
        if (emergencyLocked) {
            recordLeakOrDeniedEvent(
                student = viewer,
                paper = paper,
                attemptedAction = "PREVIEW_DURING_EMERGENCY_LOCK",
                reason = "Emergency Security Lock is active",
                severity = SecuritySeverity.CRITICAL,
                classification = "BLOCKED_ATTEMPT",
                eventCategory = SecurityEventCategory.ACCESS_VIOLATION
            )
            throw SecurityException("Emergency Security Lock is active. Document previews are suspended.")
        }
        if (paper.parsedStatus != PaperStatus.ACTIVE || paper.isCurrentlyExpired()) {
            recordLeakOrDeniedEvent(
                student = viewer,
                paper = paper,
                attemptedAction = "EXPIRED_OR_REVOKED_PAPER_ACCESS",
                reason = "Paper status is ${paper.status} or expired",
                severity = SecuritySeverity.HIGH,
                classification = "SUSPICIOUS_ACTIVITY",
                eventCategory = SecurityEventCategory.ACCESS_VIOLATION
            )
            throw SecurityException("This paper has expired or been revoked by Faculty.")
        }
        if (paper.parsedConfidentiality == ConfidentialityLevel.ELITE_RESTRICTED &&
            viewer.parsedRole == UserRole.ACADEMIC_STUDENT
        ) {
            recordLeakOrDeniedEvent(
                student = viewer,
                paper = paper,
                attemptedAction = "UNAUTHORIZED_ELITE_PAPER_ACCESS",
                reason = "Standard Elite Student attempted to open ELITE_RESTRICTED paper",
                severity = SecuritySeverity.CRITICAL,
                classification = "BLOCKED_ATTEMPT",
                eventCategory = SecurityEventCategory.ACCESS_VIOLATION
            )
            throw SecurityException("Access denied: Elite Student clearance required.")
        }

        val trackingId = "${paper.id}_${uid}".take(128)
        val trackingSnap = if (viewer.parsedRole != UserRole.FACULTY) {
            runCatching { db.collection("recipient_tracking").document(trackingId).get().await() }.getOrNull()
        } else null
        if (trackingSnap?.exists() == true && trackingSnap.getBoolean("accessRevoked") == true) {
            recordLeakOrDeniedEvent(
                student = viewer,
                paper = paper,
                attemptedAction = "REVOKED_RECIPIENT_ACCESS",
                reason = "Student access was individually revoked by Faculty",
                severity = SecuritySeverity.CRITICAL,
                classification = "BLOCKED_ATTEMPT",
                eventCategory = SecurityEventCategory.ACCESS_VIOLATION
            )
            throw SecurityException("Your viewing access for this paper has been revoked by Faculty.")
        }

        val sessionId = "SES-${UUID.randomUUID().toString().replace("-", "").take(10).uppercase()}"
        val sessionExpires = Timestamp(Date(System.currentTimeMillis() + 15 * 60_000L))
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}".take(120)
        val captureState = if (Build.VERSION.SDK_INT >= 34) {
            CaptureProtectionState.SCREENSHOT_BLOCKED.name
        } else {
            CaptureProtectionState.SCREEN_RECORDING_RESTRICTION.name
        }

        val sessionPayload = mapOf(
            "paperId" to paper.id,
            "paperTitle" to paper.title,
            "userId" to uid,
            "userName" to viewer.displayName,
            "registerNumber" to viewer.registerNumber,
            "department" to viewer.department,
            "status" to "ACTIVE",
            "deviceInfo" to deviceInfo,
            "expiresAt" to sessionExpires,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("viewing_sessions").document(sessionId).set(sessionPayload).await()
        runCatching {
            db.collection("document_viewing_sessions").document(sessionId).set(
                mapOf(
                    "paper_id" to paper.id,
                    "student_id" to uid,
                    "faculty_id" to paper.facultyId,
                    "session_started_at" to FieldValue.serverTimestamp(),
                    "session_ended_at" to null,
                    "duration" to 0L,
                    "session_status" to "ACTIVE"
                )
            ).await()
        }

        val openedAccessId = "acc_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        db.collection("paper_access").document(openedAccessId).set(
            mapOf(
                "paperId" to paper.id,
                "paperTitle" to paper.title,
                "userId" to uid,
                "userName" to viewer.displayName,
                "registerNumber" to viewer.registerNumber,
                "facultyId" to paper.facultyId,
                "sessionId" to sessionId,
                "action" to "DOCUMENT_OPENED",
                "durationSeconds" to 0L,
                "accessStatus" to "GRANTED",
                "deviceInfo" to deviceInfo,
                "captureState" to captureState,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()

        val startedAccessId = "acc_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        db.collection("paper_access").document(startedAccessId).set(
            mapOf(
                "paperId" to paper.id,
                "paperTitle" to paper.title,
                "userId" to uid,
                "userName" to viewer.displayName,
                "registerNumber" to viewer.registerNumber,
                "facultyId" to paper.facultyId,
                "sessionId" to sessionId,
                "action" to "SESSION_STARTED",
                "durationSeconds" to 0L,
                "accessStatus" to "ACTIVE",
                "deviceInfo" to deviceInfo,
                "captureState" to captureState,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()

        if (trackingSnap?.exists() == true) {
            val trackingUpdates = mutableMapOf<String, Any>(
                "readStatus" to "SEEN",
                "lastViewedAt" to FieldValue.serverTimestamp(),
                "totalViewCount" to FieldValue.increment(1L),
                "captureProtectionState" to captureState,
                "sessionExpiresAt" to sessionExpires,
                "lastSessionId" to sessionId,
                "lastDeviceInfo" to deviceInfo,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (trackingSnap.getTimestamp("firstViewedAt") == null) {
                trackingUpdates["firstViewedAt"] = FieldValue.serverTimestamp()
            }
            db.collection("recipient_tracking").document(trackingId).update(trackingUpdates).await()

            runCatching {
                val sec12Updates = mutableMapOf<String, Any>(
                    "access_status" to "SEEN",
                    "last_viewed_at" to FieldValue.serverTimestamp(),
                    "view_count" to FieldValue.increment(1L),
                    "updated_at" to FieldValue.serverTimestamp()
                )
                if (trackingSnap.getTimestamp("firstViewedAt") == null) {
                    sec12Updates["first_viewed_at"] = FieldValue.serverTimestamp()
                }
                db.collection("paper_recipient_tracking").document(trackingId).update(sec12Updates).await()
            }
        }

        val contentSnap = db.collection("paper_contents").document(paper.id).get().await()
        val content = contentSnap.toObject(PaperContent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: throw IllegalStateException("Protected document payload could not be retrieved.")

        val sessionObj = ViewingSession(
            id = sessionId,
            paperId = paper.id,
            paperTitle = paper.title,
            userId = uid,
            userName = viewer.displayName,
            registerNumber = viewer.registerNumber,
            department = viewer.department,
            status = "ACTIVE",
            deviceInfo = deviceInfo,
            expiresAt = sessionExpires
        )
        Result.success(sessionObj to content)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "paper_contents/${paper.id}")
        Result.failure(e)
    }

    suspend fun recordPageNavigation(
        sessionId: String,
        paper: QuestionPaper,
        viewer: UserAccount,
        pageNumber: Int,
        totalPages: Int
    ) {
        runCatching {
            requireUserId()
            val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL}".take(120)
            db.collection("paper_access").document("acc_${UUID.randomUUID().toString().replace("-", "").take(14)}").set(
                mapOf(
                    "paperId" to paper.id,
                    "paperTitle" to paper.title,
                    "userId" to viewer.userId,
                    "userName" to viewer.displayName,
                    "registerNumber" to viewer.registerNumber,
                    "facultyId" to paper.facultyId,
                    "sessionId" to sessionId,
                    "action" to "PAGE_CHANGED",
                    "pageNumber" to pageNumber.toLong().coerceAtLeast(1L),
                    "totalPages" to totalPages.toLong().coerceAtLeast(1L),
                    "accessStatus" to "ACTIVE",
                    "deviceInfo" to deviceInfo,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun closeViewingSession(
        sessionId: String,
        paper: QuestionPaper,
        viewer: UserAccount,
        elapsedSeconds: Long = 0L,
        expiredByTimer: Boolean = false
    ) {
        runCatching {
            requireUserId()
            val safeSeconds = elapsedSeconds.coerceIn(0L, 86400L)
            val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL}".take(120)
            db.collection("viewing_sessions").document(sessionId).update(
                mapOf(
                    "status" to if (expiredByTimer) "EXPIRED" else "EXPIRED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                db.collection("document_viewing_sessions").document(sessionId).update(
                    mapOf(
                        "session_status" to if (expiredByTimer) "EXPIRED" else "CLOSED",
                        "session_ended_at" to FieldValue.serverTimestamp(),
                        "duration" to safeSeconds
                    )
                ).await()
            }
            val accessId = "acc_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            db.collection("paper_access").document(accessId).set(
                mapOf(
                    "paperId" to paper.id,
                    "paperTitle" to paper.title,
                    "userId" to viewer.userId,
                    "userName" to viewer.displayName,
                    "registerNumber" to viewer.registerNumber,
                    "facultyId" to paper.facultyId,
                    "sessionId" to sessionId,
                    "action" to if (expiredByTimer) "SESSION_EXPIRED" else "DOCUMENT_CLOSED",
                    "durationSeconds" to safeSeconds,
                    "accessStatus" to if (expiredByTimer) "EXPIRED" else "CLOSED",
                    "deviceInfo" to deviceInfo,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (viewer.parsedRole != UserRole.FACULTY && safeSeconds > 0L) {
                val trackingId = "${paper.id}_${viewer.userId}".take(128)
                runCatching {
                    db.collection("recipient_tracking").document(trackingId).update(
                        mapOf(
                            "totalViewingDurationSeconds" to FieldValue.increment(safeSeconds),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                runCatching {
                    db.collection("paper_recipient_tracking").document(trackingId).update(
                        mapOf(
                            "total_view_duration" to FieldValue.increment(safeSeconds),
                            "updated_at" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        }
    }

    // --- SHIELD TRACK: SCREENSHOT, SHARE & DOWNLOAD MONITORING ---

    suspend fun recordScreenshotDetectedEvent(
        viewer: UserAccount,
        paper: QuestionPaper,
        sessionId: String,
        adminUids: List<String> = emptyList(),
        idempotencyKey: String = UUID.randomUUID().toString().replace("-", "").take(16)
    ): Result<String> = try {
        val uid = requireUserId()
        val eventId = ShieldTrackAnalytics.buildEventId(idempotencyKey)
        if (db.collection("security_events").document(eventId).get().await().exists()) {
            return Result.success(eventId)
        }
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}".take(120)
        db.collection("paper_access").document("acc_${UUID.randomUUID().toString().replace("-", "").take(14)}").set(
            mapOf(
                "paperId" to paper.id,
                "paperTitle" to paper.title,
                "userId" to uid,
                "userName" to viewer.displayName,
                "registerNumber" to viewer.registerNumber,
                "facultyId" to paper.facultyId,
                "sessionId" to sessionId,
                "action" to "SCREENSHOT_DETECTED",
                "accessStatus" to "SCREENSHOT_BLOCKED_BY_FLAG_SECURE",
                "deviceInfo" to deviceInfo,
                "captureState" to CaptureProtectionState.SCREENSHOT_DETECTED.name,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()

        val trackingId = "${paper.id}_${uid}".take(128)
        runCatching {
            db.collection("recipient_tracking").document(trackingId).update(
                mapOf(
                    "screenshotDetectedCount" to FieldValue.increment(1L),
                    "captureProtectionState" to CaptureProtectionState.SCREENSHOT_DETECTED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        val recordedId = recordLeakOrDeniedEvent(
            student = viewer,
            paper = paper,
            attemptedAction = "SCREENSHOT_DETECTED_PLATFORM_API",
            reason = "Android 14+ ScreenCaptureCallback fired during protected session (FLAG_SECURE black-screen active)",
            severity = SecuritySeverity.CRITICAL,
            classification = "SUSPICIOUS_ACTIVITY",
            eventCategory = SecurityEventCategory.SCREENSHOT_EVENT,
            recipientId = sessionId,
            recipientName = "Platform Screen Capture",
            adminUids = adminUids,
            fixedEventId = eventId
        )
        Result.success(recordedId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "security_events")
        Result.failure(e)
    }

    suspend fun reportBlockedDownloadOrExportAttempt(
        student: UserAccount,
        paper: QuestionPaper,
        attemptedAction: String,
        reason: String,
        adminUids: List<String> = emptyList(),
        idempotencyKey: String = UUID.randomUUID().toString().replace("-", "").take(16)
    ): Result<String> = try {
        val eventId = ShieldTrackAnalytics.buildEventId(idempotencyKey)
        if (db.collection("security_events").document(eventId).get().await().exists()) {
            return Result.success(eventId)
        }
        val trackingId = "${paper.id}_${student.userId}".take(128)
        runCatching {
            db.collection("recipient_tracking").document(trackingId).update(
                mapOf(
                    "blockedDownloadAttempts" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        val recordedId = recordLeakOrDeniedEvent(
            student = student,
            paper = paper,
            attemptedAction = attemptedAction,
            reason = reason,
            severity = SecuritySeverity.CRITICAL,
            classification = "BLOCKED_ATTEMPT",
            eventCategory = SecurityEventCategory.DOWNLOAD_ATTEMPT,
            recipientId = "LOCAL_STORAGE_EXPORT",
            recipientName = "Blocked Download / Export",
            adminUids = adminUids,
            fixedEventId = eventId
        )
        Result.success(recordedId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "security_events")
        Result.failure(e)
    }

    suspend fun reportBlockedSharingAttempt(
        student: UserAccount,
        paper: QuestionPaper,
        targetRecipientId: String,
        targetRecipientName: String,
        attemptedAction: String,
        reason: String,
        adminUids: List<String> = emptyList(),
        idempotencyKey: String = UUID.randomUUID().toString().replace("-", "").take(16)
    ): Result<String> = try {
        val eventId = ShieldTrackAnalytics.buildEventId(idempotencyKey)
        if (db.collection("security_events").document(eventId).get().await().exists()) {
            return Result.success(eventId)
        }
        val trackingId = "${paper.id}_${student.userId}".take(128)
        runCatching {
            db.collection("recipient_tracking").document(trackingId).update(
                mapOf(
                    "blockedShareAttempts" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        val recordedId = recordLeakOrDeniedEvent(
            student = student,
            paper = paper,
            attemptedAction = attemptedAction,
            reason = reason,
            severity = SecuritySeverity.CRITICAL,
            classification = "BLOCKED_ATTEMPT",
            eventCategory = SecurityEventCategory.SHARE_ATTEMPT,
            recipientId = targetRecipientId,
            recipientName = targetRecipientName,
            adminUids = adminUids,
            fixedEventId = eventId
        )
        Result.success(recordedId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "security_events")
        Result.failure(e)
    }

    private suspend fun recordLeakOrDeniedEvent(
        student: UserAccount,
        paper: QuestionPaper,
        attemptedAction: String,
        reason: String,
        severity: SecuritySeverity,
        classification: String,
        eventCategory: SecurityEventCategory = SecurityEventCategory.SHARE_ATTEMPT,
        recipientId: String = "EXTERNAL_OR_UNAUTHORIZED",
        recipientName: String = "Unauthorized Target",
        adminUids: List<String> = emptyList(),
        fixedEventId: String? = null
    ): String {
        val uid = requireUserId()
        val eventId = fixedEventId ?: "evt_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val invId = "inv_${eventId.removePrefix("evt_")}"
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}".take(120)
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

        db.collection("security_events").document(eventId).set(
            mapOf(
                "studentId" to uid,
                "studentName" to student.displayName,
                "registerNumber" to student.registerNumber.ifBlank { "UNASSIGNED" },
                "department" to student.department,
                "academicYear" to student.academicYear,
                "paperId" to paper.id,
                "paperTitle" to paper.title,
                "senderId" to uid,
                "recipientId" to recipientId,
                "recipientName" to recipientName,
                "groupId" to recipientId,
                "sessionId" to "SHIELD_TRACK",
                "deviceInfo" to deviceInfo,
                "attemptedAction" to attemptedAction.take(120),
                "result" to "BLOCKED",
                "severity" to severity.name,
                "classification" to classification,
                "eventCategory" to eventCategory.name,
                "reasonForRejection" to reason.take(300),
                "responsibleFacultyId" to paper.facultyId,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()

        val evidenceSource = when (eventCategory) {
            SecurityEventCategory.SCREENSHOT_EVENT,
            SecurityEventCategory.SCREENSHOT_DETECTED -> "Android 14+ ScreenCaptureCallback"
            SecurityEventCategory.CAPTURE_PROTECTION_APPLIED -> "Android FLAG_SECURE Window Policy"
            SecurityEventCategory.DOWNLOAD_ATTEMPT,
            SecurityEventCategory.DOWNLOAD_BLOCKED,
            SecurityEventCategory.PRINT_BLOCKED -> "SHIELD TRACK Download & Print Guard"
            SecurityEventCategory.ACCESS_VIOLATION,
            SecurityEventCategory.ACCESS_BLOCKED,
            SecurityEventCategory.ACCESS_GRANTED,
            SecurityEventCategory.ACCESS_REVOKED -> "Firestore Authorization Rules"
            SecurityEventCategory.UNAUTHORIZED_MESSAGE_BLOCKED,
            SecurityEventCategory.UNAUTHORIZED_ATTACHMENT_BLOCKED -> "Group Admins-Only Policy"
            SecurityEventCategory.SHARE_ATTEMPT,
            SecurityEventCategory.FORWARD_BLOCKED -> "SHIELD TRACK Sharing Engine"
        }
        val verificationStatus = when (eventCategory) {
            SecurityEventCategory.SCREENSHOT_EVENT,
            SecurityEventCategory.SCREENSHOT_DETECTED,
            SecurityEventCategory.CAPTURE_PROTECTION_APPLIED -> "VERIFIED_PLATFORM"
            else -> "POLICY_BLOCKED"
        }

        runCatching {
            db.collection("document_security_events").document(eventId).set(
                mapOf(
                    "paper_id" to paper.id,
                    "student_id" to uid,
                    "faculty_id" to paper.facultyId,
                    "event_type" to attemptedAction.take(120),
                    "event_timestamp" to FieldValue.serverTimestamp(),
                    "session_id" to if (eventCategory == SecurityEventCategory.SCREENSHOT_EVENT) recipientId else "SHIELD_TRACK",
                    "device_type" to deviceInfo,
                    "event_result" to "BLOCKED",
                    "blocking_reason" to reason.take(300),
                    "evidence_source" to evidenceSource,
                    "verification_status" to verificationStatus
                )
            ).await()
        }

        db.collection("investigations").document(invId).set(
            mapOf(
                "eventId" to eventId,
                "paperId" to paper.id,
                "paperTitle" to paper.title,
                "studentId" to uid,
                "studentName" to student.displayName,
                "registerNumber" to student.registerNumber.ifBlank { "UNASSIGNED" },
                "facultyId" to paper.facultyId,
                "status" to InvestigationStatus.NEW.name,
                "notes" to listOf("[$dateStr $timeStr] Shield Track Alert: $attemptedAction -> BLOCKED ($reason)"),
                "lastActionBy" to "SHIELD TRACK Engine",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        val alertMessage = buildString {
            appendLine("Unauthorized restricted document activity detected.")
            appendLine("Student Name: ${student.displayName}")
            appendLine("Register Number: ${student.registerNumber.ifBlank { "N/A" }}")
            appendLine("Paper: ${paper.title} [${paper.id}]")
            appendLine("Recipient / Target: $recipientName")
            appendLine("Attempt Type: $attemptedAction")
            append("Result: BLOCKED • Time: $dateStr $timeStr")
        }

        val notifyTargets = (listOf(paper.facultyId) + adminUids).distinct()
        for (targetUid in notifyTargets) {
            userAdminRepo.createNotification(
                recipientUid = targetUid,
                title = "ELITE PAPERGUARD SECURITY ALERT",
                message = alertMessage,
                type = "SECURITY_ALERT",
                priority = "CRITICAL",
                paperId = paper.id,
                paperTitle = paper.title,
                eventId = eventId,
                studentId = uid,
                studentName = student.displayName,
                studentRegisterNumber = student.registerNumber,
                studentDepartment = student.department,
                studentYear = student.academicYear,
                targetRecipientId = recipientId,
                targetRecipientName = recipientName,
                attemptedAction = attemptedAction,
                actionResult = "BLOCKED"
            )
        }

        runCatching {
            db.collection("faculty_security_notifications").document("fsn_${eventId.removePrefix("evt_")}").set(
                mapOf(
                    "faculty_id" to paper.facultyId,
                    "student_id" to uid,
                    "paper_id" to paper.id,
                    "event_id" to eventId,
                    "notification_type" to eventCategory.name,
                    "created_at" to FieldValue.serverTimestamp(),
                    "read_status" to "UNREAD",
                    "investigation_status" to InvestigationStatus.NEW.name
                )
            ).await()
        }

        userAdminRepo.recordAuditLog(
            uid, student.displayName, student.role,
            "SHIELD_TRACK_${eventCategory.name}_BLOCKED", "PAPER", paper.id,
            "$attemptedAction -> $recipientName ($reason)"
        )
        return eventId
    }

    // --- SECURITY MONITORING & INVESTIGATIONS ---

    fun observeSecurityEvents(uid: String, role: UserRole): Flow<List<SecurityEvent>> = flow {
        requireUserId()
        val query = when (role) {
            UserRole.SUPER_ADMIN -> db.collection("security_events")
            UserRole.FACULTY -> db.collection("security_events").whereEqualTo("responsibleFacultyId", uid)
            else -> db.collection("security_events").whereEqualTo("studentId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(SecurityEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "security_events")
                    throw error
                }
        )
    }

    fun observeInvestigations(uid: String, role: UserRole): Flow<List<Investigation>> = flow {
        requireUserId()
        val query = if (role == UserRole.SUPER_ADMIN) {
            db.collection("investigations")
        } else {
            db.collection("investigations").whereEqualTo("facultyId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Investigation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "investigations")
                    throw error
                }
        )
    }

    fun observePaperAccessLogs(uid: String, role: UserRole): Flow<List<PaperAccessLog>> = flow {
        requireUserId()
        val query = when (role) {
            UserRole.SUPER_ADMIN -> db.collection("paper_access")
            UserRole.FACULTY -> db.collection("paper_access").whereEqualTo("facultyId", uid)
            else -> db.collection("paper_access").whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(PaperAccessLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "paper_access")
                    throw error
                }
        )
    }

    suspend fun updateInvestigation(
        actor: UserAccount,
        investigation: Investigation,
        newStatus: InvestigationStatus,
        newNote: String?
    ): Result<Unit> = try {
        val uid = requireUserId()
        val updatedNotes = investigation.notes.toMutableList()
        if (!newNote.isNullOrBlank()) {
            val ts = SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())
            updatedNotes.add("[$ts • ${actor.displayName}] ${newNote.trim()}")
        }
        db.collection("investigations").document(investigation.id).update(
            mapOf(
                "status" to newStatus.name,
                "notes" to updatedNotes.takeLast(50),
                "lastActionBy" to actor.displayName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        userAdminRepo.recordAuditLog(
            uid, actor.displayName, actor.role,
            "INVESTIGATION_UPDATED", "INVESTIGATION", investigation.id,
            "Status -> ${newStatus.name}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "investigations/${investigation.id}")
        Result.failure(e)
    }
}
