package com.pianopro.app.atril

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.app.debug.DebugLog
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream

/**
 * Modo Atril: el móvil (conectado al piano) sirve en la wifi una página web que muestra la misma partitura,
 * con el cursor y los colores, para verla en otra pantalla (p. ej. una tablet antigua con Android 8).
 *
 * No se envía vídeo: se envían las mismas órdenes que recibe la partitura del móvil (dibujar, mover el cursor,
 * sombrear...) y la tablet la dibuja ella misma, así el retraso es de unos pocos milisegundos.
 * Apagado no hay servidor ni hilos: solo se guarda la referencia a la última partitura.
 */
object Atril {
    private const val TAG = "atril"
    private lateinit var app: Context
    private var prefs: android.content.SharedPreferences? = null
    private val main = Handler(Looper.getMainLooper())

    /** Servidor en marcha. */
    var running by mutableStateOf(false); private set
    /** Direcciones para escribir en el navegador de la tablet. */
    var urls by mutableStateOf<List<String>>(emptyList()); private set
    /** Pantallas conectadas ahora mismo. */
    var clients by mutableIntStateOf(0); private set
    var error by mutableStateOf<String?>(null); private set

    @Volatile private var server: ServerSocket? = null
    private val conns = CopyOnWriteArrayList<Client>()
    private val lock = Any()
    private var active: Mirror? = null
    private var gzOsmd: ByteArray? = null
    /** Mantiene la wifi del móvil despierta y con poca latencia mientras el atril está encendido. */
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null

    fun init(ctx: Context) {
        if (prefs != null) return
        app = ctx.applicationContext
        prefs = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        if (prefs!!.getBoolean("atril", false)) start()
    }

    fun setEnabled(on: Boolean) {
        prefs?.edit()?.putBoolean("atril", on)?.apply()
        if (on) start() else stop()
    }

