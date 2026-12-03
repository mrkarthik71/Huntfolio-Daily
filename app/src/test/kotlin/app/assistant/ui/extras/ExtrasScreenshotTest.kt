package app.assistant.ui.extras

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.assistant.domain.engine.reading.ReadItem
import app.assistant.domain.engine.tax.TaxEntry
import app.assistant.domain.engine.tax.TaxSection
import app.assistant.domain.model.Paise
import app.assistant.domain.port.NotificationScheduling
import app.assistant.domain.port.PaperStore
import app.assistant.testing.FakeSettingsStore
import app.assistant.testing.FakeTimeSource
import app.assistant.ui.designsystem.AssistantTheme
import app.assistant.ui.life.NotifySwitch
import app.assistant.ui.permission.PermissionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** Screenshots of the tax helper and read-later list with synthetic data, written to app/build/screenshots/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-night-xhdpi")
class ExtrasScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val time = FakeTimeSource(Instant.parse("2026-12-03T03:30:00Z"))
    private val today = LocalDate.of(2026, 12, 3)
    private val outDir = File(System.getProperty("user.dir") ?: ".", "build/screenshots").apply { mkdirs() }

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { AssistantTheme { content() } }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Interfaces the screens never call while only being drawn. */
    private inline fun <reified T> unused(): T =
        java.lang.reflect.Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> error("not used") } as T

    private val notify = NotifySwitch(FakeSettingsStore(), unused<PermissionManager>(), unused<NotificationScheduling>())

    private class Paper(tax: List<TaxEntry>, read: List<ReadItem>) : PaperStore {
        private val t = MutableStateFlow(tax)
        private val r = MutableStateFlow(read)
        override fun taxEntries(): Flow<List<TaxEntry>> = t
        override suspend fun saveTax(e: TaxEntry): Long = 0
        override suspend fun deleteTax(id: Long) = Unit
        override fun readItems(): Flow<List<ReadItem>> = r
        override suspend fun saveRead(item: ReadItem): Long = 0
        override suspend fun setRead(id: Long, on: LocalDate?) = Unit
        override suspend fun deleteRead(id: Long) = Unit
    }

    @Test
    fun tax() {
        val store = Paper(
            listOf(
                TaxEntry(1, 2026, TaxSection.C80, "PPF", Paise(90_000_00), today.minusMonths(5)),
                TaxEntry(2, 2026, TaxSection.C80, "ELSS fund", Paise(30_000_00), today.minusMonths(2)),
                TaxEntry(3, 2026, TaxSection.D80_SELF, "Family health policy", Paise(18_500_00), today.minusMonths(7)),
                TaxEntry(4, 2026, TaxSection.CCD1B, "NPS tier 1", Paise(50_000_00), today.minusMonths(1)),
            ),
            emptyList(),
        )
        val vm = TaxViewModel(store, time, notify)
        capture("40-tax") { TaxScreen(onBack = {}, viewModel = vm) }
    }

    @Test
    fun readLater() {
        val store = Paper(
            emptyList(),
            listOf(
                ReadItem(1, "https://example.com/compound-interest", "How compound interest works", today.minusDays(1), null, ""),
                ReadItem(2, "https://www.example.org/upsc/polity-notes", "Polity notes for prelims", today.minusDays(9), null, ""),
                ReadItem(3, "https://example.net/a", "example.net", today.minusDays(3), today, ""),
            ),
        )
        val vm = ReadLaterViewModel(store, time)
        capture("41-read-later") { ReadLaterScreen(onBack = {}, viewModel = vm) }
    }
}
