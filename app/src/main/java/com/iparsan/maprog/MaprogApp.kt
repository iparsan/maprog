package com.iparsan.maprog

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.iparsan.maprog.data.Repo
import com.iparsan.maprog.recording.RecordingService
import com.iparsan.maprog.ui.components.MapPrefs
import org.osmdroid.config.Configuration

class MaprogApp : Application(), ImageLoaderFactory {
    lateinit var repo: Repo
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        // osmdroid: identificador obligatorio para los servidores de teselas de OpenStreetMap
        Configuration.getInstance().apply {
            userAgentValue = "Maprog/${BuildConfig.VERSION_NAME} (com.iparsan.maprog)"
            osmdroidBasePath = filesDir
            osmdroidTileCache = cacheDir.resolve("tiles")
            tileFileSystemCacheMaxBytes = 300L * 1024 * 1024 // caché de mapas de 300 MB para usar sin conexión
        }
        repo = Repo(this)
        MapPrefs.init(this) // capa de mapa elegida (OpenStreetMap, Topo o Google)
        RecordingService.createChannel(this)
    }

    /**
     * Cargador de imágenes de la app (Coil). Se identifica como «Maprog»: Wikimedia Commons,
     * de donde salen las fotos de los senderos, rechaza (error 403) las peticiones que solo dicen «okhttp».
     */
    override fun newImageLoader(): ImageLoader {
        val ua = "Maprog/${BuildConfig.VERSION_NAME} (https://github.com/iparsan/maprog)"
        return ImageLoader.Builder(this)
            .okHttpClient {
                okhttp3.OkHttpClient.Builder()
                    .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", ua).build()) }
                    .build()
            }
            .crossfade(true)
            .build()
    }

    companion object {
        lateinit var instance: MaprogApp
            private set
    }
}
