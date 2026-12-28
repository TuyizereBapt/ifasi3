@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package rw.ifasi3

import android.widget.Toast
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.core.net.toUri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

@Composable
fun MapScreen(
    ui: FieldState, model: FieldModel, selectedGroup: Int?, selectedNumber: Int?,
    layer: MapLayer, onLayer: (MapLayer) -> Unit, position: PositionState,
    onGroup: (Int?) -> Unit, show: (Int?) -> Unit,
    wide: Boolean, full: Boolean, setFull: (Boolean) -> Unit,
    backLabel: String = if (selectedNumber != null) "Back to zone" else "Back to overview"
) {
    // A long press inspects a territory without changing the map underneath.
    var detailNumber by rememberSaveable(selectedGroup, selectedNumber) { mutableStateOf<Int?>(null) }
    var pickingNumber by rememberSaveable(selectedGroup, selectedNumber) { mutableStateOf<Int?>(null) }
    val picking = pickingNumber != null
    val number = pickingNumber ?: selectedNumber
    val area = ui.atlas.areas[number]
    val group = area?.group ?: selectedGroup
    val zone = ui.atlas.zones[group]
    val savingStart by model.savingStart.collectAsStateWithLifecycle()
    val entry = ui.starts[number]
    val road = remember(area, ui.atlas) { area?.let(ui.atlas::nearbyRoad) }
    val camera = rememberSaveable(group, number, saver = Camera.saver) { Camera() }
    val context = LocalContext.current
    val (fix, tracking, toggleLocation) = position
    var layers by rememberSaveable { mutableStateOf(false) }
    var failedLayer by rememberSaveable { mutableStateOf<MapLayer?>(null) }
    fun external(choice: MapLayer) {
        val target = camera.lastTarget ?: return
        layers = false
        failedLayer = null
        try {
            val url = target.externalUrl(choice).toUri()
            context.startActivity(Intent(Intent.ACTION_VIEW, url))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Install Google Maps or a web browser.", Toast.LENGTH_LONG).show()
        }
    }
    failedLayer?.let { failed ->
        AlertDialog(onDismissRequest = { failedLayer = null },
            title = { Text("Google map unavailable") },
            text = { Text("Showing offline streets. Check your connection or the Maps key for this app. You can also open this area separately without Ifasi’s boundaries.") },
            confirmButton = { TextButton(onClick = { external(failed) }) { Text("Open Google Maps") } },
            dismissButton = { TextButton(onClick = { failedLayer = null }) { Text("Stay offline") } })
    }
    if (layers) LayerPicker(layer, dismiss = { layers = false }, external = ::external) {
        onLayer(it)
        layers = false
    }
    var list by rememberSaveable { mutableStateOf(false) }
    var onlyZone by rememberSaveable { mutableStateOf(false) }
    fun browse() {
        onlyZone = group != null
        list = true
    }
    var pendingX by rememberSaveable(number) { mutableStateOf<Float?>(null) }
    var pendingY by rememberSaveable(number) { mutableFloatStateOf(0f) }
    val proposed = pendingX?.let { Point(it,pendingY) }
    fun up() {
        when {
            full -> setFull(false)
            picking -> { pickingNumber = null; pendingX = null }
            area != null -> show(null)
            else -> onGroup(null)
        }
    }
    val focusGroup: (Int?) -> Unit = { id ->
        if (group == id) camera.fit()
        onGroup(id)
    }
    BackHandler(full || area != null || group != null || picking) { up() }
    val header: @Composable () -> Unit = {
        MapHeader(zone, area, backLabel, ::up, { onlyZone = false; list = true }, floating = !wide)
    }
    val guidance: @Composable () -> Unit = {
        if (fix != null) {
            val guidance = ui.atlas.guidance(fix, area, entry?.point())
            Text("${guidance.message}  ·  GPS ±${fix.accuracy.roundToInt()} m",fontSize=13.sp,color=Primary)
            guidance.metresToStart?.let { Text("$it m to start in a straight line",fontSize=13.sp) }
        } else if (tracking) {
            Text("Finding your position…", fontSize = 13.sp, color = Muted)
        }
    }
    val summary: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            guidance()
            when {
                picking && area != null -> {
                    Text("Choose a walking start",fontWeight=FontWeight.Bold)
                    Text("Tap a public access point you know inside this territory. Pinch to zoom.",style=MaterialTheme.typography.bodySmall,color=Muted)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick=::up, shape = Compact.card, contentPadding = Compact.buttonPadding) { Text("Cancel") }
                        Button(enabled=proposed!=null && !savingStart, shape = Compact.card, contentPadding = Compact.buttonPadding, onClick={
                            if (proposed != null) model.start(area, proposed)
                            up()
                            if (selectedNumber != area.number) show(area.number)
                        }) { Text("Save start") }
                    }
                }
                area != null -> {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(ui.holderNames(area.number) ?: road?.let { "Near ${it.name}" } ?: "No publisher assigned",style=MaterialTheme.typography.titleMedium,
                                fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                            Text(ui.open[number]?.let { "Due ${date(it.due)}" } ?: if (entry != null) "Walking start saved" else "No walking start yet",color=Muted,style=MaterialTheme.typography.bodySmall)
                        }
                        StatusPill(ui.status(area.number))
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick={detailNumber=area.number}, shape = Compact.card,
                            contentPadding = Compact.buttonPadding, modifier=Modifier.weight(1f)) { Text("Details") }
                        Button(enabled = !savingStart, shape = Compact.card, contentPadding = Compact.buttonPadding, onClick = {
                            if (entry == null) pickingNumber = area.number
                            else if (entry == model.confirmedStart(area.number)) walk(context,entry)
                        },
                            modifier=Modifier.weight(1.28f)) {
                            Icon(Icons.AutoMirrored.Outlined.DirectionsWalk,null,Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (savingStart) "Saving…" else if (entry == null) "Set start" else "Navigate")
                        }
                    }
                }
                else -> TerritorySummary(ui, zone, showHandle = !wide, openList = ::browse)
            }
        }
    }
    Row(Modifier.fillMaxSize()) {
        if (wide && !full) {
            key(group, number) {
                WideMapPanel(ui, zone, area, header, summary, focusGroup, show)
            }
            VerticalDivider()
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val showHeader = !full && !wide && !picking
                val showChips = !full && area == null
                val zoomButtons = wide && maxHeight >= 340.dp
                val density = LocalDensity.current
                val topBarInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                val mapTopInsetDp = with(density) { topBarInsets.getTop(this).toDp().value }
                val mapBottomInsets = if (full || wide) {
                    WindowInsets.navigationBars.union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                } else WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                val mapBottomInsetDp = with(density) { mapBottomInsets.getBottom(this).toDp().value }
                val top = mapTopInsetDp + (if (showHeader) 62f else 0f) + (if (showChips) 48f else 0f)
                val tools = (if (picking) 3 else 4) + (if (zoomButtons) 2 else 0)
                // Saved camera coordinates only belong to this zone and territory.
                key(group, number) {
                    TerritoryMap(ui, group, area, proposed ?: entry?.point(), fix, camera, picking, { p ->
                        if (area != null && area.shape.contains(p)) {
                            pendingX = p.x
                            pendingY = p.y
                        } else {
                            pendingX = null
                            Toast.makeText(context,"Tap within the highlighted boundary.",Toast.LENGTH_SHORT).show()
                        }
                    }, onZoneHold = { focusGroup(it) }, onTerritoryHold = { detailNumber = it },
                        detailNumber = detailNumber,
                        layer = layer, unavailable = {
                            failedLayer = layer
                            onLayer(MapLayer.Offline)
                        }, modifier = Modifier.fillMaxSize(), overlayHeight = top,
                        bottomInset = mapBottomInsetDp, toolHeight = tools * 48f + 18f)
                }
                if (mapTopInsetDp > 0f) {
                    Spacer(Modifier.fillMaxWidth().height(mapTopInsetDp.dp + 12.dp)
                        .background(Brush.verticalGradient(listOf(Paper.copy(alpha = .78f), Color.Transparent))))
                }
                if (showHeader || showChips) {
                    Column(Modifier.fillMaxWidth().windowInsetsPadding(topBarInsets)) {
                        if (showHeader) Box(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp)) { header() }
                        if (showChips) ZoneChips(ui.atlas, group, focusGroup)
                    }
                }
                MapTools(full, picking, zoomButtons, { setFull(!full) }, toggleLocation,
                    tracking = tracking, customLayer = layer != MapLayer.Offline,
                    camera = camera, layers = { layers = true },
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .windowInsetsPadding(mapBottomInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.End)))
                if (full && (fix != null || tracking)) {
                    Surface(Modifier.align(Alignment.TopCenter).windowInsetsPadding(topBarInsets).padding(10.dp),
                        shape = Compact.card) {
                        Column(Modifier.padding(8.dp)) { guidance() }
                    }
                }
                if (!full && !picking && area == null && group == null && camera.zoom <= 1f && maxHeight > 400.dp && maxWidth >= 320.dp) {
                    Surface(Modifier.align(Alignment.BottomCenter)
                        .windowInsetsPadding(mapBottomInsets.only(WindowInsetsSides.Bottom))
                        .padding(bottom = 72.dp),
                        color = Paper.copy(alpha = .93f), shape = CircleShape, shadowElevation = 1.dp) {
                        Text("Hold a territory for details", Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                }
                if (layer == MapLayer.Offline) Text("© OpenStreetMap contributors", fontSize = 10.sp, color = Muted,
                    modifier = Modifier.align(Alignment.BottomStart)
                        .windowInsetsPadding(mapBottomInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Start))
                        .background(Paper.copy(alpha=.9f)).padding(3.dp))
            }
            if (!wide && !full) {
                Surface(shape = Compact.sheet, shadowElevation = 4.dp, color = Paper) {
                    Column(Modifier.fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .heightIn(max = if (area == null) 120.dp else 176.dp)
                        .verticalScroll(rememberScrollState()).padding(
                            horizontal = Compact.gutter,
                            vertical = if (area == null && !picking) 0.dp else Compact.gap
                        )) {
                        summary()
                    }
                }
            }
        }
    }
    if (list) Directory(ui, zone, onlyZone, { onlyZone = it }, { list=false }) { list=false;show(it) }
    ui.atlas.areas[detailNumber]?.let { target ->
        val targetRoad = remember(ui.atlas, target) { ui.atlas.nearbyRoad(target) }
        Detail(ui, target, targetRoad, model, close = { detailNumber = null },
            zoom = {
                detailNumber = null
                setFull(false)
                if (target.number == number) camera.fit() else show(target.number)
            },
            pick = {
                detailNumber = null
                setFull(false)
                pickingNumber = target.number
            })
    }
}

