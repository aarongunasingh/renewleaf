package com.bignumbersclone

import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.bignumbersclone.data.Account
import com.bignumbersclone.data.AppDatabase
import com.bignumbersclone.data.Subscription
import com.bignumbersclone.data.Transaction
import com.bignumbersclone.data.sampleData
import com.bignumbersclone.notify.Reminders
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val app get() = ApplicationProvider.getApplicationContext<App>()
private val christmasEve: LocalDate = LocalDate.of(2026, 12, 24)


@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StorageTest {
    /** The database is one per process, and Robolectric keeps the process between tests. */
    @After fun forgetDatabase() = AppDatabase::class.java.getDeclaredField("instance").run { isAccessible = true; set(null, null) }

    @Test fun `removing sample data keeps what the user added`() = runBlocking {
        val dao = app.dao
        dao.loadSample(sampleData(christmasEve))
        dao.save(Subscription(name = "Mine", amountCents = 500, anchor = christmasEve))
        dao.save(Transaction(merchant = "Mine too", amountCents = 700, date = christmasEve))
        dao.clear(all = false)
        assertEquals(listOf("Mine"), dao.subscriptionsNow().map { it.name })
        assertEquals(listOf("Mine too"), dao.transactionsNow().map { it.merchant })
        assertEquals(emptyList<Account>(), dao.accounts().first())
    }

    @Test fun `deleting an account removes its transactions only`() = runBlocking {
        val dao = app.dao
        val a = dao.save(Account(name = "A")); val b = dao.save(Account(name = "B"))
        dao.save(Transaction(merchant = "in A", amountCents = 1, date = christmasEve, accountId = a))
        dao.save(Transaction(merchant = "in B", amountCents = 1, date = christmasEve, accountId = b))
        dao.save(Transaction(merchant = "cash", amountCents = 1, date = christmasEve))
        dao.deleteAccount(a)
        assertEquals(setOf("in B", "cash"), dao.transactionsNow().map { it.merchant }.toSet())
    }

    @Test fun `importing the same file twice adds nothing the second time`() = runBlocking {
        val file = Uri.parse("content://test/bank.csv")
        val csv = "Date,Description,Amount\n2026-12-01,NETFLIX.COM,-15.49\n2026-12-02,TRADER JOE'S,-42.10\n"
        val model = MainViewModel(app)
        val said = (1..2).map {
            shadowOf(app.contentResolver).registerInputStream(file, csv.byteInputStream())
            model.import(file, null)
            message(model)
        }
        assertEquals(listOf("Added 2 transactions.", "Already imported. Nothing new in this file."), said)
        assertEquals(2, app.dao.transactionsNow().size)
    }

    @Test fun `data that cannot be opened is reported, kept, and can be tried again`() {
        // A file from a newer version of the app: Room refuses it, and must not wipe it.
        val file = app.getDatabasePath("bignumbers.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { it.version = 99 }
        val model = MainViewModel(app)
        awaitData(model) { it == Data.Failed }
        assertEquals(99, SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version })
        SQLiteDatabase.deleteDatabase(file)
        model.retry()
        awaitData(model) { it is Data.Ready }
    }

    private fun awaitData(model: MainViewModel, want: (Data) -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!want(model.data.value) && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
        assertTrue("was ${model.data.value}", want(model.data.value))
    }

    @Test fun `reminders missing after moving phones are scheduled again`() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
        fun jobs() = WorkManager.getInstance(app).getWorkInfosForUniqueWork(Reminders.WORK).get().count { !it.state.isFinished }
        Reminders.restore(app, on = false); assertEquals(0, jobs())
        Reminders.restore(app, on = true); assertEquals(1, jobs())
        Reminders.schedule(app, on = false); assertEquals(0, jobs())
    }

    private fun message(model: MainViewModel): String {
        var text: String? = null
        val end = System.currentTimeMillis() + 10_000
        while (text == null && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            text = runBlocking { withTimeoutOrNull(50) { model.messages.first() } }
        }
        return text ?: "no message"
    }
}

