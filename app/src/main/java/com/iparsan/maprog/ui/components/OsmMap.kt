package com.iparsan.maprog.ui.components

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iparsan.maprog.ui.theme.PositionBlue
import com.iparsan.maprog.ui.theme.TrackOrange
import com.iparsan.maprog.util.TrackPt
import com.iparsan.maprog.util.WaypointTypes
import com.iparsan.maprog.util.Wpt
import com.google.android.gms.maps.GoogleMap
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.compass.CompassOverlay
import org.osmdroid.views.overlay.compass.InternalCompassOrientationProvider
import org.osmdroid.views.overlay.ScaleBarOverlay

/**
 * Capas de mapa disponibles. Las de OpenStreetMap son libres y no necesitan clave;
 * las de Google usan el Maps SDK for Android y solo aparecen si la app tiene clave y el móvil tiene Google Play.
 */
enum class MapLayer(
    val label: String,
    val short: String,
    val source: ITileSource?,
    val googleType: Int = GoogleMap.MAP_TYPE_NONE,
) {
    TOPO("Topográfico (OpenTopoMap)", "⛰️ Topo", TileSourceFactory.OpenTopo),
    OSM("OpenStreetMap", "🗺️ Callejero", TileSourceFactory.MAPNIK),
    IGN("Mapa topográfico IGN (se puede descargar)", "🧭 IGN", IgnTopo),
    IGN_ORTO("Foto aérea IGN (PNOA)", "📷 Aérea IGN", IgnOrto),
    GOOGLE("Google Maps", "🌐 Google", null, GoogleMap.MAP_TYPE_NORMAL),
    GOOGLE_SAT("Google Satélite", "🛰️ Satélite", null, GoogleMap.MAP_TYPE_HYBRID),
    GOOGLE_TERRAIN("Google Relieve", "🏔️ Relieve", null, GoogleMap.MAP_TYPE_TERRAIN);

    val isGoogle: Boolean get() = source == null

    /** Créditos obligatorios de cada mapa (Google pone los suyos dentro del propio mapa). */
    val credits: String?
        get() = when (this) {
            TOPO -> "© OpenStreetMap · OpenTopoMap (CC-BY-SA)"
            OSM -> "© colaboradores de OpenStreetMap"
            IGN -> "Mapa: CC BY 4.0 ign.es"
            IGN_ORTO -> "Ortofoto PNOA: CC BY 4.0 scne.es"
            else -> null
        }

    companion object {
        /** Capas que se pueden usar en este móvil. */
        fun available(context: Context): List<MapLayer> =
            if (GoogleMaps.available(context)) entries.toList() else entries.filter { !it.isGoogle }
    }
}

/** Capa elegida por el usuario. Se guarda en el móvil y es la misma en todas las pantallas. */
object MapPrefs {
    private var prefs: SharedPreferences? = null
    private val state = mutableStateOf(MapLayer.TOPO)
    val layer: MapLayer get() = state.value

    fun init(context: Context) {
        val p = context.getSharedPreferences("mapa", Context.MODE_PRIVATE)
        prefs = p
        val saved = runCatching { MapLayer.valueOf(p.getString("capa", MapLayer.TOPO.name) ?: MapLayer.TOPO.name) }
            .getOrDefault(MapLayer.TOPO)
        state.value = if (saved in MapLayer.available(context)) saved else MapLayer.TOPO
    }

    fun set(layer: MapLayer) {
        state.value = layer
        prefs?.edit()?.putString("capa", layer.name)?.apply()
    }

    /** Pasa a la siguiente capa disponible (botón de capas). */
    fun next(context: Context) {
        val list = MapLayer.available(context)
        val i = list.indexOf(layer)
        set(list[(i + 1) % list.size])
    }
}

/** Botones + y − propios: actúan sobre el mapa que se está viendo (OpenStreetMap o Google). */
object MapZoom {
    internal var zoomIn: (() -> Unit)? = null
    internal var zoomOut: (() -> Unit)? = null

    internal fun attach(zIn: () -> Unit, zOut: () -> Unit) { zoomIn = zIn; zoomOut = zOut }
    internal fun detach(zIn: () -> Unit) { if (zoomIn === zIn) { zoomIn = null; zoomOut = null } }
}

/** Una línea a pintar en el mapa. */
data class MapLine(val points: List<TrackPt>, val color: Int, val width: Float = 10f)

/** Un marcador a pintar en el mapa (salida, llegada, waypoints, rutas del explorador...). */
data class MapPin(
    val lat: Double,
    val lon: Double,
    val title: String,
    val emoji: String = "📍",
    val onClick: (() -> Unit)? = null,
)

