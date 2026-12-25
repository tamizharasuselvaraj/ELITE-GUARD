package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val label: String) {
    SUPER_ADMIN("Owner"),
    FACULTY("Admin"),
    ELITE_STUDENT("Elite Student"),
    ACADEMIC_STUDENT("Elite Student");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: ACADEMIC_STUDENT
    }
}

object OwnerConfig {
    const val PRIMARY_OWNER_EMAIL = "tamizharasuselvaraj08@gmail.com"
    // Retained temporarily ONLY during ownership transfer verification.
    // Remove after confirming new owner sign-in and Firebase/GCP IAM transfer.
    const val TRANSITION_PREVIOUS_OWNER_EMAIL = "pungudiselvam@gmail.com"

    fun isPrimaryOwnerEmail(email: String?): Boolean =
        email.equals(PRIMARY_OWNER_EMAIL, ignoreCase = true)

    fun isAuthorizedOwnerEmail(email: String?): Boolean =
        isPrimaryOwnerEmail(email) || email.equals(TRANSITION_PREVIOUS_OWNER_EMAIL, ignoreCase = true)
}

object InstitutionalDepartments {
    const val CSE = "Computer Science and Engineering (CSE)"
    const val EEE = "Electrical and Electronics Engineering (EEE)"
    const val ECE = "Electronics and Communication Engineering (ECE)"
    const val AI_DS = "Artificial Intelligence and Data Science (AI & DS)"
    const val AI_ME = "Artificial Intelligence and Mechine learning (AI & ME)"
    const val IT = "Information Technology (IT)"
    const val ME = "Mechanical Engineering (ME)"

    val STANDARD_DEPARTMENTS: List<Pair<String, String>> = listOf(
        CSE to "CSE",
        EEE to "EEE",
        ECE to "ECE",
        AI_DS to "AIDS",
        AI_ME to "AIME",
        IT to "IT",
        ME to "ME"
    )

    val STANDARD_NAMES: List<String> = STANDARD_DEPARTMENTS.map { it.first }

    fun deduplicate(rawDepartments: List<Department>): List<Department> {
        val seenNames = mutableSetOf<String>()
        return rawDepartments.filter { dept ->
            val key = dept.name.trim().lowercase()
            if (key.isEmpty() || !seenNames.add(key)) false else true
        }
    }

    fun mergedDisplayList(rawDepartments: List<Department>): List<Department> {
        val standardByKey = STANDARD_DEPARTMENTS.associateBy { it.first.lowercase() }
        val byKey = linkedMapOf<String, Department>()
        STANDARD_DEPARTMENTS.forEach { (name, code) ->
            val id = "dept_${code.lowercase()}"
            byKey[name.lowercase()] = Department(id = id, name = name, code = code, active = true)
        }
        rawDepartments.forEach { dept ->
            val key = dept.name.trim().lowercase()
            if (key.isNotEmpty() && standardByKey.containsKey(key)) {
                byKey[key] = dept
            }
        }
        return byKey.values.toList()
    }
}

enum class AccountStatus(val label: String) {
    PENDING("Pending Approval"),
    ACTIVE("Active"),
    SUSPENDED("Suspended");

