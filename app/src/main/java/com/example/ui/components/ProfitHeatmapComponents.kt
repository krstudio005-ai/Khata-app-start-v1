package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CurrencyFormatter
import com.example.domain.Expense
import com.example.domain.HeatmapDayCell
import com.example.domain.HeatmapViewMode
import com.example.domain.ManualProfitEntry
import com.example.domain.ProfitAnalyticsEngine
import com.example.domain.ProfitBreakdown
import com.example.domain.ProfitPeriod
import com.example.domain.Sale
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.LocalKhataColors
import com.example.util.LocalMediaAndBackupManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ProfitHeatmapCard(
    sales: List<Sale>,
    expenses: List<Expense>,
    manualProfits: List<ManualProfitEntry>,
    onAddManualProfitForDate: (Long) -> Unit,
    onOpenFullHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val khataColors = LocalKhataColors.current
    val nowCal = remember { Calendar.getInstance() }
    var viewMode by rememberSaveable { mutableStateOf(HeatmapViewMode.MONTHLY) }
    var displayYear by rememberSaveable { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
    var displayMonth by rememberSaveable { mutableIntStateOf(nowCal.get(Calendar.MONTH)) }
    var weekAnchorMs by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedCellKey by remember { mutableStateOf<String?>(null) }

    val cells = remember(viewMode, displayYear, displayMonth, weekAnchorMs, sales, expenses, manualProfits) {
        when (viewMode) {
            HeatmapViewMode.MONTHLY -> ProfitAnalyticsEngine.buildMonthlyHeatmap(displayYear, displayMonth, sales, expenses, manualProfits)
            HeatmapViewMode.WEEKLY -> ProfitAnalyticsEngine.buildWeeklyHeatmap(weekAnchorMs, sales, expenses, manualProfits)
            HeatmapViewMode.YEARLY -> ProfitAnalyticsEngine.buildYearlyHeatmap(displayYear, sales, expenses, manualProfits)
        }
    }

    val headerLabel = remember(viewMode, displayYear, displayMonth, weekAnchorMs) {
        when (viewMode) {
            HeatmapViewMode.MONTHLY -> {
                val c = Calendar.getInstance().apply { set(Calendar.YEAR, displayYear); set(Calendar.MONTH, displayMonth); set(Calendar.DAY_OF_MONTH, 1) }
                SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(c.time)
            }
            HeatmapViewMode.WEEKLY -> {
                val fmt = SimpleDateFormat("dd MMM", Locale.ENGLISH)
                val first = cells.firstOrNull()?.epochMs ?: weekAnchorMs
                val last = cells.lastOrNull()?.epochMs ?: weekAnchorMs
                "${fmt.format(Date(first))} – ${fmt.format(Date(last))}"
            }
            HeatmapViewMode.YEARLY -> displayYear.toString()
        }
    }

    val firstDayOffset = remember(displayYear, displayMonth, viewMode) {
        if (viewMode != HeatmapViewMode.MONTHLY) 0
        else {
            val c = Calendar.getInstance().apply {
                clear()
                set(Calendar.YEAR, displayYear)
                set(Calendar.MONTH, displayMonth)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            // Monday = 0 ... Sunday = 6
            val dow = c.get(Calendar.DAY_OF_WEEK)
            if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
        }
    }

    val selectedCell = cells.firstOrNull { it.dateKey == selectedCellKey }

    KhataSurfaceCard(modifier = modifier.testTag("profit_heatmap_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Profit Calendar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Tap any day to see profit & expense breakdown",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onOpenFullHistory, modifier = Modifier.testTag("open_profit_history_btn")) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("History")
                }
            }

            // View Mode Chips (Monthly / Weekly / Yearly)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeatmapViewMode.entries.forEach { mode ->
                    FilterChip(
                        selected = viewMode == mode,
                        onClick = { viewMode = mode; selectedCellKey = null },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("heatmap_mode_${mode.name.lowercase()}")
                    )
                }
            }

            // Date Navigation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        when (viewMode) {
                            HeatmapViewMode.MONTHLY -> {
                                if (displayMonth == 0) { displayMonth = 11; displayYear -= 1 } else displayMonth -= 1
                            }
                            HeatmapViewMode.WEEKLY -> weekAnchorMs -= 7L * 24L * 60L * 60L * 1000L
                            HeatmapViewMode.YEARLY -> displayYear -= 1
                        }
                        selectedCellKey = null
                    },
                    modifier = Modifier.testTag("heatmap_prev_btn")
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous period")
                }
                Text(headerLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                IconButton(
                    onClick = {
                        when (viewMode) {
                            HeatmapViewMode.MONTHLY -> {
                                if (displayMonth == 11) { displayMonth = 0; displayYear += 1 } else displayMonth += 1
                            }
                            HeatmapViewMode.WEEKLY -> weekAnchorMs += 7L * 24L * 60L * 60L * 1000L
                            HeatmapViewMode.YEARLY -> displayYear += 1
                        }
                        selectedCellKey = null
                    },
                    modifier = Modifier.testTag("heatmap_next_btn")
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next period")
                }
            }

            // Grid Rendering
            when (viewMode) {
                HeatmapViewMode.MONTHLY -> {
                    val weekdays = listOf("M", "T", "W", "T", "F", "S", "S")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        weekdays.forEach { d ->
                            Text(
                                text = d,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    val totalSlots = firstDayOffset + cells.size
                    val rowCount = (totalSlots + 6) / 7
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (r in 0 until rowCount) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (c in 0 until 7) {
                                    val idx = r * 7 + c - firstDayOffset
                                    if (idx in cells.indices) {
                                        val cell = cells[idx]
                                        HeatmapTile(
                                            cell = cell,
                                            isSelected = selectedCellKey == cell.dateKey,
                                            onClick = { selectedCellKey = if (selectedCellKey == cell.dateKey) null else cell.dateKey },
                                            modifier = Modifier.weight(1f).aspectRatio(1f)
                                        )
                                    } else {
                                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                HeatmapViewMode.WEEKLY -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        cells.forEach { cell ->
                            HeatmapTile(
                                cell = cell,
                                isSelected = selectedCellKey == cell.dateKey,
                                compactSubtext = if (cell.hasActivity) CurrencyFormatter.formatCompactInr(cell.headlineProfitPaise) else "—",
                                onClick = { selectedCellKey = if (selectedCellKey == cell.dateKey) null else cell.dateKey },
                                modifier = Modifier.weight(1f).height(64.dp)
                            )
                        }
                    }
                }
                HeatmapViewMode.YEARLY -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        cells.chunked(4).forEach { rowCells ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowCells.forEach { cell ->
                                    HeatmapTile(
                                        cell = cell,
                                        isSelected = selectedCellKey == cell.dateKey,
                                        compactSubtext = if (cell.hasActivity) CurrencyFormatter.formatCompactInr(cell.headlineProfitPaise) else "—",
                                        onClick = { selectedCellKey = if (selectedCellKey == cell.dateKey) null else cell.dateKey },
                                        modifier = Modifier.weight(1f).height(58.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Loss", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(-3, -1, 0, 1, 2, 4).forEach { lvl ->
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(heatmapBackgroundColor(lvl))
                        )
                    }
                    Text("High Profit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "Real data only",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Selected Day / Month Breakdown Panel
            selectedCell?.let { cell ->
                HorizontalDivider()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(cell.fullLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            TextButton(
                                onClick = { onAddManualProfitForDate(cell.epochMs) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Add Manual")
                            }
                        }
                        if (!cell.hasActivity) {
                            Text(
                                "No sales, expenses, or manual profit entries recorded for this period.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            if (cell.salesCount > 0 || cell.expenseCount > 0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Calculated Profit (${cell.salesCount} sales, ${cell.expenseCount} exp)", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        CurrencyFormatter.formatInr(cell.calculatedProfitPaise, showSign = true),
                                        style = AmountSmallStyle,
                                        color = if (cell.calculatedProfitPaise >= 0L) khataColors.collected else khataColors.receivable
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Sales: ${CurrencyFormatter.formatInr(cell.salesPaise)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Expenses: ${CurrencyFormatter.formatInr(cell.expensesPaise)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (cell.manualCount > 0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Manually Recorded (${cell.manualCount} entry)", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        CurrencyFormatter.formatInr(cell.manualProfitPaise, showSign = true),
                                        style = AmountSmallStyle,
                                        color = if (cell.manualProfitPaise >= 0L) khataColors.collected else khataColors.receivable
                                    )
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
private fun HeatmapTile(
    cell: HeatmapDayCell,
    isSelected: Boolean,
    compactSubtext: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = heatmapBackgroundColor(cell.intensityLevel)
    val fg = heatmapTextColor(cell.intensityLevel)
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(if (isSelected) 2.dp else 0.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                text = cell.displayNumber,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (cell.hasActivity) FontWeight.Bold else FontWeight.Normal,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (compactSubtext != null) {
                Text(
                    text = compactSubtext,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (cell.manualCount > 0) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(fg)
                )
            }
        }
    }
}

@Composable
private fun heatmapBackgroundColor(level: Int): Color = when (level) {
    4 -> Color(0xFF065F46)
    3 -> Color(0xFF059669)
    2 -> Color(0xFF34D399)
    1 -> Color(0xFFA7F3D0)
    -1 -> Color(0xFFFECACA)
    -2 -> Color(0xFFF87171)
    -3 -> Color(0xFFDC2626)
    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
}

@Composable
private fun heatmapTextColor(level: Int): Color = when (level) {
    4, 3, -3, -2 -> Color.White
    2, 1 -> Color(0xFF064E3B)
    -1 -> Color(0xFF7F1D1D)
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordManualProfitDialog(
    initialDateEpochMs: Long = System.currentTimeMillis(),
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        dateEpochMs: Long,
        amountPaise: Long,
        description: String,
        notes: String?,
        source: String,
        attachmentUri: String?
    ) -> Unit
) {
    val context = LocalContext.current
    var selectedDateMs by remember { mutableLongStateOf(initialDateEpochMs) }
    var showDatePicker by remember { mutableStateOf(false) }
    var isLoss by remember { mutableStateOf(false) }
    var amountStr by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("Cashbook Register") }
    var notes by remember { mutableStateOf("") }
    var attachmentPath by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            LocalMediaAndBackupManager.copyPickedImageToAppStorage(context, uri, "profit_note")
                .onSuccess { attachmentPath = it }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Manual Profit / Loss") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
                        Text(
                            "Stored separately from calculated sales profit so historical entries are never double-counted.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // Date Picker Trigger
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Date: ${CurrencyFormatter.formatDate(selectedDateMs)}")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !isLoss, onClick = { isLoss = false }, label = { Text("Profit (+)") })
                    FilterChip(selected = isLoss, onClick = { isLoss = true }, label = { Text("Loss (−)") })
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; error = null },
                    label = { Text(if (isLoss) "Loss Amount (₹) *" else "Profit Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_profit_amount_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; error = null },
                    label = { Text("Description *") },
                    placeholder = { Text("e.g., Daily notebook profit / Festival week profit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_profit_desc_input")
                )

                Text("Source", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Cashbook Register", "Previous Month Summary", "Festival Sales", "Counter Estimate").forEach { s ->
                        FilterChip(selected = source == s, onClick = { source = s }, label = { Text(s) })
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (attachmentPath != null) "Notebook Photo Attached (Change)" else "Attach Register Photo (Optional)")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountStr, allowNegative = false)
                    if (paise == null || paise <= 0L) {
                        error = "Enter a valid positive amount"
                        return@Button
                    }
                    val desc = description.trim().ifBlank { if (isLoss) "Manual Loss Record" else "Manual Profit Record" }
                    val signed = if (isLoss) -paise else paise
                    onSave(selectedDateMs, signed, desc, notes.trim().takeIf { it.isNotEmpty() }, source, attachmentPath)
                },
                modifier = Modifier.testTag("save_manual_profit_btn")
            ) { Text("Save Record") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { selectedDateMs = it }
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
fun ProfitHistoryDialog(
    sales: List<Sale>,
    expenses: List<Expense>,
    manualProfits: List<ManualProfitEntry>,
    onAddManualProfit: () -> Unit,
    onDeleteManualProfit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    var selectedPeriod by remember { mutableStateOf(ProfitPeriod.THIS_MONTH) }
    var historyMode by remember { mutableStateOf("DAILY") }

    val breakdown: ProfitBreakdown = remember(selectedPeriod, sales, expenses, manualProfits) {
        val win = ProfitAnalyticsEngine.windowFor(selectedPeriod)
        ProfitAnalyticsEngine.computeBreakdown(win, sales, expenses, manualProfits)
    }

    val historyRows = remember(historyMode, sales, expenses, manualProfits) {
        if (historyMode == "DAILY") {
            ProfitAnalyticsEngine.buildDailyHistory(14, sales = sales, expenses = expenses, manualProfits = manualProfits)
        } else {
            ProfitAnalyticsEngine.buildMonthlyHistory(6, sales = sales, expenses = expenses, manualProfits = manualProfits)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profit Analytics & History") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        ProfitPeriod.TODAY,
                        ProfitPeriod.YESTERDAY,
                        ProfitPeriod.THIS_WEEK,
                        ProfitPeriod.THIS_MONTH,
                        ProfitPeriod.PREVIOUS_MONTH
                    ).forEach { p ->
                        FilterChip(selected = selectedPeriod == p, onClick = { selectedPeriod = p }, label = { Text(p.label) })
                    }
                }

                // Period Breakdown Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(breakdown.periodLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Calculated Net Profit", style = MaterialTheme.typography.bodySmall)
                            Text(
                                CurrencyFormatter.formatInr(breakdown.calculatedNetProfitPaise, showSign = true),
                                style = AmountMediumStyle,
                                color = if (breakdown.calculatedNetProfitPaise >= 0L) khataColors.collected else khataColors.receivable
                            )
                        }
                        if (breakdown.isCalculatedIncomplete && !breakdown.incompleteReason.isNullOrBlank()) {
                            Text(
                                "Note: ${breakdown.incompleteReason}",
                                style = MaterialTheme.typography.labelSmall,
                                color = khataColors.warning
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Manual Profit Recorded (${breakdown.manualEntryCount})", style = MaterialTheme.typography.bodySmall)
                            Text(
                                CurrencyFormatter.formatInr(breakdown.manualProfitPaise, showSign = true),
                                style = AmountSmallStyle,
                                color = if (breakdown.manualProfitPaise >= 0L) khataColors.collected else khataColors.receivable
                            )
                        }
                        Text(
                            "Sales: ${CurrencyFormatter.formatInr(breakdown.grossSalesPaise)} • COGS: ${CurrencyFormatter.formatInr(breakdown.cogsPaise)} • Expenses: ${CurrencyFormatter.formatInr(breakdown.expensesPaise)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = historyMode == "DAILY", onClick = { historyMode = "DAILY" }, label = { Text("Last 14 Days") })
                    FilterChip(selected = historyMode == "MONTHLY", onClick = { historyMode = "MONTHLY" }, label = { Text("Last 6 Months") })
                }

                historyRows.forEach { row ->
                    val bd = row.breakdown
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(bd.primarySourceLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                CurrencyFormatter.formatInr(bd.primaryDisplayPaise, showSign = bd.hasAnyActivity),
                                style = AmountSmallStyle,
                                color = when {
                                    !bd.hasAnyActivity -> MaterialTheme.colorScheme.onSurfaceVariant
                                    bd.primaryDisplayPaise >= 0L -> khataColors.collected
                                    else -> khataColors.receivable
                                }
                            )
                            if (bd.hasCalculatedActivity && bd.hasManualActivity) {
                                Text(
                                    "Manual: ${CurrencyFormatter.formatInr(bd.manualProfitPaise, showSign = true)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }

                if (manualProfits.isNotEmpty()) {
                    Text("Saved Manual Records", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    manualProfits.take(10).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.description, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    "${CurrencyFormatter.formatDate(entry.dateEpochMs)} • ${entry.source}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                CurrencyFormatter.formatInr(entry.amountPaise, showSign = true),
                                style = AmountSmallStyle,
                                color = if (entry.amountPaise >= 0L) khataColors.collected else khataColors.receivable
                            )
                            IconButton(onClick = { onDeleteManualProfit(entry.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete record", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onDismiss(); onAddManualProfit() }) { Text("Record Profit") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
