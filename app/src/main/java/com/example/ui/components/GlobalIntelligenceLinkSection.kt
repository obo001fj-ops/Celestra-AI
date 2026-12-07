package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.CelestraViolet

@Composable
fun GlobalIntelligenceLinkSection(
    apiKeyInput: String,
    onApiKeyChange: (String) -> Unit,
    onSaveApiKey: () -> Unit,
    onClearApiKey: () -> Unit,
    activeKeySource: String,
    openAiKeyInput: String = "",
    onOpenAiKeyChange: (String) -> Unit = {},
    openAiModel: String = "gpt-5.4",
    onOpenAiModelChange: (String) -> Unit = {},
    metaKeyInput: String = "",
    onMetaKeyChange: (String) -> Unit = {},
    anthropicKeyInput: String = "",
    onAnthropicKeyChange: (String) -> Unit = {},
    tavilyKeyInput: String = "",
    onTavilyKeyChange: (String) -> Unit = {},
    searchKeyInput: String = "",
    onSearchKeyChange: (String) -> Unit = {},
    isConsensusMode: Boolean = true,
    onToggleConsensusMode: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isPasswordVisible by remember { mutableStateOf(false) }
    var isExpanded by remember { mutableStateOf(false) }
    var showDirectives by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current

    val hasGemini = apiKeyInput.isNotBlank()
    val hasOpenAi = openAiKeyInput.isNotBlank()
    val hasMeta = metaKeyInput.isNotBlank()
    val hasAnthropic = anthropicKeyInput.isNotBlank()
    val hasTavily = tavilyKeyInput.isNotBlank()
    val hasSerper = searchKeyInput.isNotBlank()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(CelestraSurface)
            .border(1.dp, CelestraBorder, RoundedCornerShape(13.dp))
            .padding(14.dp)
            .testTag("api_key_manager_panel")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Hub,
                        contentDescription = "Intelligence Link",
                        tint = CelestraCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Intelligence & Multi-Model Link",
                        color = CelestraTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                TextButton(onClick = { isExpanded = !isExpanded }) {
                    Text(
                        text = if (isExpanded) "Hide" else "Manage Keys",
                        color = CelestraCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Text(
                text = "Optional API keys for Gemini, OpenAI, Meta, Claude, and Web Search. Works free without any keys.",
                color = CelestraTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )

            // Status Badges Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadge(
                    label = if (hasGemini) "● GEMINI: LINKED" else "○ GEMINI: STANDBY",
                    active = hasGemini
                )
                StatusBadge(
                    label = if (hasOpenAi) "● OPENAI: LINKED" else "○ OPENAI: STANDBY",
                    active = hasOpenAi
                )
                StatusBadge(
                    label = if (hasMeta) "● META: LINKED" else "● META: ACTIVE",
                    active = true,
                    color = CelestraCyanDark
                )
                StatusBadge(
                    label = if (hasAnthropic) "● CLAUDE: LINKED" else "○ CLAUDE: STANDBY",
                    active = hasAnthropic
                )
                StatusBadge(
                    label = if (hasTavily) "● TAVILY: ADVANCED" else if (hasSerper) "● SERPER: CUSTOM" else "● WEB PROOF: BUILT-IN",
                    active = true,
                    color = CelestraEmerald
                )
                StatusBadge(
                    label = if (isConsensusMode) "⚛ CONSENSUS: ON" else "⚛ DIRECT MODE",
                    active = isConsensusMode,
                    color = CelestraCyan
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    // Consensus Mode Toggle Chip
                    FilterChip(
                        selected = isConsensusMode,
                        onClick = onToggleConsensusMode,
                        label = {
                            Text(
                                text = if (isConsensusMode) "⚛ Multi-Model Consensus: ACTIVE (Web Grounding)"
                                else "⚛ Direct Engine Mode",
                                fontSize = 11.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CelestraSurfaceElevated,
                            selectedLabelColor = CelestraTextPrimary,
                            containerColor = CelestraSurfaceVariant,
                            labelColor = CelestraTextSecondary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("consensus_mode_toggle_chip")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 1. Gemini Key
                    Text(
                        text = "1. Google Gemini API Key (Primary Reasoning Engine)",
                        color = CelestraCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = onApiKeyChange,
                        placeholder = {
                            Text("AIzaSy... (Gemini 2.5 / 1.5 Flash)", color = CelestraTextMuted, fontSize = 12.sp)
                        },
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                Icon(
                                    imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle visibility",
                                    tint = Color(0xFFD6A4FF)
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Psychology, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_input_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // 2. OpenAI Key & Model Specification
                    Text(
                        text = "2. OpenAI API Key (Model: $openAiModel)",
                        color = CelestraCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = openAiKeyInput,
                        onValueChange = onOpenAiKeyChange,
                        placeholder = {
                            Text("sk-... (Optional: Multi-Model Consensus)", color = CelestraTextMuted, fontSize = 12.sp)
                        },
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = {
                            Icon(Icons.Default.SmartToy, contentDescription = null, tint = CelestraEmerald, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("openai_key_input_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    // OpenAI Model Selection Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("gpt-5.4", "gpt-6-astra", "gpt-4o", "gpt-4o-mini").forEach { m ->
                            FilterChip(
                                selected = openAiModel == m,
                                onClick = { onOpenAiModelChange(m) },
                                label = { Text(m, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CelestraCyanDark,
                                    selectedLabelColor = Color.White,
                                    containerColor = CelestraSurfaceVariant,
                                    labelColor = CelestraTextSecondary
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 3. Meta LLaMA Key (OpenRouter / Meta)
                    Text(
                        text = "3. Meta LLaMA 3.3 Key (OpenRouter / Meta)",
                        color = CelestraCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = metaKeyInput,
                        onValueChange = onMetaKeyChange,
                        placeholder = {
                            Text("sk-or-... (Optional: Uses Gemini Direct if blank)", color = CelestraTextMuted, fontSize = 12.sp)
                        },
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = {
                            Icon(Icons.Default.Psychology, contentDescription = null, tint = Color(0xFF60A5FA), modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("meta_key_input_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // 4. Anthropic Key
                    Text(
                        text = "4. Anthropic Claude API Key (Consensus Node: claude-3-5-sonnet)",
                        color = CelestraCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = anthropicKeyInput,
                        onValueChange = onAnthropicKeyChange,
                        placeholder = {
                            Text("sk-ant-... (Optional: Claude Reasoning Node)", color = CelestraTextMuted, fontSize = 12.sp)
                        },
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFFFFB454), modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("anthropic_key_input_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // 4. Tavily Web Research Key
                    Text(
                        text = "4. Tavily Advanced Search Key (Deep Internet Research)",
                        color = CelestraCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = tavilyKeyInput,
                        onValueChange = onTavilyKeyChange,
                        placeholder = {
                            Text("tvly-... (Optional: Advanced Web Grounding & Citations)", color = CelestraTextMuted, fontSize = 12.sp)
                        },
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF53E5B5), modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tavily_key_input_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // 5. Serper Search Key
                    Text(
                        text = "5. Serper Search Key (Alternative Google Search Grounding)",
                        color = CelestraCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = searchKeyInput,
                        onValueChange = onSearchKeyChange,
                        placeholder = {
                            Text("Optional (Uses built-in DuckDuckGo grounding if blank)", color = CelestraTextMuted, fontSize = 12.sp)
                        },
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = {
                            Icon(Icons.Default.Language, contentDescription = null, tint = Color(0xFF88C0D0), modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_key_input_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Buttons Row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Button(
                            onClick = {
                                val clip = clipboardManager.getText()?.text
                                if (!clip.isNullOrBlank()) {
                                    val trimmed = clip.trim()
                                    when {
                                        trimmed.startsWith("sk-ant-") -> onAnthropicKeyChange(trimmed)
                                        trimmed.startsWith("sk-") -> onOpenAiKeyChange(trimmed)
                                        trimmed.startsWith("tvly-") -> onTavilyKeyChange(trimmed)
                                        else -> onApiKeyChange(trimmed)
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CelestraSurfaceElevated),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("paste_api_key_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentPaste,
                                contentDescription = "Paste Key",
                                tint = CelestraCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Paste Clipboard", color = CelestraTextPrimary)
                        }

                        Button(
                            onClick = onSaveApiKey,
                            colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("save_api_key_button")
                        ) {
                            Text("Save All Keys", color = Color.White)
                        }

                        if (hasGemini || hasOpenAi || hasAnthropic || hasTavily || hasSerper) {
                            Button(
                                onClick = onClearApiKey,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFEE4E2)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("clear_api_key_button")
                            ) {
                                Text("Clear Keys", color = CelestraRose)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(
    label: String,
    active: Boolean,
    color: Color = CelestraEmerald,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) CelestraEmeraldDark else CelestraSurfaceVariant)
            .border(
                1.dp,
                if (active) color.copy(alpha = 0.5f) else CelestraBorder,
                RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (active) color else CelestraTextSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
    }
}
