package rw.ifasi3

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

enum class MapLayer(val title: String, val description: String) {
    Offline("Offline", "Bundled streets and territory boundaries"),
    Roads("Google roads", "Streets, businesses and nearby places"),
    Satellite("Satellite", "Google imagery with street and place labels")
}

@Composable
internal fun LayerPicker(current: MapLayer, dismiss: () -> Unit, external: (MapLayer) -> Unit, select: (MapLayer) -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Map layers") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            MapLayer.entries.forEach { layer ->
                val available = layer == MapLayer.Offline || BuildConfig.HAS_MAPS_KEY
                Row(Modifier.fillMaxWidth().selectable(current == layer, enabled = available,
                    role = Role.RadioButton, onClick = { select(layer) }).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(when (layer) {
                        MapLayer.Offline -> Icons.Outlined.Map
                        MapLayer.Roads -> Icons.Outlined.AddRoad
                        MapLayer.Satellite -> Icons.Outlined.SatelliteAlt
                    }, null, tint = if (current == layer) Primary else Muted)
                    Column(Modifier.weight(1f)) {
                        Text(layer.title, style = MaterialTheme.typography.titleSmall)
                        Text(layer.description, style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    RadioButton(selected = current == layer, onClick = null, enabled = available)
                }
            }
            HorizontalDivider()
            Text("Open this view in Google Maps", style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 12.dp))
            Row {
                TextButton(onClick = { external(MapLayer.Roads) }) { Text("Roads ↗") }
                TextButton(onClick = { external(MapLayer.Satellite) }) { Text("Satellite ↗") }
            }
            Text(if (BuildConfig.HAS_MAPS_KEY) "Embedded layers need internet. Opening Google Maps separately leaves Ifasi’s boundaries here."
                else "This build needs a Google Maps key for embedded layers. Separate maps show the area without Ifasi’s boundaries.",
                Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
}
