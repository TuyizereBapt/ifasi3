package rw.ifasi3

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

internal fun dueLabel(due: Long, today: Long): String {
    val diff = due - today
    val prefix = when {
        diff < -1 -> "${-diff} days overdue"
        diff == -1L -> "1 day overdue"
        diff == 0L -> "Due today"
        diff == 1L -> "Due tomorrow"
        else -> "Due in $diff days"
    }
    return "$prefix  ·  ${date(due)}"
}

@Composable
fun HistoryRow(ui: FieldState, record: Assignment) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("${record.area}  ·  ${ui.names(record)}", style=MaterialTheme.typography.titleSmall)
        Text("${date(record.start)}  ·  " +
            (record.returned?.let { "Returned ${date(it)}" } ?: "Due ${date(record.due)}"),
            style=MaterialTheme.typography.bodySmall, color=Muted)
    }
}

@Composable
internal fun ReleaseDialog(ui: FieldState, record: Assignment, cancel: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, title = { Text("Release territory ${record.area}?") },
        text = {
            Text("This will record a return today for ${ui.names(record)} and keep the assignment history.",
                Modifier.verticalScroll(rememberScrollState()))
        },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = confirm) { Text("Release") } })
}

@Composable
fun PersonDialog(person: Publisher?, model: FieldModel, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(person?.name.orEmpty()) }
    AlertDialog(onDismissRequest=close,title={Text(if(person == null) "Add publisher" else "Edit publisher")},
        text={OutlinedTextField(name,{name=it.take(100)},singleLine=true,label={Text("Full name")})},
        confirmButton={TextButton(enabled=name.isNotBlank(),onClick={model.publisher(name,person);close()}) {
            Text("Save")
        }}, dismissButton={TextButton(onClick=close){Text("Cancel")}})
}

@Composable
fun Empty(title: String,caption: String,action: @Composable ()->Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(24.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(title,fontWeight=FontWeight.Bold,fontSize=19.sp)
        Text(caption,color=Muted)
        action()
    }
}

