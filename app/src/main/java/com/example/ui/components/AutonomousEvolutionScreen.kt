package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.AutonomousEvolutionEngine
import com.example.util.EvolutionDiagnosticsReport
import com.example.util.EvolutionEngineStore
import java.util.Locale

private val EvoBg = Color(0xFF050A12)
private val EvoHeader = Color(0xFF0A1628)
private val EvoCard = Color(0xFF0E1E33)
private val EvoBorder = Color(0xFF1E3A5A)
private val EvoInput = Color(0xFF07101F)
private val EvoCyan = Color(0xFF00E5FF)
private val EvoMint = Color(0xFF00FF9D)
private val EvoEmerald = Color(0xFF00C853)
private val EvoAmber = Color(0xFFFFC107)
private val EvoRed = Color(0xFFFF5252)
private val EvoMuted = Color(0xFF94A3B8)

private enum class EvolutionTab(val label: String) {
    STATUS("Status & Cycle"),
    RESEARCH("Research & Knowledge"),
    ASK("Grounded Ask"),
    MEMORY("Memory Vault"),
    PROPOSALS("Proposals & Backups")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutonomousEvolutionScreen(
    store: EvolutionEngineStore,
    diagnostics: EvolutionDiagnosticsReport,
    isSchedulerActive: Boolean,
    isBusy: Boolean,
    statusBanner: String,
    onStartScheduler: () -> Unit,
    onStopScheduler: () -> Unit,
    onRunCycleNow: () -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onResearchAndLearn: (String) -> Unit,
    onVerifyKnowledge: (Long) -> Unit,
    onAskGrounded: (String) -> Unit,
    onRemember: (category: String, content: String, importance: Int) -> Unit,
    onProposeUpgrade: (component: String, description: String) -> Unit,
    onApproveProposal: (Long) -> Unit,
    onRejectProposal: (Long) -> Unit,
    onCreateBackup: () -> Unit,
    onRollbackBackup: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }

