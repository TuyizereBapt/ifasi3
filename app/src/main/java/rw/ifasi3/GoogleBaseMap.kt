package rw.ifasi3

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.delay
import kotlin.math.log2
import kotlin.math.roundToInt

internal data class MapTarget(val center: Point, val dpPerMetre: Float) {
    val zoom get() = log2(360.0 * 111255.0 * dpPerMetre / 256.0).toFloat()

    fun externalUrl(layer: MapLayer): String {
        val style = if (layer == MapLayer.Satellite) "satellite" else "roadmap"
        return "https://www.google.com/maps/@?api=1&map_action=map" +
            "&center=${center.latitude}%2C${center.longitude}&zoom=${zoom.roundToInt().coerceIn(0, 21)}&basemap=$style"
    }
}

// North-up with no tilt. Use the SDK's visible bounds for the local QGIS plane.
// The longitude and latitude scales differ, and the SDK can clamp the requested zoom.
internal data class MapProjection(val center: Point, val scaleX: Float, val scaleY: Float)

private fun GoogleMap.viewport(width: Int, height: Int): MapProjection? {
    if (width <= 0 || height <= 0) return null
    val bounds = projection.visibleRegion.latLngBounds
    val sw = Point.from(bounds.southwest.latitude, bounds.southwest.longitude)
    val ne = Point.from(bounds.northeast.latitude, bounds.northeast.longitude)
    val target = cameraPosition.target
    if (ne.x <= sw.x || sw.y <= ne.y) return null
    return MapProjection(Point.from(target.latitude, target.longitude), width / (ne.x - sw.x), height / (sw.y - ne.y))
}

/** The foreground canvas owns pan, pinch, stationary holds and deliberate walking-pin placement. */
@Composable
internal fun GoogleBaseMap(
    layer: MapLayer, target: () -> MapTarget?,
    onProjection: (MapProjection?) -> Unit, unavailable: () -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestTarget by rememberUpdatedState(target)
    val publish by rememberUpdatedState(onProjection)
    val fail by rememberUpdatedState(unavailable)
    val view = remember(context) {
        if (BuildConfig.HAS_MAPS_KEY && GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS)
            MapView(context, GoogleMapOptions().liteMode(false))
        else null
    }
    if (view == null) {
        LaunchedEffect(Unit) { fail() }
        return
    }
    var map by remember(view) { mutableStateOf<GoogleMap?>(null) }
    var loaded by remember(view) { mutableStateOf(false) }
    var ready by remember(view) { mutableStateOf(false) }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize().alpha(if (ready) 1f else 0f))
    DisposableEffect(view, lifecycle) {
        var active = true
        var resumed = false
        var started = false
        fun pause() { if (resumed) { view.onPause(); resumed = false } }
        fun stop() { pause(); if (started) { view.onStop(); started = false } }
        view.onCreate(null)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> { view.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> { view.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        view.getMapAsync { google ->
            if (active) {
                google.uiSettings.apply {
                    setAllGesturesEnabled(false)
                    isZoomControlsEnabled = false
                    isMapToolbarEnabled = false
                    isCompassEnabled = false
                }
                google.isBuildingsEnabled = false
                map = google
            }
        }
        onDispose {
            active = false
            lifecycle.removeObserver(observer)
            map?.setOnMapLoadedCallback(null)
            stop()
            view.onDestroy()
        }
    }
    LaunchedEffect(map, layer) {
        val google = map ?: return@LaunchedEffect
        loaded = false
        google.mapType = if (layer == MapLayer.Satellite) GoogleMap.MAP_TYPE_HYBRID else GoogleMap.MAP_TYPE_NORMAL
        snapshotFlow { latestTarget() }.collect { next ->
            if (next != null) {
                val zoom = next.zoom
                val position = LatLng(next.center.latitude, next.center.longitude)
                google.moveCamera(CameraUpdateFactory.newLatLngZoom(position, zoom))
                fun sync() {
                    google.viewport(view.width, view.height)?.let {
                        publish(it)
                        ready = true
                    }
                }
                if (ready) sync()
                if (!loaded) google.setOnMapLoadedCallback {
                    loaded = true
                    sync()
                }
            }
        }
    }
    // Missing network, unapproved app signature or missing map tiles must not leave a blank map.
    LaunchedEffect(layer, loaded) {
        if (!loaded) {
            delay(18_000)
            fail()
        }
    }
}
