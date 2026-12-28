package rw.ifasi3

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.navigationsuite.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy",Locale.ENGLISH)
fun date(day: Long) = LocalDate.ofEpochDay(day).format(dateFormat)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val app = application as IfasiApp
        setContent {
            IfasiTheme {
                val model = viewModel<FieldModel> { FieldModel(app.records, app::atlas) }
                val state by model.state.collectAsStateWithLifecycle()
                val failed by model.failure.collectAsStateWithLifecycle()
                val context = LocalContext.current
                LaunchedEffect(model) {
                    model.messages.collect { Toast.makeText(context,it,Toast.LENGTH_SHORT).show() }
                }
                Surface(Modifier.fillMaxSize()) {
                    val data = state
                    when {
                        failed -> Box(contentAlignment = Alignment.Center) {
                            Text("Could not open the local map or records. Restart Ifasi 3.")
                        }
                        data == null -> Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        else -> Ifasi(data, model)
                    }
                }
            }
        }
    }
}

private sealed interface Destination : java.io.Serializable
private data class LinkedTerritory(val number: Int) : Destination

private enum class Tab(val label: String, val icon: ImageVector) : Destination {
    Map("Territories",Icons.Outlined.Map),
    People("Publishers",Icons.Outlined.PeopleAlt),
    Summary("Dashboard",Icons.Outlined.Dashboard),
    Log("Reports",Icons.Outlined.Assessment)
}

@Composable
internal fun Ifasi(state: FieldState, model: FieldModel) {
    // NavDisplay can retain an entry after Room emits a new snapshot. Read this
    // state inside its content so updates do not depend on changing destinations.
    val ui by rememberUpdatedState(state)
    var page by rememberSaveable { mutableStateOf(Tab.Map) }
    var linkedNumber by rememberSaveable { mutableStateOf<Int?>(null) }
    var publisherQuery by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<Int?>(null) }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    var mapLayer by rememberSaveable { mutableStateOf(MapLayer.Offline) }
    val position = rememberPosition()

    // Opening history is a visit above its source list. The main map keeps its
    // own selection and camera, and Back restores the originating list.
    val stack = buildList<Destination> {
        add(Tab.Map)
        if (page != Tab.Map) add(page)
        linkedNumber?.let { add(LinkedTerritory(it)) }
    }
    val active = if (linkedNumber == null) page else Tab.Map
    var fullMap by rememberSaveable { mutableStateOf(false) }
    fun switch(tab: Tab) {
        if (tab == active) return
        fullMap = false
        linkedNumber = null
        page = tab
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rail = maxWidth >= 600.dp
        val wide by rememberUpdatedState(maxWidth >= 800.dp && maxHeight >= 360.dp)
        val hidden = fullMap && active == Tab.Map
        val suiteState = rememberNavigationSuiteScaffoldState()
        LaunchedEffect(hidden) {
            if (hidden) suiteState.hide() else suiteState.show()
        }
        NavigationSuiteScaffold(
            state = suiteState,
            layoutType = if (rail) NavigationSuiteType.NavigationRail else NavigationSuiteType.None,
            navigationSuiteItems = {
                Tab.entries.forEach { tab ->
                    item(selected = active == tab, onClick = { switch(tab) },
                        icon = { Icon(tab.icon, null) },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) })
                }
            }
        ) {
            Scaffold(
                containerColor = Mist,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = { if (!rail && !hidden) CompactTabs(active, ::switch) }
            ) { innerPadding ->
                NavDisplay(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
                    backStack = stack,
                    onBack = {
                        when {
                            fullMap -> fullMap = false
                            linkedNumber != null -> linkedNumber = null
                            else -> page = Tab.Map
                        }
                    },
                    entryProvider = { destination -> NavEntry(destination) {
                        Column(Modifier.fillMaxSize().background(Mist)) {
                            when (destination) {
                                Tab.Map -> MapScreen(ui, model, group, selected,
                                    layer = mapLayer, onLayer = { mapLayer = it }, position = position,
                                    wide = wide, full = fullMap, setFull = { fullMap = it },
                                    onGroup = { group = it; selected = null },
                                    show = { id ->
                                        selected = id
                                        if (id != null) group = ui.atlas.areas.getValue(id).group
                                    })
                                Tab.People -> Publishers(ui, model, publisherQuery, { publisherQuery = it }) { linkedNumber = it }
                                Tab.Summary -> Dashboard(ui) { linkedNumber = it }
                                Tab.Log -> Reports(ui) { linkedNumber = it }
                                is LinkedTerritory -> {
                                    val area = ui.atlas.areas.getValue(destination.number)
                                    MapScreen(ui, model, area.group, area.number,
                                        layer = mapLayer, onLayer = { mapLayer = it }, position = position,
                                        wide = wide, full = fullMap, setFull = { fullMap = it },
                                        onGroup = { linkedNumber = null },
                                        show = { linkedNumber = it },
                                        backLabel = "Back to ${page.label}")
                                }
                            }
                        }
                    } }
                )
            }
        }
    }
}

// The standard bottom bar has a fixed visual height. Keep a 64 dp minimum
// here and let translated or scaled labels grow the row when needed.
@Composable
private fun CompactTabs(active: Tab, select: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Paper)
        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            Tab.entries.forEach { tab ->
                val chosen = tab == active
                val tint = if (chosen) Indigo else Muted
                Column(Modifier.weight(1f).heightIn(min = 63.dp).selectable(
                    selected = chosen, role = Role.Tab, onClick = { select(tab) }
                ).padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
                    Box(Modifier.size(48.dp, 30.dp).background(if (chosen) Lilac else Paper, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(tab.icon, null, Modifier.size(21.dp), tint = tint)
                    }
                    Text(tab.label, color = tint, style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun Heading(title: String, caption: String, action: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(Paper)
        .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(Modifier.fillMaxWidth().heightIn(min = Compact.header)
            .padding(start = Compact.gutter, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(caption, color = Muted, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            action()
            AppearanceButton()
        }
        HorizontalDivider()
    }
}

@Composable
fun StatusPill(status: Status) {
    Row(Modifier.background(status.tint.copy(alpha=.10f),CircleShape).padding(horizontal=8.dp,vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(6.dp).background(status.tint,CircleShape))
        Text(status.label,style=MaterialTheme.typography.labelSmall,color=status.tint,fontWeight=FontWeight.SemiBold)
    }
}

@Composable
fun TerritoryRow(ui: FieldState, a: Area, dueNote: String? = null, onClick: () -> Unit) {
    Surface(onClick=onClick,shape=Compact.card,color=Paper) {
        Row(Modifier.fillMaxWidth().heightIn(min=50.dp).padding(horizontal=12.dp,vertical=6.dp), verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Box(Modifier.sizeIn(minWidth=Compact.badge,minHeight=Compact.badge).background(zoneColor(a.group).copy(alpha=.16f),RoundedCornerShape(10.dp)),
                contentAlignment=Alignment.Center) {
                Text(a.number.toString(),fontSize=13.sp,fontWeight=FontWeight.Bold,color=Ink)
            }
            Column(Modifier.weight(1f)) {
                Text(ui.atlas.name(a),fontWeight=FontWeight.SemiBold)
                Text(ui.holderNames(a.number) ?: "Territory ${a.number}", style=MaterialTheme.typography.bodySmall, color=Muted,
                    maxLines=2, overflow=TextOverflow.Ellipsis)
                if (dueNote != null) {
                    Text(dueNote, style=MaterialTheme.typography.labelSmall, color=ui.status(a.number).tint)
                }
            }
            StatusPill(ui.status(a.number))
        }
    }
}
