package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.camera.CameraIntelligenceUiState
import com.example.camera.CameraResourceCoordinator
import com.example.camera.IdentityProvider
import com.example.camera.IdentityVerificationStatus
import com.example.service.CelestraAccessibilityService
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraRose
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdentityIntelligencePanel(
    state: CameraIntelligenceUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleConsent: (Boolean) -> Unit,
    onSelectProvider: (IdentityProvider) -> Unit,
    onSubmitVerification: (middleNameAnswer: String, previewView: PreviewView?) -> Unit,
    onAnalyzeLivenessFrame: (PreviewView?) -> Unit,
    onWithdrawAndDeleteAll: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    var middleNameAnswer by remember { mutableStateOf("") }
    var previewRef by remember { mutableStateOf<PreviewView?>(null) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            onToggleEnabled(true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = "Identity and Camera Intelligence",
                    tint = CelestraCyan
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Identity & Camera Intelligence 2.0",
                        color = CelestraTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Triggered by ${state.lastTrigger.label} • Independent Module",
                        color = CelestraCyanDark,
                        fontSize = 11.sp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Synchronized Master Toggle (Manual Switch <-> Voice <-> Text)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CelestraSurfaceVariant)
                        .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.enabled) "Identity Intelligence: ON" else "Identity Intelligence: OFF",
                            color = CelestraTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Say \"Celestra, activate identity intelligence\" or toggle here.",
                            color = CelestraTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable && !hasCameraPermission) {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                onToggleEnabled(wantEnable)
                            }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = CelestraEmerald),
                        modifier = Modifier.testTag("identity_master_switch")
                    )
                }

                if (state.coordinatorNotice.isNotBlank()) {
                    Text(
                        text = state.coordinatorNotice,
                        color = CelestraCyanDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("identity_coordinator_notice")
                    )
                }

                // Consent Gate
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Biometric Verification Consent",
                            color = CelestraTextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Images stay transient in memory; only Keystore-encrypted status is stored.",
                            color = CelestraTextMuted,
                            fontSize = 10.sp
                        )
                    }
                    Switch(
                        checked = state.record.consentGranted,
                        onCheckedChange = onToggleConsent,
                        colors = SwitchDefaults.colors(checkedTrackColor = CelestraEmerald),
                        modifier = Modifier.testTag("identity_consent_switch")
                    )
                }

                // Camera preview only when enabled, consent granted, permission granted, and no conflict
                val conflictOwner = CameraResourceCoordinator.currentConflictFor(CameraResourceCoordinator.OWNER_IDENTITY_CAMERA)
                if (state.enabled && hasCameraPermission && conflictOwner == null) {
                    CameraScannerView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp),
                        isScanningActive = state.record.status == IdentityVerificationStatus.VERIFYING,
                        ownerTag = CameraResourceCoordinator.OWNER_IDENTITY_CAMERA,
                        onPreviewViewCreated = { previewRef = it }
                    )
                    OutlinedButton(
                        onClick = { onAnalyzeLivenessFrame(previewRef) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("identity_check_liveness_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check Face Framing & Lighting", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (state.enabled && !hasCameraPermission) {
                    OutlinedButton(
                        onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Grant Camera Permission for Identity Preview", fontSize = 12.sp)
                    }
                }

                if (state.livenessResult != null) {
                    Text(
                        text = state.livenessResult.summary,
                        color = if (state.livenessResult.passedBasicLiveness) CelestraEmerald else CelestraTextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // One-Question Gate
                Text(
                    text = "One-Question Verification Gate",
                    color = CelestraTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    text = state.questionPrompt,
                    color = CelestraCyanDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                OutlinedTextField(
                    value = middleNameAnswer,
                    onValueChange = { middleNameAnswer = it },
                    label = { Text("Your middle name (voice or text)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("identity_middle_name_input")
                )

                Text("Identity Verification Provider", color = CelestraTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IdentityProvider.entries.forEach { prov ->
                        FilterChip(
                            selected = state.record.provider == prov,
                            onClick = { onSelectProvider(prov) },
                            label = { Text(prov.displayName, fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Button(
                    onClick = { onSubmitVerification(middleNameAnswer, previewRef) },
                    enabled = state.record.status != IdentityVerificationStatus.VERIFYING,
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("identity_verify_submit_button")
                ) {
                    Text("Verify Identity Now", color = Color.White, fontWeight = FontWeight.Bold)
                }

                // Result Banner
                val rec = state.record
                if (rec.explanation.isNotBlank() || rec.verifiedDisplayName != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CelestraSurfaceVariant)
                            .border(
                                1.dp,
                                if (rec.status == IdentityVerificationStatus.VERIFIED) CelestraEmerald else CelestraBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Status: ${rec.status.name} (${rec.provider.displayName})",
                            color = if (rec.status == IdentityVerificationStatus.VERIFIED) CelestraEmerald else CelestraTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        rec.verifiedDisplayName?.let { name ->
                            Text("Verified Identity: $name", color = CelestraEmerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text(rec.explanation, color = CelestraTextSecondary, fontSize = 11.sp)
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // Device Agent Accessibility shortcut + Privacy deletion
                val accessibilityOn = CelestraAccessibilityService.isServiceEnabled()
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("identity_accessibility_shortcut")
                ) {
                    Icon(Icons.Default.AccessibilityNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (accessibilityOn) "Device Screen Agent: ENABLED" else "Enable Device Screen Agent (Optional)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onWithdrawAndDeleteAll,
                    border = BorderStroke(1.dp, CelestraRose),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("identity_delete_data_button")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = CelestraRose, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete Identity Data & Withdraw Consent", color = CelestraRose, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close", color = CelestraCyanDark, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = CelestraSurface
    )
}
