package com.iparsan.maprog.ui.wikiloc

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebResourceResponse
import android.webkit.WebResourceRequest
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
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
 * Rutas de Wikiloc ya importadas (número de Wikiloc → ruta en el móvil).
 * Wikiloc no vuelve a entregar el archivo de una ruta que se acaba de descargar,
 * así que si ya la tienes, Maprog la abre directamente sin descargarla otra vez.
 */
object WikilocHistory {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("wikiloc_importadas", Context.MODE_PRIVATE)
    fun localId(ctx: Context, wikilocId: String?): Long? =
        wikilocId?.let { prefs(ctx).getLong(it, -1L).takeIf { v -> v > 0 } }
    fun save(ctx: Context, wikilocId: String?, localId: Long) {
        if (wikilocId != null) prefs(ctx).edit().putLong(wikilocId, localId).apply()
    }
    fun forget(ctx: Context, wikilocId: String?) {
        if (wikilocId != null) prefs(ctx).edit().remove(wikilocId).apply()
    }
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
            val ctx = LocalContext.current
            // null = comprobando; true = ya la tienes; false = hay que descargarla
            var yaLaTienes by remember(current) { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(current) {
                if (current == null) return@LaunchedEffect
                val wid = WikilocLinks.trailId(current)
                val local = WikilocHistory.localId(ctx, wid)
                val existe = local != null && MaprogApp.instance.repo.trails.trail(local) != null
                if (existe) {
                    Toast.makeText(ctx, "Ya tenías esta ruta: abierta desde tu móvil", Toast.LENGTH_SHORT).show()
                    yaLaTienes = true
                    onImported(local!!)
                } else {
                    if (local != null) WikilocHistory.forget(ctx, wid) // la borraste del móvil
                    yaLaTienes = false
                }
            }
            when {
                current == null -> AskForLink(onOpen = { url = it })
                yaLaTienes == false -> WikilocBrowser(current, onBack, onImported)
                else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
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
    var errorText by remember { mutableStateOf<String?>(null) }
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

    val wikilocId = remember(url) { WikilocLinks.trailId(url) }

    fun handleBytes(bytes: ByteArray) {
        if (state.done) return
        scope.launch {
            importing = true
            try {
                val id = importGpxBytes(ctx, bytes)
                state.done = true
                WikilocHistory.save(ctx, wikilocId, id)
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
                state.log("descarga desde la app: ${e.message}")
                state.watchStart = 0
                errorText = "Wikiloc no ha entregado el archivo a Maprog (${e.message})."
            }
        }
    }


    DisposableEffect(web) {
        // Puente con la página: Wikiloc entrega el archivo dentro de su propia sesión y Maprog lo recoge aquí
        web.addJavascriptInterface(object {
            @JavascriptInterface
            fun started() { state.awaitingData = true; state.watchStart = System.currentTimeMillis(); web.post { importing = true } }

            /** Mensajes de diagnóstico desde la página */
            @JavascriptInterface
            fun trace(msg: String) { state.log("página: " + msg.take(200)) }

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

            /** La respuesta del formulario es una página: se carga tal cual en el navegador, sin repetir el envío. */
            @JavascriptInterface
            fun showPage(pageUrl: String, html: String) {
                state.awaitingData = false
                state.lastStep = "página tras el formulario: ${corta(pageUrl)} (${html.length} caracteres)"
                web.post {
                    importing = false
                    if (html.trim().length < 300) {
                        // Respuesta vacía: en vez de dejar la pantalla en blanco, se avisa con el plan B
                        state.watchStart = 0
                        errorText = "Wikiloc ha respondido con una página vacía al pulsar «Descarga»."
                    } else {
                        state.watchStart = System.currentTimeMillis()
                        web.loadDataWithBaseURL(pageUrl, html, "text/html", "utf-8", pageUrl)
                    }
                }
            }

            @JavascriptInterface
            fun fail(message: String) {
                state.awaitingData = false
                val pending = state.pendingUrl
                state.pendingUrl = null
                web.post {
                    importing = false
                    if (pending != null) nativeDownload(pending, web.settings.userAgentString, web.url)
                    else { state.log("fallo: $message"); state.watchStart = 0; errorText = "No se pudo descargar: $message" }
                }
            }
        }, "MaprogBridge")

        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                state.log("página cargada: ${corta(url)}")
                view?.evaluateJavascript(CAPTURE_SCRIPT, null)
            }

            /**
             * Wikiloc entrega el archivo una sola vez: si el navegador lo pidiera y luego Maprog lo pidiera otra vez,
             * la segunda petición da «403». Por eso Maprog hace él mismo esa única petición (con la sesión del usuario):
             * si la respuesta es un archivo, se queda con él y lo importa; si es una página normal, deja que la cargue el navegador.
             */
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val req = request ?: return null
                if (state.done || !req.method.equals("GET", true)) return null
                val u = req.url.toString()
                if (!u.startsWith("http")) return null
                if (EstaticoRegex.containsMatchIn(u.substringBefore('?'))) return null
                // Solo navegaciones (páginas y descargas) o direcciones con pinta de archivo; nunca peticiones internas de la web
                val accept = req.requestHeaders["Accept"] ?: req.requestHeaders["accept"] ?: ""
                val navegacion = req.isForMainFrame || accept.contains("text/html")
                if (!navegacion && !PosibleArchivo.containsMatchIn(u)) return null
                state.lastStep = "petición ${corta(u)}"
                val r = fetchOnce(u, req.requestHeaders)
                if (r == null) { state.lastStep = "sin conexión con ${req.url.host}"; return null }
                state.log("  → ${r.code} ${r.contentType.substringBefore(';')} ${r.bytes.size} B${if (r.isFile) " (ARCHIVO)" else ""}${if (r.finalUrl != u) " → " + corta(r.finalUrl) else ""}")
                if (r.isFile) {
                    state.lastStep = "archivo recibido"
                    web.post { handleBytes(r.bytes) }
                    return htmlResponse(PAGINA_IMPORTANDO)
                }
                // IMPORTANTE: lo que Maprog ya ha pedido se le entrega tal cual al navegador.
                // Si el navegador lo volviera a pedir, Wikiloc (que usa enlaces de un solo uso) respondería «403».
                return r.toWebResponse(u, navegacion)
            }
        }

