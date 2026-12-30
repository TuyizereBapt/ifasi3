package rw.ifasi3

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import java.time.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Real navigation and screens, with a new database for each check. */
@OptIn(ExperimentalTestApi::class)
class LiveScreensTest {
    @get:Rule val compose = createComposeRule()
    private var window by mutableStateOf<DpSize?>(null)
    private var scale by mutableStateOf(1f)
    private lateinit var db: IfasiDatabase

    @Before fun launch() {
        val app = ApplicationProvider.getApplicationContext<IfasiApp>()
        db = Room.inMemoryDatabaseBuilder(app, IfasiDatabase::class.java).build()
        compose.setContent {
            val model = viewModel<FieldModel> { FieldModel(db.records(), app::atlas) }
            val state by model.state.collectAsStateWithLifecycle()
            IfasiTheme {
                state?.let { ui ->
                    val size = window
                    if (size == null) Ifasi(ui, model)
                    else DeviceConfigurationOverride(
                        DeviceConfigurationOverride.ForcedSize(size) then DeviceConfigurationOverride.FontScale(scale)
                    ) { Ifasi(ui, model) }
                }
            }
        }
        awaitText("146 territories")
    }

    @After fun close() { db.close() }

    private fun awaitText(text: String) {
        compose.waitUntil(10000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(text).onFirst().assertIsDisplayed()
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private fun type(value: String) = compose.onNode(hasSetTextAction()).performTextInput(value)

    private fun awaitSameDayReturn(day: Long = LocalDate.now().toEpochDay()) {
        awaitText("Past assignments")
        awaitText("${date(day)}  –  ${date(day)}")
    }

    @Test fun assignFromPublisherPreselectsThemAndAllowsSharing() {
        val dao = db.records()
        val people = runBlocking {
            val other = dao.add(Publisher(name = "Already busy"))
            val first = dao.add(Publisher(name = "First person"))
            val second = dao.add(Publisher(name = "Second person"))
            val today = LocalDate.now().toEpochDay()
            dao.change(105, null, setOf(other), today, today + 30)
            setOf(first, second)
        }
        tap("Publishers")
        awaitText("First person")
        tap("First person")
        awaitText("No assignments yet")
        compose.onNodeWithText("Past assignments").assertDoesNotExist()
        tap("Assign territory")
        awaitText("Choose a territory")
        compose.onNode(hasSetTextAction() and hasText("Number or zone")).performTextInput("105")
        awaitText("No available territories match. Try another number or zone.")
        compose.onNode(hasSetTextAction() and hasText("105")).performTextReplacement("106")
        compose.onNode(hasText("106") and !hasSetTextAction()).performClick()
        awaitText("1 selected")
        compose.onNodeWithContentDescription("Remove First person").assertIsDisplayed()
        compose.onNode(hasText("Second person") and isToggleable()).performClick()
        awaitText("2 selected")
        tap("Confirm")
        awaitText("Release for all")
        compose.onNodeWithText("Past assignments").assertDoesNotExist()
        assertEquals(people, runBlocking { dao.history().first().single { it.area == 106 }.publishers.toSet() })
    }

    @Test fun filteringPastAssignmentsKeepsCurrentTerritoryAndCanReset() {
        val today = LocalDate.now()
        runBlocking {
            val dao = db.records()
            val person = dao.add(Publisher(name = "History filter"))
            val start = today.minusMonths(9).toEpochDay()
            dao.change(59, null, setOf(person), start, start + 90)
            dao.change(59, dao.history().first().single().id, null, start + 30, start + 30)
            dao.change(106, null, setOf(person), today.toEpochDay(), today.toEpochDay() + 90)
        }
        tap("Publishers")
        awaitText("History filter")
        tap("History filter")
        awaitText("Past assignments")
        tap("All time")
        tap("6 months")
        awaitText("No past assignments started in this period.")
        compose.onNodeWithContentDescription("Territory 59").assertDoesNotExist()
        awaitText("View territory")
        tap("Show all time")
        awaitText("All time")
        tap("All time")
        tap("1 year")
        awaitText("Bibare 3")
        compose.onNodeWithContentDescription("Territory 59").performClick()
        awaitText("Territory 59")
        action("Back to Publishers")
        awaitText("History filter")
    }

    @Test fun compactPublisherFieldsGrowAndKeepSaveReachable() {
        compose.runOnIdle {
            window = DpSize(320.dp, 568.dp)
            scale = 1.3f
        }
        tap("Publishers")
        action("Add publisher")
        val name = compose.onNodeWithTag("publisherName")
        val phone = compose.onNodeWithTag("publisherPhone")
        val notes = compose.onNodeWithTag("publisherOtherDetails")
        for (field in listOf(name, phone, notes)) field.assertHeightIsAtLeast(48.dp)
        fun detailsHeight() = notes.getUnclippedBoundsInRoot().let { it.bottom - it.top }
        val initialHeight = detailsHeight()
        name.performTextInput("Small screen")
        name.performImeAction()
        phone.assertIsFocused().performImeAction()
        notes.assertIsFocused()
        val lines = (1..7).joinToString("\n") { "Line $it" }
        notes.performTextInput(lines)
        assertTrue(detailsHeight() > initialHeight)
        compose.onNodeWithText("Save publisher").assertIsDisplayed().performClick()
        awaitText("Small screen  ·  " + lines.replace('\n', ' '))
        assertEquals(lines, runBlocking { db.records().people().first().single().otherDetails })
    }

    @Test fun newPublisherAppearsWithoutLeavingPublishers() {
        tap("Publishers")
        action("Add publisher")
        compose.onNodeWithText("Save publisher").assertIsNotEnabled()
        compose.onNodeWithTag("publisherName").performTextInput("Test publisher")
        compose.onNodeWithTag("publisherPhone").performTextInput("0780000001")
        val details = "Prefers mornings\nAvailable on Saturdays"
        compose.onNodeWithTag("publisherOtherDetails").performTextInput(details)
        tap("Save publisher")
        val row = "Test publisher  ·  Prefers mornings Available on Saturdays"
        awaitText(row)
        awaitText("1 available  ·  1 total")
        compose.onNodeWithText("0780000001").assertDoesNotExist()
        compose.onNodeWithText(details).assertDoesNotExist()
        tap(row)
        awaitText("0780000001")
        awaitText("Other details")
        val fullDetails = compose.onNode(hasText(details) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        assertTrue(fullDetails.getUnclippedBoundsInRoot().bottom <=
            compose.onNodeWithText("No assignments yet").getUnclippedBoundsInRoot().top)
        action("Edit publisher")
        compose.onNodeWithTag("publisherPhone").assertTextContains("0780000001").performTextClearance()
        compose.onNodeWithTag("publisherOtherDetails").assertTextContains(details).performTextClearance()
        compose.onNodeWithTag("publisherName").performTextReplacement("Renamed")
        tap("Save changes")
        awaitText("Renamed")
        val renamed = runBlocking { db.records().people().first().single() }
        assertNull(renamed.phone)
        assertNull(renamed.otherDetails)
        compose.onNodeWithText(details).assertDoesNotExist()
        compose.onNodeWithText(row).assertDoesNotExist()
        tap("Dashboard")
        awaitText("1 publisher available")
        compose.onNodeWithContentDescription("Appearance").assertDoesNotExist()
    }

    @Test fun addAnotherClearsAllPublisherFields() {
        tap("Publishers")
        action("Add publisher")
        compose.onNodeWithTag("publisherName").performTextInput("First")
        compose.onNodeWithTag("publisherPhone").performTextInput("0780000002")
        compose.onNodeWithTag("publisherOtherDetails").performTextInput("First only")
        tap("Add another after saving")
        tap("Save publisher")
        awaitText("1 available  ·  1 total")
        compose.onNodeWithTag("publisherPhone").assertTextContains("")
        compose.onNodeWithTag("publisherOtherDetails").assertTextContains("")
        tap("Add another after saving")
        enterName("Second")
        awaitText("2 available  ·  2 total")
        val people = runBlocking { db.records().people().first() }
        assertEquals(listOf("First", "Second"), people.map { it.name })
        assertNull(people.last().phone)
        assertEquals("First only", people.first().otherDetails)
        assertNull(people.last().otherDetails)
    }

    @Test fun publisherImportRechecksNamesAtSaveAndKeepsArchivedRecords() = runBlocking {
        val records = db.records()
        val archived = Publisher(name = "Former", archived = true, otherDetails = "Keep")
        records.add(archived)
        val csv = "Name,Phone number,Other details\nFORMER,,Changed\nAlice Keza,0780,New\nBosco,,\n"
        val review = readPublisherList(csv.byteInputStream(), records.publisherNames())
        assertEquals(1, review.duplicates)
        val existing = Publisher(name = "Alice  KEZA", phone = "0123", otherDetails = "Original")
        records.add(existing)
        assertEquals(1, records.importPublishers(review.newPeople))
        assertEquals(0, records.importPublishers(review.newPeople))
        assertEquals(listOf(existing, Publisher(name = "Bosco"), archived),
            records.people().first().map { it.copy(id = 0L) })
    }

    @Test fun publisherFileRoundTripKeepsBothFields() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = java.io.File.createTempFile("contacts", ".csv", context.cacheDir)
        val uri = android.net.Uri.fromFile(file)
        val transfer = PublisherTransfer(db.records(), this) {}
        val contacts = listOf(
            Publisher(name = "Aline", phone = "0780000001", otherDetails = "Morning\nCall first"),
            Publisher(name = "Bosco", otherDetails = "Weekends"),
            Publisher(name = "Chantal", phone = "0780000002")
        )
        suspend fun result() = transfer.step.first { it !is FileStep.Busy }
        try {
            transfer.show(FileStep.Export(contacts))
            transfer.export(context.contentResolver, uri)
            assertNull(result())
            transfer.show(FileStep.Choose)
            transfer.read(context.contentResolver, uri)
            val review = result() as FileStep.Review
            assertEquals(contacts, review.selected.toList())
            transfer.confirm()
            assertNull(result())
            assertEquals(contacts, db.records().people().first().map { it.copy(id = 0L) })
        } finally {
            file.delete()
        }
    }

    @Test @SdkSuppress(minSdkVersion = 26)
    fun publisherDocumentsPreviewSelectedFieldsAndReviewImport() {
        val dao = db.records()
        runBlocking { dao.add(Publisher(name = "Existing", phone = "0780000003", otherDetails = "Call first\nWeekends")) }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = java.io.File.createTempFile("publishers", ".csv", instrumentation.targetContext.cacheDir)
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_OPEN_DOCUMENT && intent.action != Intent.ACTION_CREATE_DOCUMENT) return null
                return Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(android.net.Uri.fromFile(file)))
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            tap("Publishers")
            awaitText("Existing  ·  Call first Weekends")
            compose.onNodeWithContentDescription("Appearance").assertDoesNotExist()
            fun menu() = action("Publisher list options")
            fun export(phones: Boolean, details: Boolean, expected: String) {
                menu()
                tap("Export to CSV")
                compose.onNodeWithText("Include phone numbers").assertIsOn()
                compose.onNodeWithText("Include other details").assertIsOn()
                if (!phones) tap("Include phone numbers")
                if (!details) tap("Include other details")
                val preview = "Name,Phone number,Other details\n$expected"
                compose.onNodeWithText(preview).assertIsDisplayed()
                tap("Save CSV file")
                compose.waitUntil(10000) { file.readText() == preview + "\n" }
            }
            export(false, false, "Existing,,")
            export(true, false, "Existing,0780000003,")
            export(false, true, "Existing,,\"Call first\nWeekends\"")
            export(true, true, "Existing,0780000003,\"Call first\nWeekends\"")
            file.writeText("Name,Phone number,Other details\nExisting,0780000004,Review me\n" +
                "New person,0780000005,\"Morning\nVisits\"\nNEW   PERSON,,Ignored\nNo phone,,Saturdays\n")
            menu()
            tap("Import from CSV")
            tap("Choose CSV file")
            awaitText("Review import")
            awaitText("2 new · 2 duplicates skipped")
            compose.onNode(hasText("Existing") and isToggleable()).assertDoesNotExist()
            compose.onNodeWithText("Ignored").assertDoesNotExist()
            compose.onNode(hasText("New person") and hasText("0780000005") and
                hasText("Morning\nVisits") and isToggleable()).assertIsOn()
            compose.onNode(hasText("No phone") and hasText("Saturdays") and isToggleable()).assertIsOn()
            assertEquals(1, runBlocking { dao.people().first().size })
            tap("Import 2 publishers")
            awaitText("3 available  ·  3 total")
            val people = runBlocking { dao.people().first() }
            assertEquals(listOf("0780000003", "0780000005", null), people.map { it.phone })
            assertEquals(listOf("Call first\nWeekends", "Morning\nVisits", "Saturdays"), people.map { it.otherDetails })
        } finally {
            instrumentation.removeMonitor(monitor)
            file.delete()
        }
    }

    private fun open106() {
        action("Show territory list")
        type("106")
        compose.onNode(hasText("106") and !hasSetTextAction()).performClick()
        awaitText("Set start")
    }

    private fun enterName(name: String) {
        compose.onNodeWithTag("publisherName").performTextInput(name)
        tap("Save publisher")
    }

    @Test fun chooseTwoPublishersAcrossSearchesAndReturnFromEitherHistory() {
        val dao = db.records()
        runBlocking {
            dao.add(Publisher(name = "Aline Keza"))
            dao.add(Publisher(name = "Bosco Keza"))
        }
        open106()
        tap("Details")
        tap("Assign territory")
        compose.onNodeWithText("Confirm").assertIsNotEnabled()
        tap("Aline Keza")
        type("Bosco")
        awaitText("1 selected")
        compose.onNodeWithContentDescription("Remove Aline Keza").assertIsDisplayed().performClick()
        compose.onNodeWithText("Confirm").assertIsNotEnabled()
        tap("Bosco Keza")
        compose.onNode(hasSetTextAction()).performTextReplacement("Aline")
        tap("Aline Keza")
        awaitText("2 selected")
        compose.onNodeWithContentDescription("Remove Bosco Keza").assertIsDisplayed()
        tap("Confirm")
        awaitText("Aline Keza, Bosco Keza")
        assertEquals(2, runBlocking { dao.history().first().single().publishers.size })
        tap("Dashboard")
        awaitText("1 of 146 in use")
        tap("Publishers")
        awaitText("0 available  ·  2 total")
        tap("Bosco Keza")
        awaitText("Shared with")
        tap("Release for all")
        compose.onNodeWithText("Aline Keza, Bosco Keza", substring = true).assertIsDisplayed()
        tap("Release")
        awaitSameDayReturn()
        action("Close publisher")
        awaitText("2 available  ·  2 total")
        tap("Aline Keza")
        awaitSameDayReturn()
        action("Close publisher")
        tap("Reports")
        awaitText("1 assignment record")
        awaitText("106  ·  Aline Keza, Bosco Keza")
    }

    @Test fun inlinePublisherAssignmentHandoverAndReturnRefreshImmediately() {
        open106()
        tap("Details")
        tap("Assign territory")
        tap("+ Add publisher")
        enterName("Aline")
        awaitText("Aline")
        tap("Aline")
        tap("Confirm")
        awaitText("Aline")
        tap("Details")
        tap("Reassign")
        tap("+ Add publisher")
        enterName("Bosco")
        awaitText("Bosco")
        tap("Bosco")
        tap("Confirm")
        awaitText("Bosco")
        tap("Details")
        tap("Release")
        compose.onNode(hasText("Release") and hasAnyAncestor(hasAnyDescendant(hasText("Release territory 106?"))) and hasClickAction()).performClick()
        awaitText("Available")
        tap("Details")
        awaitText("Assign territory")
        compose.onAllNodesWithText("Returned", substring = true).assertCountEquals(2)
    }

    private val atlas by lazy {
        Atlas.read(ApplicationProvider.getApplicationContext<IfasiApp>().assets.open("kigali.tsv"))
    }

    private fun tapPointIn106(shift: Float = 0f) {
        val area = atlas.areas.getValue(106)
        compose.onNodeWithContentDescription("Kigali territory map", substring = true).performTouchInput {
            val scale = minOf(width / area.shape.width, height / area.shape.height) * .76f
            click(center + Offset(area.label.x + shift - area.shape.middle.x, area.label.y - area.shape.middle.y) * scale)
        }
        compose.onNodeWithText("Save start").assertIsEnabled()
    }

    @Test @SdkSuppress(minSdkVersion = 26)
    fun navigationUsesMovedPinAndDisappearsAfterRemoval() {
        val sent = AtomicReference<Intent>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_VIEW) return null
                sent.set(intent)
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            open106()
            tap("Set start")
            tapPointIn106()
            tap("Save start")
            awaitText("Navigate")
            val original = runBlocking { db.records().starts().first().single() }
            tap("Details")
            tap("Move start")
            tapPointIn106(5f)
            tap("Save start")
            awaitText("Navigate")
            tap("Navigate")
            val moved = runBlocking { db.records().starts().first().single() }
            assertNotEquals(original, moved)
            val uri = requireNotNull(sent.get()?.data)
            assertEquals("walking", uri.getQueryParameter("travelmode"))
            assertEquals("${moved.latitude},${moved.longitude}", uri.getQueryParameter("destination"))
            tap("Details")
            tap("Clear start")
            awaitText("Set on map")
            compose.onNodeWithText("Move start").assertDoesNotExist()
            tap("Set on map")
            tap("Cancel")
            awaitText("Set start")
            compose.onNodeWithText("Navigate").assertDoesNotExist()
            assertTrue(runBlocking { db.records().starts().first().isEmpty() })
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test fun historyVisitsReturnToTheirSourceAndKeepSearch() {
        val day = LocalDate.now().toEpochDay()
        runBlocking {
            val records = db.records()
            val holder = records.add(Publisher(name = "History holder"))
            records.change(106, null, setOf(holder), day, day + 1)
        }
        open106()
        compose.onNodeWithContentDescription("Back to zone").performClick()
        tap("Publishers")
        type("History")
        tap("History holder")
        tap("View territory")
        awaitText("Territory 106")
        // A stale zone camera places this projected point in a different section.
        tap("Set start")
        tapPointIn106()
        tap("Cancel")
        compose.onNodeWithContentDescription("Back to Publishers").performClick()
        awaitText("History holder")
        compose.onNode(hasSetTextAction()).assertTextContains("History")
        tap("Dashboard")
        tap("History holder")
        awaitText("Territory 106")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitText("Needs attention")
        tap("Reports")
        awaitText("1 assignment record")
        tap("106  ·  History holder")
        awaitText("Territory 106")
        compose.onNodeWithContentDescription("Back to Reports").performClick()
        awaitText("106  ·  History holder")
    }

    private fun mapCanvas() =
        compose.onNodeWithContentDescription("Kigali territory map", substring = true)

    private fun TouchInjectionScope.fitted(point: Point, frame: Outline): Offset {
        val scale = minOf(width/frame.width, height/frame.height) * .86f
        return center + Offset(point.x-frame.middle.x, point.y-frame.middle.y) * scale
    }

    private fun assertExploring() {
        compose.onNodeWithText("Walking start").assertDoesNotExist()
        compose.onNodeWithText("Ifasi 3").assertIsDisplayed()
        compose.onNodeWithText("146 territories").assertIsDisplayed()
    }

    @Test fun overviewIgnoresTapAndPausedTwoFingerGestureAndFocusesZoneLabelOnHold() {
        val zone = atlas.zones.getValue(1)
        mapCanvas().performTouchInput { click(fitted(zone.label, atlas.extent)) }
        assertExploring()
        mapCanvas().performTouchInput {
            val at = fitted(zone.label, atlas.extent)
            down(0, at)
            down(1, at + Offset(70f, 0f))
            advanceEventTime(1000)
            up(1)
            up(0)
        }
        assertExploring()
        val labelOffset = 57f * compose.density.density
        mapCanvas().performTouchInput { longClick(fitted(zone.label, atlas.extent) - Offset(0f, labelOffset)) }
        awaitText("25 territories")
    }

    private fun dismissDetails() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5000) { compose.onAllNodesWithText("Walking start").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun overviewHoldOpensSharedDetailsAndTargetsTheRightWalkingStart() {
        val day = LocalDate.now().toEpochDay()
        runBlocking {
            val dao = db.records()
            val a = dao.add(Publisher(name = "First holder"))
            val b = dao.add(Publisher(name = "Second holder"))
            dao.change(59, null, setOf(a, b), day, day + 30)
        }
        val target = atlas.areas.getValue(59)
        mapCanvas().performTouchInput { longClick(fitted(target.label, atlas.extent)) }
        awaitText("Bibare 3  /  59")
        awaitText("First holder, Second holder")
        awaitText("Due ${date(day + 30)}")
        awaitText("Reassign")
        awaitText("Release")
        awaitText("History")
        tap("Set on map")
        awaitText("Choose a walking start")
        mapCanvas().performTouchInput {
            val frame = target.shape
            val scale = minOf(width / frame.width, height / frame.height) * .76f
            click(center + Offset(target.label.x - frame.middle.x, target.label.y - frame.middle.y) * scale)
        }
        tap("Save start")
        awaitText("Territory 59")
        awaitText("Navigate")
        assertEquals(59, runBlocking { db.records().starts().first().single().area })
    }

    @Test fun pinchAndPanOnTheWholeMapKeepTheirPositionWhenDetailsAreDismissed() {
        val anchor = atlas.areas.getValue(3).label
        var target = Offset.Zero
        mapCanvas().performTouchInput {
            val at = fitted(anchor, atlas.extent)
            // Pinch about the marker, keeping the centroid fixed.
            down(0, at - Offset(0f, 18f))
            down(1, at + Offset(0f, 18f))
            updatePointerTo(0, at - Offset(0f, 162f))
            updatePointerTo(1, at + Offset(0f, 162f))
            move()
            up(1)
            up(0)
            target = at + Offset(width * .25f, 0f)
        }
        assertExploring()
        mapCanvas().performTouchInput {
            down(fitted(anchor, atlas.extent))
            moveTo(target)
            advanceEventTime(1000)
            up()
        }
        assertExploring()
        mapCanvas().performTouchInput { longClick(target) }
        awaitText("Bibare 1  /  3")
        awaitText("Assign territory")
        dismissDetails()
        assertExploring()
        mapCanvas().performTouchInput { longClick(target) }
        awaitText("Bibare 1  /  3")
        awaitText("Walking start")
        awaitText("History")
        action("Zoom to territory")
        awaitText("Set start")
        awaitText("Territory 3")
    }

    @Test fun onlyHoldingLowerHalfOfThreeOpensThreeInsteadOfSeventeen() {
        tap("Bibare 1")
        val zone = atlas.zones.getValue(1).shape
        val anchor = atlas.areas.getValue(3).label
        val density = compose.density.density
        mapCanvas().performTouchInput {
            val at = fitted(anchor, zone)
            click(at)
            down(at)
            moveBy(Offset(density, density))
            up()
        }
        compose.onNodeWithText("Walking start").assertDoesNotExist()
        awaitText("25 territories")
        mapCanvas().performTouchInput {
            longClick(fitted(anchor, zone) + Offset(3.6f, 6.9f) * density)
        }
        awaitText("Bibare 1  /  3")
        awaitText("Walking start")
        awaitText("History")
        action("Zoom to territory")
        awaitText("Territory 3")
        awaitText("Set start")
    }

    @Test fun allRestoresOverviewOnFirstTapAfterDismissingDetails() {
        repeat(3) {
            compose.onNodeWithText("Bibare 1").performTouchInput { click() }
            awaitText("25 territories")
            mapCanvas().performTouchInput {
                longClick(fitted(atlas.areas.getValue(3).label, atlas.zones.getValue(1).shape))
            }
            awaitText("Bibare 1  /  3")
            dismissDetails()
            awaitText("25 territories")
            compose.onNodeWithText("All").performTouchInput { click() }
            awaitText("146 territories")
            assertExploring()
        }
    }

    @Test fun searchCrossesZonesAndBrowseCanExpandWithoutLosingQuery() {
        open106()
        compose.onNodeWithContentDescription("Search territories").performClick()
        awaitText("All zones")
        awaitText("All statuses")
        type("26")
        tap("Territory 26")
        awaitText("Near KG 125 Street")
        compose.onNodeWithContentDescription("Back to zone").performClick()
        action("Show territory list")
        type("106")
        awaitText("No matches in Bibare 2. Try searching all zones.")
        tap("Search all zones")
        awaitText("1 territory")
        tap("Territory 106")
        awaitText("Set start")
    }

    private fun action(label: String) = compose.onNodeWithContentDescription(label).performClick()

    @Test fun fullMapAndPeekSheetKeepTheCurrentZone() {
        tap("Bibare 1")
        awaitText("25 territories")
        action("Show territory list")
        awaitText("Search all zones")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitText("25 territories")
        action("Full map")
        compose.onNodeWithText("Dashboard").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search territories").assertDoesNotExist()
        compose.onNodeWithContentDescription("Show territory list").assertDoesNotExist()
        action("Restore controls")
        awaitText("25 territories")
        action("Full map")
        compose.onNodeWithContentDescription("Restore controls").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitText("25 territories")
        awaitText("Dashboard")
    }

    @Test fun appearanceChangesMapContrastWithoutLosingSelection() {
        open106()
        fun brightness(mode: String): Float {
            action("Appearance")
            tap(mode)
            tap("Done")
            awaitText("Territory 106")
            val pixels = mapCanvas().captureToImage().toPixelMap()
            return pixels[pixels.width/2, pixels.height/2].luminance()
        }
        val light = brightness("Light")
        val dark = brightness("Dark")
        assertTrue("Map background follows appearance", light > dark + .12f)
        brightness("System")
    }

    @Test fun availablePeopleAndDashboardStatusUseLiveAssignments() {
        val today = LocalDate.now().toEpochDay()
        runBlocking {
            val dao = db.records()
            val first = dao.add(Publisher(name = "Assigned tester"))
            dao.add(Publisher(name = "Available tester"))
            dao.change(106, null, setOf(first), today, today + 30)
        }
        tap("Publishers")
        awaitText("Assigned tester")
        compose.onNode(hasText("Available") and hasClickAction() and !hasText("Available tester")).performClick()
        awaitText("Available tester")
        compose.onNodeWithText("Assigned tester").assertDoesNotExist()
        tap("Dashboard")
        tap("Assigned")
        awaitText("1 territory")
        tap("Assigned tester")
        awaitText("Territory 106")
        action("Back to Dashboard")
        awaitText("Needs attention")
    }

    @Test fun wideMapAndNarrowLargeTextKeepWorkingControls() {
        compose.runOnIdle { window = DpSize(1100.dp, 720.dp) }
        compose.onNodeWithContentDescription("Zoom in").assertIsDisplayed().performClick()
        action("Fit map")
        awaitText("Zones")
        open106()
        compose.runOnIdle {
            window = DpSize(320.dp, 650.dp)
            scale = 1.3f
        }
        awaitText("Territory 106")
        awaitText("Set start")
        tap("Details")
        awaitText("Assign territory")
    }

    @Test fun publisherListKeepsHeaderAndRowsPaintedWhenScrolled() {
        runBlocking {
            repeat(70) { db.records().add(Publisher(name = "Sample " + it.toString().padStart(2, '0'))) }
        }
        tap("Publishers")
        awaitText("Sample 00")
        val header = compose.onNodeWithContentDescription("Add publisher")
        val bounds = header.fetchSemanticsNode().boundsInRoot
        val list = compose.onNodeWithTag("publisherList")
        val initial = list.captureToImage().toPixelMap()[2, 2]
        repeat(3) {
            list.performTouchInput { swipeUp() }
            header.assertIsDisplayed()
            assertEquals(bounds, header.fetchSemanticsNode().boundsInRoot)
            val image = list.captureToImage().toPixelMap()
            for (y in 3 until image.height step 19) assertEquals(initial, image[2, y])
        }
        list.performScrollToIndex(69)
        awaitText("Sample 69")
        list.performTouchInput { swipeDown() }
        list.performScrollToIndex(0)
        awaitText("Sample 00")
    }

    @Test fun deletingUnusedPublisherRequiresConfirmation() {
        runBlocking { db.records().add(Publisher(name = "Disposable")) }
        tap("Publishers")
        awaitText("Disposable")
        action("Actions for Disposable")
        tap("Delete publisher")
        tap("Cancel")
        awaitText("Disposable")
        tap("Disposable")
        action("Publisher options")
        tap("Delete publisher")
        tap("Delete")
        awaitText("Add your first publisher")
        assertTrue(runBlocking { db.records().people().first().isEmpty() })
    }

    @Test fun archivedPublisherHasHistoryButCannotBeAssignedUntilRestored() {
        val day = LocalDate.now().toEpochDay()
        val records = db.records()
        val person = runBlocking {
            val id = records.add(Publisher(name = "Former holder"))
            records.change(106, null, setOf(id), day, day + 10)
            assertEquals(0, records.deleteUnused(id))
            assertEquals(0, records.setArchived(id, true))
            records.change(106, records.history().first().single().id, null, day, day)
            assertEquals(0, records.deleteUnused(id))
            id
        }
        tap("Publishers")
        awaitText("1 past assignment")
        action("Actions for Former holder")
        tap("View assignments")
        awaitText("No current territory")
        awaitText("Kanombe 2")
        action("Publisher options")
        tap("Archive publisher")
        tap("Archive")
        awaitText("0 available  ·  0 total")
        runBlocking {
            assertTrue(runCatching { records.change(59, null, setOf(person), day, day + 30) }.isFailure)
            assertEquals(106, records.history().first().single().area)
        }
        action("Archived publishers")
        tap("Former holder")
        awaitText("Past assignments")
        awaitText("Kanombe 2")
        tap("Restore publisher")
        action("Active publishers")
        awaitText("Former holder")
        awaitText("1 available  ·  1 total")
    }

    @Test fun releaseFromThePublisherKeepsTheirHistory() {
        val today = LocalDate.now().toEpochDay()
        val dao = db.records()
        runBlocking {
            val person = dao.add(Publisher(name = "Current holder"))
            dao.change(106, null, setOf(person), today, today + 30)
        }
        tap("Publishers")
        awaitText("Current holder")
        tap("Current holder")
        tap("Release")
        tap("Cancel")
        assertNull(runBlocking { dao.history().first().single().returned })
        tap("Release")
        tap("Release")
        awaitSameDayReturn(today)
        action("Close publisher")
        awaitText("1 past assignment")
        assertEquals(today, runBlocking { dao.history().first().single().returned })
    }

    @Test fun layerPickerPreservesZoneAndHandlesAnUnconfiguredBuild() {
        tap("Bibare 1")
        action("Map layers")
        awaitText("Google roads")
        awaitText("Satellite")
        if (!BuildConfig.HAS_MAPS_KEY) {
            compose.onNodeWithText("Satellite").assertIsNotEnabled()
            compose.onNodeWithText("Google roads").assertIsNotEnabled()
        }
        tap("Offline")
        awaitText("25 territories")
        action("Full map")
        action("Map layers")
        tap("Close")
        action("Restore controls")
        awaitText("25 territories")
    }

    @Test fun deletingAnOlderRecordKeepsTheCurrentHolderAndPin() {
        val today = LocalDate.now().toEpochDay()
        val records = db.records()
        val old = runBlocking {
            val first = records.add(Publisher(name = "Previous holder"))
            val next = records.add(Publisher(name = "Next holder"))
            records.change(106, null, setOf(first), today - 3, today + 30)
            val open = records.history().first().single()
            records.change(106, open.id, setOf(next), today, today + 60)
            assertEquals(0, records.deleteAssignment(open))
            records.save(EntryPoint(106, -1.96, 30.14))
            first
        }
        tap("Publishers")
        awaitText("Previous holder")
        tap("Previous holder")
        action("Assignment actions for territory 106")
        tap("Delete assignment")
        awaitText("Delete assignment?")
        tap("Cancel")
        assertEquals(2, runBlocking { records.history().first().size })
        action("Assignment actions for territory 106")
        tap("Delete assignment")
        tap("Delete assignment")
        awaitText("No assignments yet")
        action("Close publisher")
        tap("Reports")
        awaitText("1 assignment record")
        awaitText("106  ·  Next holder")
        runBlocking {
            assertNotEquals(old, records.history().first().single().publishers.single())
            assertEquals(106, records.starts().first().single().area)
        }
        tap("Publishers")
        tap("Next holder")
        action("Assignment actions for territory 106")
        tap("Delete assignment")
        tap("Delete assignment")
        awaitText("No assignments yet")
        action("Close publisher")
        awaitText("2 available  ·  2 total")
        assertTrue(runBlocking { records.history().first().isEmpty() })
        tap("Reports")
        awaitText("0 assignment records")
    }

    @Test @SdkSuppress(minSdkVersion = 26)
    fun externalLayersFollowTheCurrentTerritoryWithoutChangingIt() {
        val sent = AtomicReference<Intent>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_VIEW) return null
                sent.set(intent)
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            open106()
            val center = atlas.areas.getValue(106).shape.middle
            for ((label, type) in listOf("Roads ↗" to "roadmap", "Satellite ↗" to "satellite")) {
                action("Map layers")
                tap(label)
                val uri = requireNotNull(sent.getAndSet(null)?.data)
                assertEquals("www.google.com", uri.host)
                assertEquals("map", uri.getQueryParameter("map_action"))
                assertEquals(type, uri.getQueryParameter("basemap"))
                assertEquals("${center.latitude},${center.longitude}", uri.getQueryParameter("center"))
                awaitText("Territory 106")
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }
}
