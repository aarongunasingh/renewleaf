package io.github.aarongunasingh.renewleaf

import android.app.Activity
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
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import io.github.aarongunasingh.renewleaf.data.Account
import io.github.aarongunasingh.renewleaf.data.AppDatabase
import io.github.aarongunasingh.renewleaf.data.Cadence
import io.github.aarongunasingh.renewleaf.data.Subscription
import io.github.aarongunasingh.renewleaf.data.Transaction
import io.github.aarongunasingh.renewleaf.data.sampleData
import io.github.aarongunasingh.renewleaf.notify.Reminders
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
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

    @Test fun `a sample account the user has put rows in is kept`() = runBlocking {
        val dao = app.dao
        dao.loadSample(sampleData(christmasEve))
        val used = dao.accounts().first().first()
        dao.save(Transaction(merchant = "Mine", amountCents = 700, date = christmasEve, accountId = used.id))
        dao.clear(all = false)
        assertEquals(listOf(used.copy(sample = false)), dao.accounts().first())
        assertEquals(used.id, dao.transactionsNow().single().accountId)
    }

    @Test fun `editing a sample account makes it the user's own`() = runBlocking {
        val dao = app.dao
        dao.loadSample(sampleData(christmasEve))
        val model = MainViewModel(app)
        model.save(dao.accounts().first().first().copy(name = "My card"))
        assertEquals("My card", withTimeout(10_000) { dao.accounts().first { all -> all.any { it.name == "My card" } } }.single { !it.sample }.name)
    }

    @Test fun `importing the same file twice adds nothing, and a deleted row stays deleted`() = runBlocking {
        val file = Uri.parse("content://test/bank.csv")
        val csv = "Date,Description,Amount\n2026-12-01,NETFLIX.COM,-15.49\n2026-12-02,TRADER JOE'S,-42.10\n"
        val model = MainViewModel(app)
        suspend fun import(): String {
            shadowOf(app.contentResolver).registerInputStream(file, csv.byteInputStream())
            model.read(file, null)
            awaitThat("the file is read") { model.found.value != null }
            model.import(model.found.value!!); model.found.value = null
            return message(model)
        }
        assertEquals("nothing is saved before the user agrees", 0, app.dao.transactionsNow().size)
        assertEquals("Added 2 transactions.", import())
        assertEquals("Already imported. Nothing new in this file.", import())
        app.dao.deleteTransaction(app.dao.transactionsNow().first { it.merchant == "TRADER JOE'S" }.id)
        assertEquals("Already imported. Nothing new in this file.", import())
        assertEquals(listOf("NETFLIX.COM"), app.dao.transactionsNow().map { it.merchant })
    }

    @Test fun `data from the first version of the database is kept`() = runBlocking {
        val file = app.getDatabasePath("renewleaf.db").apply { parentFile!!.mkdirs() }
        val schema = JSONObject(File("schemas/io.github.aarongunasingh.renewleaf.data.AppDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) tables.getJSONObject(i).run {
                db.execSQL(getString("createSql").replace("\${TABLE_NAME}", getString("tableName")))
                val indices = optJSONArray("indices")
                for (k in 0 until (indices?.length() ?: 0)) db.execSQL(indices!!.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO subscriptions (name, amountCents, cadence, anchor, hidden, sample) VALUES ('Netflix', 1549, 'MONTHLY', ${christmasEve.toEpochDay()}, 0, 0)")
            db.version = 1
        }
        assertEquals(listOf("Netflix" to christmasEve), app.dao.subscriptionsNow().map { it.name to it.anchor })
        assertEquals(emptyList<String>(), app.dao.deletedImports())
    }

    @Test fun `data that cannot be opened is reported, kept, and can be tried again`() {
        // A file from a newer version of the app: Room refuses it, and must not wipe it.
        val file = app.getDatabasePath("renewleaf.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { it.version = 99 }
        val model = MainViewModel(app)
        awaitThat("the failure is reported") { model.data.value == Data.Failed }
        assertEquals(99, SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version })
        SQLiteDatabase.deleteDatabase(file)
        model.retry()
        awaitThat("the data opens") { model.data.value is Data.Ready }
    }

    private fun awaitThat(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!done() && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
        assertTrue(what, done())
    }

    @Test fun `reminders missing after moving phones are scheduled again`() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
        fun jobs() = WorkManager.getInstance(app).getWorkInfosForUniqueWork(Reminders.WORK).get().count { !it.state.isFinished }
        Reminders.restore(app, on = false); assertEquals(0, jobs())
        Reminders.restore(app, on = true); assertEquals(1, jobs())
        Reminders.schedule(app, on = false); assertEquals(0, jobs())
    }

    @Test fun `every reminder is aimed at nine in the morning`() {
        assertEquals(LocalDateTime.of(2026, 12, 24, 9, 0), Reminders.nextNine(LocalDateTime.of(2026, 12, 24, 8, 59)))
        assertEquals(LocalDateTime.of(2026, 12, 25, 9, 0), Reminders.nextNine(LocalDateTime.of(2026, 12, 24, 9, 0)))
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
        Reminders.schedule(app, on = true)
        val job = WorkManager.getInstance(app).getWorkInfosForUniqueWork(Reminders.WORK).get().single { !it.state.isFinished }
        assertEquals(LocalTime.of(9, 0), Instant.ofEpochMilli(job.nextScheduleTimeMillis).atZone(ZoneId.systemDefault()).toLocalTime())
        Reminders.schedule(app, on = false)
    }

    @Test fun `with the app locked a reminder names no service and no price`() {
        val plans = listOf(Subscription(name = "Netflix", amountCents = 1999, anchor = christmasEve), Subscription(name = "Gym", amountCents = 3999, anchor = christmasEve))
        val eve = christmasEve.minusDays(1)
        assertEquals("2 subscriptions renew tomorrow" to "Gym, Netflix. $59.98 in total.", Reminders.message(plans, eve.atTime(9, 0), "$", locked = false))
        val (title, text) = Reminders.message(plans, eve.atTime(9, 0), "$", locked = true)!!
        assertEquals("2 subscriptions renew tomorrow", title)
        for (secret in listOf("Netflix", "Gym", "$")) assertTrue(secret, secret !in title + text)
        assertEquals(null, Reminders.message(plans, christmasEve.atTime(9, 0), "$", locked = false))
        assertEquals("too early, the next run is at nine", null, Reminders.message(plans, eve.atTime(7, 30), "$", locked = false))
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
        runBlocking { AppDatabase.get(app).dao().clear(all = true) } // the database outlives each test
        scenario = ActivityScenario.launch(Intent(app, MainActivity::class.java).putExtra("today", christmasEve.toString()).putExtra("seed", seed))
        await(hasText(waitFor))
        // The screen's headings are already there while the sample is still being saved.
        if (seed == "video") ui.waitUntil(15_000) { ready().run { subscriptions.isNotEmpty() && transactions.isNotEmpty() } }
    }

    private fun await(m: SemanticsMatcher) = ui.waitUntil(15_000) { ui.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `add a subscription, with the form explaining what is missing`() {
        open("empty", "No subscriptions yet")
        ui.onNodeWithText("Add a subscription").performClick()
        ui.onNodeWithText("Add subscription").performScrollTo().performClick()
        ui.onNodeWithText("Name").assert(says("Enter a name."))
        ui.onNodeWithText("Price").assert(says("Enter a price, like 9.99."))
        ui.onNodeWithText("Name").performTextInput("Netflix")
        ui.onNodeWithText("Price").performTextInput("15.49")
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

    private fun says(error: String) = SemanticsMatcher.expectValue(SemanticsProperties.Error, error)
    private fun holds(text: String) = SemanticsMatcher("holds $text") { it.config.getOrNull(SemanticsProperties.EditableText)?.text == text }
    private fun model(use: (MainViewModel) -> Unit) = scenario!!.onActivity { use(ViewModelProvider(it)[MainViewModel::class.java]) }

    /** The phone's own unlock prompt is held back, so the lock screen stays up. This phone has no PIN, so the Unlock button then opens the app at once. */
    private fun leaveAndComeBackLocked() {
        fun prompt(held: Boolean) = scenario!!.onActivity { MainActivity::class.java.getDeclaredField("asking").run { isAccessible = true; setBoolean(it, held) } }
        model { m -> m.update { it.copy(appLock = true) } }
        prompt(held = true)
        scenario!!.moveToState(Lifecycle.State.CREATED)
        scenario!!.moveToState(Lifecycle.State.RESUMED)
        await(hasText("Renewleaf is locked"))
        prompt(held = false)
    }

    @Test fun `a half-filled form survives the app lock and a restart of the screen`() {
        open("video", "Remaining this month")
        ui.onNodeWithContentDescription("Next month").performClick(); await(hasText("Due in January"))
        ui.onNodeWithContentDescription("Add subscription").performClick()
        ui.onNodeWithText("Name").performTextInput("Half done")
        leaveAndComeBackLocked()
        assertTrue("nothing shows behind the lock", ui.onAllNodes(hasText("Name")).fetchSemanticsNodes().isEmpty())
        ui.onNodeWithText("Unlock").performClick()
        await(holds("Half done"))
        scenario!!.recreate()
        await(holds("Half done"))
        ui.onNodeWithContentDescription("Close").performClick()
        await(hasText("Due in January"))
    }

    @Test fun `a bank file chosen while the app locks itself is still read`() {
        open("empty", "No subscriptions yet")
        ui.onNodeWithContentDescription("Spending").performClick()
        ui.onNodeWithText("Import from a bank file").performClick()
        ui.onNodeWithText("Choose a CSV file").performScrollTo().performClick(); ui.waitForIdle()
        val file = Uri.parse("content://test/bank.csv")
        lateinit var picker: Intent
        scenario!!.onActivity { a ->
            shadowOf(a.contentResolver).registerInputStream(file, "Date,Description,Amount\n2026-12-20,Cafe,-4.50\n2026-12-21,Salary,3000\n".byteInputStream())
            picker = shadowOf(a).nextStartedActivityForResult.intent
        }
        leaveAndComeBackLocked()
        scenario!!.onActivity { shadowOf(it).receiveResult(picker, Activity.RESULT_OK, Intent().setData(file)) }
        ui.onNodeWithText("Unlock").performClick()
        await(hasText("Add 1 transaction?"))
        ui.onNodeWithText("The largest is Cafe at $4.50.", substring = true).assertExists()
        ui.onNodeWithText("1 row of money coming in is left out.", substring = true).assertExists()
        ui.onNodeWithText("Add").performClick()
        await(SemanticsMatcher("Month, $5") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { "Month, $4.50" in it } })
    }

    @Test fun `the calendar moves on with the date, unless another month was chosen`() {
        open("video", "Remaining this month")
        model { it.pinToday(LocalDate.of(2027, 1, 2)) }
        await(hasText("January")); await(hasText("Remaining this month"))
        ui.onNodeWithContentDescription("Next month").performClick(); await(hasText("Due in February"))
        model { it.pinToday(LocalDate.of(2027, 2, 2)) }; await(hasText("Remaining this month"))
        ui.onNodeWithContentDescription("Next month").performClick(); await(hasText("Due in March"))
        model { it.pinToday(LocalDate.of(2027, 2, 3)) }; ui.waitForIdle()
        await(hasText("Due in March"))
    }

    @Test fun `a plan that began years ago opens on its next renewal`() {
        open("video", "Remaining this month")
        model { it.save(Subscription(name = "Domain", amountCents = 1200, cadence = Cadence.YEARLY, anchor = LocalDate.of(2023, 3, 5))) }
        ui.waitUntil(10_000) { saved().any { it.name == "Domain" } }
        model { it.pinToday(LocalDate.of(2027, 3, 1)) }
        await(hasText("Domain")); ui.onNodeWithText("Domain").performScrollTo().performClick()
        ui.onNodeWithText("Edit subscription").performScrollTo().performClick(); ui.waitForIdle()
        // Seen from a month in which nothing renews, saving goes to the next renewal and not to 2023.
        model { it.pinToday(LocalDate.of(2027, 4, 2)) }; ui.waitForIdle()
        ui.onNodeWithText("Save changes").performScrollTo().performClick()
        await(hasText("2028"))
    }

    @Test fun `a double tap opens one sheet`() {
        open("video", "Remaining this month")
        ui.mainClock.autoAdvance = false
        ui.onNodeWithContentDescription("Add subscription").run { performClick(); performClick() }
        ui.mainClock.autoAdvance = true
        await(hasText("First charge"))
        assertEquals(1, ui.onAllNodes(hasText("First charge")).fetchSemanticsNodes().size)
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

    @Test fun `forms and lists can be used with a screen reader`() {
        open("video", "Remaining this month")
        assertTrue("today is named on its date", ui.onAllNodes(hasContentDescription("December 24, today", substring = true)).fetchSemanticsNodes().isNotEmpty())
        ui.onNodeWithContentDescription("Add subscription").performClick(); ui.waitForIdle(); checkControls("Add Subscription")
        ui.onNodeWithText("Price").performTextInput("15.49")
        ui.onNodeWithText("Price").assert(holds("15.49")).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        ui.onNodeWithContentDescription("Close").performClick(); ui.waitForIdle()
        ui.onNodeWithContentDescription("Spending").performClick(); ui.waitForIdle()
        ui.onNode(hasContentDescription("Month, ", substring = true)).performClick(); ui.waitForIdle(); checkControls("Monthly Transactions")
        val row = ui.onAllNodes(hasText("Trader Joe's")).onFirst()
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed")).performClick()
        ui.waitForIdle(); row.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
        checkControls("Transaction actions")
    }

    /** Asks the screen's own model: the lifecycle library caches the first test's application, so `app` can be a different one. */
    private fun ready(): Data.Ready {
        lateinit var data: Data
        scenario!!.onActivity { data = ViewModelProvider(it)[MainViewModel::class.java].data.value }
        return data as Data.Ready
    }

    private fun saved() = ready().subscriptions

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