        web.setDownloadListener { dlUrl, _, disposition, mime, length ->
            if (state.done) return@setDownloadListener
            state.lastStep = "descarga del navegador: ${corta(dlUrl)} ($mime, $length B, ${disposition.take(60)})"
            state.watchStart = System.currentTimeMillis()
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

    // Vigilante: si tras pulsar «Descarga» pasan 20 s sin que llegue la ruta, se ofrece el plan B
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            val inicio = state.watchStart
            if (inicio > 0 && !state.done && errorText == null && System.currentTimeMillis() - inicio > 20_000) {
                state.watchStart = 0
                importing = false
                state.log("20 s sin recibir la ruta")
                errorText = "La ruta no ha llegado a Maprog."
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Inicia sesión si te lo pide y pulsa «Descargar» → formato GPX. Maprog lo importará solo.",
                    Modifier.weight(1f).padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                androidx.compose.material3.TextButton(onClick = { errorText = "Registro de la descarga hasta ahora." }) { Text("Registro") }
            }
        }
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
            errorText?.let { msg ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { errorText = null },
                    title = { Text("No se pudo importar") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Text(msg)
                            Spacer(Modifier.height(8.dp))
                            Text("Plan B: pulsa «Abrir en Chrome», descarga allí el GPX y, al abrir el archivo descargado, elige Maprog: se importará igual.")
                            Spacer(Modifier.height(10.dp))
                            Text("Registro (mándaselo a quien mantiene la app):", style = MaterialTheme.typography.labelMedium)
                            androidx.compose.foundation.text.selection.SelectionContainer {
                                Text(state.logText(), style = MaterialTheme.typography.bodySmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                            }
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            errorText = null
                            // Plan B: la misma ruta en el navegador del móvil; el GPX descargado se abre con Maprog
                            runCatching {
                                ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(WikilocLinks.startUrl(url))))
                            }
                        }) { Text("Abrir en Chrome") }
                    },
                    dismissButton = {
                        Row {
                            androidx.compose.material3.TextButton(onClick = {
                                val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Registro Maprog", state.logText()))
                                Toast.makeText(ctx, "Registro copiado", Toast.LENGTH_SHORT).show()
                            }) { Text("Copiar registro") }
                            androidx.compose.material3.TextButton(onClick = { errorText = null }) { Text("Cerrar") }
                        }
                    },
                )
            }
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
    /** Ya se ha importado la ruta (para no importarla dos veces) */
    @Volatile var done = false
    /** Desde que se ha visto una página de descarga, se vigila cualquier petición por si trae el archivo */
    @Volatile var armed = false
    /** Último paso por el que ha pasado la descarga (para el aviso de error) */
    @Volatile var lastStep = "inicio"
        set(v) { field = v; log(v) }
    /** Momento en que empezó la descarga (0 = no hay ninguna en curso); si pasa mucho sin llegar la ruta, se avisa */
    @Volatile var watchStart = 0L
    /** Registro de diagnóstico: qué ha respondido Wikiloc en cada paso (se muestra si algo falla) */
    val logLines = java.util.concurrent.CopyOnWriteArrayList<String>()
    fun log(msg: String) {
        val t = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        logLines.add("$t  $msg")
        while (logLines.size > 40) logLines.removeAt(0)
    }
    fun logText() = logLines.joinToString("\n")
}

