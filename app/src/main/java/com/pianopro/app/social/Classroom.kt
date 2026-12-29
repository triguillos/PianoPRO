package com.pianopro.app.social

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.Query
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.pianopro.app.PianoProApp
import com.pianopro.app.social.Social.Companion.long
import com.pianopro.app.social.Social.Companion.str
import com.pianopro.app.ui.TeacherErrors
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.model.Score
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.teaching.ClassNotices
import com.pianopro.core.teaching.Homework
import com.pianopro.core.teaching.HomeworkAttempt
import com.pianopro.core.teaching.HomeworkCheck
import com.pianopro.core.teaching.HomeworkLog
import com.pianopro.core.teaching.HomeworkTask
import com.pianopro.core.teaching.StudentReport
import com.pianopro.core.teaching.StudentReports
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** Relación de clase con un amigo. [active] = el alumno ha dado permiso; si no, el profesor solo lo ha pedido. */
data class ClassLink(val uid: String, val name: String, val active: Boolean, val at: Long)

/**
 * Modo profesor. El papel es de cada relación, no de la persona: se puede ser profesor de varios y alumno de otro a la vez.
 *
 *   teaching/{alumno}/{profesor}       state = asked (lo pide el profesor) | active (lo permite el alumno, y solo él puede)
 *   progress/{alumno}                  resumen de su estudio: lo leen él y los profesores a los que ha dado permiso
 *   homework/{alumno}/{profesor}/{id}  deberes: los manda el profesor y el alumno los marca como hechos
 *
 * Lo del profesor no se sube por ser profesor, y las reglas (database.rules.json) tampoco dejarían leerlo a sus alumnos.
 */
class Classroom(private val app: PianoProApp, private val social: Social) {
    private val db: DatabaseReference = FirebaseDatabase.getInstance(Social.DB_URL).reference
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _students = MutableStateFlow<List<ClassLink>>(emptyList())
    /** Amigos de los que soy (o he pedido ser) profesor. */
    val students: StateFlow<List<ClassLink>> = _students
    private val _teachers = MutableStateFlow<List<ClassLink>>(emptyList())
    /** Amigos que son (o piden ser) mis profesores. */
    val teachers: StateFlow<List<ClassLink>> = _teachers
    private val _homework = MutableStateFlow<List<Homework>>(emptyList())
    /** Deberes que me han mandado, de todos mis profesores. */
    val homework: StateFlow<List<Homework>> = _homework
    private val _logs = MutableStateFlow<Map<String, HomeworkLog>>(emptyMap())
    /** Mis intentos de los deberes que comprueba la app, por encargo. */
    val logs: StateFlow<Map<String, HomeworkLog>> = _logs
    private val _blocked = MutableStateFlow(false)
    /** El servidor no deja leer: faltan por poner las reglas nuevas. */
    val blocked: StateFlow<Boolean> = _blocked
    private val _shared = MutableStateFlow<String?>(null)
    /** Usuario de esta tablet cuyo progreso ven los profesores (null = en esta tablet no se ha elegido). */
    val shared: StateFlow<String?> = _shared

    private val _sharesTakes = MutableStateFlow(false)
    /** Mis profesores pueden oír mis grabaciones (permiso aparte; de entrada, no). */
    val sharesTakes: StateFlow<Boolean> = _sharesTakes

    /** En qué quedó la clase con cada amigo al que enseño, según se va leyendo (solo para retirar avisos). */
    private val studentStates = MutableStateFlow<Map<String, ClassNotices.Read<String?>>>(emptyMap())

