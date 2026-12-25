package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.provider.ContactsContract
import com.example.data.model.AppRelease
import com.example.data.model.CampusGroup
import com.example.data.model.GroupInvitation
import com.example.data.model.InvitationStatus
import com.example.data.model.InvitationUsage
import com.example.data.model.MembershipRequest
import com.example.data.model.MembershipRequestStatus
import com.example.data.model.PhoneContactEntry
import com.example.data.model.UserAccount
import com.example.data.security.InviteSecurityUtils
import com.google.firebase.FirebaseException
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.concurrent.TimeUnit

data class CreatedInvitationResult(
    val invitation: GroupInvitation,
    val rawToken: String,
    val inviteWebLink: String,
    val apkDownloadUrl: String = "",
    val iosDistributionUrl: String = "",
    val shareMessage: String
)

interface PhoneOtpCallback {
    fun onCodeSent(verificationId: String, resendToken: PhoneAuthProvider.ForceResendingToken)
    fun onAutoVerified(credential: PhoneAuthCredential)
    fun onFailed(message: String)
}

class ContactsInviteRepository(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore
) {
    private val lastInviteAttemptByAdmin = mutableMapOf<String, Long>()

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in first.")

    /**
     * Reads phone contacts strictly on-device after the user grants READ_CONTACTS.
     * Contacts are NEVER uploaded to Firestore automatically.
     */
    suspend fun loadLocalPhoneContacts(context: Context): Result<List<PhoneContactEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val results = linkedMapOf<String, PhoneContactEntry>()
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (cursor.moveToNext()) {
                        val rawNum = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                        val normalized = InviteSecurityUtils.normalizePhoneToE164(rawNum) ?: continue
                        if (results.containsKey(normalized)) continue
                        val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else normalized
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                        results[normalized] = PhoneContactEntry(
                            id = "${id}_$normalized",
                            displayName = name.ifBlank { normalized },
                            rawPhoneNumber = rawNum,
                            normalizedPhoneE164 = normalized,
                            phoneHash = InviteSecurityUtils.hashPhoneE164(normalized),
                            maskedPhone = InviteSecurityUtils.maskPhone(normalized)
                        )
                    }
                }
                Result.success(results.values.toList())
            } catch (e: SecurityException) {
                Result.failure(IllegalStateException("Contacts permission is required to import contacts."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun observeLatestAppRelease(): Flow<AppRelease?> = callbackFlow {
        val reg = db.collection("app_releases").document("latest")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                val rel = if (snap != null && snap.exists()) {
                    snap.toObject(AppRelease::class.java)?.copy(id = snap.id)
                } else {
                    null
                }
                trySend(rel)
            }
        awaitClose { reg.remove() }
    }

    suspend fun publishAppRelease(
        owner: UserAccount,
        versionName: String,
        versionCode: Long,
        apkDownloadUrl: String,
        fileSizeLabel: String,
        releaseNotes: String,
        sha256Checksum: String,
        iosDistributionUrl: String,
        iosVersionName: String
    ): Result<Unit> = try {
        val uid = requireUid()
        if (!owner.isPrimaryOwnerAccount) {
            return Result.failure(IllegalStateException("Only the primary OWNER can publish app releases."))
        }
        val cleanApkUrl = apkDownloadUrl.trim()
        if (cleanApkUrl.isNotEmpty() && !InviteSecurityUtils.isValidHttpsUrl(cleanApkUrl)) {
            return Result.failure(IllegalArgumentException("APK download URL must be a valid https:// link."))
        }
        val cleanIosUrl = iosDistributionUrl.trim()
        if (cleanIosUrl.isNotEmpty() && !InviteSecurityUtils.isValidHttpsUrl(cleanIosUrl)) {
            return Result.failure(IllegalArgumentException("iOS distribution URL must be a valid https:// link."))
        }
        val cleanVersion = versionName.trim().ifBlank { "1.0.0" }.take(40)
        val payload = mapOf(
            "appName" to "ELITE GUARD",
            "versionName" to cleanVersion,
            "versionCode" to versionCode.coerceAtLeast(1L),
            "apkDownloadUrl" to cleanApkUrl,
            "fileSizeLabel" to fileSizeLabel.trim().take(40),
            "releaseNotes" to releaseNotes.trim().take(1000),
            "sha256Checksum" to sha256Checksum.trim().take(128),
            "iosDistributionUrl" to cleanIosUrl,
            "iosVersionName" to iosVersionName.trim().take(40),
            "updatedByUid" to uid,
            "updatedByName" to owner.displayName.take(80),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("app_releases").document("latest").set(payload).await()
        recordAudit(
            actor = owner,
            action = "APP_RELEASE_PUBLISHED",
            targetType = "APP_RELEASE",
            targetId = "latest",
            details = "Published ELITE GUARD v$cleanVersion (code $versionCode)"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun observeInvitations(uid: String, isSuperAdmin: Boolean = false): Flow<List<GroupInvitation>> = callbackFlow {
        val query: Query = if (isSuperAdmin) {
            db.collection("group_invitations").limit(200)
        } else {
            db.collection("group_invitations")
                .whereEqualTo("invitedByUid", uid)
                .limit(100)
        }
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                close(err)
                return@addSnapshotListener
            }
            val list = snap?.documents
                ?.mapNotNull { it.toObject(GroupInvitation::class.java)?.copy(id = it.id) }
                ?.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeInvitationUsages(uid: String, isOwner: Boolean = false): Flow<List<InvitationUsage>> = callbackFlow {
        val query: Query = if (isOwner) {
            db.collection("invitation_usages").limit(200)
        } else {
            db.collection("invitation_usages")
                .whereEqualTo("userId", uid)
                .limit(50)
        }
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents
                ?.mapNotNull { it.toObject(InvitationUsage::class.java)?.copy(id = it.id) }
                ?.sortedByDescending { it.usedAt?.toDate()?.time ?: 0L }
                ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeMembershipRequests(uid: String, @Suppress("UNUSED_PARAMETER") isSuperAdmin: Boolean = false): Flow<List<MembershipRequest>> = callbackFlow {
        val query: Query = db.collection("membership_requests")
            .whereEqualTo("userId", uid)
            .limit(50)
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                close(err)
                return@addSnapshotListener
            }
            val list = snap?.documents
                ?.mapNotNull { it.toObject(MembershipRequest::class.java)?.copy(id = it.id) }
                ?.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    /**
     * Generates a cryptographically random invite token, stores ONLY its SHA-256 hash
     * in `group_invitations/{tokenHash}`, enforces duplicate prevention & cooldown,
     * logs an audit record, and dispatches a notification.
     */
    suspend fun createInvitation(
        admin: UserAccount,
        group: CampusGroup,
        contactName: String,
        rawPhone: String,
        expiryHours: Int = 72,
        maxUses: Int = 1,
        phoneRestricted: Boolean = true,
        apkDownloadUrl: String = "",
        iosDistributionUrl: String = ""
    ): Result<CreatedInvitationResult> = try {
        val uid = requireUid()
        if (!group.isGroupAdmin(uid) && !admin.isPrimaryOwnerAccount) {
            return Result.failure(IllegalStateException("Only the Group Owner or authorized Group Admins can generate invitations."))
        }
        val normalized = if (phoneRestricted) {
            InviteSecurityUtils.normalizePhoneToE164(rawPhone)
                ?: return Result.failure(IllegalArgumentException("Enter a valid phone number (e.g. +919876543210) or turn off phone restriction."))
        } else {
            InviteSecurityUtils.normalizePhoneToE164(rawPhone)
        }

        val nowMs = System.currentTimeMillis()
        val lastMs = lastInviteAttemptByAdmin[uid] ?: 0L
        if (InviteSecurityUtils.isWithinCooldown(lastMs, nowMs, cooldownMs = 1_500L)) {
            return Result.failure(IllegalStateException("Please wait a moment before sending another invitation."))
        }

        val phoneHash = if (phoneRestricted && normalized != null) {
            InviteSecurityUtils.hashPhoneE164(normalized)
        } else {
            InviteSecurityUtils.OPEN_LINK_PHONE_HASH
        }
        val masked = if (phoneRestricted && normalized != null) {
            InviteSecurityUtils.maskPhone(normalized)
        } else {
            "Any Verified Phone"
        }
        val cleanName = contactName.trim().ifBlank {
            if (phoneRestricted) masked else "${group.name} Link"
        }.take(80)
        val clampedMaxUses = maxUses.coerceIn(1, 500).toLong()

        // Check for duplicate active PENDING invitation for phone-restricted invites
        if (phoneRestricted) {
            val activeDuplicate = runCatching {
                val existingSnap = db.collection("group_invitations")
                    .whereEqualTo("invitedByUid", uid)
                    .whereEqualTo("groupId", group.id)
                    .whereEqualTo("invitedPhoneHash", phoneHash)
                    .whereEqualTo("status", InvitationStatus.PENDING.name)
                    .limit(5)
                    .get()
                    .await()
                existingSnap.documents
                    .mapNotNull { it.toObject(GroupInvitation::class.java) }
                    .firstOrNull { !it.isExpired(nowMs) && !it.isExhausted }
            }.getOrNull()

            if (activeDuplicate != null) {
                return Result.failure(
                    IllegalStateException("A pending invitation already exists for $cleanName ($masked) in ${group.name}.")
                )
            }
        }

        val rawToken = InviteSecurityUtils.generateInviteToken()
        val tokenHash = InviteSecurityUtils.sha256Hex(rawToken)
        val tokenPrefix = InviteSecurityUtils.tokenPrefix(rawToken)
        val expiresAt = Timestamp(Date(nowMs + expiryHours.coerceIn(1, 720) * 3_600_000L))

        val invitePayload = mapOf(
            "tokenHash" to tokenHash,
            "tokenPrefix" to tokenPrefix,
            "groupId" to group.id,
            "groupName" to group.name.take(100),
            "invitedPhoneHash" to phoneHash,
            "invitedPhoneMasked" to masked,
            "invitedContactName" to cleanName,
            "invitedByUid" to uid,
            "invitedByName" to admin.displayName.take(80),
            "status" to InvitationStatus.PENDING.name,
            "maxUses" to clampedMaxUses,
            "useCount" to 0L,
            "phoneRestricted" to phoneRestricted,
            "expiresAt" to expiresAt,
            "redeemedByUid" to null,
            "redeemedAt" to null,
            "revokedByUid" to null,
            "revokedAt" to null,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        db.collection("group_invitations").document(tokenHash).set(invitePayload).await()
        lastInviteAttemptByAdmin[uid] = nowMs

        // Persist cooldown marker for backend rate-limit awareness
        runCatching {
            db.collection("invite_rate_limits").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "lastInviteAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        val usageSummary = if (clampedMaxUses == 1L) "single-use" else "up to $clampedMaxUses uses"
        createNotification(
            recipientUid = uid,
            title = "Invitation Created",
            message = "Secure $usageSummary invite ($tokenPrefix) created for $cleanName ($masked) to join ${group.name}.",
            type = "INVITE_CREATED",
            priority = "NORMAL"
        )
        recordAudit(
            actor = admin,
            action = "INVITATION_CREATED",
            targetType = "GROUP_INVITATION",
            targetId = tokenHash,
            details = "Created $usageSummary invite for $cleanName ($masked) in ${group.name} (expires in ${expiryHours}h)"
        )

        val invitation = GroupInvitation(
            id = tokenHash,
            tokenHash = tokenHash,
            tokenPrefix = tokenPrefix,
            groupId = group.id,
            groupName = group.name,
            invitedPhoneHash = phoneHash,
            invitedPhoneMasked = masked,
            invitedContactName = cleanName,
            invitedByUid = uid,
            invitedByName = admin.displayName,
            status = InvitationStatus.PENDING.name,
            maxUses = clampedMaxUses,
            useCount = 0L,
            phoneRestricted = phoneRestricted,
            expiresAt = expiresAt
        )
        val link = InviteSecurityUtils.buildInviteWebLink(rawToken)
        val message = InviteSecurityUtils.buildInvitationMessageFromLink(
            inviteLink = link,
            apkDownloadUrl = apkDownloadUrl,
            iosDistributionUrl = iosDistributionUrl
        )
        Result.success(
            CreatedInvitationResult(
                invitation = invitation,
                rawToken = rawToken,
                inviteWebLink = link,
                apkDownloadUrl = apkDownloadUrl.trim(),
                iosDistributionUrl = iosDistributionUrl.trim(),
                shareMessage = message
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun revokeInvitation(admin: UserAccount, invitation: GroupInvitation): Result<Unit> = try {
        val uid = requireUid()
        db.collection("group_invitations").document(invitation.id).update(
            mapOf(
                "status" to InvitationStatus.REVOKED.name,
                "revokedByUid" to uid,
                "revokedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            recipientUid = uid,
            title = "Invitation Revoked",
            message = "Invitation ${invitation.tokenPrefix} for ${invitation.invitedContactName} (${invitation.groupName}) was revoked.",
            type = "INVITE_REVOKED",
            priority = "NORMAL"
        )
        recordAudit(
            actor = admin,
            action = "INVITATION_REVOKED",
            targetType = "GROUP_INVITATION",
            targetId = invitation.id,
            details = "Revoked invite ${invitation.tokenPrefix} for ${invitation.invitedPhoneMasked} in ${invitation.groupName}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun lookupInvitationByRawToken(rawToken: String): Result<GroupInvitation> = try {
        val clean = rawToken.trim()
        if (clean.length < 16) {
            return Result.failure(IllegalArgumentException("Invalid invitation link."))
        }
        val tokenHash = InviteSecurityUtils.sha256Hex(clean)
        val snap = db.collection("group_invitations").document(tokenHash).get().await()
        if (!snap.exists()) {
            return Result.failure(IllegalStateException("Invitation link not found or no longer valid."))
        }
        val inv = snap.toObject(GroupInvitation::class.java)?.copy(id = snap.id)
            ?: return Result.failure(IllegalStateException("Invitation data could not be read."))
        Result.success(inv)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Redeems a single-use invitation ONLY if:
     *  - Status is PENDING and not expired
     *  - Current user has verified their phone number via Firebase Phone Auth
     *  - SHA-256 hash of verified phone matches `invitedPhoneHash`
     *  - User is not blocked in the target group
     */
    suspend fun redeemInvitation(
        user: UserAccount,
        rawToken: String,
        verifiedPhoneE164: String,
        platform: String = "ANDROID"
    ): Result<String> = try {
        val uid = requireUid()
        val normalizedPhone = InviteSecurityUtils.normalizePhoneToE164(verifiedPhoneE164)
            ?: return Result.failure(IllegalArgumentException("Verified phone number is invalid."))

        val tokenHash = InviteSecurityUtils.sha256Hex(rawToken.trim())
        val inviteRef = db.collection("group_invitations").document(tokenHash)
        val inviteSnap = inviteRef.get().await()
        if (!inviteSnap.exists()) {
            return Result.failure(IllegalStateException("This invitation link is invalid."))
        }
        val inv = inviteSnap.toObject(GroupInvitation::class.java)?.copy(id = inviteSnap.id)
            ?: return Result.failure(IllegalStateException("Unable to read invitation."))

        if (inv.parsedStatus == InvitationStatus.REVOKED) {
            return Result.failure(IllegalStateException("This invitation has been revoked by an administrator."))
        }
        if (inv.parsedStatus == InvitationStatus.ACCEPTED || inv.isExhausted) {
            return Result.failure(IllegalStateException("This invitation link has reached its maximum number of uses."))
        }
        if (inv.isExpired()) {
            return Result.failure(IllegalStateException("This invitation link has expired."))
        }

        // Duplicate usage guard for same user on the same invitation
        val usageDocRef = db.collection("invitation_usages").document("${tokenHash}_$uid")
        val existingUsage = runCatching { usageDocRef.get().await() }.getOrNull()
        if (existingUsage?.exists() == true) {
            return Result.failure(IllegalStateException("You have already redeemed this invitation link."))
        }

        if (inv.phoneRestricted) {
            val phoneHash = InviteSecurityUtils.hashPhoneE164(normalizedPhone)
            if (inv.invitedPhoneHash != phoneHash) {
                return Result.failure(
                    IllegalStateException("This invitation was issued for a different phone number (${inv.invitedPhoneMasked}).")
                )
            }
        }

        val maskedPhone = InviteSecurityUtils.maskPhone(normalizedPhone)
        val hasTrackedUseCount = inviteSnap.contains("useCount")
        val nextUseCount = inv.useCount + 1L
        val nextStatus = if (nextUseCount >= inv.effectiveMaxUses) {
            InvitationStatus.ACCEPTED.name
        } else {
            InvitationStatus.PENDING.name
        }

        val inviteUpdate = if (hasTrackedUseCount) {
            mapOf(
                "status" to nextStatus,
                "useCount" to nextUseCount,
                "redeemedByUid" to uid,
                "redeemedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        } else {
            mapOf(
                "status" to InvitationStatus.ACCEPTED.name,
                "redeemedByUid" to uid,
                "redeemedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
        inviteRef.update(inviteUpdate).await()

        // Immutable usage record (prevents duplicate usage on multi-use links)
        usageDocRef.set(
            mapOf(
                "invitationId" to inv.id,
                "tokenHash" to inv.id,
                "groupId" to inv.groupId,
                "groupName" to inv.groupName.take(100),
                "userId" to uid,
                "userName" to user.displayName.take(80),
                "phoneMasked" to maskedPhone,
                "platform" to platform.take(20),
                "usedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        // Write redemption proof doc validated by Firestore rules against the redeemed invite
        db.collection("group_invites_redeemed").document("${inv.groupId}_$uid").set(
            mapOf(
                "groupId" to inv.groupId,
                "userId" to uid,
                "tokenHash" to inv.id,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()

        // Join target group strictly as a normal MEMBER (never granting Admin/Owner)
        val groupRef = db.collection("groups").document(inv.groupId)
        val groupSnap = runCatching { groupRef.get().await() }.getOrNull()
        val blockedList = (groupSnap?.get("blockedMemberUids") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
        if (uid in blockedList) {
            return Result.failure(IllegalStateException("You are blocked from joining ${inv.groupName}."))
        }
        val existingMembers = (groupSnap?.get("memberUids") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
        val groupOwnerUid = (groupSnap?.getString("adminUid") ?: inv.invitedByUid)
        val groupAdminUids = ((groupSnap?.get("additionalAdminUids") as? List<*>)?.filterIsInstance<String>() ?: emptyList())

        if (groupSnap?.exists() == true && uid !in existingMembers) {
            groupRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // Join paired group conversation so messaging works immediately
        val convRef = db.collection("conversations").document("conv_${inv.groupId}")
        runCatching {
            if (convRef.get().await().exists()) {
                convRef.update(
                    mapOf(
                        "participantUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        // Upsert private group membership record strictly as normal MEMBER
        runCatching {
            db.collection("group_members").document("${inv.groupId}_$uid").set(
                mapOf(
                    "groupId" to inv.groupId,
                    "userId" to uid,
                    "displayName" to user.displayName.take(80),
                    "role" to "MEMBER",
                    "status" to "APPROVED",
                    "approvedBy" to inv.invitedByUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // Record membership approval entry for admin visibility
        runCatching {
            db.collection("membership_requests").document("req_${inv.id}_$uid").set(
                mapOf(
                    "groupId" to inv.groupId,
                    "groupName" to inv.groupName,
                    "userId" to uid,
                    "userName" to user.displayName.take(80),
                    "phoneMasked" to maskedPhone,
                    "invitationId" to inv.id,
                    "status" to MembershipRequestStatus.APPROVED.name,
                    "reviewedByUid" to inv.invitedByUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // Notify creator, Group Owner, and all authorized Group Admins + joining member
        val notifyUids = (setOf(inv.invitedByUid, groupOwnerUid) + groupAdminUids).filter { it.isNotBlank() && it != uid }
        notifyUids.forEach { recipient ->
            createNotification(
                recipientUid = recipient,
                title = "New Group Member Joined",
                message = "${user.displayName} ($maskedPhone) verified their phone and joined ${inv.groupName} via invite ${inv.tokenPrefix}.",
                type = "INVITE_ACCEPTED",
                priority = "HIGH"
            )
        }
        createNotification(
            recipientUid = uid,
            title = "Welcome to ${inv.groupName}",
            message = "Your phone number is verified and you joined ${inv.groupName} as a Member.",
            type = "MEMBER_JOINED",
            priority = "NORMAL"
        )
        recordAudit(
            actor = user,
            action = "INVITATION_ACCEPTED",
            targetType = "GROUP",
            targetId = inv.groupId,
            details = "Redeemed invite ${inv.tokenPrefix} ($nextUseCount/${inv.effectiveMaxUses}) as MEMBER with verified phone $maskedPhone"
        )
        Result.success(inv.groupId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun requestMembershipApproval(
        user: UserAccount,
        invitation: GroupInvitation
    ): Result<Unit> = try {
        val uid = requireUid()
        val reqId = "req_${invitation.id}_$uid"
        db.collection("membership_requests").document(reqId).set(
            mapOf(
                "groupId" to invitation.groupId,
                "groupName" to invitation.groupName,
                "userId" to uid,
                "userName" to user.displayName.take(80),
                "phoneMasked" to invitation.invitedPhoneMasked,
                "invitationId" to invitation.id,
                "status" to MembershipRequestStatus.PENDING.name,
                "reviewedByUid" to null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            recipientUid = invitation.invitedByUid,
            title = "Membership Request",
            message = "${user.displayName} requested approval to join ${invitation.groupName}.",
            type = "MEMBERSHIP_REQUEST",
            priority = "HIGH"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun reviewMembershipRequest(
        admin: UserAccount,
        request: MembershipRequest,
        approve: Boolean
    ): Result<Unit> = try {
        val uid = requireUid()
        val newStatus = if (approve) MembershipRequestStatus.APPROVED else MembershipRequestStatus.REJECTED
        db.collection("membership_requests").document(request.id).update(
            mapOf(
                "status" to newStatus.name,
                "reviewedByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        if (approve) {
            db.collection("groups").document(request.groupId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(request.userId),
                    "blockedMemberUids" to FieldValue.arrayRemove(request.userId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                db.collection("conversations").document("conv_${request.groupId}").update(
                    mapOf(
                        "participantUids" to FieldValue.arrayUnion(request.userId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            runCatching {
                db.collection("group_members").document("${request.groupId}_${request.userId}").set(
                    mapOf(
                        "groupId" to request.groupId,
                        "userId" to request.userId,
                        "displayName" to request.userName.take(80),
                        "status" to "APPROVED",
                        "approvedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        createNotification(
            recipientUid = request.userId,
            title = if (approve) "Membership Approved" else "Membership Declined",
            message = if (approve) {
                "Your request to join ${request.groupName} has been approved by ${admin.displayName}."
            } else {
                "Your request to join ${request.groupName} was declined by an administrator."
            },
            type = if (approve) "MEMBERSHIP_APPROVED" else "MEMBERSHIP_REJECTED",
            priority = "HIGH"
        )
        recordAudit(
            actor = admin,
            action = if (approve) "MEMBERSHIP_APPROVED" else "MEMBERSHIP_REJECTED",
            targetType = "GROUP",
            targetId = request.groupId,
            details = "${newStatus.name} ${request.userName} (${request.userId}) for ${request.groupName}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun removeOrBlockMember(
        admin: UserAccount,
        group: CampusGroup,
        memberUid: String,
        memberName: String,
        block: Boolean
    ): Result<Unit> = try {
        requireUid()
        if (memberUid == group.adminUid) {
            return Result.failure(IllegalArgumentException("The group owner cannot be removed."))
        }
        val groupUpdates = mutableMapOf<String, Any>(
            "memberUids" to FieldValue.arrayRemove(memberUid),
            "additionalAdminUids" to FieldValue.arrayRemove(memberUid),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (block) {
            groupUpdates["blockedMemberUids"] = FieldValue.arrayUnion(memberUid)
        }
        db.collection("groups").document(group.id).update(groupUpdates).await()
        runCatching {
            db.collection("conversations").document("conv_${group.id}").update(
                mapOf(
                    "participantUids" to FieldValue.arrayRemove(memberUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        runCatching {
            db.collection("group_members").document("${group.id}_$memberUid").delete().await()
        }
        createNotification(
            recipientUid = memberUid,
            title = if (block) "Blocked from Group" else "Removed from Group",
            message = if (block) {
                "You were removed and blocked from ${group.name} by an administrator."
            } else {
                "You were removed from ${group.name} by an administrator."
            },
            type = "MEMBER_REMOVED",
            priority = "HIGH"
        )
        recordAudit(
            actor = admin,
            action = if (block) "GROUP_MEMBER_BLOCKED" else "GROUP_MEMBER_REMOVED",
            targetType = "GROUP",
            targetId = group.id,
            details = "${if (block) "Blocked" else "Removed"} $memberName ($memberUid) from ${group.name}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun unblockGroupMember(
        admin: UserAccount,
        group: CampusGroup,
        memberUid: String
    ): Result<Unit> = try {
        requireUid()
        db.collection("groups").document(group.id).update(
            mapOf(
                "blockedMemberUids" to FieldValue.arrayRemove(memberUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAudit(
            actor = admin,
            action = "GROUP_MEMBER_UNBLOCKED",
            targetType = "GROUP",
            targetId = group.id,
            details = "Unblocked member $memberUid from ${group.name}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun leaveGroup(user: UserAccount, group: CampusGroup): Result<Unit> = try {
        val uid = requireUid()
        if (uid == group.adminUid) {
            return Result.failure(IllegalArgumentException("As group owner, transfer ownership or delete the group instead of leaving."))
        }
        db.collection("groups").document(group.id).update(
            mapOf(
                "memberUids" to FieldValue.arrayRemove(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        runCatching {
            db.collection("conversations").document("conv_${group.id}").update(
                mapOf(
                    "participantUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        createNotification(
            recipientUid = group.adminUid,
            title = "Member Left Group",
            message = "${user.displayName} left ${group.name}.",
            type = "MEMBER_LEFT",
            priority = "NORMAL"
        )
        recordAudit(
            actor = user,
            action = "GROUP_LEFT",
            targetType = "GROUP",
            targetId = group.id,
            details = "${user.displayName} voluntarily left ${group.name}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Initiates real Firebase Phone Authentication OTP verification.
     * Never stores plain-text OTP codes anywhere.
     */
    fun startPhoneOtpVerification(
        activity: Activity,
        rawPhone: String,
        callback: PhoneOtpCallback,
        resendToken: PhoneAuthProvider.ForceResendingToken? = null
    ) {
        val normalized = InviteSecurityUtils.normalizePhoneToE164(rawPhone)
        if (normalized == null) {
            callback.onFailed("Enter a valid phone number including country code (e.g. +919876543210).")
            return
        }
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                callback.onAutoVerified(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                callback.onFailed(
                    e.message ?: "Phone verification failed. Ensure Phone Sign-In is enabled in Firebase Console."
                )
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                callback.onCodeSent(verificationId, token)
            }
        }
        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(normalized)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (resendToken != null) {
            builder.setForceResendingToken(resendToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    /**
     * Verifies the SMS OTP credential via Firebase Auth, links/updates the phone number
     * on the currently signed-in account, and saves only the verified E.164 status to `users/{uid}`.
     */
    suspend fun completePhoneVerificationWithCredential(
        credential: PhoneAuthCredential,
        expectedPhoneE164: String
    ): Result<String> = try {
        val fbUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("Please sign in first."))
        val normalized = InviteSecurityUtils.normalizePhoneToE164(expectedPhoneE164)
            ?: return Result.failure(IllegalArgumentException("Invalid phone number format."))

        try {
            if (fbUser.phoneNumber.isNullOrBlank()) {
                fbUser.linkWithCredential(credential).await()
            } else {
                fbUser.updatePhoneNumber(credential).await()
            }
        } catch (collision: FirebaseAuthUserCollisionException) {
            return Result.failure(
                IllegalStateException("This phone number is already linked to another Elite Guard account.")
            )
        }

        val verifiedNumber = InviteSecurityUtils.normalizePhoneToE164(fbUser.phoneNumber ?: normalized)
            ?: normalized

        db.collection("users").document(fbUser.uid).update(
            mapOf(
                "phoneE164" to verifiedNumber,
                "phoneVerified" to true,
                "phoneVerifiedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        Result.success(verifiedNumber)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun createNotification(
        recipientUid: String,
        title: String,
        message: String,
        type: String,
        priority: String
    ) {
        runCatching {
            db.collection("notifications").add(
                mapOf(
                    "recipientUid" to recipientUid,
                    "title" to title.take(120),
                    "message" to message.take(400),
                    "type" to type,
                    "priority" to priority,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun recordAudit(
        actor: UserAccount,
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        runCatching {
            db.collection("audit_logs").add(
                mapOf(
                    "actorUid" to actor.userId,
                    "actorName" to actor.displayName.take(80),
                    "actorRole" to actor.role,
                    "action" to action,
                    "targetType" to targetType,
                    "targetId" to targetId,
                    "details" to details.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }
}
