package rw.ifasi3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun MapHeader(
    zone: Zone?, area: Area?, backLabel: String, up: () -> Unit, search: () -> Unit,
    floating: Boolean
) {
    Surface(shape = RoundedCornerShape(16.dp), shadowElevation = if (floating) 3.dp else 0.dp, color = Paper) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (zone == null) {
                Box(Modifier.padding(horizontal = 10.dp).size(30.dp)) {
                    Icon(painterResource(R.drawable.ifasi_header_map), null,
                        Modifier.matchParentSize(), tint = Color.Unspecified)
                    Icon(painterResource(R.drawable.ifasi_header_pin), null,
                        Modifier.matchParentSize(), tint = if (LocalDark.current) Color(0xffa5f3d4) else Color.Unspecified)
                }
            } else IconButton(onClick = up) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, backLabel) }
            Row(Modifier.weight(1f).heightIn(min = Compact.touch)
                .clickable(role = Role.Button, onClick = search)
                .semantics { contentDescription = "Search territories" },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(area?.let { "Territory ${it.number}" } ?: zone?.name ?: "Ifasi 3",
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (area != null) zone?.name.orEmpty() else "Search territories",
                        style = MaterialTheme.typography.bodySmall, color = Muted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Outlined.Search, null, Modifier.size(21.dp), tint = Muted)
            }
            AppearanceButton()
        }
    }
}

@Composable
internal fun ZoneChips(atlas: Atlas, group: Int?, select: (Int?) -> Unit) {
    val chips = rememberLazyListState()
    LaunchedEffect(group) { chips.scrollToItem(((group ?: 0) - 1).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth(), state = chips, contentPadding = PaddingValues(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item { CompactChip("All", group == null) { select(null) } }
        items(atlas.zones.values.toList(), key = { it.number }) { z ->
            CompactChip(z.name, z.number == group, zoneColor(z.number)) { select(z.number) }
        }
    }
}

@Composable
internal fun CompactChip(label: String, active: Boolean, dot: Color? = null, onClick: () -> Unit) {
    Box(Modifier.sizeIn(minWidth = Compact.touch, minHeight = Compact.touch)
        .semantics { selected = active }.clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Surface(color = if (active) Primary else Paper, shape = CircleShape, shadowElevation = 2.dp) {
            Row(Modifier.sizeIn(minWidth = 48.dp, minHeight = 32.dp).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                if (!active && dot != null) Box(Modifier.size(8.dp).background(dot, CircleShape))
                Text(label, color = if (active) MaterialTheme.colorScheme.onPrimary else Ink,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun MapTools(
    full: Boolean, picking: Boolean, wide: Boolean, changeFull: () -> Unit,
    locate: () -> Unit, tracking: Boolean, customLayer: Boolean,
    camera: Camera, layers: () -> Unit, modifier: Modifier
) {
    Column(modifier.padding(end = 6.dp, bottom = 12.dp).verticalScroll(rememberScrollState())) {
        @Composable fun control(icon: ImageVector, label: String, active: Boolean? = null, click: () -> Unit) {
            val highlighted = active == true
            val stateModifier = if (active != null) Modifier.semantics { selected = active } else Modifier
            Box(Modifier.size(Compact.touch).then(stateModifier).clickable(role = Role.Button, onClick = click),
                contentAlignment = Alignment.Center) {
                Surface(Modifier.size(40.dp), shape = Compact.card,
                    color = if (highlighted) PrimaryContainer else Paper, shadowElevation = 2.dp) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, label, Modifier.size(21.dp), tint = if (highlighted) Primary else Ink)
                    }
                }
            }
        }
        control(Icons.Outlined.Layers, "Map layers", active = customLayer, click = layers)
        if (wide) {
            control(Icons.Outlined.Add, "Zoom in") { camera.zoomBy(1.5f) }
            control(Icons.Outlined.Remove, "Zoom out") { camera.zoomBy(1f / 1.5f) }
        }
        if (!picking) {
            if (full) control(Icons.Outlined.FullscreenExit, "Restore controls", click = changeFull)
            else control(Icons.Outlined.Fullscreen, "Full map", click = changeFull)
        }
        control(Icons.Outlined.MyLocation, "Toggle my location", active = tracking, click = locate)
        control(Icons.Outlined.CenterFocusStrong, "Fit map", click = camera::fit)
    }
}

@Composable
internal fun TerritorySummary(
    ui: FieldState, zone: Zone?, showHandle: Boolean, openList: () -> Unit
) {
    val sections = ui.atlas.areas.values.filter { zone == null || zone.number == it.group }
    var available = 0
    var assigned = 0
    var soon = 0
    var late = 0
    for (a in sections) when (ui.status(a.number)) {
        Status.Available -> available++
        Status.Assigned -> assigned++
        Status.Soon -> soon++
        Status.Late -> late++
    }
    val used = sections.size - available
    val minSegment = sections.size * 0.04f
    val latestOpen by rememberUpdatedState(openList)
    val swipeUp = if (!showHandle) Modifier else Modifier.pointerInput(Unit) {
        var dragged = 0f
        var triggered = false
        detectVerticalDragGestures(
            onDragStart = { dragged = 0f; triggered = false },
            onVerticalDrag = { _, amount ->
                dragged += amount
                if (!triggered && dragged < -24f) {
                    triggered = true
                    latestOpen()
                }
            }
        )
    }
    Column(
        Modifier.fillMaxWidth()
            .then(swipeUp)
            .clickable(role = Role.Button, onClickLabel = "Show territory list", onClick = openList)
            .padding(top = if (showHandle) 6.dp else 4.dp, bottom = if (showHandle) 8.dp else 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showHandle) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp, 3.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape))
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${sections.size} territories", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "$available free",
                        style = MaterialTheme.typography.bodySmall,
                        color = Status.Available.tint,
                        fontWeight = FontWeight.SemiBold
                    )
                    when {
                        late > 0 -> Text("·  $late overdue", style = MaterialTheme.typography.bodySmall,
                            color = Status.Late.tint, fontWeight = FontWeight.SemiBold)
                        soon > 0 -> Text("·  $soon due soon", style = MaterialTheme.typography.bodySmall,
                            color = Status.Soon.tint, fontWeight = FontWeight.SemiBold)
                        used > 0 -> Text("·  $used in use", style = MaterialTheme.typography.bodySmall,
                            color = Status.Assigned.tint, fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(3.5.dp).clip(CircleShape),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (available > 0) Box(Modifier.weight(available.toFloat()).fillMaxHeight()
                        .background(Status.Available.tint.copy(alpha = 0.35f)))
                    if (assigned > 0) Box(Modifier.weight(maxOf(assigned.toFloat(), minSegment)).fillMaxHeight()
                        .background(Status.Assigned.tint))
                    if (soon > 0) Box(Modifier.weight(maxOf(soon.toFloat(), minSegment)).fillMaxHeight()
                        .background(Status.Soon.tint))
                    if (late > 0) Box(Modifier.weight(maxOf(late.toFloat(), minSegment)).fillMaxHeight()
                        .background(Status.Late.tint))
                }
            }
            Box(
                Modifier.size(32.dp).background(PrimaryContainer, CircleShape)
                    .semantics { contentDescription = "Show territory list" },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.KeyboardArrowUp, null, Modifier.size(20.dp), tint = Primary)
            }
        }
    }
}

