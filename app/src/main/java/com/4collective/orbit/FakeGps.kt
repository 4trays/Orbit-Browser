package com.fourcollective.orbit

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class Place(val name: String, val lat: Double, val lon: Double)

private const val SITE = "https://github.com/4trays/Orbit-Browser"

private fun coordinates(lat: Double, lon: Double) = "%.5f, %.5f".format(java.util.Locale.US, lat, lon)

private fun load(context: Context, key: String) = runCatching {
    val array = JSONArray(context.getSharedPreferences("orbit", 0).getString(key, "[]"))
    List(array.length()) { array.getJSONObject(it).let { item -> Place(item.getString("n"), item.getDouble("a"), item.getDouble("o")) } }
}.getOrDefault(emptyList())

private fun save(context: Context, key: String, places: List<Place>) {
    val array = JSONArray()
    places.forEach { array.put(JSONObject().put("n", it.name).put("a", it.lat).put("o", it.lon)) }
    context.getSharedPreferences("orbit", 0).edit().putString(key, array.toString()).apply()
}

private fun search(query: String): List<Place> {
    val connection = URL("https://nominatim.openstreetmap.org/search?format=json&limit=5&q=${Uri.encode(query)}").openConnection() as HttpURLConnection
    connection.setRequestProperty("User-Agent", "OrbitBrowser ($SITE)")
    val array = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
    return List(array.length()) { array.getJSONObject(it).let { item -> Place(item.getString("display_name"), item.getDouble("lat"), item.getDouble("lon")) } }
}

private fun page(lat: Double, lon: Double) = """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.css">
<script src="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.js"></script>
<style>html,body{margin:0;height:100%}#m{position:fixed;inset:0}</style></head><body><div id="m"></div><script>
const map=L.map('m',{attributionControl:false}).setView([$lat,$lon],13);
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; OpenStreetMap'}).addTo(map);
const icon=L.divIcon({className:'',iconSize:[28,28],iconAnchor:[14,33],html:'<div style="box-sizing:border-box;width:28px;height:28px;background:#ef4444;border:3px solid #fff;border-radius:50% 50% 50% 0;transform:rotate(-45deg);box-shadow:0 2px 8px rgba(0,0,0,.5)"></div>'});
const pin=L.marker([$lat,$lon],{icon:icon,draggable:true,zIndexOffset:1000}).addTo(map);
function choose(point){const p=point.wrap();pin.setLatLng(p);Orbit.pick(p.lat,p.lng)}
pin.on('dragend',()=>choose(pin.getLatLng()));
function show(a,o){pin.setLatLng([a,o]);map.setView([a,o],14)}
map.on('click',e=>choose(e.latlng));
new ResizeObserver(()=>map.invalidateSize()).observe(document.getElementById('m'));setTimeout(()=>map.invalidateSize(),400);
</script></body></html>"""

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun FakeGpsPage(browser: Browser, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lat by remember { mutableStateOf(browser.gpsLat) }
    var lon by remember { mutableStateOf(browser.gpsLon) }
    var name by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Place>()) }
    var favorites by remember { mutableStateOf(load(context, "gpsFavorites")) }
    var recent by remember { mutableStateOf(load(context, "gpsRecent")) }

    val map = remember {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = settings.userAgentString + " OrbitBrowser"
            addJavascriptInterface(object {
                @JavascriptInterface
                fun pick(a: Double, o: Double) {
                    post {
                        lat = a
                        lon = o
                        name = ""
                        results = emptyList()
                    }
                }
            }, "Orbit")
            setOnTouchListener { view, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) view.parent.requestDisallowInterceptTouchEvent(true)
                false
            }
            loadDataWithBaseURL(SITE, page(browser.gpsLat, browser.gpsLon), "text/html", "utf-8", null)
        }
    }
    DisposableEffect(Unit) { onDispose { map.destroy() } }

    fun select(place: Place) {
        lat = place.lat
        lon = place.lon
        name = place.name
        results = emptyList()
        map.evaluateJavascript("show(${place.lat},${place.lon})", null)
    }

    fun find() {
        val parts = query.split(",").map { it.trim().toDoubleOrNull() }
        val a = parts.getOrNull(0)
        val o = parts.getOrNull(1)
        if (parts.size == 2 && a != null && o != null && a in -90.0..90.0 && o in -180.0..180.0) return select(Place("", a, o))
        if (query.isBlank()) return
        message = "Searching..."
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { search(query) } }
            results = found.getOrDefault(emptyList())
            message = if (found.isFailure) "Search failed" else if (results.isEmpty()) "No places found" else ""
        }
    }

    fun start() {
        val place = Place(name.ifBlank { coordinates(lat, lon) }, lat, lon)
        recent = (listOf(place) + recent.filter { it.lat != lat || it.lon != lon }).take(10)
        save(context, "gpsRecent", recent)
        browser.setGps(true, lat, lon)
    }

    fun favorite() {
        val place = Place(name.ifBlank { coordinates(lat, lon) }, lat, lon)
        favorites = listOf(place) + favorites.filter { it.lat != lat || it.lon != lon }
        save(context, "gpsFavorites", favorites)
        Notice.show("Added to favorites")
    }

    Page("Fake GPS", onBack, { IconButton({ favorite() }) { Icon(Icons.Default.Star, "Add to favorites") } }) {
        val search: @Composable () -> Unit = {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth().onEnter { find() }, placeholder = { Text("Place name or lat, lon") }, singleLine = true, shape = CircleShape,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { find() })
            )
        }
        val view: @Composable (Modifier) -> Unit = {
            AndroidView({
                (map.parent as? ViewGroup)?.removeView(map)
                map
            }, it.clip(RoundedCornerShape(24.dp)))
        }
        val controls: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ start() }, Modifier.weight(1f)) {
                    Icon(Icons.Default.PlayArrow, null)
                    Text(if (browser.gpsOn) "Update" else "Start")
                }
                FilledTonalButton({ browser.setGps(false) }, enabled = browser.gpsOn) {
                    Icon(Icons.Default.Stop, null)
                    Text("Stop")
                }
            }
            Text("Selected: ${coordinates(lat, lon)}  ·  Map © OpenStreetMap", style = MaterialTheme.typography.bodySmall)
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
        }
        val places: LazyListScope.() -> Unit = {
            items(results) { Item(Icons.Default.Place, Color(0xFF93C5FD), it.name, coordinates(it.lat, it.lon), { select(it) }) }
            if (favorites.isNotEmpty()) item { Text("Favorites", Modifier.padding(8.dp), color = MaterialTheme.colorScheme.primary) }
            items(favorites) { place ->
                Item(Icons.Default.Star, Color(0xFFFCD34D), place.name, coordinates(place.lat, place.lon), { select(place) }) {
                    IconButton({
                        favorites = favorites - place
                        save(context, "gpsFavorites", favorites)
                    }) { Icon(Icons.Default.Close, "Remove") }
                }
            }
            if (recent.isNotEmpty()) item { Text("Recent", Modifier.padding(8.dp), color = MaterialTheme.colorScheme.primary) }
            items(recent) { Item(Icons.Default.History, Color(0xFFCBD5E1), it.name, coordinates(it.lat, it.lon), { select(it) }) }
        }

        if (isLandscape()) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                search()
                view(Modifier.weight(1f).fillMaxWidth())
            }
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { controls() } }
                places()
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            search()
            view(Modifier.fillMaxWidth().height(220.dp))
            controls()
            LazyColumn(Modifier.weight(1f, false), verticalArrangement = Arrangement.spacedBy(2.dp), content = places)
        }
    }
}
