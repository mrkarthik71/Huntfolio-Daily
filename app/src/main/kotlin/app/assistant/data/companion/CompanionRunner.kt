package app.assistant.data.companion

import android.content.Context
import app.assistant.R
import app.assistant.domain.engine.companion.BillDue
import app.assistant.domain.engine.companion.CompanionFacts
import app.assistant.domain.engine.companion.CompanionRules
import app.assistant.domain.engine.companion.CompanionSignal
import app.assistant.domain.engine.companion.MessageDraft
import app.assistant.domain.engine.companion.PostKind
import app.assistant.domain.engine.companion.PostState
import app.assistant.domain.engine.companion.SignalKind
import app.assistant.domain.engine.companion.StudyDay
import app.assistant.domain.engine.companion.TaxSoon
import app.assistant.domain.engine.companion.ThreadPost
import app.assistant.domain.engine.study.StudyPlanner
import app.assistant.domain.engine.tax.TaxDateKind
import app.assistant.domain.engine.tax.TaxRules
import app.assistant.domain.format.MoneyFormatter
import app.assistant.domain.model.NotificationType
import app.assistant.domain.model.TaskStatus
import app.assistant.domain.port.BillRepository
import app.assistant.domain.port.CalendarRepository
import app.assistant.domain.port.CompanionAgent
import app.assistant.domain.port.CompanionStore
import app.assistant.domain.port.DateStore
import app.assistant.domain.port.FollowUpStore
import app.assistant.domain.port.ImmediateAlert
import app.assistant.domain.port.NotificationScheduling
import app.assistant.domain.port.PaperStore
import app.assistant.domain.port.PersonalStore
import app.assistant.domain.port.SettingsStore
import app.assistant.domain.port.StudyStore
import app.assistant.domain.port.TaskRepository
import app.assistant.domain.port.TimeSource
import app.assistant.domain.port.UpkeepStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The companion's one pass. Rules decide what deserves a post ([CompanionRules]); this class reads
 * the facts, words each post from string resources, stores the new ones and sends at most one
 * notification for the ones that need the User. Nothing runs a model here: wording on the phone's
 * model happens only when the User asks, so the background pass stays light on battery.
 */