@Composable
internal fun ZoneRow(ui: FieldState, zone: Zone, open: () -> Unit) {
    val areas = ui.atlas.areas.values.filter { it.group == zone.number }
    val used = areas.count { it.number in ui.open }
    val color = zoneColor(zone.number)
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open)
        .heightIn(min = Compact.touch).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(color, CircleShape))
        Text(zone.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        LinearProgressIndicator(progress = { used.toFloat() / areas.size }, modifier = Modifier.width(52.dp),
            color = color, trackColor = MaterialTheme.colorScheme.surfaceVariant)
        Text("$used / ${areas.size} in use", style = MaterialTheme.typography.bodySmall, color = Muted)
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = Muted)
    }
}

@Composable
internal fun WideMapPanel(
    ui: FieldState, zone: Zone?, area: Area?, header: @Composable () -> Unit,
    summary: @Composable () -> Unit, chooseGroup: (Int?) -> Unit, select: (Int?) -> Unit
) {
    Surface(Modifier.width(312.dp).fillMaxHeight(), color = Paper) {
        val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Top + WindowInsetsSides.Bottom).asPaddingValues()
        LazyColumn(contentPadding = PaddingValues(
            start = Compact.gutter, end = Compact.gutter,
            top = 8.dp + insets.calculateTopPadding(),
            bottom = 8.dp + insets.calculateBottomPadding()
        ), verticalArrangement = Arrangement.spacedBy(Compact.gap)) {
            item { header() }
            item { summary() }
            if (area != null) {
                item { Text("History", style = MaterialTheme.typography.titleMedium) }
                val log = ui.log.filter { it.area == area.number }
                if (log.isEmpty()) item { Text("No assignments yet", color = Muted) }
                items(log, key = { it.id }) { HistoryRow(ui, it) }
            } else if (zone == null) {
                item { Text("Zones", style = MaterialTheme.typography.titleMedium) }
                items(ui.atlas.zones.values.toList(), key = { it.number }) { z ->
                    ZoneRow(ui, z) { chooseGroup(z.number) }
                    HorizontalDivider()
                }
            } else {
                items(ui.atlas.areas.values.filter { it.group == zone.number }, key = { it.number }) { a ->
                    TerritoryRow(ui, a) { select(a.number) }
                }
            }
        }
    }
}
