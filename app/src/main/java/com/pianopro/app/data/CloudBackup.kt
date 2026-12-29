package com.pianopro.app.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Base64
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.pianopro.app.PianoProApp
import com.pianopro.app.social.Social
import com.pianopro.core.progress.ProgressJson
import com.pianopro.core.sync.Sync
import com.pianopro.core.sync.SyncState
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Copia de seguridad en la nube (Firebase, la misma base de datos que Amigos) de TODO lo de esta tablet:
 * todos los usuarios con su historial y nivel, las canciones del modo diversión (los MIDI/MusicXML), sus playlists,
 * las grabaciones de las evaluaciones, los PDF guardados y los ajustes.
 *
 * Se guarda bajo la cuenta de Google con la que se entra, una copia por aparato (así dos tablets con la misma cuenta
 * no se pisan):
 *   backupsMeta/{uid}/{aparato}         resumen para la lista (nombre del aparato, fecha, usuarios, tamaño)
 *   backups/{uid}/{aparato}/data        JSON comprimido: pianopro.json + preferencias + lista de ficheros con su huella
 *   backups/{uid}/{aparato}/files/{f}   cada fichero comprimido (solo se sube si ha cambiado)
 * Las reglas (database.rules.json) solo dejan leer y escribir a esa misma cuenta.
 */
object CloudBackup {
    private const val PREFS = "nube"
    /** Preferencias que viajan en la copia (las de avisos, actualizaciones y la propia nube son de cada aparato). */
    private val PREF_FILES = listOf("ajustes", "arreglos", "ensayo_guiado", "dedos_corregidos", "profesor_fallos", "profesor_tropiezos", "a_medida", "sin_piano", "tutor")
    /** Carpetas de ficheros que viajan en la copia. */
    private val DIRS = listOf("fun", "grabaciones", "pdfs", "pdf", "registro", "deberes")
    /** Un fichero más grande no se copia (la base de datos admite textos de hasta 10 MB y el base64 crece un 33 %). */
    const val MAX_FILE = 6 * 1024 * 1024

    data class Copy(val device: String, val name: String, val atMs: Long, val users: List<String>, val songs: Int, val bytes: Long, val version: String) {
        val mine get() = device == myDeviceId
    }

    private var myDeviceId: String? = null
    private val lock = Mutex()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun db(): DatabaseReference = FirebaseDatabase.getInstance(Social.DB_URL).reference
    private fun uid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    fun deviceId(ctx: Context): String {
        val p = prefs(ctx)
        // Android puede copiar los datos de la app a un aparato nuevo, también este número: los dos creerían ser el mismo y se pisarían
        val android = android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: ""
        val known = p.getString("aparato_android", null)
        if (known == null) p.edit().putString("aparato_android", android).apply()
        else if (known != android) p.edit().putString("aparato_android", android).remove("aparato").apply()
        val id = p.getString("aparato", null) ?: UUID.randomUUID().toString().replace("-", "").also { p.edit().putString("aparato", it).apply() }
        myDeviceId = id
        return id
    }
    fun deviceName(): String = listOf(Build.MANUFACTURER.replaceFirstChar { it.uppercase() }, Build.MODEL).distinct().joinToString(" ")