    init {
        // Lo mío como alumno
        scope.launch {
            social.me.map { it?.uid }.distinctUntilChanged().collectLatest { uid -> coroutineScope {
                _teachers.value = emptyList(); _homework.value = emptyList(); _students.value = emptyList(); _logs.value = emptyMap(); studentStates.value = emptyMap(); _blocked.value = false
                _shared.value = uid?.let { ClassSync.sharedUser(app, it) }
                _sharesTakes.value = uid != null && ClassSync.sharesTakes(app, uid)
                if (uid == null) return@coroutineScope
                val friends = social.friends.map { l -> l.filter { it.isFriend }.associate { it.uid to it.name } }.distinctUntilChanged()
                launch {
                    combine(listen(db.child("teaching").child(uid)), friends) { s, names ->
                        s?.let { snap -> snap.children.mapNotNull { c -> c.key?.let { k -> names[k]?.let { n -> ClassLink(k, n, c.str("state") == ACTIVE, c.long("at")) } } } }
                    }.collect { l ->
                        if (l == null) { _blocked.value = true; return@collect }
                        _teachers.value = l.sortedBy { it.name.lowercase() }
                        Notifier.teacherRequests(app, l)
                    }
                }
                launch {
                    combine(listen(db.child("homework").child(uid)), friends) { s, names -> s?.let { homeworkOf(it).filter { h -> h.teacher in names } to names } }.collect { r ->
                        val (l, names) = r ?: return@collect
                        _homework.value = l
                        _logs.value = withContext(Dispatchers.IO) { HomeworkStore.all(app, uid) }
                        // Comprobado por la app pero sin llegar al servidor (no había internet y se cerró): se marca ahora
                        for (h in l) if (!h.done && _logs.value[h.id]?.passedAt != null) launch { runCatching { markDone(h, true) } }
                        Notifier.homework(app, l, names)
                    }
                }
                // Avisos que ya están en pantalla y han dejado de tener sentido
                launch {
                    combine(social.friendStates, listenAt(db.child("teaching").child(uid)), listenAt(db.child("homework").child(uid)), studentStates) { f, t, h, s ->
                        ClassNotices.State(f, t.value?.let { ClassNotices.Read(t.at, statesOf(it)) }, h.value?.let { ClassNotices.Read(h.at, tasksOf(it)) }, s)
                    }.collect { Notifier.retireClass(app, uid, it) }
                }
                // Y como profesor: con cada amigo se mira si hay clase
                launch {
                    friends.collectLatest { names -> coroutineScope {
                        // Se parte de los que ya estaban: si no, al cambiar la lista de amigos desaparecerían un momento
                        _students.value = _students.value.filter { it.uid in names }
                        val now = HashMap(_students.value.associateBy { it.uid })
                        for ((fid, name) in names) launch {
                            listenAt(db.child("teaching").child(fid).child(uid)).collect { (at, s) ->
                                studentStates.value = if (s == null) studentStates.value - fid else studentStates.value + (fid to ClassNotices.Read(at, stateOf(s)))
                                if (s != null && s.exists()) now[fid] = ClassLink(fid, name, s.str("state") == ACTIVE, s.long("at")) else now.remove(fid)
                                _students.value = now.values.sortedBy { it.name.lowercase() }
                                Notifier.studentsAccepted(app, now.values.toList())
                            }
                        }
                    } }
                }
                // Lo que aplazan mis alumnos: se escucha solo la hora de su resumen, y se baja entero como mucho una vez por minuto
                launch {
                    _students.map { l -> l.filter { it.active }.associate { it.uid to it.name } }.distinctUntilChanged().collectLatest { l -> coroutineScope {
                        for ((sid, name) in l) launch {
                            listen(db.child("progress").child(sid).child("at")).conflate().collect { s ->
                                if (s == null || !s.exists()) return@collect
                                runCatching { StudentNews.check(app, db, sid, name) }
                                delay(60_000)
                            }
                        }
                    } }
                }
                // Mientras se estudia, el resumen se pone al día cada cierto tiempo (y al salir, ver ClassSync.schedule)
                launch {
                    combine(app.store.data, _teachers, _shared) { d, t, u -> Triple(d.users.firstOrNull { it.id == u }, t.any { it.active }, u) }
                        .distinctUntilChanged().collectLatest { (user, any, _) ->
                            if (user == null || !any) return@collectLatest
                            delay(20_000)
                            runCatching { ClassSync.publish(app) }
                        }
                }
            } }
        }
    }

    /** Han llegado datos de otro dispositivo (ver CloudSync): intentos de los deberes y qué usuario se comparte. */
    fun reload() {
        val uid = social.me.value?.uid ?: return
        _shared.value = ClassSync.sharedUser(app, uid); _sharesTakes.value = ClassSync.sharesTakes(app, uid); _logs.value = HomeworkStore.all(app, uid)
    }

    private fun me() = social.me.value ?: error("Inicia sesión primero.")

    // ------------------------------------------------------------------ como alumno
    /** Permite a [teacherUid] ver el progreso de [localUser] (uno de los usuarios de esta tablet) y mandarle deberes. */
    suspend fun allow(teacherUid: String, localUser: String) {
        val me = me()
        db.child("teaching").child(me.uid).child(teacherUid).setValue(mapOf("state" to ACTIVE, "at" to ServerValue.TIMESTAMP)).await()
        share(localUser)
    }

    /** Elige de qué usuario de esta tablet se manda el progreso. */
    suspend fun share(localUser: String) {
        ClassSync.setSharedUser(app, me().uid, localUser)
        _shared.value = localUser
        ClassSync.publish(app, force = true)
    }

