package rw.ifasi3

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.graphics.withSave
import kotlin.math.*

private val zoneColors = listOf(
    0xff7161de, 0xffe99552, 0xffcc6397, 0xff438cd3, 0xff35ad8a, 0xffe26a66, 0xff3f9fab
).map { Color(it) }
fun zoneColor(id: Int) = zoneColors[id-1]

private fun Outline.path() = Path().also { path ->
    path.moveTo(points.first().x, points.first().y)
    for (p in points.drop(1)) path.lineTo(p.x,p.y)
}

private class Drawing(val atlas: Atlas) {
    val zoneLabels = mutableMapOf<Int, RectF>()
    var numbers: List<NumberLabel> = emptyList()
    val areas = atlas.areas.mapValues { it.value.shape.path() }
    val zones = atlas.zones.mapValues { it.value.shape.path() }
    val roads = atlas.roads.map { it to it.shape.path() }
    val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}

@Stable
class Camera(initialZoom: Float = 1f) {
    internal var lastTarget: MapTarget? = null
    var zoom by mutableFloatStateOf(initialZoom)
        private set
    var reset by mutableIntStateOf(0)
        private set
    fun zoomBy(factor: Float) { zoom = (zoom * factor).coerceIn(.5f, 32f) }
    fun fit() { zoom = 1f; reset++ }
    companion object {
        val saver = Saver<Camera, Float>(save = { it.zoom }, restore = { Camera(it) })
    }
}

// Observe without consuming the stream so pan and pinch can start immediately.
// A second finger cancels the hold even if neither finger has moved yet.
private suspend fun AwaitPointerEventScope.waitForStationaryRelease(down: PointerInputChange): Boolean {
    while (true) {
        val finger = awaitPointerEvent().changes.singleOrNull() ?: return false
        if (finger.id != down.id || finger.isConsumed ||
            (finger.position - down.position).getDistance() > viewConfiguration.touchSlop) return false
        if (!finger.pressed) return finger.changedToUp()
    }
}

