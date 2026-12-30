package rw.ifasi3

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Entity
data class Publisher(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    val phone: String? = null,
    val otherDetails: String? = null
)

@Entity(indices = [Index("area")])
data class AssignmentRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val area: Int,
    val start: Long,
    val due: Long,
    val returned: Long? = null
)

@Entity(
    primaryKeys = ["assignmentId", "publisherId"],
    indices = [Index("publisherId")],
    foreignKeys = [
        ForeignKey(entity = AssignmentRecord::class, parentColumns = ["id"],
            childColumns = ["assignmentId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Publisher::class, parentColumns = ["id"], childColumns = ["publisherId"])
    ]
)
data class AssignmentPublisher(val assignmentId: Long, val publisherId: Long)

data class Assignment(
    @Embedded val record: AssignmentRecord,
    @Relation(parentColumn = "id", entityColumn = "assignmentId",
        entity = AssignmentPublisher::class, projection = ["publisherId"])
    val publishers: List<Long>
) {
    val id get() = record.id
    val area get() = record.area
    val start get() = record.start
    val due get() = record.due
    val returned get() = record.returned
}

@Entity
data class EntryPoint(@PrimaryKey val area: Int, val latitude: Double, val longitude: Double) {
    fun point() = Point.from(latitude, longitude)
}

enum class Status(val label: String) {
    Available("Available"), Assigned("Assigned"), Soon("Due soon"), Late("Overdue")
}

fun Assignment?.status(today: Long) = when {
    this == null || returned != null -> Status.Available
    due < today -> Status.Late
    due <= today + 7 -> Status.Soon
    else -> Status.Assigned
}

@Dao
abstract class Records {
    @Query("SELECT * FROM Publisher ORDER BY name COLLATE NOCASE, id")
    abstract fun people(): Flow<List<Publisher>>
    @Transaction
    @Query("SELECT * FROM AssignmentRecord ORDER BY start DESC, id DESC")
    abstract fun history(): Flow<List<Assignment>>
    @Query("SELECT * FROM EntryPoint")
    abstract fun starts(): Flow<List<EntryPoint>>
    @Upsert abstract suspend fun save(entry: EntryPoint)
    @Query("DELETE FROM EntryPoint WHERE area=:area")
    abstract suspend fun forget(area: Int)
    @Insert abstract suspend fun add(person: Publisher): Long
    @Query("SELECT name FROM Publisher")
    abstract suspend fun publisherNames(): List<String>
    @Insert protected abstract suspend fun insertPublishers(people: List<Publisher>)

    // A name can be added or restored while the import review is open.
    @Transaction
    open suspend fun importPublishers(people: List<Publisher>): Int {
        val known = publisherNames().mapTo(hashSetOf()) { it.publisherNameKey() }
        val fresh = people.filter { known.add(it.name.publisherNameKey()) }
        if (fresh.isNotEmpty()) insertPublishers(fresh)
        return fresh.size
    }

    @Query("UPDATE Publisher SET name=:name, phone=:phone, otherDetails=:otherDetails WHERE id=:id AND archived=0")
    abstract suspend fun updateContact(id: Long, name: String, phone: String?, otherDetails: String?): Int

    // Guard the write itself. A confirmation dialog can be older than the latest assignment.
    @Query("""DELETE FROM Publisher WHERE id=:id AND archived=0 AND
        NOT EXISTS (SELECT 1 FROM AssignmentPublisher WHERE publisherId=:id)""")
    abstract suspend fun deleteUnused(id: Long): Int

    @Query("""UPDATE Publisher SET archived=:archived WHERE id=:id AND archived!=:archived
        AND NOT EXISTS (SELECT 1 FROM AssignmentPublisher JOIN AssignmentRecord ON assignmentId=AssignmentRecord.id
            WHERE publisherId=:id AND returned IS NULL)""")
    abstract suspend fun setArchived(id: Long, archived: Boolean): Int

    @Query("""SELECT COUNT(*) FROM Publisher WHERE id=:person AND archived=0
        AND NOT EXISTS (SELECT 1 FROM AssignmentPublisher JOIN AssignmentRecord ON assignmentId=AssignmentRecord.id
            WHERE publisherId=:person AND returned IS NULL AND area!=:area)""")
    protected abstract suspend fun canAssign(person: Long, area: Int): Int

    @Insert protected abstract suspend fun insert(record: AssignmentRecord): Long
    @Insert protected abstract suspend fun insertMembers(members: List<AssignmentPublisher>)

    // Membership is fixed for the life of the record. A handover always creates a new ID.
    @Query("""DELETE FROM AssignmentRecord WHERE id=:id AND area=:area
        AND start=:start AND due=:due AND returned IS :returned""")
    protected abstract suspend fun deleteMatching(
        id: Long, area: Int, start: Long, due: Long, returned: Long?
    ): Int

    suspend fun deleteAssignment(expected: Assignment): Int = with(expected) {
        deleteMatching(id, area, start, due, returned)
    }

    @Query("SELECT id FROM AssignmentRecord WHERE area=:area AND returned IS NULL LIMIT 1")
    protected abstract suspend fun openId(area: Int): Long?
    @Query("UPDATE AssignmentRecord SET returned=:day WHERE id=:id AND returned IS NULL AND start<=:day")
    protected abstract suspend fun close(id: Long, day: Long): Int

    // A null selection releases the territory. An empty selection must never release it.
    @Transaction
    open suspend fun change(area: Int, expected: Long?, people: Set<Long>?, day: Long, due: Long) {
        require(openId(area) == expected) { "Assignment changed. Reopen this territory." }
        if (people != null) {
            require(people.isNotEmpty()) { "Select at least one publisher." }
            require(due >= day) { "Check the due date." }
            require(people.all { canAssign(it, area) == 1 }) { "One or more publishers are no longer available." }
        }
        if (expected != null) require(close(expected, day) == 1) { "Check the assignment dates." }
        if (people != null) {
            val id = insert(AssignmentRecord(area = area, start = day, due = due))
            insertMembers(people.map { AssignmentPublisher(id, it) })
        }
    }
}

@Database(entities = [Publisher::class, AssignmentRecord::class, AssignmentPublisher::class, EntryPoint::class],
    version = 5, exportSchema = false)
abstract class IfasiDatabase : RoomDatabase() {
    abstract fun records(): Records

    companion object {
        val publisherDetails = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Publisher ADD COLUMN otherDetails TEXT")
            }
        }

        val publisherPhone = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Publisher ADD COLUMN phone TEXT")
            }
        }

        val sharedAssignments = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE AssignmentRecord (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    area INTEGER NOT NULL, start INTEGER NOT NULL, due INTEGER NOT NULL, returned INTEGER)""")
                db.execSQL("CREATE INDEX index_AssignmentRecord_area ON AssignmentRecord(area)")
                db.execSQL("""CREATE TABLE AssignmentPublisher (assignmentId INTEGER NOT NULL, publisherId INTEGER NOT NULL,
                    PRIMARY KEY (assignmentId, publisherId),
                    FOREIGN KEY (assignmentId) REFERENCES AssignmentRecord(id) ON DELETE CASCADE,
                    FOREIGN KEY (publisherId) REFERENCES Publisher(id))""")
                db.execSQL("CREATE INDEX index_AssignmentPublisher_publisherId ON AssignmentPublisher(publisherId)")
                db.execSQL("INSERT INTO AssignmentRecord SELECT id, area, start, due, returned FROM Assignment")
                db.execSQL("INSERT INTO AssignmentPublisher SELECT id, publisher FROM Assignment")
                db.execSQL("DROP TABLE Assignment")
            }
        }

        val addArchive = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Publisher ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}

class IfasiApp : Application() {
    private val db by lazy { Room.databaseBuilder(this, IfasiDatabase::class.java, "ifasi3.db")
        .addMigrations(IfasiDatabase.addArchive, IfasiDatabase.sharedAssignments,
            IfasiDatabase.publisherPhone, IfasiDatabase.publisherDetails).build() }
    val records get() = db.records()
    suspend fun atlas() = withContext(Dispatchers.IO) { Atlas.read(assets.open("kigali.tsv")) }
}

data class FieldState(
    val atlas: Atlas, val people: List<Publisher>, val log: List<Assignment>,
    val starts: Map<Int, EntryPoint>, val today: Long
) {
    val activePeople = people.filterNot { it.archived }
    val owners = people.associateBy { it.id }
    val assignments = log.flatMap { record -> record.publishers.map { it to record } }
        .groupBy({ it.first }, { it.second })
    val open = log.filter { it.returned == null }.associateBy { it.area }
    val busy = open.values.flatMap { record -> record.publishers.map { it to record } }.toMap()
    fun status(area: Int) = open[area].status(today)
    fun names(record: Assignment, excluding: Long? = null) = record.publishers
        .filterNot { it == excluding }.mapNotNull { owners[it]?.name }
        .sortedWith(String.CASE_INSENSITIVE_ORDER).joinToString(", ")
    fun holderNames(area: Int) = open[area]?.let { names(it) }
    fun filtered(query: String, status: Status?, group: Int?): List<Area> {
        val q = query.trim().trimStart('#')
        return atlas.areas.values.filter { a ->
            (group == null || group == a.group) &&
                (status == null || this.status(a.number) == status) &&
                (q.isBlank() || a.number.toString().startsWith(q) || atlas.name(a).contains(q,true) ||
                    open[a.number]?.publishers?.any { owners[it]?.name?.contains(q, true) == true } == true)
        }.sortedByDescending { it.number.toString() == q }
    }
}

class FieldModel(private val records: Records, loadMap: suspend () -> Atlas) : ViewModel() {
    private val dates = flow {
        while (true) {
            emit(LocalDate.now().toEpochDay())
            delay(60_000)
        }
    }.distinctUntilChanged()
    private val errors = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = errors.asSharedFlow()
    internal val publisherFiles = PublisherTransfer(records, viewModelScope) { errors.tryEmit(it) }
    val failure = MutableStateFlow(false)
    val state: StateFlow<FieldState?> = flow {
        val atlas = loadMap()
        emitAll(combine(records.people(), records.history(), records.starts(), dates) { people, log, starts, day ->
            FieldState(atlas, people, log, starts.associateBy { it.area }, day)
        })
    }.catch { failure.value = true }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun write(message: String, action: suspend () -> Unit) =
        viewModelScope.launch {
            try {
                action()
                errors.emit(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                errors.emit(e.message ?: "Check the details.")
            } catch (_: Exception) {
                errors.emit("Could not save. Please try again.")
            }
        }

    suspend fun savePublisher(name: String, phone: String, otherDetails: String, existing: Publisher?) {
        val contact = publisherContact(name, phone, otherDetails)
        if (existing == null) records.add(contact)
        else require(records.updateContact(existing.id, contact.name, contact.phone, contact.otherDetails) == 1) {
            "Publisher changed. Reopen their details."
        }
        errors.tryEmit("Publisher saved")
    }

    fun deleteAssignment(expected: Assignment) = write("Assignment deleted") {
        require(records.deleteAssignment(expected) == 1) { "Assignment changed. Review the latest history." }
    }

    fun deletePublisher(id: Long) = write("Publisher deleted") {
        require(records.deleteUnused(id) == 1) { "Publisher changed. Check their assignments." }
    }

    fun archivePublisher(id: Long, archived: Boolean) =
        write(if (archived) "Publisher archived" else "Publisher restored") {
            require(records.setArchived(id, archived) == 1) { "Check open assignments before archiving." }
        }

    fun change(area: Int, previous: Long?, next: Set<Long>?, due: Long) =
        write(if (next == null) "Territory released" else "Assignment saved") {
            records.change(area, previous, next, LocalDate.now().toEpochDay(), due)
        }

    private val updatingPin = MutableStateFlow(false)
    val savingStart = updatingPin.asStateFlow()

    fun confirmedStart(area: Int): EntryPoint? =
        if (updatingPin.value) null else state.value?.starts?.get(area)

    fun start(area: Area, p: Point?) {
        if (!updatingPin.compareAndSet(false, true)) return
        write(if (p == null) "Start removed" else "Walking start saved") {
            val entry = p?.let {
                require(area.shape.contains(it)) { "Choose a starting point within this section." }
                EntryPoint(area.number, it.latitude, it.longitude)
            }
            if (entry == null) records.forget(area.number) else records.save(entry)
            // A successful DAO call can precede Room's invalidation notification.
            // Don't allow the previous destination to be used during that gap.
            state.filterNotNull().first { it.starts[area.number] == entry }
        }.invokeOnCompletion { updatingPin.value = false }
    }
}
