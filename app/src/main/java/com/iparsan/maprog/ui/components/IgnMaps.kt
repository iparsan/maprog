package com.iparsan.maprog.ui.components

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.iparsan.maprog.BuildConfig
import com.iparsan.maprog.util.TrackPt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/**
 * Mapas del Instituto Geográfico Nacional (IGN) mediante su servicio WMTS.
 * Licencia CC BY 4.0: hay que mostrar «CC BY 4.0 ign.es» junto al mapa (lo hace la capa de créditos del mapa).
 */
/** Mapa Topográfico Nacional (el de toda la vida de montaña). Es el que se descarga para usar sin conexión. */
object IgnTopo : OnlineTileSourceBase(
    "IGN-MTN", 4, 17, 256, ".jpg", arrayOf("https://www.ign.es/wmts/mapa-raster"), "Mapa: CC BY 4.0 ign.es",
) {
    override fun getTileURLString(index: Long): String =
        baseUrl + "?service=WMTS&request=GetTile&version=1.0.0&layer=MTN&style=default" +
            "&tilematrixset=GoogleMapsCompatible&format=image/jpeg" +
            "&TileMatrix=${MapTileIndex.getZoom(index)}&TileCol=${MapTileIndex.getX(index)}&TileRow=${MapTileIndex.getY(index)}"
}

/** Ortofoto del PNOA (vista aérea oficial). */
object IgnOrto : OnlineTileSourceBase(
    "IGN-PNOA", 4, 19, 256, ".jpg", arrayOf("https://www.ign.es/wmts/pnoa-ma"), "Ortofoto PNOA: CC BY 4.0 scne.es",
) {
    override fun getTileURLString(index: Long): String =
        baseUrl + "?service=WMTS&request=GetTile&version=1.0.0&layer=OI.OrthoimageCoverage&style=default" +
            "&tilematrixset=GoogleMapsCompatible&format=image/jpeg" +
            "&TileMatrix=${MapTileIndex.getZoom(index)}&TileCol=${MapTileIndex.getX(index)}&TileRow=${MapTileIndex.getY(index)}"
}

/** ¿Hay conexión a internet? Se actualiza solo cuando cambia la red. */
object Connectivity {
    val online = mutableStateOf(true)

    fun init(context: Context) {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        online.value = cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online.value = true }
            override fun onLost(network: Network) { online.value = false }
        })
    }
}

/**
 * Mapas para usar sin conexión: descarga el mapa topográfico del IGN de una franja alrededor de una ruta
 * (1,5 km a cada lado, de zoom 11 a 16) y lo guarda en la caché de mapas del móvil.
 */
object OfflineMaps {
    data class Info(val name: String, val tiles: Int, val bytes: Long, val date: Long)
    data class Progress(val done: Int, val total: Int, val finished: Boolean = false, val failed: Int = 0)

    /** Descargas en curso o acabadas en esta sesión, por clave de ruta («trail:<id>») */
    val progress = mutableStateMapOf<String, Progress>()
    /** Rutas con el mapa descargado (se guarda en el móvil) */
    val downloaded = mutableStateMapOf<String, Info>()

