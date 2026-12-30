@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package rw.ifasi3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate

internal enum class HistoryPeriod(val label: String, private val months: Long) {
    All("All time", 0), SixMonths("6 months", 6), Year("1 year", 12);

    fun returnedAssignments(log: List<Assignment>, today: Long): List<Assignment> {
        // Match Reports: the period applies to the assignment's start date.
        val from = if (this == All) Long.MIN_VALUE else LocalDate.ofEpochDay(today).minusMonths(months).toEpochDay()
        return log.filter { it.returned != null && it.start >= from }
    }
}

@Composable
internal fun PublisherAssignments(
    person: Publisher, ui: FieldState, model: FieldModel, close: () -> Unit, edit: () -> Unit,
    show: (Int) -> Unit, remove: () -> Unit, restore: () -> Unit
) {
    val log = ui.assignments[person.id].orEmpty()
    val current = ui.busy[person.id]
    var period by rememberSaveable(person.id) { mutableStateOf(HistoryPeriod.All) }
    var assigning by rememberSaveable(person.id) { mutableStateOf(false) }
    val past = remember(log, period, ui.today) { period.returnedAssignments(log, ui.today) }

    // Keep the reviewed version until confirmation. Dismiss a destructive prompt on recreation.
    var deleting by remember(person.id) { mutableStateOf<Assignment?>(null) }
    deleting?.let { record ->
        AlertDialog(onDismissRequest = { deleting = null },
            title = { Text("Delete assignment?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(ui.names(record), style = MaterialTheme.typography.titleMedium)
                    Text("Territory ${record.area}  ·  ${ui.atlas.name(ui.atlas.areas.getValue(record.area))}")
                    Text("Assigned ${date(record.start)}")
                    Text(record.returned?.let { "Returned ${date(it)}" } ?: "Due ${date(record.due)}")
                    Text(if (record.publishers.size > 1)
                        "This permanently removes the shared assignment from every listed publisher’s history and from reports."
                        else "This permanently removes this entry from history and reports.")
                    Text(if (record.returned == null)
                        "The territory will be available again. To keep the record, cancel and release the territory instead."
                        else "Other assignments will stay unchanged.")
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = { deleting = null; model.deleteAssignment(record) }) {
                    Text("Delete assignment", color = MaterialTheme.colorScheme.error)
                }
            })
        return
    }
    var release by rememberSaveable(person.id) { mutableStateOf<Long?>(null) }
    val pending = current?.takeIf { it.id == release }
    if (pending != null) {
        ReleaseDialog(ui, pending, cancel = { release = null }) {
            release = null
            model.change(pending.area, pending.id, null, ui.today)
        }
        return
    }
    if (assigning && current == null && !person.archived) {
        AssignFromPublisher(person, ui, model, close = { assigning = false })
        return
    }

    ModalBottomSheet(onDismissRequest = close, shape = Compact.sheet, containerColor = Mist,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PublisherBadge(person.name)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(person.name, style = MaterialTheme.typography.titleLarge,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                    person.phone?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodyMedium) }
                }
                if (!person.archived) IconButton(onClick = edit) {
                    Icon(Icons.Outlined.Edit, "Edit publisher", Modifier.size(20.dp), tint = Primary)
                }
                IconButton(onClick = close) { Icon(Icons.Outlined.Close, "Close publisher", tint = Muted) }
            }
            LazyColumn(contentPadding = PaddingValues(top = if (person.otherDetails == null) 12.dp else 8.dp, bottom = 18.dp)) {
                person.otherDetails?.let { details ->
                    item {
                        Surface(Modifier.fillMaxWidth().padding(bottom = 12.dp), color = Paper, shape = Compact.card) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Other details", style = MaterialTheme.typography.labelMedium, color = Muted)
                                Text(details, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                item {
                    Surface(color = Paper, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (current != null) {
                                CurrentAssignment(ui, person, current, show = { show(current.area) },
                                    release = { release = current.id }, delete = { deleting = current })
                            } else if (person.archived) {
                                Text("Archived publisher", style = MaterialTheme.typography.titleMedium)
                                OutlinedButton(onClick = restore, shape = Compact.card, contentPadding = Compact.buttonPadding) {
                                    Text("Restore publisher")
                                }
                            } else {
                                AvailablePublisher(log.isNotEmpty(), assign = { assigning = true }, remove = remove)
                            }
                        }
                    }
                }
                if (log.any { it.returned != null }) {
                    item { HistoryHeading(period, past.size) { period = it } }
                    if (past.isEmpty()) item {
                        Text("No past assignments started in this period.", color = Muted)
                        TextButton(onClick = { period = HistoryPeriod.All }) { Text("Show all time") }
                    }
                    itemsIndexed(past, key = { _, record -> record.id }) { index, record ->
                        PastAssignment(ui, person, record, first = index == 0, last = index == past.lastIndex,
                            show = { show(record.area) }, delete = { deleting = record })
                    }
                }
            }
        }
    }
}

