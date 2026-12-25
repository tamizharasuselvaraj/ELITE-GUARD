package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ConfidentialityLevel
import com.example.data.model.InvestigationStatus
import com.example.data.model.SecuritySeverity
import com.example.data.model.UserRole
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.ChampagneGoldSoft
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedGreenSoft
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedSoft
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.SoftAmberSoft
import com.example.ui.theme.SoftBeigeBorder
import com.example.ui.theme.WarmGrey
import com.example.ui.theme.WarmTaupe
import com.example.ui.theme.WarmTaupeSoft
import com.example.ui.theme.WarmWhiteCard
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun RoleBadge(role: UserRole, modifier: Modifier = Modifier) {
    val (fg, bg) = when (role) {
        UserRole.SUPER_ADMIN -> MutedRed to MutedRedSoft
        UserRole.FACULTY -> ChampagneGoldDeep to ChampagneGoldSoft
        UserRole.ELITE_STUDENT -> WarmTaupe to WarmTaupeSoft
        UserRole.ACADEMIC_STUDENT -> MutedGreen to MutedGreenSoft
    }
    Surface(
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.30f)),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Text(
            text = role.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ConfidentialityBadge(level: ConfidentialityLevel, modifier: Modifier = Modifier) {
    val (fg, bg) = when (level) {
        ConfidentialityLevel.ELITE_RESTRICTED -> MutedRed to MutedRedSoft
        ConfidentialityLevel.CONFIDENTIAL -> SoftAmber to SoftAmberSoft
        ConfidentialityLevel.INTERNAL -> ChampagneGoldDeep to ChampagneGoldSoft
        ConfidentialityLevel.PUBLIC -> MutedGreen to MutedGreenSoft
    }
    Surface(
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.32f)),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Text(
            text = level.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun SeverityBadge(severity: SecuritySeverity, modifier: Modifier = Modifier) {
    val (fg, bg) = when (severity) {
        SecuritySeverity.CRITICAL -> MutedRed to MutedRedSoft
        SecuritySeverity.HIGH -> SoftAmber to SoftAmberSoft
        SecuritySeverity.MEDIUM -> ChampagneGoldDeep to ChampagneGoldSoft
        SecuritySeverity.LOW -> MutedGreen to MutedGreenSoft
    }
    Surface(
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.32f)),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Text(
            text = severity.name,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun InvestigationStatusBadge(status: InvestigationStatus, modifier: Modifier = Modifier) {
    val (fg, bg) = when (status) {
        InvestigationStatus.NEW -> MutedRed to MutedRedSoft
        InvestigationStatus.UNDER_REVIEW, InvestigationStatus.INVESTIGATING -> SoftAmber to SoftAmberSoft
        InvestigationStatus.ESCALATED_TO_ADMIN -> WarmTaupe to WarmTaupeSoft
        InvestigationStatus.RESOLVED, InvestigationStatus.FALSE_POSITIVE -> MutedGreen to MutedGreenSoft
    }
    Surface(
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.30f)),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Text(
            text = status.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun SecurityMetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EmptyVaultState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(ChampagneGoldSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = ChampagneGoldDeep, modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun UserAvatarCircle(
    name: String,
    online: Boolean = false,
    accentColor: Color = ChampagneGold,
    modifier: Modifier = Modifier
) {
    val initials = name.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "EG" }

    Box(modifier = modifier.size(46.dp)) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.20f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (online) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(WarmWhiteCard)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(MutedGreen)
            )
        }
    }
}

@Composable
fun ContentProtectionPolicyBanner(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Surface(
        color = ChampagneGoldSoft.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, SoftBeigeBorder),
        shape = MaterialTheme.shapes.small,
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = if (compact) {
                "ELITE GUARD Content Protection Policy active — unauthorized sharing, export, or forwarding is restricted and audited."
            } else {
                "ELITE GUARD Content Protection Policy: Confidential academic content and examination papers are restricted to authorized recipients inside the protected viewer. Unauthorized forwarding, downloading, printing, or external sharing is blocked by policy and recorded for security review."
            },
            style = MaterialTheme.typography.labelSmall,
            color = WarmGrey,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

fun formatTimestampShort(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Just now"
    return SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(date)
}

fun formatTimeOnly(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "--:--"
    return SimpleDateFormat("HH:mm", Locale.US).format(date)
}