/** Drives the real activity the way a person would. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    @get:Rule val ui = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null

    @After fun close() { scenario?.close() } // every test starts from its own seed

    private fun open(seed: String, waitFor: String) {
        scenario = ActivityScenario.launch(Intent(app, MainActivity::class.java).putExtra("today", christmasEve.toString()).putExtra("seed", seed))
        await(hasText(waitFor))
    }

    private fun await(m: SemanticsMatcher) = ui.waitUntil(15_000) { ui.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `add a subscription, with the form explaining what is missing`() {
        open("empty", "No subscriptions yet")
        ui.onNodeWithText("Add a subscription").performClick()
        ui.onNodeWithText("Add subscription").performScrollTo().performClick()
        ui.onNodeWithText("Enter a name.").assertExists()
        ui.onNodeWithText("Enter a price, like 9.99.").assertExists()
        ui.onNodeWithContentDescription("Name").performTextInput("Netflix")
        ui.onNodeWithContentDescription("Price").performTextInput("15.49")
        ui.onNodeWithText("Add subscription").performScrollTo().performClick()
        await(hasText("$15.49", substring = true)) // the row in the list; the form shows no currency sign in its text
        val saved = saved().single()
        assertEquals(listOf("Netflix", "netflix", 1549L, christmasEve), listOf(saved.name, saved.brand, saved.amountCents, saved.anchor))
    }

    @Test fun `turning the page shows the next month's total and Today comes back`() {
        open("video", "Remaining this month")
        ui.onNodeWithContentDescription("$31.98").assertIsDisplayed()
        ui.onNodeWithContentDescription("Next month").performClick()
        await(hasText("Due in January"))
        ui.onNodeWithContentDescription("$78.96").assertIsDisplayed()
        ui.onNodeWithText("Today").performClick()
        await(hasText("Remaining this month"))
        ui.onNodeWithContentDescription("$31.98").assertIsDisplayed()
    }

    @Test fun `quick taps end on the month that was asked for`() {
        open("video", "Remaining this month")
        ui.mainClock.autoAdvance = false
        repeat(3) { ui.onNodeWithContentDescription("Next month").performClick(); ui.mainClock.advanceTimeBy(120) }
        ui.onNodeWithContentDescription("Previous month").performClick()
        ui.mainClock.autoAdvance = true
        await(hasText("Due in February"))
    }

    @Test fun `every control has a name and a comfortable size`() {
        open("video", "Remaining this month")
        checkControls("Subscriptions")
        ui.onNodeWithContentDescription("Spending").performClick(); ui.waitForIdle(); checkControls("Spending")
        ui.onNodeWithContentDescription("Settings").performClick(); ui.waitForIdle(); checkControls("Settings")
    }

    /** Asks the screen's own model: the lifecycle library caches the first test's application, so `app` can be a different one. */
    private fun saved(): List<Subscription> {
        lateinit var data: Data
        scenario!!.onActivity { data = ViewModelProvider(it)[MainViewModel::class.java].data.value }
        return (data as Data.Ready).subscriptions
    }

    private fun checkControls(screen: String) {
        val clickable = SemanticsMatcher("clickable") { it.config.contains(SemanticsActions.OnClick) }
        val nodes = ui.onAllNodes(clickable).fetchSemanticsNodes()
        assertTrue("$screen has controls", nodes.size > 2)
        val bad = nodes.mapNotNull { n ->
            val name = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() + n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text } +
                n.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
            val d = n.layoutInfo.density.density
            // Bounds are cut off at the edge of the screen, so rows that are scrolled away count with their full size.
            val w = maxOf(n.touchBoundsInRoot.width, n.size.width.toFloat()) / d; val h = maxOf(n.touchBoundsInRoot.height, n.size.height.toFloat()) / d
            if (name.isBlank() || w < 43.5f || h < 43.5f) "'$name' ${w.toInt()}x${h.toInt()}dp" else null
        }
        assertEquals("$screen: unnamed or small controls", emptyList<String>(), bad)
    }

    /**
     * Compares screens with the approved pictures in src/test/screens.
     * After an intended change, delete the picture and run again to record a new one.
     */
    @Test fun `screens look as approved`() {
        open("video", "Remaining this month"); ui.waitForIdle(); compare("subscriptions")
        ui.onNodeWithContentDescription("Next month").performClick(); await(hasText("Due in January")); ui.waitForIdle(); compare("january")
        ui.onNodeWithContentDescription("Spending").performClick(); ui.waitForIdle(); compare("spending")
    }

    @Test fun `a small phone with the largest text looks as approved`() {
        RuntimeEnvironment.setQualifiers("w320dp-h568dp-xhdpi"); RuntimeEnvironment.setFontScale(2f)
        open("video", "Remaining this month"); ui.waitForIdle(); compare("small-large-text")
    }

    @Test fun `dark theme looks as approved`() {
        RuntimeEnvironment.setQualifiers("+night")
        open("video", "Remaining this month"); ui.waitForIdle(); compare("dark")
    }

    private fun compare(name: String) {
        lateinit var now: Bitmap
        scenario!!.onActivity { a -> val v = a.window.decorView; now = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(now)) }
        val file = File("src/test/screens/$name.png")
        if (!file.exists()) { file.parentFile!!.mkdirs(); file.outputStream().use { now.compress(Bitmap.CompressFormat.PNG, 100, it) }; return }
        val was = BitmapFactory.decodeFile(file.path)
        assertEquals("$name size", was.width to was.height, now.width to now.height)
        val a = IntArray(now.width * now.height).also { now.getPixels(it, 0, now.width, 0, 0, now.width, now.height) }
        val b = IntArray(a.size).also { was.getPixels(it, 0, now.width, 0, 0, now.width, now.height) }
        val off = a.indices.count { i -> (0..16 step 8).any { s -> abs((a[i] shr s and 255) - (b[i] shr s and 255)) > 24 } }
        if (off > a.size / 500) {
            File("build/screens").mkdirs(); File("build/screens/$name.png").outputStream().use { now.compress(Bitmap.CompressFormat.PNG, 100, it) }
            throw AssertionError("$name differs in $off of ${a.size} pixels. See build/screens/$name.png")
        }
    }
}