    companion object {
        fun fromRaw(raw: String?): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class GroupCategory(val label: String) {
    ELITE_STUDENTS("Elite Students"),
    FACULTY("Faculty"),
    DEPARTMENT("Department"),
    SUBJECT("Subject"),
    ANNOUNCEMENTS("Official Announcements"),
    PROJECT("Project Group");

    companion object {
        fun fromRaw(raw: String?): GroupCategory =
            entries.firstOrNull { it.name == raw } ?: DEPARTMENT
    }
}

enum class SharingPermission(val label: String, val shortLabel: String, val restrictionBanner: String) {
    OWNER_ONLY(
        label = "Group Owner Only",
        shortLabel = "Owner Only",
        restrictionBanner = "Only the Group Owner can share messages, media, or files in this group."
    ),
    OWNER_AND_ADMINS(
        label = "Group Owner + Group Admins",
        shortLabel = "Owner + Admins",
        restrictionBanner = "Only Group Owner and Admins can share information in this group."
    ),
    ALL_MEMBERS(
        label = "All Members",
        shortLabel = "All Members",
        restrictionBanner = ""
    );

    companion object {
        fun fromRaw(raw: String?, legacyAdminOnly: Boolean = false): SharingPermission =
            entries.firstOrNull { it.name == raw }
                ?: if (legacyAdminOnly) OWNER_AND_ADMINS else ALL_MEMBERS
    }
}

enum class ConfidentialityLevel(val label: String) {
    PUBLIC("Public"),
    INTERNAL("Internal"),
    CONFIDENTIAL("Confidential"),
    ELITE_RESTRICTED("Elite Restricted");

    companion object {
        fun fromRaw(raw: String?): ConfidentialityLevel =
            entries.firstOrNull { it.name == raw } ?: ELITE_RESTRICTED
    }
}

enum class PaperStatus(val label: String) {
    ACTIVE("Active"),
    REVOKED("Revoked"),
    EXPIRED("Expired");

    companion object {
        fun fromRaw(raw: String?): PaperStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class MessageType {
    E2EE_TEXT,
    TEXT,
    VOICE_NOTE,
    IMAGE_ATTACHMENT,
    DOC_ATTACHMENT,
    PAPER_CARD;

    companion object {
        fun fromRaw(raw: String?): MessageType =
            entries.firstOrNull { it.name == raw } ?: E2EE_TEXT
    }
}

enum class DeliveryStatus {
    SENT,
    DELIVERED,
    READ;

    companion object {
        fun fromRaw(raw: String?): DeliveryStatus =
            entries.firstOrNull { it.name == raw } ?: SENT
    }
}

enum class InvestigationStatus(val label: String) {
    NEW("New"),
    UNDER_REVIEW("Under Review"),
    INVESTIGATING("Investigating"),
    RESOLVED("Resolved"),
    FALSE_POSITIVE("False Positive"),
    ESCALATED_TO_ADMIN("Escalated to Admin");

    companion object {
        fun fromRaw(raw: String?): InvestigationStatus =
            entries.firstOrNull { it.name == raw } ?: NEW
    }
}

enum class SecuritySeverity(val label: String) {
    CRITICAL("Critical"),
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low");

    companion object {
        fun fromRaw(raw: String?): SecuritySeverity =
            entries.firstOrNull { it.name == raw } ?: HIGH
    }
}

enum class CaptureProtectionState(val label: String, val detail: String) {
    SCREENSHOT_BLOCKED(
        "Screenshot Blocked",
        "Platform prevented normal screen capture via FLAG_SECURE."
    ),
    SCREENSHOT_DETECTED(
        "Screenshot Detected",
        "Supported Android 14+ platform API reported a screenshot event."
    ),
    SCREEN_RECORDING_RESTRICTION(
        "Capture Restricted",
        "Protected surface is excluded from supported capture and casting mechanisms."
    ),
    UNKNOWN(
        "Unknown",
        "Platform does not expose screenshot-attempt callbacks on this OS version."
    );

    companion object {
        fun fromRaw(raw: String?): CaptureProtectionState =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

enum class SecurityEventCategory(val label: String) {
    SHARE_ATTEMPT("Share Attempt"),
    DOWNLOAD_ATTEMPT("Download Attempt"),
    SCREENSHOT_EVENT("Screenshot Event"),
    ACCESS_VIOLATION("Access Violation"),
    UNAUTHORIZED_MESSAGE_BLOCKED("Unauthorized Message Blocked"),
    UNAUTHORIZED_ATTACHMENT_BLOCKED("Unauthorized Attachment Blocked"),
    FORWARD_BLOCKED("Unauthorized Forwarding Blocked"),
    DOWNLOAD_BLOCKED("Unauthorized Download Blocked"),
    PRINT_BLOCKED("Unauthorized Print Blocked"),
    ACCESS_BLOCKED("Unauthorized Document Access Blocked"),
    SCREENSHOT_DETECTED("Supported Screenshot Event Detected"),
    CAPTURE_PROTECTION_APPLIED("Screen Capture Protection Applied"),
    ACCESS_GRANTED("Access Granted"),
    ACCESS_REVOKED("Access Revoked");

    companion object {
        fun fromRaw(raw: String?): SecurityEventCategory =
            entries.firstOrNull { it.name == raw } ?: SHARE_ATTEMPT
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val registerNumber: String = "",
    val department: String = "Computer Science",
    val academicYear: String = "III Year",
    val section: String = "A",
    val role: String = UserRole.ACADEMIC_STUDENT.name,
    val requestedRole: String = UserRole.ACADEMIC_STUDENT.name,
    val status: String = AccountStatus.PENDING.name,
    val publicKeyPem: String = "",
    val keyVersion: Long = 1L,
    val lastSeenText: String = "Online",
    val online: Boolean = true,
    val blockedUids: List<String> = emptyList(),
    val phoneE164: String = "",
    val phoneVerified: Boolean = false,
    val phoneVerifiedAt: Timestamp? = null,
    val designation: String = "",
    val avatarBase64: String = "",
    val profileEditAuthorizedUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val parsedRole: UserRole get() = UserRole.fromRaw(role)
    @get:Exclude val parsedStatus: AccountStatus get() = AccountStatus.fromRaw(status)
    @get:Exclude val isPrimaryOwnerAccount: Boolean
        get() = OwnerConfig.isAuthorizedOwnerEmail(email) && parsedRole == UserRole.SUPER_ADMIN

    @Exclude
    fun canEditProtectedProfile(actorUid: String, actorIsPrimaryOwner: Boolean): Boolean {
        if (isPrimaryOwnerAccount) {
            return actorIsPrimaryOwner || actorUid in profileEditAuthorizedUids
        }
        return actorUid == userId || actorIsPrimaryOwner
    }
}

@Keep
@IgnoreExtraProperties
data class DirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val registerNumber: String = "",
    val department: String = "",
    val academicYear: String = "",
    val designation: String = "",
    val avatarBase64: String = "",
    val role: String = UserRole.ACADEMIC_STUDENT.name,
    val status: String = AccountStatus.ACTIVE.name,
    val publicKeyPem: String = "",
    val online: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val parsedRole: UserRole get() = UserRole.fromRaw(role)
    @get:Exclude val parsedStatus: AccountStatus get() = AccountStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class Department(
    @DocumentId val id: String = "",
    val name: String = "",
    val code: String = "",
    val active: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CampusGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = GroupCategory.DEPARTMENT.name,
    val department: String = "",
    val adminUid: String = "",
    val groupOwnerId: String = "",
    val additionalAdminUids: List<String> = emptyList(),
    val groupAdminIds: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val blockedMemberUids: List<String> = emptyList(),
    val restrictedOnly: Boolean = false,
    val adminOnlyMessaging: Boolean = false,
    val sharingPermission: String = "",
    val archived: Boolean = false,
    val avatarBase64: String = "",
    val canManageMembers: Boolean = true,
    val canEditGroup: Boolean = true,
    val requireApproval: Boolean = true,
    val isPrivateInviteOnly: Boolean = true,
    val allowAttachments: Boolean = true,
    val allowDocumentSharing: Boolean = true,
    val restrictForwarding: Boolean = true,
    val mutedByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val parsedCategory: GroupCategory get() = GroupCategory.fromRaw(category)

    @get:Exclude val effectiveSharingPermission: SharingPermission
        get() = SharingPermission.fromRaw(sharingPermission, legacyAdminOnly = adminOnlyMessaging)

    @get:Exclude val ownerUid: String
        get() = adminUid.ifBlank { groupOwnerId }

    @get:Exclude val effectiveAdminUids: Set<String>
        get() = (additionalAdminUids + groupAdminIds).filter { it.isNotBlank() && it != ownerUid }.toSet()

    @Exclude
    fun isGroupOwner(uid: String): Boolean = uid.isNotBlank() && uid == ownerUid

    @Exclude
    fun isGroupAdmin(uid: String): Boolean = isGroupOwner(uid) || uid in effectiveAdminUids

    @Exclude
    fun canUserShare(uid: String): Boolean = when (effectiveSharingPermission) {
        SharingPermission.OWNER_ONLY -> isGroupOwner(uid)
        SharingPermission.OWNER_AND_ADMINS -> isGroupAdmin(uid)
        SharingPermission.ALL_MEMBERS -> uid in memberUids
    }
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val type: String = "DIRECT",
    val title: String = "",
    val groupId: String? = null,
    val participantUids: List<String> = emptyList(),
    val pinnedByUids: List<String> = emptyList(),
    val archivedByUids: List<String> = emptyList(),
    val mutedByUids: List<String> = emptyList(),
    val typingUids: List<String> = emptyList(),
    val lastMessagePreview: String = "",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = UserRole.ACADEMIC_STUDENT.name,
    val participantUids: List<String> = emptyList(),
    val messageType: String = MessageType.E2EE_TEXT.name,
    val ciphertext: String = "",
    val iv: String = "",
    val wrappedKeys: Map<String, String> = emptyMap(),
    val paperId: String? = null,
    val paperTitle: String? = null,
    val replyToMessageId: String? = null,
    val replyPreview: String? = null,
    val reactions: Map<String, String> = emptyMap(),
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val deliveryStatus: String = DeliveryStatus.SENT.name,
    val readByUids: List<String> = emptyList(),
    val mediaId: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val fileExtension: String? = null,
    val fileCategory: String? = null,
    val fileSizeBytes: Long = 0L,
    val audioDurationMs: Long = 0L,
    val allowDownload: Boolean = false,
    val forwardingRestricted: Boolean = true,
    val chunkCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val parsedType: MessageType get() = MessageType.fromRaw(messageType)
    @get:Exclude val parsedDelivery: DeliveryStatus get() = DeliveryStatus.fromRaw(deliveryStatus)
    @get:Exclude val hasAttachment: Boolean get() = !mediaId.isNullOrBlank()
    @get:Exclude val parsedMediaCategory: MediaCategory get() = MediaCategory.fromRaw(fileCategory)
}

@Keep
@IgnoreExtraProperties
data class QuestionPaper(
    @DocumentId val id: String = "",
    val title: String = "",
    val subjectName: String = "",
    val subjectCode: String = "",
    val department: String = "",
    val academicYear: String = "",
    val semester: String = "",
    val examType: String = "",
    val confidentialityLevel: String = ConfidentialityLevel.ELITE_RESTRICTED.name,
    val authorizedGroupIds: List<String> = emptyList(),
    val authorizedGroupNames: List<String> = emptyList(),
    val authorizedUids: List<String> = emptyList(),
    val facultyId: String = "",
    val facultyName: String = "",
    val status: String = PaperStatus.ACTIVE.name,
    val malwareScanStatus: String = "VERIFIED_CLEAN",
    val fileType: String = "PDF",
    val fileSizeBytes: Long = 0L,
    val pageCount: Long = 1L,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedConfidentiality: ConfidentialityLevel
        get() = ConfidentialityLevel.fromRaw(confidentialityLevel)
    @get:Exclude
    val parsedStatus: PaperStatus
        get() = PaperStatus.fromRaw(status)

    @Exclude
    fun isCurrentlyExpired(): Boolean {
        val exp = expiresAt ?: return false
        return exp.toDate().time <= System.currentTimeMillis()
    }
}

@Keep
@IgnoreExtraProperties
data class PaperContent(
    @DocumentId val id: String = "",
    val paperId: String = "",
    val facultyId: String = "",
    val authorizedUids: List<String> = emptyList(),
    val confidentialityLevel: String = ConfidentialityLevel.ELITE_RESTRICTED.name,
    val pdfBase64: String? = null,
    val structuredText: String = "",
    val fileName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ViewingSession(
    @DocumentId val id: String = "",
    val paperId: String = "",
    val paperTitle: String = "",
    val userId: String = "",
    val userName: String = "",
    val registerNumber: String = "",
    val department: String = "",
    val status: String = "ACTIVE",
    val deviceInfo: String = "",
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaperAccessLog(
    @DocumentId val id: String = "",
    val paperId: String = "",
    val paperTitle: String = "",
    val userId: String = "",
    val userName: String = "",
    val registerNumber: String = "",
    val facultyId: String = "",
    val sessionId: String = "",
    val action: String = "",
    val durationSeconds: Long = 0L,
    val pageNumber: Long? = null,
    val totalPages: Long? = null,
    val accessStatus: String = "GRANTED",
    val deviceInfo: String = "",
    val captureState: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RecipientTracking(
    @DocumentId val id: String = "",
    val paperId: String = "",
    val paperTitle: String = "",
    val facultyId: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val registerNumber: String = "",
    val department: String = "",
    val academicYear: String = "",
    val assignedGroups: List<String> = emptyList(),
    val sentStatus: String = "SENT",
    val deliveryStatus: String = "DELIVERED",
    val readStatus: String = "UNSEEN",
    val firstViewedAt: Timestamp? = null,
    val lastViewedAt: Timestamp? = null,
    val totalViewCount: Long = 0L,
    val totalViewingDurationSeconds: Long = 0L,
    val screenshotDetectedCount: Long = 0L,
    val screenshotBlockedObservableCount: Long = 0L,
    val captureProtectionState: String = CaptureProtectionState.SCREENSHOT_BLOCKED.name,
    val blockedShareAttempts: Long = 0L,
    val blockedDownloadAttempts: Long = 0L,
    val accessRevoked: Boolean = false,
    val revokedAt: Timestamp? = null,
    val sessionExpiresAt: Timestamp? = null,
    val lastSessionId: String? = null,
    val lastDeviceInfo: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val parsedCaptureState: CaptureProtectionState
        get() = CaptureProtectionState.fromRaw(captureProtectionState)
}

@Keep
@IgnoreExtraProperties
data class SecurityEvent(
    @DocumentId val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val registerNumber: String = "",
    val department: String = "",
    val academicYear: String = "",
    val paperId: String = "",
    val paperTitle: String = "",
    val senderId: String = "",
    val recipientId: String = "",
    val recipientName: String = "",
    val groupId: String = "",
    val sessionId: String = "",
    val deviceInfo: String = "",
    val attemptedAction: String = "",
    val result: String = "BLOCKED",
    val severity: String = SecuritySeverity.HIGH.name,
    val classification: String = "BLOCKED_ATTEMPT",
    val reasonForRejection: String = "",
    val responsibleFacultyId: String = "",
    val eventCategory: String = SecurityEventCategory.SHARE_ATTEMPT.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    @get:Exclude val parsedSeverity: SecuritySeverity get() = SecuritySeverity.fromRaw(severity)
    @get:Exclude val parsedCategory: SecurityEventCategory get() = SecurityEventCategory.fromRaw(eventCategory)
    @get:Exclude val evidenceSourceLabel: String
        get() = when (parsedCategory) {
            SecurityEventCategory.SCREENSHOT_EVENT,
            SecurityEventCategory.SCREENSHOT_DETECTED -> "Android 14+ ScreenCaptureCallback"
            SecurityEventCategory.CAPTURE_PROTECTION_APPLIED -> "Android WindowManager FLAG_SECURE"
            SecurityEventCategory.DOWNLOAD_ATTEMPT,
            SecurityEventCategory.DOWNLOAD_BLOCKED,
            SecurityEventCategory.PRINT_BLOCKED -> "ELITE GUARD Download & Print Guard"
            SecurityEventCategory.ACCESS_VIOLATION,
            SecurityEventCategory.ACCESS_BLOCKED,
            SecurityEventCategory.UNAUTHORIZED_MESSAGE_BLOCKED,
            SecurityEventCategory.UNAUTHORIZED_ATTACHMENT_BLOCKED -> "Firestore Authorization Rules"
            SecurityEventCategory.ACCESS_GRANTED,
            SecurityEventCategory.ACCESS_REVOKED -> "ELITE GUARD Access Control"
            SecurityEventCategory.SHARE_ATTEMPT,
            SecurityEventCategory.FORWARD_BLOCKED -> "ELITE GUARD Sharing Engine"
        }
    @get:Exclude val verificationStatusLabel: String
        get() = when (parsedCategory) {
            SecurityEventCategory.SCREENSHOT_EVENT,
            SecurityEventCategory.SCREENSHOT_DETECTED -> "VERIFIED_PLATFORM"
            SecurityEventCategory.CAPTURE_PROTECTION_APPLIED -> "PROTECTION_ACTIVE"
            SecurityEventCategory.ACCESS_GRANTED -> "AUTHORIZED"
            SecurityEventCategory.ACCESS_REVOKED -> "REVOKED"
            SecurityEventCategory.ACCESS_VIOLATION,
            SecurityEventCategory.ACCESS_BLOCKED,
            SecurityEventCategory.DOWNLOAD_ATTEMPT,
            SecurityEventCategory.DOWNLOAD_BLOCKED,
            SecurityEventCategory.PRINT_BLOCKED,
            SecurityEventCategory.SHARE_ATTEMPT,
            SecurityEventCategory.FORWARD_BLOCKED,
            SecurityEventCategory.UNAUTHORIZED_MESSAGE_BLOCKED,
            SecurityEventCategory.UNAUTHORIZED_ATTACHMENT_BLOCKED -> "POLICY_BLOCKED"
        }
}

data class DistributionReportSummary(
    val totalRecipients: Int,
    val deliveredCount: Int,
    val notDeliveredCount: Int,
    val seenCount: Int,
    val unseenCount: Int,
    val expiredCount: Int,
    val revokedCount: Int,
    val blockedShareCount: Int,
    val blockedDownloadCount: Int,
    val screenshotEventCount: Int,
    val confirmedAuthorizedCount: Int
)

object ShieldTrackAnalytics {
    fun buildEventId(idempotencyKey: String): String {
        val clean = idempotencyKey.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)
        return if (clean.isBlank()) "evt_default" else "evt_$clean"
    }

    fun classifyPlatformCapture(sdkInt: Int, screenshotDetectedCount: Long): CaptureProtectionState {
        return when {
            screenshotDetectedCount > 0L -> CaptureProtectionState.SCREENSHOT_DETECTED
            sdkInt >= 34 -> CaptureProtectionState.SCREENSHOT_BLOCKED
            sdkInt >= 24 -> CaptureProtectionState.SCREEN_RECORDING_RESTRICTION
            else -> CaptureProtectionState.UNKNOWN
        }
    }

    fun computeDistributionReport(
        trackings: List<RecipientTracking>,
        papersById: Map<String, QuestionPaper>,
        events: List<SecurityEvent>,
        nowMillis: Long = System.currentTimeMillis()
    ): DistributionReportSummary {
        val delivered = trackings.count { it.deliveryStatus == "DELIVERED" || it.deliveryStatus == "REVOKED" }
        val notDelivered = trackings.count { it.deliveryStatus == "PENDING" || it.sentStatus == "FAILED" }
        val seen = trackings.count { it.readStatus == "SEEN" }
        val unseen = trackings.size - seen
        val revoked = trackings.count { it.accessRevoked || papersById[it.paperId]?.parsedStatus == PaperStatus.REVOKED }
        val expired = trackings.count { tr ->
            val paper = papersById[tr.paperId]
            val paperExp = paper?.expiresAt?.toDate()?.time?.let { it <= nowMillis } == true
            val recExp = tr.sessionExpiresAt?.toDate()?.time?.let { it <= nowMillis } == true
            !tr.accessRevoked && (paperExp || recExp || paper?.parsedStatus == PaperStatus.EXPIRED)
        }
        val blockedShares = events.count {
            it.parsedCategory == SecurityEventCategory.SHARE_ATTEMPT ||
                it.parsedCategory == SecurityEventCategory.FORWARD_BLOCKED
        }
        val blockedDownloads = events.count {
            it.parsedCategory == SecurityEventCategory.DOWNLOAD_ATTEMPT ||
                it.parsedCategory == SecurityEventCategory.DOWNLOAD_BLOCKED ||
                it.parsedCategory == SecurityEventCategory.PRINT_BLOCKED
        }
        val screenshotEvents = trackings.sumOf { it.screenshotDetectedCount }.toInt()
        return DistributionReportSummary(
            totalRecipients = trackings.size,
            deliveredCount = delivered,
            notDeliveredCount = notDelivered,
            seenCount = seen,
            unseenCount = unseen,
            expiredCount = expired,
            revokedCount = revoked,
            blockedShareCount = blockedShares,
            blockedDownloadCount = blockedDownloads,
            screenshotEventCount = screenshotEvents,
            confirmedAuthorizedCount = trackings.count { !it.accessRevoked }
        )
    }
}

@Keep
@IgnoreExtraProperties
data class Investigation(
    @DocumentId val id: String = "",
    val eventId: String = "",
    val paperId: String = "",
    val paperTitle: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val registerNumber: String = "",
    val facultyId: String = "",
    val status: String = InvestigationStatus.NEW.name,
    val notes: List<String> = emptyList(),
    val lastActionBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val parsedStatus: InvestigationStatus get() = InvestigationStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val title: String = "",
    val message: String = "",
    val type: String = "GENERAL",
    val priority: String = "NORMAL",
    val paperId: String? = null,
    val paperTitle: String? = null,
    val eventId: String? = null,
    val studentId: String? = null,
    val studentName: String? = null,
    val studentRegisterNumber: String? = null,
    val studentDepartment: String? = null,
    val studentYear: String? = null,
    val targetRecipientId: String? = null,
    val targetRecipientName: String? = null,
    val attemptedAction: String? = null,
    val actionResult: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val osVersion: String = "",
    val active: Boolean = true,
    val revoked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemSettings(
    @DocumentId val id: String = "",
    val emergencyLockActive: Boolean = false,
    val emergencyLockReason: String = "",
    val activatedByUid: String = "",
    val activatedByName: String = "",
    val sessionTimeoutMinutes: Long = 15L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class InvitationStatus(val label: String) {
    PENDING("Pending"),
    ACCEPTED("Accepted"),
    REVOKED("Revoked"),
    EXPIRED("Expired");

    companion object {
        fun fromRaw(raw: String?): InvitationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class MembershipRequestStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): MembershipRequestStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

/**
 * Stored in `app_releases/latest`.
 * Holds the Owner-configured official APK download metadata and optional iOS distribution link.
 * Never store fake or unverified download links.
 */
@Keep
@IgnoreExtraProperties
data class AppRelease(
    @DocumentId val id: String = "",
    val appName: String = "ELITE GUARD",
    val versionName: String = "",
    val versionCode: Long = 1L,
    val apkDownloadUrl: String = "",
    val fileSizeLabel: String = "",
    val fileSizeBytes: Long = 0L,
    val releaseNotes: String = "",
    val sha256Checksum: String = "",
    val iosDistributionUrl: String = "",
    val iosVersionName: String = "",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val hasValidApkUrl: Boolean
        get() = apkDownloadUrl.startsWith("https://", ignoreCase = true) &&
            apkDownloadUrl.length > 10 &&
            !apkDownloadUrl.contains(" ")

    @get:Exclude val hasValidIosUrl: Boolean
        get() = iosDistributionUrl.startsWith("https://", ignoreCase = true) &&
            iosDistributionUrl.length > 10 &&
            !iosDistributionUrl.contains(" ")
}

/**
 * Stored in `group_invitations/{tokenHash}`.
 * Never stores raw unhashed invitation tokens or plain-text OTP codes.
 */
@Keep
@IgnoreExtraProperties
data class GroupInvitation(
    @DocumentId val id: String = "",
    val tokenHash: String = "",
    val tokenPrefix: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val invitedPhoneHash: String = "",
    val invitedPhoneMasked: String = "",
    val invitedContactName: String = "",
    val invitedByUid: String = "",
    val invitedByName: String = "",
    val status: String = InvitationStatus.PENDING.name,
    val maxUses: Long = 1L,
    val useCount: Long = 0L,
    val phoneRestricted: Boolean = true,
    val expiresAt: Timestamp? = null,
    val redeemedByUid: String? = null,
    val redeemedAt: Timestamp? = null,
    val revokedByUid: String? = null,
    val revokedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val parsedStatus: InvitationStatus
        get() = InvitationStatus.fromRaw(status)

    @get:Exclude val effectiveMaxUses: Long
        get() = maxUses.coerceAtLeast(1L)

    @get:Exclude val remainingUses: Long
        get() = (effectiveMaxUses - useCount.coerceAtLeast(0L)).coerceAtLeast(0L)

    @get:Exclude val isExhausted: Boolean
        get() = useCount >= effectiveMaxUses

    @Exclude
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAt ?: return false
        return exp.toDate().time <= nowMillis
    }

    @get:Exclude val effectiveStatus: InvitationStatus
        get() = when {
            parsedStatus == InvitationStatus.REVOKED -> InvitationStatus.REVOKED
            parsedStatus == InvitationStatus.ACCEPTED || isExhausted -> InvitationStatus.ACCEPTED
            parsedStatus == InvitationStatus.PENDING && isExpired() -> InvitationStatus.EXPIRED
            else -> parsedStatus
        }

    @Exclude
    fun canBeRedeemed(nowMillis: Long = System.currentTimeMillis()): Boolean =
        parsedStatus == InvitationStatus.PENDING && !isExpired(nowMillis) && !isExhausted
}

/**
 * Stored in `invitation_usages/{tokenHash}_{uid}`.
 * Immutable audit record proving a verified user redeemed a specific invitation once.
 */
@Keep
@IgnoreExtraProperties
data class InvitationUsage(
    @DocumentId val id: String = "",
    val invitationId: String = "",
    val tokenHash: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val userId: String = "",
    val userName: String = "",
    val phoneMasked: String = "",
    val platform: String = "ANDROID",
    @ServerTimestamp val usedAt: Timestamp? = null
)

/**
 * Stored in `group_members/{groupId}_{uid}`.
 * Invited users always receive normal MEMBER role permissions.
 */
@Keep
@IgnoreExtraProperties
data class GroupMembership(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val role: String = "MEMBER",
    val status: String = "APPROVED",
    val approvedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Stored in `membership_requests/{requestId}` when admin approval is enabled
 * or a verified invitee requests final admission into a private group.
 */
@Keep
@IgnoreExtraProperties
data class MembershipRequest(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val userId: String = "",
    val userName: String = "",
    val phoneMasked: String = "",
    val invitationId: String = "",
    val status: String = MembershipRequestStatus.PENDING.name,
    val reviewedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude val parsedStatus: MembershipRequestStatus
        get() = MembershipRequestStatus.fromRaw(status)
}

/**
 * In-memory only representation of a phone contact selected by the user.
 * Never bulk-uploaded to Firestore.
 */
data class PhoneContactEntry(
    val id: String,
    val displayName: String,
    val rawPhoneNumber: String,
    val normalizedPhoneE164: String,
    val phoneHash: String,
    val maskedPhone: String
)

data class MemberDashboardStats(
    val totalMembers: Int = 0,
    val pendingInvitations: Int = 0,
    val acceptedInvitations: Int = 0,
    val activeMembers: Int = 0,
    val blockedMembers: Int = 0,
    val myGroupsCount: Int = 0,
    val pendingRequests: Int = 0
)
