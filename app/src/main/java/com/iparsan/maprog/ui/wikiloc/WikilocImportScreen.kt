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

/** Utilidades para reconocer enlaces de Wikiloc (también los cortos que comparte la app). */
object WikilocLinks {
    private val urlRegex = Regex("""(https?://)?[\w.-]*(wikiloc\.com|loc\.wiki|wikiloc\.app\.link)/[^\s"'<>]*""", RegexOption.IGNORE_CASE)

    private fun withScheme(url: String) = if (url.startsWith("http", ignoreCase = true)) url else "https://$url"

    fun isWikiloc(url: String): Boolean = runCatching {
        val host = Uri.parse(withScheme(url.trim())).host?.lowercase() ?: return false
        host == "wikiloc.com" || host.endsWith(".wikiloc.com") || host == "loc.wiki" || host.endsWith(".loc.wiki") ||
            host == "wikiloc.app.link" || host.endsWith(".app.link")
    }.getOrDefault(false)

    /** Saca el primer enlace de Wikiloc de un texto compartido (p. ej. «Mira esta ruta: https://…»). */
    fun extract(text: String?): String? =
        text?.let { t -> urlRegex.findAll(t).map { withScheme(it.value.trimEnd('.', ',', ')', ';')) }.firstOrNull { isWikiloc(it) } }

    /** Número de la ruta: …/nombre-de-la-ruta-12345678, loc.wiki/t/12345678 o download.do?id=12345678 */
    fun trailId(url: String): String? {
        val u = runCatching { Uri.parse(withScheme(url)) }.getOrNull() ?: return null
        u.getQueryParameter("id")?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.let { return it }
        val path = u.path ?: return null
        Regex("""/t/(\d+)""").find(path)?.let { return it.groupValues[1] }
        Regex("""-(\d{4,})/?$""").find(path)?.let { return it.groupValues[1] }
        return null
    }

    /** Si conocemos el número, vamos directos a la pestaña «Archivo» de la página oficial de descarga. */
    fun startUrl(url: String): String =
        trailId(url)?.let { "https://es.wikiloc.com/wikiloc/download.do?id=$it&event=file" } ?: withScheme(url)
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

    fun nativeDownload(dlUrl: String, userAgent: String?, referer: String?) {
        scope.launch {
            importing = true
            try {
                val bytes = download(dlUrl, userAgent, referer)
                importing = false
                handleBytes(bytes)
            } catch (e: Exception) {
                importing = false
                Toast.makeText(
                    ctx,
                    "Wikiloc no ha entregado el archivo (${e.message}). Comprueba que has iniciado sesión en Wikiloc y vuelve a pulsar Descargar.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }


    DisposableEffect(web) {
        // Puente con la página: Wikiloc entrega el archivo dentro de su propia sesión y Maprog lo recoge aquí
        web.addJavascriptInterface(object {
            @JavascriptInterface
            fun started() { state.awaitingData = true; web.post { importing = true } }

            @JavascriptInterface
            fun deliver(base64: String) {
                if (!state.awaitingData) return
                state.awaitingData = false
                state.pendingUrl = null
                val bytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull()
                web.post {
                    importing = false
                    if (bytes != null) handleBytes(bytes)
                }
            }

            @JavascriptInterface
            fun notAFile() { state.awaitingData = false; web.post { importing = false } }

            @JavascriptInterface
            fun fail(message: String) {
                state.awaitingData = false
                val pending = state.pendingUrl
                state.pendingUrl = null
                web.post {
                    importing = false
                    if (pending != null) nativeDownload(pending, web.settings.userAgentString, web.url)
                    else Toast.makeText(ctx, "No se pudo descargar: $message", Toast.LENGTH_LONG).show()
                }
            }
        }, "MaprogBridge")

        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                view?.evaluateJavascript(CAPTURE_SCRIPT, null)
            }
        }

        web.setDownloadListener { dlUrl, _, _, _, _ ->
            if (dlUrl.startsWith("data:")) {
                val b64 = dlUrl.substringAfter("base64,", "")
                val bytes = if (b64.isNotEmpty()) runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                else Uri.decode(dlUrl.substringAfter(",")).toByteArray()
                if (bytes != null) handleBytes(bytes)
            } else {
                // Se descarga desde la propia página (misma sesión que el usuario); si no se puede, se intenta desde la app
                state.pendingUrl = if (dlUrl.startsWith("blob:")) null else dlUrl
                state.awaitingData = true
                importing = true
                web.evaluateJavascript(CAPTURE_SCRIPT, null)
                web.evaluateJavascript("window.__maprogFetch(" + org.json.JSONObject.quote(dlUrl) + ");", null)
            }
        }
        web.loadUrl(WikilocLinks.startUrl(url))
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
    @Volatile var awaitingData = false
    @Volatile var pendingUrl: String? = null
}

/**
 * Se inyecta en cada página. No hace nada por sí solo: solo actúa cuando el usuario pulsa
 * el botón de descarga de Wikiloc, y recoge el archivo que la página le entrega.
 */
private const val CAPTURE_SCRIPT = """
(function () {
  if (window.__maprogHook) return;
  window.__maprogHook = true;
  function entregar(resp) {
    var ct = resp.headers.get('content-type') || '';
    var cd = resp.headers.get('content-disposition') || '';
    if (!resp.ok) throw new Error('HTTP ' + resp.status);
    if (/text\/html/i.test(ct) && !/attachment/i.test(cd)) return null;
    return resp.blob();
  }
  function leer(b) {
    var fr = new FileReader();
    fr.onload = function () { MaprogBridge.deliver(String(fr.result).split(',')[1] || ''); };
    fr.readAsDataURL(b);
  }
  window.__maprogFetch = function (url) {
    fetch(url, { credentials: 'include' })
      .then(entregar)
      .then(function (b) { if (b) leer(b); else MaprogBridge.fail('no es un archivo'); })
      .catch(function (e) { MaprogBridge.fail(String(e)); });
  };
  document.addEventListener('submit', function (e) {
    var f = e.target;
    if (!f || f.__maprogPass) return;
    var act = f.getAttribute('action') || location.href;
    if (!/download/i.test(act + ' ' + location.href)) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    var fd;
    try { fd = new FormData(f, e.submitter); } catch (x) {
      fd = new FormData(f);
      if (e.submitter && e.submitter.name) fd.append(e.submitter.name, e.submitter.value);
    }
    var metodo = (f.getAttribute('method') || 'GET').toUpperCase();
    var url = new URL(act, location.href);
    var opciones = { method: metodo, credentials: 'include' };
    if (metodo === 'GET') fd.forEach(function (v, k) { url.searchParams.append(k, v); }); else opciones.body = fd;
    MaprogBridge.started();
    fetch(url.toString(), opciones)
      .then(entregar)
      .then(function (b) {
        if (b) { leer(b); return; }
        // La respuesta es una página (p. ej. pedir iniciar sesión): se envía el formulario normal
        MaprogBridge.notAFile();
        f.__maprogPass = true;
        if (e.submitter && f.requestSubmit) f.requestSubmit(e.submitter); else f.submit();
      })
      .catch(function (err) { MaprogBridge.fail(String(err)); });
  }, true);
})();
"""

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