/**
 * Mapa de Maprog dentro de Compose. Según la capa usa OpenStreetMap (osmdroid) o Google Maps.
 * Pinta líneas, marcadores, la posición actual y, opcionalmente, ajusta la vista a la ruta.
 */
@Composable
fun OsmMap(
    modifier: Modifier = Modifier,
    layer: MapLayer = MapLayer.TOPO,
    lines: List<MapLine> = emptyList(),
    pins: List<MapPin> = emptyList(),
    myLat: Double? = null,
    myLon: Double? = null,
    fitTo: List<TrackPt>? = null,
    follow: Boolean = false,
    showCompass: Boolean = false,
    initialCenter: GeoPoint = GeoPoint(37.05, -3.35), // Sierra Nevada / Alpujarra por defecto
    initialZoom: Double = 11.0,
    onMapMoved: ((BoundingBox) -> Unit)? = null,
    onMapReady: ((MapView) -> Unit)? = null,
) {
    val context = LocalContext.current
    // Sin conexión se usa el mapa del IGN, que es el que Maprog descarga para las rutas
    val online by Connectivity.online
    @Suppress("NAME_SHADOWING")
    val layer = if (!online && layer != MapLayer.IGN) MapLayer.IGN else layer
    val useGoogle = layer.isGoogle && GoogleMaps.available(context)
    androidx.compose.foundation.layout.Box(modifier.clipToBounds()) {
    if (useGoogle) {
        GoogleMapView(
            modifier = Modifier.matchParentSize(),
            mapType = layer.googleType,
            lines = lines,
            pins = pins,
            myLat = myLat,
            myLon = myLon,
            fitTo = fitTo,
            follow = follow,
            showCompass = showCompass,
            initialCenter = initialCenter,
            initialZoom = initialZoom,
            onMapMoved = onMapMoved,
        )
    } else {
        OsmdroidMap(
            Modifier.matchParentSize(), if (layer.isGoogle) MapLayer.TOPO else layer, lines, pins, myLat, myLon, fitTo, follow,
            showCompass, initialCenter, initialZoom, onMapMoved, onMapReady,
        )
        // Créditos: etiqueta pequeña con fondo oscuro semitransparente, legible sobre cualquier mapa
        (if (layer.isGoogle) MapLayer.TOPO else layer).credits?.let { txt ->
            androidx.compose.material3.Text(
                txt,
                Modifier.align(androidx.compose.ui.Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp),
                maxLines = 1,
            )
        }
    }
    }
}