@Singleton
@Suppress("LongParameterList") // one source per kind of thing the companion watches
class CompanionRunner @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val store: CompanionStore,
    private val time: TimeSource,
    private val settings: SettingsStore,
    private val notifications: NotificationScheduling,
    private val upkeep: UpkeepStore,
    private val bills: BillRepository,
    private val study: StudyStore,
    private val followUps: FollowUpStore,
    private val dates: DateStore,
    private val personal: PersonalStore,
    private val paper: PaperStore,
    private val tasks: TaskRepository,
    private val calendar: CalendarRepository,
    private val content: app.assistant.domain.port.ContentStore,
) : CompanionAgent {
    private val lock = Mutex()

    override suspend fun runNow() {
        lock.withLock { runCatching { pass() } }
    }

    private suspend fun pass() {
        val today = time.today()
        val now = time.now()
        val pieces = safe { content.piecesNow() }
        val facts = CompanionFacts(
            today = today,
            renewals = safe { upkeep.renewals().first() },
            tax = TaxRules.upcoming(today, TAX_DATES).map { TaxSoon(it.kind.name, it.on, it.percent) },
            bills = safe { bills.bills().first().filter { !it.paid }.map { BillDue(it.id.value, it.name, it.amount, it.dueDate) } },
            study = safe { studyYesterday() },
            followUps = safe { followUps.openNow() },
            dates = safe {
                dates.datesNow().mapNotNull { d -> app.assistant.domain.engine.life.DateRules.nextOccurrence(d, today)?.let { d to it } }
            },
            ious = safe { personal.ious().first() },
            catchUp = safe { app.assistant.domain.engine.life.TouchAlerts.due(personal.people().first(), today) },
            unreadStale = runCatching { app.assistant.domain.engine.reading.ReadLaterRules.staleCount(paper.readItems().first(), today) }.getOrDefault(0),
            drafts = runCatching { store.draftsOn().first() }.getOrDefault(false),
            content = pieces.filter { it.stage != app.assistant.domain.engine.create.ContentStage.POSTED }
                .mapNotNull { p -> p.publishOn?.let { app.assistant.domain.engine.companion.ContentDue(p.id, p.title, it) } },
            contentGap = runCatching {
                app.assistant.domain.engine.create.ContentPlan.gap(
                    app.assistant.domain.engine.create.ContentPlan.week(pieces, today, content.weekGoal().first()),
                )
            }.getOrDefault(0),
        )
        val signals = CompanionRules.signals(facts)
        val posts = signals.map { post(it, now) }
        val brief = brief(signals.size, now)
        val added = store.offer(listOfNotNull(brief) + posts)
        store.prune(now.minus(KEEP))
        notify(added, signals)
    }

    private suspend fun studyYesterday(): List<StudyDay> {
        val y = time.today().minusDays(1)
        return study.plansNow().filter { StudyPlanner.phaseOf(it, y) != null }.map { p ->
            val done = StudyPlanner.countedLogs(study.logsNow(p.id).filter { it.day == y }).sumOf { it.minutes }
            StudyDay(p.id, p.name, StudyPlanner.day(p, y).minutes, done)
        }
    }

    /** The morning post, once a day after the brief time. Counts only. */
    private suspend fun brief(needs: Int, now: java.time.Instant): ThreadPost? {
        val s = settings.current()
        val local = now.atZone(time.zone())
        if (local.toLocalTime().isBefore(s.morningBrief)) return null
        val today = local.toLocalDate()
        val open = safe { tasks.plannedOn(today).first().filter { it.status == TaskStatus.OPEN } }
        val events = runCatching { calendar.eventsOn(today).first().timed.size }.getOrDefault(0)
        val parts = buildList {
            add(context.resources.getQuantityString(R.plurals.companion_brief_tasks, open.size, open.size))
            if (events > 0) add(context.resources.getQuantityString(R.plurals.companion_brief_events, events, events))
            if (needs > 0) add(context.resources.getQuantityString(R.plurals.companion_brief_needs, needs, needs))
        }
        val first = open.firstOrNull()?.title?.let { context.getString(R.string.companion_brief_first, it) }
        return ThreadPost(
            0,
            "brief:$today",
            PostKind.BRIEF,
            now,
            context.getString(R.string.companion_brief_title),
            (parts + listOfNotNull(first)).joinToString(" · "),
            "today",
            null,
            PostState.OPEN,
        )
    }

    @Suppress("CyclomaticComplexMethod") // one wording per kind of post
    private fun post(s: CompanionSignal, now: java.time.Instant): ThreadPost {
        val money = s.amount?.let { MoneyFormatter.format(it) }.orEmpty()
        val (title, body, draft) = when (s.kind) {
            SignalKind.RENEWAL -> Triple(context.getString(R.string.companion_renew_title, s.subject, whenText(s.days)), money, null)
            SignalKind.TAX -> Triple(
                context.getString(R.string.companion_tax_title, taxLabel(s.subject), whenText(s.days)),
                s.extra.toIntOrNull()?.takeIf {
                    it > 0
                }?.let { context.getString(R.string.tax_notif_advance, it) } ?: context.getString(R.string.tax_notif_itr),
                null,
            )
            SignalKind.BILL -> Triple(
                context.getString(R.string.companion_bill_title, s.subject, money, whenText(s.days)),
                context.getString(R.string.companion_bill_body),
                null,
            )
            SignalKind.STUDY_BEHIND -> Triple(
                context.getString(R.string.companion_study_title, s.subject),
                context.getString(R.string.companion_study_body, mins(s.extra.toIntOrNull() ?: 0), mins(s.days)),
                null,
            )
            SignalKind.FOLLOW_UP -> Triple(context.getString(R.string.companion_follow_title, s.subject), s.extra, null)
            SignalKind.BIRTHDAY_WISH -> Triple(
                context.getString(R.string.companion_wish_title, s.subject),
                context.getString(R.string.companion_draft_ready),
                MessageDraft(s.subject, context.getString(R.string.companion_wish_birthday)),
            )
            SignalKind.ANNIVERSARY_WISH -> Triple(
                context.getString(R.string.companion_wish_title, s.subject),
                context.getString(R.string.companion_draft_ready),
                MessageDraft(s.subject, context.getString(R.string.companion_wish_anniversary)),
            )
            SignalKind.PAY_REMINDER -> Triple(
                context.getString(R.string.companion_owed_title, s.subject, money, s.days),
                context.getString(R.string.companion_draft_ready),
                MessageDraft(s.subject, context.getString(R.string.companion_owed_text, s.subject, money)),
            )
            SignalKind.CATCH_UP -> Triple(
                context.getString(R.string.companion_touch_title, s.subject),
                context.getString(R.string.companion_draft_ready),
                MessageDraft(s.subject, context.getString(R.string.companion_touch_text, s.subject)),
            )
            SignalKind.CONTENT_DUE -> Triple(
                context.getString(if (s.days < 0) R.string.companion_post_late_title else R.string.companion_post_title, s.subject),
                context.getString(R.string.companion_post_body),
                null,
            )
            SignalKind.CONTENT_GAP -> Triple(
                context.resources.getQuantityString(R.plurals.companion_gap_title, s.days, s.days),
                context.getString(R.string.companion_gap_body),
                null,
            )
            SignalKind.READ_PILE -> Triple(context.getString(R.string.companion_read_title, s.days), context.getString(R.string.companion_read_body), null)
        }
        return ThreadPost(0, s.refKey, s.kind.post, now, title, body, s.kind.route, draft, PostState.OPEN)
    }

    /** One notification for everything new that needs the User; heads-ups wait quietly in the thread. */
    private suspend fun notify(added: List<ThreadPost>, signals: List<CompanionSignal>) {
        if (NotificationType.COMPANION !in settings.current().enabledTypes) return
        val loud = signals.filter { CompanionRules.worthNotifying(it.kind) }.map { it.refKey }.toSet()
        val fresh = added.filter { it.refKey in loud }
        if (fresh.isEmpty()) return
        val title = if (fresh.size == 1) fresh.first().title else context.resources.getQuantityString(R.plurals.companion_notif_many, fresh.size, fresh.size)
        val text = fresh.joinToString(" · ") { it.title }.take(NOTIF_TEXT)
        notifications.offerNow(ImmediateAlert(NotificationType.COMPANION, "companion:${fresh.first().id}", title, text, "ask"))
    }

    private fun whenText(days: Int): String = when {
        days < 0 -> context.getString(R.string.upkeep_days_late, -days)
        days == 0 -> context.getString(R.string.date_when_today)
        days == 1 -> context.getString(R.string.date_when_tomorrow)
        else -> context.getString(R.string.date_when_in_days, days)
    }

    private fun mins(m: Int): String = if (m >= HOUR) {
        context.getString(R.string.duration_h_m, m / HOUR, m % HOUR)
    } else {
        context.getString(R.string.duration_m, m)
    }

    private fun taxLabel(kind: String): String = context.getString(
        when (runCatching { TaxDateKind.valueOf(kind) }.getOrNull()) {
            TaxDateKind.ADVANCE_1 -> R.string.tax_d_adv1
            TaxDateKind.ADVANCE_2 -> R.string.tax_d_adv2
            TaxDateKind.ADVANCE_3 -> R.string.tax_d_adv3
            TaxDateKind.ADVANCE_4 -> R.string.tax_d_adv4
            TaxDateKind.ITR_BELATED -> R.string.tax_d_itr_late
            else -> R.string.tax_d_itr
        },
    )

    private inline fun <T> safe(block: () -> List<T>): List<T> = runCatching { block() }.getOrDefault(emptyList())

    private companion object {
        val KEEP: Duration = Duration.ofDays(45)
        const val TAX_DATES = 2
        const val HOUR = 60
        const val NOTIF_TEXT = 200
    }
}
