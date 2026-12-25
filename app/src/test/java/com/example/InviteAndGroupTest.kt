package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.AccountStatus
import com.example.data.model.AppRelease
import com.example.data.model.CampusGroup
import com.example.data.model.Department
import com.example.data.model.DirectoryEntry
import com.example.data.model.GroupInvitation
import com.example.data.model.InstitutionalDepartments
import com.example.data.model.InvitationStatus
import com.example.data.model.InvitationUsage
import com.example.data.model.MemberDashboardStats
import com.example.data.model.OwnerConfig
import com.example.data.model.SharingPermission
import com.example.data.model.SystemSettings
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.data.security.InviteSecurityUtils
import com.example.ui.UiState
import com.example.ui.contacts.ContactsAndInvitesScreen
import com.example.ui.contacts.InviteAcceptAndOtpScreen
import com.example.ui.messaging.ContactActionDialog
import com.example.ui.messaging.GroupInfoSettingsDialog
import com.example.ui.messaging.GroupsScreen
import com.example.ui.notifications.ProfileAndSecurityScreen
import com.example.ui.security.AdminPortalScreen
import com.example.ui.security.OwnerDistributionAndInvitesTab
import com.example.ui.security.SuperAdminControlCenterScreen
import com.example.ui.theme.PaperGuardTheme
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InviteAndGroupTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun phoneNormalization_andMasking_handlesValidAndInvalidInputs() {
        assertEquals("+919876543210", InviteSecurityUtils.normalizePhoneToE164("98765 43210"))
        assertEquals("+919876543210", InviteSecurityUtils.normalizePhoneToE164("+91 98765-43210"))
        assertEquals("+14155551234", InviteSecurityUtils.normalizePhoneToE164("+1 (415) 555-1234"))
        assertEquals("+919876543210", InviteSecurityUtils.normalizePhoneToE164("09876543210"))
        assertNull(InviteSecurityUtils.normalizePhoneToE164("123"))
        assertNull(InviteSecurityUtils.normalizePhoneToE164("not-a-phone"))

        val masked = InviteSecurityUtils.maskPhone("+919876543210")
        assertTrue(masked.endsWith("3210"))
        assertTrue(masked.contains("••••"))
        assertFalse(masked.contains("987654"))
    }

    @Test
    fun inviteTokenGeneration_isUniqueHashedAndExtractsFromDeepLink() {
        val t1 = InviteSecurityUtils.generateInviteToken()
        val t2 = InviteSecurityUtils.generateInviteToken()
        assertNotEquals(t1, t2)
        assertTrue(t1.length >= 32)

        val hash1 = InviteSecurityUtils.sha256Hex(t1)
        val hash2 = InviteSecurityUtils.sha256Hex(t2)
        assertEquals(64, hash1.length)
        assertNotEquals(hash1, hash2)
        assertEquals(hash1, InviteSecurityUtils.sha256Hex(t1))

        val webLink = InviteSecurityUtils.buildInviteWebLink(t1)
        assertEquals(t1, InviteSecurityUtils.extractTokenFromUriString(webLink))

        val deepLink = InviteSecurityUtils.buildDeepLink(t1)
        assertTrue(deepLink.startsWith("eliteguard://invite?token="))
        assertEquals(t1, InviteSecurityUtils.extractTokenFromUriString(deepLink))
    }

    @Test
    fun invitationMessageTemplate_containsRequiredEliteGuardCopyAndLink() {
        val token = "AbCdEfGhIjKlMnOpQrStUvWxYz123456"
        val message = InviteSecurityUtils.buildInvitationMessage(token)
        assertTrue(message.contains("ELITE GUARD – You're Invited!"))
        assertTrue(message.contains("Download ELITE GUARD:"))
        assertTrue(message.contains("Join Your Private Group:"))
        assertTrue(message.contains("Install the app, verify your phone number, and open your invitation link to join the group."))
        assertTrue(message.contains(token))
    }

    @Test
    fun cooldownHelper_enforcesDuplicateThrottleWindow() {
        val now = 100_000L
        assertTrue(InviteSecurityUtils.isWithinCooldown(lastActionMs = now - 2_000L, nowMs = now, cooldownMs = 5_000L))
        assertFalse(InviteSecurityUtils.isWithinCooldown(lastActionMs = now - 6_000L, nowMs = now, cooldownMs = 5_000L))
        assertFalse(InviteSecurityUtils.isWithinCooldown(lastActionMs = 0L, nowMs = now, cooldownMs = 5_000L))
    }

    @Test
    fun groupInvitation_effectiveStatus_marksExpiredWhenPastDeadline() {
        val pastInvite = GroupInvitation(
            id = "h1",
            tokenHash = "h1",
            groupId = "g1",
            groupName = "Alpha Security",
            status = InvitationStatus.PENDING.name,
            expiresAt = Timestamp(Date(System.currentTimeMillis() - 60_000L))
        )
        assertEquals(InvitationStatus.EXPIRED, pastInvite.effectiveStatus)

        val activeInvite = pastInvite.copy(
            expiresAt = Timestamp(Date(System.currentTimeMillis() + 3_600_000L))
        )
        assertEquals(InvitationStatus.PENDING, activeInvite.effectiveStatus)
    }

    @Test
    fun contactsAndInvitesScreen_displaysMemberDashboardStatsForAdmin() {
        val admin = UserAccount(
            userId = "admin1",
            displayName = "Commander",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val group = CampusGroup(id = "grp1", name = "Elite Core", adminUid = "admin1", memberUids = listOf("admin1"))
        val stats = MemberDashboardStats(
            totalMembers = 12,
            pendingInvitations = 3,
            acceptedInvitations = 7,
            activeMembers = 10,
            blockedMembers = 2,
            myGroupsCount = 4
        )
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                ContactsAndInvitesScreen(
                    currentUser = admin,
                    groups = listOf(group),
                    invitationsState = UiState.Success(emptyList()),
                    membershipRequestsState = UiState.Success(emptyList()),
                    phoneContacts = emptyList(),
                    contactsLoaded = false,
                    dashboardStats = stats,
                    lastCreatedInvite = null,
                    isBusy = false,
                    onImportContacts = {},
                    onCreateInvitation = { _, _, _, _ -> },
                    onCreateBatchInvitations = { _, _, _ -> },
                    onRevokeInvitation = {},
                    onReviewMembershipRequest = { _, _ -> },
                    onDismissLastCreatedInvite = {},
                    onShowMessage = {},
                    onOpenManualInviteAccept = {}
                )
            }
        }
        composeRule.onNodeWithText("12").assertIsDisplayed()
        composeRule.onNodeWithTag("member_dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_add_contacts_button"))
        composeRule.onNodeWithTag("dashboard_add_contacts_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_invite_members_button").assertIsDisplayed()
    }

    @Test
    fun inviteAcceptAndOtpScreen_showsPhoneOtpPromptWhenUnverified() {
        val user = UserAccount(
            userId = "stud1",
            displayName = "Riya",
            role = UserRole.ACADEMIC_STUDENT.name,
            status = AccountStatus.ACTIVE.name,
            phoneVerified = false
        )
        val invite = GroupInvitation(
            id = "a".repeat(64),
            tokenHash = "a".repeat(64),
            tokenPrefix = "ABCDEF",
            groupId = "grp1",
            groupName = "Cyber Defense Squad",
            invitedPhoneHash = InviteSecurityUtils.hashPhoneE164("+919876543210"),
            invitedPhoneMasked = "+91 •••• 3210",
            invitedByName = "Commander",
            status = InvitationStatus.PENDING.name,
            expiresAt = Timestamp(Date(System.currentTimeMillis() + 3_600_000L))
        )
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                InviteAcceptAndOtpScreen(
                    currentUser = user,
                    rawToken = "dummy_token_1234567890",
                    invitation = invite,
                    lookupError = null,
                    isLoading = false,
                    verificationId = null,
                    otpStatusMessage = null,
                    onSendOtp = { _, _ -> },
                    onVerifyOtpCode = { _, _, _ -> },
                    onAcceptInvitation = { _, _ -> },
                    onDismiss = {}
                )
            }
        }
        assertNotNull(invite.tokenPrefix)
        composeRule.onNodeWithText("Cyber Defense Squad").assertIsDisplayed()
        composeRule.onNodeWithTag("otp_phone_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("send_otp_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun userRole_academicStudent_displaysAsEliteStudentWithoutRenamingEnum() {
        assertEquals("ACADEMIC_STUDENT", UserRole.ACADEMIC_STUDENT.name)
        assertEquals("Elite Student", UserRole.ACADEMIC_STUDENT.label)
        assertEquals(UserRole.ACADEMIC_STUDENT, UserRole.fromRaw("ACADEMIC_STUDENT"))
    }

    @Test
    fun contactActionDialog_showsNormalChatAndGroup_andSelectsAuthorizedGroup() {
        val peer = DirectoryEntry(
            userId = "peer_1",
            displayName = "Kiran Rao",
            department = "Computer Science",
            registerNumber = "CS2026042",
            role = UserRole.ACADEMIC_STUDENT.name,
            status = AccountStatus.ACTIVE.name
        )
        val group = CampusGroup(
            id = "grp_alpha",
            name = "Alpha Elite Squad",
            adminUid = "admin_1",
            memberUids = listOf("admin_1")
        )
        var selectedGroup: CampusGroup? = null
        var normalChatClicks = 0

        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                ContactActionDialog(
                    peer = peer,
                    manageableGroups = listOf(group),
                    onDismiss = {},
                    onNormalChat = { normalChatClicks++ },
                    onSelectGroup = { selectedGroup = it }
                )
            }
        }

        composeRule.onNodeWithText("Elite Student • Computer Science").assertIsDisplayed()
        composeRule.onNodeWithTag("contact_action_normal_chat").assertIsDisplayed()
        composeRule.onNodeWithTag("contact_action_group").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Alpha Elite Squad").assertIsDisplayed()
        composeRule.onNodeWithTag("contact_action_group_row_grp_alpha").performClick()

        assertEquals("grp_alpha", selectedGroup?.id)
        assertEquals(0, normalChatClicks)
    }

    @Test
    fun groupsScreen_createGroupDialog_displaysAndRemovesSelectedMembers() {
        val faculty = UserAccount(
            userId = "fac_1",
            displayName = "Dr. Meera",
            role = UserRole.FACULTY.name,
            status = AccountStatus.ACTIVE.name,
            department = "Cyber Security"
        )
        val peer1 = DirectoryEntry(
            userId = "stud_a",
            displayName = "Arun Kumar",
            registerNumber = "CS101",
            role = UserRole.ACADEMIC_STUDENT.name,
            status = AccountStatus.ACTIVE.name
        )
        val peer2 = DirectoryEntry(
            userId = "stud_b",
            displayName = "Divya Nair",
            registerNumber = "CS102",
            role = UserRole.ELITE_STUDENT.name,
            status = AccountStatus.ACTIVE.name
        )

        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                GroupsScreen(
                    currentUser = faculty,
                    groupsState = UiState.Success(emptyList()),
                    directoryState = UiState.Success(listOf(peer1, peer2)),
                    onCreateGroup = { _, _, _, _, _, _, _, _ -> },
                    onOpenGroupChat = {}
                )
            }
        }

        composeRule.onNodeWithTag("create_group_fab").performClick()
        composeRule.onNodeWithTag("create_group_member_row_stud_a").performScrollTo().performClick()
        composeRule.onNodeWithTag("create_group_member_row_stud_b").performScrollTo().performClick()

        composeRule.onNodeWithText("Selected Members (2)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("remove_selected_member_stud_a").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Selected Members (1)").assertIsDisplayed()
    }

    @Test
    fun institutionalDepartments_containsExactSevenUniqueEntriesAndDeduplicates() {
        val expected = listOf(
            "Computer Science and Engineering (CSE)",
            "Electrical and Electronics Engineering (EEE)",
            "Electronics and Communication Engineering (ECE)",
            "Artificial Intelligence and Data Science (AI & DS)",
            "Artificial Intelligence and Mechine learning (AI & ME)",
            "Information Technology (IT)",
            "Mechanical Engineering (ME)"
        )
        assertEquals(7, InstitutionalDepartments.STANDARD_NAMES.size)
        assertEquals(expected, InstitutionalDepartments.STANDARD_NAMES)
        assertEquals(7, InstitutionalDepartments.STANDARD_NAMES.distinct().size)

        val dupes = listOf(
            Department(id = "d1", name = "Computer Science and Engineering (CSE)", code = "CSE"),
            Department(id = "d2", name = "computer science and engineering (cse)", code = "cse"),
            Department(id = "d3", name = "Mechanical Engineering (ME)", code = "ME")
        )
        val deduped = InstitutionalDepartments.deduplicate(dupes)
        assertEquals(2, deduped.size)
    }

    @Test
    fun userRoles_preserveEnumNamesAndMapToFinalDisplayLabels() {
        assertEquals("SUPER_ADMIN", UserRole.SUPER_ADMIN.name)
        assertEquals("Owner", UserRole.SUPER_ADMIN.label)
        assertEquals("FACULTY", UserRole.FACULTY.name)
        assertEquals("Admin", UserRole.FACULTY.label)
        assertEquals("ELITE_STUDENT", UserRole.ELITE_STUDENT.name)
        assertEquals("Elite Student", UserRole.ELITE_STUDENT.label)
        assertEquals("ACADEMIC_STUDENT", UserRole.ACADEMIC_STUDENT.name)
        assertEquals("Elite Student", UserRole.ACADEMIC_STUDENT.label)
    }

    @Test
    fun ownerPortal_deniesNonOwnerAndRendersForPrimaryOwner() {
        val nonOwner = UserAccount(
            userId = "fake_owner",
            displayName = "Impostor",
            email = "impostor@campus.edu",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                SuperAdminControlCenterScreen(
                    currentUser = nonOwner,
                    systemSettings = SystemSettings(),
                    allUsersState = UiState.Success(emptyList()),
                    groups = emptyList(),
                    papers = emptyList(),
                    securityEvents = emptyList(),
                    accessLogs = emptyList(),
                    devices = emptyList(),
                    departments = emptyList(),
                    auditLogs = emptyList(),
                    onUpdateUserGovernance = { _, _, _ -> },
                    onToggleEmergencyLock = { _, _ -> },
                    onCreateDepartment = { _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("owner_portal_access_denied").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_portal_screen").assertDoesNotExist()
    }

    @Test
    fun ownerPortal_rendersDepartmentStatisticsForVerifiedPrimaryOwner() {
        val primaryOwner = UserAccount(
            userId = "owner_1",
            displayName = "Primary Owner",
            email = "pungudiselvam@gmail.com",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                SuperAdminControlCenterScreen(
                    currentUser = primaryOwner,
                    systemSettings = SystemSettings(),
                    allUsersState = UiState.Success(listOf(primaryOwner)),
                    groups = emptyList(),
                    papers = emptyList(),
                    securityEvents = emptyList(),
                    accessLogs = emptyList(),
                    devices = emptyList(),
                    departments = emptyList(),
                    auditLogs = emptyList(),
                    onUpdateUserGovernance = { _, _, _ -> },
                    onToggleEmergencyLock = { _, _ -> },
                    onCreateDepartment = { _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("owner_portal_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Total Administrators").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Department Statistics").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun adminPortal_deniesStudentAndShowsOnlyManagedGroupsForAdmin() {
        val student = UserAccount(
            userId = "stud_1",
            displayName = "Student",
            email = "stud@campus.edu",
            role = UserRole.ACADEMIC_STUDENT.name,
            status = AccountStatus.ACTIVE.name
        )
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                AdminPortalScreen(
                    currentUser = student,
                    groups = emptyList(),
                    invitations = emptyList(),
                    onOpenGroupsTab = {},
                    onOpenContactsTab = {},
                    onOpenGroupChat = {},
                    onSendAnnouncement = { _, _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("admin_portal_access_denied").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_portal_screen").assertDoesNotExist()
    }

    @Test
    fun adminPortal_forAppointedAdminDisplaysOnlyAuthorizedGroups() {
        val adminA = UserAccount(
            userId = "admin_a",
            displayName = "Admin Alpha",
            email = "admina@campus.edu",
            department = "Computer Science and Engineering (CSE)",
            role = UserRole.FACULTY.name,
            status = AccountStatus.ACTIVE.name
        )
        val groupAlpha = CampusGroup(
            id = "grp_alpha",
            name = "Group Alpha",
            department = "Computer Science and Engineering (CSE)",
            adminUid = "admin_a",
            memberUids = listOf("admin_a", "stud_1")
        )
        val groupBeta = CampusGroup(
            id = "grp_beta",
            name = "Group Beta",
            department = "Mechanical Engineering (ME)",
            adminUid = "admin_b",
            memberUids = listOf("admin_b", "stud_2")
        )
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                AdminPortalScreen(
                    currentUser = adminA,
                    groups = listOf(groupAlpha, groupBeta),
                    invitations = emptyList(),
                    onOpenGroupsTab = {},
                    onOpenContactsTab = {},
                    onOpenGroupChat = {},
                    onSendAnnouncement = { _, _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("admin_portal_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_portal_screen")
            .performScrollToNode(hasTestTag("admin_portal_group_card_grp_alpha"))
        composeRule.onNodeWithTag("admin_portal_group_card_grp_alpha").assertIsDisplayed()
        composeRule.onNodeWithText("Group Beta").assertDoesNotExist()
    }

    @Test
    fun campusGroup_sharingPermission_enforcesThreeTierRulesAndLegacyFallback() {
        val ownerOnlyGroup = CampusGroup(
            id = "g1",
            adminUid = "owner_1",
            additionalAdminUids = listOf("admin_1"),
            memberUids = listOf("owner_1", "admin_1", "member_1"),
            sharingPermission = SharingPermission.OWNER_ONLY.name
        )
        assertTrue(ownerOnlyGroup.canUserShare("owner_1"))
        assertFalse(ownerOnlyGroup.canUserShare("admin_1"))
        assertFalse(ownerOnlyGroup.canUserShare("member_1"))

        val ownerAndAdminsGroup = ownerOnlyGroup.copy(sharingPermission = SharingPermission.OWNER_AND_ADMINS.name)
        assertTrue(ownerAndAdminsGroup.canUserShare("owner_1"))
        assertTrue(ownerAndAdminsGroup.canUserShare("admin_1"))
        assertFalse(ownerAndAdminsGroup.canUserShare("member_1"))

        val allMembersGroup = ownerOnlyGroup.copy(sharingPermission = SharingPermission.ALL_MEMBERS.name)
        assertTrue(allMembersGroup.canUserShare("member_1"))

        // Legacy fallback when sharingPermission is blank
        val legacyAdminOnly = CampusGroup(
            id = "g_legacy",
            adminUid = "owner_1",
            memberUids = listOf("owner_1", "member_1"),
            adminOnlyMessaging = true,
            sharingPermission = ""
        )
        assertEquals(SharingPermission.OWNER_AND_ADMINS, legacyAdminOnly.effectiveSharingPermission)
    }

    @Test
    fun protectedOwnerProfile_restrictsEditingToOwnerAndExplicitlyAuthorizedAdmins() {
        val ownerProfile = UserAccount(
            userId = "owner_1",
            displayName = "Owner",
            email = "pungudiselvam@gmail.com",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name,
            profileEditAuthorizedUids = listOf("delegated_admin")
        )
        assertTrue(ownerProfile.canEditProtectedProfile("owner_1", actorIsPrimaryOwner = true))
        assertTrue(ownerProfile.canEditProtectedProfile("delegated_admin", actorIsPrimaryOwner = false))
        assertFalse(ownerProfile.canEditProtectedProfile("other_admin", actorIsPrimaryOwner = false))
        assertFalse(ownerProfile.canEditProtectedProfile("student_1", actorIsPrimaryOwner = false))

        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                ProfileAndSecurityScreen(
                    currentUser = ownerProfile,
                    devicesState = UiState.Success(emptyList()),
                    auditLogsState = UiState.Success(emptyList()),
                    darkTheme = true,
                    onToggleTheme = {},
                    onRotateKeys = {},
                    onRevokeDevice = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.onNodeWithTag("protected_owner_profile_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_profile_button").assertIsDisplayed()
    }

    @Test
    fun groupSettingsDialog_displaysThreeTierSharingAndOwnerDeleteControls() {
        val owner = UserAccount(
            userId = "owner_1",
            displayName = "Owner",
            email = "pungudiselvam@gmail.com",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val group = CampusGroup(
            id = "grp_settings",
            name = "Security Council",
            adminUid = "owner_1",
            memberUids = listOf("owner_1", "stud_1"),
            sharingPermission = SharingPermission.OWNER_AND_ADMINS.name
        )
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                GroupInfoSettingsDialog(
                    currentUser = owner,
                    group = group,
                    directory = listOf(
                        DirectoryEntry(userId = "stud_1", displayName = "Arun", role = UserRole.ACADEMIC_STUDENT.name)
                    ),
                    securityEvents = emptyList(),
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("group_sharing_owner_only").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("group_sharing_owner_and_admins").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("group_sharing_all_members").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("group_archive_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("group_delete_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun appRelease_validatesHttpsUrlsAndNeverAcceptsInsecureLinks() {
        assertTrue(InviteSecurityUtils.isValidHttpsUrl("https://github.com/org/elite-guard/releases/download/v1.0/app.apk"))
        assertFalse(InviteSecurityUtils.isValidHttpsUrl("http://insecure.example.com/app.apk"))
        assertFalse(InviteSecurityUtils.isValidHttpsUrl("https://example.com/with space.apk"))
        assertFalse(InviteSecurityUtils.isValidHttpsUrl(""))

        val unconfigured = AppRelease(versionName = "1.0.0", apkDownloadUrl = "")
        assertFalse(unconfigured.hasValidApkUrl)
        assertFalse(unconfigured.hasValidIosUrl)

        val configured = AppRelease(
            versionName = "1.2.0",
            apkDownloadUrl = "https://github.com/org/elite-guard/releases/download/v1.2.0/app.apk",
            iosDistributionUrl = "https://testflight.apple.com/join/eliteguard"
        )
        assertTrue(configured.hasValidApkUrl)
        assertTrue(configured.hasValidIosUrl)
    }

    @Test
    fun groupInvitation_tracksMultiUseRemainingExhaustedExpiredAndRevoked() {
        val now = System.currentTimeMillis()
        val futureTs = Timestamp(Date(now + 3_600_000L))
        val pastTs = Timestamp(Date(now - 60_000L))

        val multiActive = GroupInvitation(
            id = "m1",
            tokenHash = "m1",
            groupId = "g1",
            groupName = "Alpha",
            status = InvitationStatus.PENDING.name,
            maxUses = 5,
            useCount = 2,
            expiresAt = futureTs
        )
        assertEquals(3, multiActive.remainingUses)
        assertFalse(multiActive.isExhausted)
        assertTrue(multiActive.canBeRedeemed(now))

        val multiExhausted = multiActive.copy(useCount = 5)
        assertEquals(0, multiExhausted.remainingUses)
        assertTrue(multiExhausted.isExhausted)
        assertEquals(InvitationStatus.ACCEPTED, multiExhausted.effectiveStatus)
        assertFalse(multiExhausted.canBeRedeemed(now))

        val revoked = multiActive.copy(status = InvitationStatus.REVOKED.name)
        assertEquals(InvitationStatus.REVOKED, revoked.effectiveStatus)
        assertFalse(revoked.canBeRedeemed(now))

        val expired = multiActive.copy(expiresAt = pastTs)
        assertEquals(InvitationStatus.EXPIRED, expired.effectiveStatus)
        assertFalse(expired.canBeRedeemed(now))
    }

    @Test
    fun smartInviteMessageTemplate_includesOfficialApkAndIosLinksWhenProvided() {
        val msg = InviteSecurityUtils.buildInvitationMessage(
            rawToken = "token_1234567890_abcdef",
            apkDownloadUrl = "https://github.com/org/eg/releases/download/v1.2/eg.apk",
            iosDistributionUrl = "https://testflight.apple.com/join/egtest"
        )
        assertTrue(msg.contains("ELITE GUARD – You're Invited!"))
        assertTrue(msg.contains("Download ELITE GUARD:"))
        assertTrue(msg.contains("https://github.com/org/eg/releases/download/v1.2/eg.apk"))
        assertTrue(msg.contains("iOS App (TestFlight / App Store):"))
        assertTrue(msg.contains("https://testflight.apple.com/join/egtest"))
        assertTrue(msg.contains("Join Your Private Group:"))
        assertTrue(msg.contains("token_1234567890_abcdef"))
    }

    @Test
    fun contactsAndInvitesScreen_displaysDownloadCardAndGenerateInvitationControls() {
        val admin = UserAccount(
            userId = "admin1",
            displayName = "Owner",
            email = "pungudiselvam@gmail.com",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val group = CampusGroup(id = "grp1", name = "Elite Core", adminUid = "admin1", memberUids = listOf("admin1"))
        val release = AppRelease(
            versionName = "1.2.0",
            versionCode = 2,
            apkDownloadUrl = "https://github.com/org/eg/releases/download/v1.2.0/app.apk",
            fileSizeLabel = "28 MB"
        )
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                ContactsAndInvitesScreen(
                    currentUser = admin,
                    groups = listOf(group),
                    invitationsState = UiState.Success(emptyList()),
                    membershipRequestsState = UiState.Success(emptyList()),
                    phoneContacts = emptyList(),
                    contactsLoaded = false,
                    dashboardStats = MemberDashboardStats(),
                    lastCreatedInvite = null,
                    isBusy = false,
                    latestAppRelease = release,
                    onImportContacts = {},
                    onCreateInvitation = { _, _, _, _ -> },
                    onCreateBatchInvitations = { _, _, _ -> },
                    onRevokeInvitation = {},
                    onReviewMembershipRequest = { _, _ -> },
                    onDismissLastCreatedInvite = {},
                    onShowMessage = {},
                    onOpenManualInviteAccept = {}
                )
            }
        }
        composeRule.onNodeWithTag("app_download_card").assertIsDisplayed()
        composeRule.onNodeWithTag("download_apk_button").assertIsDisplayed()
        composeRule.onNodeWithTag("contacts_tab_contacts").performClick()
        composeRule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction())[0]
            .performScrollToNode(hasTestTag("invite_phone_restrict_switch"))
        composeRule.onNodeWithTag("invite_phone_restrict_switch").assertIsDisplayed()
    }

    @Test
    fun ownerDistributionAndInvitesTab_rendersReleaseFormInviteAndUsageHistory() {
        val invite = GroupInvitation(
            id = "a".repeat(64),
            tokenHash = "a".repeat(64),
            tokenPrefix = "SMART1",
            groupId = "g1",
            groupName = "Alpha Squad",
            invitedContactName = "Open Invite",
            invitedPhoneMasked = "Any verified phone",
            invitedByName = "Owner",
            status = InvitationStatus.PENDING.name,
            maxUses = 5,
            useCount = 1,
            expiresAt = Timestamp(Date(System.currentTimeMillis() + 3_600_000L))
        )
        val usage = InvitationUsage(
            id = "u1",
            tokenHash = "a".repeat(64),
            groupId = "g1",
            groupName = "Alpha Squad",
            userId = "stud1",
            userName = "Riya",
            phoneMasked = "+91 •••• 1234",
            platform = "ANDROID"
        )
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                OwnerDistributionAndInvitesTab(
                    latestAppRelease = AppRelease(versionName = "1.2.0", versionCode = 2),
                    invitations = listOf(invite),
                    invitationUsages = listOf(usage),
                    onPublishAppRelease = { _, _, _, _, _, _, _, _ -> },
                    onRevokeInvitation = {},
                    onShowMessage = {}
                )
            }
        }
        composeRule.onNodeWithTag("owner_invites_and_apk_tab").assertIsDisplayed()
        composeRule.onNodeWithTag("release_apk_url_input").assertIsDisplayed()
        composeRule.onNodeWithTag("publish_release_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("owner_invites_and_apk_tab")
            .performScrollToNode(hasTestTag("owner_revoke_invite_${invite.id}"))
        composeRule.onNodeWithTag("owner_revoke_invite_${invite.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_invites_and_apk_tab")
            .performScrollToNode(androidx.compose.ui.test.hasText("Riya joined Alpha Squad"))
        composeRule.onNodeWithText("Riya joined Alpha Squad").assertIsDisplayed()
    }

    @Test
    fun ownerConfig_setsNewPrimaryOwnerAndPreservesTransitionFallback() {
        assertEquals("tamizharasuselvaraj08@gmail.com", OwnerConfig.PRIMARY_OWNER_EMAIL)
        assertTrue(OwnerConfig.isPrimaryOwnerEmail("tamizharasuselvaraj08@gmail.com"))
        assertTrue(OwnerConfig.isPrimaryOwnerEmail("TamizharasuSelvaraj08@gmail.com"))
        assertFalse(OwnerConfig.isPrimaryOwnerEmail("pungudiselvam@gmail.com"))

        assertTrue(OwnerConfig.isAuthorizedOwnerEmail("tamizharasuselvaraj08@gmail.com"))
        assertTrue(OwnerConfig.isAuthorizedOwnerEmail("pungudiselvam@gmail.com"))
        assertFalse(OwnerConfig.isAuthorizedOwnerEmail("unauthorized@gmail.com"))
    }

    @Test
    fun ownerPortal_rendersForNewPrimaryOwnerTamizharasu() {
        val newOwner = UserAccount(
            userId = "new_owner_1",
            displayName = "Tamizharasu",
            email = "tamizharasuselvaraj08@gmail.com",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        assertTrue(newOwner.isPrimaryOwnerAccount)
        composeRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                SuperAdminControlCenterScreen(
                    currentUser = newOwner,
                    systemSettings = SystemSettings(),
                    allUsersState = UiState.Success(listOf(newOwner)),
                    groups = emptyList(),
                    papers = emptyList(),
                    securityEvents = emptyList(),
                    accessLogs = emptyList(),
                    devices = emptyList(),
                    departments = emptyList(),
                    auditLogs = emptyList(),
                    onUpdateUserGovernance = { _, _, _ -> },
                    onToggleEmergencyLock = { _, _ -> },
                    onCreateDepartment = { _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("owner_portal_screen").assertIsDisplayed()
    }
}