@Composable
internal fun Directory(
    ui: FieldState, zone: Zone?, onlyZone: Boolean, scopeToZone: (Boolean) -> Unit,
    close: () -> Unit, initialStatus: Status? = null, assigningTo: Publisher? = null, select: (Int) -> Unit
) {
    var search by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf<Status?>(initialStatus) }
    val scope = zone?.takeIf { onlyZone }
    val result = ui.filtered(search, if (assigningTo != null) Status.Available else status, scope?.number)
    ModalBottomSheet(shape = Compact.sheet, onDismissRequest=close, sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=Mist) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.92f).padding(horizontal=Compact.gutter),
            verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (assigningTo != null) "Choose a territory" else if (result.size == 1) "1 territory" else "${result.size} territories",
                        fontSize=18.sp, fontWeight=FontWeight.Bold)
                    Text(if (assigningTo != null) "${result.size} available  ·  ${assigningTo.name}" else scope?.name ?: "All zones",
                        color=Muted, fontSize=13.sp)
                }
                if (zone != null) TextButton(onClick = { scopeToZone(!onlyZone) }) {
                    Text(if (onlyZone) "Search all zones" else "Only ${zone.name}")
                }
            }
            CompactSearchField(
                value = search, onValueChange = { search = it },
                placeholder = if (assigningTo != null) "Number or zone" else "Number, zone or publisher",
                modifier = Modifier.fillMaxWidth()
            )
            if (assigningTo == null) LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                item { CompactChip("All statuses", status == null) { status = null } }
                items(Status.entries) { s ->
                    CompactChip(s.label, status == s) { status = if (status == s) null else s }
                }
            }
            if (result.isEmpty()) Text(when {
                assigningTo != null && search.isBlank() -> "No territories are currently available."
                assigningTo != null -> "No available territories match. Try another number or zone."
                scope != null -> "No matches in ${scope.name}. Try searching all zones."
                status != null -> "No matches with this status. Try All statuses."
                else -> "No matches. Try another number, zone or publisher."
            },color=Muted)
            key(search,status,onlyZone) {
                LazyColumn(Modifier.weight(1f)) {
                    itemsIndexed(result, key = { _, it -> it.number }) { index, area ->
                        val top = if (index == 0) 12.dp else 0.dp
                        val bottom = if (index == result.lastIndex) 12.dp else 0.dp
                        Surface(shape = RoundedCornerShape(top, top, bottom, bottom), color = Paper) {
                            Column {
                                TerritoryRow(ui, area) { select(area.number) }
                                if (index < result.lastIndex) HorizontalDivider(Modifier.padding(start = 56.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(
    ui: FieldState, area: Area, road: RoadHint?, model: FieldModel,
    close: () -> Unit, zoom: () -> Unit, pick: () -> Unit
) {
    val id = area.number
    val record = ui.open[id]
    val entry = ui.starts[id]
    val context = LocalContext.current
    val savingStart by model.savingStart.collectAsStateWithLifecycle()
    var assigning by rememberSaveable { mutableStateOf(false) }
    var releasing by rememberSaveable { mutableStateOf(false) }
    var expected by rememberSaveable { mutableStateOf<Long?>(null) }
    val history = ui.log.filter { it.area == id }
    ModalBottomSheet(shape = Compact.sheet, onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (assigning) Mist else Paper) {
        val title = "${ui.atlas.name(area)}  /  $id"
        if (assigning) {
            AssignmentForm(ui, area, model, expected, cancel = { assigning = false }, close = close)
            return@ModalBottomSheet
        }
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal=16.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=16.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    StatusPill(ui.status(id))
                    IconButton(onClick = zoom) {
                        Icon(Icons.Outlined.CenterFocusStrong, "Zoom to territory", tint = Primary)
                    }
                }
                Text(ui.holderNames(id) ?: "Available for assignment", color = Muted)
                if (record != null) Text("Due ${date(record.due)}", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            item {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(onClick={expected=record?.id;assigning=true}, shape = Compact.card, contentPadding = Compact.buttonPadding) {
                        Text(if (record == null) "Assign territory" else "Reassign")
                    }
                    if (record!=null) OutlinedButton(onClick={expected=record.id;releasing=true},
                        shape = Compact.card, contentPadding = Compact.buttonPadding) { Text("Release") }
                }
            }
            item {
                Text("Walking start",fontWeight=FontWeight.Bold)
                Text(if (entry != null) "A saved pin is used for walking directions."
                    else "Choose a known entrance before getting directions.",color=Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (entry != null) {
                        FilledTonalButton(enabled = !savingStart, shape = Compact.card,
                            contentPadding = Compact.buttonPadding, onClick = {
                            if (entry == model.confirmedStart(id)) walk(context, entry)
                        }) {
                            Icon(Icons.AutoMirrored.Outlined.DirectionsWalk, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (savingStart) "Saving…" else "Navigate")
                        }
                    }
                    TextButton(enabled = !savingStart, onClick = pick) { Text(if (entry != null) "Move start" else "Set on map") }
                    if (entry != null) TextButton(enabled = !savingStart, onClick = { model.start(area, null) }) { Text("Clear start") }
                }
            }
            if (road != null) item {
                Text("Road reference",fontWeight=FontWeight.Bold)
                Text("${road.name} is the closest named road to the territory marker (${road.metres} m). " +
                    "It may be outside the boundary. Check access before setting a start.",color=Muted,fontSize=14.sp)
            }
            item { HorizontalDivider();Text("History",Modifier.padding(top=14.dp),fontWeight=FontWeight.Bold) }
            if (history.isEmpty()) item { Text("No assignments yet",color=Muted) }
            items(history,key={it.id}) { item -> HistoryRow(ui,item) }
        }
    }
    if (releasing && record != null && record.id == expected) {
        ReleaseDialog(ui, record, cancel = { releasing = false }) {
            model.change(id, expected, null, ui.today)
            close()
        }
    }
}
