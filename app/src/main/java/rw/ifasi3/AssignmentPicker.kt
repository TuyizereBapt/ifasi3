package rw.ifasi3

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssignFromPublisher(person: Publisher, ui: FieldState, model: FieldModel, close: () -> Unit) {
    var number by rememberSaveable(person.id) { mutableStateOf<Int?>(null) }
    val area = ui.atlas.areas[number]
    if (area == null) {
        Directory(ui, null, false, {}, close, assigningTo = person) { number = it }
    } else {
        val back = { number = null }
        ModalBottomSheet(onDismissRequest = back, shape = Compact.sheet, containerColor = Mist,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            AssignmentForm(ui, area, model, expected = null, preselected = person.id, cancel = back, close = close)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssignmentForm(
    ui: FieldState, area: Area, model: FieldModel, expected: Long?, preselected: Long? = null,
    cancel: () -> Unit, close: () -> Unit
) {
    val id = area.number
    val record = ui.open[id]
    var add by rememberSaveable { mutableStateOf(false) }
    var duePicker by rememberSaveable { mutableStateOf(false) }
    var due by rememberSaveable { mutableLongStateOf(LocalDate.ofEpochDay(ui.today).plusMonths(4).toEpochDay()) }
    var selected by rememberSaveable { mutableStateOf(listOfNotNull(preselected)) }
    AssignmentPicker(
        title = "${ui.atlas.name(area)}  /  $id",
        people = ui.activePeople.filter { it.id !in ui.busy || ui.busy[it.id]?.id == expected },
        current = record?.publishers.orEmpty(),
        selected = selected, onSelection = { selected = it },
        due = due, today = ui.today, onDate = { duePicker = true },
        add = { add = true }, cancel = cancel,
        confirm = {
            model.change(id, expected, selected.toSet(), due)
            close()
        }
    )
    if (add) PersonDialog(null,model) { add=false }
    if (duePicker) {
        val minMillis = ui.today * 86400000L
        val minYear = LocalDate.ofEpochDay(ui.today).year
        val selectable = remember(minMillis, minYear) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= minMillis
                override fun isSelectableYear(year: Int) = year >= minYear
            }
        }
        val picker = rememberDatePickerState(initialSelectedDateMillis = due * 86400000L, selectableDates = selectable)
        DatePickerDialog(onDismissRequest = { duePicker = false },
            confirmButton = {
                TextButton(enabled = (picker.selectedDateMillis ?: 0L) >= minMillis,
                    onClick = { due = picker.selectedDateMillis!! / 86400000L; duePicker = false }) { Text("Set date") }
            },
            dismissButton = { TextButton(onClick = { duePicker = false }) { Text("Cancel") } }) {
            DatePicker(picker)
        }
    }
}

@Composable
internal fun AssignmentPicker(
    title: String, people: List<Publisher>, current: List<Long>,
    selected: List<Long>, onSelection: (List<Long>) -> Unit,
    due: Long, today: Long, onDate: () -> Unit,
    add: () -> Unit, cancel: () -> Unit, confirm: () -> Unit
) {
    var search by rememberSaveable { mutableStateOf("") }
    val available = remember(people) { people.associateBy { it.id } }
    val results = remember(people, search) { people.filter { it.name.contains(search.trim(), ignoreCase = true) } }
    val valid = selected.all { it in available }
    val type = MaterialTheme.typography

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            item {
                Text(title, style = type.titleLarge)
                Text(if (current.isEmpty()) "Assign to one or more publishers"
                    else "Select the new group, including anyone staying on this territory.", color = Muted)
                FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(Modifier.heightIn(min = Compact.touch), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Publishers", style = type.titleMedium)
                        Text("${selected.size} selected", Modifier.background(PrimaryContainer, CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer, style = type.labelMedium)
                    }
                    TextButton(onClick = { search = ""; add() }) { Text("+ Add publisher") }
                }
                if (selected.isNotEmpty()) {
                    val chips = rememberLazyListState()
                    LaunchedEffect(selected.size) { chips.scrollToItem(selected.lastIndex) }
                    LazyRow(Modifier.padding(top = 10.dp), state = chips, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(selected, key = { it }) { id ->
                            val name = available[id]?.name ?: "Unavailable publisher"
                            InputChip(selected = true, onClick = { onSelection(selected - id) },
                                label = { Text(name, Modifier.widthIn(max = 190.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                trailingIcon = { Icon(Icons.Outlined.Close, "Remove $name", Modifier.size(16.dp)) })
                        }
                    }
                }
                if (!valid) Text("Remove unavailable publishers to continue.", color = MaterialTheme.colorScheme.error)
                CompactSearchField(search, { search = it }, "Find a publisher",
                    Modifier.fillMaxWidth().padding(vertical = 6.dp))
            }
            if (results.isEmpty()) item {
                Text(if (search.isBlank()) "No available publishers. Add a publisher to get started."
                    else "No matching publishers.", color = Muted)
            }
            itemsIndexed(results, key = { _, person -> person.id }) { index, person ->
                val checked = person.id in selected
                val top = if (index == 0) 12.dp else 0.dp
                val bottom = if (index == results.lastIndex) 12.dp else 0.dp
                Surface(shape = RoundedCornerShape(top, top, bottom, bottom), color = Paper) {
                    Column {
                        Row(Modifier.fillMaxWidth().heightIn(min = Compact.touch)
                            .toggleable(checked, role = Role.Checkbox) {
                                onSelection(if (it) selected + person.id else selected - person.id)
                            }.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PublisherBadge(person.name)
                            Column(Modifier.weight(1f)) {
                                Text(person.name, style = if (checked) type.titleSmall else type.bodyMedium)
                                if (person.id in current) Text("Current holder", color = Muted, style = type.bodySmall)
                            }
                            Checkbox(checked, onCheckedChange = null)
                        }
                        if (index < results.lastIndex) HorizontalDivider(Modifier.padding(start = 56.dp))
                    }
                }
            }
        }
        Surface(onClick = onDate, shape = Compact.card, color = Paper) {
            Row(Modifier.fillMaxWidth().heightIn(min = Compact.touch).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.DateRange, null, tint = Primary, modifier = Modifier.size(19.dp))
                Text("Due back", Modifier.weight(1f), style = type.titleSmall)
                Text(date(due), color = Primary, style = type.labelLarge)
                Icon(Icons.Outlined.KeyboardArrowDown, null, tint = Primary, modifier = Modifier.size(18.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = cancel, shape = Compact.card, contentPadding = Compact.buttonPadding,
                modifier = Modifier.weight(1f)) { Text("Cancel") }
            Button(enabled = selected.isNotEmpty() && valid && due >= today && selected.toSet() != current.toSet(),
                onClick = confirm, shape = Compact.card, contentPadding = Compact.buttonPadding,
                modifier = Modifier.weight(1.55f)) { Text("Confirm") }
        }
    }
}

@Preview(name = "Shared territory", widthDp = 390)
@Composable
private fun SharedAssignmentPreview() {
    val today = LocalDate.of(2026, 12, 28)
    IfasiTheme {
        Surface(shape = Compact.sheet, color = Mist) {
            Column(Modifier.padding(top = 16.dp)) {
                AssignmentPicker("Kanombe 2  /  106", listOf(Publisher(1, "Aline Keza"), Publisher(2, "Bosco Keza"),
                    Publisher(3, "Claudine Uwase"), Publisher(4, "Daniel Mugabo")), emptyList(),
                    listOf(1L, 2L), {}, today.plusMonths(4).toEpochDay(), today.toEpochDay(), {}, {}, {}, {})
            }
        }
    }
}