/** Dirección acortada para el registro (sin parámetros privados). */
private fun corta(u: String?): String = u?.let {
    val sinQuery = it.substringBefore('?')
    val q = it.substringAfter('?', "").split('&').filter { p -> p.startsWith("id=") || p.startsWith("event=") }.joinToString("&")
    sinQuery.take(70) + if (q.isNotEmpty()) "?$q" else ""
} ?: "?"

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
  // El formulario «Descarga» de Wikiloc se envía una sola vez, con fetch:
  //  - si la respuesta es el archivo, se entrega a Maprog;
  //  - si es una página, Maprog la carga en el navegador tal cual (sin volver a enviar el formulario),
  //    y si esa página pide luego el archivo, Maprog lo recoge en esa petición (shouldInterceptRequest).
  var envioOriginal = HTMLFormElement.prototype.submit;
  function capturar(f, submitter) {
    if (!f || f.__maprogPass) return false;
    var act = f.getAttribute('action') || location.href;
    if (!/download|descarg/i.test(act + ' ' + location.href)) return false;
    var fd;
    try { fd = new FormData(f, submitter); } catch (x) {
      fd = new FormData(f);
      if (submitter && submitter.name) fd.append(submitter.name, submitter.value);
    }
    var metodo = (f.getAttribute('method') || 'GET').toUpperCase();
    var url = new URL(act, location.href);
    var opciones = { method: metodo, credentials: 'include' };
    if (metodo === 'GET') fd.forEach(function (v, k) { url.searchParams.append(k, v); }); else opciones.body = fd;
    MaprogBridge.started();
    MaprogBridge.trace('formulario ' + metodo + ' ' + url.pathname + ' (' + [].slice.call(fd.keys ? fd.keys() : []).join(',') + ')');
    fetch(url.toString(), opciones)
      .then(function (resp) {
        var ct = resp.headers.get('content-type') || '';
        var cd = resp.headers.get('content-disposition') || '';
        MaprogBridge.trace('respuesta ' + resp.status + ' ' + ct + ' ' + cd + (resp.redirected ? ' redirigida a ' + resp.url.split('?')[0] : ''));
        if (/text\/html/i.test(ct) && !/attachment/i.test(cd)) {
          return resp.text().then(function (html) { MaprogBridge.showPage(resp.url, html); });
        }
        if (!resp.ok) throw new Error('HTTP ' + resp.status);
        return resp.blob().then(leer);
      })
      .catch(function (err) { MaprogBridge.fail(String(err)); });
    return true;
  }
  HTMLFormElement.prototype.submit = function () {
    if (!capturar(this, null)) return envioOriginal.call(this);
  };
  document.addEventListener('submit', function (e) {
    if (capturar(e.target, e.submitter)) { e.preventDefault(); e.stopImmediatePropagation(); }
  }, true);
})();
"""

/** URLs que pueden ser el archivo aunque no sean una navegación (descargas lanzadas por la página). */
private val PosibleArchivo = Regex("""(download|descarg|tofile|export|/file|\.gpx|\.kml|\.kmz|\.zip|\.fit|\.tcx)""", RegexOption.IGNORE_CASE)
private val EstaticoRegex = Regex("""\.(js|css|png|jpe?g|gif|webp|svg|ico|woff2?|ttf|mp4|json)$""", RegexOption.IGNORE_CASE)

private const val PAGINA_IMPORTANDO = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>body{font-family:sans-serif;display:flex;align-items:center;justify-content:center;height:90vh;margin:0;color:#1b5e20;text-align:center}</style>
</head><body><div><div style="font-size:48px">✓</div><p>Ruta recibida.<br>Abriéndola en Maprog…</p></div></body></html>"""