    /** Deja (o deja de dejar) que mis profesores oigan mis grabaciones. */
    suspend fun shareTakes(on: Boolean) {
        ClassSync.setSharesTakes(app, me().uid, on)
        _sharesTakes.value = on
        ClassSync.publish(app, force = true)
    }

    /** No dar permiso a un profesor, o quitárselo: deja de ver el progreso y se borran sus deberes. */
    suspend fun removeTeacher(teacherUid: String) {
        val me = me()
        db.child("teaching").child(me.uid).child(teacherUid).removeValue().await()
        db.child("homework").child(me.uid).child(teacherUid).removeValue().await()
        // Si ya no queda ningún profesor, el resumen se quita del servidor (aunque lo subiera otra tablet)
        ClassSync.publish(app, force = true)
        _sharesTakes.value = ClassSync.sharesTakes(app, me.uid)
    }

    /** Deberes de esta pieza que comprueba la app: los pendientes y los hechos hace poco. [hash] = huella de la canción, si es del Modo diversión. */
    fun toCheck(localUser: String?, pieceId: String, hash: String?): List<Homework> =
        if (localUser == null || localUser != _shared.value) emptyList()
        else _homework.value.filter { h ->
            val t = h.task
            HomeworkCheck.follows(h, _logs.value[h.id], System.currentTimeMillis()) &&
                (t.pieceId?.let { stageBase(it) == stageBase(pieceId) } == true || t.hash != null && t.hash == hash)
        }

    private var sending: Job? = null
    /**
     * Apunta un intento. Si vale y estaban pendientes, quedan hechos y el profesor lo sabe enseguida; si no, le llega al dejar de tocar
     * un momento. Los que ya estaban hechos no se vuelven a marcar: conservan su fecha.
     */
    fun attempt(h: Homework, a: HomeworkAttempt) {
        val uid = social.me.value?.uid ?: return
        scope.launch {
            val first = a.passed && HomeworkCheck.pending(_homework.value.firstOrNull { it.id == h.id } ?: h, _logs.value[h.id])
            _logs.value = withContext(Dispatchers.IO) { HomeworkStore.add(app, uid, h.id, a); HomeworkStore.all(app, uid) }
            sending?.cancel()
            sending = scope.launch { if (!first) delay(20_000); runCatching { ClassSync.publish(app) } }
            if (first) runCatching { markDone(h, true) }
        }
    }

    suspend fun markDone(h: Homework, done: Boolean) {
        if (!done) { HomeworkStore.reopen(app, me().uid, h.id); _logs.value = HomeworkStore.all(app, me().uid) }
        db.child("homework").child(me().uid).child(h.teacher).child(h.id).child("done").setValue(if (done) ServerValue.TIMESTAMP else null).await()
    }

    // ------------------------------------------------------------------ como profesor
    suspend fun ask(studentUid: String) {
        db.child("teaching").child(studentUid).child(me().uid).setValue(mapOf("state" to ASKED, "at" to ServerValue.TIMESTAMP)).await()
    }

    /** Dejar de ser su profesor (o retirar la petición). */
    suspend fun removeStudent(studentUid: String) {
        val me = me()
        db.child("homework").child(studentUid).child(me.uid).removeValue().await()
        db.child("teaching").child(studentUid).child(me.uid).removeValue().await()
    }

    /** El resumen de un alumno, al día. */
    fun report(studentUid: String): Flow<StudentReport?> =
        listen(db.child("progress").child(studentUid).child("data")).map { withContext(Dispatchers.Default) { StudentReport.decode(it?.getValue(String::class.java)) } }

    /** Los deberes que le he mandado. */
    fun sentHomework(studentUid: String): Flow<List<Homework>> {
        val uid = social.me.value?.uid ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return listen(db.child("homework").child(studentUid).child(uid)).map { s -> s?.let { list(uid, it) }.orEmpty().sortedByDescending { it.at } }
    }

    suspend fun send(studentUid: String, task: HomeworkTask) {
        db.child("homework").child(studentUid).child(me().uid).push().setValue(mapOf("data" to task.encode(), "at" to ServerValue.TIMESTAMP)).await()
    }

    suspend fun removeHomework(studentUid: String, id: String) {
        db.child("homework").child(studentUid).child(me().uid).child(id).removeValue().await()
    }