    private fun start() {
        if (server != null) return
        error = null
        Thread({
            var ss: ServerSocket? = null
            for (p in listOf(8080, 8081, 8088, 8888, 9080)) {
                ss = runCatching { ServerSocket().apply { reuseAddress = true; bind(java.net.InetSocketAddress(p)) } }.getOrNull()
                if (ss != null) break
            }
            if (ss == null) { main.post { error = "No se pudo abrir el servidor"; running = false }; return@Thread }
            server = ss
            val port = ss.localPort
            val list = localIps().map { "http://$it:$port" }
            main.post { running = true; urls = list }
            runCatching {
                val wm = app.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
                @Suppress("DEPRECATION")
                wifiLock = wm.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "PianoPRO:atril").apply {
                    setReferenceCounted(false); acquire()
                }
            }.onFailure { DebugLog.log(TAG, "sin bloqueo de wifi: $it") }
            DebugLog.log(TAG, "servidor en ${list.joinToString()}")
            while (!ss.isClosed) {
                val s = runCatching { ss.accept() }.getOrNull() ?: break
                Thread({ handle(s) }, "atril-cliente").apply { isDaemon = true }.start()
            }
        }, "atril-servidor").apply { isDaemon = true }.start()
    }

    private fun stop() {
        val ss = server; server = null
        runCatching { ss?.close() }
        runCatching { wifiLock?.release() }; wifiLock = null
        for (c in conns) c.close()
        conns.clear()
        running = false; urls = emptyList(); clients = 0
        DebugLog.log(TAG, "servidor parado")
    }

    /** Vuelve a mirar la IP (por si ha cambiado la wifi). */
    fun refreshUrls() {
        val port = server?.localPort ?: return
        val list = localIps().map { "http://$it:$port" }
        if (list != urls) urls = list
    }

    private fun localIps(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }
            .map { it.hostAddress!! }.distinct()
    }.getOrDefault(emptyList())

    // ------------------------------------------------------------------ estado de la partitura

    /** Lo que muestra una partitura del móvil (una por cada [com.pianopro.app.ui.SheetMusic] en pantalla). */
    class Mirror {
        internal var title = ""
        internal var xml: String? = null
        internal var zoom = 0.75
        internal var shade = "null"
        internal var wrong = false
        internal var hint = false
        internal var visible = true
        internal var cursor = -1.0
        /** Otros ajustes de la página (función JS -> llamada completa), p. ej. notas proporcionales y subdivisiones. */
        internal val extra = LinkedHashMap<String, String>()

        fun render(xml: String, zoom: Double, title: String) = synchronized(lock) {
            this.xml = xml; this.zoom = zoom; this.title = title; cursor = -1.0
            activate(force = true)
        }
        fun shade(js: String) = set { shade = js; msg("shade", js) }
        fun wrong(v: Boolean) = set { wrong = v; msg("wrong", v) }
        fun hint(v: Boolean) = set { hint = v; msg("hint", v) }
        fun visible(v: Boolean) = set { visible = v; msg("vis", v) }
        /** Cualquier otra llamada a la página que cambie lo que se ve: la tablet la repite igual. */
        fun js(key: String, call: String) = set { extra[key] = call; msg("js", call) }
        fun cursor(q: Double) = synchronized(lock) {
            cursor = q
            if (q >= 0 && active !== this) activate(force = false)
            else if (active === this) broadcast(msg("cursor", q))
        }
        /** La pantalla se cierra: en la tablet queda la partitura, sin cursor. */
        fun release() = synchronized(lock) { if (active === this) { cursor = -1.0; broadcast(msg("cursor", -1.0)) } }

        private inline fun set(f: () -> String) = synchronized(lock) { val m = f(); if (active === this) broadcast(m) }

        private fun activate(force: Boolean) {
            if (xml == null) return
            if (!force && active === this) return
            active = this
            for (m in fullState()) broadcast(m)
        }

        // Los ajustes van antes del dibujo: así la tablet dibuja ya con ellos (sin dibujar dos veces)
        internal fun fullState(): List<String> = extra.values.map { msg("js", it) } + listOf(
            JSONObject().put("t", "render").put("xml", xml).put("zoom", zoom).put("title", title).toString(),
            msg("shade", shade), msg("wrong", wrong), msg("hint", hint), msg("vis", visible), msg("cursor", cursor))
    }

    /** Golpe del metrónomo visual (periodMs = 0: se ha parado). No es parte de la partitura: va a todas las pantallas. */
    fun metroBeat(periodMs: Double, accent: Boolean, segments: Int) {
        if (server == null) return
        broadcast(JSONObject().put("t", "beat").put("p", periodMs).put("a", accent).put("n", segments).toString())
    }

    private fun msg(t: String, v: Any) = JSONObject().put("t", t).put("v", v).toString()

    private fun broadcast(m: String) { if (server != null) for (c in conns) c.queue.offer(m) }

    // ------------------------------------------------------------------ HTTP

    private class Client(val socket: Socket) {
        val queue = LinkedBlockingQueue<String>()
        fun close() { runCatching { socket.close() } }
    }

    private fun handle(s: Socket) {
        try {
            s.tcpNoDelay = true
            s.soTimeout = 15000
            val inp = BufferedInputStream(s.getInputStream())
            val head = readHead(inp) ?: return s.close()
            val first = head.lineSequence().first().split(' ')
            val path = first.getOrNull(1)?.substringBefore('?') ?: "/"
            val gzip = head.lowercase().contains("accept-encoding:") && head.lowercase().contains("gzip")
            val out = s.getOutputStream()
            when (path) {
                "/", "/index.html" -> send(out, "text/html; charset=utf-8", page(), cache = false)
                "/atril.js" -> send(out, "application/javascript; charset=utf-8", asset("atril/atril.js"), cache = false)
                "/opensheetmusicdisplay.min.js" -> {
                    if (gzip) send(out, "application/javascript", osmdGz(), cache = true, gzip = true)
                    else send(out, "application/javascript", asset("osmd/opensheetmusicdisplay.min.js"), cache = true)
                }
                "/events" -> events(s, out)
                "/ping" -> send(out, "text/plain", "ok".toByteArray(), cache = false)
                else -> send(out, "text/plain", "No encontrado".toByteArray(), cache = false, status = "404 Not Found")
            }
        } catch (_: Exception) {
        } finally { runCatching { s.close() } }
    }

    private fun readHead(inp: BufferedInputStream): String? {
        val b = ByteArrayOutputStream()
        var last4 = 0
        while (b.size() < 16384) {
            val c = inp.read(); if (c < 0) return null
            b.write(c); last4 = (last4 shl 8) or c
            if (last4 == 0x0D0A0D0A) return b.toString("ISO-8859-1")
        }
        return null
    }

    private fun send(out: OutputStream, type: String, body: ByteArray, cache: Boolean, gzip: Boolean = false, status: String = "200 OK") {
        val h = StringBuilder("HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n")
        h.append(if (cache) "Cache-Control: max-age=604800\r\n" else "Cache-Control: no-cache\r\n")
        if (gzip) h.append("Content-Encoding: gzip\r\n")
        out.write(h.append("\r\n").toString().toByteArray())
        out.write(body); out.flush()
    }

    private val appVersion: String by lazy {
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "" }.getOrDefault("")
    }

    private fun asset(name: String): ByteArray = app.assets.open(name).use { it.readBytes() }

    private fun osmdGz(): ByteArray = gzOsmd ?: ByteArrayOutputStream().also { b ->
        GZIPOutputStream(b).use { it.write(asset("osmd/opensheetmusicdisplay.min.js")) }
    }.toByteArray().also { gzOsmd = it }

    /** La misma página de partitura que usa el móvil, con el puente del atril añadido. */
    private fun page(): ByteArray {
        val html = String(asset("osmd/index.html"), Charsets.UTF_8)
        return html.replace("</body>", "<script src=\"atril.js\"></script></body>").toByteArray()
    }

    /** Canal de órdenes (Server-Sent Events): al conectar se manda el estado completo y luego cada cambio. */
    private fun events(s: Socket, out: OutputStream) {
        s.soTimeout = 0
        val c = Client(s)
        out.write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-cache\r\nConnection: keep-alive\r\n\r\nretry: 1000\n\n".toByteArray())
        out.flush()
        // Primero la versión de la app: si ha cambiado desde que se abrió la página, la página se recarga sola
        c.queue.offer(msg("hello", appVersion))
        synchronized(lock) {
            active?.fullState()?.forEach { c.queue.offer(it) }
            conns.add(c)
        }
        main.post { clients = conns.size }
        DebugLog.log(TAG, "pantalla conectada: ${s.inetAddress.hostAddress}")
        try {
            while (server != null && !s.isClosed) {
                // Cada 150 ms sin órdenes se manda un comentario vacío: así la wifi de la tablet no se duerme
                // y la siguiente orden llega al momento en vez de esperar a que la radio despierte
                val m = c.queue.poll(150, TimeUnit.MILLISECONDS)
                val buf = StringBuilder()
                if (m == null) buf.append(":\n\n")
                else {
                    buf.append("data: ").append(m).append("\n\n")
                    // Si se han acumulado varias órdenes, se mandan juntas
                    while (true) { val n = c.queue.poll() ?: break; buf.append("data: ").append(n).append("\n\n") }
                }
                out.write(buf.toString().toByteArray(Charsets.UTF_8)); out.flush()
            }
        } catch (_: Exception) {
        } finally {
            conns.remove(c)
            main.post { clients = conns.size }
            DebugLog.log(TAG, "pantalla desconectada: ${s.inetAddress.hostAddress}")
        }
    }
}
