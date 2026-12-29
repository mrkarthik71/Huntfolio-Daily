package app.assistant.domain.engine.companion

import app.assistant.domain.engine.tasks.Iou
import app.assistant.domain.engine.tasks.IouRules
import app.assistant.domain.engine.upkeep.Renewal
import app.assistant.domain.engine.upkeep.RenewalRules
import app.assistant.domain.model.DateKind
import app.assistant.domain.model.FollowUp
import app.assistant.domain.model.ImportantDate
import app.assistant.domain.model.KeepInTouch
import app.assistant.domain.model.Paise
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

/** How a post in the Apex thread behaves: a heads-up to read, a decision to make, or a message to send. */
enum class PostKind { BRIEF, HEADS_UP, DECISION, DRAFT }

enum class PostState { OPEN, DONE, DISMISSED }

/** Where a prepared message goes. Apex only fills in the text; the User sends it from that app. */
enum class Channel { WHATSAPP, SMS, EMAIL, ANY }

/** A message Apex prepared. [to] is a name for the User to pick in their messaging app. */
data class MessageDraft(val to: String, val text: String)

/** One post Apex made in the thread. [refKey] holds ids and dates only, and makes each post appear once. */
data class ThreadPost(
    val id: Long,
    val refKey: String,
    val kind: PostKind,
    val createdAt: Instant,
    val title: String,
    val body: String,
    val route: String?,
    val draft: MessageDraft?,
    val state: PostState,
    /** Hidden until this day while snoozed. */
    val snoozedUntil: LocalDate? = null,
) {
    fun visibleOn(today: LocalDate): Boolean = state == PostState.OPEN && (snoozedUntil == null || !snoozedUntil.isAfter(today))
}

/** A post before it has words: what kind, about whom or what, and the numbers. The worker turns it into text. */
enum class SignalKind(val post: PostKind, val route: String?) {
    RENEWAL(PostKind.HEADS_UP, "renewals"),
    TAX(PostKind.HEADS_UP, "tax"),
    BILL(PostKind.DECISION, "money"),
    STUDY_BEHIND(PostKind.HEADS_UP, "study"),
    FOLLOW_UP(PostKind.DECISION, "inbox"),
    BIRTHDAY_WISH(PostKind.DRAFT, null),
    ANNIVERSARY_WISH(PostKind.DRAFT, null),
    PAY_REMINDER(PostKind.DRAFT, "owed"),
    CATCH_UP(PostKind.DRAFT, "people"),
    READ_PILE(PostKind.HEADS_UP, "readlater"),
    CONTENT_DUE(PostKind.DECISION, "create"),
    CONTENT_GAP(PostKind.HEADS_UP, "create"),
}

data class CompanionSignal(val refKey: String, val kind: SignalKind, val subject: String, val days: Int = 0, val amount: Paise? = null, val extra: String = "")

/** A bill not yet paid. */
data class BillDue(val id: Long, val name: String, val amount: Paise, val due: LocalDate)

/** Yesterday's study for one plan, in minutes. */
data class StudyDay(val planId: Long, val name: String, val planned: Int, val done: Int)

/** A tax date coming up: [label] is the date kind's name, [percent] the advance-tax share (0 for returns). */
/** A piece planned to go out on [on] and not posted yet. */
data class ContentDue(val id: Long, val title: String, val on: LocalDate)

data class TaxSoon(val kind: String, val on: LocalDate, val percent: Int)

/** Everything the companion looks at in one run. Facts only, already read from the stores. */
data class CompanionFacts(
    val today: LocalDate,
    val renewals: List<Renewal> = emptyList(),
    val tax: List<TaxSoon> = emptyList(),
    val bills: List<BillDue> = emptyList(),
    val study: List<StudyDay> = emptyList(),
    val followUps: List<FollowUp> = emptyList(),
    val dates: List<Pair<ImportantDate, LocalDate>> = emptyList(),
    val ious: List<Iou> = emptyList(),
    val catchUp: List<KeepInTouch> = emptyList(),
    val unreadStale: Int = 0,
    val content: List<ContentDue> = emptyList(),
    /** Posts still missing this week once everything scheduled goes out. */
    val contentGap: Int = 0,
    /** The User turned on "Prepare messages for me". */
    val drafts: Boolean = false,
)

/**
 * The companion's judgment, as rules: what deserves a post today. Each signal has a stable
 * [CompanionSignal.refKey] so the same thing is posted once, however often the worker runs.
 */