    /** Escucha un sitio de la base de datos; null si el servidor no deja leerlo (falta el permiso o las reglas). */
    private fun listen(ref: Query): Flow<DataSnapshot?> = listenAt(ref).map { it.value }

    /** Lo mismo, con la hora a la que llegó cada dato. */
    private fun listenAt(ref: Query): Flow<ClassNotices.Read<DataSnapshot?>> = callbackFlow {
        fun send(s: DataSnapshot?) { trySend(ClassNotices.Read(System.currentTimeMillis(), s)) }
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { send(s) }
            override fun onCancelled(e: DatabaseError) { send(null) }
        }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    companion object {
        const val ACTIVE = "active"
        const val ASKED = "asked"

        private fun list(teacher: String, s: DataSnapshot): List<Homework> = s.children.mapNotNull { c ->
            Homework(c.key ?: return@mapNotNull null, teacher, HomeworkTask.decode(c.child("data").getValue(String::class.java)) ?: return@mapNotNull null,
                c.long("at"), c.child("done").getValue(Long::class.java))
        }
        /** Estado de una relación de clase; null si no la hay. */
        fun stateOf(s: DataSnapshot): String? = if (s.exists()) s.str("state") else null
        /** Estado de cada relación de `teaching/{alumno}`. */
        fun statesOf(s: DataSnapshot): Map<String, String> = s.children.mapNotNull { c -> c.key?.let { it to c.str("state") } }.toMap()
        /** Todos los encargos que existen, también los que esta versión no sepa leer. */
        fun tasksOf(s: DataSnapshot): Map<String, ClassNotices.Task> = s.children.flatMap { t ->
            t.children.mapNotNull { h -> h.key?.let { it to ClassNotices.Task(t.key ?: "", h.child("done").exists()) } } }.toMap()
        /** Todos los deberes de un alumno: primero lo pendiente, por fecha; después lo hecho. */
        fun homeworkOf(s: DataSnapshot): List<Homework> = s.children.flatMap { t -> t.key?.let { list(it, t) }.orEmpty() }
            .sortedWith(compareBy<Homework>({ it.done }, { it.task.due ?: Long.MAX_VALUE }, { -it.at }))
    }
}

/** Mira si un alumno ha aplazado algo nuevo y avisa a su profesor. Solo baja el resumen (puede ser grande) si ha cambiado desde la última vez. */
object StudentNews {
    suspend fun check(ctx: Context, db: DatabaseReference, student: String, name: String) {
        val p = ctx.getSharedPreferences("clase", Context.MODE_PRIVATE)
        val ref = db.child("progress").child(student)
        val at = ref.child("at").get().await().getValue(Long::class.java) ?: return
        if (p.getLong("leido_$student", 0) == at) return
        val report = withContext(Dispatchers.Default) { StudentReport.decode(ref.child("data").get().await().getValue(String::class.java)) }
        Notifier.postponed(ctx, student, name, report?.notices.orEmpty())
        p.edit().putLong("leido_$student", at).apply()
    }
}

/** Sube el resumen del alumno para sus profesores. Sirve con la app abierta y desde la tarea que se programa al salir. */
object ClassSync {
    private const val PREFS = "clase"
    /** Sitio para las grabaciones en el resumen (caracteres): unas decenas de tomas. */
    private const val TAKES = 250_000
    private val lock = Mutex()
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun sharedUser(ctx: Context, uid: String): String? = prefs(ctx).getString("usuario_$uid", null)
    /** Permiso para oír las grabaciones. Al quitar al último profesor se apaga: con otro habrá que volver a darlo. */
    fun sharesTakes(ctx: Context, uid: String): Boolean = prefs(ctx).getBoolean("tomas_$uid", false)
    fun setSharesTakes(ctx: Context, uid: String, on: Boolean) = prefs(ctx).edit().putBoolean("tomas_$uid", on).apply()
    fun setSharedUser(ctx: Context, uid: String, localUser: String) = prefs(ctx).edit().putString("usuario_$uid", localUser).apply()