    var activeTab by remember { mutableStateOf(EvolutionTab.STATUS) }
    var researchQuery by remember { mutableStateOf("") }
    var knowledgeFilter by remember { mutableStateOf("") }
    var askQuestion by remember { mutableStateOf("") }
    var memCategory by remember { mutableStateOf("general") }
    var memContent by remember { mutableStateOf("") }
    var memImportance by remember { mutableIntStateOf(3) }
    var memFilter by remember { mutableStateOf("") }
    var propComponent by remember { mutableStateOf("Core intelligence") }
    var propDescription by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EvoBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("autonomous_evolution_screen")
    ) {
        // Sticky Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(EvoHeader)
                .border(1.dp, EvoCyan.copy(alpha = 0.45f))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("evo_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to CELESTRA Chat",
                        tint = EvoCyan
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CELESTRA Autonomous Engine v2.0",
                        color = EvoCyan,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Safe Evolution • Grounded Research • Knowledge & Memory • SHA-256 Backups",
                        color = EvoMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "● ${if (isSchedulerActive) "EVOLUTION ACTIVE" else "STANDBY"} | Knowledge: ${store.knowledge.size} | Pending Upgrades: ${diagnostics.pendingProposalCount}",
                        color = if (isSchedulerActive) EvoMint else EvoCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Tab Strip
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            EvolutionTab.entries.forEach { tab ->
                val selected = activeTab == tab
                FilterChip(
                    selected = selected,
                    onClick = { activeTab = tab },
                    label = {
                        Text(
                            text = tab.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EvoCyan,
                        selectedLabelColor = Color.Black,
                        containerColor = EvoCard,
                        labelColor = Color.White
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = EvoBorder,
                        selectedBorderColor = EvoCyan
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("evo_tab_${tab.name.lowercase(Locale.US)}")
                )
            }
        }

        // Main Scrollable Body
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 900.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (statusBanner.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0A2438))
                            .border(1.dp, EvoCyan.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("evo_status_banner")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = EvoCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = statusBanner,
                            color = EvoMint,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                when (activeTab) {
                    EvolutionTab.STATUS -> {
                        EvoCardBox(title = "Autonomous Evolution Scheduler") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = onStartScheduler,
                                    enabled = !isSchedulerActive,
                                    colors = ButtonDefaults.buttonColors(containerColor = EvoEmerald),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("evo_start_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("START EVOLUTION", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }

                                Button(
                                    onClick = onStopScheduler,
                                    enabled = isSchedulerActive,
                                    colors = ButtonDefaults.buttonColors(containerColor = EvoRed),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("evo_stop_button")
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("STOP", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }

                            Button(
                                onClick = onRunCycleNow,
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = EvoCyan),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("evo_run_cycle_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("RUN EVOLUTION CYCLE NOW", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        EvoCardBox(title = "Live System Diagnostics") {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Updated: ${diagnostics.timestampIso}",
                                    color = EvoMuted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                OutlinedButton(
                                    onClick = onRefreshDiagnostics,
                                    border = BorderStroke(1.dp, EvoCyan),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh diagnostics", tint = EvoCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Refresh", color = EvoCyan, fontSize = 12.sp)
                                }
                            }

                            val freeMb = diagnostics.diskFreeBytes / (1024L * 1024L)
                            val storeKb = (diagnostics.storeSizeBytes / 1024L).coerceAtLeast(1L)
                            DiagnosticStatRow("Engine Version", "v${diagnostics.version} (Android API ${diagnostics.androidApi})")
                            DiagnosticStatRow("Compute & Heap", "${diagnostics.cpuCores} Cores • ${diagnostics.heapUsedPercent}% Heap Used")
                            DiagnosticStatRow("Storage & DB", "$freeMb MB Free Disk • $storeKb KB Store")
                            DiagnosticStatRow("Knowledge Base", "${diagnostics.knowledgeCount} entries (${diagnostics.verifiedKnowledgeCount} verified)")
                            DiagnosticStatRow("Memory & Proposals", "${diagnostics.memoryCount} memories • ${diagnostics.pendingProposalCount}/${diagnostics.proposalCount} pending review")
                            DiagnosticStatRow("SHA-256 Backups", "${diagnostics.backupCount} snapshots saved")
                        }
                    }

                    EvolutionTab.RESEARCH -> {
                        EvoCardBox(title = "Web Research (DuckDuckGo + Wikipedia)") {
                            OutlinedTextField(
                                value = researchQuery,
                                onValueChange = { researchQuery = it },
                                label = { Text("Topic to research and learn") },
                                placeholder = { Text("e.g. Quantum error correction") },
                                singleLine = true,
                                colors = evoTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("evo_research_input")
                            )
                            Button(
                                onClick = {
                                    val q = researchQuery.trim()
                                    if (q.isNotBlank()) {
                                        onResearchAndLearn(q)
                                    }
                                },
                                enabled = !isBusy && researchQuery.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = EvoCyan),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("evo_research_button")
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("RESEARCH & LEARN", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        EvoCardBox(title = "Knowledge Base (${store.knowledge.size})") {
                            OutlinedTextField(
                                value = knowledgeFilter,
                                onValueChange = { knowledgeFilter = it },
                                label = { Text("Filter knowledge") },
                                singleLine = true,
                                colors = evoTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            val filtered = remember(store.knowledge, knowledgeFilter) {
                                AutonomousEvolutionEngine.searchKnowledge(store, knowledgeFilter)
                            }
                            if (filtered.isEmpty()) {
                                Text(
                                    text = "No matching knowledge yet. Research a topic above to learn from DuckDuckGo + Wikipedia.",
                                    color = EvoMuted,
                                    fontSize = 13.sp
                                )
                            } else {
                                filtered.forEach { entry ->
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(EvoInput)
                                            .border(1.dp, if (entry.verified) EvoEmerald.copy(alpha = 0.6f) else EvoBorder, RoundedCornerShape(8.dp))
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = entry.subject,
                                                color = EvoCyan,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (entry.verified) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Default.Verified, contentDescription = "Verified", tint = EvoMint, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("VERIFIED", color = EvoMint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = { onVerifyKnowledge(entry.id) },
                                                    border = BorderStroke(1.dp, EvoMint),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("Verify ✓", color = EvoMint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                        Text(
                                            text = entry.content.take(500),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp
                                        )
                                        Text(
                                            text = "Source: ${entry.source} • Score: ${entry.score}",
                                            color = EvoMuted,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    EvolutionTab.ASK -> {
                        EvoCardBox(title = "Grounded Knowledge Q&A") {
                            OutlinedTextField(
                                value = askQuestion,
                                onValueChange = { askQuestion = it },
                                label = { Text("Ask CELESTRA using learned knowledge") },
                                placeholder = { Text("Ask a question grounded in your stored knowledge...") },
                                minLines = 2,
                                colors = evoTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("evo_ask_input")
                            )
                            Button(
                                onClick = {
                                    val q = askQuestion.trim()
                                    if (q.isNotBlank()) {
                                        askQuestion = ""
                                        onAskGrounded(q)
                                    }
                                },
                                enabled = !isBusy && askQuestion.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = EvoCyan),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("evo_ask_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ASK GROUNDED AI", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        EvoCardBox(title = "Chat History (${store.chatHistory.size})") {
                            if (store.chatHistory.isEmpty()) {
                                Text(
                                    text = "No evolution chat messages yet. Ask a question above.",
                                    color = EvoMuted,
                                    fontSize = 13.sp
                                )
                            } else {
                                store.chatHistory.take(20).forEach { msg ->
                                    val isAssistant = msg.role.equals("assistant", ignoreCase = true)
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isAssistant) Color(0xFF0A2036) else EvoInput)
                                            .border(1.dp, if (isAssistant) EvoCyan.copy(alpha = 0.45f) else EvoBorder, RoundedCornerShape(8.dp))
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = if (isAssistant) "CELESTRA AI" else "YOU",
                                            color = if (isAssistant) EvoCyan else EvoMint,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = msg.content,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    EvolutionTab.MEMORY -> {
                        EvoCardBox(title = "Store Memory") {
                            OutlinedTextField(
                                value = memCategory,
                                onValueChange = { memCategory = it },
                                label = { Text("Category") },
                                singleLine = true,
                                colors = evoTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = memContent,
                                onValueChange = { memContent = it },
                                label = { Text("Information to remember") },
                                minLines = 2,
                                colors = evoTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("evo_memory_input")
                            )
                            Text(
                                text = "Importance Level: $memImportance / 5",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                (1..5).forEach { level ->
                                    FilterChip(
                                        selected = memImportance == level,
                                        onClick = { memImportance = level },
                                        label = { Text("$level") },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    val c = memContent.trim()
                                    if (c.isNotBlank()) {
                                        memContent = ""
                                        onRemember(memCategory.trim().ifBlank { "general" }, c, memImportance)
                                    }
                                },
                                enabled = memContent.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = EvoEmerald),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("evo_remember_button")
                            ) {
                                Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("STORE MEMORY", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        EvoCardBox(title = "Recall Memory (${store.memories.size})") {
                            OutlinedTextField(
                                value = memFilter,
                                onValueChange = { memFilter = it },
                                label = { Text("Search memory by keyword") },
                                singleLine = true,
                                colors = evoTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            val recalled = remember(store.memories, memFilter) {
                                AutonomousEvolutionEngine.recallMemories(store, memFilter)
                            }
                            if (recalled.isEmpty()) {
                                Text("No memories match.", color = EvoMuted, fontSize = 13.sp)
                            } else {
                                recalled.forEach { m ->
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(EvoInput)
                                            .border(1.dp, EvoBorder, RoundedCornerShape(8.dp))
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(m.category.uppercase(Locale.US), color = EvoCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text("Importance: ${m.importance}/5", color = EvoAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Text(m.content, color = Color.White, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }

                    EvolutionTab.PROPOSALS -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF2B2105))
                                .border(1.dp, EvoAmber, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = EvoAmber, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "SAFE EVOLUTION GUARD: Proposals are strictly advisory & NEVER auto-installed or executed dynamically. Approve/Reject manually and verify SHA-256 backups.",
                                color = EvoAmber,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }

                        EvoCardBox(title = "Propose Safe Improvement") {
                            OutlinedTextField(
                                value = propComponent,
                                onValueChange = { propComponent = it },
                                label = { Text("Component") },
                                singleLine = true,
                                colors = evoTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = propDescription,
                                onValueChange = { propDescription = it },
                                label = { Text("Improvement description") },
                                minLines = 2,
                                colors = evoTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    val d = propDescription.trim()
                                    if (d.isNotBlank()) {
                                        propDescription = ""
                                        onProposeUpgrade(propComponent, d)
                                    }
                                },
                                enabled = propDescription.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = EvoCyan),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("evo_propose_button")
                            ) {
                                Text("SUBMIT PROPOSAL (AWAITING REVIEW)", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        EvoCardBox(title = "Upgrade Proposals (${store.upgrades.size})") {
                            if (store.upgrades.isEmpty()) {
                                Text("No proposals yet. Run an Evolution Cycle or submit one above.", color = EvoMuted, fontSize = 13.sp)
                            } else {
                                store.upgrades.forEach { prop ->
                                    val statusColor = when (prop.status) {
                                        "approved" -> EvoMint
                                        "rejected" -> EvoRed
                                        else -> EvoAmber
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(EvoInput)
                                            .border(1.dp, statusColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(prop.component, color = EvoCyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text(prop.status.uppercase(Locale.US), color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Text(prop.description, color = Color.White, fontSize = 12.sp, lineHeight = 18.sp)
                                        Text(
                                            text = "SHA-256: ${prop.sha256.take(24)}…",
                                            color = EvoMuted,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        if (prop.status == "awaiting_review") {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                Button(
                                                    onClick = { onApproveProposal(prop.id) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EvoEmerald),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Approve", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                                OutlinedButton(
                                                    onClick = { onRejectProposal(prop.id) },
                                                    border = BorderStroke(1.dp, EvoRed),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                ) {
                                                    Text("Reject", color = EvoRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        EvoCardBox(title = "Snapshot Backups & Rollback (${store.backups.size})") {
                            Button(
                                onClick = onCreateBackup,
                                colors = ButtonDefaults.buttonColors(containerColor = EvoEmerald),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("evo_create_backup_button")
                            ) {
                                Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("CREATE SHA-256 SNAPSHOT BACKUP", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            if (store.backups.isEmpty()) {
                                Text("No snapshot backups saved yet.", color = EvoMuted, fontSize = 12.sp)
                            } else {
                                store.backups.forEach { bk ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(EvoInput)
                                            .border(1.dp, EvoBorder, RoundedCornerShape(8.dp))
                                            .padding(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(bk.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            Text(
                                                text = "${bk.fileName} • ${bk.sha256.take(16)}…",
                                                color = EvoMuted,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onRollbackBackup(bk.id) },
                                            border = BorderStroke(1.dp, EvoCyan),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Restore, contentDescription = "Rollback", tint = EvoCyan, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Rollback", color = EvoCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
private fun EvoCardBox(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(EvoCard)
            .border(1.dp, EvoBorder, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Text(text = title, color = EvoCyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun DiagnosticStatRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(EvoInput)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(text = label, color = EvoMuted, fontSize = 12.sp)
        Text(
            text = value,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun evoTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = EvoCyan,
    unfocusedBorderColor = Color(0xFF334155),
    focusedContainerColor = EvoInput,
    unfocusedContainerColor = EvoInput,
    focusedLabelColor = EvoCyan,
    unfocusedLabelColor = EvoMuted,
    cursorColor = EvoCyan
)
