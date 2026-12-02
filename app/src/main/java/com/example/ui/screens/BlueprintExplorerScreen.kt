package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.blueprint.BlueprintBlock
import com.example.data.blueprint.BlueprintDataPart2
import com.example.data.blueprint.BlueprintSection
import com.example.data.blueprint.EvidenceTag
import com.example.data.blueprint.RoadmapPhase
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CanvasGrey
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OutbrokerRed
import com.example.ui.theme.OutbrokerRedContainer
import com.example.ui.theme.OutbrokerRedDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.TagInferenceBg
import com.example.ui.theme.TagInferenceText
import com.example.ui.theme.TagOutbrokerBg
import com.example.ui.theme.TagOutbrokerText
import com.example.ui.theme.TagVerifiedBg
import com.example.ui.theme.TagVerifiedText

@Composable
fun BlueprintExplorerScreen(
    progressMap: Map<Int, Set<Int>>,
    onToggleTask: (phaseId: Int, taskIndex: Int) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var expandedSections by remember { mutableStateOf(setOf(1, 8, 10, 18)) }

    val categories = listOf(
        "All", "Product Teardown", "UI/UX Analysis", "Workflows",
        "Backend & Data", "Admin & Governance", "Architecture", "Security", "QA & DevOps", "Roadmap"
    )

    val filteredSections = remember(searchQuery, selectedCategory) {
        BlueprintDataPart2.allSections.filter { sec ->
            val catOk = selectedCategory == "All" || sec.category == selectedCategory
            val qOk = searchQuery.isBlank() ||
                sec.title.contains(searchQuery, ignoreCase = true) ||
                sec.overview.contains(searchQuery, ignoreCase = true) ||
                sec.blocks.any { b ->
                    b.heading.contains(searchQuery, ignoreCase = true) ||
                        b.summary.contains(searchQuery, ignoreCase = true) ||
                        b.bullets.any { it.contains(searchQuery, ignoreCase = true) }
                }
            catOk && qOk
        }
    }

    val totalRoadmapTasks = BlueprintDataPart2.roadmapPhases.sumOf { it.tasks.size }
    val completedRoadmapTasks = BlueprintDataPart2.roadmapPhases.sumOf { phase ->
        progressMap[phase.phaseNumber]?.size ?: 0
    }

    Column(modifier = Modifier.fillMaxSize().background(CanvasGrey)) {
        Surface(color = PureWhite, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("blueprint_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = InkPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("OUTBROKER Architecture & NoBroker Teardown", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                        Text("All 18 Sections • Deliverables A–O • React + Spring Boot + PostGIS", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search SQL, PostGIS, RBAC, REST API, NoBroker...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OutbrokerRed) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("blueprint_search_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OutbrokerRed,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Research Methodology Legend
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Evidence & Engineering Separation Legend", style = MaterialTheme.typography.titleSmall, color = OutbrokerRedDark)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EvidencePill(EvidenceTag.VERIFIED_FACT)
                            EvidencePill(EvidenceTag.TECHNICAL_INFERENCE)
                            EvidencePill(EvidenceTag.OUTBROKER_SPEC)
                        }
                        Text(
                            text = "Roadmap Checklist Progress: $completedRoadmapTasks / $totalRoadmapTasks tasks completed",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )
                        LinearProgressIndicator(
                            progress = { if (totalRoadmapTasks > 0) completedRoadmapTasks.toFloat() / totalRoadmapTasks else 0f },
                            color = OutbrokerRed,
                            trackColor = SurfaceMuted,
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50))
                        )
                    }
                }
            }

            items(filteredSections, key = { it.number }) { section ->
                val isExpanded = expandedSections.contains(section.number)
                BlueprintSectionCard(
                    section = section,
                    expanded = isExpanded,
                    onToggleExpand = {
                        expandedSections = if (isExpanded) expandedSections - section.number else expandedSections + section.number
                    },
                    onCopyCode = { title, code ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(title, code))
                        onCopyFeedback("Copied $title to clipboard")
                    }
                )
            }

            // Interactive 13-Phase Implementation Checklist (Section 18 / Deliverables N & O)
            if (selectedCategory == "All" || selectedCategory == "Roadmap") {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Interactive 13-Phase OUTBROKER Implementation Checklist",
                        style = MaterialTheme.typography.titleLarge,
                        color = OutbrokerRedDark
                    )
                }
                items(BlueprintDataPart2.roadmapPhases, key = { "phase_${it.phaseNumber}" }) { phase ->
                    RoadmapPhaseCard(
                        phase = phase,
                        completedSet = progressMap[phase.phaseNumber].orEmpty(),
                        onToggleTask = { idx -> onToggleTask(phase.phaseNumber, idx) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BlueprintSectionCard(
    section: BlueprintSection,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onCopyCode: (String, String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, if (expanded) OutbrokerRed.copy(alpha = 0.45f) else BorderHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = OutbrokerRedContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = section.deliverableCode,
                                style = MaterialTheme.typography.labelSmall,
                                color = OutbrokerRed,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Text(section.category, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(section.title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    Text(section.overview, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse section" else "Expand section",
                    tint = OutbrokerRed
                )
            }

            if (expanded) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = BorderHairline)
                Spacer(Modifier.height(12.dp))
                section.blocks.forEach { block ->
                    BlueprintBlockView(block = block, onCopyCode = onCopyCode)
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun BlueprintBlockView(
    block: BlueprintBlock,
    onCopyCode: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(block.heading, style = MaterialTheme.typography.titleSmall, color = OutbrokerRedDark, modifier = Modifier.weight(1f))
            EvidencePill(block.tag)
        }
        Text(block.summary, style = MaterialTheme.typography.bodySmall, color = InkSecondary)

        block.bullets.forEach { bullet ->
            Text("• $bullet", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
        }

        if (block.tableHeaders.isNotEmpty() && block.tableRows.isNotEmpty()) {
            Surface(
                color = SurfaceMuted,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        block.tableHeaders.forEach { header ->
                            Text(
                                text = header,
                                style = MaterialTheme.typography.labelMedium,
                                color = OutbrokerRedDark,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(155.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = BorderHairline)
                    block.tableRows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { cell ->
                                Text(
                                    text = cell,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary,
                                    modifier = Modifier.width(155.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = BorderHairline.copy(alpha = 0.5f))
                    }
                }
            }
        }

        if (!block.codeSnippet.isNullOrBlank()) {
            val codeTitle = block.codeTitle ?: "Technical Snippet"
            Surface(
                color = InkPrimary,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(codeTitle, style = MaterialTheme.typography.labelMedium, color = PureWhite, fontWeight = FontWeight.Bold)
                        IconButton(
                            onClick = { onCopyCode(codeTitle, block.codeSnippet) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy code", tint = PureWhite, modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = block.codeSnippet,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = PureWhite.copy(alpha = 0.92f),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}

@Composable
private fun EvidencePill(tag: EvidenceTag) {
    val (bg, fg) = when (tag) {
        EvidenceTag.VERIFIED_FACT -> TagVerifiedBg to TagVerifiedText
        EvidenceTag.TECHNICAL_INFERENCE -> TagInferenceBg to TagInferenceText
        EvidenceTag.OUTBROKER_SPEC -> TagOutbrokerBg to TagOutbrokerText
    }
    Surface(color = bg, shape = RoundedCornerShape(50)) {
        Text(
            text = tag.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun RoadmapPhaseCard(
    phase: RoadmapPhase,
    completedSet: Set<Int>,
    onToggleTask: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(phase.title, style = MaterialTheme.typography.titleSmall, color = OutbrokerRedDark, modifier = Modifier.weight(1f))
                Text("${completedSet.size}/${phase.tasks.size}", style = MaterialTheme.typography.labelMedium, color = OutbrokerRed, fontWeight = FontWeight.Bold)
            }
            Text("Depends on: ${phase.dependencies} • Output: ${phase.expectedOutput}", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text("Done when: ${phase.completionCriteria}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            Spacer(Modifier.height(4.dp))
            phase.tasks.forEachIndexed { idx, task ->
                val checked = completedSet.contains(idx)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { onToggleTask(idx) }
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { onToggleTask(idx) },
                        colors = CheckboxDefaults.colors(checkedColor = OutbrokerRed)
                    )
                    Text(task, style = MaterialTheme.typography.bodySmall, color = if (checked) InkMuted else InkPrimary)
                }
            }
        }
    }
}