object CompanionRules {
    fun signals(f: CompanionFacts): List<CompanionSignal> = buildList {
        f.renewals.forEach { r ->
            val d = RenewalRules.daysLeft(r, f.today)
            if (d in LATE..r.leadDays.coerceAtLeast(1)) add(CompanionSignal("renew:${r.id}:${r.dueOn}", SignalKind.RENEWAL, r.title, d, r.amount))
        }
        f.tax.forEach { t ->
            val d = ChronoUnit.DAYS.between(f.today, t.on).toInt()
            if (d in 0..TAX_DAYS) add(CompanionSignal("tax:${t.kind}:${t.on}", SignalKind.TAX, t.kind, d, extra = t.percent.toString()))
        }
        f.bills.forEach { b ->
            val d = ChronoUnit.DAYS.between(f.today, b.due).toInt()
            if (d in LATE..BILL_DAYS) add(CompanionSignal("bill:${b.id}:${b.due}", SignalKind.BILL, b.name, d, b.amount))
        }
        f.study.filter { it.planned > 0 && it.done * PERCENT < it.planned * BEHIND_PERCENT }.forEach { s ->
            add(CompanionSignal("study:${s.planId}:${f.today}", SignalKind.STUDY_BEHIND, s.name, s.planned - s.done, extra = s.done.toString()))
        }
        f.followUps.filter { !it.done && !it.nudgeOn.isAfter(f.today) }.forEach { u ->
            add(CompanionSignal("follow:${u.id}:${u.nudgeOn}", SignalKind.FOLLOW_UP, u.person, extra = u.about))
        }
        if (f.unreadStale >= READ_PILE) {
            add(CompanionSignal("read:${f.today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}:${f.today.year}", SignalKind.READ_PILE, "", f.unreadStale))
        }
        f.content.forEach { c ->
            val d = ChronoUnit.DAYS.between(f.today, c.on).toInt()
            if (d in LATE..0) add(CompanionSignal("post:${c.id}:${c.on}", SignalKind.CONTENT_DUE, c.title, d))
        }
        // Late in the week only, when there is still time to make one more.
        if (f.contentGap > 0 && f.today.dayOfWeek.value >= GAP_FROM_DAY) {
            add(CompanionSignal("gap:${f.today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}:${f.today.year}", SignalKind.CONTENT_GAP, "", f.contentGap))
        }
        if (f.drafts) addAll(drafts(f))
    }

    /** Messages worth preparing: wishes on the day, a gentle reminder about money owed, a catch-up. */
    private fun drafts(f: CompanionFacts): List<CompanionSignal> = buildList {
        f.dates.forEach { (d, next) ->
            val days = ChronoUnit.DAYS.between(f.today, next).toInt()
            val kind = when (d.kind) {
                DateKind.BIRTHDAY -> SignalKind.BIRTHDAY_WISH
                DateKind.ANNIVERSARY -> SignalKind.ANNIVERSARY_WISH
                else -> null
            }
            if (kind != null && days == 0) add(CompanionSignal("wish:${d.id}:$next", kind, d.title))
        }
        IouRules.balances(f.ious).filter { it.netPaise > 0 }.forEach { b ->
            val oldest = b.open.minOfOrNull { it.createdOn } ?: return@forEach
            val age = ChronoUnit.DAYS.between(oldest, f.today).toInt()
            if (age >= OWED_DAYS) {
                // At most once a fortnight per person.
                val slot = ChronoUnit.DAYS.between(oldest, f.today) / OWED_DAYS
                add(CompanionSignal("owed:${b.person.lowercase()}:$oldest:$slot", SignalKind.PAY_REMINDER, b.person, age, Paise(b.netPaise)))
            }
        }
        f.catchUp.take(CATCH_UP_MAX).forEach { p ->
            add(
                CompanionSignal(
                    "touch:${p.id}:${p.lastTalked}",
                    SignalKind.CATCH_UP,
                    p.name,
                    p.lastTalked?.let { ChronoUnit.DAYS.between(it, f.today).toInt() } ?: 0,
                ),
            )
        }
    }

    /** Only drafts and decisions are worth a notification; heads-ups wait in the thread. */
    fun worthNotifying(kind: SignalKind): Boolean = kind.post == PostKind.DRAFT || kind.post == PostKind.DECISION

    private const val LATE = -3
    private const val TAX_DAYS = 7
    private const val BILL_DAYS = 2
    private const val PERCENT = 100
    private const val BEHIND_PERCENT = 50
    private const val READ_PILE = 3
    private const val OWED_DAYS = 14
    private const val CATCH_UP_MAX = 2
    private const val GAP_FROM_DAY = 4
}
