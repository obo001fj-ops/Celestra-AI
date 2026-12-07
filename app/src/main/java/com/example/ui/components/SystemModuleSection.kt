package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CelestraEngine
import com.example.domain.CyberScanMode
import com.example.domain.PasswordAuditResult
import com.example.domain.PortInfo
import com.example.domain.SecurityReviewResult
import com.example.util.InstalledAppInfo
import com.example.data.api.WebSecurityAuditClient
import com.example.ui.theme.AstrelCardBg
import com.example.ui.theme.AstrelCardBorder
import com.example.ui.theme.AstrelChipBg
import com.example.ui.theme.AstrelCodeMint
import com.example.ui.theme.AstrelEmerald
import com.example.ui.theme.AstrelInputBg
import com.example.ui.theme.AstrelInputBorder
import com.example.ui.theme.AstrelRose
import com.example.ui.theme.AstrelTextMuted
import com.example.ui.theme.AstrelViolet
import com.example.ui.theme.CelestraAmber
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraEmeraldDark
import com.example.ui.theme.CelestraInputBg
import com.example.ui.theme.CelestraRose
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceElevated
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import java.util.Locale

@Composable
fun SystemModuleSection(
    selectedModule: String,
    passwordInput: String,
    passwordAudit: PasswordAuditResult,
    onPasswordChange: (String) -> Unit,
    hashInput: String,
    calculatedHash: String,
    onHashChange: (String) -> Unit,
    selectedPort: PortInfo?,
    onSelectPort: (PortInfo) -> Unit,
    onTestVoiceSpeak: (String) -> Unit,
    onPreviewVoice: () -> Unit = {},
    securityAuditUrl: String = "github.com",
    onSecurityAuditUrlChange: (String) -> Unit = {},
    securityAuditMode: CyberScanMode = CyberScanMode.AUTO,
    onSecurityAuditModeChange: (CyberScanMode) -> Unit = {},
    installedApps: List<InstalledAppInfo> = emptyList(),
    securityAuditResult: SecurityReviewResult? = null,
    isSecurityAuditing: Boolean = false,
    securityScanStatusStep: String = "",
    onRunSecurityAudit: () -> Unit = {},
    onRunAllAppsAudit: () -> Unit = {},
    onRunCodeScan: (String) -> Unit = {},
    onClearSecurityAudit: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(CelestraSurface)
            .border(1.dp, CelestraBorder, RoundedCornerShape(13.dp))
            .padding(16.dp)
            .testTag("system_module_panel")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "System Module Engine",
                    color = CelestraCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Text(
                    text = "CORE: ${selectedModule.uppercase()}",
                    color = CelestraEmerald,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Pro System HTML Module Text
            val moduleDescription = when (selectedModule) {
                "reasoning" -> "INTELLIGENCE CORE\n\nSystem routes your chat assistant window inputs directly through an advanced Gemini LLM framework with fallback to onboard neural heuristics."
                "vision" -> "AI VISION SCANNER ACTIVATED\n\nUsing the hardware interface panel, boot up your camera stream. Line up an item and click 'Capture & Analyze'. The system extracts the raw image payload byte stream and ships it to the Gemini vision model for context recognition."
                "voice" -> "VOICE SYSTEM & AUDIO FEED\n\nDynamic TTS speech engine tuning panels. Speech recognition and spoken response playback."
                "memory" -> "MEMORY STORAGE UNIT\n\nDevice persistence pipeline engine with encrypted SQLite/Room storage for structured system logs and user notes."
                "security" -> "CYBERSECURITY & WEB INTELLIGENCE\n\nInteractive local cryptographic hash validator, real-time password entropy scoring, defensive port matrix, and automated HTTPS website security review (CSP, HSTS, Cookie security & SSRF defense)."
                else -> "Select a module above to activate its integrated sub-systems."
            }

            Text(
                text = moduleDescription,
                color = CelestraTextSecondary,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                modifier = Modifier.testTag("module_output_text")
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Interactive controls per module
            when (selectedModule) {
                "security" -> {
                    SecurityInteractiveControls(
                        passwordInput = passwordInput,
                        passwordAudit = passwordAudit,
                        onPasswordChange = onPasswordChange,
                        hashInput = hashInput,
                        calculatedHash = calculatedHash,
                        onHashChange = onHashChange,
                        selectedPort = selectedPort,
                        onSelectPort = onSelectPort,
                        securityAuditUrl = securityAuditUrl,
                        onSecurityAuditUrlChange = onSecurityAuditUrlChange,
                        securityAuditMode = securityAuditMode,
                        onSecurityAuditModeChange = onSecurityAuditModeChange,
                        installedApps = installedApps,
                        securityAuditResult = securityAuditResult,
                        isSecurityAuditing = isSecurityAuditing,
                        securityScanStatusStep = securityScanStatusStep,
                        onRunSecurityAudit = onRunSecurityAudit,
                        onRunAllAppsAudit = onRunAllAppsAudit,
                        onRunCodeScan = onRunCodeScan,
                        onClearSecurityAudit = onClearSecurityAudit
                    )
                }
                "voice" -> {
                    VoiceInteractiveControls(
                        onPreviewVoice = onPreviewVoice,
                        onTestVoiceSpeak = onTestVoiceSpeak
                    )
                }
                "reasoning" -> {
                    ReasoningInteractiveControls()
                }
            }
        }
    }
}

