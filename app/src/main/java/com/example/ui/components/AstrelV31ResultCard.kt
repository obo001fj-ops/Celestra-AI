package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CodeBreakdownReport
import com.example.domain.SecurityCheckStatus
import com.example.domain.SecurityFinding
import com.example.domain.SecurityReviewResult
import com.example.ui.theme.AstrelAmber
import com.example.ui.theme.AstrelBg
import com.example.ui.theme.AstrelBodyText
import com.example.ui.theme.AstrelCardBg
import com.example.ui.theme.AstrelCardBorder
import com.example.ui.theme.AstrelCodeMint
import com.example.ui.theme.AstrelCyanGlow
import com.example.ui.theme.AstrelDeepOrange
import com.example.ui.theme.AstrelEmerald
import com.example.ui.theme.AstrelFixBg
import com.example.ui.theme.AstrelInputBorder
import com.example.ui.theme.AstrelOrange
import com.example.ui.theme.AstrelRose
import com.example.ui.theme.AstrelSubtleText
import com.example.ui.theme.AstrelThreatBg
import com.example.ui.theme.AstrelViolet

@Composable
fun AstrelV31ResultCard(
    result: SecurityReviewResult,
    onSendToChat: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    if (!result.error.isNullOrBlank()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AstrelThreatBg)
                .border(2.dp, AstrelDeepOrange, RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Scan Error",
                    tint = AstrelDeepOrange,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = result.error,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp
                )
            }
        }
        return
    }

    val score = result.postureScore
    val grade = result.gradeInfo
    val (gradeBg, gradeTextColor) = when {
        score >= 85 -> AstrelEmerald to Color.White
        score >= 70 -> AstrelAmber to Color.Black
        score >= 50 -> AstrelOrange to Color.White
        score >= 30 -> AstrelDeepOrange to Color.White
        else -> AstrelRose to Color.White
    }
    val animatedFill by animateFloatAsState(
        targetValue = (score / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700),
        label = "astrel_score_fill"
    )

    val displayName = result.displayQuery.ifBlank { result.target }
    val resolvedName = result.resolvedTarget.ifBlank { result.target }
    val categoryName = result.targetCategory.ifBlank {
        if (result.scanType == "APP" || result.scanType == "DEVICE_APPS") "Android App (Offline)" else "Website / Web App"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AstrelCardBg)
            .border(1.dp, AstrelCardBorder, RoundedCornerShape(18.dp))
            .padding(20.dp)
            .testTag("astrel_v31_result_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Mode Note Banner (Live Online Scan vs Code Breakdown Mode)
        if (result.modeNote.isNotBlank()) {
            Text(
                text = result.modeNote,
                color = AstrelCodeMint,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 19.sp
            )
        }

        // Metadata header
        Text(
            text = "YOU TYPED: \"$displayName\"  •  CELESTRA AUTO-FOUND: $resolvedName  •  TYPE: $categoryName",
            color = AstrelSubtleText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 19.sp
        )

        if (result.httpStatus != null) {
            Text(
                text = "HTTPS ${result.httpStatus}  •  Server: ${result.serverInfo}",
                color = AstrelCyanGlow,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        } else if (result.serverInfo.isNotBlank()) {
            Text(
                text = result.serverInfo,
                color = AstrelCodeMint,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Big Score & Grade Badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Black)) {
                        append("$score")
                    }
                    withStyle(SpanStyle(color = AstrelSubtleText, fontSize = 22.sp, fontWeight = FontWeight.Bold)) {
                        append("/100")
                    }
                }
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(gradeBg)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "${grade.grade} - ${grade.label}",
                        color = gradeTextColor,
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp
                    )
                }
                Text(
                    text = "CELESTRA Security Level",
                    color = AstrelSubtleText,
                    fontSize = 13.sp
                )
            }
        }

        // Gradient Progress Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF222A55))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFill)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(AstrelViolet, AstrelCyanGlow)
                        )
                    )
            )
        }

        // Simple Language House Analogy
        if (result.simpleMeaning.isNotBlank()) {
            Text(
                text = "🏠 What This Means In Simple Language",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                text = result.simpleMeaning,
                color = AstrelBodyText,
                fontSize = 15.sp,
                lineHeight = 23.sp
            )
        }

        // Code Breakdown Card (Live Site HTML or Pasted Code)
        result.codeBreakdown?.let { cb ->
            AstrelCodeBreakdownBox(cb)
        }

        // Full Breakdown - Score By Category
        Text(
            text = "📊 Full Breakdown - Score By Category",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
        Column {
            result.findings.forEachIndexed { index, finding ->
                AstrelFindingRow(finding = finding)
                if (index < result.findings.lastIndex) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = AstrelInputBorder.copy(alpha = 0.65f)
                    )
                }
            }
        }

        // Detailed Threat Stories
        if (result.threatStories.isNotEmpty()) {
            Text(
                text = "🔴 HOW HACKERS CAN STILL INVADE IT - Read This Well",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                text = "Even when baseline encryption is active, attackers look for missing controls. Here are the specific gaps found for $displayName:",
                color = AstrelBodyText,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )
            result.threatStories.forEach { threat ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AstrelThreatBg)
                        .border(2.dp, AstrelDeepOrange, RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "⚠️ ${threat.title}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "How hacker will invade:\n${threat.howHackerInvades}",
                        color = AstrelBodyText,
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AstrelFixBg)
                            .border(2.dp, AstrelEmerald, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "✅ SOLUTION - How to stop it:",
                            color = AstrelCodeMint,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = threat.solutionSummary,
                            color = AstrelBodyText,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                        AstrelCodeTerminalBlock(
                            code = threat.fixCode,
                            onCopy = { copyToClipboard(context, threat.fixCode, "Copied fix snippet") }
                        )
                    }
                }
            }
        }

        // Full Hardening Block
        if (result.fullHardeningSnippet.isNotBlank()) {
            Text(
                text = "🛡️ FULL DEFENSE - COPY ALL THESE TO HARDEN IT",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AstrelFixBg)
                    .border(2.dp, AstrelEmerald, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Copy this whole hardening block:",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                AstrelCodeTerminalBlock(
                    code = result.fullHardeningSnippet,
                    onCopy = { copyToClipboard(context, result.fullHardeningSnippet, "Copied full hardening config") }
                )
            }
        }

        // Final Verdict
        if (result.finalVerdict.isNotBlank()) {
            Text(
                text = "✅ Final Verdict",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                text = result.finalVerdict,
                color = AstrelBodyText,
                fontSize = 15.sp,
                lineHeight = 23.sp
            )
        }

        if (onSendToChat != null) {
            OutlinedButton(
                onClick = onSendToChat,
                border = BorderStroke(1.dp, AstrelViolet),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("send_astrel_report_to_chat_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                    tint = AstrelViolet,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Send Full Report to Chat",
                    color = AstrelViolet,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }

        Text(
            text = "CELESTRA v6.0 • Astrel • UNIVERSAL Scanner - Works For ALL Sites & Apps",
            color = AstrelCodeMint,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun AstrelCodeBreakdownBox(cb: CodeBreakdownReport) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AstrelBg)
            .border(2.dp, AstrelInputBorder, RoundedCornerShape(14.dp))
            .padding(16.dp)
            .testTag("astrel_code_breakdown_box"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "🧬 AUTO CODE BREAKDOWN - What CELESTRA Fetched By Itself",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp
        )
        Text(
            text = "Site / Target: ${cb.title}  •  Code Size: ${cb.sizeChars} chars  •  Headers Found: ${cb.headersFoundCount}",
            color = AstrelCyanGlow,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (cb.headersFoundCount > 0 || cb.liveHeaders.isNotEmpty()) {
            Text(
                text = "🔐 Security Headers Found Live:",
                color = AstrelCodeMint,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            if (cb.liveHeaders.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    cb.liveHeaders.forEach { (hKey, hVal) ->
                        Text(
                            text = "$hKey: $hVal",
                            color = AstrelCodeMint,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            } else {
                Text(
                    text = "Headers hidden or not present — analyzed source code directly",
                    color = AstrelSubtleText,
                    fontSize = 12.sp
                )
            }
        }
        Text(
            text = "📦 Code Analysis:",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        CodeMetricLine("Inline Scripts (XSS risk)", "${cb.inlineScripts} found — Move inline scripts to external JS files.")
        CodeMetricLine("External Scripts", "${cb.externalScripts} — Each third-party script is a supply-chain dependency.")
        CodeMetricLine("Forms / HTTP Forms / Password Fields", "${cb.forms} forms • ${cb.httpForms} HTTP forms (unsafe) • ${cb.passwordFields} password fields")
        CodeMetricLine("Inputs", "${cb.inputs} — Every input must be validated on the server.")
        CodeMetricLine("Dangerous Functions (eval / innerHTML / document.write)", "${cb.dangerousSinks} — Attackers exploit these for DOM XSS.", highlightAlert = cb.dangerousSinks > 0)
        CodeMetricLine("HTTP Links (Mixed Content)", "${cb.httpLinks} — Unencrypted links weaken HTTPS.", highlightAlert = cb.httpLinks > 0)
        CodeMetricLine("document.cookie in JS", "${cb.cookiesInJs} — If > 0, session cookies may be readable by XSS.", highlightAlert = cb.cookiesInJs > 0)
        CodeMetricLine("localStorage / sessionStorage Usage", "${cb.localStorageUsage} — Never store passwords or raw auth tokens here.", highlightAlert = cb.localStorageUsage > 0)
        CodeMetricLine("Hardcoded API Keys / Secrets", "${cb.hardcodedSecrets} — If > 0, key is exposed and should be rotated immediately.", highlightAlert = cb.hardcodedSecrets > 0)
        CodeMetricLine("Server", cb.serverBanner)
    }
}

@Composable
private fun CodeMetricLine(
    label: String,
    value: String,
    highlightAlert: Boolean = false
) {
    Text(
        text = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = if (highlightAlert) AstrelDeepOrange else Color.White,
                    fontWeight = FontWeight.Bold
                )
            ) {
                append("• $label: ")
            }
            withStyle(SpanStyle(color = AstrelBodyText)) {
                append(value)
            }
        },
        fontSize = 13.sp,
        lineHeight = 19.sp
    )
}

@Composable
private fun AstrelFindingRow(finding: SecurityFinding) {
    val (badgeBg, badgeFg, badgeText) = when {
        finding.maxPoints > 0 && finding.points == finding.maxPoints ->
            Triple(AstrelEmerald, Color.White, "SECURE")
        finding.maxPoints > 0 && finding.points == 0 ->
            Triple(AstrelDeepOrange, Color.White, "MISSING")
        finding.maxPoints > 0 ->
            Triple(AstrelAmber, Color.Black, "PARTIAL")
        finding.status == SecurityCheckStatus.PASS ->
            Triple(AstrelEmerald, Color.White, "SECURE")
        finding.status == SecurityCheckStatus.REVIEW ->
            Triple(AstrelDeepOrange, Color.White, "REVIEW")
        else ->
            Triple(AstrelViolet, Color.White, "INFO")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = finding.name,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Text(
                text = finding.plainDescription.ifBlank { finding.details },
                color = AstrelSubtleText,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
            if (finding.plainDescription.isNotBlank() && finding.details.isNotBlank()) {
                Text(
                    text = finding.details,
                    color = AstrelSubtleText.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(badgeBg)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = badgeText,
                    color = badgeFg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )
            }
            if (finding.maxPoints > 0 && finding.points >= 0) {
                Text(
                    text = "${finding.points}/${finding.maxPoints}",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun AstrelCodeTerminalBlock(
    code: String,
    onCopy: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = code,
                color = AstrelCodeMint,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 19.sp,
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
            )
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy security configuration",
                    tint = AstrelCodeMint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String, toastMessage: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("CELESTRA Astrel Config", text))
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}
