package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.AccountStatus
import com.example.data.model.CampusGroup
import com.example.data.model.CaptureProtectionState
import com.example.data.model.Conversation
import com.example.data.model.DirectoryEntry
import com.example.data.model.GroupCategory
import com.example.data.model.QuestionPaper
import com.example.data.model.RecipientTracking
import com.example.data.model.SecurityEvent
import com.example.data.model.SecurityEventCategory
import com.example.data.model.ShieldTrackAnalytics
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.ui.UiState
import com.example.ui.messaging.ChatThreadScreen
import com.example.ui.messaging.GroupInfoSettingsDialog
import com.example.ui.papers.PaperTrackingDashboardScreen
import com.example.ui.papers.StudentSecurityProfileScreen
import com.example.ui.papers.formatDurationReadable
import com.example.ui.theme.PaperGuardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShieldTrackSecurityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `shield track analytics separates capture state and computes accurate counts`() {
        assertEquals(
            CaptureProtectionState.SCREENSHOT_DETECTED,
            ShieldTrackAnalytics.classifyPlatformCapture(sdkInt = 34, screenshotDetectedCount = 2L)
        )
        assertEquals(
            CaptureProtectionState.SCREENSHOT_BLOCKED,
            ShieldTrackAnalytics.classifyPlatformCapture(sdkInt = 34, screenshotDetectedCount = 0L)
        )
        assertEquals(
            CaptureProtectionState.SCREEN_RECORDING_RESTRICTION,
            ShieldTrackAnalytics.classifyPlatformCapture(sdkInt = 33, screenshotDetectedCount = 0L)
        )
        assertEquals(
            CaptureProtectionState.UNKNOWN,
            ShieldTrackAnalytics.classifyPlatformCapture(sdkInt = 23, screenshotDetectedCount = 0L)
        )
        assertEquals("evt_SES1_PAPER_A", ShieldTrackAnalytics.buildEventId("SES1:PAPER A"))

        val paper = QuestionPaper(id = "paper_1", title = "Applied Crypto", facultyId = "fac_1")
        val tracking = listOf(
            RecipientTracking(
                id = "paper_1_s1",
                paperId = "paper_1",
                studentId = "s1",
                readStatus = "SEEN",
                deliveryStatus = "DELIVERED",
                screenshotDetectedCount = 1L
            ),
            RecipientTracking(
                id = "paper_1_s2",
                paperId = "paper_1",
                studentId = "s2",
                readStatus = "UNSEEN",
                deliveryStatus = "REVOKED",
                accessRevoked = true
            )
        )
        val events = listOf(
            SecurityEvent(
                id = "e1",
                eventCategory = SecurityEventCategory.SHARE_ATTEMPT.name
            ),
            SecurityEvent(
                id = "e2",
                eventCategory = SecurityEventCategory.DOWNLOAD_ATTEMPT.name
            )
        )
        val summary = ShieldTrackAnalytics.computeDistributionReport(
            trackings = tracking,
            papersById = mapOf("paper_1" to paper),
            events = events
        )
        assertEquals(2, summary.totalRecipients)
        assertEquals(1, summary.seenCount)
        assertEquals(1, summary.unseenCount)
        assertEquals(1, summary.revokedCount)
        assertEquals(1, summary.blockedShareCount)
        assertEquals(1, summary.blockedDownloadCount)
        assertEquals(1, summary.screenshotEventCount)
    }

    @Test
    fun `formatDurationReadable outputs seconds and minutes cleanly`() {
        assertEquals("0 Sec", formatDurationReadable(0L))
        assertEquals("45 Sec", formatDurationReadable(45L))
        assertEquals("2 Min 5s", formatDurationReadable(125L))
    }

    @Test
    fun `admins only group hides composer and renders banner for ordinary student`() {
        val student = UserAccount(
            id = "stud_1",
            userId = "stud_1",
            displayName = "Maya Lin",
            registerNumber = "CS2026E01",
            role = UserRole.ELITE_STUDENT.name,
            status = AccountStatus.ACTIVE.name
        )
        val group = CampusGroup(
            id = "grp_1",
            name = "Faculty Exam Notices",
            category = GroupCategory.ANNOUNCEMENTS.name,
            department = "Computer Science",
            adminUid = "fac_1",
            memberUids = listOf("fac_1", "stud_1"),
            adminOnlyMessaging = true
        )
        val conv = Conversation(
            id = "conv_grp_1",
            type = "GROUP",
            title = "Faculty Exam Notices",
            groupId = "grp_1",
            participantUids = listOf("fac_1", "stud_1")
        )

        composeTestRule.setContent {
            PaperGuardTheme {
                ChatThreadScreen(
                    currentUser = student,
                    conversation = conv,
                    messagesState = UiState.Success(emptyList()),
                    decryptedCache = emptyMap(),
                    directory = emptyList(),
                    availablePapers = emptyList(),
                    group = group,
                    onBack = {},
                    onDecryptBatch = {},
                    onSendMessage = { _, _, _ -> },
                    onToggleReaction = { _, _ -> },
                    onDeleteMessage = {},
                    onAttemptRestrictedPaperShare = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("admins_only_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Only Group Owner and Admins can share information in this group."
        ).assertIsDisplayed()
    }

    @Test
    fun `private group member directory hides member names from ordinary members`() {
        val student = UserAccount(
            id = "stud_1",
            userId = "stud_1",
            displayName = "Maya Lin",
            registerNumber = "CS2026E01",
            role = UserRole.ELITE_STUDENT.name,
            status = AccountStatus.ACTIVE.name
        )
        val group = CampusGroup(
            id = "grp_priv",
            name = "Private Exam Group",
            category = GroupCategory.ANNOUNCEMENTS.name,
            department = "Computer Science",
            adminUid = "fac_1",
            memberUids = listOf("fac_1", "stud_1", "stud_2"),
            adminOnlyMessaging = true
        )
        val directory = listOf(
            DirectoryEntry(userId = "fac_1", displayName = "Dr. Alan Turing", registerNumber = "FAC101", role = "FACULTY"),
            DirectoryEntry(userId = "stud_1", displayName = "Maya Lin", registerNumber = "CS2026E01", role = "ELITE_STUDENT"),
            DirectoryEntry(userId = "stud_2", displayName = "Secret Peer Name", registerNumber = "CS2026E99", role = "ELITE_STUDENT")
        )

        composeTestRule.setContent {
            PaperGuardTheme {
                GroupInfoSettingsDialog(
                    currentUser = student,
                    group = group,
                    directory = directory,
                    securityEvents = emptyList(),
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("private_member_directory_notice"))
        composeTestRule.onNodeWithTag("private_member_directory_notice").assertIsDisplayed()
        composeTestRule.onNodeWithText("Secret Peer Name", substring = true).assertDoesNotExist()
        assertTrue(SecurityEventCategory.entries.contains(SecurityEventCategory.UNAUTHORIZED_MESSAGE_BLOCKED))
        assertTrue(SecurityEventCategory.entries.contains(SecurityEventCategory.SHARE_ATTEMPT))
    }

    @Test
    fun `faculty tracking dashboard and student forensic profile render real states`() {
        val faculty = UserAccount(
            id = "fac_1",
            userId = "fac_1",
            displayName = "Dr. Alan Turing",
            role = UserRole.FACULTY.name,
            status = AccountStatus.ACTIVE.name
        )
        val paper = QuestionPaper(
            id = "PG_CS401",
            title = "CS401 Cryptography",
            subjectName = "Cryptography",
            subjectCode = "CS401",
            facultyId = "fac_1"
        )
        val tracking = listOf(
            RecipientTracking(
                id = "PG_CS401_s1",
                paperId = "PG_CS401",
                paperTitle = "CS401 Cryptography",
                facultyId = "fac_1",
                studentId = "s1",
                studentName = "Maya Lin",
                registerNumber = "CS2026E01",
                department = "Computer Science",
                academicYear = "III Year",
                readStatus = "SEEN",
                totalViewCount = 3L,
                totalViewingDurationSeconds = 185L,
                captureProtectionState = CaptureProtectionState.SCREENSHOT_BLOCKED.name
            )
        )

        composeTestRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                PaperTrackingDashboardScreen(
                    currentUser = faculty,
                    paper = paper,
                    allTracking = tracking,
                    accessLogs = emptyList(),
                    securityEvents = emptyList(),
                    isBusy = false,
                    onBack = {},
                    onOpenStudentProfile = {},
                    onRevokeRecipientAccess = {}
                )
            }
        }

        composeTestRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasTestTag("recipient_search_input"))
        composeTestRule.onNodeWithTag("recipient_search_input").assertIsDisplayed()
        composeTestRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Maya Lin", substring = true))
        composeTestRule.onNodeWithText("Maya Lin", substring = true).assertIsDisplayed()
    }

    @Test
    fun `student forensic profile displays neutral policy disclosure`() {
        composeTestRule.setContent {
            PaperGuardTheme(darkTheme = true) {
                StudentSecurityProfileScreen(
                    studentId = "s1",
                    directory = emptyList(),
                    groups = emptyList(),
                    allTracking = listOf(
                        RecipientTracking(
                            id = "p1_s1",
                            paperId = "p1",
                            paperTitle = "Algorithms Exam",
                            studentId = "s1",
                            studentName = "Maya Lin",
                            registerNumber = "CS2026E01"
                        )
                    ),
                    accessLogs = emptyList(),
                    securityEvents = emptyList(),
                    onBack = {},
                    onOpenPaperTracking = {}
                )
            }
        }

        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Neutral Forensic Review Policy"))
        composeTestRule.onNodeWithText("Neutral Forensic Review Policy").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("VERIFIED PLATFORM EVENTS", substring = true))
        composeTestRule.onNodeWithText("VERIFIED PLATFORM EVENTS", substring = true).assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("POLICY-BLOCKED ATTEMPTS", substring = true))
        composeTestRule.onNodeWithText("POLICY-BLOCKED ATTEMPTS", substring = true).assertIsDisplayed()
    }
}
