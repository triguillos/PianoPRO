package com.pianopro.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Comprobador de actualizaciones: mira la última versión publicada en GitHub Releases
 * y, si es más nueva que la instalada, ofrece descargarla e instalarla.
 *
 * Cada versión se publica como un Release cuya etiqueta es la versión (p. ej. "v0.13.23")
 * y que lleva el APK como archivo adjunto.
 */
object Updater {
    /** Repositorio público donde se publican los APK ("propietario/nombre"). */
    const val REPO = "triguillos/PianoPRO"

    data class Release(val version: String, val notes: String, val apkUrl: String, val apkSize: Long)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data class UpToDate(val current: String) : State
        data class Available(val release: Release, val current: String) : State
        data class Downloading(val release: Release, val progress: Float) : State
        data class Ready(val release: Release, val apk: File) : State
        data class Error(val message: String) : State
    }

    /** Estado observable por la interfaz. */
    var state by mutableStateOf<State>(State.Idle)
        private set
    /** true si la comprobación la pidió el usuario (entonces también se avisa de "ya tienes la última"). */
    private var manual = false
    private var checkedThisLaunch = false

    fun currentVersion(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"

    /** Compara "0.13.23" con "0.13.9" número a número. */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V").split('.', '-')
            .map { p -> p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(remote); val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("actualizaciones", Context.MODE_PRIVATE)

    /** Comprobación automática al abrir la app: una vez por arranque y respetando "Ahora no". */
    fun checkOnLaunch(ctx: Context, scope: CoroutineScope) {
        if (checkedThisLaunch) return
        checkedThisLaunch = true
        check(ctx, scope, manual = false)
    }

    fun check(ctx: Context, scope: CoroutineScope, manual: Boolean) {
        if (state is State.Checking || state is State.Downloading) return
        this.manual = manual
        val app = ctx.applicationContext
        state = State.Checking
        scope.launch {
            val current = currentVersion(app)
            state = runCatching { withContext(Dispatchers.IO) { fetchLatest() } }.fold(
                onSuccess = { rel ->
                    val postponed = prefs(app).getString("pospuesta", null)
                    when {
                        rel == null || !isNewer(rel.version, current) -> if (manual) State.UpToDate(current) else State.Idle
                        !manual && postponed == rel.version -> State.Idle
                        else -> State.Available(rel, current)
                    }
                },
                onFailure = { if (manual) State.Error("No se pudo comprobar: ${it.message}") else State.Idle },
            )
        }
    }

    private fun fetchLatest(): Release? {
        val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "PianoPRO")
        conn.connectTimeout = 10_000; conn.readTimeout = 15_000
        try {
            if (conn.responseCode == 404) return null // aún no hay ninguna versión publicada
            if (conn.responseCode != 200) error("GitHub respondió ${conn.responseCode}")
            val json = Json.parseToJsonElement(conn.inputStream.bufferedReader().readText()).jsonObject
            val tag = json["tag_name"]?.jsonPrimitive?.content ?: return null
            val apk = json["assets"]?.jsonArray?.map { it.jsonObject }
                ?.firstOrNull { (it["name"]?.jsonPrimitive?.content ?: "").endsWith(".apk", ignoreCase = true) }
                ?: return null
            return Release(
                version = tag.removePrefix("v").removePrefix("V"),
                notes = (json["body"]?.jsonPrimitive?.content ?: "").trim(),
                apkUrl = apk.str("browser_download_url") ?: return null,
                apkSize = apk["size"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        } finally { conn.disconnect() }
    }

    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.content

    fun postpone(ctx: Context, rel: Release) {
        prefs(ctx).edit().putString("pospuesta", rel.version).apply()
        state = State.Idle
    }

    fun dismiss() { state = State.Idle }

    fun download(ctx: Context, scope: CoroutineScope, rel: Release) {
        val app = ctx.applicationContext
        state = State.Downloading(rel, 0f)
        scope.launch {
            state = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(app.cacheDir, "actualizaciones").apply { deleteRecursively(); mkdirs() }
                    val out = File(dir, "PianoPRO-${rel.version}.apk")
                    var url = URL(rel.apkUrl)
                    var conn: HttpURLConnection
                    // GitHub redirige la descarga a su almacenamiento: seguimos las redirecciones a mano
                    var hops = 0
                    while (true) {
                        conn = url.openConnection() as HttpURLConnection
                        conn.instanceFollowRedirects = false
                        conn.setRequestProperty("User-Agent", "PianoPRO")
                        conn.connectTimeout = 15_000; conn.readTimeout = 30_000
                        val code = conn.responseCode
                        if (code in 300..399 && hops++ < 5) {
                            url = URL(url, conn.getHeaderField("Location")); conn.disconnect(); continue
                        }
                        if (code != 200) error("la descarga respondió $code")
                        break
                    }
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: rel.apkSize
                    conn.inputStream.use { input ->
                        out.outputStream().use { output ->
                            val buf = ByteArray(64 * 1024)
                            var done = 0L; var lastShown = 0f
                            while (true) {
                                val n = input.read(buf); if (n < 0) break
                                output.write(buf, 0, n); done += n
                                if (total > 0) {
                                    val p = done.toFloat() / total
                                    if (p - lastShown >= 0.01f) { lastShown = p; state = State.Downloading(rel, p) }
                                }
                            }
                        }
                    }
                    conn.disconnect()
                    out
                }
            }.fold(
                onSuccess = { State.Ready(rel, it) },
                onFailure = { State.Error("No se pudo descargar: ${it.message}") },
            )
            (state as? State.Ready)?.let { install(app, it.apk) }
        }
    }

    /** true si Android ya deja a PianoPRO instalar aplicaciones. */
    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    /** Abre el ajuste "Instalar aplicaciones desconocidas" de PianoPRO. */
    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun install(ctx: Context, apk: File) {
        if (!canInstall(ctx)) return // el diálogo muestra el botón para dar el permiso
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Diálogo de actualización. Se coloca una vez en la raíz de la app. */
@Composable
fun UpdateDialog() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Updater.checkOnLaunch(ctx, scope) }
    when (val s = Updater.state) {
        Updater.State.Idle, Updater.State.Checking -> {}
        is Updater.State.UpToDate -> AlertDialog(onDismissRequest = { Updater.dismiss() },
            title = { Text("PianoPRO está al día") },
            text = { Text("Tienes la última versión (${s.current}).") },
            confirmButton = { TextButton(onClick = { Updater.dismiss() }) { Text("Vale") } })
        is Updater.State.Error -> AlertDialog(onDismissRequest = { Updater.dismiss() },
            title = { Text("Actualizaciones") },
            text = { Text(s.message) },
            confirmButton = { TextButton(onClick = { Updater.dismiss() }) { Text("Cerrar") } })
        is Updater.State.Available -> AlertDialog(onDismissRequest = { Updater.postpone(ctx, s.release) },
            title = { Text("Nueva versión ${s.release.version}") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text("Tienes la ${s.current}." + if (s.release.apkSize > 0) " La descarga ocupa ${s.release.apkSize / 1_048_576} MB." else "")
                    if (s.release.notes.isNotBlank()) {
                        Text("Novedades", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        Text(s.release.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { Updater.download(ctx, scope, s.release) }) { Text("Actualizar") } },
            dismissButton = { TextButton(onClick = { Updater.postpone(ctx, s.release) }) { Text("Ahora no") } })
        is Updater.State.Downloading -> AlertDialog(onDismissRequest = {},
            title = { Text("Descargando ${s.release.version}…") },
            text = { LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.padding(top = 8.dp)) },
            confirmButton = {})
        is Updater.State.Ready -> {
            var allowed by remember { mutableStateOf(Updater.canInstall(ctx)) }
            // Al volver del ajuste de permisos, si ya se concedió, se abre el instalador directamente
            LifecycleResumeEffect(s.apk) {
                val now = Updater.canInstall(ctx)
                if (now && !allowed) Updater.install(ctx, s.apk)
                allowed = now
                onPauseOrDispose {}
            }
            AlertDialog(onDismissRequest = { Updater.dismiss() },
                title = { Text("Instalar ${s.release.version}") },
                text = {
                    Text(if (allowed) "Si no se ha abierto el instalador, pulsa Instalar."
                    else "Android pide permiso para que PianoPRO instale actualizaciones. Activa \"Permitir de esta fuente\" y vuelve aquí.\n\n" +
                        "En Samsung, si aparece un aviso de bloqueo, desactiva antes Ajustes > Seguridad y privacidad > Bloqueador automático.")
                },
                confirmButton = {
                    if (allowed) TextButton(onClick = { Updater.install(ctx, s.apk) }) { Text("Instalar") }
                    else TextButton(onClick = { Updater.openInstallPermission(ctx) }) { Text("Dar permiso") }
                },
                dismissButton = { TextButton(onClick = { Updater.dismiss() }) { Text("Más tarde") } })
        }
    }
}
