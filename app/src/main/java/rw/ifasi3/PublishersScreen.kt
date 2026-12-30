package rw.ifasi3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.BreakIterator

private val spaces = Regex("\\s+")

@Composable
fun Publishers(
    ui: FieldState, model: FieldModel, query: String,
    onQuery: (String) -> Unit, show: (Int) -> Unit
) {
    var edit by rememberSaveable { mutableStateOf<Long?>(null) }
    var detail by rememberSaveable { mutableStateOf<Long?>(null) }
    var remove by rememberSaveable { mutableStateOf<Long?>(null) }
    var availableOnly by rememberSaveable { mutableStateOf(false) }
    var archived by rememberSaveable { mutableStateOf(false) }
    val people = remember(ui, archived, availableOnly, query) {
        val term = query.trim()
        ui.people.filter {
            it.archived == archived && (archived || !availableOnly || it.id !in ui.busy) &&
                it.name.contains(term, ignoreCase = true)
        }
    }
    val total = ui.activePeople.size
    Heading(if (archived) "Archived publishers" else "Publishers",
        if (archived) "${ui.people.size - total} archived" else "${total - ui.busy.size} available  ·  $total total") {
        if (archived || total != ui.people.size) {
            IconButton(onClick = { archived = !archived; onQuery("") }) {
                if (archived) Icon(Icons.Outlined.PeopleAlt, "Active publishers")
                else Icon(Icons.Outlined.Inventory2, "Archived publishers")
            }
        }
        if (!archived) {
            FilledTonalIconButton(onClick = { edit = 0 }) {
                Icon(Icons.Outlined.PersonAdd, "Add publisher")
            }
            PublisherFiles(ui, model)
        }
    }
    Column(Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        .imePadding()
        .padding(horizontal = Compact.gutter)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Compact.gap)) {
            CompactSearchField(query, onQuery, "Find a publisher", Modifier.weight(1f))
            if (!archived) CompactChip("Available", availableOnly) { availableOnly = !availableOnly }
        }
        if (people.isEmpty()) {
            Empty(if (archived) "No archived matches" else if (total == 0) "Add your first publisher" else "No matching publishers",
                when {
                    archived -> "Use the people icon to return to the active list."
                    availableOnly -> "Turn off Available to see everyone."
                    else -> "Publishers can hold one open territory at a time."
                }) {
                if (!archived) Button(onClick = { edit = 0 }, shape = Compact.card, contentPadding = Compact.buttonPadding) {
                    Text("Add publisher")
                }
            }
        } else {
            // Paint the list once. An edge drag should never stretch individual rows
            // or uncover the page background between recycled items.
            BoxWithConstraints(Modifier.fillMaxSize().background(Paper)) {
                val list = Modifier.fillMaxSize().testTag("publisherList")
                val row: @Composable (Publisher) -> Unit = { person ->
                    PublisherRow(person, ui.busy[person.id], ui.assignments[person.id]?.size ?: 0,
                        ui.today, open = { detail = person.id }, remove = { remove = person.id },
                        restore = { model.archivePublisher(person.id, false) })
                }
                if (maxWidth < 648.dp) {
                    LazyColumn(list, overscrollEffect = null) {
                        items(people, key = { it.id }, contentType = { "publisher" }) { row(it) }
                        item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
                    }
                } else {
                    LazyVerticalGrid(GridCells.Adaptive(320.dp), list, overscrollEffect = null,
                        horizontalArrangement = Arrangement.spacedBy(Compact.gap)) {
                        items(people, key = { it.id }, contentType = { "publisher" }) { row(it) }
                        item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
                    }
                }
            }
        }
    }
    if (edit == 0L || ui.owners[edit] != null) PersonDialog(ui.owners[edit], model) { edit = null }
    ui.owners[detail]?.let { person ->
        PublisherAssignments(person, ui, model, close = { detail = null },
            edit = { detail = null; edit = person.id }, show = { detail = null; show(it) },
            remove = { detail = null; remove = person.id },
            restore = { detail = null; model.archivePublisher(person.id, false) })
    }
    ui.owners[remove]?.let { person ->
        val archive = !ui.assignments[person.id].isNullOrEmpty()
        val busy = person.id in ui.busy
        val verb = if (archive) "Archive" else "Delete"
        AlertDialog(onDismissRequest = { remove = null },
            title = { Text(if (busy) "Open assignment" else "$verb publisher?") },
            text = { Text(when {
                busy -> "Release or reassign the current territory first."
                archive -> "${person.name} will leave the active list. Their assignments and reports will stay available."
                else -> "Permanently delete ${person.name}? They have no assignment history."
            }) },
            confirmButton = {
                if (!busy) TextButton(onClick = {
                    if (archive) model.archivePublisher(person.id, true) else model.deletePublisher(person.id)
                    remove = null
                }) { Text(verb, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } })
    }
}

@Composable
internal fun PublisherBadge(name: String) {
    val initials = remember(name) {
        name.split(spaces, limit = 3).take(2).joinToString("") { it.take(1) }.uppercase()
    }
    Box(Modifier.size(Compact.badge).background(PrimaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Text(initials, color = Primary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

internal fun publisherDetailsPreview(details: String?): String? {
    val line = details?.trim()?.replace(spaces, " ")?.takeIf { it.isNotEmpty() } ?: return null
    if (line.length <= 50) return line

    // Keep the ellipsis inside the limit without splitting a character.
    val characters = BreakIterator.getCharacterInstance().apply { setText(line) }
    val end = characters.next(49)
    if (end == BreakIterator.DONE || end == line.length || characters.next() == line.length) return line
    return line.substring(0, end).trimEnd() + "…"
}

@Composable
private fun PublisherRow(
    person: Publisher, current: Assignment?, count: Int, today: Long,
    open: () -> Unit, remove: () -> Unit, restore: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val subtitle = remember(current, count) {
        current?.let { "Territory ${it.area}  ·  Due ${date(it.due)}" }
            ?: when (count) { 0 -> "No assignments"; 1 -> "1 past assignment"; else -> "$count past assignments" }
    }
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(onClickLabel = "View assignments", onClick = open)
                .heightIn(min = 52.dp).padding(start = 10.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PublisherBadge(person.name)
                Column(Modifier.weight(1f)) {
                    val preview = remember(person.otherDetails) { publisherDetailsPreview(person.otherDetails) }
                    val secondary = MaterialTheme.typography.bodySmall
                    val muted = Muted
                    Text(buildAnnotatedString {
                        append(person.name)
                        if (preview != null) {
                            withStyle(SpanStyle(color = muted, fontSize = secondary.fontSize, fontWeight = FontWeight.Normal)) {
                                append("  ·  ")
                                append(preview)
                            }
                        }
                    }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(subtitle, Modifier.weight(1f), color = muted, style = secondary)
                        if (!person.archived) StatusPill(current.status(today))
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.MoreVert, "Actions for ${person.name}", tint = Muted)
                }
                if (menu) DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("View assignments") }, onClick = { menu = false; open() })
                    if (person.archived) DropdownMenuItem(text = { Text("Restore publisher") },
                        onClick = { menu = false; restore() })
                    else DropdownMenuItem(text = { Text(if (count == 0) "Delete publisher" else "Archive publisher") },
                        onClick = { menu = false; remove() })
                }
            }
        }
        HorizontalDivider(Modifier.padding(start = 52.dp))
    }
}


