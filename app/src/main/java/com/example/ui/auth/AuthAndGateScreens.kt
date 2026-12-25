package com.example.ui.auth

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.ui.components.ContentProtectionPolicyBanner
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBorder
import com.example.ui.theme.ChampagneGoldDeep
import com.example.ui.theme.ChampagneGoldSoft
import com.example.ui.theme.CreamBg
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.IvorySurface
import com.example.ui.theme.MutedGreen
import com.example.ui.theme.MutedGreenSoft
import com.example.ui.theme.MutedRed
import com.example.ui.theme.MutedRedSoft
import com.example.ui.theme.SoftBeigeBorder
import com.example.ui.theme.WarmGrey
import com.example.ui.theme.WarmWhiteCard

@Composable
fun AuthScreen(onAuthSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { },
            scope = scope
        )
    }

    Scaffold(containerColor = CreamBg) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CreamBg)
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = WarmWhiteCard,
                    border = BorderStroke(1.5.dp, ChampagneGoldBorder),
                    modifier = Modifier.size(78.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_elite_guard_logo),
                        contentDescription = "ELITE GUARD emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                            .clip(CircleShape)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = CircleShape,
                    color = ChampagneGoldSoft,
                    border = BorderStroke(1.dp, ChampagneGoldBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = ChampagneGoldDeep,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ZERO-TRUST ACADEMIC VAULT",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGoldDeep
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "ELITE GUARD",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = DeepCharcoal,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Calm, private academic communication with protected question-paper distribution and transparent security monitoring.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarmGrey,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                Card(
                    colors = CardDefaults.cardColors(containerColor = WarmWhiteCard),
                    border = BorderStroke(1.dp, SoftBeigeBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SecurityHighlightRow(
                            icon = Icons.Default.Lock,
                            title = "Encrypted Direct & Group Channels",
                            subtitle = "ECDH P-256 + AES-256-GCM encrypted campus messaging"
                        )
                        SecurityHighlightRow(
                            icon = Icons.Default.VerifiedUser,
                            title = "Protected Question Paper Preview",
                            subtitle = "Dynamic user watermark, FLAG_SECURE, zero export or forward"
                        )
                        SecurityHighlightRow(
                            icon = Icons.Default.AdminPanelSettings,
                            title = "Admin-Only & Role Governance",
                            subtitle = "Private member directory and verified security alerts"
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        color = MutedRedSoft,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MutedRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedRed,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = {
                        errorMessage = null
                        isLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isLoading = false
                            }
                        )
                    },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGoldDeep,
                        contentColor = WarmWhiteCard
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = WarmWhiteCard,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Verifying Google Identity...")
                    } else {
                        Text(
                            text = "Sign in with Google",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Android Credential Manager • Verified Institutional Email",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarmGrey,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SecurityHighlightRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(ChampagneGoldSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = ChampagneGoldDeep, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = DeepCharcoal)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WarmGrey)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    email: String,
    defaultName: String,
    isBusy: Boolean,
    onSubmit: (
        displayName: String,
        registerNumber: String,
        department: String,
        academicYear: String,
        section: String,
        requestedRole: UserRole
    ) -> Unit,
    onSignOut: () -> Unit
) {
    val isBootstrappedAdmin = com.example.data.model.OwnerConfig.isAuthorizedOwnerEmail(email)
    var displayName by remember { mutableStateOf(defaultName) }
    var registerNumber by remember { mutableStateOf(if (isBootstrappedAdmin) "ADMIN-001" else "") }
    val departments = com.example.data.model.InstitutionalDepartments.STANDARD_NAMES
    var department by remember { mutableStateOf(com.example.data.model.InstitutionalDepartments.CSE) }
    var academicYear by remember { mutableStateOf(if (isBootstrappedAdmin) "Owner" else "III Year") }
    var section by remember { mutableStateOf("A") }
    var requestedRole by remember { mutableStateOf(UserRole.ELITE_STUDENT) }
    var deptExpanded by remember { mutableStateOf(false) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.widthIn(max = 540.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Institutional Enrollment", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = email,
                                style = MaterialTheme.typography.labelMedium,
                                color = ChampagneGoldDeep
                            )
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("onboarding_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Sign out", modifier = Modifier.size(18.dp))
                        }
                    }

                    if (isBootstrappedAdmin) {
                        Surface(
                            color = MutedGreenSoft,
                            border = BorderStroke(1.dp, MutedGreen.copy(alpha = 0.35f)),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(
                                text = "Verified primary OWNER identity detected. Your Owner Portal and governance privileges will activate immediately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepCharcoal,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Surface(
                            color = ChampagneGoldSoft,
                            border = BorderStroke(1.dp, ChampagneGoldBorder),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(
                                text = "Direct Access Enrollment: Your Elite Student profile activates immediately upon completion. Admin privileges can only be assigned by the primary Owner.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepCharcoal,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Full Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_name_input")
                    )

                    OutlinedTextField(
                        value = registerNumber,
                        onValueChange = { registerNumber = it },
                        label = { Text("Register Number / Faculty ID") },
                        placeholder = { Text("e.g. CS2026E014") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_reg_input")
                    )

                    ExposedDropdownMenuBox(
                        expanded = deptExpanded,
                        onExpandedChange = { deptExpanded = !deptExpanded }
                    ) {
                        OutlinedTextField(
                            value = department,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Department") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = deptExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = deptExpanded,
                            onDismissRequest = { deptExpanded = false }
                        ) {
                            departments.forEach { dept ->
                                DropdownMenuItem(
                                    text = { Text(dept) },
                                    onClick = {
                                        department = dept
                                        deptExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = academicYear,
                            onValueChange = { academicYear = it },
                            label = { Text("Year / Designation") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = section,
                            onValueChange = { section = it },
                            label = { Text("Section") },
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }

                    if (!isBootstrappedAdmin) {
                        Text("Institutional Track (Requested Tier for Admin Review)", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                UserRole.ELITE_STUDENT to "Elite Student",
                                UserRole.FACULTY to "Admin (Request)"
                            ).forEach { (roleOption, label) ->
                                val selected = requestedRole == roleOption
                                OutlinedButton(
                                    onClick = { requestedRole = roleOption },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (selected) ChampagneGoldSoft else MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) ChampagneGold else MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, color = DeepCharcoal)
                                }
                            }
                        }
                    }

                    ContentProtectionPolicyBanner(compact = true)

                    Button(
                        onClick = {
                            onSubmit(displayName, registerNumber, department, academicYear, section, requestedRole)
                        },
                        enabled = !isBusy && displayName.trim().length >= 2 && registerNumber.trim().isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("complete_enrollment_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = WarmWhiteCard)
                        } else {
                            Text(if (isBootstrappedAdmin) "Initialize Super Admin Vault" else "Enter ELITE GUARD")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountStatusGateScreen(
    user: UserAccount,
    isEmergencyLock: Boolean,
    emergencyReason: String,
    onSignOut: () -> Unit
) {
    val isSuspended = user.status == "SUSPENDED"
    val icon = when {
        isEmergencyLock -> Icons.Default.Lock
        isSuspended -> Icons.Default.Block
        else -> Icons.Default.HourglassTop
    }
    val (tint, softBg) = if (isEmergencyLock || isSuspended) {
        MutedRed to MutedRedSoft
    } else {
        ChampagneGoldDeep to ChampagneGoldSoft
    }
    val headline = when {
        isEmergencyLock -> "Emergency Security Lock Active"
        isSuspended -> "Account Suspended"
        else -> "Verification Pending"
    }
    val description = when {
        isEmergencyLock ->
            "Super Admin has activated Emergency Security Lock: \"$emergencyReason\". Restricted paper viewing and document delivery are temporarily halted while audit logs remain preserved."
        isSuspended ->
            "Your ELITE GUARD account (${user.registerNumber}) is suspended by Security Control Center. All messaging and document access are revoked."
        else ->
            "Your enrollment (${user.registerNumber} • ${user.department}) is queued for Super Admin approval. Once approved, this screen unlocks automatically."
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(softBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(30.dp))
                    }
                    Text(headline, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        color = IvorySurface,
                        border = BorderStroke(1.dp, SoftBeigeBorder),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("USER: ${user.displayName}", style = MaterialTheme.typography.labelMedium, color = DeepCharcoal)
                            Text("ROLE: ${user.parsedRole.label} (Requested: ${user.requestedRole})", style = MaterialTheme.typography.labelSmall, color = ChampagneGoldDeep)
                            Text("STATUS: ${user.status}", style = MaterialTheme.typography.labelSmall, color = tint)
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            }
        }
    }
}
