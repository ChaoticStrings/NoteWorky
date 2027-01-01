package com.noteworky.app.ui.note

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.noteworky.app.place.Places
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.MapsLink
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

/**
 * Where: a text box over a map. Type a place, or paste a Google Maps link and the pin
 * jumps there. Tap the map to drop or move the pin.
 *
 * Full screen, not a bottom sheet: a sheet grabs vertical drags to close itself, so
 * panning the map would keep dragging the sheet away.
 */
@Composable
fun WhereScreen(
    initialLabel: String?,
    initialLat: Double?,
    initialLng: Double?,
    onDismiss: () -> Unit,
    onSave: (String?, Double?, Double?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(initialLabel ?: "") }
    var lat by remember { mutableStateOf(initialLat) }
    var lng by remember { mutableStateOf(initialLng) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    fun applyLink(raw: String) {
        val url = MapsLink.findUrl(raw) ?: return
        val parsed = MapsLink.parse(url) ?: return
        val label = raw.substringBefore(url).lines().firstOrNull { it.isNotBlank() }?.trim()
        if (parsed.needsResolve) {
            busy = true; note = null
            scope.launch {
                val long = Places.resolve(url)?.let(MapsLink::parse)
                busy = false
                if (long?.hasPin == true) { lat = long.lat; lng = long.lng; text = label ?: long.label ?: "Dropped pin" }
                else note = "Couldn't open that link. Check the connection, or tap the map."
            }
        } else if (parsed.hasPin) {
            lat = parsed.lat; lng = parsed.lng; text = label ?: parsed.label ?: "Dropped pin"
        } else if (parsed.label != null) {
            text = parsed.label ?: text
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = NW.Ground) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close", tint = NW.Ink) }
                    Text("Where", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = NW.Ink)
                    if (busy) CircularProgressIndicator(Modifier.padding(end = 12.dp).padding(4.dp), strokeWidth = 2.dp, color = NW.Teal)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { v ->
                        // Read a link only when it arrives in one go (a paste). Found on a phone: typing one
                        // letter by letter was read half-finished and the label came out as "Gateway+of+India/@18.92…".
                        val pasted = v.length - text.length > 1
                        text = v
                        if (pasted && MapsLink.findUrl(v) != null) applyLink(v)
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text("Place, address or Google Maps link") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (MapsLink.findUrl(text) != null) { applyLink(text); return@KeyboardActions }
                        busy = true
                        scope.launch {
                            val f = Places.geocode(context, text)
                            busy = false
                            if (f != null) { lat = f.lat; lng = f.lng } else note = "Not found on the map. Tap the map to drop a pin."
                        }
                    }),
                    trailingIcon = { Icon(Icons.Outlined.Search, null, tint = NW.InkSoft) },
                )
                note?.let { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = NW.Amber) }
                // clipToBounds: osmdroid's View ignores its bounds inside a dialog window and drew
                // over the whole screen on a phone, hiding the text box and Save.
                Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(16.dp)).clipToBounds()) {
                    PinMap(lat, lng) { a, b -> lat = a; lng = b; note = null; if (text.isBlank()) text = "Dropped pin" }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (text.isNotBlank() || lat != null) OutlinedButton(
                        onClick = {
                            val uri = Uri.parse(MapsLink.geoUri(lat, lng, text))
                            try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, "No maps app on this phone.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Icon(Icons.Outlined.Map, null); Text(" Open in Maps") }
                    if (initialLabel != null) OutlinedButton(onClick = { onSave(null, null, null) }, Modifier.weight(1f)) { Text("Remove") }
                    Button(
                        onClick = { keyboard?.hide(); onSave(text, lat, lng) }, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = NW.Teal, contentColor = NW.OnTeal),
                    ) { Text("Save") }
                }
            }
        }
    }
}

/** osmdroid's View in Compose. Its own lifecycle (onResume/onPause/onDetach) must be driven by hand. */
@Composable
private fun PinMap(lat: Double?, lng: Double?, onPick: (Double, Double) -> Unit) {
    if (LocalInspectionMode.current) return
    val context = LocalContext.current
    val map = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
        }
    }
    val marker = remember { Marker(map).apply { setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM); isDraggable = true } }
    DisposableEffect(map) {
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean { onPick(p.latitude, p.longitude); return true }
            override fun longPressHelper(p: GeoPoint): Boolean { onPick(p.latitude, p.longitude); return true }
        }))
        marker.setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
            override fun onMarkerDrag(m: Marker) {}
            override fun onMarkerDragStart(m: Marker) {}
            override fun onMarkerDragEnd(m: Marker) { onPick(m.position.latitude, m.position.longitude) }
        })
        map.onResume()
        onDispose { map.onPause(); map.onDetach() }
    }
    LaunchedEffect(lat, lng) {
        if (lat != null && lng != null) {
            val p = GeoPoint(lat, lng)
            marker.position = p
            if (marker !in map.overlays) map.overlays.add(marker)
            map.controller.setZoom(maxOf(map.zoomLevelDouble, 16.0))
            map.controller.animateTo(p)
        } else {
            // No pin yet: start over India at a zoom where a city is one tap away.
            map.controller.setZoom(5.0)
            map.controller.setCenter(GeoPoint(21.0, 78.0))
        }
        map.invalidate()
    }
    AndroidView({ map }, Modifier.fillMaxSize().clipToBounds())
}
