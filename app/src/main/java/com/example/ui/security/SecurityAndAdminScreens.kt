package com.example.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatus
import com.example.data.model.AppRelease
import com.example.data.model.AuditLog
import com.example.data.model.CampusGroup
import com.example.data.model.Department
import com.example.data.model.GroupInvitation
import com.example.data.model.InstitutionalDepartments
import com.example.data.model.DirectoryEntry
import com.example.data.model.Investigation
import com.example.data.model.InvestigationStatus
import com.example.data.model.InvitationUsage
import com.example.data.model.PaperAccessLog
import com.example.data.model.PaperStatus
import com.example.data.model.QuestionPaper
import com.example.data.model.RecipientTracking
import com.example.data.model.SecurityEvent
import com.example.data.model.SecurityEventCategory
import com.example.data.model.SecuritySeverity
import com.example.data.model.ShieldTrackAnalytics
import com.example.data.model.SystemSettings
import com.example.data.model.UserAccount
import com.example.data.model.UserDevice
import com.example.data.model.UserRole
import com.example.ui.UiState
import com.example.ui.components.ContentProtectionPolicyBanner
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.InvestigationStatusBadge
import com.example.ui.components.RoleBadge
import com.example.ui.components.SecurityMetricCard
import com.example.ui.components.SeverityBadge
import com.example.ui.components.formatTimestampShort
import com.example.ui.papers.formatDurationReadable
import com.example.ui.theme.ChampagneGoldBorder
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.IvorySurface
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedBorder
import com.example.ui.theme.MutedRedSoft
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.SoftAmberBorder
import com.example.ui.theme.SoftAmberSoft
import com.example.ui.theme.SoftBeigeBorder
import com.example.ui.theme.WarmGrey
import com.example.ui.theme.WarmTaupe
import com.example.ui.theme.WarmWhiteCard

