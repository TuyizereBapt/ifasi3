package rw.ifasi3

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class AtlasTest {
    private val atlas by lazy { Atlas.read(requireNotNull(javaClass.getResourceAsStream("/kigali.tsv"))) }

    @Test fun areaAndGroupIdentity() {
        assertEquals((1..146).toList(),atlas.areas.keys.toList())
        assertEquals(listOf(25,26,25,22,16,15,17),atlas.zones.keys.map { group ->
            atlas.areas.values.count { it.group==group }
        })
        assertEquals("Kanombe 2",atlas.name(atlas.areas.getValue(106)))
        assertTrue(atlas.roads.any { it.name.isNotBlank() })
    }

    @Test fun allLabelsInsideTheirOwnPolygonAndGroup() {
        for (area in atlas.areas.values) {
            assertTrue("Section ${area.number}",area.shape.contains(area.label))
            assertTrue(atlas.zones.getValue(area.group).shape.contains(area.label))
            assertTrue(area.label.latitude in -2.0..-1.9)
            assertTrue(area.label.longitude in 30.1..30.2)
        }
        atlas.zones.values.forEach { assertTrue(it.shape.contains(it.label)) }
    }

    @Test fun regressionForPinInAdjacentSection() {
        for ((id,wrong) in mapOf(28 to 32,59 to 63,90 to 100,106 to 105)) {
            val area=atlas.areas.getValue(id)
            val vertices=area.shape.points
            val old=Point(vertices.map { it.x }.average().toFloat(),vertices.map { it.y }.average().toFloat())
            assertTrue(atlas.areas.getValue(wrong).shape.contains(old))
            assertFalse(atlas.areas.getValue(wrong).shape.contains(area.label))
        }
    }

    @Test fun accuracyPreventsFalseArrival() {
        val area = atlas.areas.getValue(106)
        assertEquals("Boundary uncertain",area.shape.position(area.shape.points.first(),12f))
        assertEquals("Inside territory",area.shape.position(area.label,1f))
        assertTrue(area.label.distance(Point.from(area.label.latitude,area.label.longitude))<0.01f)
    }

    @Test fun overdueRemainsInUseUntilExplicitReturn() {
        val record=Assignment(AssignmentRecord(area=5,start=11,due=20), listOf(1L))
        assertEquals(Status.Assigned,record.status(12))
        assertEquals(Status.Soon,record.status(13))
        assertEquals(Status.Late,record.status(21))
        assertEquals(Status.Available,record.copy(record=record.record.copy(returned=21)).status(21))
        val ui=FieldState(atlas,listOf(Publisher(1,"Test publisher")),listOf(record),emptyMap(),21)
        assertEquals(5,ui.filtered("test",Status.Late,1).single().number)
        assertTrue(ui.filtered("test",Status.Available,null).isEmpty())
        assertEquals(1,ui.filtered("1",null,null).first().number)
    }

    @Test fun publisherPeriodsIncludeBoundaryStartsAndNeverRepeatOpenRecords() {
        val today = java.time.LocalDate.of(2028, 8, 31)
        val day = today.toEpochDay()
        fun record(start: String, returned: Long? = day) = Assignment(
            AssignmentRecord(area = 106, start = java.time.LocalDate.parse(start).toEpochDay(),
                due = day, returned = returned), listOf(1L)
        )
        val six = record("2028-02-29")
        val year = record("2027-08-31")
        val older = record("2027-08-30")
        val log = listOf(record("2028-08-30", null), six, year, older)
        assertEquals(listOf(six), HistoryPeriod.SixMonths.returnedAssignments(log, day))
        assertEquals(listOf(six, year), HistoryPeriod.Year.returnedAssignments(log, day))
        assertEquals(listOf(six, year, older), HistoryPeriod.All.returnedAssignments(log, day))
    }

    @Test fun sharedAssignmentIsSearchableByEitherPublisherAndExportsOnce() {
        val people = listOf(Publisher(1, "Aline Keza"), Publisher(2, "Bosco \"B\" Keza"))
        val record = Assignment(AssignmentRecord(5, 106, 0, 30), listOf(2L, 1L))
        val ui = FieldState(atlas, people, listOf(record), emptyMap(), 1)
        assertEquals(1, ui.open.size)
        assertEquals("Aline Keza, Bosco \"B\" Keza", ui.holderNames(106))
        for (person in people) {
            assertEquals(record, ui.busy[person.id])
            assertEquals(listOf(record), ui.assignments[person.id])
            assertEquals(106, ui.filtered(person.name.lowercase(), Status.Assigned, null).single().number)
        }
        val csv = buildString { ui.writeReport(ui.log, this) }.trimEnd().lines()
        assertEquals(2, csv.size)
        assertEquals("Kanombe 2,106,\"Aline Keza, Bosco \"\"B\"\" Keza\",1970-01-01,1970-01-31,", csv.last())
    }

    @Test fun eachFittedZoneShowsEveryNumberWithItsOwnTapTarget() {
        data class Window(val w: Float, val h: Float, val top: Float, val controls: Float)
        for ((width, height, top, controls) in listOf(
            Window(393f, 548f, 110f, 210f), Window(320f, 430f, 110f, 210f),
            Window(393f, 650f, 110f, 210f), Window(320f, 550f, 0f, 210f),
            Window(470f, 570f, 48f, 306f)
        )) {
            for (zone in atlas.zones.values) {
                val focus = zone.shape.middle
                val scale = minOf(width/zone.shape.width, height/zone.shape.height) * .86f
                val candidates = atlas.areas.values.filter { it.group == zone.number }.map {
                    val at = Offset(width/2 + (it.label.x-focus.x)*scale, height/2 + (it.label.y-focus.y)*scale)
                    numberLabel(it.number, at, it.number.toString().length * 6.3f, 1f)
                }
                val labels = layoutNumbers(candidates, width, height, 1f, spread = true, topInset = top, controls = controls)
                assertEquals("${zone.name} at $width dp", candidates.map { it.number }.toSet(), labels.map { it.number }.toSet())
                for (label in labels) {
                    for (dy in listOf(-9f, 0f, 9f)) {
                        assertEquals(label.number, labels.numberAt(label.bounds.center + Offset(3f, dy)))
                    }
                    assertTrue(label.bounds.top >= top)
                    assertTrue(label.bounds.right <= width - 65f || label.bounds.bottom <= height - controls)
                    assertFalse(labels.any { it != label && label.bounds.overlaps(it.bounds) })
                }
            }
        }
    }

    @Test fun noOffMapDistancesToBoundaryOrSavedStart() {
        val area = atlas.areas.getValue(106)
        val remote = Fix(Point.from(37.42, -122.08), 5f, 0)
        assertEquals(Guidance("Outside mapped area"), atlas.guidance(remote, null, null))
        assertEquals(Guidance("Outside mapped area"), atlas.guidance(remote, area, area.label))
        val local = Fix(area.label, 1f, 0)
        assertEquals(Guidance("Inside territory", 0), atlas.guidance(local, area, area.label))
        assertEquals(Guidance("In territory 106"), atlas.guidance(local, null, null))
    }

    @Test fun roadReferenceUsesDistanceFromMarker() {
        val area = atlas.areas.getValue(26)
        val hint = requireNotNull(atlas.nearbyRoad(area))
        assertEquals("KG 125 Street", hint.name)
        val gap = atlas.roads.filter { it.name == hint.name }.minOf { it.shape.edgeDistance(area.label) }
        assertEquals(gap, hint.metres.toFloat(), .51f)
    }

    @Test fun walkingPinAndOtherConnectorsRemainVisible() {
        val at = Offset(150f, 160f)
        val nearby = Offset(150f, 140f)
        val labels = layoutNumbers(
            listOf(numberLabel(1, at, 7f, 1f), numberLabel(2, nearby, 7f, 1f)),
            360f, 480f, 1f, spread = true, topInset = 62f, controls = 162f, pin = at
        )
        assertEquals(2, labels.size)
        assertNull(labels.numberAt(at))
        assertNull(labels.numberAt(nearby))
    }

    @Test fun externalMapUsesCameraCenterZoomAndSelectedLayer() {
        val target = MapTarget(Point(0f, 0f), 1f)
        val road = target.externalUrl(MapLayer.Roads)
        assertTrue(road.contains("center=-1.96%2C30.14&zoom=17&basemap=roadmap"))
        assertEquals(road.replace("roadmap", "satellite"), target.externalUrl(MapLayer.Satellite))
    }

    @Test fun dueLabelFormatsRelativeAndAbsoluteDates() {
        val today = java.time.LocalDate.of(2026, 12, 28).toEpochDay()
        assertEquals("3 days overdue  ·  Dec 25, 2026", dueLabel(today - 3, today))
        assertEquals("1 day overdue  ·  Dec 27, 2026", dueLabel(today - 1, today))
        assertEquals("Due today  ·  Dec 28, 2026", dueLabel(today, today))
        assertEquals("Due tomorrow  ·  Dec 29, 2026", dueLabel(today + 1, today))
        assertEquals("Due in 5 days  ·  Jan 2, 2027", dueLabel(today + 5, today))
    }

    @Test fun reportSortOrdersByTerritoryOrDate() {
        val a = Assignment(AssignmentRecord(1, area = 106, start = 10, due = 40), listOf(1L))
        val b = Assignment(AssignmentRecord(2, area = 17, start = 5, due = 35), listOf(1L))
        val c = Assignment(AssignmentRecord(3, area = 17, start = 20, due = 50), listOf(1L))
        val records = listOf(a, b, c)
        assertEquals(listOf(c, b, a), ReportSort.Territory.sort(records))
        assertEquals(listOf(c, a, b), ReportSort.Newest.sort(records))
        assertEquals(listOf(b, a, c), ReportSort.Oldest.sort(records))
    }
}
