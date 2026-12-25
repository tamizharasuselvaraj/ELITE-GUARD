package com.example.data.repository

import android.os.Build
import com.example.data.model.AccountStatus
import com.example.data.model.AuditLog
import com.example.data.model.CampusGroup
import com.example.data.model.Department
import com.example.data.model.DirectoryEntry
import com.example.data.model.GroupCategory
import com.example.data.model.NotificationItem
import com.example.data.model.SharingPermission
import com.example.data.model.SystemSettings
import com.example.data.model.UserAccount
import com.example.data.model.UserDevice
import com.example.data.model.UserRole
import com.example.data.security.E2eeCryptoManager
import com.example.data.security.OperationType
import com.example.data.security.handleFirestoreError
import com.google.firebase.Firebase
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
import java.util.UUID

class UserAdminRepository(
    private val db: FirebaseFirestore,
    private val cryptoManager: E2eeCryptoManager,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeCurrentUser(uid: String): Flow<UserAccount?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fsErr ?: error, OperationType.GET, "users/$uid")
                }
                throw error
            }

    fun observeSystemSettings(): Flow<SystemSettings> =
        db.collection("system_settings").document("global")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) SystemSettings(id = "global")
                else snap.toObject(SystemSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: SystemSettings(id = "global")
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (fsErr?.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    emit(SystemSettings(id = "global"))
                } else {
                    handleFirestoreError(fsErr ?: error, OperationType.GET, "system_settings/global")
                    emit(SystemSettings(id = "global"))
                }
            }

    fun observeActiveDirectory(): Flow<List<DirectoryEntry>> = flow {
        requireUserId()
        emitAll(
            db.collection("directory")
                .whereEqualTo("status", AccountStatus.ACTIVE.name)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "directory")
                    throw error
                }
        )
    }

    fun observeAllUsersForAdmin(): Flow<List<UserAccount>> = flow {
        requireUserId()
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "users")
                    throw error
                }
        )
    }

    /**
     * STRICT GROUP PRIVACY: Group membership determines visibility for every user
     * including OWNER and ADMIN roles.
     */
    fun observeGroups(uid: String, @Suppress("UNUSED_PARAMETER") isAdmin: Boolean = false): Flow<List<CampusGroup>> = flow {
        requireUserId()
        val query = db.collection("groups").whereArrayContains("memberUids", uid)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(CampusGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "groups")
                    throw error
                }
        )
    }

    fun observeDepartments(): Flow<List<Department>> = flow {
        requireUserId()
        emitAll(
            db.collection("departments")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Department::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "departments")
                    throw error
                }
        )
    }

    fun observeUserDevices(uid: String, isAdmin: Boolean): Flow<List<UserDevice>> = flow {
        requireUserId()
        val query = if (isAdmin) {
            db.collection("user_devices")
        } else {
            db.collection("user_devices").whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(UserDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "user_devices")
                    throw error
                }
        )
    }

    fun observeNotifications(uid: String): Flow<List<NotificationItem>> = flow {
        requireUserId()
        emitAll(
            db.collection("notifications")
                .whereEqualTo("recipientUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "notifications")
                    throw error
                }
        )
    }

    fun observeAuditLogs(uid: String, isAdmin: Boolean): Flow<List<AuditLog>> = flow {
        requireUserId()
        val query = if (isAdmin) {
            db.collection("audit_logs")
        } else {
            db.collection("audit_logs").whereEqualTo("actorUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "audit_logs")
                    throw error
                }
        )
    }

    suspend fun completeRegistration(
        displayName: String,
        registerNumber: String,
        department: String,
        academicYear: String,
        section: String,
        requestedRole: UserRole
    ): Result<Unit> = try {
        val user = auth.currentUser ?: error("User not signed in")
        val uid = user.uid
        val email = user.email ?: error("Verified Google email required")
        val isBootstrappedAdmin = com.example.data.model.OwnerConfig.isAuthorizedOwnerEmail(email) && user.isEmailVerified

        val assignedRole = if (isBootstrappedAdmin) UserRole.SUPER_ADMIN else UserRole.ACADEMIC_STUDENT
        val assignedStatus = AccountStatus.ACTIVE

        val keyPair = cryptoManager.getOrCreateIdentityKeyPair(uid)
        val publicKeyB64 = cryptoManager.exportPublicKeyBase64(keyPair.public)

        val cleanName = displayName.trim().take(80).ifBlank { user.displayName ?: "Campus Member" }
        val cleanReg = registerNumber.trim().take(40).ifBlank { "REG-${uid.take(6).uppercase()}" }
        val cleanDept = department.trim().take(80)
            .ifBlank { com.example.data.model.InstitutionalDepartments.CSE }

        val userPayload = mapOf(
            "userId" to uid,
            "displayName" to cleanName,
            "email" to email,
            "registerNumber" to cleanReg,
            "department" to cleanDept,
            "academicYear" to academicYear.trim().take(30),
            "section" to section.trim().take(20),
            "role" to assignedRole.name,
            "requestedRole" to requestedRole.name.let {
                if (it == UserRole.SUPER_ADMIN.name) UserRole.ACADEMIC_STUDENT.name else it
            },
            "status" to assignedStatus.name,
            "publicKeyPem" to publicKeyB64,
            "keyVersion" to 1L,
            "lastSeenText" to "Online",
            "online" to true,
            "blockedUids" to emptyList<String>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("users").document(uid).set(userPayload).await()

        val dirPayload = mapOf(
            "userId" to uid,
            "displayName" to cleanName,
            "registerNumber" to cleanReg,
            "department" to cleanDept,
            "academicYear" to academicYear.trim().take(30),
            "role" to assignedRole.name,
            "status" to assignedStatus.name,
            "publicKeyPem" to publicKeyB64,
            "online" to true,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("directory").document(uid).set(dirPayload).await()

        if (isBootstrappedAdmin) {
            db.collection("roles").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "role" to UserRole.SUPER_ADMIN.name,
                    "department" to cleanDept,
                    "assignedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            ensureDefaultSystemBootstrap(uid, cleanName)
        }

        registerCurrentDevice(uid)
        recordAuditLog(
            actorUid = uid,
            actorName = cleanName,
            actorRole = assignedRole.name,
            action = "ACCOUNT_REGISTERED",
            targetType = "USER",
            targetId = uid,
            details = "Registered as ${assignedRole.name} (${assignedStatus.name})"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}")
        Result.failure(e)
    }

    /**
     * Safely elevates the verified new primary owner account (tamizharasuselvaraj08@gmail.com)
     * if it already existed as a regular account before ownership transfer.
     * Never modifies or deletes the previous owner's account or historical records.
     */
    suspend fun ensureNewPrimaryOwnerElevated() {
        val fbUser = auth.currentUser ?: return
        val email = fbUser.email ?: return
        if (!com.example.data.model.OwnerConfig.isPrimaryOwnerEmail(email) || !fbUser.isEmailVerified) return
        val uid = fbUser.uid
        try {
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) return
            val existingRole = userSnap.getString("role")
            val existingStatus = userSnap.getString("status")
            val dept = userSnap.getString("department")
                .takeUnless { it.isNullOrBlank() }
                ?: com.example.data.model.InstitutionalDepartments.CSE
            val name = userSnap.getString("displayName")
                .takeUnless { it.isNullOrBlank() }
                ?: (fbUser.displayName ?: "Primary Owner")

            if (existingRole != UserRole.SUPER_ADMIN.name || existingStatus != AccountStatus.ACTIVE.name) {
                userRef.update(
                    mapOf(
                        "role" to UserRole.SUPER_ADMIN.name,
                        "status" to AccountStatus.ACTIVE.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                runCatching {
                    db.collection("directory").document(uid).update(
                        mapOf(
                            "role" to UserRole.SUPER_ADMIN.name,
                            "status" to AccountStatus.ACTIVE.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val roleRef = db.collection("roles").document(uid)
            val roleSnap = roleRef.get().await()
            if (!roleSnap.exists() || roleSnap.getString("role") != UserRole.SUPER_ADMIN.name) {
                roleRef.set(
                    mapOf(
                        "userId" to uid,
                        "role" to UserRole.SUPER_ADMIN.name,
                        "department" to dept,
                        "assignedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                ensureDefaultSystemBootstrap(uid, name)
                recordAuditLog(
                    actorUid = uid,
                    actorName = name,
                    actorRole = UserRole.SUPER_ADMIN.name,
                    action = "PRIMARY_OWNER_ELEVATED",
                    targetType = "USER",
                    targetId = uid,
                    details = "Verified primary owner $email activated with SUPER_ADMIN governance."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
        }
    }

    private suspend fun ensureDefaultSystemBootstrap(adminUid: String, adminName: String) {
        val settingsRef = db.collection("system_settings").document("global")
        val snap = settingsRef.get().await()
        if (!snap.exists()) {
            settingsRef.set(
                mapOf(
                    "emergencyLockActive" to false,
                    "emergencyLockReason" to "",
                    "activatedByUid" to adminUid,
                    "activatedByName" to adminName,
                    "sessionTimeoutMinutes" to 15L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        val depts = com.example.data.model.InstitutionalDepartments.STANDARD_DEPARTMENTS
        for ((name, code) in depts) {
            val deptId = "dept_${code.lowercase()}"
            val deptRef = db.collection("departments").document(deptId)
            if (!deptRef.get().await().exists()) {
                deptRef.set(
                    mapOf(
                        "name" to name,
                        "code" to code,
                        "active" to true,
                        "createdBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun syncStandardDepartments(owner: UserAccount): Result<Int> = try {
        val uid = requireUserId()
        val existingSnap = db.collection("departments").get().await()
        val existingNames = existingSnap.documents.mapNotNull { it.getString("name")?.trim()?.lowercase() }.toSet()
        var created = 0
        for ((name, code) in com.example.data.model.InstitutionalDepartments.STANDARD_DEPARTMENTS) {
            val deptId = "dept_${code.lowercase()}"
            if (name.lowercase() !in existingNames) {
                db.collection("departments").document(deptId).set(
                    mapOf(
                        "name" to name,
                        "code" to code,
                        "active" to true,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                created++
            }
        }
        recordAuditLog(uid, owner.displayName, owner.role, "DEPARTMENTS_SYNCED", "DEPARTMENT", "standard_7", "Ensured all 7 canonical departments ($created added)")
        Result.success(created)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "departments")
        Result.failure(e)
    }

    suspend fun registerCurrentDevice(uid: String): Result<Unit> = try {
        val deviceId = "${uid}_${Build.MODEL.replace(Regex("[^a-zA-Z0-9_-]"), "_")}".take(100)
        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80)
        val osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val docRef = db.collection("user_devices").document(deviceId)
        val existing = docRef.get().await()
        if (!existing.exists()) {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "deviceName" to deviceName,
                    "osVersion" to osVersion,
                    "active" to true,
                    "revoked" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.update(
                mapOf(
                    "active" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "user_devices")
        Result.failure(e)
    }

    suspend fun rotateE2eeKeys(user: UserAccount): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == user.userId) { "Session mismatch" }
        val kp = cryptoManager.rotateKeyPair(uid)
        val pubB64 = cryptoManager.exportPublicKeyBase64(kp.public)
        val nextVer = user.keyVersion + 1L
        db.collection("users").document(uid).update(
            mapOf(
                "publicKeyPem" to pubB64,
                "keyVersion" to nextVer,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        db.collection("directory").document(uid).update(
            mapOf(
                "publicKeyPem" to pubB64,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAuditLog(uid, user.displayName, user.role, "E2EE_KEY_ROTATED", "USER", uid, "Rotated ECDH P-256 key to v$nextVer")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/${user.userId}")
        Result.failure(e)
    }

    suspend fun adminUpdateUserRoleAndStatus(
        admin: UserAccount,
        targetUser: UserAccount,
        newRole: UserRole,
        newStatus: AccountStatus
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(targetUser.userId == uid || newRole != UserRole.SUPER_ADMIN) {
            "There can only be one primary OWNER account."
        }
        require(targetUser.parsedRole != UserRole.SUPER_ADMIN || targetUser.userId == uid) {
            "Primary OWNER permissions cannot be modified."
        }
        db.collection("users").document(targetUser.userId).update(
            mapOf(
                "role" to newRole.name,
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        db.collection("directory").document(targetUser.userId).update(
            mapOf(
                "role" to newRole.name,
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        db.collection("roles").document(targetUser.userId).set(
            mapOf(
                "userId" to targetUser.userId,
                "role" to newRole.name,
                "department" to targetUser.department,
                "assignedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        createNotification(
            recipientUid = targetUser.userId,
            title = "Account Governance Update",
            message = "Your role is set to ${newRole.label} and status is ${newStatus.label}.",
            type = "ACCOUNT_UPDATE",
            priority = if (newStatus == AccountStatus.SUSPENDED) "CRITICAL" else "NORMAL"
        )
        recordAuditLog(
            uid, admin.displayName, admin.role,
            "USER_GOVERNANCE_UPDATED", "USER", targetUser.userId,
            "Updated ${targetUser.displayName} -> role=${newRole.name}, status=${newStatus.name}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/${targetUser.userId}")
        Result.failure(e)
    }

    suspend fun revokeDevice(actor: UserAccount, device: UserDevice): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("user_devices").document(device.id).update(
            mapOf(
                "active" to false,
                "revoked" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAuditLog(uid, actor.displayName, actor.role, "DEVICE_REVOKED", "DEVICE", device.id, "Revoked ${device.deviceName}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "user_devices/${device.id}")
        Result.failure(e)
    }

    suspend fun toggleEmergencyLock(
        admin: UserAccount,
        activate: Boolean,
        reason: String,
        facultyUids: List<String> = emptyList()
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanReason = reason.trim().take(300).ifBlank {
            if (activate) "Emergency security containment activated by Super Admin" else "Containment cleared"
        }
        db.collection("system_settings").document("global").set(
            mapOf(
                "emergencyLockActive" to activate,
                "emergencyLockReason" to cleanReason,
                "activatedByUid" to uid,
                "activatedByName" to admin.displayName,
                "sessionTimeoutMinutes" to 15L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        for (facultyUid in facultyUids.distinct()) {
            createNotification(
                recipientUid = facultyUid,
                title = if (activate) "EMERGENCY LOCK ACTIVATED" else "Emergency Lock Cleared",
                message = if (activate) {
                    "Super Admin ${admin.displayName} activated Emergency Security Lock: $cleanReason. All student PDF viewing sessions are suspended."
                } else {
                    "Super Admin ${admin.displayName} cleared Emergency Security Lock: $cleanReason."
                },
                type = if (activate) "SECURITY_ALERT" else "ACCOUNT_UPDATE",
                priority = if (activate) "CRITICAL" else "NORMAL",
                attemptedAction = if (activate) "EMERGENCY_LOCK_ACTIVATED" else "EMERGENCY_LOCK_CLEARED",
                actionResult = if (activate) "LOCKED" else "RESTORED"
            )
        }
        recordAuditLog(
            uid, admin.displayName, admin.role,
            if (activate) "EMERGENCY_LOCK_ACTIVATED" else "EMERGENCY_LOCK_DEACTIVATED",
            "SYSTEM_SETTINGS", "global", cleanReason
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "system_settings/global")
        Result.failure(e)
    }

    suspend fun createDepartment(admin: UserAccount, name: String, code: String): Result<Unit> = try {
        val uid = requireUserId()
        val cleanName = name.trim().take(80)
        val cleanCode = code.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(12)
        require(cleanName.length >= 2 && cleanCode.length >= 2) { "Valid department name and code required" }
        val existingSnap = db.collection("departments").get().await()
        val duplicate = existingSnap.documents.any { doc ->
            doc.getString("name")?.trim().equals(cleanName, ignoreCase = true) ||
                doc.getString("code")?.trim().equals(cleanCode, ignoreCase = true)
        }
        require(!duplicate) { "Department '$cleanName' ($cleanCode) already exists." }
        val deptId = "dept_${cleanCode.lowercase()}"
        db.collection("departments").document(deptId).set(
            mapOf(
                "name" to cleanName,
                "code" to cleanCode,
                "active" to true,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAuditLog(uid, admin.displayName, admin.role, "DEPARTMENT_CREATED", "DEPARTMENT", deptId, "Created $cleanName ($cleanCode)")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "departments")
        Result.failure(e)
    }

    suspend fun deleteDepartment(owner: UserAccount, dept: Department): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("departments").document(dept.id).delete().await()
        recordAuditLog(uid, owner.displayName, owner.role, "DEPARTMENT_DELETED", "DEPARTMENT", dept.id, "Removed ${dept.name} (${dept.code})")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "departments/${dept.id}")
        Result.failure(e)
    }

    suspend fun createGroup(
        creator: UserAccount,
        name: String,
        description: String,
        category: GroupCategory,
        department: String,
        memberUids: List<String>,
        restrictedOnly: Boolean,
        adminOnlyMessaging: Boolean = false,
        sharingPermission: SharingPermission = if (adminOnlyMessaging) SharingPermission.OWNER_AND_ADMINS else SharingPermission.OWNER_AND_ADMINS,
        initialAdminUids: List<String> = emptyList(),
        avatarBase64: String = ""
    ): Result<String> = try {
        val uid = requireUserId()
        require(name.trim().length >= 2) { "Group name must be at least 2 characters" }
        val cleanAdmins = initialAdminUids.filter { it.isNotBlank() && it != uid }.distinct().take(500)
        val allMembers = (memberUids + cleanAdmins + uid).distinct().take(500)
        val effectiveAdminOnly = sharingPermission != SharingPermission.ALL_MEMBERS
        val safeAvatar = avatarBase64.take(145000)
        val groupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        db.collection("groups").document(groupId).set(
            mapOf(
                "name" to name.trim().take(100),
                "description" to description.trim().take(300),
                "category" to category.name,
                "department" to department.trim().take(80),
                "adminUid" to uid,
                "groupOwnerId" to uid,
                "additionalAdminUids" to cleanAdmins,
                "groupAdminIds" to cleanAdmins,
                "memberUids" to allMembers,
                "restrictedOnly" to restrictedOnly,
                "adminOnlyMessaging" to effectiveAdminOnly,
                "sharingPermission" to sharingPermission.name,
                "archived" to false,
                "avatarBase64" to safeAvatar,
                "canManageMembers" to true,
                "canEditGroup" to true,
                "allowAttachments" to true,
                "allowDocumentSharing" to true,
                "restrictForwarding" to true,
                "mutedByUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        // Provision paired group conversation automatically so members can message immediately
        val convId = "conv_$groupId"
        val initPreview = when (sharingPermission) {
            SharingPermission.OWNER_ONLY -> "Owner-Only group created by ${creator.displayName}"
            SharingPermission.OWNER_AND_ADMINS -> "Owner + Admins group created by ${creator.displayName}"
            SharingPermission.ALL_MEMBERS -> "Group created by ${creator.displayName}"
        }
        db.collection("conversations").document(convId).set(
            mapOf(
                "type" to "GROUP",
                "title" to name.trim().take(120),
                "groupId" to groupId,
                "participantUids" to allMembers,
                "pinnedByUids" to emptyList<String>(),
                "archivedByUids" to emptyList<String>(),
                "mutedByUids" to emptyList<String>(),
                "typingUids" to emptyList<String>(),
                "lastMessagePreview" to initPreview,
                "lastMessageSenderId" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        // Sync group_members directory records for every initial member
        val dirLookup = runCatching {
            db.collection("directory").whereEqualTo("status", AccountStatus.ACTIVE.name).get().await()
                .documents.associate { doc -> doc.id to (doc.getString("displayName") ?: "Member") }
        }.getOrDefault(emptyMap())
        for (memberUid in allMembers) {
            val memberName = if (memberUid == uid) creator.displayName else (dirLookup[memberUid] ?: "Elite Member")
            runCatching {
                db.collection("group_members").document("${groupId}_$memberUid").set(
                    mapOf(
                        "groupId" to groupId,
                        "userId" to memberUid,
                        "displayName" to memberName.take(80).ifBlank { "Member" },
                        "status" to "APPROVED",
                        "approvedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            if (memberUid != uid) {
                runCatching {
                    createNotification(
                        recipientUid = memberUid,
                        title = "Added to Group",
                        message = "${creator.displayName} added you to '${name.trim()}'.",
                        type = "GROUP_UPDATE",
                        priority = "NORMAL"
                    )
                }
            }
        }

        recordAuditLog(uid, creator.displayName, creator.role, "GROUP_CREATED", "GROUP", groupId, "Created ${category.label}: $name (adminOnly=$adminOnlyMessaging)")
        Result.success(groupId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "groups")
        Result.failure(e)
    }

    suspend fun addDirectoryMemberToGroup(
        actor: UserAccount,
        group: CampusGroup,
        peer: DirectoryEntry
    ): Result<Boolean> = try {
        val uid = requireUserId()
        val alreadyMember = peer.userId in group.memberUids
        if (!alreadyMember) {
            db.collection("groups").document(group.id).update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(peer.userId),
                    "blockedMemberUids" to FieldValue.arrayRemove(peer.userId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        val convId = "conv_${group.id}"
        val convRef = db.collection("conversations").document(convId)
        val convSnap = convRef.get().await()
        if (convSnap.exists()) {
            convRef.update(
                mapOf(
                    "participantUids" to FieldValue.arrayUnion(peer.userId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val participants = (group.memberUids + peer.userId + uid).distinct().take(100)
            convRef.set(
                mapOf(
                    "type" to "GROUP",
                    "title" to group.name.take(120),
                    "groupId" to group.id,
                    "participantUids" to participants,
                    "pinnedByUids" to emptyList<String>(),
                    "archivedByUids" to emptyList<String>(),
                    "mutedByUids" to emptyList<String>(),
                    "typingUids" to emptyList<String>(),
                    "lastMessagePreview" to "${peer.displayName} joined ${group.name}",
                    "lastMessageSenderId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        runCatching {
            db.collection("group_members").document("${group.id}_${peer.userId}").set(
                mapOf(
                    "groupId" to group.id,
                    "userId" to peer.userId,
                    "displayName" to peer.displayName.take(80).ifBlank { "Member" },
                    "status" to "APPROVED",
                    "approvedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        if (!alreadyMember) {
            runCatching {
                createNotification(
                    recipientUid = peer.userId,
                    title = "Added to Group",
                    message = "${actor.displayName} added you to '${group.name}'.",
                    type = "GROUP_UPDATE",
                    priority = "NORMAL"
                )
            }
            recordAuditLog(
                uid, actor.displayName, actor.role,
                "GROUP_MEMBER_ADDED", "GROUP", group.id,
                "Added ${peer.displayName} (${peer.userId}) to '${group.name}'"
            )
        }
        Result.success(!alreadyMember)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "groups/${group.id}")
        Result.failure(e)
    }

    suspend fun updateGroupSettings(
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
        sharingPermission: SharingPermission = if (adminOnlyMessaging) SharingPermission.OWNER_AND_ADMINS else SharingPermission.ALL_MEMBERS,
        avatarBase64: String = group.avatarBase64,
        archived: Boolean = group.archived
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(name.trim().length >= 2) { "Group name must be at least 2 characters" }
        val ownerUid = group.ownerUid
        val cleanMembers = (memberUids + ownerUid + additionalAdminUids).filter { it.isNotBlank() }.distinct().take(500)
        val cleanAdditionalAdmins = additionalAdminUids.filter { it.isNotBlank() && it != ownerUid && it in cleanMembers }.distinct().take(500)
        val cleanName = name.trim().take(100)
        val effectiveAdminOnly = sharingPermission != SharingPermission.ALL_MEMBERS
        val safeArchived = if (group.isGroupOwner(uid)) archived else group.archived

        db.collection("groups").document(group.id).update(
            mapOf(
                "name" to cleanName,
                "description" to description.trim().take(300),
                "groupOwnerId" to ownerUid,
                "memberUids" to cleanMembers,
                "additionalAdminUids" to cleanAdditionalAdmins,
                "groupAdminIds" to cleanAdditionalAdmins,
                "adminOnlyMessaging" to effectiveAdminOnly,
                "sharingPermission" to sharingPermission.name,
                "archived" to safeArchived,
                "avatarBase64" to avatarBase64.take(145000),
                "allowAttachments" to allowAttachments,
                "allowDocumentSharing" to allowDocumentSharing,
                "restrictForwarding" to restrictForwarding,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        val convId = "conv_${group.id}"
        val preview = when (sharingPermission) {
            SharingPermission.OWNER_ONLY -> "Owner-Only sharing enabled"
            SharingPermission.OWNER_AND_ADMINS -> "Owner + Admins sharing enabled"
            SharingPermission.ALL_MEMBERS -> "All members may send messages"
        }
        runCatching {
            val convRef = db.collection("conversations").document(convId)
            if (convRef.get().await().exists()) {
                convRef.update(
                    mapOf(
                        "title" to cleanName.take(120),
                        "participantUids" to cleanMembers,
                        "lastMessagePreview" to preview,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                convRef.set(
                    mapOf(
                        "type" to "GROUP",
                        "title" to cleanName.take(120),
                        "groupId" to group.id,
                        "participantUids" to cleanMembers,
                        "pinnedByUids" to emptyList<String>(),
                        "archivedByUids" to emptyList<String>(),
                        "mutedByUids" to emptyList<String>(),
                        "typingUids" to emptyList<String>(),
                        "lastMessagePreview" to preview,
                        "lastMessageSenderId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        val added = cleanMembers - group.memberUids.toSet()
        for (addedUid in added) {
            runCatching {
                createNotification(
                    recipientUid = addedUid,
                    title = "Added to Group",
                    message = "${actor.displayName} added you to '$cleanName'.",
                    type = "GROUP_UPDATE",
                    priority = "NORMAL"
                )
            }
        }

        recordAuditLog(
            uid, actor.displayName, actor.role,
            "GROUP_SETTINGS_UPDATED", "GROUP", group.id,
            "Updated '$cleanName': sharing=${sharingPermission.name}, attachments=$allowAttachments, archived=$safeArchived, admins=${cleanAdditionalAdmins.size}, members=${cleanMembers.size}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "groups/${group.id}")
        Result.failure(e)
    }

    suspend fun archiveGroup(actor: UserAccount, group: CampusGroup, archived: Boolean): Result<Unit> = try {
        val uid = requireUserId()
        require(group.isGroupOwner(uid)) { "Only the Group Owner can archive or restore this group." }
        db.collection("groups").document(group.id).update(
            mapOf(
                "archived" to archived,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAuditLog(
            uid, actor.displayName, actor.role,
            if (archived) "GROUP_ARCHIVED" else "GROUP_RESTORED",
            "GROUP", group.id,
            "${if (archived) "Archived" else "Restored"} group '${group.name}'"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "groups/${group.id}")
        Result.failure(e)
    }

    suspend fun deleteGroup(actor: UserAccount, group: CampusGroup): Result<Unit> = try {
        val uid = requireUserId()
        require(group.isGroupOwner(uid)) { "Only the Group Owner can permanently delete this group." }
        // Delete paired conversation first while group doc still exists for rules check
        runCatching {
            db.collection("conversations").document("conv_${group.id}").delete().await()
        }
        db.collection("groups").document(group.id).delete().await()
        recordAuditLog(
            uid, actor.displayName, actor.role,
            "GROUP_DELETED", "GROUP", group.id,
            "Deleted group '${group.name}'"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "groups/${group.id}")
        Result.failure(e)
    }

    suspend fun updateUserProfile(
        actor: UserAccount,
        targetUser: UserAccount,
        displayName: String,
        designation: String,
        department: String,
        academicYear: String,
        section: String,
        avatarBase64: String,
        authorizedEditorUids: List<String>? = null
    ): Result<Unit> = try {
        val uid = requireUserId()
        val actorIsPrimaryOwner = actor.isPrimaryOwnerAccount
        require(targetUser.canEditProtectedProfile(uid, actorIsPrimaryOwner)) {
            "You do not have permission to edit this protected profile."
        }
        val cleanName = displayName.trim().take(80)
        require(cleanName.length >= 2) { "Display name must be at least 2 characters." }
        val cleanDesignation = designation.trim().take(80)
        val cleanDept = department.trim().take(80).ifBlank { targetUser.department }
        val cleanYear = academicYear.trim().take(30).ifBlank { targetUser.academicYear }
        val cleanSection = section.trim().take(20).ifBlank { targetUser.section }
        val safeAvatar = avatarBase64.take(145000)

        val userUpdate = mutableMapOf<String, Any>(
            "displayName" to cleanName,
            "designation" to cleanDesignation,
            "department" to cleanDept,
            "academicYear" to cleanYear,
            "section" to cleanSection,
            "avatarBase64" to safeAvatar,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (authorizedEditorUids != null && targetUser.isPrimaryOwnerAccount && actorIsPrimaryOwner) {
            userUpdate["profileEditAuthorizedUids"] = authorizedEditorUids
                .filter { it.isNotBlank() && it != targetUser.userId }
                .distinct()
                .take(100)
        }
        db.collection("users").document(targetUser.userId).update(userUpdate).await()

        db.collection("directory").document(targetUser.userId).update(
            mapOf(
                "displayName" to cleanName,
                "designation" to cleanDesignation,
                "department" to cleanDept,
                "academicYear" to cleanYear,
                "avatarBase64" to safeAvatar,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        recordAuditLog(
            uid, actor.displayName, actor.role,
            if (targetUser.isPrimaryOwnerAccount) "OWNER_PROFILE_UPDATED" else "PROFILE_UPDATED",
            "USER", targetUser.userId,
            "Updated profile for $cleanName ($cleanDept)"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/${targetUser.userId}")
        Result.failure(e)
    }

    suspend fun toggleBlockUser(currentUser: UserAccount, targetUid: String): Result<Boolean> = try {
        val uid = requireUserId()
        require(targetUid.isNotBlank() && targetUid != uid) { "Invalid block target" }
        val isCurrentlyBlocked = targetUid in currentUser.blockedUids
        val nextBlocked = if (isCurrentlyBlocked) {
            currentUser.blockedUids - targetUid
        } else {
            (currentUser.blockedUids + targetUid).distinct().take(200)
        }
        db.collection("users").document(uid).update(
            mapOf(
                "blockedUids" to nextBlocked,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(!isCurrentlyBlocked)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/${currentUser.userId}")
        Result.failure(e)
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> = try {
        requireUserId()
        db.collection("notifications").document(notificationId)
            .update("read", true)
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
        Result.failure(e)
    }

    suspend fun createNotification(
        recipientUid: String,
        title: String,
        message: String,
        type: String,
        priority: String = "NORMAL",
        paperId: String? = null,
        paperTitle: String? = null,
        eventId: String? = null,
        studentId: String? = null,
        studentName: String? = null,
        studentRegisterNumber: String? = null,
        studentDepartment: String? = null,
        studentYear: String? = null,
        targetRecipientId: String? = null,
        targetRecipientName: String? = null,
        attemptedAction: String? = null,
        actionResult: String? = null
    ) {
        val notifId = "notif_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val payload = mapOf(
            "recipientUid" to recipientUid,
            "title" to title.take(140),
            "message" to message.take(1000),
            "type" to type.take(50),
            "priority" to priority,
            "paperId" to paperId?.take(128),
            "paperTitle" to paperTitle?.take(160),
            "eventId" to eventId?.take(128),
            "studentId" to studentId?.take(128),
            "studentName" to studentName?.take(80),
            "studentRegisterNumber" to studentRegisterNumber?.take(40),
            "studentDepartment" to studentDepartment?.take(80),
            "studentYear" to studentYear?.take(30),
            "targetRecipientId" to targetRecipientId?.take(128),
            "targetRecipientName" to targetRecipientName?.take(80),
            "attemptedAction" to attemptedAction?.take(120),
            "actionResult" to actionResult?.take(40),
            "read" to false,
            "createdAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        db.collection("notifications").document(notifId).set(payload).await()
    }

    suspend fun recordAuditLog(
        actorUid: String,
        actorName: String,
        actorRole: String,
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        db.collection("audit_logs").document(logId).set(
            mapOf(
                "actorUid" to actorUid.take(128),
                "actorName" to actorName.take(80),
                "actorRole" to actorRole.take(40),
                "action" to action.take(100),
                "targetType" to targetType.take(60),
                "targetId" to targetId.take(128),
                "details" to details.take(500),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }
}