    private const val Z_MIN = 11
    private const val Z_MAX = 16
    private const val CORREDOR_M = 1500.0
    private const val MAX_TESELAS = 4000
    private const val TESELA_MEDIA_BYTES = 22_000L // estimación para avisar del tamaño

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var prefs: SharedPreferences? = null
    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }

    fun init(context: Context) {
        val p = context.getSharedPreferences("mapas_sin_conexion", Context.MODE_PRIVATE)
        prefs = p
        p.all.forEach { (k, v) ->
            val parts = (v as? String)?.split('\u0001') ?: return@forEach
            if (parts.size == 4) downloaded[k] = Info(parts[0], parts[1].toInt(), parts[2].toLong(), parts[3].toLong())
        }
    }

    fun key(localId: Long) = "trail:$localId"

    /** Teselas que cubren la franja de la ruta, de zoom 11 a 16 (si es enorme, se baja el zoom máximo). */
    fun tilesFor(points: List<TrackPt>): Set<Long> {
        if (points.size < 2) return emptySet()
        var zMax = Z_MAX
        while (true) {
            val set = LinkedHashSet<Long>()
            for (z in Z_MIN..zMax) {
                val n = 1 shl z
                val tileM = 40_075_016.0 * cos(Math.toRadians(points[0].lat)) / n
                val r = ceil(CORREDOR_M / tileM).toInt()
                val paso = tileM / 2 // puntos intermedios cada media tesela
                var prev: TrackPt? = null
                for (p in points) {
                    val a = prev
                    val muestras = if (a == null) listOf(p) else {
                        val k = maxOf(1, (distanciaM(a, p) / paso).toInt())
                        (1..k).map { i -> TrackPt(a.lat + (p.lat - a.lat) * i / k, a.lon + (p.lon - a.lon) * i / k) }
                    }
                    for (m in muestras) {
                        val x = floor((m.lon + 180.0) / 360.0 * n).toInt()
                        val latR = Math.toRadians(m.lat)
                        val y = floor((1.0 - ln(tan(latR) + 1.0 / cos(latR)) / PI) / 2.0 * n).toInt()
                        for (dx in -r..r) for (dy in -r..r) {
                            val tx = x + dx; val ty = y + dy
                            if (tx in 0 until n && ty in 0 until n) set.add(MapTileIndex.getTileIndex(z, tx, ty))
                        }
                    }
                    prev = p
                }
            }
            if (set.size <= MAX_TESELAS || zMax <= 14) return set
            zMax-- // rutas muy largas (GR enteros): se quita el zoom más cercano
        }
    }

    fun estimatedMb(points: List<TrackPt>): Int = ((tilesFor(points).size * TESELA_MEDIA_BYTES) / 1_000_000L).toInt().coerceAtLeast(1)

    /** Descarga (en segundo plano) el mapa de la ruta. Si ya está o se está descargando, no hace nada. */
    fun download(key: String, name: String, points: List<TrackPt>) {
        if (downloaded.containsKey(key) || progress[key]?.finished == false) return
        if (!Connectivity.online.value) return
        scope.launch {
            val tiles = tilesFor(points).toList()
            progress[key] = Progress(0, tiles.size)
            val writer = SqlTileWriter()
            val caducidad = System.currentTimeMillis() + 365L * 24 * 3600 * 1000 // se guardan un año
            val ua = "Maprog/${BuildConfig.VERSION_NAME} (https://github.com/iparsan/maprog)"
            var hechas = 0; var fallos = 0; var bytes = 0L
            // De 4 en 4 para no saturar el servidor del IGN
            for (bloque in tiles.chunked(4)) {
                val res = bloque.map { idx ->
                    async {
                        if (writer.exists(IgnTopo, idx)) return@async 0L
                        runCatching {
                            http.newCall(Request.Builder().url(IgnTopo.getTileURLString(idx)).header("User-Agent", ua).build()).execute().use { r ->
                                val body = r.body?.bytes()
                                if (!r.isSuccessful || body == null || body.isEmpty()) -1L
                                else { writer.saveFile(IgnTopo, idx, ByteArrayInputStream(body), caducidad); body.size.toLong() }
                            }
                        }.getOrDefault(-1L)
                    }
                }.awaitAll()
                res.forEach { if (it < 0) fallos++ else bytes += it }
                hechas += bloque.size
                progress[key] = Progress(hechas, tiles.size, failed = fallos)
                if (!Connectivity.online.value) break // sin conexión: se deja lo descargado
            }
            val completa = hechas >= tiles.size && fallos <= tiles.size / 20
            progress[key] = Progress(hechas, tiles.size, finished = true, failed = fallos)
            if (completa) {
                val info = Info(name, tiles.size, bytes, System.currentTimeMillis())
                downloaded[key] = info
                prefs?.edit()?.putString(key, listOf(info.name, info.tiles, info.bytes, info.date).joinToString("\u0001"))?.apply()
            }
        }
    }

    fun totalBytes(): Long = downloaded.values.sumOf { it.bytes }

    /** Borra todos los mapas descargados (las rutas guardadas siguen en el móvil). */
    fun deleteAll() {
        scope.launch {
            runCatching { SqlTileWriter().purgeCache(IgnTopo.name()) }
            prefs?.edit()?.clear()?.apply()
            downloaded.clear()
            progress.clear()
        }
    }

    private fun distanciaM(a: TrackPt, b: TrackPt): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon) * cos(Math.toRadians((a.lat + b.lat) / 2))
        return 6_371_000.0 * kotlin.math.sqrt(dLat * dLat + dLon * dLon)
    }
}
