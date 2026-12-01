package com.iparsan.maprog.ui.wikiloc

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.iparsan.maprog.MaprogApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Utilidades para reconocer enlaces de Wikiloc. */
object WikilocLinks {
    private val urlRegex = Regex("""https?://[^\s"'<>]+""")

    fun isWikiloc(url: String): Boolean = runCatching {
        val host = Uri.parse(url).host?.lowercase() ?: return false
        host == "wikiloc.com" || host.endsWith(".wikiloc.com") || host == "wikiloc.app.link" || host.endsWith(".wikiloc.app.link")
    }.getOrDefault(false)

    /** Saca el primer enlace de Wikiloc de un texto compartido (p. ej. «Mira esta ruta: https://…»). */
    fun extract(text: String?): String? =
        text?.let { t -> urlRegex.findAll(t).map { it.value.trimEnd('.', ',', ')', ';') }.firstOrNull { isWikiloc(it) } }
}

/**
 * Importar una ruta de Wikiloc respetando sus condiciones:
 * se abre la página oficial de la ruta, el usuario inicia sesión con su cuenta y pulsa el botón
 * «Descargar → GPX» de Wikiloc. Maprog solo recoge ese archivo descargado y lo importa.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikilocImportScreen(initialUrl: String?, onBack: () -> Unit, onImported: (Long) -> Unit) {
    var url by rememberSaveable { mutableStateOf(initialUrl?.takeIf { WikilocLinks.isWikiloc(it) }) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Importar desde Wikiloc") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            val current = url
            if (current == null) {
                AskForLink(onOpen = { url = it })
            } else {
                WikilocBrowser(current, onBack, onImported)
            }
        }
    }
}

@Composable
private fun AskForLink(onOpen: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Pega el enlace de una ruta de Wikiloc", style = MaterialTheme.typography.titleMedium)
        Text(
            "Se abrirá la página de la ruta. Inicia sesión con tu cuenta de Wikiloc (gratis) y pulsa «Descargar» → GPX: " +
                "Maprog importará el archivo automáticamente.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Consejo: desde la app de Wikiloc también puedes pulsar «Compartir» en una ruta y elegir Maprog.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; error = null },
            label = { Text("Enlace de Wikiloc") },
            placeholder = { Text("https://es.wikiloc.com/rutas-senderismo/…") },
            singleLine = true,
            isError = error != null,
            supportingText = { error?.let { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                val link = WikilocLinks.extract(text) ?: text.trim().takeIf { WikilocLinks.isWikiloc(it) }
                if (link == null) error = "No parece un enlace de Wikiloc" else onOpen(link)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Abrir ruta en Wikiloc") }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WikilocBrowser(url: String, onBack: () -> Unit, onImported: (Long) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableIntStateOf(0) }
    var importing by remember { mutableStateOf(false) }
    val state = remember { BrowserState() }

    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) { progress = newProgress }
            }
        }
    }

    fun handleBytes(bytes: ByteArray) {
        scope.launch {
            importing = true
            try {
                val id = importGpxBytes(ctx, bytes)
                Toast.makeText(ctx, "Ruta importada desde Wikiloc", Toast.LENGTH_SHORT).show()
                onImported(id)
            } catch (e: Exception) {
                Toast.makeText(ctx, e.message ?: "No se pudo importar", Toast.LENGTH_LONG).show()
            } finally {
                importing = false
            }
        }
    }

    DisposableEffect(web) {
        // Puente solo para descargas «blob:» que Wikiloc genere en la propia página tras pulsar Descargar
        web.addJavascriptInterface(object {
            @JavascriptInterface
            fun deliver(base64: String) {
                if (!state.awaitingBlob) return
                state.awaitingBlob = false
                val bytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull() ?: return
                web.post { handleBytes(bytes) }
            }

            @JavascriptInterface
            fun fail(message: String) {
                state.awaitingBlob = false
                web.post { Toast.makeText(ctx, "No se pudo leer la descarga: $message", Toast.LENGTH_LONG).show() }
            }
        }, "MaprogBridge")

        web.setDownloadListener { dlUrl, userAgent, _, _, _ ->
            when {
                dlUrl.startsWith("blob:") -> {
                    state.awaitingBlob = true
                    web.evaluateJavascript(
                        "fetch('" + dlUrl.replace("'", "\\'") + "').then(r=>r.blob()).then(b=>{const f=new FileReader();" +
                            "f.onload=()=>MaprogBridge.deliver(String(f.result).split(',')[1]||'');f.readAsDataURL(b);})" +
                            ".catch(e=>MaprogBridge.fail(String(e)));",
                        null,
                    )
                }
                dlUrl.startsWith("data:") -> {
                    val b64 = dlUrl.substringAfter("base64,", "")
                    val bytes = if (b64.isNotEmpty()) runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                    else Uri.decode(dlUrl.substringAfter(",")).toByteArray()
                    if (bytes != null) handleBytes(bytes)
                }
                else -> {
                    val referer = web.url
                    scope.launch {
                        importing = true
                        try {
                            val bytes = download(dlUrl, userAgent, referer)
                            importing = false
                            handleBytes(bytes)
                        } catch (e: Exception) {
                            importing = false
                            Toast.makeText(ctx, "No se pudo descargar: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
        web.loadUrl(url)
        onDispose {
            web.stopLoading()
            web.removeJavascriptInterface("MaprogBridge")
            web.destroy()
        }
    }

    BackHandler { if (web.canGoBack()) web.goBack() else onBack() }

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer) {
            Text(
                "Inicia sesión si te lo pide y pulsa «Descargar» → formato GPX. Maprog lo importará solo.",
                Modifier.fillMaxWidth().padding(10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
            if (importing) {
                Surface(Modifier.align(Alignment.Center), shape = MaterialTheme.shapes.large, tonalElevation = 6.dp, shadowElevation = 6.dp) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator()
                        Text("Importando ruta…")
                    }
                }
            }
        }
    }
}

private class BrowserState {
    @Volatile var awaitingBlob = false
}

/** Descarga el archivo con la misma sesión (cookies) del navegador integrado. */
private suspend fun download(url: String, userAgent: String?, referer: String?): ByteArray = withContext(Dispatchers.IO) {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.instanceFollowRedirects = true
    conn.connectTimeout = 20_000
    conn.readTimeout = 30_000
    CookieManager.getInstance().getCookie(url)?.let { conn.setRequestProperty("Cookie", it) }
    if (!userAgent.isNullOrBlank()) conn.setRequestProperty("User-Agent", userAgent)
    if (!referer.isNullOrBlank()) conn.setRequestProperty("Referer", referer)
    try {
        if (conn.responseCode !in 200..299) error("el servidor respondió ${conn.responseCode}")
        conn.inputStream.use { it.readBytes() }
    } finally {
        conn.disconnect()
    }
}

/** Comprueba que sea un GPX (o un ZIP con un GPX dentro), lo guarda y lo importa como ruta local. */
private suspend fun importGpxBytes(ctx: Context, data: ByteArray): Long {
    val gpx = withContext(Dispatchers.IO) {
        val isZip = data.size > 4 && data[0] == 'P'.code.toByte() && data[1] == 'K'.code.toByte()
        val bytes = if (isZip) {
            ZipInputStream(ByteArrayInputStream(data)).use { zip ->
                generateSequence { zip.nextEntry }
                    .firstOrNull { it.name.endsWith(".gpx", ignoreCase = true) }
                    ?.let { zip.readBytes() }
            } ?: error("El archivo descargado no contiene un GPX")
        } else data
        val head = String(bytes, 0, minOf(bytes.size, 2000), Charsets.UTF_8)
        if (!head.contains("<gpx", ignoreCase = true)) {
            error("Eso no es un archivo GPX. En Wikiloc elige el formato GPX al descargar.")
        }
        val file = File(ctx.cacheDir, "wikiloc_${System.currentTimeMillis()}.gpx")
        file.writeBytes(bytes)
        file
    }
    return MaprogApp.instance.repo.importGpx(Uri.fromFile(gpx))
}