@Composable
fun FacultyInvestigationCenterScreen(
    currentUser: UserAccount,
    securityEventsState: UiState<List<SecurityEvent>>,
    investigationsState: UiState<List<Investigation>>,
    papers: List<QuestionPaper>,
    recipientTrackings: List<RecipientTracking>,
    accessLogs: List<PaperAccessLog>,
    directory: List<DirectoryEntry>,
    initialTab: Int = 0,
    onOpenPaperTracking: (String) -> Unit,
    onOpenStudentProfile: (String) -> Unit,
    onUpdateInvestigation: (Investigation, InvestigationStatus, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var activeInvestigation by remember { mutableStateOf<Investigation?>(null) }

    // Section 11 Filters for PDF Distribution Tracker
    var distSearch by remember { mutableStateOf("") }
    var selectedDept by remember { mutableStateOf("All") }
    var selectedYear by remember { mutableStateOf("All") }
    var selectedSubject by remember { mutableStateOf("All") }
    var selectedPaperId by remember { mutableStateOf("All") }
    var selectedDateWindow by remember { mutableStateOf("All Dates") }
    var selectedEventFilter by remember { mutableStateOf("All Events") }

    val events = (securityEventsState as? UiState.Success)?.data ?: emptyList()
    val investigations = (investigationsState as? UiState.Success)?.data ?: emptyList()
    val papersById = remember(papers) { papers.associateBy { it.id } }

    val departments = remember(papers, recipientTrackings) {
        listOf("All") + (papers.map { it.department } + recipientTrackings.map { it.department })
            .filter { it.isNotBlank() }.distinct().sorted()
    }
    val academicYears = remember(papers, recipientTrackings) {
        listOf("All") + (papers.map { it.academicYear } + recipientTrackings.map { it.academicYear })
            .filter { it.isNotBlank() }.distinct().sorted()
    }
    val subjects = remember(papers) {
        listOf("All") + papers.map { it.subjectName }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val nowMillis = remember(recipientTrackings, events) { System.currentTimeMillis() }
    val windowCutoff = remember(selectedDateWindow, nowMillis) {
        when (selectedDateWindow) {
            "Today" -> nowMillis - 24L * 60L * 60L * 1000L
            "Last 7 Days" -> nowMillis - 7L * 24L * 60L * 60L * 1000L
            else -> 0L
        }
    }

    val filteredEvents = remember(
        events, papersById, distSearch, selectedDept, selectedYear, selectedSubject, selectedPaperId, windowCutoff, selectedEventFilter
    ) {
        events.filter { evt ->
            val paper = papersById[evt.paperId]
            val matchesSearch = distSearch.isBlank() ||
                evt.studentName.contains(distSearch, ignoreCase = true) ||
                evt.registerNumber.contains(distSearch, ignoreCase = true) ||
                evt.paperTitle.contains(distSearch, ignoreCase = true)
            val matchesDept = selectedDept == "All" || evt.department == selectedDept || paper?.department == selectedDept
            val matchesYear = selectedYear == "All" || evt.academicYear == selectedYear || paper?.academicYear == selectedYear
            val matchesSubject = selectedSubject == "All" || paper?.subjectName == selectedSubject
            val matchesPaper = selectedPaperId == "All" || evt.paperId == selectedPaperId
            val matchesDate = windowCutoff == 0L || (evt.createdAt?.toDate()?.time ?: nowMillis) >= windowCutoff
            val matchesEvtType = when (selectedEventFilter) {
                "Share Blocked" -> evt.parsedCategory in setOf(
                    SecurityEventCategory.SHARE_ATTEMPT,
                    SecurityEventCategory.FORWARD_BLOCKED
                )
                "Download Blocked" -> evt.parsedCategory in setOf(
                    SecurityEventCategory.DOWNLOAD_ATTEMPT,
                    SecurityEventCategory.DOWNLOAD_BLOCKED,
                    SecurityEventCategory.PRINT_BLOCKED
                )
                "Screenshot" -> evt.parsedCategory in setOf(
                    SecurityEventCategory.SCREENSHOT_EVENT,
                    SecurityEventCategory.SCREENSHOT_DETECTED
                )
                "Access Violation" -> evt.parsedCategory in setOf(
                    SecurityEventCategory.ACCESS_VIOLATION,
                    SecurityEventCategory.ACCESS_BLOCKED,
                    SecurityEventCategory.UNAUTHORIZED_MESSAGE_BLOCKED,
                    SecurityEventCategory.UNAUTHORIZED_ATTACHMENT_BLOCKED
                )
                else -> true
            }
            matchesSearch && matchesDept && matchesYear && matchesSubject && matchesPaper && matchesDate && matchesEvtType
        }
    }

    val filteredTrackings = remember(
        recipientTrackings, papersById, distSearch, selectedDept, selectedYear, selectedSubject, selectedPaperId, windowCutoff, selectedEventFilter
    ) {
        recipientTrackings.filter { tr ->
            val paper = papersById[tr.paperId]
            val matchesSearch = distSearch.isBlank() ||
                tr.studentName.contains(distSearch, ignoreCase = true) ||
                tr.registerNumber.contains(distSearch, ignoreCase = true) ||
                tr.paperTitle.contains(distSearch, ignoreCase = true)
            val matchesDept = selectedDept == "All" || tr.department == selectedDept || paper?.department == selectedDept
            val matchesYear = selectedYear == "All" || tr.academicYear == selectedYear || paper?.academicYear == selectedYear
            val matchesSubject = selectedSubject == "All" || paper?.subjectName == selectedSubject
            val matchesPaper = selectedPaperId == "All" || tr.paperId == selectedPaperId
            val matchesDate = windowCutoff == 0L || (tr.createdAt?.toDate()?.time ?: nowMillis) >= windowCutoff
            val matchesEvtType = when (selectedEventFilter) {
                "Share Blocked" -> tr.blockedShareAttempts > 0L
                "Download Blocked" -> tr.blockedDownloadAttempts > 0L
                "Screenshot" -> tr.screenshotDetectedCount > 0L
                "Access Violation" -> tr.accessRevoked
                else -> true
            }
            matchesSearch && matchesDept && matchesYear && matchesSubject && matchesPaper && matchesDate && matchesEvtType
        }
    }

    val filteredPapers = remember(papers, selectedDept, selectedYear, selectedSubject, selectedPaperId, distSearch, filteredTrackings) {
        val trackingPaperIds = filteredTrackings.map { it.paperId }.toSet()
        papers.filter { p ->
            val matchesDept = selectedDept == "All" || p.department == selectedDept
            val matchesYear = selectedYear == "All" || p.academicYear == selectedYear
            val matchesSubject = selectedSubject == "All" || p.subjectName == selectedSubject
            val matchesPaper = selectedPaperId == "All" || p.id == selectedPaperId
            val matchesSearch = distSearch.isBlank() ||
                p.title.contains(distSearch, ignoreCase = true) ||
                p.subjectName.contains(distSearch, ignoreCase = true) ||
                p.id in trackingPaperIds
            matchesDept && matchesYear && matchesSubject && matchesPaper && matchesSearch
        }
    }

    val distReport = remember(filteredTrackings, papersById, filteredEvents, nowMillis) {
        ShieldTrackAnalytics.computeDistributionReport(
            trackings = filteredTrackings,
            papersById = papersById,
            events = filteredEvents,
            nowMillis = nowMillis
        )
    }

    val screenshotEvents = remember(events) {
        events.filter {
            it.parsedCategory in setOf(
                SecurityEventCategory.SCREENSHOT_EVENT,
                SecurityEventCategory.SCREENSHOT_DETECTED
            )
        }
    }
    val shareEvents = remember(events) {
        events.filter {
            it.parsedCategory in setOf(
                SecurityEventCategory.SHARE_ATTEMPT,
                SecurityEventCategory.FORWARD_BLOCKED
            )
        }
    }
    val downloadEvents = remember(events) {
        events.filter {
            it.parsedCategory in setOf(
                SecurityEventCategory.DOWNLOAD_ATTEMPT,
                SecurityEventCategory.DOWNLOAD_BLOCKED,
                SecurityEventCategory.PRINT_BLOCKED
            )
        }
    }
    val totalShareAttempts = distReport.confirmedAuthorizedCount + shareEvents.size
    val studentsInDirectory = remember(directory, recipientTrackings, distSearch) {
        val trackedIds = recipientTrackings.map { it.studentId }.toSet()
        directory.filter {
            (it.userId in trackedIds ||
                it.parsedRole == UserRole.ELITE_STUDENT ||
                it.parsedRole == UserRole.ACADEMIC_STUDENT) &&
                (distSearch.isBlank() ||
                    it.displayName.contains(distSearch, ignoreCase = true) ||
                    it.registerNumber.contains(distSearch, ignoreCase = true))
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Horizontal scrollable chip bar exposing all Shield Track operational views (Sections 11 & 16)
        // Indices 0..3 preserve MainActivity deep-link contracts (0=Distribution, 1=Investigations, 2=Alerts, 3=History).
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf(
                0 to "PDF Distribution",
                1 to "Investigations (${investigations.size})",
                2 to "Faculty Alerts (${events.size})",
                3 to "Viewing History (${accessLogs.size})",
                4 to "Screenshots (${screenshotEvents.size})",
                5 to "Sharing (${shareEvents.size})",
                6 to "Downloads (${downloadEvents.size})",
                7 to "Student Profiles (${studentsInDirectory.size})"
            )
            items(tabs, key = { it.first }) { (idx, lbl) ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                    modifier = Modifier.testTag("shield_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text("FACULTY PDF DISTRIBUTION TRACKER", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldDeep)
                    }
                    item {
                        ContentProtectionPolicyBanner(compact = true)
                    }

                    // Search by student name, register number, or paper title
                    item {
                        OutlinedTextField(
                            value = distSearch,
                            onValueChange = { distSearch = it },
                            placeholder = { Text("Search student name, register no, or paper...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search distribution tracker") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("distribution_search_input")
                        )
                    }

                    // Filter Strip: Date Window & Security Event Type
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("All Dates", "Today", "Last 7 Days")) { dw ->
                                FilterChip(
                                    selected = selectedDateWindow == dw,
                                    onClick = { selectedDateWindow = dw },
                                    label = { Text(dw, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                            items(listOf("All Events", "Share Blocked", "Download Blocked", "Screenshot", "Access Violation")) { ef ->
                                FilterChip(
                                    selected = selectedEventFilter == ef,
                                    onClick = { selectedEventFilter = ef },
                                    label = { Text(ef, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    // Filter Strip: Department, Academic Year, Subject, Paper
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (departments.size > 1) {
                                items(departments, key = { "fdept_$it" }) { dept ->
                                    FilterChip(
                                        selected = selectedDept == dept,
                                        onClick = { selectedDept = dept },
                                        label = { Text(if (dept == "All") "Dept: All" else dept, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            if (academicYears.size > 1) {
                                items(academicYears, key = { "fyr_$it" }) { yr ->
                                    FilterChip(
                                        selected = selectedYear == yr,
                                        onClick = { selectedYear = yr },
                                        label = { Text(if (yr == "All") "Year: All" else yr, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            if (subjects.size > 1) {
                                items(subjects, key = { "fsub_$it" }) { subj ->
                                    FilterChip(
                                        selected = selectedSubject == subj,
                                        onClick = { selectedSubject = subj },
                                        label = { Text(if (subj == "All") "Subject: All" else subj, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            if (papers.isNotEmpty()) {
                                item(key = "fpap_all") {
                                    FilterChip(
                                        selected = selectedPaperId == "All",
                                        onClick = { selectedPaperId = "All" },
                                        label = { Text("Paper: All", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                items(papers, key = { "fpap_${it.id}" }) { p ->
                                    FilterChip(
                                        selected = selectedPaperId == p.id,
                                        onClick = { selectedPaperId = p.id },
                                        label = { Text(p.title.take(18), style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }

                    // Section 11 Distribution Report Metrics
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SecurityMetricCard(
                                    title = "Total Recipients",
                                    value = "${distReport.totalRecipients}",
                                    subtitle = "${distReport.deliveredCount} delivered • ${distReport.notDeliveredCount} pending",
                                    icon = Icons.Default.People,
                                    accentColor = ChampagneGoldDeep,
                                    modifier = Modifier.weight(1f)
                                )
                                SecurityMetricCard(
                                    title = "Seen vs Unseen",
                                    value = "${distReport.seenCount} / ${distReport.unseenCount}",
                                    subtitle = "${distReport.expiredCount} expired • ${distReport.revokedCount} revoked",
                                    icon = Icons.Default.CheckCircle,
                                    accentColor = WarmTaupe,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SecurityMetricCard(
                                    title = "Blocked Shares",
                                    value = "${distReport.blockedShareCount}",
                                    subtitle = "${distReport.confirmedAuthorizedCount} authorized • 0 external",
                                    icon = Icons.Default.Share,
                                    accentColor = if (distReport.blockedShareCount > 0) MutedRed else MutedGreen,
                                    modifier = Modifier.weight(1f)
                                )
                                SecurityMetricCard(
                                    title = "Downloads & Captures",
                                    value = "${distReport.blockedDownloadCount} / ${distReport.screenshotEventCount}",
                                    subtitle = "${distReport.blockedDownloadCount} dl blocked • ${distReport.screenshotEventCount} screenshots",
                                    icon = Icons.Default.Download,
                                    accentColor = if (distReport.blockedDownloadCount + distReport.screenshotEventCount > 0) MutedRed else MutedGreen,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    item {
                        Text("PDF RECIPIENT TRACKING (${filteredPapers.size})", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldDeep)
                    }
                    if (filteredPapers.isEmpty()) {
                        item {
                            Text("No papers match the current filter criteria.", style = MaterialTheme.typography.bodySmall, color = WarmGrey)
                        }
                    } else {
                        items(filteredPapers, key = { "track_${it.id}" }) { paper ->
                            val recs = filteredTrackings.filter { it.paperId == paper.id }
                            Card(
                                onClick = { onOpenPaperTracking(paper.id) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, SoftBeigeBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(paper.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${paper.subjectCode} • ${recs.count { it.readStatus == "SEEN" }}/${recs.size} Seen • ${recs.count { it.accessRevoked }} Revoked • ${recs.sumOf { it.blockedShareAttempts + it.blockedDownloadAttempts }} Blocked",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ChampagneGoldDeep
                                        )
                                    }
                                    Icon(Icons.Default.Analytics, contentDescription = "Open PDF tracking", tint = ChampagneGoldDeep)
                                }
                            }
                        }
                    }

                    // Surface matched recipient telemetry records directly when filtering/searching
                    if (distSearch.isNotBlank() || selectedEventFilter != "All Events") {
                        item {
                            Text("MATCHED RECIPIENTS (${filteredTrackings.size})", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldDeep)
                        }
                        items(filteredTrackings.take(25), key = { "match_${it.id}" }) { tr ->
                            Card(
                                onClick = { onOpenStudentProfile(tr.studentId) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, if (tr.accessRevoked) MutedRedBorder else ChampagneGoldBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${tr.studentName} (${tr.registerNumber})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (tr.accessRevoked) "REVOKED" else tr.readStatus,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (tr.accessRevoked) MutedRed else MutedGreen
                                        )
                                    }
                                    Text(
                                        text = "${tr.paperTitle} • Views: ${tr.totalViewCount} • Duration: ${formatDurationReadable(tr.totalViewingDurationSeconds)} • Blocked: ${tr.blockedShareAttempts + tr.blockedDownloadAttempts}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WarmGrey
                                    )
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                if (investigations.isEmpty()) {
                    EmptyVaultState(
                        icon = Icons.Default.Policy,
                        title = "No Active Investigations",
                        subtitle = "Blocked document sharing, download, and screenshot incidents appear here automatically."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(investigations, key = { it.id }) { inv ->
                            Card(
                                onClick = { activeInvestigation = inv },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, MutedRedBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(inv.paperTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        InvestigationStatusBadge(inv.parsedStatus)
                                    }
                                    Text("Student: ${inv.studentName} (${inv.registerNumber})", style = MaterialTheme.typography.bodySmall, color = ChampagneGoldDeep)
                                    Text("Notes (${inv.notes.size}): ${inv.notes.lastOrNull() ?: "No notes"}", style = MaterialTheme.typography.bodySmall, color = WarmGrey)
                                    Text("Updated: ${formatTimestampShort(inv.updatedAt)} • ${inv.lastActionBy}", style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                SecurityEventListView(
                    emptyIcon = Icons.Default.Security,
                    emptyTitle = "Zero Faculty Security Alerts",
                    emptySubtitle = "SHIELD TRACK records forwarding, download, screenshot, and unauthorized access events in real time.",
                    itemsList = events,
                    onOpenStudentProfile = onOpenStudentProfile,
                    onOpenPaperTracking = onOpenPaperTracking
                )
            }
            3 -> {
                if (accessLogs.isEmpty()) {
                    EmptyVaultState(
                        icon = Icons.Default.History,
                        title = "No Viewing History Yet",
                        subtitle = "Document opens, session starts, page navigation, closes, expirations, and revocations appear here."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(accessLogs, key = { it.id }) { log ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, SoftBeigeBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${log.action} • ${log.paperTitle}", style = MaterialTheme.typography.titleSmall, color = ChampagneGoldDeep, modifier = Modifier.weight(1f))
                                        Text(formatTimestampShort(log.createdAt), style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                    }
                                    Text("Student: ${log.userName} (${log.registerNumber})", style = MaterialTheme.typography.bodySmall)
                                    val meta = buildString {
                                        append("Status: ${log.accessStatus}")
                                        if (log.durationSeconds > 0L) append(" • Duration: ${formatDurationReadable(log.durationSeconds)}")
                                        if (log.pageNumber != null) append(" • Page ${log.pageNumber}/${log.totalPages ?: "?"}")
                                        if (log.deviceInfo.isNotBlank()) append(" • ${log.deviceInfo}")
                                    }
                                    Text(meta, style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                }
                            }
                        }
                    }
                }
            }
            4 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            color = SoftAmberSoft,
                            border = BorderStroke(1.dp, SoftAmberBorder),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = SoftAmber)
                                Text(
                                    text = "Android FLAG_SECURE blocks normal capture and supported screen recording. Android 14+ ScreenCaptureCallback reports verifiable screenshot events; older OS versions report UNKNOWN without inventing attempt counts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarmGrey
                                )
                            }
                        }
                    }
                    if (screenshotEvents.isEmpty()) {
                        item {
                            EmptyVaultState(
                                icon = Icons.Default.ScreenshotMonitor,
                                title = "No Screenshot Callbacks Reported",
                                subtitle = "Verified Android 14+ screenshot detection callbacks appear here."
                            )
                        }
                    } else {
                        items(screenshotEvents, key = { "scr_${it.id}" }) { evt ->
                            SecurityEventCardItem(evt, onOpenStudentProfile, onOpenPaperTracking)
                        }
                    }
                }
            }
            5 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SecurityMetricCard(
                                title = "Total Share Attempts",
                                value = "$totalShareAttempts",
                                subtitle = "${distReport.confirmedAuthorizedCount} authorized • ${shareEvents.size} blocked",
                                icon = Icons.Default.Share,
                                accentColor = ChampagneGoldDeep,
                                modifier = Modifier.weight(1f)
                            )
                            SecurityMetricCard(
                                title = "Unauthorized Transfers",
                                value = "${shareEvents.size}",
                                subtitle = "Policy-blocked",
                                icon = Icons.Default.Block,
                                accentColor = if (shareEvents.isNotEmpty()) MutedRed else MutedGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (shareEvents.isEmpty()) {
                        item {
                            EmptyVaultState(
                                icon = Icons.Default.Share,
                                title = "Zero Unauthorized Share Attempts",
                                subtitle = "Any blocked forwarding, export-share, or context-menu share attempt is logged here."
                            )
                        }
                    } else {
                        items(shareEvents, key = { "shr_${it.id}" }) { evt ->
                            SecurityEventCardItem(evt, onOpenStudentProfile, onOpenPaperTracking)
                        }
                    }
                }
            }
            6 -> {
                SecurityEventListView(
                    emptyIcon = Icons.Default.Download,
                    emptyTitle = "Zero Blocked Download Attempts",
                    emptySubtitle = "Attempted PDF downloads, Save As, print exports, and web Ctrl+S shortcuts are blocked and logged here.",
                    itemsList = downloadEvents,
                    onOpenStudentProfile = onOpenStudentProfile,
                    onOpenPaperTracking = onOpenPaperTracking
                )
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("STUDENT SECURITY PROFILES (${studentsInDirectory.size})", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldDeep)
                    }
                    if (studentsInDirectory.isEmpty()) {
                        item {
                            EmptyVaultState(
                                icon = Icons.Default.Person,
                                title = "No Student Profiles Found",
                                subtitle = "Approved students appear here with per-paper forensic metrics."
                            )
                        }
                    } else {
                        items(studentsInDirectory, key = { "stud_${it.userId}" }) { stud ->
                            val recs = recipientTrackings.filter { it.studentId == stud.userId }
                            val blocked = events.count { it.studentId == stud.userId }
                            Card(
                                onClick = { onOpenStudentProfile(stud.userId) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, if (blocked > 0) MutedRedBorder else SoftBeigeBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("${stud.displayName} (${stud.registerNumber})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${stud.department} • Received: ${recs.size} • Seen: ${recs.count { it.readStatus == "SEEN" }} • Logged Events: $blocked",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (blocked > 0) MutedRed else WarmGrey
                                        )
                                    }
                                    Icon(Icons.Default.Person, contentDescription = "View student security profile", tint = ChampagneGoldDeep)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activeInvestigation?.let { inv ->
        var chosenStatus by remember(inv.id) { mutableStateOf(inv.parsedStatus) }
        var noteText by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { activeInvestigation = null },
            containerColor = WarmWhiteCard,
            title = { Text("Review Security Event") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Student: ${inv.studentName} (${inv.registerNumber})", style = MaterialTheme.typography.titleSmall)
                    Text("Paper: ${inv.paperTitle} [Paper ID: ${inv.paperId}]", style = MaterialTheme.typography.bodySmall, color = ChampagneGoldDeep)
                    Text("Timeline & Notes", style = MaterialTheme.typography.labelLarge)
                    inv.notes.forEach { n ->
                        Surface(
                            color = IvorySurface,
                            border = BorderStroke(1.dp, SoftBeigeBorder),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(n, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                        }
                    }
                    Text("Set Investigation Status", style = MaterialTheme.typography.labelLarge)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        InvestigationStatus.entries.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                pair.forEach { st ->
                                    FilterChip(
                                        selected = chosenStatus == st,
                                        onClick = { chosenStatus = st },
                                        label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Add Investigation Note") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateInvestigation(inv, chosenStatus, noteText)
                    activeInvestigation = null
                }) { Text("Save Review") }
            },
            dismissButton = {
                TextButton(onClick = { activeInvestigation = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SecurityEventListView(
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    emptyTitle: String,
    emptySubtitle: String,
    itemsList: List<SecurityEvent>,
    onOpenStudentProfile: (String) -> Unit,
    onOpenPaperTracking: (String) -> Unit
) {
    if (itemsList.isEmpty()) {
        EmptyVaultState(
            icon = emptyIcon,
            title = emptyTitle,
            subtitle = emptySubtitle
        )
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(itemsList, key = { it.id }) { evt ->
                SecurityEventCardItem(evt, onOpenStudentProfile, onOpenPaperTracking)
            }
        }
    }
}

@Composable
private fun SecurityEventCardItem(
    evt: SecurityEvent,
    onOpenStudentProfile: (String) -> Unit,
    onOpenPaperTracking: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MutedRedBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${evt.attemptedAction} (${evt.parsedCategory.label})", style = MaterialTheme.typography.titleSmall, color = MutedRed, modifier = Modifier.weight(1f))
                SeverityBadge(evt.parsedSeverity)
            }
            Text("Paper: ${evt.paperTitle} [Paper ID: ${evt.paperId}]", style = MaterialTheme.typography.bodySmall)
            Text("Student: ${evt.studentName} (${evt.registerNumber}) • ${evt.department}", style = MaterialTheme.typography.bodySmall, color = ChampagneGoldDeep)
            Text("Target: ${evt.recipientName} • Result: ${evt.result}", style = MaterialTheme.typography.labelSmall, color = SoftAmber)
            Text("Source: ${evt.evidenceSourceLabel} • Verification: ${evt.verificationStatusLabel}", style = MaterialTheme.typography.labelSmall, color = WarmGrey)
            Text("Reason: ${evt.reasonForRejection}", style = MaterialTheme.typography.bodySmall, color = WarmGrey)
            Text("${formatTimestampShort(evt.createdAt)} • ${evt.deviceInfo}", style = MaterialTheme.typography.labelSmall, color = WarmGrey)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onOpenStudentProfile(evt.studentId) }) {
                    Text("View Student")
                }
                TextButton(onClick = { onOpenPaperTracking(evt.paperId) }) {
                    Text("View PDF Activity")
                }
            }
        }
    }
}

@Composable
fun SuperAdminControlCenterScreen(
    currentUser: UserAccount,
    systemSettings: SystemSettings,
    allUsersState: UiState<List<UserAccount>>,
    groups: List<CampusGroup>,
    papers: List<QuestionPaper>,
    securityEvents: List<SecurityEvent>,
    accessLogs: List<PaperAccessLog>,
    devices: List<UserDevice>,
    departments: List<Department>,
    auditLogs: List<AuditLog>,
    latestAppRelease: AppRelease? = null,
    invitations: List<GroupInvitation> = emptyList(),
    invitationUsages: List<InvitationUsage> = emptyList(),
    onUpdateUserGovernance: (UserAccount, UserRole, AccountStatus) -> Unit,
    onToggleEmergencyLock: (Boolean, String) -> Unit,
    onCreateDepartment: (String, String) -> Unit,
    onSyncStandardDepartments: () -> Unit = {},
    onDeleteDepartment: (Department) -> Unit = {},
    onPublishAppRelease: (String, Long, String, String, String, String, String, String) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRevokeInvitation: (GroupInvitation) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isPrimaryOwner = currentUser.isPrimaryOwnerAccount
    if (!isPrimaryOwner) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("owner_portal_access_denied")
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Owner Portal Restricted",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(36.dp)
                    )
                    Text("Owner Portal Restricted", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Only the single verified primary OWNER can access role governance, department management, global settings, and security audit logs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    var sectionIndex by remember { mutableIntStateOf(0) }
    var userSearch by remember { mutableStateOf("") }
    var selectedDeptFilter by remember { mutableStateOf("All") }
    var selectedUserForEdit by remember { mutableStateOf<UserAccount?>(null) }
    var showLockDialog by remember { mutableStateOf(false) }
    var showAddDeptDialog by remember { mutableStateOf(false) }

    val dedupedDepartments = remember(departments) {
        InstitutionalDepartments.deduplicate(departments)
    }
    val users = (allUsersState as? UiState.Success)?.data ?: emptyList()
    val filteredUsers = remember(users, userSearch, selectedDeptFilter) {
        val sorted = users.sortedWith(
            compareBy<UserAccount> {
                when {
                    it.parsedStatus == AccountStatus.PENDING -> 0
                    it.parsedRole == UserRole.SUPER_ADMIN -> 1
                    it.parsedRole == UserRole.FACULTY -> 2
                    else -> 3
                }
            }.thenBy { it.displayName.lowercase() }
        )
        sorted.filter { u ->
            val matchesDept = selectedDeptFilter == "All" ||
                u.department.equals(selectedDeptFilter, ignoreCase = true)
            val matchesSearch = userSearch.isBlank() ||
                u.displayName.contains(userSearch, ignoreCase = true) ||
                u.registerNumber.contains(userSearch, ignoreCase = true) ||
                u.department.contains(userSearch, ignoreCase = true) ||
                u.email.contains(userSearch, ignoreCase = true)
            matchesDept && matchesSearch
        }
    }

    Column(modifier = modifier.fillMaxSize().testTag("owner_portal_screen")) {
        // Section Selector Chips
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                listOf(
                    0 to "Overview",
                    1 to "Admins & Users",
                    2 to "Depts & Audit",
                    3 to "Invites & APK"
                )
            ) { (idx, label) ->
                FilterChip(
                    selected = sectionIndex == idx,
                    onClick = { sectionIndex = idx },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                    modifier = Modifier.testTag("owner_tab_$idx")
                )
            }
        }

        when (sectionIndex) {
            0 -> {
                val facultyCount = users.count { it.parsedRole == UserRole.FACULTY }
                val eliteCount = users.count { it.parsedRole == UserRole.ELITE_STUDENT }
                val academicCount = users.count { it.parsedRole == UserRole.ACADEMIC_STUDENT }
                val activePapers = papers.count { it.parsedStatus == PaperStatus.ACTIVE && !it.isCurrentlyExpired() }
                val expiredPapers = papers.size - activePapers
                val activeDevices = devices.count { it.active && !it.revoked }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Policy notice
                    ContentProtectionPolicyBanner(compact = true)

                    // Emergency Security Lock Card
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (systemSettings.emergencyLockActive) MutedRedSoft else MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (systemSettings.emergencyLockActive) MutedRed else ChampagneGoldBorder
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (systemSettings.emergencyLockActive) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = null,
                                        tint = if (systemSettings.emergencyLockActive) MutedRed else MutedGreen
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (systemSettings.emergencyLockActive) "EMERGENCY LOCK ACTIVE" else "Emergency Security Lock",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = if (systemSettings.emergencyLockActive)
                                    "Reason: ${systemSettings.emergencyLockReason}. All student paper previews & deliveries are blocked."
                                else
                                    "Immediately halts all active viewing sessions, blocks new paper delivery, and preserves audit logs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarmGrey
                            )
                            Button(
                                onClick = { showLockDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (systemSettings.emergencyLockActive) MutedGreen else MutedRed,
                                    contentColor = WarmWhiteCard
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("emergency_lock_button")
                            ) {
                                Text(if (systemSettings.emergencyLockActive) "Deactivate Emergency Lock" else "Activate Emergency Lock")
                            }
                        }
                    }

                    // Key Metrics Grid
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecurityMetricCard(
                            title = "Total Users",
                            value = "${users.size}",
                            subtitle = "${users.count { it.parsedStatus == AccountStatus.PENDING }} pending",
                            icon = Icons.Default.People,
                            accentColor = ChampagneGoldDeep,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityMetricCard(
                            title = "Total Administrators",
                            value = "$facultyCount",
                            subtitle = "${eliteCount + academicCount} Elite Student",
                            icon = Icons.Default.VerifiedUser,
                            accentColor = ChampagneGoldDeep,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecurityMetricCard(
                            title = "Question Papers",
                            value = "$activePapers",
                            subtitle = "$expiredPapers expired/revoked",
                            icon = Icons.Default.Description,
                            accentColor = ChampagneGoldDeep,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityMetricCard(
                            title = "Blocked Attempts",
                            value = "${securityEvents.size}",
                            subtitle = "${accessLogs.size} doc views",
                            icon = Icons.Default.Warning,
                            accentColor = MutedRed,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecurityMetricCard(
                            title = "My Groups",
                            value = "${groups.size}",
                            subtitle = "${dedupedDepartments.size} departments",
                            icon = Icons.Default.Groups,
                            accentColor = MutedGreen,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityMetricCard(
                            title = "Active Devices",
                            value = "$activeDevices",
                            subtitle = "Zero-trust verified",
                            icon = Icons.Default.AdminPanelSettings,
                            accentColor = SoftAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Department Statistics across the exact 7 canonical departments
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Department Statistics",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            InstitutionalDepartments.STANDARD_DEPARTMENTS.forEach { (deptName, deptCode) ->
                                val count = users.count { it.department.equals(deptName, ignoreCase = true) }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = deptName,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "$count • $deptCode",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ChampagneGoldDeep
                                    )
                                }
                            }
                        }
                    }

                    // Analytics Bar Chart (Severity & Role Breakdown)
                    SecurityAnalyticsCard(
                        users = users,
                        securityEvents = securityEvents,
                        papers = papers
                    )
                }
            }
            1 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        value = userSearch,
                        onValueChange = { userSearch = it },
                        placeholder = { Text("Search users, admins, department, or email...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("owner_user_search_input")
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val chipOptions = listOf("All" to "All") +
                            InstitutionalDepartments.STANDARD_DEPARTMENTS.map { it.first to it.second }
                        items(chipOptions, key = { it.first }) { (deptValue, shortLabel) ->
                            FilterChip(
                                selected = selectedDeptFilter == deptValue,
                                onClick = { selectedDeptFilter = deptValue },
                                label = { Text(shortLabel, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredUsers, key = { it.userId }) { u ->
                            val isPending = u.parsedStatus == AccountStatus.PENDING
                            val isTargetOwner = u.parsedRole == UserRole.SUPER_ADMIN
                            Card(
                                onClick = {
                                    if (!isTargetOwner) selectedUserForEdit = u
                                },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(
                                    1.dp,
                                    if (isPending) SoftAmberBorder else MaterialTheme.colorScheme.outline
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("owner_user_card_${u.userId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(u.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${u.registerNumber} • ${u.department}", style = MaterialTheme.typography.bodySmall, color = ChampagneGoldDeep)
                                        Text(
                                            text = if (isTargetOwner) "Primary Owner (Protected)" else "Status: ${u.status} • Tap to appoint/revoke Admin",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isPending) SoftAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    RoleBadge(u.parsedRole)
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Departments (${dedupedDepartments.size})", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = onSyncStandardDepartments,
                                        modifier = Modifier.testTag("sync_standard_departments_button")
                                    ) {
                                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Sync 7")
                                    }
                                    OutlinedButton(onClick = { showAddDeptDialog = true }) {
                                        Text("Add Dept")
                                    }
                                }
                            }
                        }
                    }
                    items(dedupedDepartments, key = { it.id }) { dept ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dept.name, style = MaterialTheme.typography.titleSmall)
                                    Text(dept.code, style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                                }
                                IconButton(
                                    onClick = { onDeleteDepartment(dept) },
                                    modifier = Modifier.testTag("delete_dept_${dept.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Remove ${dept.name}",
                                        tint = MutedRed
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Immutable Audit Trail (${auditLogs.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    items(auditLogs.take(40), key = { it.id }) { log ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, SoftBeigeBorder),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(log.action, style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                                    Text(formatTimestampShort(log.createdAt), style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                }
                                Text("${log.actorName} (${log.actorRole})", style = MaterialTheme.typography.bodySmall)
                                Text(log.details, style = MaterialTheme.typography.bodySmall, color = WarmGrey)
                            }
                        }
                    }
                }
            }
            3 -> {
                OwnerDistributionAndInvitesTab(
                    latestAppRelease = latestAppRelease,
                    invitations = invitations,
                    invitationUsages = invitationUsages,
                    onPublishAppRelease = onPublishAppRelease,
                    onRevokeInvitation = onRevokeInvitation,
                    onShowMessage = onShowMessage
                )
            }
        }
    }

    // User Role & Approval Governance Dialog
    selectedUserForEdit?.let { target ->
        var chosenRole by remember(target.userId) {
            mutableStateOf(
                if (target.parsedStatus == AccountStatus.PENDING) UserRole.fromRaw(target.requestedRole)
                else target.parsedRole
            )
        }
        var chosenStatus by remember(target.userId) {
            mutableStateOf(
                if (target.parsedStatus == AccountStatus.PENDING) AccountStatus.ACTIVE
                else target.parsedStatus
            )
        }

        AlertDialog(
            onDismissRequest = { selectedUserForEdit = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Manage Account: ${target.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${target.email}\nReg: ${target.registerNumber} • ${target.department}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Assign Role (Single Primary Owner Enforced)", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            UserRole.FACULTY to "Admin",
                            UserRole.ELITE_STUDENT to "Elite Student"
                        ).forEach { (r, roleText) ->
                            FilterChip(
                                selected = chosenRole == r || (r == UserRole.ELITE_STUDENT && chosenRole == UserRole.ACADEMIC_STUDENT),
                                onClick = { chosenRole = r },
                                label = { Text(roleText, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text("Account Status", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccountStatus.entries.forEach { st ->
                            FilterChip(
                                selected = chosenStatus == st,
                                onClick = { chosenStatus = st },
                                label = { Text(st.name, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateUserGovernance(target, chosenRole, chosenStatus)
                    selectedUserForEdit = null
                }) { Text("Apply Policy") }
            },
            dismissButton = {
                TextButton(onClick = { selectedUserForEdit = null }) { Text("Cancel") }
            }
        )
    }

    if (showLockDialog) {
        var reason by remember { mutableStateOf(systemSettings.emergencyLockReason.ifBlank { "Suspected unauthorized exam distribution" }) }
        val nextActive = !systemSettings.emergencyLockActive
        AlertDialog(
            onDismissRequest = { showLockDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (nextActive) "Confirm Emergency Security Lock" else "Deactivate Emergency Lock") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (nextActive) "Activating Emergency Lock immediately terminates student paper viewing and blocks all new paper deliveries."
                        else "Deactivating restores authorized paper previews for active accounts.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Containment Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onToggleEmergencyLock(nextActive, reason)
                        showLockDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (nextActive) MutedRed else MutedGreen,
                        contentColor = WarmWhiteCard
                    )
                ) {
                    Text(if (nextActive) "Activate Lock" else "Restore Platform")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLockDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddDeptDialog) {
        var deptName by remember { mutableStateOf("") }
        var deptCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDeptDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Academic Department") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = deptName, onValueChange = { deptName = it }, label = { Text("Department Name") }, singleLine = true)
                    OutlinedTextField(value = deptCode, onValueChange = { deptCode = it }, label = { Text("Short Code (e.g. AI)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateDepartment(deptName, deptCode)
                        showAddDeptDialog = false
                    },
                    enabled = deptName.trim().length >= 2 && deptCode.trim().length >= 2
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDeptDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SecurityAnalyticsCard(
    users: List<UserAccount>,
    securityEvents: List<SecurityEvent>,
    papers: List<QuestionPaper>
) {
    val bars = listOf(
        Triple("Critical Events", securityEvents.count { it.parsedSeverity == SecuritySeverity.CRITICAL }, MutedRed),
        Triple("High Events", securityEvents.count { it.parsedSeverity == SecuritySeverity.HIGH }, SoftAmber),
        Triple("Elite Papers", papers.count { it.confidentialityLevel == "ELITE_RESTRICTED" }, WarmTaupe),
        Triple("Active Users", users.count { it.parsedStatus == AccountStatus.ACTIVE }, MutedGreen)
    )
    val maxVal = (bars.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, SoftBeigeBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Security Posture & Incident Distribution", style = MaterialTheme.typography.titleMedium)
            bars.forEach { (label, count, color) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, style = MaterialTheme.typography.bodySmall)
                        Text("$count", style = MaterialTheme.typography.labelMedium, color = color)
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {
                        drawRoundRect(
                            color = color.copy(alpha = 0.18f),
                            size = Size(size.width, size.height),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                        val fillRatio = count.toFloat() / maxVal.toFloat()
                        if (fillRatio > 0f) {
                            drawRoundRect(
                                color = color,
                                topLeft = Offset.Zero,
                                size = Size(size.width * fillRatio.coerceIn(0.05f, 1f), size.height),
                                cornerRadius = CornerRadius(10f, 10f)
                            )
                        }
                    }
                }
            }
        }
    }
}
