package com.example.ui.papers

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CampusGroup
import com.example.data.model.CaptureProtectionState
import com.example.data.model.DirectoryEntry
import com.example.data.model.PaperAccessLog
import com.example.data.model.PaperStatus
import com.example.data.model.QuestionPaper
import com.example.data.model.RecipientTracking
import com.example.data.model.SecurityEvent
import com.example.data.model.SecurityEventCategory
import com.example.data.model.ShieldTrackAnalytics
import com.example.data.model.UserAccount
import com.example.ui.components.ConfidentialityBadge
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.SecurityMetricCard
import com.example.ui.components.UserAvatarCircle
import com.example.ui.components.formatTimeOnly
import com.example.ui.components.formatTimestampShort
import com.example.ui.components.ContentProtectionPolicyBanner
import com.example.ui.theme.ChampagneGoldBorder
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.ChampagneGoldSoft
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.IvorySurface
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedSoft
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.SoftAmberSoft
import com.example.ui.theme.SoftBeigeBorder
import com.example.ui.theme.WarmGrey
import com.example.ui.theme.WarmTaupe
import com.example.ui.theme.WarmWhiteCard

fun formatDurationReadable(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return "0 Sec"
    val hours = totalSeconds / 3600L
    val mins = (totalSeconds % 3600L) / 60L
    val secs = totalSeconds % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m"
        mins > 0L -> "${mins} Min ${secs}s"
        else -> "${secs} Sec"
    }
}

private fun isTrackingExpired(tr: RecipientTracking, paper: QuestionPaper, nowMillis: Long): Boolean {
    if (tr.accessRevoked) return false
    val paperExp = paper.expiresAt?.toDate()?.time?.let { it <= nowMillis } == true
    val recExp = tr.sessionExpiresAt?.toDate()?.time?.let { it <= nowMillis } == true
    return paperExp || recExp || paper.parsedStatus == PaperStatus.EXPIRED
}