@Composable
fun SecurityInteractiveControls(
    passwordInput: String,
    passwordAudit: PasswordAuditResult,
    onPasswordChange: (String) -> Unit,
    hashInput: String,
    calculatedHash: String,
    onHashChange: (String) -> Unit,
    selectedPort: PortInfo?,
    onSelectPort: (PortInfo) -> Unit,
    securityAuditUrl: String = "github.com",
    onSecurityAuditUrlChange: (String) -> Unit = {},
    securityAuditMode: CyberScanMode = CyberScanMode.AUTO,
    onSecurityAuditModeChange: (CyberScanMode) -> Unit = {},
    installedApps: List<InstalledAppInfo> = emptyList(),
    securityAuditResult: SecurityReviewResult? = null,
    isSecurityAuditing: Boolean = false,
    securityScanStatusStep: String = "",
    onRunSecurityAudit: () -> Unit = {},
    onRunAllAppsAudit: () -> Unit = {},
    onRunCodeScan: (String) -> Unit = {},
    onClearSecurityAudit: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Password Strength Audit
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(CelestraSurfaceVariant)
                .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "DEFENSIVE PASSWORD ENTROPY AUDITOR",
                color = CelestraCyan,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = passwordInput,
                onValueChange = onPasswordChange,
                label = { Text("Test Password / Passphrase", color = CelestraTextMuted, fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = CelestraInputBg,
                    focusedTextColor = CelestraTextPrimary,
                    unfocusedTextColor = CelestraTextPrimary,
                    focusedBorderColor = CelestraCyan,
                    unfocusedBorderColor = CelestraBorder
                ),
                shape = RoundedCornerShape(8.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            val ratingColor = when (passwordAudit.rating) {
                "Military Grade", "Strong" -> CelestraEmerald
                "Moderate" -> CelestraAmber
                else -> CelestraRose
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Rating: ${passwordAudit.rating}",
                    color = ratingColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Text(
                    text = "Entropy: ${passwordAudit.entropyBits} bits",
                    color = CelestraCyan,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Estimated Time to Crack: ${passwordAudit.crackTimeEstimate}",
                color = CelestraTextSecondary,
                fontSize = 11.sp
            )
        }

        // Cryptographic Hash Tool
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(CelestraSurfaceVariant)
                .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "SHA-256 CRYPTOGRAPHIC HASHER",
                color = CelestraCyan,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = hashInput,
                onValueChange = onHashChange,
                label = { Text("Plaintext Input", color = CelestraTextMuted, fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = CelestraInputBg,
                    focusedTextColor = CelestraTextPrimary,
                    unfocusedTextColor = CelestraTextPrimary,
                    focusedBorderColor = CelestraCyan,
                    unfocusedBorderColor = CelestraBorder
                ),
                shape = RoundedCornerShape(8.dp),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = calculatedHash,
                color = CelestraEmerald,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 14.sp
            )
        }

        // Port Vulnerability Matrix
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(CelestraSurfaceVariant)
                .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "PORT & PROTOCOL DEFENSIVE MATRIX",
                color = CelestraCyan,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CelestraEngine.securityPorts) { port ->
                    val isPortSelected = selectedPort?.port == port.port
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isPortSelected) CelestraCyanDark else CelestraSurface)
                            .border(1.dp, if (isPortSelected) CelestraCyan else CelestraBorder, RoundedCornerShape(6.dp))
                            .clickable { onSelectPort(port) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Port ${port.port}",
                            color = if (isPortSelected) Color.White else CelestraTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            selectedPort?.let { port ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${port.service} • ${port.riskLevel}",
                    color = if (port.riskLevel.contains("High") || port.riskLevel.contains("Critical")) CelestraRose else CelestraEmerald,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = port.description, color = CelestraTextSecondary, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "Defense: ${port.defenseTip}", color = CelestraCyan, fontSize = 11.sp)
            }
        }

        // 4. CELESTRA v4.0 - Powerful Online & Code Breakdown Scanner
        var activeScannerTab by remember { mutableStateOf("site") }
        var codeInput by remember { mutableStateOf("") }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AstrelCardBg)
                .border(1.dp, AstrelCardBorder, RoundedCornerShape(18.dp))
                .padding(18.dp)
                .testTag("web_security_audit_card")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = AstrelViolet,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "CELESTRA ✦ ASTREL v6.0",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "UNIVERSAL Scanner v6.0 • Type ANY name in the world (any bank, school, church, shop, app, or company). CELESTRA finds it and scans live automatically.",
                color = AstrelTextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Mode Chips (Auto / Web / App Offline + secondary Paste Code toggle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CyberScanMode.entries.forEach { mode ->
                    val sel = activeScannerTab == "site" && securityAuditMode == mode
                    FilterChip(
                        selected = sel,
                        onClick = {
                            activeScannerTab = "site"
                            onSecurityAuditModeChange(mode)
                        },
                        label = { Text(mode.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AstrelViolet,
                            selectedLabelColor = Color.White,
                            containerColor = AstrelChipBg,
                            labelColor = AstrelTextMuted
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = sel,
                            borderColor = AstrelInputBorder,
                            selectedBorderColor = AstrelViolet
                        )
                    )
                }
                FilterChip(
                    selected = activeScannerTab == "code",
                    onClick = { activeScannerTab = if (activeScannerTab == "code") "site" else "code" },
                    label = { Text("💻 Paste Code", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    shape = RoundedCornerShape(20.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AstrelViolet,
                        selectedLabelColor = Color.White,
                        containerColor = AstrelChipBg,
                        labelColor = AstrelTextMuted
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = activeScannerTab == "code",
                        borderColor = AstrelInputBorder,
                        selectedBorderColor = AstrelViolet
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (activeScannerTab == "site") {
                // Preset Smart Targets & Installed Apps (all 9 v5.0 targets)
                Text(
                    text = "QUICK TARGETS & INSTALLED APPS:",
                    color = AstrelTextMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(4.dp))
                val presets = listOf(
                    "Access Bank", "Temu", "Shein", "JAMB",
                    "Dangote", "Binance", "opay", "Netflix", "outlier.com"
                )
                val appSuggestions = remember(installedApps) {
                    (listOf("CELESTRA AI") + installedApps.map { it.appName }).distinct().take(6)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        val isSel = securityAuditUrl.equals(preset, ignoreCase = true)
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                onSecurityAuditUrlChange(preset)
                                onSecurityAuditModeChange(CyberScanMode.AUTO)
                            },
                            label = { Text(preset, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AstrelViolet,
                                selectedLabelColor = Color.White,
                                containerColor = AstrelChipBg,
                                labelColor = Color.White
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSel,
                                borderColor = AstrelInputBorder,
                                selectedBorderColor = AstrelViolet
                            )
                        )
                    }
                    appSuggestions.forEach { appName ->
                        val isSel = securityAuditUrl.equals(appName, ignoreCase = true) && securityAuditMode == CyberScanMode.APP
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                onSecurityAuditUrlChange(appName)
                                onSecurityAuditModeChange(CyberScanMode.APP)
                            },
                            label = { Text("App: $appName", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AstrelEmerald,
                                selectedLabelColor = Color.White,
                                containerColor = AstrelChipBg,
                                labelColor = AstrelEmerald
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSel,
                                borderColor = AstrelInputBorder,
                                selectedBorderColor = AstrelEmerald
                            )
                        )
                    }
                }

                if (securityScanStatusStep.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = securityScanStatusStep,
                        color = AstrelCodeMint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Target Input
                OutlinedTextField(
                    value = securityAuditUrl,
                    onValueChange = onSecurityAuditUrlChange,
                    label = { Text("App Name, Website (.com), or Company", color = AstrelTextMuted, fontSize = 12.sp) },
                    placeholder = { Text("e.g. opay, outlier.com, gpt4...", color = AstrelTextMuted, fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth().testTag("security_audit_url_input"),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AstrelInputBg,
                        unfocusedContainerColor = AstrelInputBg,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = AstrelViolet,
                        unfocusedBorderColor = AstrelInputBorder,
                        cursorColor = AstrelViolet
                    ),
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Action Buttons
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onRunSecurityAudit,
                        enabled = !isSecurityAuditing,
                        colors = ButtonDefaults.buttonColors(containerColor = AstrelViolet),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("run_security_audit_button")
                    ) {
                        if (isSecurityAuditing) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fetching...", fontSize = 13.sp, color = Color.White)
                        } else {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SCAN ANY SITE / APP NOW", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Black)
                        }
                    }

                    OutlinedButton(
                        onClick = onRunAllAppsAudit,
                        enabled = !isSecurityAuditing,
                        border = BorderStroke(1.dp, AstrelEmerald),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("run_all_apps_audit_button")
                    ) {
                        Text("All Apps", color = AstrelEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    if (securityAuditResult != null) {
                        OutlinedButton(
                            onClick = onClearSecurityAudit,
                            border = BorderStroke(1.dp, AstrelRose),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Clear", color = AstrelRose, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                // 💻 Scan My Code Mode
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    placeholder = {
                        Text(
                            "Paste your HTML / JS / Python code here... CELESTRA will break it down line by line.",
                            color = AstrelTextMuted,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    textStyle = TextStyle(
                        color = AstrelCodeMint,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 18.sp
                    ),
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AstrelInputBg,
                        unfocusedContainerColor = AstrelInputBg,
                        focusedTextColor = AstrelCodeMint,
                        unfocusedTextColor = AstrelCodeMint,
                        focusedBorderColor = AstrelViolet,
                        unfocusedBorderColor = AstrelInputBorder,
                        cursorColor = AstrelCodeMint
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { codeInput = WebSecurityAuditClient.SAMPLE_VULNERABLE_CODE },
                        border = BorderStroke(1.dp, AstrelInputBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Sample Code", color = AstrelTextMuted, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onRunCodeScan(codeInput) },
                        enabled = codeInput.isNotBlank() && !isSecurityAuditing,
                        colors = ButtonDefaults.buttonColors(containerColor = AstrelViolet),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("🔍 ANALYZE MY CODE", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Black)
                    }
                    if (securityAuditResult != null) {
                        OutlinedButton(
                            onClick = onClearSecurityAudit,
                            border = BorderStroke(1.dp, AstrelRose),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Clear", color = AstrelRose, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Results Display using v4.0 Astrel Card
            securityAuditResult?.let { res ->
                Spacer(modifier = Modifier.height(14.dp))
                AstrelV31ResultCard(result = res)
            }
        }
    }
}

@Composable
fun VoiceInteractiveControls(
    onPreviewVoice: () -> Unit = {},
    onTestVoiceSpeak: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CelestraSurfaceVariant)
            .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "CELESTRA VOICE AUDIO",
            color = CelestraCyan,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Test CELESTRA spoken output directly:",
            color = CelestraTextSecondary,
            fontSize = 12.sp
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onPreviewVoice,
                colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("preview_selected_voice_button")
            ) {
                Text("Preview Voice", color = Color.White, fontSize = 11.sp)
            }
            Button(
                onClick = { onTestVoiceSpeak("Hello! I'm Celestra, your friendly assistant. How can I help you today?") },
                colors = ButtonDefaults.buttonColors(containerColor = CelestraSurfaceElevated),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text("Friendly Greeting", color = CelestraTextPrimary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun ReasoningInteractiveControls() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CelestraSurfaceVariant)
            .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
            .padding(12.dp)
    ) {
        Text(
            text = "LIVE REASONING & EVIDENCE PIPELINE",
            color = CelestraCyan,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "• Warm human conversational personality with CELESTRA identity\n" +
                    "• Real-time internet proof, citations, and reference pictures\n" +
                    "• Camera & Photo Gallery object detection with live lookup\n" +
                    "• 5 human voice options (Gentle/Bold/Slow Female & Male)\n" +
                    "• Mathematical verification & Onboard Fallback Core",
            color = CelestraEmerald,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 18.sp
        )
    }
}

private fun sin(rad: Double) = kotlin.math.sin(rad)
private fun cos(rad: Double) = kotlin.math.cos(rad)
