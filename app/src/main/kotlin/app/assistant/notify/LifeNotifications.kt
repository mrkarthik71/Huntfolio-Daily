package app.assistant.notify

import android.content.Context
import app.assistant.R
import app.assistant.domain.engine.life.DateRules
import app.assistant.domain.model.DateKind
import app.assistant.domain.model.HabitKind
import app.assistant.domain.model.NotificationType
import app.assistant.domain.port.DateStore
import app.assistant.domain.port.FollowUpStore
import app.assistant.domain.port.HabitStore
import app.assistant.domain.port.QueuedAlarm
import app.assistant.domain.port.ReflectionStore
import app.assistant.domain.port.TimeSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds the text of the whole-day notifications when they fire (so an edited or finished item is
 * shown as it is now, or not at all) and applies their "Done" action.
 */
@Singleton
class LifeNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val habits: HabitStore,
    private val dates: DateStore,
    private val followUps: FollowUpStore,
    private val reflection: ReflectionStore,
    private val time: TimeSource,
    private val holdings: app.assistant.domain.port.HoldingStore,
    private val personal: app.assistant.domain.port.PersonalStore,
    private val study: app.assistant.domain.port.StudyStore,
    private val upkeep: app.assistant.domain.port.UpkeepStore,
) {
    /** Null means there is nothing to say any more (done, deleted or switched off). */
    suspend fun content(row: QueuedAlarm): NotificationContent? = when (row.type) {
        NotificationType.HABIT_CHECK -> habit(row.refKey)
        NotificationType.IMPORTANT_DATE -> date(row.refKey)
        NotificationType.FOLLOW_UP -> followUp(row.refKey)
        NotificationType.FOCUS_END -> focus(row.refKey)
        NotificationType.MONEY_DUE -> moneyDue(row.refKey)
        NotificationType.TRAVEL -> travel(row.refKey)
        NotificationType.DELIVERY -> delivery(row.refKey)
        NotificationType.KEEP_IN_TOUCH -> touch()
        NotificationType.STUDY -> studyContent(row.refKey)
        NotificationType.RENEWAL -> renewalContent(row.refKey)
        NotificationType.TAX -> taxContent(row.refKey)
        NotificationType.WEEKLY_PLAN -> NotificationContent(
            context.getString(R.string.week_notif_title),
            context.getString(R.string.week_notif_text),
            "plans",
        )
        else -> null
    }

    private suspend fun habit(ref: String): NotificationContent? {
        val r = LifeRefs.parseHabit(ref) ?: return null
        val h = habits.get(r.id)?.takeIf { it.active } ?: return null
        val done = habits.checks(r.date, r.date).first().any { it.habitId == h.id && it.slot == r.slot }
        if (done) return null
        val title = if (h.kind ==
            HabitKind.MEDICINE
        ) {
            context.getString(R.string.habit_notif_medicine, h.name)
        } else {
            context.getString(R.string.habit_notif_title, h.name)
        }
        return NotificationContent(title, context.getString(R.string.habit_notif_text), "plan", actionRef = ref)
    }

    private suspend fun date(ref: String): NotificationContent? {
        val (id, occurrence, lead) = LifeRefs.parseDate(ref) ?: return null
        val d = dates.get(id) ?: return null
        val whenText = when (lead) {
            0 -> context.getString(R.string.date_when_today)
            1 -> context.getString(R.string.date_when_tomorrow)
            else -> context.getString(R.string.date_when_in_days, lead)
        }
        val years = DateRules.yearsAt(d, occurrence.minusDays(lead.toLong()))
        val title = when (d.kind) {
            DateKind.BIRTHDAY -> if (years !=
                null
            ) {
                context.getString(R.string.date_notif_birthday_age, d.title, years, whenText)
            } else {
                context.getString(R.string.date_notif_birthday, d.title, whenText)
            }
            DateKind.ANNIVERSARY -> context.getString(R.string.date_notif_anniversary, d.title, whenText)
            DateKind.DOCUMENT, DateKind.INSURANCE, DateKind.WARRANTY -> context.getString(R.string.date_notif_expiry, d.title, whenText)
            DateKind.OTHER -> context.getString(R.string.date_notif_other, d.title, whenText)
        }
        return NotificationContent(title, DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(occurrence), "inbox")
    }

    private suspend fun moneyDue(ref: String): NotificationContent? {
        val p = ref.split(':').takeIf { it.size == DUE_PARTS && it[0] == "due" } ?: return null
        val h = p[1].toLongOrNull()?.let { holdings.get(it) }?.takeIf { it.monthly.value > 0 } ?: return null
        val whenText = if (p[3] == "0") context.getString(R.string.date_when_today) else context.getString(R.string.date_when_tomorrow)
        return NotificationContent(
            context.getString(R.string.money_due_title, h.name, whenText),
            context.getString(R.string.money_due_text, app.assistant.domain.format.MoneyFormatter.format(h.monthly)),
            "money",
        )
    }

    private suspend fun travel(ref: String): NotificationContent? {
        val p = ref.split(':').takeIf { it.size == 3 && it[0] == "trip" } ?: return null
        val t = personal.trips().first().firstOrNull { it.id == p[1].toLongOrNull() } ?: return null
        val zone = time.zone()
        val clock = if (app.assistant.domain.engine.life.TripRules.hasTime(t, zone)) {
            java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).format(t.startsAt.atZone(zone))
        } else {
            ""
        }
        val title = context.getString(if (p[2] == "eve") R.string.trip_notif_tomorrow else R.string.trip_notif_soon, t.title, clock).trim()
        val text = listOfNotNull(
            t.ref?.let { context.getString(R.string.trip_notif_ref, it) },
            if (t.from != null && t.to != null) "${t.from} → ${t.to}" else null,
        ).joinToString(" · ")
        return NotificationContent(title, text, "trips")
    }

    private suspend fun delivery(ref: String): NotificationContent? {
        val p = ref.split(':').takeIf { it.size == ORDER_PARTS && it[0] == "order" } ?: return null
        val o = personal.orders().first().firstOrNull { it.id == p[1].toLongOrNull() } ?: return null
        return when (p[2]) {
            "eta" -> if (o.status == app.assistant.domain.model.OrderStatus.DELIVERED || o.status == app.assistant.domain.model.OrderStatus.CANCELLED) {
                null
            } else {
                NotificationContent(
                    context.getString(R.string.order_notif_today, o.merchant),
                    context.getString(R.string.order_notif_ref, o.orderRef),
                    "orders",
                )
            }
            else -> NotificationContent(
                context.getString(R.string.order_notif_return, o.merchant),
                context.getString(R.string.order_notif_ref, o.orderRef),
                "orders",
            )
        }
    }

    private suspend fun touch(): NotificationContent? {
        val due = app.assistant.domain.engine.life.TouchAlerts.due(personal.people().first(), time.today())
        if (due.isEmpty()) return null
        return NotificationContent(
            context.getString(R.string.touch_notif_title, due.size),
            due.take(TOUCH_NAMES).joinToString(", ") { it.name },
            "people",
        )
    }

    private companion object {
        const val DUE_PARTS = 4
        const val ORDER_PARTS = 4
        const val TOUCH_NAMES = 4
        const val STUDY_PARTS = 3
        const val SERVICE_PARTS = 4
        const val MIN_PER_HOUR = 60
    }

    private suspend fun renewalContent(ref: String): NotificationContent? =
        app.assistant.domain.engine.upkeep.RenewalRules.parseRef(ref)?.let { (id, due, _) -> renewContent(id, due) } ?: serviceContent(ref)

    private suspend fun renewContent(id: Long, due: java.time.LocalDate): NotificationContent? {
        val r = upkeep.renewals().first().firstOrNull { it.id == id && it.dueOn == due } ?: return null
        val days = java.time.temporal.ChronoUnit.DAYS.between(time.today(), due).toInt()
        val whenText = when {
            days <= 0 -> context.getString(R.string.date_when_today)
            days == 1 -> context.getString(R.string.date_when_tomorrow)
            else -> context.getString(R.string.date_when_in_days, days)
        }
        val amount = r.amount?.let { app.assistant.domain.format.MoneyFormatter.format(it) }
        return NotificationContent(context.getString(R.string.renew_notif_title, r.title, whenText), amount ?: r.note, "renewals")
    }

    private fun taxContent(ref: String): NotificationContent? {
        val d = app.assistant.domain.engine.tax.TaxRules.parseRef(ref) ?: return null
        val days = app.assistant.domain.engine.tax.TaxRules.daysLeft(d, time.today())
        if (days < 0) return null
        val whenText = when (days) {
            0 -> context.getString(R.string.date_when_today)
            1 -> context.getString(R.string.date_when_tomorrow)
            else -> context.getString(R.string.date_when_in_days, days)
        }
        val title = context.getString(taxDateLabel(d.kind))
        val text = if (d.percent > 0) context.getString(R.string.tax_notif_advance, d.percent) else context.getString(R.string.tax_notif_itr)
        return NotificationContent(context.getString(R.string.tax_notif_title, title, whenText), text, "tax")
    }

    private suspend fun serviceContent(ref: String): NotificationContent? {
        val p = ref.split(':').takeIf { it.size == SERVICE_PARTS && it[0] == "service" } ?: return null
        val v = upkeep.vehicles().first().firstOrNull { it.id == p[1].toLongOrNull() } ?: return null
        val due = runCatching { java.time.LocalDate.parse(p[2]) }.getOrNull() ?: return null
        return NotificationContent(
            context.getString(R.string.service_notif_title, v.name),
            context.getString(R.string.service_notif_text, java.time.format.DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(due)),
            "vehicles",
        )
    }

    private fun taxDateLabel(k: app.assistant.domain.engine.tax.TaxDateKind): Int = when (k) {
        app.assistant.domain.engine.tax.TaxDateKind.ADVANCE_1 -> R.string.tax_d_adv1
        app.assistant.domain.engine.tax.TaxDateKind.ADVANCE_2 -> R.string.tax_d_adv2
        app.assistant.domain.engine.tax.TaxDateKind.ADVANCE_3 -> R.string.tax_d_adv3
        app.assistant.domain.engine.tax.TaxDateKind.ADVANCE_4 -> R.string.tax_d_adv4
        app.assistant.domain.engine.tax.TaxDateKind.ITR -> R.string.tax_d_itr
        app.assistant.domain.engine.tax.TaxDateKind.ITR_BELATED -> R.string.tax_d_itr_late
    }

    private suspend fun studyContent(ref: String): NotificationContent? {
        val p = ref.split(':').takeIf { it.size == STUDY_PARTS } ?: return null
        val id = p[1].toLongOrNull()
        return when (p[0]) {
            "study" -> runCatching { java.time.LocalDate.parse(p[2]) }.getOrNull()?.let { day -> id?.let { studyDay(it, day) } }
            "class" -> study.classesNow().firstOrNull { it.id == id }?.let { c ->
                NotificationContent(context.getString(R.string.study_notif_class, c.title, clock(c.startMinute)), c.place, "timetable")
            }
            "timer" -> p[2].toLongOrNull()?.let { timerEnd(p[1], it) }
            else -> null
        }
    }

    private suspend fun studyDay(planId: Long, day: java.time.LocalDate): NotificationContent? {
        val plan = study.plansNow().firstOrNull { it.id == planId } ?: return null
        val done = study.logsNow(planId).filter { it.day == day }.map { it.key }.toSet()
        val left = app.assistant.domain.engine.study.StudyPlanner.day(plan, day).slots.filter { it.key !in done }
        if (left.isEmpty()) return null
        val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(day, plan.examOn).toInt().coerceAtLeast(0)
        return NotificationContent(
            context.getString(R.string.study_notif_title, plan.name, daysLeft),
            left.joinToString(" · ") { slotText(it) + " " + hm(it.minutes) },
            "study",
        )
    }

    /** The timer phase ended: move the saved timer on (recording the minutes) and say what comes next. */
    private suspend fun timerEnd(phase: String, endMillis: Long): NotificationContent? {
        val t = study.timerNow() ?: return null
        if (t.phase.name != phase || t.endsAt?.toEpochMilli() != endMillis) return null
        val step = app.assistant.domain.engine.study.PomodoroRules.advance(t, time.now())
        val next = app.assistant.domain.engine.study.StudyTimerKeeper(study).apply(t, step, time.today())
        val title = if (t.phase == app.assistant.domain.engine.study.TimerPhase.FOCUS) {
            context.getString(R.string.pomo_notif_focus_done, next.round, next.minutes)
        } else {
            context.getString(R.string.pomo_notif_break_done, next.round + 1)
        }
        return NotificationContent(title, t.subject, "pomodoro")
    }

    private fun slotText(s: app.assistant.domain.engine.study.StudySlot): String = when (s.kind) {
        app.assistant.domain.engine.study.SlotKind.STUDY, app.assistant.domain.engine.study.SlotKind.DAILY -> s.subject.orEmpty()
        app.assistant.domain.engine.study.SlotKind.REVISE ->
            s.subject?.let { context.getString(R.string.study_slot_revise, it) } ?: context.getString(R.string.study_slot_revise_weak)
        app.assistant.domain.engine.study.SlotKind.MOCK -> context.getString(R.string.study_slot_mock)
        app.assistant.domain.engine.study.SlotKind.WEEKLY_REVIEW -> context.getString(R.string.study_slot_weekly)
    }

    private fun hm(minutes: Int): String {
        val h = minutes / MIN_PER_HOUR
        val m = minutes % MIN_PER_HOUR
        return when {
            h == 0 -> context.getString(R.string.study_m, m)
            m == 0 -> context.getString(R.string.study_h, h)
            else -> context.getString(R.string.study_hm, h, m)
        }
    }

    private fun clock(minute: Int) = "%02d:%02d".format(java.util.Locale.ROOT, minute / MIN_PER_HOUR, minute % MIN_PER_HOUR)

    private suspend fun followUp(ref: String): NotificationContent? {
        val id = LifeRefs.parseFollowUp(ref) ?: return null
        val f = followUps.get(id)?.takeIf { !it.done } ?: return null
        return NotificationContent(
            context.getString(R.string.follow_notif_title, f.person),
            context.getString(R.string.follow_notif_text, f.about),
            "inbox",
            actionRef = ref,
        )
    }

    private suspend fun focus(ref: String): NotificationContent? {
        val id = LifeRefs.parseFocus(ref) ?: return null
        val s = reflection.running()?.takeIf { it.id == id } ?: return null
        // The block ran its full time: it counts as completed.
        reflection.end(s.id, time.now(), completed = true)
        return NotificationContent(
            context.getString(R.string.focus_notif_title),
            context.getString(R.string.focus_notif_text, s.title, s.plannedMinutes),
            "today",
        )
    }

    /**
     * The extra line for the morning brief: today's important dates, habit check-ins and follow-ups
     * due, or null when there is nothing. Titles only, no message text.
     */
    suspend fun briefExtras(today: java.time.LocalDate): String? {
        val parts = ArrayList<String>()
        runCatching {
            DateRules.upcoming(dates.datesNow(), today, 0).forEach { (d, _) -> parts += d.title }
        }
        val slots = runCatching { app.assistant.domain.engine.life.HabitRules.dayProgress(habits.habitsNow(), emptyList(), today).second }.getOrDefault(0)
        val follow = runCatching { followUps.openNow().count { !it.nudgeOn.isAfter(today) } }.getOrDefault(0)
        val lines = buildList {
            if (parts.isNotEmpty()) add(context.getString(R.string.brief_dates, parts.joinToString(", ")))
            if (slots > 0) add(context.resources.getQuantityString(R.plurals.brief_habits, slots, slots))
            if (follow > 0) add(context.resources.getQuantityString(R.plurals.brief_follow_ups, follow, follow))
        }
        return lines.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /** The "Done" button: ticks a habit slot or closes a follow-up. */
    suspend fun done(ref: String) {
        LifeRefs.parseHabit(ref)?.let { habits.setChecked(it.id, it.date, it.slot, done = true) }
        LifeRefs.parseFollowUp(ref)?.let { followUps.setDone(it, done = true) }
    }
}
