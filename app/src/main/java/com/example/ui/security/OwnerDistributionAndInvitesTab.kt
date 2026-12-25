package com.example.ui.security

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppRelease
import com.example.data.model.GroupInvitation
import com.example.data.model.InvitationStatus
import com.example.data.model.InvitationUsage
import com.example.data.security.InviteSecurityUtils
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedGreenDarkSoft
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedDarkSoft
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.SoftAmberDarkSoft
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun OwnerDistributionAndInvitesTab(
    latestAppRelease: AppRelease?,
    invitations: List<GroupInvitation>,
    invitationUsages: List<InvitationUsage>,
    onPublishAppRelease: (
        versionName: String,
        versionCode: Long,
        apkDownloadUrl: String,
        fileSizeLabel: String,
        releaseNotes: String,
        sha256Checksum: String,
        iosDistributionUrl: String,
        iosVersionName: String
    ) -> Unit,
    onRevokeInvitation: (GroupInvitation) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var versionName by remember(latestAppRelease?.versionName) {
        mutableStateOf(latestAppRelease?.versionName?.ifBlank { "1.0.0" } ?: "1.0.0")
    }
    var versionCodeInput by remember(latestAppRelease?.versionCode) {
        mutableStateOf((latestAppRelease?.versionCode ?: 1L).toString())
    }
    var apkUrlInput by remember(latestAppRelease?.apkDownloadUrl) {
        mutableStateOf(latestAppRelease?.apkDownloadUrl.orEmpty())
    }
    var fileSizeInput by remember(latestAppRelease?.fileSizeLabel) {
        mutableStateOf(latestAppRelease?.fileSizeLabel.orEmpty())
    }
    var releaseNotesInput by remember(latestAppRelease?.releaseNotes) {
        mutableStateOf(latestAppRelease?.releaseNotes.orEmpty())
    }
    var checksumInput by remember(latestAppRelease?.sha256Checksum) {
        mutableStateOf(latestAppRelease?.sha256Checksum.orEmpty())
    }
    var iosUrlInput by remember(latestAppRelease?.iosDistributionUrl) {
        mutableStateOf(latestAppRelease?.iosDistributionUrl.orEmpty())
    }
    var iosVersionInput by remember(latestAppRelease?.iosVersionName) {
        mutableStateOf(latestAppRelease?.iosVersionName.orEmpty())
    }

    val apkUrlValid = apkUrlInput.isBlank() || InviteSecurityUtils.isValidHttpsUrl(apkUrlInput)
    val iosUrlValid = iosUrlInput.isBlank() || InviteSecurityUtils.isValidHttpsUrl(iosUrlInput)
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("owner_invites_and_apk_tab")
    ) {
        // Official App Release Manager
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Official App Release & APK URL",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "Configure your official GitHub Releases asset URL or HTTPS hosting URL. Only verified HTTPS links are shown to invited users; iPhones use the optional iOS TestFlight / App Store link.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = versionName,
                            onValueChange = { versionName = it },
                            label = { Text("Version (e.g. 1.2.0)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("release_version_name_input")
                        )
                        OutlinedTextField(
                            value = versionCodeInput,
                            onValueChange = { versionCodeInput = it.filter(Char::isDigit).take(8) },
                            label = { Text("Build #") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(110.dp).testTag("release_version_code_input")
                        )
                    }
                    OutlinedTextField(
                        value = apkUrlInput,
                        onValueChange = { apkUrlInput = it },
                        label = { Text("Official Android APK Download URL (https://...)") },
                        isError = !apkUrlValid,
                        supportingText = if (!apkUrlValid) {
                            { Text("Must be a valid https:// URL with no spaces.") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("release_apk_url_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = fileSizeInput,
                            onValueChange = { fileSizeInput = it },
                            label = { Text("APK Size (e.g. 28 MB)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = iosVersionInput,
                            onValueChange = { iosVersionInput = it },
                            label = { Text("iOS Ver (Optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = iosUrlInput,
                        onValueChange = { iosUrlInput = it },
                        label = { Text("iOS TestFlight / App Store URL (Optional)") },
                        isError = !iosUrlValid,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("release_ios_url_input")
                    )
                    OutlinedTextField(
                        value = checksumInput,
                        onValueChange = { checksumInput = it },
                        label = { Text("SHA-256 Checksum (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = releaseNotesInput,
                        onValueChange = { releaseNotesInput = it },
                        label = { Text("Release Notes / Update Information") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onPublishAppRelease(
                                versionName,
                                versionCodeInput.toLongOrNull() ?: 1L,
                                apkUrlInput,
                                fileSizeInput,
                                releaseNotesInput,
                                checksumInput,
                                iosUrlInput,
                                iosVersionInput
                            )
                        },
                        enabled = apkUrlValid && iosUrlValid && versionName.trim().isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("publish_release_button")
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save Official Release")
                    }
                }
            }
        }

        // Invitation Management Header
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Invitation Management (${invitations.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Track all generated group invitations, usage counts, expiration dates, and revocations. Joined users automatically receive normal Member permissions only.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (invitations.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No invitations generated yet. Use Contacts → Generate Group Invitation to issue secure tokens.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(invitations, key = { "owner_inv_${it.id}" }) { inv ->
                val status = inv.effectiveStatus
                val (bg, fg) = when (status) {
                    InvitationStatus.PENDING -> SoftAmberDarkSoft to SoftAmber
                    InvitationStatus.ACCEPTED -> MutedGreenDarkSoft to MutedGreen
                    InvitationStatus.REVOKED, InvitationStatus.EXPIRED -> MutedRedDarkSoft to MutedRed
                }
                val refLink = "${InviteSecurityUtils.WEB_INVITE_BASE_URL} (Ref: ${inv.tokenPrefix})"
                val shareMsg = InviteSecurityUtils.buildInvitationMessageFromLink(
                    inviteLink = refLink,
                    apkDownloadUrl = latestAppRelease?.apkDownloadUrl.orEmpty(),
                    iosDistributionUrl = latestAppRelease?.iosDistributionUrl.orEmpty()
                )
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().testTag("owner_invite_card_${inv.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = inv.groupName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(color = bg, shape = MaterialTheme.shapes.small) {
                                Text(
                                    text = status.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "Ref: ${inv.tokenPrefix} • For: ${inv.invitedContactName} (${inv.invitedPhoneMasked})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Created by: ${inv.invitedByName} • ${formatTimestampShort(inv.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Uses: ${inv.useCount} / ${inv.effectiveMaxUses} • Expires: ${inv.expiresAt?.toDate()?.let { dateFmt.format(it) } ?: "N/A"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cb?.setPrimaryClip(ClipData.newPlainText("Elite Guard Invite Ref", shareMsg))
                                    onShowMessage("Reference invite template copied. Full secret link is shown once at creation for security.")
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val wa = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=${Uri.encode(shareMsg)}"))
                                    try {
                                        context.startActivity(wa)
                                    } catch (_: Exception) {
                                        val s = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareMsg)
                                        }
                                        context.startActivity(Intent.createChooser(s, "Share Invitation"))
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("WA", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                                        putExtra(Intent.EXTRA_SUBJECT, "ELITE GUARD – Group Invitation")
                                        putExtra(Intent.EXTRA_TEXT, shareMsg)
                                    }
                                    try {
                                        context.startActivity(mail)
                                    } catch (_: Exception) {
                                        onShowMessage("No email app available.")
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Email", maxLines = 1)
                            }
                        }
                        if (status == InvitationStatus.PENDING) {
                            OutlinedButton(
                                onClick = { onRevokeInvitation(inv) },
                                border = BorderStroke(1.dp, MutedRed.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_revoke_invite_${inv.id}")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = MutedRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Revoke Invitation", color = MutedRed)
                            }
                        }
                    }
                }
            }
        }

        // Joined Members History (from immutable invitation_usages)
        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = "Joined Members via Invitations (${invitationUsages.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (invitationUsages.isEmpty()) {
            item {
                Text(
                    text = "No invitation redemptions recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(invitationUsages, key = { "usage_${it.id}" }) { u ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${u.userName} joined ${u.groupName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Phone: ${u.phoneMasked} • Platform: ${u.platform} • ${formatTimestampShort(u.usedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
