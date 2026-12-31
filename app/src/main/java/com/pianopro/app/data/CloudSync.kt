package com.pianopro.app.data

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.pianopro.app.PianoProApp
import com.pianopro.app.debug.DebugLog
import com.pianopro.app.social.ClassSync
import com.pianopro.app.social.HomeworkStore
import com.pianopro.app.social.Social
import com.pianopro.core.progress.FunPiece
import com.pianopro.core.progress.ProgressJson
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.sync.Sync
import com.pianopro.core.sync.SyncDoc
import com.pianopro.core.sync.SyncKind
import com.pianopro.core.sync.SyncState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * El mismo progreso en todos los dispositivos de una cuenta. Cada dispositivo sube solo lo que sabe él y lee lo de los demás, así que
 * ninguno puede pisar a otro (cómo se juntan los datos: [Sync] y [SyncState]):
 *   backups/{uid}/sync/info/{aparato}   nombre, hora, huella de sus datos y usuarios que tiene
 *   backups/{uid}/sync/data/{aparato}   sus datos ([SyncDoc]), comprimidos
 *   backups/{uid}/sync/files/{f}        canciones y grabaciones, una sola vez para todos
 * Cuelga de «backups» para que valgan las reglas que ya hay. No sustituye a la copia de seguridad: lo borrado también se comparte.
 */
object CloudSync {
    enum class Result { OFF, OFFLINE, /** Falta poner lo de otro dispositivo: se hará al volver a Inicio. */ WAITING, OK }
    data class Other(val device: String, val name: String, val atMs: Long, val users: Map<String, String>, /** Lleva una versión de la app más nueva, que esta no sabe leer. */ val newer: Boolean)

    /** Lo que este dispositivo sabe: se guarda para ver qué ha cambiado la próxima vez. */
    @Serializable private data class Ledger(
        val doc: SyncDoc = SyncDoc(),
        /** Recibido pero aún sin poner aquí (un fichero que no se ha podido bajar). */
        val pending: Set<String> = emptySet(),
        /** Ficheros que ya están en la nube. */
        val files: Set<String> = emptySet(),
        /** Huella de lo último que subió este dispositivo y de lo último leído de cada uno. */
        val published: String? = null, val read: Map<String, String> = emptyMap(),
    )

    private const val PREFS = "nube"
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val asked = Channel<PianoProApp>(Channel.CONFLATED)

    /** ¿Se pueden cambiar los datos ahora? Lo dice la pantalla (solo en Inicio); null = la app no está abierta. */
    @Volatile var ready: (() -> Boolean)? = null

    // ---- para la pantalla
    var others by mutableStateOf<List<Other>>(emptyList()); private set
    var last by mutableStateOf<Result?>(null); private set
    var lastAt by mutableStateOf(0L); private set
    var busy by mutableStateOf(false); private set
    /** Cambia al activarlo o quitarlo. */
    var version by mutableStateOf(0); private set

    init { scope.launch { for (app in asked) { delay(1500); val r = quietly(app); if (r == Result.OK && uid()?.let { ClassSync.sharedUser(app, it) } != null) runCatching { ClassSync.publish(app, synced = true) } } } }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun uid(): String? = FirebaseAuth.getInstance().currentUser?.uid
    private fun db(): DatabaseReference = FirebaseDatabase.getInstance(Social.DB_URL).reference
    private fun root(uid: String) = db().child("backups").child(uid).child("sync")
    private fun dir(ctx: Context) = File(ctx.filesDir, "sync").apply { mkdirs() }
    private fun ledgerFile(ctx: Context, uid: String) = File(dir(ctx), "$uid.json")
    private fun beforeFile(ctx: Context) = File(dir(ctx), "antes.json")

    fun on(ctx: Context): Boolean = uid()?.let { prefs(ctx).getBoolean("sync_$it", false) } ?: false
    /** Cuándo se guardó cómo estaba todo antes de activarlo (null = no hay). */
    fun beforeAt(ctx: Context): Long? = beforeFile(ctx).takeIf { it.isFile }?.lastModified()

    /** Pide ponerse al día en un momento (no hace nada si no está activado). */
    fun request(app: PianoProApp) { runCatching { if (on(app)) { listen(app); asked.trySend(app) } } }

    /** Al salir de la app: enseguida, y otra vez cuando haya internet aunque la app se cierre. */
    fun schedule(app: PianoProApp) {
        if (!on(app)) return
        request(app)
        WorkManager.getInstance(app).enqueueUniqueWork("sincronizar", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setInitialDelay(5, TimeUnit.SECONDS).build())
    }