    /**
     * Sube el resumen si hay algún profesor con permiso y algo ha cambiado. Sin ningún profesor no se sube nada, y lo que
     * hubiera se borra del servidor.
     *
     * Si el progreso se comparte entre varios dispositivos, antes se junta lo de los demás: uno atrasado no puede pisar el resumen que
     * mandó otro. Mientras no se pueda juntar (sin internet, o a mitad de una obra) no se sube nada. [synced] = se acaba de hacer.
     */
    suspend fun publish(app: PianoProApp, force: Boolean = false, synced: Boolean = false) = lock.withLock {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return@withLock
        val p = prefs(app)
        val db = FirebaseDatabase.getInstance(Social.DB_URL).reference
        val ref = db.child("progress").child(uid)
        // El permiso solo vale mientras se sigue siendo amigos
        val active = db.child("teaching").child(uid).get().await().children.filter { it.str("state") == Classroom.ACTIVE }.mapNotNull { it.key }
        val any = active.isNotEmpty() && db.child("friends").child(uid).get().await().let { f -> active.any { f.child(it).str("state") == Friend.STATE_FRIENDS } }
        if (!any) {
            p.edit().remove("tomas_$uid").apply()
            if (force || p.contains("subido_$uid")) { ref.removeValue().await(); p.edit().remove("subido_$uid").apply() }
            return@withLock
        }
        if (sharedUser(app, uid) == null) return@withLock
        if (!synced && !com.pianopro.app.data.CloudSync.upToDate(app)) error("Falta juntar lo de otro dispositivo.")
        val localId = sharedUser(app, uid) ?: return@withLock
        val user = app.store.data.value.users.firstOrNull { it.id == localId } ?: return@withLock
        val base = build(app, user).withHomework(withContext(Dispatchers.IO) { HomeworkStore.all(app, uid) }.values, sound = sharesTakes(app, uid))
        val report = if (!sharesTakes(app, uid)) base else withContext(Dispatchers.IO) {
            base.withTakes(com.pianopro.core.progress.Takes.share(app.takes.of(user), TAKES) { app.takes.read(it.file) })
        }
        // La hora no cuenta como cambio
        val print = report.copy(at = 0).encode().hashCode().toString()
        if (!force && p.getString("subido_$uid", null) == print) return@withLock
        // Se apunta antes de subir: si se corta a medias, al quitar el permiso se sabrá que hay algo que borrar
        p.edit().putString("subido_$uid", "a medias").apply()
        ref.setValue(mapOf("data" to report.encode(), "at" to ServerValue.TIMESTAMP)).await()
        p.edit().putString("subido_$uid", print).apply()
    }

    /** La versión de la app en esta tablet, para saber si profesor y alumno llevan la misma. */
    fun appVersion(ctx: Context): Int? = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt() }.getOrNull()

    suspend fun build(app: PianoProApp, user: UserProfile): StudentReport = withContext(Dispatchers.Default) {
        val bars = HashMap<EvalRecord, List<Int>>()
        val details = EvalDetailStore.of(app, user, user.history.sortedByDescending { it.timestamp }.take(StudentReports.EVALS))
        for (r in user.history.sortedByDescending { it.timestamp }.take(40)) if (r.fallos.isNotEmpty()) bars[r] = barsOf(app, user, r)
        StudentReports.build(user, System.currentTimeMillis(), java.time.ZoneId.systemDefault(),
            trouble = { id -> TeacherErrors.get(app, id).keys.map { maxOf(1, it) } }, barsOf = { bars[it].orEmpty() }, detailOf = { details[it.timestamp] }).copy(app = appVersion(app))
    }

    /** Compases fallados en una evaluación, si la partitura está en la tablet (no se descarga nada para esto). */
    private suspend fun barsOf(app: PianoProApp, user: UserProfile, r: EvalRecord): List<Int> = runCatching {
        val piece = CurriculumData.allPieces[r.pieceId] ?: com.pianopro.core.curriculum.SightReading.piece(r.pieceId)
            ?: user.funPieces.firstOrNull { "fun-${it.id}" == r.pieceId }?.let { Piece(r.pieceId, it.title, "", PieceSource.Importada(it.fileName, null)) }
            ?: return emptyList()
        if (!app.scores.isCached(piece)) return emptyList()
        val score: Score = app.scores.load(piece)
        r.fallos.map { maxOf(1, score.measureOf(it)) }.distinct().sorted()
    }.getOrDefault(emptyList())

    /** Al salir de la app: que el profesor vea lo de hoy aunque no se vuelva a abrir. */
    fun schedule(ctx: Context) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (sharedUser(ctx, uid) == null) return
        val req = androidx.work.OneTimeWorkRequestBuilder<ClassSyncWorker>()
            .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build()).build()
        androidx.work.WorkManager.getInstance(ctx).enqueueUniqueWork("clase", androidx.work.ExistingWorkPolicy.REPLACE, req)
    }
}

class ClassSyncWorker(ctx: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = runCatching { ClassSync.publish(applicationContext as PianoProApp); Result.success() }
        .getOrElse { if (runAttemptCount < 3) Result.retry() else Result.failure() }
}
