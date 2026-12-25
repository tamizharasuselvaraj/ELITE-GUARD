package com.example.ui.contacts

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GroupInvitation
import com.example.data.model.InvitationStatus
import com.example.data.model.UserAccount
import com.example.data.security.InviteSecurityUtils
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedGreenDarkSoft
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedDarkSoft
import com.example.ui.theme.SoftAmber
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider

@Composable
fun InviteAcceptAndOtpScreen(
    currentUser: UserAccount,
    rawToken: String,
    invitation: GroupInvitation?,
    lookupError: String?,
    isLoading: Boolean,
    verificationId: String?,
    otpStatusMessage: String?,
    onSendOtp: (activity: Activity, phoneE164: String) -> Unit,
    onVerifyOtpCode: (verificationId: String, code: String, phoneE164: String) -> Unit,
    onAcceptInvitation: (rawToken: String, verifiedPhoneE164: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var phoneInput by remember(currentUser.phoneE164) { mutableStateOf(currentUser.phoneE164) }
    var otpCode by remember { mutableStateOf("") }

    val normalizedPhone = InviteSecurityUtils.normalizePhoneToE164(phoneInput)
    val alreadyVerified = currentUser.phoneVerified && currentUser.phoneE164.isNotBlank()
    val phoneMatchesInvite = invitation != null &&
        alreadyVerified &&
        (!invitation.phoneRestricted ||
            InviteSecurityUtils.hashPhoneE164(currentUser.phoneE164) == invitation.invitedPhoneHash)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_elite_guard_logo),
                contentDescription = "ELITE GUARD Official Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(18.dp))
            )

            Text(
                text = "Private Group Invitation",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            if (isLoading && invitation == null) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Text("Verifying invitation link...", style = MaterialTheme.typography.bodyMedium)
            } else if (lookupError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MutedRedDarkSoft),
                    border = BorderStroke(1.dp, MutedRed.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Invitation Unavailable", style = MaterialTheme.typography.titleMedium, color = MutedRed)
                        Text(lookupError, style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (invitation != null) {
                val effStatus = invitation.effectiveStatus
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(invitation.groupName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = if (invitation.phoneRestricted) {
                                "Invited by ${invitation.invitedByName} • Restricted to ${invitation.invitedPhoneMasked}"
                            } else {
                                "Invited by ${invitation.invitedByName} • Any OTP-verified phone"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Uses: ${invitation.useCount} / ${invitation.effectiveMaxUses} • Role Granted: Member",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            color = if (effStatus == InvitationStatus.PENDING) MutedGreenDarkSoft else MutedRedDarkSoft,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "STATUS: ${effStatus.label.uppercase()} • REF ${invitation.tokenPrefix}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (effStatus == InvitationStatus.PENDING) MutedGreen else MutedRed,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (effStatus == InvitationStatus.PENDING) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    imageVector = if (alreadyVerified) Icons.Default.CheckCircle else Icons.Default.PhoneAndroid,
                                    contentDescription = null,
                                    tint = if (alreadyVerified) MutedGreen else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (alreadyVerified) "Phone Verified (${InviteSecurityUtils.maskPhone(currentUser.phoneE164)})"
                                    else "Verify Your Phone Number (OTP)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }

                            if (!alreadyVerified) {
                                Text(
                                    "For security, verify the exact phone number that received this invitation using Firebase Phone Authentication SMS OTP. Plain-text OTP codes are never stored.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = phoneInput,
                                    onValueChange = { phoneInput = it },
                                    label = { Text("Phone Number (e.g. +919876543210)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    modifier = Modifier.fillMaxWidth().testTag("otp_phone_input")
                                )
                                if (verificationId == null) {
                                    Button(
                                        onClick = {
                                            if (activity != null && normalizedPhone != null) {
                                                onSendOtp(activity, normalizedPhone)
                                            }
                                        },
                                        enabled = !isLoading && activity != null && normalizedPhone != null,
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("send_otp_button")
                                    ) {
                                        Text("Send SMS OTP")
                                    }
                                } else {
                                    OutlinedTextField(
                                        value = otpCode,
                                        onValueChange = { otpCode = it.filter(Char::isDigit).take(6) },
                                        label = { Text("6-Digit OTP Code") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.fillMaxWidth().testTag("otp_code_input")
                                    )
                                    Button(
                                        onClick = {
                                            if (normalizedPhone != null && otpCode.length == 6) {
                                                onVerifyOtpCode(verificationId, otpCode, normalizedPhone)
                                            }
                                        },
                                        enabled = !isLoading && normalizedPhone != null && otpCode.length == 6,
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("verify_otp_button")
                                    ) {
                                        Text("Verify OTP & Link Phone")
                                    }
                                }
                            } else if (phoneMatchesInvite) {
                                Text(
                                    text = if (invitation.phoneRestricted) {
                                        "Your verified phone matches this private invitation. Tap below to join ${invitation.groupName} as a Member."
                                    } else {
                                        "Your phone number is verified via OTP. Tap below to join ${invitation.groupName} as a Member."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGreen
                                )
                                Button(
                                    onClick = { onAcceptInvitation(rawToken, currentUser.phoneE164) },
                                    enabled = !isLoading,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("accept_invite_button")
                                ) {
                                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Join ${invitation.groupName}")
                                }
                            } else {
                                Text(
                                    "Your verified number (${InviteSecurityUtils.maskPhone(currentUser.phoneE164)}) does not match the invited number (${invitation.invitedPhoneMasked}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftAmber,
                                    textAlign = TextAlign.Start
                                )
                            }

                            if (!otpStatusMessage.isNullOrBlank()) {
                                Text(
                                    text = otpStatusMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftAmber
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dismiss_invite_button")
            ) {
                Text("Back to ELITE GUARD")
            }
        }
    }
}