@Composable
private fun AvailablePublisher(hasHistory: Boolean, assign: () -> Unit, remove: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (hasHistory) "No current territory" else "No assignments yet",
            Modifier.weight(1f).padding(end = 6.dp), style = MaterialTheme.typography.titleMedium)
        StatusPill(Status.Available)
        RecordMenu("Publisher options", if (hasHistory) "Archive publisher" else "Delete publisher", remove)
    }
    if (!hasHistory) Text("Choose a territory for this publisher. You can add others to share it.", color = Muted)
    Button(onClick = assign, shape = Compact.card, contentPadding = Compact.buttonPadding, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Assign territory")
    }
}

@Composable
private fun CurrentAssignment(
    ui: FieldState, person: Publisher, record: Assignment,
    show: () -> Unit, release: () -> Unit, delete: () -> Unit
) {
    val area = ui.atlas.areas.getValue(record.area)
    val type = MaterialTheme.typography
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TerritoryBadge(area, large = true)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(ui.atlas.name(area), style = type.titleMedium)
            Text(if (record.publishers.size == 1) "1 publisher" else "${record.publishers.size} publishers",
                style = type.bodySmall, color = Muted)
        }
        StatusPill(record.status(ui.today))
        RecordMenu("Assignment actions for territory ${record.area}", "Delete assignment", delete)
    }
    HorizontalDivider()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Assigned on", style = type.bodySmall, color = Muted)
            Text(date(record.start), style = type.titleSmall)
        }
        VerticalDivider(Modifier.height(34.dp))
        Column(Modifier.weight(1f).padding(start = 20.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Due back", style = type.bodySmall, color = Muted)
            Text(date(record.due), style = type.titleSmall, color = Primary)
        }
    }
    val shared = record.publishers.size > 1
    if (shared) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.PeopleOutline, null, Modifier.size(21.dp), tint = Muted)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Shared with", color = Muted, style = type.labelMedium)
                Text(ui.names(record, excluding = person.id), style = type.bodyLarge)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = show, shape = Compact.card, modifier = Modifier.weight(1.2f), contentPadding = Compact.buttonPadding) {
            Icon(Icons.Outlined.Map, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("View territory")
        }
        OutlinedButton(onClick = release, shape = Compact.card, modifier = Modifier.weight(1f), contentPadding = Compact.buttonPadding) {
            Text(if (shared) "Release for all" else "Release")
        }
    }
}

@Composable
private fun TerritoryBadge(area: Area, large: Boolean) {
    Box(Modifier.size(if (large) 46.dp else 38.dp).background(zoneColor(area.group).copy(alpha = .16f), Compact.card)
        .semantics { contentDescription = "Territory ${area.number}" }, contentAlignment = Alignment.Center) {
        Text(area.number.toString(), style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun HistoryHeading(period: HistoryPeriod, count: Int, select: (HistoryPeriod) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.heightIn(min = Compact.touch), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Past assignments", style = MaterialTheme.typography.titleMedium)
            Text(count.toString(), Modifier.background(PrimaryContainer, CircleShape).padding(horizontal = 8.dp, vertical = 3.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
        }
        Box {
            TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(period.label)
                Icon(Icons.Outlined.KeyboardArrowDown, "Filter by start date", Modifier.size(18.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                HistoryPeriod.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) }, onClick = { open = false; select(option) })
                }
            }
        }
    }
}

@Composable
private fun PastAssignment(
    ui: FieldState, person: Publisher, record: Assignment, first: Boolean, last: Boolean,
    show: () -> Unit, delete: () -> Unit
) {
    val area = ui.atlas.areas.getValue(record.area)
    val top = if (first) 16.dp else 0.dp
    val bottom = if (last) 16.dp else 0.dp
    Surface(shape = RoundedCornerShape(top, top, bottom, bottom), color = Paper) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable(onClickLabel = "View territory", onClick = show)
                    .heightIn(min = 66.dp).padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TerritoryBadge(area, large = false)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(ui.atlas.name(area), style = MaterialTheme.typography.titleSmall)
                        Text("${date(record.start)}  –  ${date(requireNotNull(record.returned))}",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                        if (record.publishers.size > 1) {
                            Text("Shared with ${ui.names(record, excluding = person.id)}",
                                style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                }
                RecordMenu("Assignment actions for territory ${record.area}", "Delete assignment", delete)
            }
            if (!last) HorizontalDivider(Modifier.padding(start = 64.dp))
        }
    }
}

@Composable
private fun RecordMenu(description: String, label: String, action: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Outlined.MoreVert, description, tint = Muted)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; action() })
        }
    }
}
