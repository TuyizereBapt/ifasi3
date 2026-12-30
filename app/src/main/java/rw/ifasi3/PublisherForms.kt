package rw.ifasi3

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PublisherActionSheet(
    title: String, close: () -> Unit, busy: Boolean = false,
    compact: Boolean = false, content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(onDismissRequest = { if (!busy) close() }, containerColor = Mist, shape = Compact.sheet,
        dragHandle = {
            if (compact) {
                Box(Modifier.padding(top = 10.dp, bottom = 2.dp).size(32.dp, 4.dp)
                    .background(Muted, CircleShape).semantics { contentDescription = "Drag handle" })
            } else BottomSheetDefaults.DragHandle()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val padding = if (compact) PaddingValues(start = Compact.gutter, end = Compact.gutter, bottom = Compact.gutter)
            else PaddingValues(start = 16.dp, end = 16.dp, bottom = 18.dp)
        Column(Modifier.fillMaxWidth().imePadding().padding(padding)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = close, enabled = !busy) {
                    Icon(Icons.Outlined.Close, "Close", Modifier.size(if (compact) 20.dp else 24.dp), tint = Muted)
                }
            }
            if (!compact) Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun PublisherField(
    label: String, value: String, icon: ImageVector, enabled: Boolean,
    modifier: Modifier = Modifier, optional: Boolean = false, multiline: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit
) {
    val hint = if (optional) "$label (optional)" else label
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val tint = if (focused) Primary else Muted
    val type = MaterialTheme.typography
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().heightIn(min = Compact.touch).semantics { contentDescription = hint },
        enabled = enabled,
        interactionSource = interactions,
        textStyle = type.bodyMedium.copy(color = Ink),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            imeAction = if (multiline) ImeAction.Default else ImeAction.Next
        ),
        singleLine = !multiline,
        maxLines = if (multiline) 5 else 1,
        cursorBrush = SolidColor(Primary),
        decorationBox = { inner ->
            Row(Modifier.fillMaxWidth().heightIn(min = Compact.touch)
                .padding(horizontal = Compact.gutter, vertical = if (value.isEmpty()) 8.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Compact.gap)) {
                Icon(icon, null, Modifier.size(18.dp), tint = tint)
                Column(Modifier.weight(1f)) {
                    if (value.isNotEmpty()) {
                        Text(label, Modifier.clearAndSetSemantics {}, style = type.labelSmall, color = tint)
                    }
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(hint, Modifier.clearAndSetSemantics {}, style = type.bodyMedium, color = Muted)
                        }
                        inner()
                    }
                }
            }
        }
    )
}

@Composable
internal fun PersonDialog(person: Publisher?, model: FieldModel, close: () -> Unit) {
    var name by rememberSaveable(person?.id) { mutableStateOf(person?.name.orEmpty()) }
    var phone by rememberSaveable(person?.id) { mutableStateOf(person?.phone.orEmpty()) }
    var otherDetails by rememberSaveable(person?.id) { mutableStateOf(person?.otherDetails.orEmpty()) }
    var another by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    PublisherActionSheet(if (person == null) "Add publisher" else "Edit publisher", close, saving, compact = true) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Surface(color = Paper, shape = Compact.card) {
                Column {
                    val inset = Compact.gutter + 18.dp + Compact.gap
                    PublisherField("Full name", name, Icons.Outlined.Person, !saving,
                        Modifier.focusRequester(focus).testTag("publisherName")) {
                        name = it.take(100)
                        error = null
                    }
                    HorizontalDivider(Modifier.padding(start = inset))
                    PublisherField("Phone number", phone, Icons.Outlined.Phone, !saving,
                        Modifier.testTag("publisherPhone"), optional = true, keyboard = KeyboardType.Phone) {
                        phone = it
                        error = null
                    }
                    HorizontalDivider(Modifier.padding(start = inset))
                    PublisherField("Other details", otherDetails, Icons.AutoMirrored.Outlined.Notes, !saving,
                        Modifier.testTag("publisherOtherDetails"), optional = true, multiline = true) {
                        otherDetails = it
                        error = null
                    }
                }
            }
            if (person == null) {
                Row(Modifier.fillMaxWidth().heightIn(min = Compact.touch)
                    .toggleable(another, enabled = !saving, role = Role.Checkbox) { another = it },
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(another, null, Modifier.padding(horizontal = 11.dp))
                    Text("Add another after saving", style = MaterialTheme.typography.bodyMedium)
                }
            } else Spacer(Modifier.height(Compact.gap))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Button(enabled = name.isNotBlank() && !saving, modifier = Modifier.fillMaxWidth(),
            shape = Compact.card, contentPadding = Compact.buttonPadding,
            onClick = {
                if (saving) return@Button
                saving = true
                scope.launch {
                    try {
                        model.savePublisher(name, phone, otherDetails, person)
                        if (another && person == null) {
                            name = ""
                            phone = ""
                            otherDetails = ""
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
            Icon(if (person == null) Icons.Outlined.PersonAdd else Icons.Outlined.Check, null, Modifier.size(18.dp))
            Spacer(Modifier.width(Compact.gap))
            Text(if (person == null) "Save publisher" else "Save changes")
        }
    }
}
