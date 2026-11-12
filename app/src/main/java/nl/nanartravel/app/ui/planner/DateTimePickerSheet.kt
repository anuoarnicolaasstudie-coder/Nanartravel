package nl.nanartravel.app.ui.planner

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.ui.components.LocalOneUiSheetDismiss
import nl.nanartravel.app.ui.components.sheetInsets
import nl.nanartravel.app.ui.components.LiquidSheet
import nl.nanartravel.app.ui.components.OneUiIconButton
import nl.nanartravel.app.ui.components.OneUiSegmentedControl
import nl.nanartravel.app.ui.components.OneUiWheelPicker
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.components.PressableSurface
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.relativeDate
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.oneUiRollTransition

/** How far ahead the date stepper goes. Timetables further out are not meaningful yet. */
private const val MaxDaysAhead = 30L

/** 9292-style time sheet: vertrek or aankomst, hour and minute wheels, a date stepper and quick actions. */
@Composable
fun DateTimePickerSheet(
    initialMode: TimeMode,
    initialMoment: LocalDateTime,
    today: LocalDate,
    onConfirm: (TimeMode, LocalDateTime) -> Unit,
    onNow: (TimeMode) -> Unit,
    onDismiss: () -> Unit,
    /** The control the sheet grows out of, in root coordinates. */
    origin: androidx.compose.ui.geometry.Rect? = null,
) {
    val c = Nanar.colors
    val s = currentStrings
    var mode by remember { mutableStateOf(initialMode) }
    var date by remember { mutableStateOf(initialMoment.toLocalDate().let { if (it.isBefore(today)) today else it }) }
    var hour by remember { mutableIntStateOf(initialMoment.hour) }
    var minute by remember { mutableIntStateOf(initialMoment.minute) }

    LiquidSheet(onDismissRequest = onDismiss, paneTitle = s.chooseDateTime, origin = origin) {
        val dismissSheet = LocalOneUiSheetDismiss.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .sheetInsets(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OneUiSegmentedControl(
                options = TimeMode.entries,
                selected = mode,
                label = { s.label(it) },
                onSelect = { mode = it },
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                OneUiWheelPicker(24, hour, s.hourLabel, { hour = it }, Modifier.width(96.dp))
                Text(":", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                OneUiWheelPicker(60, minute, s.minuteLabel, { minute = it }, Modifier.width(96.dp))
            }
            DateStepper(date = date, today = today, onChange = { date = it })
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SheetTextAction(s.now, c.accent) {
                    onNow(mode)
                    dismissSheet()
                }
                Spacer(Modifier.weight(1f))
                SheetTextAction(s.cancel, c.textSecondary, dismissSheet)
                SheetTextAction(s.ok, c.accent) {
                    onConfirm(mode, date.atTime(hour, minute))
                    dismissSheet()
                }
            }
        }
    }
}

@Composable
private fun DateStepper(date: LocalDate, today: LocalDate, onChange: (LocalDate) -> Unit) {
    val c = Nanar.colors
    val s = currentStrings
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OneUiIconButton(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            contentDescription = s.previousDay,
            onClick = { onChange(date.minusDays(1)) },
            enabled = date.isAfter(today),
        )
        AnimatedContent(
            targetState = date,
            transitionSpec = { oneUiRollTransition(upward = targetState.isAfter(initialState)) },
            label = "dateStepper",
            modifier = Modifier.weight(1f),
        ) { shown ->
            Text(
                text = s.relativeDate(shown, today),
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        OneUiIconButton(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = s.nextDay,
            onClick = { onChange(date.plusDays(1)) },
            enabled = date.isBefore(today.plusDays(MaxDaysAhead)),
        )
    }
}

@Composable
private fun SheetTextAction(label: String, color: Color, onClick: () -> Unit) {
    PressableSurface(
        onClick = onClick,
        shape = PillShape,
        color = Color.Transparent,
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }
}