private fun resolveRecipientStatusBadge(tr: RecipientTracking, paper: QuestionPaper, nowMillis: Long): Pair<String, Color> {
    return when {
        tr.accessRevoked || paper.parsedStatus == PaperStatus.REVOKED -> "REVOKED" to MutedRed
        isTrackingExpired(tr, paper, nowMillis) -> "EXPIRED" to SoftAmber
        tr.readStatus == "SEEN" -> "SEEN" to MutedGreen
        tr.deliveryStatus == "DELIVERED" -> "UNSEEN (DELIVERED)" to ChampagneGoldDeep
        else -> tr.sentStatus to WarmGrey
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperTrackingDashboardScreen(
    currentUser: UserAccount,
    paper: QuestionPaper,
    allTracking: List<RecipientTracking>,
    accessLogs: List<PaperAccessLog>,
    securityEvents: List<SecurityEvent>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onOpenStudentProfile: (String) -> Unit,
    onRevokeRecipientAccess: (RecipientTracking) -> Unit
) {
    BackHandler(onBack = onBack)

    var filterIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedDept by remember { mutableStateOf("All") }
    var selectedYear by remember { mutableStateOf("All") }
    var expandedStudentId by remember { mutableStateOf<String?>(null) }

    val nowMillis = remember(allTracking, paper.id) { System.currentTimeMillis() }

    val paperTrackings = remember(allTracking, paper.id) {
        allTracking.filter { it.paperId == paper.id }
            .sortedWith(
                compareByDescending<RecipientTracking> {
                    it.blockedShareAttempts + it.blockedDownloadAttempts + it.screenshotDetectedCount
                }.thenByDescending { it.totalViewCount }
            )
    }
    val paperLogs = remember(accessLogs, paper.id) {
        accessLogs.filter { it.paperId == paper.id }
    }
    val paperEvents = remember(securityEvents, paper.id) {
        securityEvents.filter { it.paperId == paper.id }
    }

    val departments = remember(paperTrackings) {
        listOf("All") + paperTrackings.map { it.department }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val academicYears = remember(paperTrackings) {
        listOf("All") + paperTrackings.map { it.academicYear }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val filteredTrackings = remember(paperTrackings, filterIndex, searchQuery, selectedDept, selectedYear, nowMillis, paper) {
        paperTrackings.filter { tr ->
            val matchesSearch = searchQuery.isBlank() ||
                tr.studentName.contains(searchQuery, ignoreCase = true) ||
                tr.registerNumber.contains(searchQuery, ignoreCase = true)
            val matchesDept = selectedDept == "All" || tr.department == selectedDept
            val matchesYear = selectedYear == "All" || tr.academicYear == selectedYear
            val matchesFilter = when (filterIndex) {
                1 -> tr.readStatus == "SEEN"
                2 -> tr.readStatus != "SEEN"
                3 -> tr.accessRevoked
                4 -> isTrackingExpired(tr, paper, nowMillis)
                5 -> tr.blockedShareAttempts > 0L
                6 -> tr.blockedDownloadAttempts > 0L
                7 -> tr.screenshotDetectedCount > 0L
                else -> true
            }
            matchesSearch && matchesDept && matchesYear && matchesFilter
        }
    }

    val reportSummary = remember(paperTrackings, paper, paperEvents, nowMillis) {
        ShieldTrackAnalytics.computeDistributionReport(
            trackings = paperTrackings,
            papersById = mapOf(paper.id to paper),
            events = paperEvents,
            nowMillis = nowMillis
        )
    }
    val totalViews = paperTrackings.sumOf { it.totalViewCount }
    val observableBlocks = paperTrackings.sumOf { it.screenshotBlockedObservableCount }
    val authorizedShares = paperTrackings.count { !it.accessRevoked }
    val totalShareAttempts = authorizedShares + reportSummary.blockedShareCount

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("paper_track_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "SHIELD TRACK • PDF ACTIVITY",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChampagneGoldDeep
                        )
                        Text(
                            text = paper.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Summary Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, ChampagneGoldBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Paper ID: ${paper.id}", style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                            ConfidentialityBadge(paper.parsedConfidentiality)
                        }
                        Text(
                            text = "${paper.subjectCode} • ${paper.subjectName} (${paper.examType})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Total: ${reportSummary.totalRecipients} • Delivered: ${reportSummary.deliveredCount} • Not Delivered: ${reportSummary.notDeliveredCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedGreen
                        )
                        Text(
                            text = "Seen: ${reportSummary.seenCount} • Unseen: ${reportSummary.unseenCount} • Expired: ${reportSummary.expiredCount} • Revoked: ${reportSummary.revokedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGrey
                        )
                        Text(
                            text = "Expires: ${formatTimestampShort(paper.expiresAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGrey
                        )
                    }
                }
            }

            // Shield Track Metrics Grid (Strictly Separated Event Counters)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecurityMetricCard(
                            title = "Confirmed Views",
                            value = "$totalViews",
                            subtitle = "${reportSummary.seenCount} seen / ${reportSummary.unseenCount} unseen",
                            icon = Icons.Default.Visibility,
                            accentColor = ChampagneGoldDeep,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityMetricCard(
                            title = "Screenshot Events",
                            value = "${reportSummary.screenshotEventCount}",
                            subtitle = "$observableBlocks observable blocks (no counts invented)",
                            icon = Icons.Default.ScreenshotMonitor,
                            accentColor = if (reportSummary.screenshotEventCount > 0) MutedRed else MutedGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecurityMetricCard(
                            title = "Blocked Shares",
                            value = "${reportSummary.blockedShareCount}",
                            subtitle = "$totalShareAttempts total ($authorizedShares auth)",
                            icon = Icons.Default.Share,
                            accentColor = if (reportSummary.blockedShareCount > 0) MutedRed else SoftAmber,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityMetricCard(
                            title = "Blocked Downloads",
                            value = "${reportSummary.blockedDownloadCount}",
                            subtitle = "Zero unauthorized exports",
                            icon = Icons.Default.Download,
                            accentColor = if (reportSummary.blockedDownloadCount > 0) MutedRed else MutedGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Search by Student Name / Register Number
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search student name or register number...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search recipients") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recipient_search_input")
                )
            }

            // Status & Security Event Type Filter Chips
            item {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chips = listOf(
                        0 to "All (${paperTrackings.size})",
                        1 to "Seen (${reportSummary.seenCount})",
                        2 to "Unseen (${reportSummary.unseenCount})",
                        3 to "Revoked (${reportSummary.revokedCount})",
                        4 to "Expired (${reportSummary.expiredCount})",
                        5 to "Share Blocked",
                        6 to "Download Blocked",
                        7 to "Screenshot"
                    )
                    items(chips, key = { it.first }) { (idx, lbl) ->
                        FilterChip(
                            selected = filterIndex == idx,
                            onClick = { filterIndex = idx },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            // Department & Academic Year Filter Chips
            if (departments.size > 2 || academicYears.size > 2) {
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (departments.size > 2) {
                            items(departments, key = { "dept_$it" }) { dept ->
                                FilterChip(
                                    selected = selectedDept == dept,
                                    onClick = { selectedDept = dept },
                                    label = { Text(if (dept == "All") "Dept: All" else dept, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        if (academicYears.size > 2) {
                            items(academicYears, key = { "yr_$it" }) { yr ->
                                FilterChip(
                                    selected = selectedYear == yr,
                                    onClick = { selectedYear = yr },
                                    label = { Text(if (yr == "All") "Year: All" else yr, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "RECIPIENT ACTIVITY (${filteredTrackings.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = ChampagneGoldDeep
                )
            }

            if (filteredTrackings.isEmpty()) {
                item {
                    EmptyVaultState(
                        icon = Icons.Default.Analytics,
                        title = "No Matching Recipients",
                        subtitle = "Adjust filters or search criteria, or assign recipients when publishing papers."
                    )
                }
            } else {
                items(filteredTrackings, key = { it.id }) { tr ->
                    val isExpanded = expandedStudentId == tr.studentId
                    val studentLogs = paperLogs.filter { it.userId == tr.studentId }
                    val studentEvents = paperEvents.filter { it.studentId == tr.studentId }
                    val hasRisk = tr.accessRevoked || tr.blockedShareAttempts > 0L || tr.blockedDownloadAttempts > 0L || tr.screenshotDetectedCount > 0L
                    val (statusLabel, statusColor) = resolveRecipientStatusBadge(tr, paper, nowMillis)

                    Card(
                        onClick = {
                            expandedStudentId = if (isExpanded) null else tr.studentId
                        },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(
                            1.dp,
                            if (hasRisk) MutedRed.copy(alpha = 0.5f) else SoftBeigeBorder
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recipient_track_card_${tr.studentId}")
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatarCircle(
                                    name = tr.studentName,
                                    online = tr.readStatus == "SEEN",
                                    accentColor = if (hasRisk) MutedRed else ChampagneGoldDeep
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr.studentName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${tr.registerNumber} • ${tr.department} (${tr.academicYear})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChampagneGoldDeep
                                    )
                                }
                                Surface(
                                    color = statusColor.copy(alpha = 0.14f),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (isExpanded) "Collapse details" else "Expand details"
                                )
                            }

                            HorizontalDivider(color = SoftBeigeBorder)

                            TelemetryRow("Sent / Delivery", "${tr.sentStatus} / ${tr.deliveryStatus}", if (tr.accessRevoked) MutedRed else MutedGreen)
                            TelemetryRow("Read Status", if (tr.readStatus == "SEEN") "Seen" else "Unseen", if (tr.readStatus == "SEEN") MutedGreen else SoftAmber)
                            TelemetryRow("First Viewed", if (tr.firstViewedAt != null) formatTimestampShort(tr.firstViewedAt) else "Not Viewed")
                            TelemetryRow("Last Viewed", if (tr.lastViewedAt != null) formatTimestampShort(tr.lastViewedAt) else "Not Viewed")
                            TelemetryRow("Total Views", "${tr.totalViewCount}")
                            TelemetryRow("Total Viewing Duration", formatDurationReadable(tr.totalViewingDurationSeconds))
                            TelemetryRow(
                                "Screenshot Events",
                                "${tr.screenshotDetectedCount} detected (${tr.parsedCaptureState.label})",
                                if (tr.screenshotDetectedCount > 0L) MutedRed else ChampagneGoldDeep
                            )
                            TelemetryRow(
                                "Blocked Share Attempts",
                                "${tr.blockedShareAttempts}",
                                if (tr.blockedShareAttempts > 0L) MutedRed else MutedGreen
                            )
                            TelemetryRow(
                                "Blocked Download Attempts",
                                "${tr.blockedDownloadAttempts}",
                                if (tr.blockedDownloadAttempts > 0L) MutedRed else MutedGreen
                            )
                            TelemetryRow(
                                "Access Status",
                                if (tr.accessRevoked) {
                                    val revStr = if (tr.revokedAt != null) " on ${formatTimestampShort(tr.revokedAt)}" else ""
                                    "REVOKED$revStr"
                                } else {
                                    "Active (Exp: ${formatTimestampShort(tr.sessionExpiresAt)})"
                                },
                                if (tr.accessRevoked) MutedRed else MutedGreen
                            )

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier.padding(top = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        color = IvorySurface,
                                        border = BorderStroke(1.dp, SoftBeigeBorder),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Platform Capture Posture (No Counts Invented)", style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                                            Text(tr.parsedCaptureState.detail, style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                            if (!tr.lastDeviceInfo.isNullOrBlank()) {
                                                Text("Device: ${tr.lastDeviceInfo}", style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                            }
                                        }
                                    }

                                    Text("Viewing Session Timeline (${studentLogs.size})", style = MaterialTheme.typography.labelLarge)
                                    if (studentLogs.isEmpty()) {
                                        Text("No viewing events recorded yet.", style = MaterialTheme.typography.bodySmall, color = WarmGrey)
                                    } else {
                                        studentLogs.take(12).forEach { log ->
                                            Surface(
                                                color = IvorySurface,
                                                border = BorderStroke(1.dp, SoftBeigeBorder),
                                                shape = MaterialTheme.shapes.small,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text(log.action, style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                                                        Text(formatTimestampShort(log.createdAt), style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                                    }
                                                    val details = buildString {
                                                        if (log.pageNumber != null) append("Page ${log.pageNumber}/${log.totalPages ?: "?"} • ")
                                                        if (log.durationSeconds > 0L) append("Duration ${formatDurationReadable(log.durationSeconds)} • ")
                                                        append("Status: ${log.accessStatus}")
                                                        if (log.deviceInfo.isNotBlank()) append(" • ${log.deviceInfo}")
                                                    }
                                                    Text(details, style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                                                }
                                            }
                                        }
                                    }

                                    if (studentEvents.isNotEmpty()) {
                                        Text("Policy-Blocked & Platform Events (${studentEvents.size})", style = MaterialTheme.typography.labelLarge, color = MutedRed)
                                        studentEvents.take(6).forEach { evt ->
                                            Surface(color = MutedRedSoft, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("${evt.attemptedAction} -> ${evt.result}", style = MaterialTheme.typography.labelMedium, color = MutedRed)
                                                    Text(
                                                        "Source: ${evt.evidenceSourceLabel} (${evt.verificationStatusLabel}) • Target: ${evt.recipientName} • ${formatTimeOnly(evt.createdAt)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = WarmGrey
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onOpenStudentProfile(tr.studentId) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                        ) {
                                            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("View Student")
                                        }
                                        if (!tr.accessRevoked) {
                                            Button(
                                                onClick = { onRevokeRecipientAccess(tr) },
                                                enabled = !isBusy,
                                                colors = ButtonDefaults.buttonColors(containerColor = MutedRed, contentColor = WarmWhiteCard),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                            ) {
                                                Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Revoke Access")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = WarmGrey)
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentSecurityProfileScreen(
    studentId: String,
    directory: List<DirectoryEntry>,
    groups: List<CampusGroup>,
    allTracking: List<RecipientTracking>,
    accessLogs: List<PaperAccessLog>,
    securityEvents: List<SecurityEvent>,
    onBack: () -> Unit,
    onOpenPaperTracking: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val dirEntry = directory.firstOrNull { it.userId == studentId }
    val studentTrackings = remember(allTracking, studentId) {
        allTracking.filter { it.studentId == studentId }
    }
    val studentLogs = remember(accessLogs, studentId) {
        accessLogs.filter { it.userId == studentId }
    }
    val studentEvents = remember(securityEvents, studentId) {
        securityEvents.filter { it.studentId == studentId }
    }
    val assignedGroups = remember(groups, studentId, studentTrackings) {
        val fromGroups = groups.filter { studentId in it.memberUids }.map { it.name }
        val fromTracking = studentTrackings.flatMap { it.assignedGroups }
        (fromGroups + fromTracking).distinct()
    }

    val studentName = dirEntry?.displayName ?: studentTrackings.firstOrNull()?.studentName ?: studentEvents.firstOrNull()?.studentName ?: "Student"
    val regNo = dirEntry?.registerNumber ?: studentTrackings.firstOrNull()?.registerNumber ?: studentEvents.firstOrNull()?.registerNumber ?: "N/A"
    val dept = dirEntry?.department ?: studentTrackings.firstOrNull()?.department ?: studentEvents.firstOrNull()?.department ?: "N/A"
    val year = dirEntry?.academicYear ?: studentTrackings.firstOrNull()?.academicYear ?: studentEvents.firstOrNull()?.academicYear ?: "N/A"

    val totalReceived = studentTrackings.size
    val totalViewed = studentTrackings.count { it.readStatus == "SEEN" }
    val totalSessions = studentTrackings.sumOf { it.totalViewCount }
    val totalDuration = studentTrackings.sumOf { it.totalViewingDurationSeconds }
    val screenshotCount = studentTrackings.sumOf { it.screenshotDetectedCount }
    val observableCaptureBlocks = studentTrackings.sumOf { it.screenshotBlockedObservableCount }
    val blockedShares = studentEvents.count { it.parsedCategory == SecurityEventCategory.SHARE_ATTEMPT }
    val blockedDownloads = studentEvents.count { it.parsedCategory == SecurityEventCategory.DOWNLOAD_ATTEMPT }
    val accessViolations = studentEvents.count { it.parsedCategory == SecurityEventCategory.ACCESS_VIOLATION }
    val totalUnauthorizedAttempts = blockedShares + blockedDownloads + accessViolations

    val verifiedPlatformEvents = remember(studentEvents) {
        studentEvents.filter { it.parsedCategory == SecurityEventCategory.SCREENSHOT_EVENT }
    }
    val policyBlockedAttempts = remember(studentEvents) {
        studentEvents.filter { it.parsedCategory != SecurityEventCategory.SCREENSHOT_EVENT }
    }
    val platformLimitedSessions = remember(studentTrackings) {
        studentTrackings.filter {
            it.parsedCaptureState == CaptureProtectionState.UNKNOWN ||
                it.parsedCaptureState == CaptureProtectionState.SCREEN_RECORDING_RESTRICTION
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("student_profile_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("STUDENT SECURITY PROFILE", style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                        Text(studentName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, ChampagneGoldBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserAvatarCircle(name = studentName, online = dirEntry?.online == true)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(studentName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Register Number: $regNo", style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                            }
                        }
                        TelemetryRow("Department", dept)
                        TelemetryRow("Academic Year", year)
                        TelemetryRow("Assigned Group(s)", if (assignedGroups.isEmpty()) "Direct Assignment" else assignedGroups.joinToString(", "))
                    }
                }
            }

            item {
                Surface(
                    color = ChampagneGoldSoft.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, SoftBeigeBorder),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = ChampagneGoldDeep)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Neutral Forensic Review Policy", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldDeep)
                            Text(
                                text = "Attempted actions are logged for Faculty review and do not automatically establish student guilt. Verified platform callbacks, policy-blocked attempts, and OS capture limitations are reported separately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarmGrey
                            )
                        }
                    }
                }
            }

            item {
                Text("SHIELD TRACK STATISTICS", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldDeep)
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecurityMetricCard(
                            title = "PDFs Received",
                            value = "$totalReceived",
                            subtitle = "$totalViewed viewed",
                            icon = Icons.Default.Analytics,
                            accentColor = ChampagneGoldDeep,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityMetricCard(
                            title = "Viewing Sessions",
                            value = "$totalSessions",
                            subtitle = formatDurationReadable(totalDuration),
                            icon = Icons.Default.History,
                            accentColor = WarmTaupe,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecurityMetricCard(
                            title = "Screenshot Events",
                            value = "$screenshotCount",
                            subtitle = "Android 14+ API reports",
                            icon = Icons.Default.ScreenshotMonitor,
                            accentColor = if (screenshotCount > 0) MutedRed else MutedGreen,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityMetricCard(
                            title = "Blocked Screenshot Events",
                            value = "$observableCaptureBlocks",
                            subtitle = "Observable FLAG_SECURE state",
                            icon = Icons.Default.Security,
                            accentColor = ChampagneGoldDeep,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecurityMetricCard(
                            title = "Blocked Shares / Exports",
                            value = "$blockedShares / $blockedDownloads",
                            subtitle = "$blockedShares share • $blockedDownloads download",
                            icon = Icons.Default.Share,
                            accentColor = if (blockedShares + blockedDownloads > 0) MutedRed else MutedGreen,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityMetricCard(
                            title = "Unauthorized Attempts",
                            value = "$totalUnauthorizedAttempts",
                            subtitle = "Total blocked access/share/dl",
                            icon = Icons.Default.Warning,
                            accentColor = if (totalUnauthorizedAttempts > 0) SoftAmber else MutedGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                Text("DISTRIBUTED PAPERS (${studentTrackings.size})", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldDeep)
            }

            if (studentTrackings.isEmpty()) {
                item {
                    EmptyVaultState(
                        icon = Icons.Default.Analytics,
                        title = "No Tracked Papers",
                        subtitle = "This student has no distributed question papers yet."
                    )
                }
            } else {
                items(studentTrackings, key = { it.id }) { tr ->
                    Card(
                        onClick = { onOpenPaperTracking(tr.paperId) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, SoftBeigeBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(tr.paperTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(
                                    text = if (tr.accessRevoked) "REVOKED" else tr.readStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (tr.accessRevoked) MutedRed else if (tr.readStatus == "SEEN") MutedGreen else SoftAmber
                                )
                            }
                            Text(
                                text = "Views: ${tr.totalViewCount} • Duration: ${formatDurationReadable(tr.totalViewingDurationSeconds)} • Shares Blocked: ${tr.blockedShareAttempts} • Downloads Blocked: ${tr.blockedDownloadAttempts}",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmGrey
                            )
                        }
                    }
                }
            }

            item {
                Text("VERIFIED PLATFORM EVENTS (${verifiedPlatformEvents.size})", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldDeep)
            }
            if (verifiedPlatformEvents.isEmpty()) {
                item {
                    Text(
                        text = "No verified platform screenshot callbacks recorded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmGrey
                    )
                }
            } else {
                items(verifiedPlatformEvents.take(15), key = { "ver_${it.id}" }) { evt ->
                    Surface(
                        color = MutedRedSoft,
                        border = BorderStroke(1.dp, MutedRed.copy(alpha = 0.35f)),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${evt.attemptedAction} (${evt.verificationStatusLabel})", style = MaterialTheme.typography.titleSmall, color = MutedRed)
                            Text("Paper: ${evt.paperTitle} • Source: ${evt.evidenceSourceLabel}", style = MaterialTheme.typography.bodySmall)
                            Text("${evt.reasonForRejection} • ${formatTimestampShort(evt.createdAt)}", style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                        }
                    }
                }
            }

            item {
                Text("POLICY-BLOCKED ATTEMPTS (${policyBlockedAttempts.size})", style = MaterialTheme.typography.labelLarge, color = SoftAmber)
            }
            if (policyBlockedAttempts.isEmpty()) {
                item {
                    Text(
                        text = "No policy-blocked share, download, or access attempts recorded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmGrey
                    )
                }
            } else {
                items(policyBlockedAttempts.take(20), key = { "blk_${it.id}" }) { evt ->
                    Surface(
                        color = SoftAmberSoft,
                        border = BorderStroke(1.dp, SoftAmber.copy(alpha = 0.35f)),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${evt.attemptedAction} (${evt.parsedCategory.label})", style = MaterialTheme.typography.titleSmall, color = SoftAmber)
                            Text("Paper: ${evt.paperTitle} • Target: ${evt.recipientName}", style = MaterialTheme.typography.bodySmall)
                            Text("Source: ${evt.evidenceSourceLabel} • Pending human review • ${formatTimestampShort(evt.createdAt)}", style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                        }
                    }
                }
            }

            item {
                Text("PLATFORM LIMITATIONS & UNKNOWN POSTURE (${platformLimitedSessions.size})", style = MaterialTheme.typography.labelLarge, color = WarmGrey)
            }
            if (platformLimitedSessions.isEmpty()) {
                item {
                    Text(
                        text = "All recorded sessions reported FLAG_SECURE protection (no UNKNOWN OS gaps observed).",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmGrey
                    )
                }
            } else {
                items(platformLimitedSessions.take(10), key = { "lim_${it.id}" }) { tr ->
                    Surface(
                        color = IvorySurface,
                        border = BorderStroke(1.dp, SoftBeigeBorder),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${tr.paperTitle} • ${tr.parsedCaptureState.label}", style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                            Text(tr.parsedCaptureState.detail, style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                        }
                    }
                }
            }

            if (studentLogs.isNotEmpty()) {
                item {
                    Text("VIEWING HISTORY (${studentLogs.size})", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldDeep)
                }
                items(studentLogs.take(25), key = { it.id }) { log ->
                    Surface(
                        color = IvorySurface,
                        border = BorderStroke(1.dp, SoftBeigeBorder),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${log.paperTitle} • ${log.action}", style = MaterialTheme.typography.labelMedium, color = ChampagneGoldDeep)
                                Text(formatTimestampShort(log.createdAt), style = MaterialTheme.typography.labelSmall, color = WarmGrey)
                            }
                            Text(
                                text = "Status: ${log.accessStatus} • Duration: ${formatDurationReadable(log.durationSeconds)} • ${log.deviceInfo}",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmGrey
                            )
                        }
                    }
                }
            }
        }
    }
}
