package app.assistant.ui.create

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.assistant.R
import app.assistant.domain.engine.create.ScriptRules
import app.assistant.domain.engine.create.SectionKind
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.PillButton

/**
 * The teleprompter: the script in large type, scrolling at speaking pace. The screen stays on while
 * it is open. Captions are left out; they are not spoken.
 */
@Composable
fun PrompterScreen(onBack: () -> Unit, viewModel: ScriptViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val p = draft ?: return
    val spoken = p.sections.filter { it.kind != SectionKind.CAPTION && it.text.isNotBlank() }
    var playing by rememberSaveable { mutableStateOf(false) }
    var wpm by rememberSaveable { mutableIntStateOf(ScriptRules.WORDS_PER_MINUTE) }
    var size by rememberSaveable { mutableIntStateOf(DEFAULT_SP) }
    val scroll = rememberScrollState()
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(playing, wpm, size, scroll.maxValue) {
        if (!playing || scroll.maxValue == 0) return@LaunchedEffect
        val total = ScriptRules.seconds(spoken, wpm) * MS
        val left = (scroll.maxValue - scroll.value).toFloat() / scroll.maxValue
        if (left <= 0f) {
            playing = false
            return@LaunchedEffect
        }
        scroll.animateScrollTo(scroll.maxValue, tween((total * left).toInt().coerceAtLeast(1), easing = LinearEasing))
        playing = false
    }
    Box(Modifier.fillMaxSize().background(AssistantColors.Ground)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(SCREEN_PAD.dp))
            spoken.forEach { s ->
                Text(s.text.trim(), fontSize = size.sp, lineHeight = (size * LINE).sp, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(28.dp))
            }
            Spacer(Modifier.height(SCREEN_PAD.dp))
        }
        Row(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(AssistantColors.Ground.copy(alpha = BAR_ALPHA)).navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeyButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = onBack)
            Caption(stringResource(R.string.create_wpm, wpm), Modifier.weight(1f))
            PillButton("−", {
                wpm = (wpm - WPM_STEP).coerceAtLeast(WPM_MIN)
            }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
            PillButton("+", {
                wpm = (wpm + WPM_STEP).coerceAtMost(WPM_MAX)
            }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
            PillButton("A", {
                size = if (size >=
                    SP_MAX
                ) {
                    SP_MIN
                } else {
                    size + SP_STEP
                }
            }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
            PillButton(
                stringResource(if (playing) R.string.create_pause else R.string.create_play),
                { playing = !playing },
                container = AssistantColors.Signal,
                content = AssistantColors.Ground,
            )
        }
    }
}

private const val DEFAULT_SP = 34
private const val SP_MIN = 26
private const val SP_MAX = 50
private const val SP_STEP = 6
private const val LINE = 1.3f
private const val WPM_MIN = 90
private const val WPM_MAX = 220
private const val WPM_STEP = 10
private const val MS = 1_000
private const val SCREEN_PAD = 240
private const val BAR_ALPHA = 0.92f
