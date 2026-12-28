package rw.ifasi3

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object Compact {
    val gutter = 12.dp
    val gap = 8.dp
    val touch = 48.dp
    val header = 52.dp
    val badge = 34.dp
    val card = RoundedCornerShape(12.dp)
    val sheet = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val buttonPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
}

// The launcher map's deep teal and a lighter counterpart for dark surfaces.
private val LogoTeal = Color(0xff00765e)
private val Mint = Color(0xff75e3c3)
private val PaleMint = Color(0xffdff7ee)
private val DeepTeal = Color(0xff093f38)

private val light = lightColorScheme(
    primary = LogoTeal, onPrimary = Color.White, inversePrimary = Mint,
    primaryContainer = PaleMint, onPrimaryContainer = DeepTeal,
    secondary = LogoTeal, onSecondary = Color.White,
    secondaryContainer = PaleMint, onSecondaryContainer = DeepTeal,
    surfaceTint = LogoTeal,
    background = Color(0xfff6f7fb), onBackground = Color(0xff1b2035),
    surface = Color.White, onSurface = Color(0xff1b2035),
    surfaceContainer = Color.White, surfaceContainerLow = Color(0xfff6f7fb),
    surfaceContainerHigh = Color(0xfff1f2f7), surfaceVariant = Color(0xfff1f2f7),
    onSurfaceVariant = Color(0xff636b83), outlineVariant = Color(0xffe5e7ef)
)
private val dark = darkColorScheme(
    primary = Mint, onPrimary = Color(0xff00382c), inversePrimary = LogoTeal,
    primaryContainer = DeepTeal, onPrimaryContainer = PaleMint,
    secondary = Mint, onSecondary = Color(0xff00382c),
    secondaryContainer = DeepTeal, onSecondaryContainer = PaleMint,
    surfaceTint = Mint,
    background = Color(0xff121421), onBackground = Color(0xfff0f1fa),
    surface = Color(0xff1c1f30), onSurface = Color(0xfff0f1fa),
    surfaceContainer = Color(0xff1c1f30), surfaceContainerLow = Color(0xff1c1f30),
    surfaceContainerHigh = Color(0xff282c40), surfaceVariant = Color(0xff282c40),
    onSurfaceVariant = Color(0xffadb6d0), outlineVariant = Color(0xff383e56)
)
private val compactType = Typography(
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
)

internal val Ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
internal val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val Primary: Color @Composable get() = MaterialTheme.colorScheme.primary
internal val PrimaryContainer: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
internal val Mist: Color @Composable get() = MaterialTheme.colorScheme.background
internal val Paper: Color @Composable get() = MaterialTheme.colorScheme.surface
internal val LocalDark = staticCompositionLocalOf { false }

// Saturated fills keep white text legible on small canvas markers in either theme.
internal val Status.markerColor: Color get() = when (this) {
    Status.Available -> Color(0xff087458)
    Status.Assigned -> Color(0xff205eab)
    Status.Soon -> Color(0xff935100)
    Status.Late -> Color(0xffb53749)
}
internal val Status.tint: Color @Composable get() = if (!LocalDark.current) markerColor else when (this) {
    Status.Available -> Color(0xff72dfbc)
    Status.Assigned -> Color(0xff9fcaff)
    Status.Soon -> Color(0xffffc06c)
    Status.Late -> Color(0xffff94a1)
}

private enum class Appearance { System, Light, Dark }
private val LocalShowAppearance = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
internal fun IfasiTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var mode by rememberSaveable { mutableStateOf<Appearance?>(null) }
    var open by rememberSaveable { mutableStateOf(false) }
    val preferences = remember(context) { context.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    LaunchedEffect(preferences) {
        if (mode == null) {
            val stored = withContext(Dispatchers.IO) { preferences.getString("theme", null) }
            if (mode == null) mode = Appearance.entries.find { it.name == stored } ?: Appearance.System
        }
    }
    val night = when (mode) {
        Appearance.Light -> false
        Appearance.Dark -> true
        else -> isSystemInDarkTheme()
    }
    if (!view.isInEditMode && context is Activity) {
        SideEffect {
            WindowCompat.getInsetsController(context.window, view).apply {
                isAppearanceLightStatusBars = !night
                isAppearanceLightNavigationBars = !night
            }
        }
    }
    val openSettings = remember { { open = true } }
    CompositionLocalProvider(LocalDark provides night, LocalShowAppearance provides openSettings) {
        MaterialTheme(colorScheme = if (night) dark else light, typography = compactType,
            shapes = Shapes(small = RoundedCornerShape(10.dp), medium = Compact.card, large = RoundedCornerShape(16.dp))) {
            content()
            if (open) AlertDialog(
                onDismissRequest = { open = false },
                title = { Text("Appearance") },
                text = {
                    Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                        Appearance.entries.forEach { option ->
                            val chosen = option == (mode ?: Appearance.System)
                            Row(Modifier.fillMaxWidth().heightIn(min = Compact.touch)
                                .selectable(chosen, role = Role.RadioButton, onClick = {
                                    mode = option
                                    preferences.edit { putString("theme", option.name) }
                                }), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = chosen, onClick = null)
                                Text(option.name, Modifier.padding(start = Compact.gutter))
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { open = false }) { Text("Done") } }
            )
        }
    }
}

@Composable
internal fun AppearanceButton() {
    IconButton(onClick = LocalShowAppearance.current) {
        Icon(Icons.Outlined.MoreVert, "Appearance")
    }
}

@Composable
internal fun CompactSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.heightIn(min = Compact.touch),
        singleLine = true,
        interactionSource = interactions,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Ink),
        cursorBrush = SolidColor(Primary),
        decorationBox = { innerTextField ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Surface(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    shape = Compact.card,
                    color = Paper,
                    border = BorderStroke(
                        width = if (focused) 1.5.dp else 1.dp,
                        color = if (focused) Primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 10.dp, end = if (value.isEmpty()) 10.dp else 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), tint = if (focused) Primary else Muted)
                        Box(Modifier.weight(1f).padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) {
                                Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = Muted,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            innerTextField()
                        }
                        if (value.isNotEmpty()) {
                            Box(
                                Modifier.size(36.dp).clickable(role = Role.Button) { onValueChange("") }
                                    .semantics { contentDescription = "Clear search" },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Close, null, Modifier.size(18.dp), tint = Muted)
                            }
                        }
                    }
                }
            }
        }
    )
}
