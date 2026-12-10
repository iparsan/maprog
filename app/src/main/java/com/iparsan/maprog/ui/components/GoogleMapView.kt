package com.iparsan.maprog.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.gms.maps.model.RoundCap
import com.iparsan.maprog.BuildConfig
import com.iparsan.maprog.ui.theme.PositionBlue
import com.iparsan.maprog.util.TrackPt
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint

/** ¿Se pueden usar los mapas de Google? Hace falta la clave de la API y los servicios de Google Play. */
object GoogleMaps {
    private var cached: Boolean? = null

    fun available(context: Context): Boolean = cached ?: run {
        val ok = BuildConfig.MAPS_API_KEY.isNotBlank() &&
            runCatching {
                GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
            }.getOrDefault(false)
        cached = ok
        ok
    }
}

/**
 * Mapa de Google (Maps SDK for Android) con la misma interfaz que el mapa de OpenStreetMap:
 * líneas, marcadores, tu posición, ajuste a la ruta y aviso al mover el mapa.
 */
@Composable
internal fun GoogleMapView(
    modifier: Modifier,
    mapType: Int,
    lines: List<MapLine>,
    pins: List<MapPin>,
    myLat: Double?,
    myLon: Double?,
    fitTo: List<TrackPt>?,
    follow: Boolean,
    showCompass: Boolean,
    initialCenter: GeoPoint,
    initialZoom: Double,
    onMapMoved: ((BoundingBox) -> Unit)?,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val holder = remember { GoogleHolder() }
    val mapView = remember { MapView(context).apply { onCreate(null) } }

    holder.params = GoogleParams(mapType, lines, pins, myLat, myLon, fitTo, follow, showCompass, onMapMoved)

    DisposableEffect(lifecycle) {
        // Al añadirse, el observador recibe ON_START/ON_RESUME si la pantalla ya está activa
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            val st = lifecycle.currentState
            if (st.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (st.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
            holder.map = null
            holder.zoomIn?.let { MapZoom.detach(it) }
        }
    }

    AndroidView(
        modifier = modifier.clipToBounds(),
        factory = {
            mapView.getMapAsync { g ->
                holder.map = g
                // Sin los botones de zoom de Google: se usan los + y − de Maprog
                g.uiSettings.isZoomControlsEnabled = false
                holder.zoomIn = { g.animateCamera(CameraUpdateFactory.zoomIn()) }
                MapZoom.attach(holder.zoomIn!!) { g.animateCamera(CameraUpdateFactory.zoomOut()) }
                g.uiSettings.isMapToolbarEnabled = false
                g.moveCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        LatLng(initialCenter.latitude, initialCenter.longitude), initialZoom.toFloat(),
                    ),
                )
                g.setOnMarkerClickListener { m ->
                    val action = holder.clicks[m.id]
                    if (action != null) { action(); true } else false
                }
                g.setOnCameraIdleListener {
                    val cb = holder.params?.onMapMoved ?: return@setOnCameraIdleListener
                    val b = g.projection.visibleRegion.latLngBounds
                    cb(BoundingBox(b.northeast.latitude, b.northeast.longitude, b.southwest.latitude, b.southwest.longitude))
                }
                holder.render(mapView)
            }
            mapView
        },
        update = { holder.render(mapView) },
    )
}

private data class GoogleParams(
    val mapType: Int,
    val lines: List<MapLine>,
    val pins: List<MapPin>,
    val myLat: Double?,
    val myLon: Double?,
    val fitTo: List<TrackPt>?,
    val follow: Boolean,
    val showCompass: Boolean,
    val onMapMoved: ((BoundingBox) -> Unit)?,
)

private class GoogleHolder {
    var map: GoogleMap? = null
    var zoomIn: (() -> Unit)? = null
    var params: GoogleParams? = null
    var fittedTo: List<TrackPt>? = null
    val clicks = mutableMapOf<String, () -> Unit>()
    private val icons = mutableMapOf<String, BitmapDescriptor>()

    private fun icon(key: String, make: () -> Drawable): BitmapDescriptor =
        icons.getOrPut(key) { BitmapDescriptorFactory.fromBitmap(make().toBitmap()) }

    fun render(view: MapView) {
        val g = map ?: return
        val p = params ?: return
        val ctx = view.context

        if (g.mapType != p.mapType) g.mapType = p.mapType
        g.uiSettings.isCompassEnabled = p.showCompass

        g.clear()
        clicks.clear()
        p.lines.forEach { l ->
            if (l.points.size >= 2) {
                g.addPolyline(
                    PolylineOptions()
                        .addAll(l.points.map { LatLng(it.lat, it.lon) })
                        .color(l.color)
                        .width(l.width)
                        .jointType(JointType.ROUND)
                        .startCap(RoundCap())
                        .endCap(RoundCap()),
                )
            }
        }
        p.pins.forEach { pin ->
            val m = g.addMarker(
                MarkerOptions()
                    .position(LatLng(pin.lat, pin.lon))
                    .title(pin.title)
                    .anchor(0.5f, 1f)
                    .icon(icon("e:" + pin.emoji) { EmojiDrawable(ctx, pin.emoji) }),
            )
            val action = pin.onClick
            if (m != null && action != null) clicks[m.id] = action
        }
        val lat = p.myLat
        val lon = p.myLon
        if (lat != null && lon != null) {
            g.addMarker(
                MarkerOptions()
                    .position(LatLng(lat, lon))
                    .title("Tú")
                    .anchor(0.5f, 0.5f)
                    .zIndex(10f)
                    .icon(icon("yo") { DotDrawable(PositionBlue.toArgb()) }),
            )
            if (p.follow) g.animateCamera(CameraUpdateFactory.newLatLng(LatLng(lat, lon)))
        }

        val fit = p.fitTo
        if (fit != null && fit.size >= 2 && fittedTo !== fit) {
            fittedTo = fit
            val b = LatLngBounds.builder()
            fit.forEach { b.include(LatLng(it.lat, it.lon)) }
            val bounds = b.build()
            val pad = (48 * ctx.resources.displayMetrics.density).toInt()
            g.setOnMapLoadedCallback {
                runCatching { g.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, pad)) }
            }
            view.post { runCatching { g.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, pad)) } }
        }
    }
}

private fun Drawable.toBitmap(): Bitmap {
    val w = intrinsicWidth.coerceAtLeast(1)
    val h = intrinsicHeight.coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    setBounds(0, 0, w, h)
    draw(Canvas(bmp))
    return bmp
}
