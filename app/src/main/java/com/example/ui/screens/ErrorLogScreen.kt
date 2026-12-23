package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CalculusCurriculum
import com.example.data.ErrorLogDoc
import com.example.ui.components.CalcCheckbox
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentGreen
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private fun defaultDueDatePlusDays(days: Int = 3): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, days)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

private fun todayIso(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ErrorLogScreen(
    subjectKey: String,
    chapters: List<String>,
    errorLogs: List<ErrorLogDoc>,
    onAddErrorLog: (
        chapter: String,
        problem: String,
        mistakeType: String,
        dueDate: String,
        notes: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onToggleResolved: (ErrorLogDoc) -> Unit,
    onDeleteErrorLog: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeChapters = remember(chapters) { chapters.ifEmpty { listOf("General") } }
    var selectedChapter by remember(subjectKey, safeChapters) { mutableStateOf(safeChapters.first()) }
    var chapterMenuOpen by remember { mutableStateOf(false) }

    var problemRef by remember { mutableStateOf("") }

    var selectedMistake by remember { mutableStateOf(CalculusCurriculum.mistakeTypes.first()) }
    var mistakeMenuOpen by remember { mutableStateOf(false) }

    var dueDate by remember { mutableStateOf(defaultDueDatePlusDays(3)) }
    var showDatePicker by remember { mutableStateOf(false) }

    var notes by remember { mutableStateOf("") }
    val today = remember { todayIso() }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            dueDate = fmt.format(Date(millis))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK", color = AccentBlue)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel), color = TextSecondary)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item(key = "header") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(AccentRed, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.error_log_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextMain
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.error_log_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }

            // Add Entry Card
            item(key = "form") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = BgCard,
                    border = BorderStroke(1.dp, BorderSlate),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Chapter Dropdown
                        ExposedDropdownMenuBox(
                            expanded = chapterMenuOpen,
                            onExpandedChange = { chapterMenuOpen = it }
                        ) {
                            OutlinedTextField(
                                value = selectedChapter,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Chapter / Section", color = TextMuted) },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = chapterMenuOpen)
                                },
                                colors = errorFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = chapterMenuOpen,
                                onDismissRequest = { chapterMenuOpen = false },
                                containerColor = BgElevated
                            ) {
                                safeChapters.forEach { ch ->
                                    DropdownMenuItem(
                                        text = { Text(ch, color = TextMain) },
                                        onClick = {
                                            selectedChapter = ch
                                            chapterMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = problemRef,
                                onValueChange = { if (it.length <= 100) problemRef = it },
                                label = { Text("Problem #", color = TextMuted) },
                                placeholder = {
                                    Text(
                                        text = "§3.4 #42",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = BorderSubtle
                                    )
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = TextMain
                                ),
                                colors = errorFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("error_problem_input")
                            )

                            // 3-Day Redo Due Date picker trigger
                            OutlinedTextField(
                                value = dueDate,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Redo Due", color = TextMuted) },
                                trailingIcon = {
                                    IconButton(onClick = { showDatePicker = true }) {
                                        Icon(
                                            imageVector = Icons.Outlined.CalendarToday,
                                            contentDescription = "Pick due date",
                                            tint = AccentYellow,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = AccentYellow
                                ),
                                colors = errorFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showDatePicker = true }
                            )
                        }

                        // Mistake Type Dropdown
                        ExposedDropdownMenuBox(
                            expanded = mistakeMenuOpen,
                            onExpandedChange = { mistakeMenuOpen = it }
                        ) {
                            OutlinedTextField(
                                value = selectedMistake,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Mistake Type", color = TextMuted) },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = mistakeMenuOpen)
                                },
                                colors = errorFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = mistakeMenuOpen,
                                onDismissRequest = { mistakeMenuOpen = false },
                                containerColor = BgElevated
                            ) {
                                CalculusCurriculum.mistakeTypes.forEach { type ->
                                    DropdownMenuItem(
                                        text = { Text(type, color = TextMain) },
                                        onClick = {
                                            selectedMistake = type
                                            mistakeMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { if (it.length <= 2000) notes = it },
                            label = { Text("What went wrong & key takeaway", color = TextMuted) },
                            placeholder = {
                                Text(
                                    text = "e.g. Forgot inner derivative when applying Chain Rule",
                                    color = BorderSubtle
                                )
                            },
                            maxLines = 3,
                            colors = errorFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("error_notes_input")
                        )

                        Button(
                            onClick = {
                                onAddErrorLog(
                                    selectedChapter,
                                    problemRef,
                                    selectedMistake,
                                    dueDate,
                                    notes
                                ) {
                                    problemRef = ""
                                    notes = ""
                                    dueDate = defaultDueDatePlusDays(3)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentRed,
                                contentColor = BgPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("add_error_log_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_log_problem),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (errorLogs.isEmpty()) {
                item(key = "empty_state") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = BgCard,
                        border = BorderStroke(1.dp, BorderSlate),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(AccentRed.copy(alpha = 0.14f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = AccentRed,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.error_log_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextMain,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.error_log_empty_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(items = errorLogs, key = { it.id }) { err ->
                    ErrorLogCard(
                        entry = err,
                        isDueNow = !err.resolved && err.dueDate <= today,
                        onToggleResolved = { onToggleResolved(err) },
                        onDelete = { onDeleteErrorLog(err.id) }
                    )
                }
            }

            item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ErrorLogCard(
    entry: ErrorLogDoc,
    isDueNow: Boolean,
    onToggleResolved: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BgCard,
        border = BorderStroke(
            1.dp,
            when {
                entry.resolved -> AccentGreen.copy(alpha = 0.35f)
                isDueNow -> AccentRed.copy(alpha = 0.65f)
                else -> BorderSlate
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (entry.resolved) 0.72f else 1f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.Top
        ) {
            CalcCheckbox(
                checked = entry.resolved,
                onToggle = onToggleResolved,
                contentDescription = if (entry.resolved) "Mark unresolved" else "Mark resolved"
            )
            Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                Text(
                    text = entry.problem,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (entry.resolved) TextMuted else TextMain,
                    textDecoration = if (entry.resolved) TextDecoration.LineThrough else TextDecoration.None
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TagPill(text = entry.chapter, color = AccentBlue)
                    TagPill(text = entry.mistakeType, color = AccentRed)
                    TagPill(
                        text = if (isDueNow) "DUE ${entry.dueDate}" else "Redo ${entry.dueDate}",
                        color = if (isDueNow) AccentRed else AccentYellow
                    )
                }
                if (!entry.notes.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_error_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_entry),
                    tint = TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun TagPill(
    text: String,
    color: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun errorFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = BgPrimary,
    unfocusedContainerColor = BgPrimary,
    focusedBorderColor = AccentRed,
    unfocusedBorderColor = BorderSlate,
    focusedTextColor = TextMain,
    unfocusedTextColor = TextMain,
    cursorColor = AccentRed
)
