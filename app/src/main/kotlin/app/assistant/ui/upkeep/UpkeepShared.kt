package app.assistant.ui.upkeep

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.assistant.R
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.enterAnimated

/** The shared frame of the upkeep screens: back key, caption, optional add key, title, then rows. */
@Composable
internal fun UpkeepFrame(caption: String, title: String, onBack: () -> Unit, onAdd: (() -> Unit)?, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().consoleGround(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KeyButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = onBack)
                Caption(caption, Modifier.padding(start = 14.dp).weight(1f), color = MaterialTheme.colorScheme.primary)
                if (onAdd != null) KeyButton(Icons.Filled.Add, stringResource(R.string.life_add), onClick = onAdd, tint = MaterialTheme.colorScheme.primary)
            }
        }
        item {
            Text(title, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.enterAnimated(0))
        }
        content()
    }
}

@Composable
internal fun EmptyText(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** "In 3 days", "Today", "2 days late". */
@Composable
internal fun daysText(days: Int): String = when {
    days < 0 -> stringResource(R.string.upkeep_days_late, -days)
    days == 0 -> stringResource(R.string.date_when_today)
    days == 1 -> stringResource(R.string.date_when_tomorrow)
    else -> stringResource(R.string.date_when_in_days, days)
}
