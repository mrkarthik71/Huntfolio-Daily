package app.assistant.ui.today

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.assistant.R
import app.assistant.domain.format.MoneyFormatter
import app.assistant.domain.model.TaskStatus
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The morning brief as one spoken paragraph, built from what Today already shows: open priorities,
 * the next few events and bills due. No weather: the app has no weather source and fetches nothing.
 */
@Composable
internal fun spokenBrief(ui: TodayUi, now: java.time.Instant): String {
    val date = ui.date ?: return ""
    val parts = ArrayList<String>()
    parts += stringResource(R.string.speak_brief_day, date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)))
    val open = ui.priorities.map { it.task }.filter { it.status == TaskStatus.OPEN }
    parts += if (open.isEmpty()) {
        stringResource(R.string.speak_brief_no_priorities)
    } else {
        pluralStringResource(R.plurals.speak_brief_priorities, open.size, open.size, open.take(MAX_SPOKEN).joinToString(", ") { it.title })
    }
    val clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    val next = ui.timeline.map { it.event }.filter { it.range.end.isAfter(now) }.take(MAX_SPOKEN)
    if (next.isNotEmpty()) {
        parts += stringResource(
            R.string.speak_brief_events,
            next.joinToString("; ") { e -> e.range.start.atZone(ui.zone).toLocalTime().format(clock) + ", " + e.title },
        )
    }
    ui.dueBills.take(MAX_SPOKEN).forEach { b ->
        parts += stringResource(R.string.speak_brief_bill, b.name, MoneyFormatter.format(b.amount))
    }
    if (ui.streak > 1) parts += stringResource(R.string.speak_brief_streak, ui.streak)
    return parts.joinToString(" ")
}

private const val MAX_SPOKEN = 3
