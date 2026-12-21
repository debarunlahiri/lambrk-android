package com.lambrk.android.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.theme.Lambrk
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

const val MINIMUM_AGE = 18

private fun format(pattern: String) = SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone("UTC") }

/** Whether someone born on [date] (YYYY-MM-DD) is old enough. */
fun isAdult(date: String): Boolean {
    val cutoff = Calendar.getInstance().apply { add(Calendar.YEAR, -MINIMUM_AGE) }
    val latest = "%04d-%02d-%02d".format(Locale.US, cutoff[Calendar.YEAR], cutoff[Calendar.MONTH] + 1, cutoff[Calendar.DAY_OF_MONTH])
    return date <= latest
}

/**
 * A date of birth, picked or typed. It says nothing about the age needed: an age question that gives
 * away the answer it wants is no check at all.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthDateField(value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    var picking by remember { mutableStateOf(false) }
    val parser = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") } }
    val shown = remember(value) { runCatching { format("d MMMM yyyy").format(parser.parse(value)!!) }.getOrNull() }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).border(1.dp, c.border, shape)
            .clickable(onClickLabel = "Choose your date of birth") { picking = true }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Date of birth", style = MaterialTheme.typography.labelSmall, color = c.muted)
            Text(shown ?: "Choose", color = if (shown == null) c.muted else c.foreground)
        }
        Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(14.dp))
    }
    if (picking) {
        val thisYear = Calendar.getInstance()[Calendar.YEAR]
        val state = rememberDatePickerState(
            initialSelectedDateMillis = runCatching { parser.parse(value)!!.time }.getOrNull(),
            yearRange = 1900..thisYear,
            // With no date yet, the calendar opens some decades back rather than on this month.
            initialDisplayedMonthMillis = runCatching { parser.parse(value)!!.time }.getOrElse { parser.parse("2000-01-01")!!.time },
            initialDisplayMode = DisplayMode.Picker,
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onValue(parser.format(Date(it))) }
                        picking = false
                    },
                    enabled = state.selectedDateMillis != null && state.selectedDateMillis!! <= System.currentTimeMillis(),
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}
