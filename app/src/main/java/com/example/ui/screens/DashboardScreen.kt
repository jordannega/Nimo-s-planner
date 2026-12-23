package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CurriculumSection
import com.example.ui.StatusFilter
import com.example.ui.StudyDashboardData
import com.example.ui.TopicItemUi
import com.example.ui.components.CalcCheckbox
import com.example.ui.components.ConfidenceBadge
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentGreen
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.AccentRed
import com.example.ui.theme.AccentYellow
import com.example.ui.theme.BgCard
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextMain
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun DashboardScreen(
    data: StudyDashboardData,
    searchQuery: String,
    statusFilter: StatusFilter,
    tagFilter: String,
    collapsedSections: Set<String>,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (StatusFilter) -> Unit,
    onTagFilterChange: (String) -> Unit,
    onToggleSection: (String) -> Unit,
    onExpandAll: (Boolean) -> Unit,
    onToggleTopic: (TopicItemUi) -> Unit,
    onCycleConfidence: (TopicItemUi) -> Unit,
    onOpenNote: (TopicItemUi) -> Unit,
    onAddCustomTopic: (sectionId: String, title: String) -> Unit,
    onDeleteCustomTopic: (String) -> Unit,
    onOpenErrorLogTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val q = remember(searchQuery) { searchQuery.trim().lowercase() }

    val filteredSections = remember(data, q, statusFilter, tagFilter) {
        data.sections.mapNotNull { section ->
            if (tagFilter != "All" && section.tag != tagFilter) return@mapNotNull null
            val allItems = data.sectionItems[section.id].orEmpty()
            val matching = allItems.filter { item ->
                val statusOk = when (statusFilter) {
                    StatusFilter.ALL -> true
                    StatusFilter.REMAINING -> !item.completed
                    StatusFilter.COMPLETED -> item.completed
                    StatusFilter.MASTERED -> item.confidence.name == "MASTERED"
                    StatusFilter.PRACTICING -> item.confidence.name == "PRACTICING"
                }
                if (!statusOk) return@filter false
                if (q.isEmpty()) true
                else {
                    item.title.lowercase().contains(q) ||
                        section.title.lowercase().contains(q) ||
                        section.tag.lowercase().contains(q) ||
                        item.note.lowercase().contains(q)
                }
            }
            if (matching.isEmpty() && (q.isNotEmpty() || statusFilter != StatusFilter.ALL)) {
                null
            } else {
                Triple(section, allItems, matching)
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = if (isWide) 1100.dp else 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // KPI Stat Cards
            item(key = "stats") {
                val stats = data.stats
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatCard(
                            label = stringResource(R.string.stat_completed),
                            value = "${stats.completedCount}",
                            suffix = "/ ${stats.totalCount}",
                            valueColor = AccentGreen,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            label = stringResource(R.string.stat_mastered),
                            value = "${stats.masteredCount}",
                            suffix = "confidence",
                            valueColor = AccentPurple,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            label = stringResource(R.string.stat_practicing),
                            value = "${stats.practicingCount}",
                            suffix = "in progress",
                            valueColor = AccentOrange,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            label = stringResource(R.string.stat_open_errors),
                            value = "${stats.openErrorCount}",
                            suffix = "3-day redo",
                            valueColor = AccentRed,
                            onClick = onOpenErrorLogTab,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatCard(
                                label = stringResource(R.string.stat_completed),
                                value = "${stats.completedCount}",
                                suffix = "/ ${stats.totalCount}",
                                valueColor = AccentGreen,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                label = stringResource(R.string.stat_mastered),
                                value = "${stats.masteredCount}",
                                suffix = "confidence",
                                valueColor = AccentPurple,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatCard(
                                label = stringResource(R.string.stat_practicing),
                                value = "${stats.practicingCount}",
                                suffix = "in progress",
                                valueColor = AccentOrange,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                label = stringResource(R.string.stat_open_errors),
                                value = "${stats.openErrorCount}",
                                suffix = "3-day redo",
                                valueColor = AccentRed,
                                onClick = onOpenErrorLogTab,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Search + Filters Card
            item(key = "controls") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = BgCard,
                    border = BorderStroke(1.dp, BorderSlate),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BorderSubtle
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChange("") }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.cd_close),
                                            tint = TextMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = BgPrimary,
                                unfocusedContainerColor = BgPrimary,
                                focusedBorderColor = AccentBlue,
                                unfocusedBorderColor = BorderSlate,
                                focusedTextColor = TextMain,
                                unfocusedTextColor = TextMain,
                                cursorColor = AccentBlue
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_input")
                        )

                        // Status filter chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusFilter.entries.forEach { filter ->
                                val selected = statusFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { onStatusFilterChange(filter) },
                                    label = {
                                        Text(
                                            text = filter.label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AccentBlue.copy(alpha = 0.2f),
                                        selectedLabelColor = AccentBlue,
                                        containerColor = BgPrimary,
                                        labelColor = TextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = BorderSlate,
                                        selectedBorderColor = AccentBlue
                                    )
                                )
                            }
                        }

                        // Tag / Week filter chips + Expand/Collapse controls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            data.availableTags.forEach { tag ->
                                val selected = tagFilter == tag
                                FilterChip(
                                    selected = selected,
                                    onClick = { onTagFilterChange(tag) },
                                    label = {
                                        Text(
                                            text = tag,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AccentPurple.copy(alpha = 0.2f),
                                        selectedLabelColor = AccentPurple,
                                        containerColor = BgPrimary,
                                        labelColor = TextMuted
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = BorderSlate,
                                        selectedBorderColor = AccentPurple
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { onExpandAll(true) },
                                modifier = Modifier.testTag("expand_all_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.action_expand_all),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AccentBlue
                                )
                            }
                            TextButton(
                                onClick = { onExpandAll(false) },
                                modifier = Modifier.testTag("collapse_all_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.action_collapse_all),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (filteredSections.isEmpty()) {
                item(key = "empty_filter") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = BgCard,
                        border = BorderStroke(1.dp, BorderSlate),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No topics match your current filter or search.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(
                    items = filteredSections,
                    key = { it.first.id }
                ) { (section, allItems, matchingItems) ->
                    ChapterCard(
                        section = section,
                        allItems = allItems,
                        visibleItems = matchingItems,
                        collapsed = section.id in collapsedSections,
                        onToggleCollapsed = { onToggleSection(section.id) },
                        onToggleTopic = onToggleTopic,
                        onCycleConfidence = onCycleConfidence,
                        onOpenNote = onOpenNote,
                        onAddCustomTopic = { title -> onAddCustomTopic(section.id, title) },
                        onDeleteCustomTopic = onDeleteCustomTopic
                    )
                }
            }

            item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    suffix: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BgCard,
        border = BorderStroke(1.dp, BorderSlate),
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = value,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = valueColor
                )
                Text(
                    text = suffix,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = if (suffix.startsWith("/")) TextMuted else valueColor.copy(alpha = 0.8f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ChapterCard(
    section: CurriculumSection,
    allItems: List<TopicItemUi>,
    visibleItems: List<TopicItemUi>,
    collapsed: Boolean,
    onToggleCollapsed: () -> Unit,
    onToggleTopic: (TopicItemUi) -> Unit,
    onCycleConfidence: (TopicItemUi) -> Unit,
    onOpenNote: (TopicItemUi) -> Unit,
    onAddCustomTopic: (String) -> Unit,
    onDeleteCustomTopic: (String) -> Unit
) {
    val doneCount = allItems.count { it.completed }
    val totalCount = allItems.size
    val pctFraction = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat()
    val pctInt = (pctFraction * 100f).toInt()
    val animatedPct by animateFloatAsState(
        targetValue = pctFraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chapter_progress"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (collapsed) -90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "chevron_rotation"
    )
    var customDraft by remember(section.id) { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = BgCard,
        border = BorderStroke(1.dp, BorderSlate),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chapter_card_${section.id}")
    ) {
        Column {
            // Card Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleCollapsed)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = section.color.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, section.color.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = section.tag,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = section.color,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "$doneCount/$totalCount done",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .background(section.color, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextMain,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$pctInt%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = section.color
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = stringResource(R.string.cd_toggle_section),
                            tint = TextMuted,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(chevronRotation)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(BgPrimary)
                ) {
                    if (animatedPct > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedPct)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(section.color)
                        )
                    }
                }

                if (section.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                            .background(BgPrimary.copy(alpha = 0.72f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(section.color)
                        )
                        Text(
                            text = section.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !collapsed) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HorizontalDivider(color = BorderSlate.copy(alpha = 0.65f))
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        visibleItems.forEach { item ->
                            TopicRow(
                                item = item,
                                onToggle = { onToggleTopic(item) },
                                onCycleConfidence = { onCycleConfidence(item) },
                                onOpenNote = { onOpenNote(item) },
                                onDeleteCustom = if (item.isCustom) {
                                    { onDeleteCustomTopic(item.docId) }
                                } else null
                            )
                        }

                        // Inline add custom subtopic row
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customDraft,
                                onValueChange = { if (it.length <= 200) customDraft = it },
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.add_custom_placeholder),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BorderSubtle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = TextMain),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (customDraft.isNotBlank()) {
                                            onAddCustomTopic(customDraft)
                                            customDraft = ""
                                        }
                                    }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = BgPrimary,
                                    unfocusedContainerColor = BgPrimary,
                                    focusedBorderColor = AccentBlue,
                                    unfocusedBorderColor = BorderSlate.copy(alpha = 0.8f),
                                    cursorColor = AccentBlue
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (customDraft.isNotBlank()) {
                                        onAddCustomTopic(customDraft)
                                        customDraft = ""
                                    }
                                },
                                enabled = customDraft.isNotBlank(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BgElevated,
                                    contentColor = AccentBlue,
                                    disabledContainerColor = BgPrimary,
                                    disabledContentColor = TextMuted
                                ),
                                border = BorderStroke(1.dp, BorderSlate),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                modifier = Modifier.testTag("add_custom_${section.id}")
                            ) {
                                Text(
                                    text = stringResource(R.string.action_add),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicRow(
    item: TopicItemUi,
    onToggle: () -> Unit,
    onCycleConfidence: () -> Unit,
    onOpenNote: () -> Unit,
    onDeleteCustom: (() -> Unit)?
) {
    val hasNote = item.note.isNotBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .alpha(if (item.completed) 0.78f else 1f)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalcCheckbox(
            checked = item.completed,
            onToggle = onToggle,
            contentDescription = if (item.completed) "Mark incomplete" else "Mark complete"
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.completed) TextMuted else TextMain,
                textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.isCustom) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Custom",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = AccentBlue.copy(alpha = 0.85f)
                )
            }
        }

        ConfidenceBadge(
            confidence = item.confidence,
            onClick = onCycleConfidence
        )

        IconButton(
            onClick = onOpenNote,
            modifier = Modifier.testTag("note_button_${item.id}")
        ) {
            Icon(
                imageVector = if (hasNote) Icons.Filled.Description else Icons.Outlined.Description,
                contentDescription = stringResource(R.string.cd_edit_note),
                tint = if (hasNote) AccentYellow else BorderSubtle,
                modifier = Modifier.size(18.dp)
            )
        }

        if (onDeleteCustom != null) {
            IconButton(onClick = onDeleteCustom) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_entry),
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
