package rw.ifasi3

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FieldTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun failedReassignmentKeepsThePreviousHolder() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),IfasiDatabase::class.java).build()
        try {
            val records=db.records()
            val a=records.add(Publisher(name="First"))
            val b=records.add(Publisher(name="Second"))
            records.change(106,null,setOf(a),1,20)
            records.change(59,null,setOf(b),1,20)
            val initial=records.history().first()
            val original=initial.single { it.area==106 }.id
            assertTrue(runCatching { records.change(106,original,setOf(b),2,30) }.isFailure)
            assertEquals(initial,records.history().first())
            val c=records.add(Publisher(name="Third"))
            records.change(106,original,setOf(c),2,30)
            assertTrue(runCatching { records.change(106,original,null,3,3) }.isFailure)
            val remaining=records.history().first().filter { it.area==106 }
            assertEquals(2,remaining.size)
            assertEquals(2L,remaining.single { it.publishers == listOf(a) }.returned)
            val current=remaining.single { it.returned==null }
            assertEquals(listOf(c), current.publishers)
            records.change(106,current.id,null,4,4)
            assertTrue(records.history().first().filter { it.area==106 }.all { it.returned!=null })
        } finally {
            db.close()
        }
    }

    @Test fun sharedHandoverValidatesAllMembersAndReleasesTheWholeGroup() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), IfasiDatabase::class.java).build()
        try {
            val dao = db.records()
            val first = dao.add(Publisher(name = "Aline"))
            val second = dao.add(Publisher(name = "Bosco"))
            val next = dao.add(Publisher(name = "Claudine"))
            val archived = dao.add(Publisher(name = "Daniel", archived = true))
            dao.change(106, null, setOf(first, second), 1, 20)
            val original = dao.history().first().single()
            assertEquals(setOf(first, second), original.publishers.toSet())
            assertEquals(0, dao.setArchived(second, true))
            assertEquals(0, dao.deleteUnused(second))
            assertTrue(runCatching { dao.change(59, null, setOf(next, second), 2, 30) }.isFailure)
            assertTrue(runCatching { dao.change(106, original.id, emptySet(), 2, 30) }.isFailure)
            assertTrue(runCatching { dao.change(106, original.id, setOf(next, archived), 2, 30) }.isFailure)
            assertEquals(listOf(original), dao.history().first())

            dao.change(106, original.id, setOf(second, next), 2, 30)
            assertEquals(0, dao.deleteAssignment(original))
            assertTrue(runCatching { dao.change(106, original.id, null, 3, 3) }.isFailure)
            val history = dao.history().first()
            assertEquals(2, history.size)
            assertEquals(2L, history.single { it.id == original.id }.returned)
            val group = history.single { it.returned == null }
            assertEquals(setOf(second, next), group.publishers.toSet())
            assertEquals(1, dao.setArchived(first, true))
            assertEquals(0, dao.setArchived(second, true))
            dao.change(106, group.id, null, 3, 3)
            val returned = dao.history().first().single { it.id == group.id }
            assertEquals(3L, returned.returned)
            assertEquals(1, dao.deleteAssignment(returned))
            assertEquals(1, dao.deleteUnused(next))
            assertEquals(0, dao.deleteUnused(second))
            assertEquals(1, dao.setArchived(second, true))
        } finally {
            db.close()
        }
    }

    private fun openSection106() {
        compose.waitUntil(15000) { compose.onAllNodesWithText("146 territories").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Show territory list").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("106")
        compose.onNodeWithText("Territory 106").performClick()
        compose.onNodeWithText("Set start").assertIsDisplayed()
    }

    @Test fun walkingStartMustBeInTheSelectedSection() {
        openSection106()
        val area = Atlas.read(compose.activity.assets.open("kigali.tsv")).areas.getValue(106)
        // The bounding box centre of this curved section is inside the adjacent territory.
        assertFalse(area.shape.contains(area.shape.middle))
        compose.onNodeWithText("Set start").performClick()
        val map = compose.onNodeWithContentDescription("Kigali territory map", substring = true)
        map.performTouchInput { click(center) }
        compose.onNodeWithText("Save start").assertIsNotEnabled()
        map.performTouchInput {
            val scale = minOf(width / area.shape.width, height / area.shape.height) * .76f
            val offset = Offset(area.label.x - area.shape.middle.x, area.label.y - area.shape.middle.y)
            click(center + offset * scale)
        }
        compose.onNodeWithText("Save start").assertIsEnabled()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Set start").assertIsDisplayed()
    }

    @Test fun findASectionAndOpenFieldActions() {
        openSection106()
        compose.onNodeWithText("Details").performClick()
        compose.onNodeWithText("Kanombe 2  /  106").assertIsDisplayed()
    }

    @Test fun migrationKeepsExistingPublishersPinsAndHistory() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<IfasiApp>()
        val name = "upgrade-${java.util.UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, 0, null).use { db ->
                db.execSQL("CREATE TABLE Publisher (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
                db.execSQL("""CREATE TABLE Assignment (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    area INTEGER NOT NULL, publisher INTEGER NOT NULL, start INTEGER NOT NULL,
                    due INTEGER NOT NULL, returned INTEGER, FOREIGN KEY (publisher) REFERENCES Publisher(id))""")
                db.execSQL("CREATE INDEX index_Assignment_area ON Assignment(area)")
                db.execSQL("CREATE INDEX index_Assignment_publisher ON Assignment(publisher)")
                db.execSQL("CREATE TABLE EntryPoint (area INTEGER NOT NULL PRIMARY KEY, latitude REAL NOT NULL, longitude REAL NOT NULL)")
                db.execSQL("INSERT INTO Publisher VALUES(1, 'Upgrade example')")
                db.execSQL("INSERT INTO Assignment VALUES(1, 106, 1, 1, 20, 10)")
                db.execSQL("INSERT INTO Assignment VALUES(5, 106, 1, 10, 30, NULL)")
                db.execSQL("INSERT INTO EntryPoint VALUES(106, -1.96, 30.14)")
                db.version = 1
            }
            val db = Room.databaseBuilder(context, IfasiDatabase::class.java, name)
                .addMigrations(IfasiDatabase.addArchive, IfasiDatabase.sharedAssignments,
                    IfasiDatabase.publisherPhone, IfasiDatabase.publisherDetails).build()
            try {
                val dao = db.records()
                assertEquals(Publisher(1, "Upgrade example"), dao.people().first().single())
                assertEquals(1, dao.updateContact(1, "Upgrade example", "+250 780 000 001", "Call after 5"))
                val updated = dao.people().first().single()
                assertEquals("+250 780 000 001", updated.phone)
                assertEquals("Call after 5", updated.otherDetails)
                assertEquals(listOf(
                    Assignment(AssignmentRecord(5, 106, 10, 30), listOf(1L)),
                    Assignment(AssignmentRecord(1, 106, 1, 20, 10), listOf(1L))
                ), dao.history().first())
                val extra = dao.add(Publisher(name = "Second"))
                dao.change(106, 5, setOf(1L, extra), 12, 40)
                val shared = dao.history().first().single { it.returned == null }
                assertTrue(shared.id > 5)
                assertEquals(setOf(1L, extra), shared.publishers.toSet())
                assertEquals(EntryPoint(106, -1.96, 30.14), dao.starts().first().single())
            } finally { db.close() }
        } finally { context.deleteDatabase(name) }
    }
}