    // Avisa cuando otro dispositivo sube algo
    private var listening: Pair<DatabaseReference, ValueEventListener>? = null
    private fun listen(app: PianoProApp) {
        val ref = root(uid() ?: return).child("info")
        if (listening?.first == ref) return
        unlisten()
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { if (on(app)) asked.trySend(app) }
            override fun onCancelled(e: DatabaseError) {}
        }
        ref.addValueEventListener(l); listening = ref to l
    }
    private fun unlisten() { listening?.let { (r, l) -> r.removeEventListener(l) }; listening = null }

    /** Se pone al día y dice si tiene ya todo lo de los demás. Sin compartir, siempre. */
    suspend fun upToDate(app: PianoProApp): Boolean = quietly(app).let { it == Result.OK || it == Result.OFF }

    private suspend fun quietly(app: PianoProApp): Result = runCatching { run(app) }.getOrElse {
        if (it is kotlinx.coroutines.CancellationException && it !is kotlinx.coroutines.TimeoutCancellationException) throw it
        DebugLog.log("sincronizar", "no se ha podido: $it"); Result.OFFLINE
    }.also { r -> withContext(Dispatchers.Main) { last = r; if (r == Result.OK) lastAt = System.currentTimeMillis() } }

    // ------------------------------------------------------------------ ponerse al día
    private suspend fun run(app: PianoProApp): Result = lock.withLock { withContext(Dispatchers.IO) {
        val uid = uid() ?: return@withContext Result.OFF
        if (!on(app)) return@withContext Result.OFF
        val dev = CloudBackup.deviceId(app)
        var led = load(app, uid)
        fun keep(l: Ledger) { led = l; save(app, uid, l) }

        // 1. Lo cambiado aquí, con su hora: también sin internet
        val st = read(app)
        val seen = st.snapshot()
        val users = st.app.users.map { it.id }.toSet()
        val noFile = st.app.users.flatMap { u -> u.funPieces.filter { it.id in st.noFile }.map { SyncState.key(SyncKind.SONG, u.id, it.id) } }
        val now = System.currentTimeMillis() + prefs(app).getLong("sync_reloj", 0)
        val doc = Sync.stamp(led.doc, seen, users, now, dev, led.pending + noFile) { st.lastUse(it) }
        // Con un usuario recién llegado hay que volver a leer a los demás: lo suyo se había saltado
        val known = led.doc.entries.keys.mapTo(HashSet()) { SyncKind.scope(it) }
        if (doc != led.doc) keep(led.copy(doc = doc, read = if (users.all { it in known }) led.read else emptyMap()))

        // 2. Lo de los demás
        val root = root(uid)
        online(uid)
        val info = withTimeout(15_000) { root.child("info").get().await() }
        clock()?.let { prefs(app).edit().putLong("sync_reloj", it).apply() }
        val list = others(info, dev)
        withContext(Dispatchers.Main) { others = list }
        val read = HashMap(led.read.filterKeys { k -> list.any { it.device == k } })
        var merged = led.doc
        for (o in list) {
            val h = info.child(o.device).child("hash").getValue(String::class.java)
            if (o.newer || h == null || h == read[o.device] || h == led.published) continue
            val packed = withTimeout(60_000) { root.child("data").child(o.device).get().await() }.getValue(String::class.java) ?: continue
            val text = String(CloudBackup.gunzip(Base64.decode(packed, Base64.DEFAULT)))
            merged = Sync.merge(merged, SyncDoc.decode(text), users)
            read[o.device] = CloudBackup.sha(text.toByteArray())
        }
        var waiting = false
        val changes = Sync.changes(merged, seen)
        if (changes.isEmpty()) { if (merged != led.doc || read != led.read || led.pending.isNotEmpty()) keep(led.copy(doc = merged, read = read, pending = emptySet())) }
        else {
            // Las canciones, antes que nada: sin su fichero no se pueden abrir
            val missing = HashSet<String>()
            for ((k, v) in changes) if (v != null) when (SyncKind.of(k)) {
                SyncKind.SONG -> { val f = File(app.store.funDir, song(v).fileName); if (!f.isFile && !download(root, f, "fun/${f.name}")) missing += k }
                SyncKind.TAKE_FILE -> missing += k
                else -> {}
            }
            val done = withContext(Dispatchers.Main + NonCancellable) {
                if (ready?.invoke() == false) return@withContext null
                // Lo que se haya tocado aquí mientras tanto se respeta: la próxima vez se subirá como lo más nuevo
                val cur = read(app); val snap = cur.snapshot()
                val next = cur.apply(changes.filter { (k, _) -> k !in missing && snap[k] == seen[k] })
                if (next != cur) { write(app, cur, next); reload(app) }
                val after = next.snapshot()
                missing + changes.keys.filter { snap[it] == seen[it] && after[it] != changes[it] }
            }
            if (done == null) waiting = merged != led.doc
            else {
                keep(led.copy(doc = merged, read = read, pending = done))
                DebugLog.log("sincronizar", "${changes.size} datos de otros dispositivos" + if (done.isEmpty()) "" else ", ${done.size} pendientes")
            }
        }

        // 3. Ficheros: primero lo que falta en la nube, para que quien lea los datos los encuentre
        val dead = led.doc.entries.filter { (k, e) -> e.v == null && SyncKind.of(k) == SyncKind.TAKE_FILE }.keys.map { "grabaciones/" + SyncKind.id(it) }.toSet()
        val songs = app.store.data.value.users.flatMap { u -> u.funPieces.map { "fun/${it.fileName}" } }.toSet()
        val takes = led.doc.entries.filter { (k, e) -> e.v != null && SyncKind.of(k) == SyncKind.TAKE_FILE }.keys.map { "grabaciones/" + SyncKind.id(it) }.toSet()
        for (path in songs + takes) {
            val f = File(app.filesDir, path)
            if (path in led.files || !f.isFile || f.length() > CloudBackup.MAX_FILE) continue
            val ref = root.child("files").child(CloudBackup.key(path))
            if (!withTimeout(30_000) { ref.child("n").get().await() }.exists())
                withTimeout(120_000) { ref.setValue(mapOf("n" to f.length(), "d" to Base64.encodeToString(CloudBackup.gzip(f.readBytes()), Base64.NO_WRAP))).await() }
            keep(led.copy(files = led.files + path))
        }
        // Lo borrado aquí o en otro sitio sobra también en la nube
        for (path in led.files.filter { it.startsWith("fun/") && it !in songs && !pendingSong(led, it) || it in dead && it !in takes }) {
            withTimeout(30_000) { root.child("files").child(CloudBackup.key(path)).removeValue().await() }
            keep(led.copy(files = led.files - path))
        }

        // 4. Lo de aquí, para los demás
        val text = led.doc.encode(); val hash = CloudBackup.sha(text.toByteArray())
        if (hash != led.published || info.child(dev).child("hash").getValue(String::class.java) != hash) {
            withTimeout(60_000) { root.updateChildren(mapOf(
                "data/$dev" to Base64.encodeToString(CloudBackup.gzip(text.toByteArray()), Base64.NO_WRAP),
                "info/$dev" to mapOf("name" to CloudBackup.deviceName(), "at" to ServerValue.TIMESTAMP, "v" to SyncDoc.VERSION, "hash" to hash,
                    "users" to app.store.data.value.users.associate { it.id to it.name }))).await() }
            keep(led.copy(published = hash))
        }

        // 5. Las grabaciones que faltan aquí, con calma: lo demás ya está
        for (k in led.pending.filter { SyncKind.of(it) == SyncKind.TAKE_FILE && led.doc.entries[it]?.v != null }) {
            val f = File(File(app.filesDir, "grabaciones"), SyncKind.id(k))
            if (f.isFile || download(root, f, "grabaciones/${f.name}")) keep(led.copy(pending = led.pending - k, files = led.files + "grabaciones/${f.name}"))
        }
        if (waiting) Result.WAITING else Result.OK
    } }

    private fun song(v: String): FunPiece = json.decodeFromString(FunPiece.serializer(), v)
    private fun pendingSong(l: Ledger, path: String) = l.pending.any { k -> SyncKind.of(k) == SyncKind.SONG && l.doc.entries[k]?.v?.let { "fun/${song(it).fileName}" } == path }

    /** Baja un fichero; false si no está en la nube. El nombre viene de fuera: solo se admiten nombres sencillos. */
    private suspend fun download(root: DatabaseReference, f: File, path: String): Boolean {
        if (!Regex("[\\w-][\\w.-]*").matches(f.name)) return false
        val d = withTimeout(60_000) { root.child("files").child(CloudBackup.key(path)).child("d").get().await() }.getValue(String::class.java) ?: return false
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(CloudBackup.gunzip(Base64.decode(d, Base64.DEFAULT)))
        return tmp.renameTo(f)
    }

    private fun load(ctx: Context, uid: String): Ledger = ledgerFile(ctx, uid).let { f -> if (!f.isFile) Ledger() else runCatching { json.decodeFromString(Ledger.serializer(), f.readText()) }.getOrDefault(Ledger()) }
    private fun save(ctx: Context, uid: String, l: Ledger) {
        val f = ledgerFile(ctx, uid); val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(json.encodeToString(Ledger.serializer(), l)); check(tmp.renameTo(f)) { "no se ha podido guardar" }
    }

    // ------------------------------------------------------------------ los datos de la app
    fun read(app: PianoProApp): SyncState {
        val data = app.store.data.value
        fun files(d: String) = File(app.filesDir, d).listFiles()?.filter { it.isFile && it.length() <= CloudBackup.MAX_FILE && !it.name.endsWith(".tmp") }?.mapTo(HashSet()) { it.name }.orEmpty()
        val songs = files("fun")
        return SyncState(data, SyncState.FILES.associateWith { n -> app.getSharedPreferences(n, Context.MODE_PRIVATE).all.mapValues { (_, v) -> if (v is Set<*>) v.toSet() else v } },
            File(app.filesDir, "deberes").list().orEmpty().filter { it.endsWith(".json") }.map { it.removeSuffix(".json") }.associateWith { HomeworkStore.all(app, it).values.toList() },
            files("grabaciones"), data.users.flatMap { it.funPieces }.filter { it.fileName !in songs }.map { it.id }.toSet())
    }

    /** Deja la app como [next]. Solo toca lo que cambia respecto a [cur]. */
    fun write(app: PianoProApp, cur: SyncState, next: SyncState) {
        for (n in SyncState.FILES) CloudBackup.writePrefs(app, n, cur.prefs[n].orEmpty(), next.prefs[n].orEmpty())
        if (cur.app != next.app) app.store.replace { next.app }
        for ((account, l) in next.homework) if (l != cur.homework[account]) HomeworkStore.replace(app, account, l)
        val songs = next.app.users.flatMap { u -> u.funPieces.map { it.fileName } }.toSet()
        cur.app.users.flatMap { u -> u.funPieces.map { it.fileName } }.filter { it !in songs }.forEach { File(app.store.funDir, it).delete() }
        (cur.takeFiles - next.takeFiles).forEach { File(File(app.filesDir, "grabaciones"), it).delete() }
    }

    /** Lo que la app tiene ya leído se vuelve a leer. */
    private fun reload(app: PianoProApp) {
        com.pianopro.app.ui.screens.FunPrefs.reload(); com.pianopro.app.ui.Recitals.reload(); com.pianopro.app.ui.Arrangements.reload()
        com.pianopro.app.ui.LastActivity.reload(); com.pianopro.app.ui.AwayStore.reload(); com.pianopro.app.ui.games.GameStore.reload(); com.pianopro.app.ui.TutorProgress.reload(); com.pianopro.app.ui.FingerOverrides.reload()
        app.classroomOrNull?.reload()
    }

    private fun others(info: DataSnapshot, dev: String) = info.children.filter { it.key != dev }.map { c ->
        Other(c.key!!, c.child("name").getValue(String::class.java) ?: "Dispositivo", c.child("at").getValue(Long::class.java) ?: 0,
            c.child("users").children.associate { it.key!! to (it.getValue(String::class.java) ?: "") }, (c.child("v").getValue(Long::class.java) ?: 1) > SyncDoc.VERSION)
    }.sortedByDescending { it.atMs }

    /** Sin internet Firebase contesta de memoria lo que ya leyó: hay que preguntar por algo que no pueda saber. */
    private suspend fun online(uid: String) {
        withTimeoutOrNull(10_000) { root(uid).child("conexion-" + UUID.randomUUID()).get().await() } ?: error("Sin conexión.")
    }

    /** Lo que se adelanta el reloj del servidor al de este dispositivo. */
    private suspend fun clock(): Long? = withTimeoutOrNull(5_000) {
        suspendCancellableCoroutine { c ->
            FirebaseDatabase.getInstance(Social.DB_URL).getReference(".info/serverTimeOffset").addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) { if (c.isActive) c.resume(s.getValue(Double::class.java)?.toLong()) }
                override fun onCancelled(e: DatabaseError) { if (c.isActive) c.resume(null) }
            })
        }
    }

    // ------------------------------------------------------------------ activarlo y quitarlo
    /** Mira qué otros dispositivos de la cuenta lo tienen activado, sin activarlo aquí. */
    suspend fun look(app: PianoProApp) {
        val uid = uid() ?: return
        val dev = CloudBackup.deviceId(app)
        val s = runCatching { withTimeout(15_000) { root(uid).child("info").get().await() } }.getOrNull() ?: return
        others = others(s, dev)
    }

    /** Empieza a compartir. Antes guarda cómo está todo, por si se quiere deshacer. */
    suspend fun enable(app: PianoProApp): Result {
        val uid = uid() ?: error("Entra primero con tu cuenta de Google.")
        busy = true
        try {
            lock.withLock { withContext(Dispatchers.IO) {
                val st = read(app)
                val o = JSONObject().put("app", ProgressJson.encode(st.app)).put("prefs", JSONObject().apply { for (n in SyncState.FILES) put(n, CloudBackup.prefsToJson(app, n)) })
                val f = beforeFile(app); val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(o.toString()); check(tmp.renameTo(f)) { "no se ha podido guardar cómo estaba" }
                ledgerFile(app, uid).delete()
                prefs(app).edit().putBoolean("sync_$uid", true).commit()
            } }
            version++
            listen(app)
            // Activarlo es una pulsación en Configuración, donde no se está usando ninguna obra
            return allowed { quietly(app) }
        } finally { busy = false }
    }

    suspend fun now(app: PianoProApp): Result { busy = true; try { return allowed { quietly(app) } } finally { busy = false } }

    /** Desde el botón de Configuración se puede cambiar todo, aunque Inicio no esté delante. */
    private suspend fun <T> allowed(f: suspend () -> T): T {
        val before = ready
        val here: () -> Boolean = { true }
        ready = here
        try { return f() } finally { if (ready === here) ready = before }
    }

    /** Deja de compartir este dispositivo. Lo que ya tiene se queda. Con internet: si no, los demás seguirían viendo sus datos. */
    suspend fun disable(app: PianoProApp) = withContext(NonCancellable) {
        val uid = uid() ?: return@withContext
        busy = true
        try {
            lock.withLock { withContext(Dispatchers.IO) {
                val dev = CloudBackup.deviceId(app)
                online(uid)
                val info = withTimeout(15_000) { root(uid).child("info").get().await() }
                // Si se corta a medias, la próxima vez se vuelve a subir todo
                save(app, uid, load(app, uid).copy(published = null, files = emptySet()))
                val alone = info.children.none { it.key != dev }
                withTimeout(30_000) { if (alone) root(uid).removeValue().await() else root(uid).updateChildren(mapOf<String, Any?>("info/$dev" to null, "data/$dev" to null)).await() }
                prefs(app).edit().putBoolean("sync_$uid", false).commit()
                ledgerFile(app, uid).delete()
            } }
            unlisten(); last = null; version++
        } finally { busy = false }
    }

    /** Vuelve a como estaba este dispositivo antes de activarlo, y deja de compartir. Los demás no cambian. */
    suspend fun undo(app: PianoProApp) {
        disable(app)
        lock.withLock { withContext(Dispatchers.IO) {
            val o = JSONObject(beforeFile(app).readText())
            val cur = read(app)
            val prefs = o.getJSONObject("prefs").let { p -> p.keys().asSequence().associateWith { CloudBackup.jsonToMap(p.getJSONObject(it)) } }
            val data = ProgressJson.decode(o.getString("app"))
            // Las canciones borradas después ya no tienen fichero
            val ok = data.copy(users = data.users.map { u -> u.copy(funPieces = u.funPieces.filter { File(app.store.funDir, it.fileName).isFile }) })
            withContext(Dispatchers.Main) { write(app, cur, cur.copy(app = ok, prefs = prefs)); reload(app) }
            beforeFile(app).delete()
        } }
        version++
    }

    /** Trae a este dispositivo un usuario que solo está en otro. */
    suspend fun bring(app: PianoProApp, id: String, name: String): Result {
        app.store.replace { d -> if (d.users.any { it.id == id }) d else d.copy(users = d.users + UserProfile(id, name, 0)) }
        return now(app)
    }

    /** [local] (de este dispositivo) y [id] (de otro) son la misma persona: se juntan. */
    suspend fun same(app: PianoProApp, local: String, id: String): Result {
        lock.withLock { withContext(Dispatchers.Main) { val cur = read(app); write(app, cur, cur.renameUser(local, id)); reload(app) } }
        return now(app)
    }
}

/** Se pone al día al salir de la app, cuando haya internet. */
class CloudSyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = if (CloudSync.upToDate(applicationContext as PianoProApp) || runAttemptCount >= 3) Result.success() else Result.retry()
}
