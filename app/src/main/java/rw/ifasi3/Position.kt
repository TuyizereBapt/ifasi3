package rw.ifasi3

import android.Manifest.permission.*
import android.app.Activity
import android.content.*
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.*
import androidx.core.net.toUri
import android.provider.Settings
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.delay

data class Fix(val at: Point, val accuracy: Float, val timestamp: Long)
data class PositionState(val fix: Fix?, val tracking: Boolean, val toggle: () -> Unit)

private fun Context.permitted(key: String) = ContextCompat.checkSelfPermission(this,key) == PERMISSION_GRANTED
private fun Context.allowed() = permitted(ACCESS_COARSE_LOCATION) || permitted(ACCESS_FINE_LOCATION)

@Composable
fun rememberPosition(): PositionState {
    val context = LocalContext.current
    var tracking by rememberSaveable { mutableStateOf(false) }
    var prompt by rememberSaveable { mutableStateOf(false) }
    var fix by remember { mutableStateOf<Fix?>(null) }
    var denied by rememberSaveable { mutableStateOf(false) }
    fun toast(text: String) = Toast.makeText(context,text,Toast.LENGTH_SHORT).show()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        tracking = context.allowed()
        denied = !tracking
        if (denied) toast("Location is off. The map still works.")
    }
    if (prompt) {
        val settings = denied && (context as? Activity)?.shouldShowRequestPermissionRationale(ACCESS_COARSE_LOCATION) == false
        AlertDialog(onDismissRequest = { prompt = false }, title = { Text("Show my location") },
            text = { Text("Use location on this map to compare your position with the territory boundary. Precise location works best. Your position is not saved.") },
            confirmButton = {
                TextButton(onClick = {
                    prompt = false
                    if (settings) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        "package:${context.packageName}".toUri()))
                    else launcher.launch(arrayOf(ACCESS_COARSE_LOCATION,ACCESS_FINE_LOCATION))
                }) { Text(if (settings) "Open settings" else "Continue") }
            }, dismissButton = { TextButton(onClick = { prompt = false }) { Text("Cancel") } })
    }
    if (tracking) {
        LifecycleStartEffect(context) {
            val manager = context.getSystemService(LocationManager::class.java)
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (location.hasAccuracy() && location.elapsedRealtimeNanos >= (fix?.timestamp ?: 0L)) {
                        fix = Fix(Point.from(location.latitude,location.longitude),
                            location.accuracy,location.elapsedRealtimeNanos)
                    }
                }
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) { fix = null }
                @Deprecated("Legacy Android callback")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            try {
                val sources = manager?.getProviders(true).orEmpty().filter {
                    (it == LocationManager.GPS_PROVIDER && context.permitted(ACCESS_FINE_LOCATION)) ||
                        (it == LocationManager.NETWORK_PROVIDER && context.allowed())
                }
                if (sources.isEmpty()) {
                    toast("Enable device location or allow precise location.")
                    tracking = false
                }
                for (source in sources) manager?.requestLocationUpdates(
                    source, 2000L, 0f, listener, Looper.getMainLooper()
                )
            } catch (_: SecurityException) {
                toast("Location permission is unavailable.")
                tracking = false
            }
            onStopOrDispose {
                try { manager?.removeUpdates(listener) } catch (_: SecurityException) { }
                fix = null
            }
        }
        LaunchedEffect(fix) {
            val reading = fix ?: return@LaunchedEffect
            delay((30_000 - (SystemClock.elapsedRealtimeNanos()-reading.timestamp)/1_000_000L).coerceAtLeast(0))
            if (reading == fix) fix = null
        }
    }
    val toggle: () -> Unit = {
        when {
            tracking -> { tracking = false; toast("Location off") }
            context.allowed() -> { tracking = true; toast("Finding your position…") }
            else -> prompt = true
        }
    }
    return PositionState(fix, tracking, toggle)
}

fun walk(context: Context, entry: EntryPoint) {
    val uri = "https://www.google.com/maps/dir/".toUri().buildUpon()
        .appendQueryParameter("api","1")
        .appendQueryParameter("destination","${entry.latitude},${entry.longitude}")
        .appendQueryParameter("travelmode","walking").build()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context,"No map app or browser available.",Toast.LENGTH_LONG).show()
    }
}
