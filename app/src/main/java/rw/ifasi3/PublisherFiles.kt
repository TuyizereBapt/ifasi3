package rw.ifasi3

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun PublisherFiles(ui: FieldState, model: FieldModel) {
    val transfer = model.publisherFiles
    val step by transfer.step.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    var menu by remember { mutableStateOf(false) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) transfer.read(resolver, uri)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) transfer.export(resolver, uri)
    }
    fun launchPicker(export: Boolean) {
        try {
            if (export) save.launch("publishers.txt") else open.launch(arrayOf("text/plain"))
        } catch (_: ActivityNotFoundException) {
            transfer.show(FileStep.Failure("No document picker is available on this device."))
        }
    }
    val close = { transfer.show(null) }
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(Icons.Outlined.MoreVert, "Publisher list options")
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Paper) {
            DropdownMenuItem(text = { Text("Import from .txt") },
                leadingIcon = { Icon(Icons.Outlined.FileUpload, null, tint = Primary) },
                onClick = { menu = false; transfer.show(FileStep.Choose) })
            DropdownMenuItem(text = { Text("Export to .txt") }, enabled = ui.activePeople.isNotEmpty(),
                leadingIcon = { Icon(Icons.Outlined.FileDownload, null) },
                onClick = { menu = false; transfer.show(FileStep.Export(ui.activePeople)) })
        }
    }
    when (val page = step) {
        null -> Unit
        FileStep.Choose -> PublisherActionSheet("Import publishers", close) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Choose a UTF-8 .txt file with one full name per line. To include a phone number, add a tab after the name.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                Spacer(Modifier.height(16.dp))
                FilePreview("Example", listOf("Alice Mutoni", "David Rukundo", "Élise Niyonsenga"))
                Text("You can review the names before saving.", Modifier.padding(top = 12.dp), color = Muted)
                FileButton(Icons.Outlined.FolderOpen, "Choose .txt file") { launchPicker(false) }
            }
        }
        is FileStep.Export -> PublisherActionSheet("Export publisher list", close) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FileLabel("publishers.txt", if (page.people.size == 1) "1 active publisher"
                    else "${page.people.size} active publishers")
                Row(Modifier.fillMaxWidth().toggleable(page.phones, role = Role.Switch) {
                    transfer.show(page.copy(phones = it))
                }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Include phone numbers", style = MaterialTheme.typography.titleSmall)
                        Text("Only for publishers with a saved number", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(checked = page.phones, onCheckedChange = null)
                }
                val sample = remember(page) {
                    java.io.StringWriter().also { writePublisherList(page.people.take(3), it, page.phones) }
                        .toString().trimEnd().lines()
                }
                FilePreview("File preview", sample, page.people.size - sample.size)
                FileButton(Icons.Outlined.FileDownload, "Save .txt file") { launchPicker(true) }
            }
        }
        is FileStep.Review -> PublisherActionSheet("Review import", close) {
            ImportReview(page, transfer) { launchPicker(false) }
        }
        is FileStep.Busy -> AlertDialog(onDismissRequest = {}, confirmButton = {},
            text = { Column { Text(page.label); LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp)) } })
        is FileStep.Failure -> AlertDialog(onDismissRequest = close, title = { Text("Publisher list") },
            text = { Text(page.reason) }, confirmButton = { TextButton(onClick = close) { Text("OK") } })
    }
}

@Composable
private fun FileButton(icon: ImageVector, label: String, enabled: Boolean = true, click: () -> Unit) {
    Spacer(Modifier.height(14.dp))
    Button(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = Compact.touch)) {
        Icon(icon, null, Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
private fun FileLabel(filename: String, summary: String, change: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(44.dp).background(PrimaryContainer, Compact.card), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Description, null, tint = Primary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(filename, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        if (change != null) TextButton(onClick = change) { Text("Change") }
    }
}

@Composable
private fun FilePreview(label: String, lines: List<String>, more: Int = 0) {
    Surface(shape = MaterialTheme.shapes.large, color = Paper) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = Primary)
            Text(lines.joinToString("\n"), style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
            if (more > 0) Text(if (more == 1) "1 more name" else "$more more names",
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable
private fun ColumnScope.ImportReview(page: FileStep.Review, transfer: PublisherTransfer, change: () -> Unit) {
    val list = page.list
    val total = list.newPeople.size + list.matches.size
    val summary = buildList {
        add(if (total == 1) "1 name" else "$total names")
        if (list.repeated > 0) add("${list.repeated} repeated")
        if (list.invalid > 0) add("${list.invalid} invalid")
    }.joinToString(" · ")
    val toggle: (Publisher) -> Unit = { person ->
        val selected = if (person in page.selected) page.selected - person else page.selected + person
        transfer.show(page.copy(selected = selected))
    }
    LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
        item { FileLabel(page.filename, summary, change) }
        if (list.invalid + list.repeated > 0) item {
            Text("Repeated and invalid lines are skipped.", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        if (list.newPeople.isNotEmpty()) {
            item { Text("New names", Modifier.padding(top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium) }
            items(list.newPeople, contentType = { "contact" }) { person ->
                ImportRow(person, person in page.selected, toggle)
            }
        }
        if (list.matches.isNotEmpty()) {
            item {
                Text("Possible duplicates", Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleMedium)
                Text("These names also appear in your records or this file. Select only if they are different people.",
                    Modifier.padding(top = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            items(list.matches, contentType = { "contact" }) { person ->
                ImportRow(person, person in page.selected, toggle)
            }
        }
    }
    val count = page.selected.size
    FileButton(Icons.Outlined.FileUpload, if (count == 1) "Import 1 publisher" else "Import $count publishers",
        enabled = count > 0, click = transfer::confirm)
}

@Composable
private fun ImportRow(person: Publisher, checked: Boolean, toggle: (Publisher) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Paper).heightIn(min = 56.dp)
        .toggleable(checked, role = Role.Checkbox) { toggle(person) }.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PublisherBadge(person.name)
        Column(Modifier.weight(1f)) {
            Text(person.name, style = MaterialTheme.typography.titleSmall)
            person.phone?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
        }
        Checkbox(checked, null)
    }
}
