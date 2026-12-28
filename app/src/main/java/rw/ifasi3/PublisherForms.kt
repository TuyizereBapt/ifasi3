package rw.ifasi3

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PublisherActionSheet(
    title: String, close: () -> Unit, busy: Boolean = false, content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(onDismissRequest = { if (!busy) close() }, containerColor = Mist, shape = Compact.sheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp).padding(bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = close, enabled = !busy) {
                    Icon(Icons.Outlined.Close, "Close", tint = Muted)
                }
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
internal fun PersonDialog(person: Publisher?, model: FieldModel, close: () -> Unit) {
    var name by rememberSaveable(person?.id) { mutableStateOf(person?.name.orEmpty()) }
    var phone by rememberSaveable(person?.id) { mutableStateOf(person?.phone.orEmpty()) }
    var another by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    PublisherActionSheet(if (person == null) "Add publisher" else "Edit publisher", close, saving) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it.take(100); error = null },
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("publisherName"),
                enabled = !saving, label = { Text("Full name") }, singleLine = true, shape = Compact.card,
                leadingIcon = {
                    if (name.isBlank()) Icon(Icons.Outlined.Person, null)
                    else PublisherBadge(name.trim())
                }, colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Paper))
            OutlinedTextField(value = phone, onValueChange = { phone = it; error = null },
                modifier = Modifier.fillMaxWidth().testTag("publisherPhone"),
                enabled = !saving, label = { Text("Phone number (optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), shape = Compact.card,
                leadingIcon = { Icon(Icons.Outlined.Phone, null, Modifier.size(21.dp), tint = Muted) },
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Paper))
            if (person == null) {
                Row(Modifier.fillMaxWidth().heightIn(min = Compact.touch)
                    .toggleable(another, enabled = !saving, role = Role.Checkbox) { another = it },
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(another, null, Modifier.padding(horizontal = 12.dp))
                    Text("Add another after saving", style = MaterialTheme.typography.bodyMedium)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(enabled = name.isNotBlank() && !saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = Compact.touch),
                onClick = {
                    if (saving) return@Button
                    saving = true
                    scope.launch {
                        try {
                            model.savePublisher(name, phone, person)
                            if (another && person == null) {
                                name = ""
                                phone = ""
                                focus.requestFocus()
                            } else close()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: IllegalArgumentException) {
                            error = e.message
                        } catch (_: Exception) {
                            error = "Could not save this publisher. Try again."
                        } finally {
                            saving = false
                        }
                    }
                }) {
                Icon(if (person == null) Icons.Outlined.PersonAdd else Icons.Outlined.Check, null, Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (person == null) "Save publisher" else "Save changes")
            }
        }
    }
}