@Composable
private fun OsmdroidMap(
    modifier: Modifier = Modifier,
    layer: MapLayer = MapLayer.TOPO,
    lines: List<MapLine> = emptyList(),
    pins: List<MapPin> = emptyList(),
    myLat: Double? = null,
    myLon: Double? = null,
    fitTo: List<TrackPt>? = null,
    follow: Boolean = false,
    showCompass: Boolean = false,
    initialCenter: GeoPoint = GeoPoint(37.05, -3.35), // Sierra Nevada / Alpujarra por defecto
    initialZoom: Double = 11.0,
    onMapMoved: ((BoundingBox) -> Unit)? = null,
    onMapReady: ((MapView) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state = remember { MapState() }

    val map = remember {
        MapView(context).apply {
            setMultiTouchControls(true)
            // Sin los botones cuadrados blancos de osmdroid: Maprog pone los suyos (MapZoom / LayerPicker)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            controller.setZoom(initialZoom)
            controller.setCenter(initialCenter)
            // Escala arriba a la izquierda, con borde blanco para leerse también sobre la foto aérea
            val dens = context.resources.displayMetrics.density
            overlays.add(ScaleBarOverlay(this).apply {
                setAlignBottom(false); setAlignRight(false); setCentred(false)
                setScaleBarOffset((10 * dens).toInt(), (10 * dens).toInt())
                textPaint.setShadowLayer(3 * dens, 0f, 0f, android.graphics.Color.WHITE)
                textPaint.isFakeBoldText = true
                barPaint.setShadowLayer(2 * dens, 0f, 0f, android.graphics.Color.WHITE)
            })
        }
    }

    DisposableEffect(map) {
        val zIn: () -> Unit = { map.controller.zoomIn() }
        MapZoom.attach(zIn) { map.controller.zoomOut() }
        onDispose { MapZoom.detach(zIn) }
    }

    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            map.onDetach()
        }
    }

    AndroidView(
        // clipToBounds: el mapa no se dibuja fuera de su recuadro (antes tapaba el texto de la ficha)
        modifier = modifier.clipToBounds(),
        factory = {
            onMapReady?.invoke(map)
            if (onMapMoved != null) {
                map.addMapListener(object : MapListener {
                    override fun onScroll(event: ScrollEvent?): Boolean { onMapMoved(map.boundingBox); return false }
                    override fun onZoom(event: ZoomEvent?): Boolean { onMapMoved(map.boundingBox); return false }
                })
            }
            map
        },
        update = { m ->
            val src = layer.source ?: TileSourceFactory.OpenTopo
            if (m.tileProvider.tileSource != src) m.setTileSource(src)

            // Quita las capas dinámicas anteriores y vuelve a pintar
            m.overlays.removeAll(state.dynamic)
            state.dynamic.clear()

            lines.forEach { l ->
                if (l.points.size >= 2) {
                    val pl = Polyline(m).apply {
                        setPoints(l.points.map { GeoPoint(it.lat, it.lon, it.ele) })
                        outlinePaint.color = l.color
                        outlinePaint.strokeWidth = l.width
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                        isGeodesic = false
                    }
                    state.dynamic.add(pl)
                }
            }
            pins.forEach { p ->
                val mk = Marker(m).apply {
                    position = GeoPoint(p.lat, p.lon)
                    title = p.title
                    icon = EmojiDrawable(m.context, p.emoji)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    if (p.onClick != null) setOnMarkerClickListener { _, _ -> p.onClick.invoke(); true }
                }
                state.dynamic.add(mk)
            }
            if (myLat != null && myLon != null) {
                val me = Marker(m).apply {
                    position = GeoPoint(myLat, myLon)
                    icon = DotDrawable(PositionBlue.toArgb())
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setInfoWindow(null)
                    title = "Tú"
                }
                state.dynamic.add(me)
                if (follow) m.controller.animateTo(GeoPoint(myLat, myLon))
            }
            m.overlays.addAll(state.dynamic)

            if (showCompass && state.compass == null) {
                val c = CompassOverlay(m.context, InternalCompassOrientationProvider(m.context), m)
                c.enableCompass()
                m.overlays.add(c)
                state.compass = c
            }

            val fit = fitTo
            if (fit != null && fit.size >= 2 && state.fittedTo !== fit) {
                state.fittedTo = fit
                val box = BoundingBox.fromGeoPoints(fit.map { GeoPoint(it.lat, it.lon) })
                m.post { m.zoomToBoundingBox(box.increaseByScale(1.25f), false) }
            }
            m.invalidate()
        },
    )
}

private class MapState {
    val dynamic = mutableListOf<org.osmdroid.views.overlay.Overlay>()
    var fittedTo: List<TrackPt>? = null
    var compass: CompassOverlay? = null
}

fun trackLine(points: List<TrackPt>, color: Int = TrackOrange.toArgb(), width: Float = 10f) = MapLine(points, color, width)

fun waypointPins(wpts: List<Wpt>, onClick: ((Wpt) -> Unit)? = null) = wpts.map { w ->
    MapPin(w.lat, w.lon, w.name, WaypointTypes.emoji(w.type), onClick?.let { { it(w) } })
}

fun startEndPins(points: List<TrackPt>): List<MapPin> {
    if (points.isEmpty()) return emptyList()
    val s = points.first()
    val e = points.last()
    return listOf(MapPin(s.lat, s.lon, "Salida", "🟢"), MapPin(e.lat, e.lon, "Llegada", "🏁"))
}

/**
 * Botón de capas: abre un menú para elegir el mapa (OpenStreetMap, topográfico o los de Google).
 * La elección se recuerda para todas las pantallas.
 */
@androidx.compose.runtime.Composable
fun LayerPicker(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var open by androidx.compose.runtime.remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Column(modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
    androidx.compose.foundation.layout.Box {
        androidx.compose.material3.SmallFloatingActionButton(onClick = { open = true }) {
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Filled.Layers,
                "Elegir mapa (ahora: ${MapPrefs.layer.label})",
            )
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            androidx.compose.material3.Text(
                "Tipo de mapa",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
            )
            MapLayer.available(ctx).forEach { l ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { androidx.compose.material3.Text(l.short + "  ·  " + l.label) },
                    trailingIcon = if (l == MapPrefs.layer) {
                        { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Check, null) }
                    } else null,
                    onClick = { MapPrefs.set(l); open = false },
                )
            }
        }
    }
    // Botones + y −, redondeados como el de capas, uno encima del otro
    androidx.compose.material3.SmallFloatingActionButton(onClick = { MapZoom.zoomIn?.invoke() }) {
        androidx.compose.material3.Text("+", fontSize = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp))
    }
    androidx.compose.material3.SmallFloatingActionButton(onClick = { MapZoom.zoomOut?.invoke() }) {
        androidx.compose.material3.Text("−", fontSize = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp))
    }
    }
}