@Composable
fun TerritoryMap(
    ui: FieldState, group: Int?, selection: Area?, pin: Point?, position: Fix?,
    camera: Camera, picking: Boolean, onPick: (Point) -> Unit,
    onZoneHold: (Int) -> Unit, onTerritoryHold: (Int) -> Unit, modifier: Modifier = Modifier,
    overlayHeight: Float = 0f, bottomInset: Float = 0f, toolHeight: Float = 164f,
    layer: MapLayer = MapLayer.Offline, unavailable: () -> Unit = {},
    detailNumber: Int? = null
) {
    val atlas = ui.atlas
    val art = remember(atlas) { Drawing(atlas) }
    val frame = selection?.shape ?: atlas.zones[group]?.shape ?: atlas.extent
    val focus = frame.middle
    val key = "$group/${selection?.number}/${camera.reset}"
    var x by rememberSaveable(key) { mutableFloatStateOf(focus.x) }
    var y by rememberSaveable(key) { mutableFloatStateOf(focus.y) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    fun pixelsPerMetre(w: Float, h: Float) = camera.zoom *
        min(w/frame.width, h/frame.height) * if (selection == null) .86f else .76f

    fun showZones(scale: Float) = group == null && selection == null && scale < .21f

    val latestPick by rememberUpdatedState(onPick)
    val latestTerritoryHold by rememberUpdatedState(onTerritoryHold)
    val latestZoneHold by rememberUpdatedState(onZoneHold)
    val haptics = LocalHapticFeedback.current
    val dark = LocalDark.current
    val land = if (dark) Color(0xff21293b) else Color(0xffedf0f2)
    val street = if (dark) Color(0xff38435b) else Color.White
    val major = if (dark) Color(0xff756343) else Color(0xfffff4cf)
    val lineEdge = if (dark) Color(0xff151a2a) else Color.White
    val textInk = Ink
    val primary = Primary
    val surface = Paper
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    var projection by remember(layer != MapLayer.Offline) { mutableStateOf<MapProjection?>(null) }
    fun localPoint(pos: Offset, w: Float, h: Float): Point {
        val view = projection
        val k = pixelsPerMetre(w,h)
        return Point((view?.center?.x ?: x) + (pos.x-w/2)/(view?.scaleX ?: k),
            (view?.center?.y ?: y) + (pos.y-h/2)/(view?.scaleY ?: k))
    }
    fun inspect(pos: Offset, width: Float, height: Float) {
        // Visible labels take precedence over the polygon underneath. On the
        // overview the polygons are still reachable before numbers appear.
        val zoneLabel = art.zoneLabels.entries.firstOrNull { it.value.contains(pos.x, pos.y) }
        if (zoneLabel != null) {
            latestZoneHold(zoneLabel.key)
        } else {
            val point = localPoint(pos, width, height)
            val target = art.numbers.numberAt(pos)
                ?: atlas.areas.values.firstOrNull { it.shape.contains(point) }?.number
            if (target == null) return
            latestTerritoryHold(target)
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    fun currentTarget(): MapTarget? {
        if (canvasSize == IntSize.Zero) return null
        return MapTarget(Point(x, y), pixelsPerMetre(canvasSize.width.toFloat(), canvasSize.height.toFloat()) / density)
    }
    LaunchedEffect(camera, key, density) {
        snapshotFlow { currentTarget() }.collect { camera.lastTarget = it }
    }
    if (layer != MapLayer.Offline) {
        GoogleBaseMap(layer, target = { currentTarget() }, onProjection = { projection = it }, unavailable = unavailable)
    }
    Canvas(modifier.clipToBounds()
        .onSizeChanged { canvasSize = it }
        .onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || canvasSize == IntSize.Zero) return@onKeyEvent false
            val w = canvasSize.width.toFloat()
            val h = canvasSize.height.toFloat()
            val step = 48 * density / pixelsPerMetre(w, h)
            when (event.key) {
                Key.DirectionLeft -> x = max(x - step, atlas.extent.left - 300)
                Key.DirectionRight -> x = min(x + step, atlas.extent.right + 300)
                Key.DirectionUp -> y = max(y - step, atlas.extent.top - 300)
                Key.DirectionDown -> y = min(y + step, atlas.extent.bottom + 300)
                Key.Equals, Key.Plus -> camera.zoomBy(1.4f)
                Key.Minus -> camera.zoomBy(1f/1.4f)
                Key.Enter -> if (!picking) inspect(Offset(w/2,h/2), w, h)
                else -> return@onKeyEvent false
            }
            true
        }
        .focusable()
        .pointerInput(camera) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Scroll) {
                        val wheel = event.changes.first()
                        camera.zoomBy(1.2f.pow(-wheel.scrollDelta.y.coerceIn(-3f,3f)))
                        wheel.consume()
                    }
                }
            }
        }
        .semantics {
            contentDescription = if (picking) "Kigali territory map. Tap inside the territory to set a walking start."
                else "Kigali territory map. Pan or pinch to explore. Hold a territory for details or a zone name to zoom."
        }
        .pointerInput(key) {
            detectTransformGestures { center, pan, factor, _ ->
                val old = pixelsPerMetre(size.width.toFloat(),size.height.toFloat())
                camera.zoomBy(factor)
                val next = pixelsPerMetre(size.width.toFloat(),size.height.toFloat())
                x = (x - pan.x/next + (center.x-size.width/2f)*(1f/old-1f/next))
                    .coerceIn(atlas.extent.left-300, atlas.extent.right+300)
                y = (y - pan.y/next + (center.y-size.height/2f)*(1f/old-1f/next))
                    .coerceIn(atlas.extent.top-300, atlas.extent.bottom+300)
            }
        }
        .pointerInput(key, picking, layer) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (picking) {
                    if (!waitForStationaryRelease(down)) return@awaitEachGesture
                } else {
                    // Only a timeout is a hold. Both a quick release and a cancelled
                    // gesture leave the current map and selection untouched.
                    val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        waitForStationaryRelease(down)
                    }
                    if (ended != null) return@awaitEachGesture
                }
                val pos = down.position
                if (picking) {
                    latestPick(localPoint(pos, size.width.toFloat(), size.height.toFloat()))
                } else inspect(pos, size.width.toFloat(), size.height.toFloat())
            }
        }
    ) {
        val canvas = drawContext.canvas.nativeCanvas
        val w = size.width
        val h = size.height
        val projected = projection
        if (projected == null) drawRect(land)
        val cxMetres = projected?.center?.x ?: x
        val cyMetres = projected?.center?.y ?: y
        val k = projected?.scaleX ?: pixelsPerMetre(w,h)
        val ky = projected?.scaleY ?: k
        val unit = density/k
        val overview = showZones(k/density)
        val highlighted = detailNumber ?: selection?.number
        val bounds = RectF(cxMetres-w/(2*k),cyMetres-h/(2*ky),cxMetres+w/(2*k),cyMetres+h/(2*ky))
        fun Outline.visible() = left <= bounds.right && right >= bounds.left &&
            top <= bounds.bottom && bottom >= bounds.top
        val brush = art.brush
        fun fill(color: Color) {
            brush.style = Paint.Style.FILL
            brush.color = color.toArgb()
        }
        fun stroke(color: Color, width: Float) {
            brush.style = Paint.Style.STROKE
            brush.color = color.toArgb()
            brush.strokeWidth = width*unit
        }
        canvas.withSave {
            translate(w/2,h/2)
            this.scale(k,ky)
            translate(-cxMetres,-cyMetres)
            if (projected == null) for ((road,path) in art.roads) {
                if (!road.shape.visible()) continue
                if (road.arterial) {
                    stroke(if (dark) street else Color(0xffdcd4c3), 5f)
                    drawPath(path,brush)
                }
                stroke(if (road.arterial) major else street,
                    if (road.arterial) 4f else if (overview) 1f else 2.5f)
                drawPath(path,brush)
            }
            for ((id,zone) in atlas.zones) {
                if (!zone.shape.visible()) continue
                val path = art.zones.getValue(id)
                val color = zoneColor(id)
                fill(color.copy(alpha = if (overview) (if (projected == null) .40f else .24f) else if (group == id) .14f else .055f))
                drawPath(path,brush)
                stroke(lineEdge,4f)
                drawPath(path,brush)
                stroke(color,2f)
                drawPath(path,brush)
            }
            if (!overview || detailNumber != null) for ((id,area) in atlas.areas) {
                if ((overview && id != detailNumber) || !area.shape.visible()) continue
                val path = art.areas.getValue(id)
                val selected = highlighted == id
                val active = selected || area.group == group || group == null
                val ink = if (selected) primary else zoneColor(area.group)
                fill(ink.copy(alpha = if (selected) .26f else if (active) .095f else .02f))
                drawPath(path,brush)
                stroke(ink.copy(alpha = if (active) .88f else .4f),if (selected) 3f else 1.2f)
                drawPath(path,brush)
            }
        }

        fun sx(p: Point) = (p.x-cxMetres)*k+w/2
        fun sy(p: Point) = (p.y-cyMetres)*ky+h/2
        val taken = mutableListOf<RectF>()
        val text = art.text
        fun leader(from: Offset, to: Offset) {
            stroke(Color.White, 3f*k)
            canvas.drawLine(from.x, from.y, to.x, to.y, brush)
            stroke(Color(0xff22253c), 1.1f*k)
            canvas.drawLine(from.x, from.y, to.x, to.y, brush)
            fill(Color.White)
            canvas.drawCircle(from.x, from.y, 3.5f*density, brush)
            fill(Color(0xff22253c))
            canvas.drawCircle(from.x, from.y, 2.2f*density, brush)
        }

        fun badge(label: String, rect: RectF, background: Color, foreground: Color) {
            taken += rect
            val radius = rect.height()/2
            stroke(if (dark) Color(0xff47516b) else if (background == surface) Color(0xffd9dbea) else Color.White, 3f*k)
            canvas.drawRoundRect(rect, radius, radius, brush)
            fill(background)
            canvas.drawRoundRect(rect, radius, radius, brush)
            text.color = foreground.toArgb()
            canvas.drawText(label, rect.centerX(), rect.centerY()-(text.descent()+text.ascent())/2, text)
        }

        fun selectedBadge(label: String, rect: RectF) {
            taken += rect
            val radius = rect.height() / 2
            val halo = RectF(rect).apply { inset(-2.5f * density, -2.5f * density) }
            val haloRadius = halo.height() / 2
            stroke(primary.copy(alpha = if (dark) .45f else .28f), 4f * k)
            canvas.drawRoundRect(halo, haloRadius, haloRadius, brush)
            stroke(primary, 2.5f * k)
            canvas.drawRoundRect(rect, radius, radius, brush)
            val fillColor = if (dark) Color.White else Color(0xff1b2035)
            val textColor = if (dark) Color(0xff1b2035) else Color.White
            fill(fillColor)
            canvas.drawRoundRect(rect, radius, radius, brush)
            text.color = textColor.toArgb()
            canvas.drawText(label, rect.centerX(), rect.centerY() - (text.descent() + text.ascent()) / 2, text)
        }

        art.zoneLabels.clear()
        art.numbers = emptyList()
        if (overview) {
            text.textSize = 12*density
            for (zone in atlas.zones.values) {
                val at = Offset(sx(zone.label), sy(zone.label))
                if (at.x !in 0f..w || at.y !in 0f..h) continue
                val rx = text.measureText(zone.name)/2 + 7*density
                val ry = 13*density
                val separate = w > 2*rx+12*density && h > (overlayHeight+bottomInset+64)*density
                val cx = if (separate) at.x.coerceIn(rx+6*density,w-rx-6*density) else at.x
                val dy = if (zone.number % 2 == 1) -57 else 57
                val cy = if (separate) (at.y+dy*density).coerceIn((overlayHeight+16)*density,h-(32+bottomInset)*density) else at.y
                val rect = RectF(cx-rx,cy-ry,cx+rx,cy+ry)
                if (taken.any { RectF.intersects(it,rect) }) continue
                if (separate) leader(at,Offset(cx,cy))
                art.zoneLabels[zone.number] = rect
                badge(zone.name, rect, Color(0xff22253c), Color.White)
            }
        } else {
            val candidates = ArrayList<NumberLabel>()
            fun measure(area: Area) {
                val at = Offset(sx(area.label), sy(area.label))
                if (at.x !in 0f..w || at.y !in 0f..h) return
                val selected = area.number == highlighted
                text.textSize = (if (selected) 12 else 11)*density
                candidates += numberLabel(area.number, at, text.measureText(area.number.toString()), density, selected)
            }
            highlighted?.let { atlas.areas[it]?.let(::measure) }
            for (area in atlas.areas.values) {
                if (area.number != highlighted && (group == null || group == area.group)) measure(area)
            }
            val numbers = layoutNumbers(
                candidates, w, h, density, spread = group != null,
                pin = pin?.let { Offset(sx(it), sy(it)) }, topInset = overlayHeight,
                controls = toolHeight, bottomInset = bottomInset
            )
            art.numbers = numbers
            // Draw every connector first so it cannot strike through any number.
            for (label in numbers) {
                val center = label.bounds.center
                if ((center - label.anchor).getDistance() > 12*density) leader(label.anchor,center)
            }
            var focusLabel: NumberLabel? = null
            for (label in numbers) {
                val (id, _, boundsOnScreen) = label
                if (id == highlighted) {
                    focusLabel = label
                    continue
                }
                val status = ui.status(id)
                val background = if (status == Status.Available) surface else status.markerColor
                text.textSize = 11 * density
                val rect = boundsOnScreen.deflate(1.5f * density)
                badge(id.toString(), RectF(rect.left, rect.top, rect.right, rect.bottom),
                    background, if (background == surface) textInk else Color.White)
            }
            focusLabel?.let { (id, _, boundsOnScreen) ->
                text.textSize = 12 * density
                val rect = boundsOnScreen.deflate(1.5f * density)
                selectedBadge(id.toString(), RectF(rect.left, rect.top, rect.right, rect.bottom))
            }
        }
        if (projected == null && k/density > .52f) {
            text.textSize = 10*density
            val seen = mutableSetOf<String>()
            for ((r,_) in art.roads) {
                if (!r.shape.visible() || r.name.isBlank() || r.name in seen) continue
                val pts = r.shape.points
                val i = (1 until pts.size).maxByOrNull { pts[it].distance(pts[it-1]) } ?: continue
                val a=pts[i-1]
                val b=pts[i]
                val cx=(sx(a)+sx(b))/2
                val cy=(sy(a)+sy(b))/2
                val length = text.measureText(r.name)
                val angle = ((atan2(b.y-a.y,b.x-a.x)*180f/PI).toFloat()+270)%180-90
                val halfH = abs(sin(angle * PI / 180.0)).toFloat() * length / 2 + 10 * density
                if (cx !in 0f..w || cy - halfH < overlayHeight * density ||
                    cy + halfH > h - bottomInset * density || a.distance(b)*k < length*.75f) continue
                val rect = RectF(cx-length/2,cy-10*density,cx+length/2,cy+10*density)
                if (taken.any { RectF.intersects(rect,it) }) continue
                taken += rect
                seen += r.name
                val textBaseline = 3f * density
                canvas.withSave {
                    translate(cx,cy)
                    rotate(angle)
                    text.style = Paint.Style.STROKE
                    text.strokeWidth = textBaseline
                    text.color = land.toArgb()
                    drawText(r.name,0f,textBaseline,text)
                    text.style = Paint.Style.FILL
                    text.color = textInk.toArgb()
                    drawText(r.name,0f,textBaseline,text)
                }
            }
        }
        if (h > (150+bottomInset)*density && w > 180*density) {
            val metres = listOf(1,2,5,10,20,50,100,200,500,1000,2000,5000)
                .lastOrNull { it*k <= 92*density } ?: 1
            val left = 14*density
            val right = left + metres*k
            val base = h - (bottomInset + if (projected == null) 43 else 56)*density
            val label = if (metres < 1000) "$metres m" else "${metres/1000} km"
            text.textSize = 11*density
            text.color = textInk.toArgb()
            val end = max(right,left+text.measureText(label))
            fill(surface.copy(alpha=.92f))
            canvas.drawRoundRect(left-6*density,base-21*density,end+6*density,base+5*density,5*density,5*density,brush)
            canvas.drawText(label,(left+end)/2,base-7*density,text)
            stroke(textInk,1.5f*k)
            canvas.drawLine(left,base,right,base,brush)
            canvas.drawLine(left,base,left,base-3*density,brush)
            canvas.drawLine(right,base,right,base-3*density,brush)
        }
        position?.let { fix ->
            fill(Color(0x293776ff))
            canvas.drawCircle(sx(fix.at),sy(fix.at),fix.accuracy*k,brush)
            fill(Color.White)
            canvas.drawCircle(sx(fix.at),sy(fix.at),10*density,brush)
            fill(Color(0xff1976ec))
            canvas.drawCircle(sx(fix.at),sy(fix.at),7*density,brush)
        }
        pin?.let {
            fill(Color.White)
            canvas.drawCircle(sx(it),sy(it),11*density,brush)
            fill(Color(0xffd94e35))
            canvas.drawCircle(sx(it),sy(it),8*density,brush)
            fill(Color.White)
            canvas.drawCircle(sx(it),sy(it),3*density,brush)
        }
    }
    if (layer != MapLayer.Offline && projection == null) {
        Box(Modifier.fillMaxSize()) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = overlayHeight.dp))
            androidx.compose.material3.Text("Loading Google map…  ·  © OpenStreetMap contributors",
                Modifier.align(Alignment.BottomStart).background(Paper).padding(3.dp),
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = Muted)
        }
    }
}
