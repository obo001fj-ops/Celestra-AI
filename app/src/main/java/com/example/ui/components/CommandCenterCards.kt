package com.example.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraSurfaceElevated
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextSecondary

data class ModuleItem(
    val id: String,
    val icon: String,
    val title: String,
    val description: String
)

val modulesList = listOf(
    ModuleItem(
        id = "reasoning",
        icon = "🧠",
        title = "Intelligence",
        description = "Live Gemini neural reasoning interface."
    ),
    ModuleItem(
        id = "vision",
        icon = "👁",
        title = "Vision Scanner",
        description = "Capture frame and run real-time AI object analysis."
    ),
    ModuleItem(
        id = "voice",
        icon = "🎙",
        title = "Voice System",
        description = "Dynamic TTS speech engine tuning panels."
    ),
    ModuleItem(
        id = "memory",
        icon = "💾",
        title = "Memory",
        description = "On-device persistence pipeline engine."
    ),
    ModuleItem(
        id = "security",
        icon = "🛡",
        title = "Cybersecurity",
        description = "Interactive local cryptographic hash validator."
    ),
    ModuleItem(
        id = "studio",
        icon = "🎨",
        title = "AI Studio",
        description = "Advanced image & video generation with CELESTRA."
    ),
    ModuleItem(
        id = "satellite",
        icon = "🛰",
        title = "Satellite",
        description = "NASA GIBS Earth observation & multispectral telemetry."
    )
)

@Composable
fun CommandCenterGrid(
    selectedModule: String,
    onModuleSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        modulesList.chunked(2).forEach { rowModules ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowModules.forEach { mod ->
                    ModuleCard(
                        module = mod,
                        isSelected = selectedModule == mod.id,
                        onClick = { onModuleSelect(mod.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowModules.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun ModuleCard(
    module: ModuleItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) CelestraCyan else CelestraBorder,
        label = "border_color"
    )

    Box(
        modifier = modifier
            .heightIn(min = 115.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (isSelected) CelestraSurfaceElevated else CelestraSurfaceVariant)
            .border(width = if (isSelected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("module_card_${module.id}")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = module.icon,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text(
                    text = module.title,
                    color = CelestraCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = module.description,
                color = CelestraTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}
