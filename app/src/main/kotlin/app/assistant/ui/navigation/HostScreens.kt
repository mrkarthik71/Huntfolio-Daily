package app.assistant.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.assistant.R
import app.assistant.ui.designsystem.CredPillTabs
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.enterAnimated
import app.assistant.ui.designsystem.pressScale

/** A tab that holds two or three related screens behind one segmented control. */
@Composable
private fun SegmentedHost(labels: List<String>, action: (@Composable () -> Unit)? = null, content: @Composable (Int) -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().consoleGround().statusBarsPadding()) {
        CredPillTabs(labels, index, onSelect = { index = it }, modifier = Modifier.fillMaxWidth())
        if (action != null) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { action() }
        }
        AnimatedContent(index, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "segment") { i ->
            Box(Modifier.fillMaxSize()) { content(i) }
        }
    }
}

/** Plan: goals and their milestones, and the task list, in one tab. */
@Composable
fun PlanHost(onOpenWeek: () -> Unit = {}) {
    SegmentedHost(
        listOf(stringResource(R.string.nav_goals), stringResource(R.string.nav_tasks), stringResource(R.string.habits_tab)),
        action = { app.assistant.ui.designsystem.PillButton(stringResource(R.string.week_button), onClick = onOpenWeek) },
    ) { i ->
        when (i) {
            0 -> app.assistant.ui.goals.GoalsScreen()
            1 -> app.assistant.ui.tasks.TasksScreen()
            else -> app.assistant.ui.life.HabitsScreen()
        }
    }
}

/** Inbox: smart reminders and the mail that needs action, in one tab. */
@Composable
fun InboxHost(onCreateTask: (String) -> Unit, onCreateBill: (String) -> Unit, onOpenVault: () -> Unit = {}, onOpen: (String) -> Unit = {}) {
    SegmentedHost(
        listOf(
            stringResource(R.string.reminders_title),
            stringResource(R.string.dates_tab),
            stringResource(R.string.waiting_tab),
            stringResource(R.string.mail_title),
        ),
    ) { i ->
        when (i) {
            0 -> app.assistant.ui.reminders.RemindersScreen(onBack = null)
            1 -> app.assistant.ui.life.DatesScreen()
            2 -> app.assistant.ui.life.WaitingScreen()
            else -> app.assistant.ui.mail.MailScreen(onBack = null, onCreateTask = onCreateTask, onCreateBill = onCreateBill)
        }
    }
}

/** More: every screen that is not Create, Study or Today, as one plain grouped list. */
@Composable
fun MoreScreen(onOpen: (String) -> Unit) {
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize().consoleGround(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 32.dp),
    ) {
        item {
            androidx.compose.material3.Text(
                stringResource(R.string.more_title),
                style = androidx.compose.material3.MaterialTheme.typography.displaySmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 8.dp).enterAnimated(0),
            )
        }
        MORE_GROUPS.forEach { (caption, rows) ->
            item(key = "g-$caption") {
                app.assistant.ui.designsystem.Caption(stringResource(caption), Modifier.padding(top = 20.dp, bottom = 4.dp))
            }
            rows.filter { (_, route) -> route != Routes.MONEY || app.assistant.app.FeatureFlags.MONEY }.forEach { (label, route) ->
                item(key = route) { MoreRow(stringResource(label)) { onOpen(route) } }
            }
        }
    }
}

@Composable
private fun MoreRow(label: String, onClick: () -> Unit) {
    val interaction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).pressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick,
            )
            .padding(vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Text(
            label,
            style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
            color = scheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.Text("›", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
    }
}

/** More, grouped the way people look for things: plans, money, life, documents. */
private val MORE_GROUPS = listOf(
    R.string.more_group_plan to listOf(
        R.string.more_plan to Routes.PLAN,
        R.string.more_week to Routes.WEEK_PLAN,
        R.string.timetable_button to Routes.TIMETABLE,
        R.string.pomo_button to "pomodoro",
        R.string.week_report_button to Routes.WEEK_REPORT,
    ),
    R.string.more_group_money to listOf(
        R.string.nav_money to Routes.MONEY,
        R.string.owed_button to Routes.OWED,
        R.string.split_button to Routes.SPLIT,
        R.string.renew_button to "renewals",
        R.string.tax_button to Routes.TAX,
    ),
    R.string.more_group_life to listOf(
        R.string.nav_inbox to Routes.INBOX,
        R.string.notes_button to Routes.NOTES,
        R.string.lists_button to Routes.LISTS,
        R.string.journal_button to Routes.JOURNAL,
        R.string.people_button to Routes.PEOPLE,
        R.string.read_button to "readlater",
        R.string.trips_button to Routes.TRIPS,
        R.string.orders_button to Routes.ORDERS,
        R.string.vehicle_button to Routes.VEHICLES,
    ),
    R.string.more_group_safe to listOf(
        R.string.vault_button to Routes.VAULT,
        R.string.sos_button to Routes.EMERGENCY,
        R.string.find_button_short to "findtasks",
        R.string.settings_title to Routes.SETTINGS,
    ),
)
