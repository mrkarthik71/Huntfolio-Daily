package app.assistant.ui.designsystem

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** The Create screens, captured beside the others in app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-night-xhdpi")
class CreateScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today: LocalDate = LocalDate.of(2026, 11, 3)
    private val outDir = File(System.getProperty("user.dir") ?: ".", "build/screenshots").apply { mkdirs() }

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { AssistantTheme { content() } }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Shell(selected: String, content: @Composable () -> Unit) {
        val items = listOf(
            CredBarItem("create", "Create", ApexIcons.Create, ApexIcons.Create),
            CredBarItem("study", "Study", ApexIcons.Study, ApexIcons.Study),
            CredBarItem("today", "Today", ApexIcons.Today, ApexIcons.Today),
            CredBarItem("more", "More", ApexIcons.More, ApexIcons.More),
        )
        Scaffold(
            containerColor = AssistantColors.Ground,
            bottomBar = { CredBottomBar(items, selected, onSelect = {}, center = { SignalButton(ApexIcons.Mic, "Ask Apex", onClick = {}) }) },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) { content() }
        }
    }

    private fun createPieces(): List<app.assistant.domain.engine.create.ContentPiece> {
        val at = java.time.Instant.parse("2026-12-29T03:00:00Z")
        fun piece(
            id: Long,
            title: String,
            stage: app.assistant.domain.engine.create.ContentStage,
            fmt: app.assistant.domain.engine.create.ContentFormat,
            on: java.time.LocalDate?,
        ) = app.assistant.domain.engine.create.ContentPiece(
            id, title, fmt, stage, app.assistant.domain.engine.create.Platform.INSTAGRAM,
            if (stage == app.assistant.domain.engine.create.ContentStage.IDEA) null else app.assistant.domain.engine.create.Framework.QUESTION_LADDER,
            emptyList(), "", on,
            if (stage ==
                app.assistant.domain.engine.create.ContentStage.POSTED
            ) {
                on
            } else {
                null
            },
            createdAt = at.minusSeconds(id * 60), updatedAt = at,
        )
        return listOf(
            piece(
                1,
                "Why toppers revise backwards",
                app.assistant.domain.engine.create.ContentStage.EDITED,
                app.assistant.domain.engine.create.ContentFormat.REEL,
                today,
            ),
            piece(
                2,
                "3 mistakes in Polity MCQs",
                app.assistant.domain.engine.create.ContentStage.SCRIPT,
                app.assistant.domain.engine.create.ContentFormat.EXAM,
                today.plusDays(2),
            ),
            piece(
                3,
                "Budget 2027 in 60 seconds",
                app.assistant.domain.engine.create.ContentStage.IDEA,
                app.assistant.domain.engine.create.ContentFormat.REEL,
                null,
            ),
            piece(
                4,
                "Morning routine for exam days",
                app.assistant.domain.engine.create.ContentStage.IDEA,
                app.assistant.domain.engine.create.ContentFormat.REEL,
                null,
            ),
            piece(
                5,
                "5 slides on spaced repetition",
                app.assistant.domain.engine.create.ContentStage.IDEA,
                app.assistant.domain.engine.create.ContentFormat.CAROUSEL,
                null,
            ),
            piece(
                6,
                "How I plan a week of study",
                app.assistant.domain.engine.create.ContentStage.POSTED,
                app.assistant.domain.engine.create.ContentFormat.REEL,
                today.minusDays(1),
            ),
        )
    }

    @Test
    fun createHome() {
        val pieces = createPieces()
        val ui = app.assistant.ui.create.CreateUi(
            today,
            pieces,
            app.assistant.domain.engine.create.ContentPlan.week(pieces, today, 3),
            app.assistant.ui.create.StudyTopic(1, "Indian Polity"),
            loaded = true,
        )
        capture("16-create") { Shell("create") { app.assistant.ui.create.CreateContent(ui, app.assistant.ui.create.CreateActions(onVoice = {})) } }
    }

    @Test
    fun createScript() {
        val ladder = app.assistant.domain.engine.create.Framework.QUESTION_LADDER
        val texts = listOf(
            "Revision order",
            "You have been revising in the wrong order.",
            "So where should you start?",
            "With the chapter you studied last, while it is still half fresh.",
            "",
            "",
            "",
        )
        val p = createPieces()[1].copy(
            format = app.assistant.domain.engine.create.ContentFormat.REEL,
            framework = ladder,
            sections = ladder.parts.mapIndexed { i, k -> app.assistant.domain.engine.create.ScriptSection(k, texts[i]) },
        )
        capture("17-create-script") { app.assistant.ui.create.ScriptContent(p, today, emptyList(), app.assistant.ui.create.ScriptActions()) }
    }

    @Test
    fun createPickFramework() {
        val p = createPieces()[2]
        capture("18-create-frameworks") { app.assistant.ui.create.ScriptContent(p, today, emptyList(), app.assistant.ui.create.ScriptActions()) }
    }

    @Test
    fun moreList() {
        capture("19-more") { Shell("more") { app.assistant.ui.navigation.MoreScreen(onOpen = {}) } }
    }
}
