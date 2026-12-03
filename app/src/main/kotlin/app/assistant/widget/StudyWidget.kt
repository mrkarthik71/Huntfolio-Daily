package app.assistant.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.assistant.R
import app.assistant.domain.engine.study.StudyPlanner
import app.assistant.domain.engine.study.TimerPhase
import app.assistant.domain.port.StudyStore
import app.assistant.domain.port.TimeSource
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

private val Ground = ColorProvider(day = Color(0xFF15161A), night = Color(0xFF15161A))
private val Words = ColorProvider(day = Color(0xFFF2F1EC), night = Color(0xFFF2F1EC))
private val Dim = ColorProvider(day = Color(0xFF9C9BA2), night = Color(0xFF9C9BA2))
private val Signal = ColorProvider(day = Color(0xFFFF8A3D), night = Color(0xFFFF8A3D))
private val Well = ColorProvider(day = Color(0xFF26272C), night = Color(0xFF26272C))
private val Key = ColorProvider(day = Color(0xFF2B2C31), night = Color(0xFF2B2C31))

@EntryPoint
@InstallIn(SingletonComponent::class)
interface StudyWidgetEntryPoint {
    fun study(): StudyStore
    fun time(): TimeSource
}

/** What the study widget shows: counts, a plan name and the timer phase. No other user data. */
private data class StudyCard(
    val plan: String?,
    val daysLeft: Int,
    val done: Int,
    val planned: Int,
    val phase: TimerPhase,
    val subject: String,
    val endsAt: String?,
)

/**
 * Home-screen widget for studying: today's study minutes against the plan, days to the exam, and
 * the study timer's phase with the time it ends. Tap opens the plan; the key opens the timer.
 */
class StudyWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val card = runCatching { load(context) }.getOrNull()
        val openPlan = Intent(context, app.assistant.ui.MainActivity::class.java).putExtra("route", "study").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val openTimer = Intent(context, app.assistant.ui.MainActivity::class.java).putExtra("route", "pomodoro").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        provideContent { Content(card, openPlan, openTimer) }
    }

    private suspend fun load(context: Context): StudyCard {
        val ep = EntryPointAccessors.fromApplication(context.applicationContext, StudyWidgetEntryPoint::class.java)
        val today = ep.time().today()
        val zone = ep.time().zone()
        val plan = ep.study().plansNow().filter { !it.examOn.isBefore(today) }.minByOrNull { it.examOn }
        val planned = plan?.let { StudyPlanner.day(it, today).minutes } ?: 0
        val done = plan?.let { p -> StudyPlanner.countedLogs(ep.study().logsNow(p.id).filter { it.day == today }).sumOf { it.minutes } } ?: 0
        val timer = ep.study().timerNow()
        val clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        return StudyCard(
            plan = plan?.name,
            daysLeft = plan?.let { ChronoUnit.DAYS.between(today, it.examOn).toInt() } ?: 0,
            done = done,
            planned = planned,
            phase = timer?.phase ?: TimerPhase.IDLE,
            subject = timer?.subject.orEmpty(),
            endsAt = timer?.endsAt?.atZone(zone)?.toLocalTime()?.format(clock),
        )
    }

    @androidx.compose.runtime.Composable
    private fun Content(card: StudyCard?, openPlan: Intent, openTimer: Intent) {
        val ctx = androidx.glance.LocalContext.current
        Column(GlanceModifier.fillMaxSize().background(Ground).cornerRadius(24.dp).padding(16.dp)) {
            Row(GlanceModifier.fillMaxWidth().clickable(actionStartActivity(openPlan)), verticalAlignment = Alignment.CenterVertically) {
                Text(ctx.getString(R.string.widget_study).uppercase(), style = TextStyle(color = Dim, fontSize = 11.sp, fontWeight = FontWeight.Medium))
                Spacer(GlanceModifier.defaultWeight())
                if (card?.plan != null) {
                    Text(
                        ctx.getString(R.string.widget_study_days, card.daysLeft),
                        style = TextStyle(color = Signal, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    )
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            if (card?.plan == null) {
                Text(
                    ctx.getString(R.string.widget_study_none),
                    style = TextStyle(color = Words, fontSize = 15.sp),
                    modifier = GlanceModifier.clickable(actionStartActivity(openPlan)),
                )
            } else {
                Text(card.plan, style = TextStyle(color = Words, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(minutes(card.done), style = TextStyle(color = Words, fontSize = 26.sp, fontWeight = FontWeight.Bold))
                    Text(
                        ctx.getString(R.string.widget_study_of, minutes(card.planned)),
                        style = TextStyle(color = Dim, fontSize = 13.sp),
                        modifier = GlanceModifier.padding(start = 6.dp, bottom = 4.dp),
                    )
                }
                if (card.planned > 0) {
                    LinearProgressIndicator(
                        progress = (card.done.toFloat() / card.planned).coerceIn(0f, 1f),
                        modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp),
                        color = Signal,
                        backgroundColor = Well,
                    )
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            Row(
                GlanceModifier.fillMaxWidth().background(Key).cornerRadius(14.dp).padding(horizontal = 14.dp, vertical = 10.dp)
                    .clickable(actionStartActivity(openTimer)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val (label, color) = when (card?.phase) {
                    TimerPhase.FOCUS -> ctx.getString(R.string.widget_study_focus, card.subject, card.endsAt.orEmpty()) to Signal
                    TimerPhase.BREAK -> ctx.getString(R.string.widget_study_break, card.endsAt.orEmpty()) to Words
                    else -> ctx.getString(R.string.widget_study_start) to Words
                }
                Text(label, style = TextStyle(color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            }
        }
    }

    private fun minutes(m: Int): String = if (m >= HOUR) "${m / HOUR}h ${m % HOUR}m" else "${m}m"

    private companion object {
        const val HOUR = 60
    }
}

class StudyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StudyWidget()
}