private class Respuesta(
    val isFile: Boolean,
    val bytes: ByteArray,
    val code: Int = 200,
    val reason: String = "OK",
    val contentType: String = "",
    val headers: Map<String, String> = emptyMap(),
    val finalUrl: String = "",
) {
    /** Respuesta para el navegador integrado, idéntica a la del servidor (sin repetir la petición). */
    fun toWebResponse(pedida: String, navegacion: Boolean): WebResourceResponse {
        // Si hubo redirección a otra página, el navegador va allí (la página de destino sí se puede pedir de nuevo)
        if (navegacion && finalUrl.isNotEmpty() && finalUrl != pedida && contentType.contains("html")) {
            val destino = org.json.JSONObject.quote(finalUrl)
            return htmlResponse("<!doctype html><script>location.replace($destino)</script>")
        }
        val mime = contentType.substringBefore(';').trim().ifEmpty { "application/octet-stream" }
        val charset = Regex("charset=([^;]+)", RegexOption.IGNORE_CASE).find(contentType)?.groupValues?.get(1)?.trim('"', ' ')
        val estado = if (code in 300..399 || code < 100) 200 else code
        return WebResourceResponse(mime, charset, estado, reason.ifBlank { "OK" }, headers, ByteArrayInputStream(bytes))
    }
}

private fun htmlResponse(html: String) =
    WebResourceResponse("text/html", "utf-8", ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))

/** Cabeceras que no se pasan al navegador: la conexión ya ha descomprimido el contenido y las cookies se guardan aparte. */
private val CabecerasQuitadas = setOf("content-encoding", "content-length", "transfer-encoding", "set-cookie", "connection")

/**
 * Hace la petición con la sesión del navegador integrado (cookies y cabeceras de la propia página),
 * sigue las redirecciones guardando las cookies de cada paso y devuelve la respuesta completa.
 * Devuelve null solo si no hay conexión (y entonces el navegador la hace por su cuenta).
 */
private fun fetchOnce(url: String, headers: Map<String, String>): Respuesta? = runCatching {
    val cm = CookieManager.getInstance()
    var actual = url
    repeat(8) {
        val conn = URL(actual).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000 // Wikiloc tarda unos segundos en preparar el archivo
        // Se copian las cabeceras del navegador (salvo cookies y compresión, que gestiona la conexión)
        headers.forEach { (k, v) ->
            if (!k.equals("Cookie", true) && !k.equals("Accept-Encoding", true) && !k.equals("Range", true)) conn.setRequestProperty(k, v)
        }
        cm.getCookie(actual)?.let { conn.setRequestProperty("Cookie", it) }
        try {
            val code = conn.responseCode
            conn.headerFields.filterKeys { it != null && it.equals("Set-Cookie", true) }.values.flatten()
                .forEach { cm.setCookie(actual, it) }
            cm.flush()
            val location = conn.getHeaderField("Location")
            if (code in 300..399 && location != null) {
                actual = URL(URL(actual), location).toString()
                return@repeat
            }
            val ct = conn.contentType.orEmpty()
            val ctl = ct.lowercase()
            val cd = conn.getHeaderField("Content-Disposition").orEmpty().lowercase()
            val body = (if (code >= 400) conn.errorStream else conn.inputStream)?.use { it.readBytes() } ?: ByteArray(0)
            val inicio = String(body, 0, minOf(body.size, 400), Charsets.UTF_8)
            val esArchivo = code in 200..299 && (
                cd.contains("attachment") || cd.contains(".gpx") || cd.contains(".zip") ||
                    ctl.contains("gpx") || ctl.contains("zip") || ctl.contains("octet-stream") ||
                    (!ctl.contains("html") && (inicio.contains("<gpx", true) ||
                        (body.size > 2 && body[0] == 'P'.code.toByte() && body[1] == 'K'.code.toByte())))
                )
            val hs = conn.headerFields.filterKeys { it != null && it.lowercase() !in CabecerasQuitadas }
                .mapValues { it.value.joinToString(", ") }
                .mapKeys { it.key!! }
            return@runCatching Respuesta(esArchivo, body, code, conn.responseMessage ?: "OK", ct, hs, actual)
        } finally {
            conn.disconnect()
        }
    }
    null
}.getOrNull()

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
