package rw.ifasi3

import java.io.InputStream
import kotlin.math.*

/** Local east / south offsets in metres. Only for drawing and short distances near Kigali. */
data class Point(val x: Float, val y: Float) {
    val latitude get() = -1.96 - y / 110580.0
    val longitude get() = 30.14 + x / 111255.0
    fun distance(other: Point) = hypot(x - other.x, y - other.y)

    companion object {
        fun from(lat: Double, lon: Double) =
            Point(((lon - 30.14) * 111255).toFloat(), ((-1.96 - lat) * 110580).toFloat())
        fun decode(token: String) = from(token.substringAfter(',').toDouble(), token.substringBefore(',').toDouble())
    }
}

class Outline(val points: List<Point>) {
    val left = points.minOf { it.x }
    val top = points.minOf { it.y }
    val right = points.maxOf { it.x }
    val bottom = points.maxOf { it.y }
    val width get() = right - left
    val height get() = bottom - top
    val middle get() = Point((left + right) / 2, (top + bottom) / 2)

    fun contains(p: Point): Boolean {
        if (p.x !in left..right || p.y !in top..bottom) return false
        var inside = false
        var a = points.last()
        for (b in points) {
            if ((a.y > p.y) != (b.y > p.y) &&
                p.x < a.x + (b.x - a.x) * (p.y - a.y) / (b.y - a.y)) inside = !inside
            a = b
        }
        return inside
    }

    fun edgeDistance(p: Point): Float {
        var min = Float.POSITIVE_INFINITY
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val t = (((p.x-a.x)*dx + (p.y-a.y)*dy) /
                (dx*dx + dy*dy).coerceAtLeast(0.00001f)).coerceIn(0f,1f)
            min = minOf(min, hypot(p.x-a.x-dx*t, p.y-a.y-dy*t))
        }
        return min
    }

    fun position(p: Point, uncertainty: Float): String {
        val d = edgeDistance(p)
        return when {
            d <= uncertainty -> "Boundary uncertain"
            contains(p) -> "Inside territory"
            else -> "${d.roundToInt()} m to boundary"
        }
    }
}

data class Area(val number: Int, val group: Int, val label: Point, val shape: Outline)
data class Zone(val number: Int, val name: String, val label: Point, val shape: Outline)
data class Road(val name: String, val type: String, val shape: Outline) {
    val arterial = type.substringBefore('_') in setOf("trunk", "primary", "secondary", "tertiary")
}

data class RoadHint(val name: String, val metres: Int)
data class Guidance(val message: String, val metresToStart: Int? = null)

class Atlas(val zones: Map<Int, Zone>, val areas: Map<Int, Area>, val roads: List<Road>) {
    val extent = Outline(zones.values.flatMap { it.shape.points })
    fun name(area: Area) = zones.getValue(area.group).name

    /** Orientation only. A nearby street does not establish pedestrian access. */
    fun nearbyRoad(area: Area): RoadHint? {
        val anchor = area.label
        var distance = 500f
        var street: String? = null
        for (road in roads) {
            if (road.name.isBlank()) continue
            val gap = road.shape.edgeDistance(anchor)
            if (gap < distance) {
                street = road.name
                distance = gap
            }
        }
        return street?.let { RoadHint(it, distance.roundToInt()) }
    }

    /** The map projection is local. Never extrapolate walking distances beyond its coverage. */
    fun guidance(fix: Fix, selected: Area?, start: Point?): Guidance {
        val here = areas.values.firstOrNull { it.shape.contains(fix.at) }
            ?: return Guidance("Outside mapped area")
        val message = when {
            selected != null -> selected.shape.position(fix.at, fix.accuracy)
            here.shape.edgeDistance(fix.at) <= fix.accuracy -> "Boundary uncertain"
            else -> "In territory ${here.number}"
        }
        return Guidance(message, start?.let { fix.at.distance(it).roundToInt() })
    }

    companion object {
        fun read(stream: InputStream): Atlas {
            val zones = linkedMapOf<Int, Zone>()
            val areas = linkedMapOf<Int, Area>()
            val roads = mutableListOf<Road>()
            stream.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val (kind, id, field, label, path) = line.split('\t')
                    val key = id.toInt()
                    val outline = Outline(path.split(' ').map(Point::decode))
                    when (kind) {
                        "Z" -> zones[key] = Zone(key, field, Point.decode(label), outline)
                        "T" -> {
                            require(key !in areas)
                            areas[key] = Area(key, field.toInt(), Point.decode(label), outline)
                        }
                        "R" -> roads += Road(label, field, outline)
                        else -> error("Unsupported map feature")
                    }
                }
            }
            require(areas.size == 146 && zones.size == 7)
            require(areas.values.all { it.group in zones && it.shape.contains(it.label) })
            return Atlas(zones, areas, roads.sortedBy { it.arterial })
        }
    }
}