    /** ¿Copia automática al salir de la app? (activada por defecto en cuanto se entra con la cuenta) */
    fun auto(ctx: Context) = prefs(ctx).getBoolean("auto", true)
    fun setAuto(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("auto", on).apply()
    fun lastAt(ctx: Context): Long = prefs(ctx).getLong("ultima", 0L)

    /** Al salir de la app: programa una copia (con internet, al minuto, y solo si algo ha cambiado). */
    fun schedule(ctx: Context) {
        if (uid() == null || !auto(ctx)) return
        val req = OneTimeWorkRequestBuilder<CloudBackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(1, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("copia_nube", ExistingWorkPolicy.REPLACE, req)
    }

    // ------------------------------------------------------------------ hacer la copia
    /** Sube la copia de esta tablet. Devuelve un mensaje para mostrar; [force] la sube aunque no haya cambios. */
    suspend fun backup(ctx: Context, force: Boolean = false): String = lock.withLock { withContext(Dispatchers.IO) {
        val uid = uid() ?: error("Entra primero con tu cuenta de Google.")
        val app = ctx.applicationContext as PianoProApp
        val dev = deviceId(ctx)
        val root = db().child("backups").child(uid).child(dev)
        val p = prefs(ctx)

        // Ficheros: huella de cada uno
        val files = LinkedHashMap<String, String>()
        var skipped = 0
        for (d in DIRS) File(ctx.filesDir, d).listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }?.sortedBy { it.name }?.forEach { f ->
            if (f.length() > MAX_FILE) skipped++ else files["$d/${f.name}"] = sha(f.readBytes())
        }
        val uploaded = runCatching { JSONObject(p.getString("subidos", "{}")!!) }.getOrElse { JSONObject() }
        // Si han borrado esta copia desde otro aparato, lo apuntado aquí ya no vale: se sube entera otra vez
        val stillThere = db().child("backupsMeta").child(uid).child(dev).get().await().exists()
        val sameDevice = stillThere && p.getString("subidos_cuenta", null) == "$uid/$dev"
        val prev: Map<String, String> = if (sameDevice) uploaded.keys().asSequence().associateWith { uploaded.getString(it) } else emptyMap()

        val data = app.store.data.value
        val payload = JSONObject().apply {
            put("v", 1)
            put("app", ProgressJson.encode(data))
            put("prefs", JSONObject().apply { for (n in PREF_FILES) put(n, prefsToJson(ctx, n)) })
            put("files", JSONObject(files as Map<*, *>))
        }.toString()
        val payloadHash = sha(payload.toByteArray())
        val changed = files.filter { (k, h) -> prev[k] != h }
        val removed = prev.keys - files.keys
        if (!force && sameDevice && changed.isEmpty() && removed.isEmpty() && p.getString("huella", null) == payloadHash)
            return@withContext "Tu copia ya estaba al día."

        // Primero los ficheros nuevos o cambiados (uno a uno), luego los borrados, y al final los datos y el resumen
        val done = HashMap(prev)
        var bytes = 0L
        for ((path, h) in changed) {
            val raw = File(ctx.filesDir, path).readBytes()
            val enc = Base64.encodeToString(gzip(raw), Base64.NO_WRAP)
            root.child("files").child(key(path)).setValue(mapOf("h" to h, "d" to enc)).await()
            done[path] = h
            p.edit().putString("subidos", JSONObject(done as Map<*, *>).toString()).putString("subidos_cuenta", "$uid/$dev").apply()
        }
        for (path in removed) { root.child("files").child(key(path)).removeValue().await(); done.remove(path) }
        for ((path, _) in files) bytes += File(ctx.filesDir, path).length()
        val packed = Base64.encodeToString(gzip(payload.toByteArray()), Base64.NO_WRAP)
        root.child("data").setValue(packed).await()
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
        db().child("backupsMeta").child(uid).child(dev).setValue(mapOf(
            "name" to deviceName(), "at" to ServerValue.TIMESTAMP, "version" to version,
            "users" to data.users.map { it.name }, "songs" to data.users.sumOf { it.funPieces.size },
            "bytes" to bytes + payload.length,
        )).await()
        p.edit().putString("subidos", JSONObject(done as Map<*, *>).toString()).putString("subidos_cuenta", "$uid/$dev")
            .putString("huella", payloadHash).putLong("ultima", System.currentTimeMillis()).apply()
        buildString {
            append("Copia guardada: ${data.users.size} usuario(s), ${files.count { it.key.startsWith("fun/") }} canción(es) del modo diversión.")
            if (skipped > 0) append(" $skipped fichero(s) de más de ${MAX_FILE / 1024 / 1024} MB no caben y no se han copiado.")
        }
    }}

    // ------------------------------------------------------------------ copias guardadas
    suspend fun list(ctx: Context): List<Copy> {
        val uid = uid() ?: return emptyList()
        deviceId(ctx)
        val s = db().child("backupsMeta").child(uid).get().await()
        return s.children.mapNotNull { c ->
            Copy(c.key ?: return@mapNotNull null, c.child("name").getValue(String::class.java) ?: "Aparato",
                c.child("at").getValue(Long::class.java) ?: 0L,
                c.child("users").children.mapNotNull { it.getValue(String::class.java) },
                (c.child("songs").getValue(Long::class.java) ?: 0L).toInt(),
                c.child("bytes").getValue(Long::class.java) ?: 0L,
                c.child("version").getValue(String::class.java) ?: "")
        }.sortedByDescending { it.atMs }.also { l -> if (l.none { it.mine }) prefs(ctx).edit().remove("ultima").apply() }
    }

    /** Borra la copia de [device]: los datos y el resumen a la vez. Una vez empezado se acaba aunque se gire la pantalla. */
    suspend fun delete(ctx: Context, device: String) = withContext(NonCancellable) { lock.withLock {
        val uid = uid() ?: error("Entra primero con tu cuenta de Google.")
        // Sin internet el borrado se quedaría esperando y se haría más tarde sin avisar: antes, una lectura que tenga que contestar
        // el servidor. La clave no existe a propósito: lo ya leído (la lista de copias) Firebase lo da de memoria aunque no haya internet
        withTimeoutOrNull(10_000) { db().child("backups").child(uid).child(device).child("conexion-" + UUID.randomUUID()).get().await() } ?: error("Sin conexión.")
        db().updateChildren(mapOf<String, Any?>("backups/$uid/$device" to null, "backupsMeta/$uid/$device" to null)).await()
        if (device == deviceId(ctx)) prefs(ctx).edit().remove("subidos").remove("huella").remove("ultima").apply()
    } }

    /**
     * Recupera la copia de [device] en esta tablet y reinicia la app. Los usuarios que ya hay aquí se conservan; si es el mismo usuario
     * se junta todo lo suyo y, en lo que sea distinto, vale lo de quien estudió más tarde (ver [Sync]). Las canciones y grabaciones que
     * falten se añaden. Los ajustes solo se cogen de la copia si aquí aún no había nadie.
     */
    suspend fun restore(ctx: Context, device: String): String = lock.withLock { withContext(Dispatchers.IO) {
        val uid = uid() ?: error("Entra primero con tu cuenta de Google.")
        val root = db().child("backups").child(uid).child(device)
        val packed = root.child("data").get().await().getValue(String::class.java) ?: error("Esa copia ya no está.")
        val payload = JSONObject(String(gunzip(Base64.decode(packed, Base64.DEFAULT))))
        // Ficheros que falten aquí
        val list = payload.optJSONObject("files") ?: JSONObject()
        var added = 0
        val filesSnap = root.child("files").get().await()
        for (path in list.keys()) {
            val f = File(ctx.filesDir, path)
            if (f.exists() || path.contains("..")) continue
            val enc = filesSnap.child(key(path)).child("d").getValue(String::class.java) ?: continue
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeBytes(gunzip(Base64.decode(enc, Base64.DEFAULT))); tmp.renameTo(f)
            added++
        }
        val incoming = ProgressJson.decode(payload.getString("app"))
        val app = ctx.applicationContext as PianoProApp
        val prefs = payload.optJSONObject("prefs")
        val here = app.store.data.value.users
        val n = if (here.isEmpty()) {
            prefs?.let { pj -> for (n in pj.keys()) if (n in PREF_FILES) jsonToPrefs(ctx, n, pj.getJSONObject(n)) }
            app.store.mergeData(incoming)
        } else {
            val maps = prefs?.let { pj -> pj.keys().asSequence().filter { it in PREF_FILES }.associateWith { jsonToMap(pj.getJSONObject(it)) } }.orEmpty()
            val local = CloudSync.read(app)
            val copy = SyncState(incoming, maps, emptyMap(), list.keys().asSequence().filter { it.startsWith("grabaciones/") }.map { it.removePrefix("grabaciones/") }.toSet())
            CloudSync.write(app, local, local.restore(copy))
            val new = incoming.users.count { u -> here.none { it.id == u.id } }
            listOfNotNull("$new usuario(s) nuevo(s)".takeIf { new > 0 }, "${incoming.users.size - new} combinado(s)".takeIf { incoming.users.size > new }).joinToString(", ").ifEmpty { "sin usuarios" }
        }
        // La copia de esta tablet se subirá entera en su próxima copia
        prefs(ctx).edit().remove("subidos").remove("huella").apply()
        "Recuperado: $n. $added fichero(s) añadidos."
    }}

    /** Vuelve a abrir la app para que todo lea los datos recuperados. */
    fun restartApp(ctx: Context) {
        val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        ctx.startActivity(i)
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    // ------------------------------------------------------------------ utilidades
    /** Las claves de Firebase no admiten . / # $ [ ] */
    internal fun key(path: String) = path.replace("/", "|").replace(".", ",").replace(Regex("[#$\\[\\]]"), "_")
    internal fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    internal fun gzip(b: ByteArray): ByteArray = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    internal fun gunzip(b: ByteArray): ByteArray = GZIPInputStream(b.inputStream()).use { it.readBytes() }

    internal fun prefsToJson(ctx: Context, name: String): JSONObject {
        val o = JSONObject()
        for ((k, v) in ctx.getSharedPreferences(name, Context.MODE_PRIVATE).all) {
            val e = when (v) {
                is Boolean -> JSONObject().put("t", "b").put("v", v)
                is Int -> JSONObject().put("t", "i").put("v", v)
                is Long -> JSONObject().put("t", "l").put("v", v)
                is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                is String -> JSONObject().put("t", "s").put("v", v)
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                else -> null
            }
            if (e != null) o.put(k, e)
        }
        return o
    }

    internal fun jsonToMap(o: JSONObject): Map<String, Any?> = o.keys().asSequence().associateWith { k ->
        val e = o.getJSONObject(k)
        when (e.getString("t")) {
            "b" -> e.getBoolean("v")
            "i" -> e.getInt("v")
            "l" -> e.getLong("v")
            "f" -> e.getDouble("v").toFloat()
            "s" -> e.getString("v")
            "set" -> e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
            else -> null
        }
    }.filterValues { it != null }

    private fun jsonToPrefs(ctx: Context, name: String, o: JSONObject) = writePrefs(ctx, name, emptyMap(), jsonToMap(o))

    /** Deja las preferencias [name] como [now]: solo toca lo que cambia respecto a [before]. */
    internal fun writePrefs(ctx: Context, name: String, before: Map<String, Any?>, now: Map<String, Any?>) {
        if (before == now) return
        val ed = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
        for (k in before.keys - now.keys) ed.remove(k)
        for ((k, v) in now) if (before[k] != v) when (v) {
            is Boolean -> ed.putBoolean(k, v)
            is Int -> ed.putInt(k, v)
            is Long -> ed.putLong(k, v)
            is Float -> ed.putFloat(k, v)
            is String -> ed.putString(k, v)
            is Set<*> -> ed.putStringSet(k, v.map { it.toString() }.toSet())
        }
        ed.commit()
    }
}

/** Copia automática en segundo plano (la programa [CloudBackup.schedule] al salir de la app). */
class CloudBackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = runCatching { CloudBackup.backup(applicationContext) }
        .fold({ Result.success() }, { if (runAttemptCount < 3) Result.retry() else Result.failure() })
}