@Composable
fun Dashboard(ui: FieldState, show: (Int) -> Unit) {
    var statusFilter by rememberSaveable { mutableStateOf<Status?>(null) }
    var zoneFilter by rememberSaveable { mutableStateOf<Int?>(null) }
    var local by rememberSaveable { mutableStateOf(false) }
    fun close() {
        statusFilter = null
        zoneFilter = null
    }
    if (statusFilter != null || zoneFilter != null) {
        Directory(ui, ui.atlas.zones[zoneFilter], local, { local = it }, ::close, statusFilter) {
            close()
            show(it)
        }
    }

    Heading("Dashboard", date(ui.today))
    val urgent = ui.open.values.filter { it.due <= ui.today + 7 }.sortedBy { it.due }
    val total = ui.atlas.areas.size
    val available = ui.activePeople.count { it.id !in ui.busy }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fontScale = LocalDensity.current.fontScale
        val columns = when {
            maxWidth >= 720.dp * fontScale -> 4
            maxWidth >= 300.dp * fontScale -> 2
            else -> 1
        }
        LazyVerticalGrid(GridCells.Fixed(columns), contentPadding = PaddingValues(Compact.gutter),
            verticalArrangement = Arrangement.spacedBy(Compact.gap),
            horizontalArrangement = Arrangement.spacedBy(Compact.gap)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Surface(color = Color(0xff523acc), contentColor = Color.White, shape = Compact.card) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Kigali   /   ${ui.atlas.zones.size} zones", style = MaterialTheme.typography.labelMedium)
                            Text(if (available == 1) "1 publisher available" else "$available publishers available",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Text("${ui.open.size} of $total in use", fontSize = 20.sp, lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(progress = { ui.open.size.toFloat()/total },
                            color = Color.White, trackColor = Color.White.copy(alpha = .25f),
                            modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            items(Status.entries) { status ->
                Surface(onClick = { local = false; statusFilter = status }, shape = Compact.card, color = Paper) {
                    Row(Modifier.fillMaxWidth().heightIn(min = Compact.touch).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(8.dp).background(status.tint, CircleShape))
                        Text(status.label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                        Text(ui.atlas.areas.keys.count { ui.status(it) == status }.toString(),
                            fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Needs attention", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
            }
            if (urgent.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("No overdue returns or assignments due this week.", color = Muted)
            } else if (columns < 4) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(shape = Compact.card, color = Paper) {
                        Column {
                            urgent.forEachIndexed { index, r ->
                                TerritoryRow(ui, ui.atlas.areas.getValue(r.area), dueNote = dueLabel(r.due, ui.today)) { show(r.area) }
                                if (index < urgent.lastIndex) HorizontalDivider(Modifier.padding(start = 56.dp))
                            }
                        }
                    }
                }
            } else {
                items(urgent, key = { "urgent-${it.id}" }, span = { GridItemSpan(2) }) { r ->
                    TerritoryRow(ui, ui.atlas.areas.getValue(r.area), dueNote = dueLabel(r.due, ui.today)) { show(r.area) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("By zone", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
            }
            val zones = ui.atlas.zones.values.toList()
            if (columns < 4) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(shape = Compact.card, color = Paper) {
                        Column {
                            zones.forEachIndexed { index, z ->
                                ZoneRow(ui, z) { local = true; zoneFilter = z.number }
                                if (index < zones.lastIndex) HorizontalDivider(Modifier.padding(start = 27.dp))
                            }
                        }
                    }
                }
            } else {
                items(zones, span = { GridItemSpan(2) }) { z ->
                    Surface(shape = Compact.card, color = Paper) {
                        ZoneRow(ui, z) { local = true; zoneFilter = z.number }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

internal fun FieldState.writeReport(log: List<Assignment>, out: Appendable) {
    out.appendLine("Zone,Territory,Publisher,Assigned,Due,Returned")
    for (r in log) {
        val name=names(r).replace("\"","\"\"")
        val safe=if (name.firstOrNull() in listOf('=','+','-','@')) "'$name" else name
        val zone=atlas.name(atlas.areas.getValue(r.area))
        out.appendLine("$zone,${r.area},\"$safe\",${LocalDate.ofEpochDay(r.start)},"+
            "${LocalDate.ofEpochDay(r.due)},${r.returned?.let(LocalDate::ofEpochDay) ?: ""}")
    }
}

internal enum class ReportSort(val label: String, val menuLabel: String) {
    Territory("Territory", "Territory number"),
    Newest("Newest", "Newest first"),
    Oldest("Oldest", "Oldest first");

    fun sort(records: List<Assignment>): List<Assignment> = when (this) {
        Territory -> records.sortedWith(compareBy<Assignment>({ it.area }, { -it.start }, { -it.id }))
        Newest -> records.sortedWith(compareByDescending<Assignment> { it.start }.thenByDescending { it.id })
        Oldest -> records.sortedWith(compareBy<Assignment>({ it.start }, { it.id }))
    }
}

@Composable
fun Reports(ui: FieldState,show: (Int)->Unit) {
    var months by rememberSaveable { mutableIntStateOf(4) }
    var sort by rememberSaveable { mutableStateOf(ReportSort.Territory) }
    var sortMenu by remember { mutableStateOf(false) }
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val start=LocalDate.ofEpochDay(ui.today).minusMonths(months.toLong()).toEpochDay()
    val log=remember(ui.log, start, sort) { sort.sort(ui.log.filter { it.start >= start }) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if(uri!=null) scope.launch {
            val success=withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { out ->
                        ui.writeReport(log, out)
                    }
                }.isSuccess
            }
            Toast.makeText(context,if(success) "Report saved" else "Unable to save report",Toast.LENGTH_LONG).show()
        }
    }
    Heading("Reports",if (log.size == 1) "1 assignment record" else "${log.size} assignment records") {
        FilledTonalIconButton(enabled=log.isNotEmpty(),onClick={export.launch("Ifasi3-${LocalDate.now()}.csv")}) {
            Icon(Icons.Outlined.Download,"Export CSV")
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = Compact.gutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(4, 6, 12)) { n ->
                CompactChip("$n mo", months == n) { months = n }
            }
        }
        Box {
            TextButton(onClick = { sortMenu = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.AutoMirrored.Outlined.Sort, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(sort.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.KeyboardArrowDown, "Sort records", Modifier.size(18.dp))
            }
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                ReportSort.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.menuLabel) },
                        trailingIcon = if (option == sort) ({
                            Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = Indigo)
                        }) else null,
                        onClick = { sort = option; sortMenu = false }
                    )
                }
            }
        }
    }
    if (log.isEmpty()) Empty("No assignments","Territories assigned in this period will appear here.")
    LazyColumn(contentPadding = PaddingValues(start = Compact.gutter, end = Compact.gutter, bottom = 12.dp)) {
        itemsIndexed(log, key = { _, r -> r.id }) { index, r ->
            val top = if (index == 0) 12.dp else 0.dp
            val bottom = if (index == log.lastIndex) 12.dp else 0.dp
            Surface(shape = RoundedCornerShape(top, top, bottom, bottom), color = Paper) {
                Column {
                    Row(Modifier.fillMaxWidth().clickable { show(r.area) }.heightIn(min = 50.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        val section = ui.atlas.areas.getValue(r.area)
                        Box(Modifier.size(8.dp).background(zoneColor(section.group), CircleShape))
                        Box(Modifier.weight(1f)) { HistoryRow(ui, r) }
                        if (r.returned == null) StatusPill(ui.status(r.area))
                        else Text("Returned", style = MaterialTheme.typography.labelMedium, color = Muted)
                    }
                    if (index < log.lastIndex) HorizontalDivider(Modifier.padding(start = 30.dp))
                }
            }
        }
        item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
    }
}

@Preview(name="Phone",widthDp=390,heightDp=780,showBackground=true)
@Preview(name="Tablet",widthDp=900,heightDp=700,showBackground=true)
@Composable
private fun OverviewPreview() {
    val context = LocalContext.current
    val atlas = remember { Atlas.read(context.assets.open("kigali.tsv")) }
    IfasiTheme {
        Column(Modifier.fillMaxSize().background(Mist)) {
            Dashboard(FieldState(atlas,emptyList(),emptyList(),emptyMap(),LocalDate.now().toEpochDay())) {}
        }
    }
}
