package com.pianopro.app.social

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.pianopro.app.MainActivity
import com.pianopro.app.PianoProApp
import com.pianopro.app.R
import com.pianopro.core.teaching.ClassNotices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Notificaciones de Amigos: canción recibida, solicitud de amistad e invitación a tocar.
 * Con la app abierta llegan al momento (escucha de Firebase). En segundo plano Android le corta internet, así que ahí,
 * y con la app cerrada, avisa una comprobación periódica (cada ~15 minutos) que sí tiene conexión.
 * Los de clase se retiran solos por los mismos dos caminos cuando ya no tienen sentido (ver [ClassNotices]).
 */
object Notifier {
    private const val CHANNEL = "amigos"
    private const val PREFS = "notificaciones-amigos"
    /** Dentro del aviso: de qué cuenta es. */
    private const val ACCOUNT = "cuenta"
    private const val OLD_ACCOUNT = "cuenta-avisos-antiguos"
    const val EXTRA_OPEN = "abrir"
    const val OPEN_FRIENDS = "amigos"
    const val OPEN_CLASS = "clase"
    /** Con [OPEN_CLASS]: el ejercicio de un alumno que se abre (su cuenta, el ejercicio y la pieza, si la había elegido). */
    const val EXTRA_STUDENT = "alumno"
    const val EXTRA_ITEM = "ejercicio"
    const val EXTRA_PIECE = "pieza"

    /** true mientras se ve la app (MainActivity en primer plano). */
    @Volatile var appVisible = false

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Amigos", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Canciones recibidas, solicitudes de amistad e invitaciones a tocar"
            })
    }

    fun songs(ctx: Context, list: List<SharedSong>) {
        // Las canciones de una playlist compartida no avisan una a una: avisa la playlist
        list.filter { !it.isPlaylist && it.group == null }.forEach {
            once(ctx, "cancion:${it.id}") { notify(ctx, "cancion:${it.id}", "${it.fromName} te ha enviado una canción", "«${it.title}». Tócala para guardarla en tu Modo diversión.") }
        }
        list.filter { it.isPlaylist }.forEach {
            once(ctx, "playlist:${it.id}") { notify(ctx, "playlist:${it.id}", "${it.fromName} te ha compartido una playlist",
                "«${it.title}», con ${it.count} canciones. Tócala para guardarla.") }
        }
    }

    fun requests(ctx: Context, list: List<Friend>) = list.filter { it.pendingForMe }.forEach {
        once(ctx, "solicitud:${it.uid}") { notify(ctx, "solicitud:${it.uid}", "Solicitud de amistad", "${it.name} (${it.email}) quiere añadirte en PianoPRO.") }
    }

    fun accepted(ctx: Context, list: List<Friend>) = list.filter { it.isFriend }.forEach {
        // Solo avisa de quien antes estaba pendiente de aceptar (no de toda la lista la primera vez)
        if (prefs(ctx).getBoolean("enviada:${it.uid}", false))
            once(ctx, "aceptada:${it.uid}") { notify(ctx, "aceptada:${it.uid}", "${it.name} ha aceptado tu solicitud", "Ya podéis enviaros canciones y tocar juntos.") }
    }

    fun sent(ctx: Context, list: List<Friend>) = list.filter { it.sentByMe }.forEach { prefs(ctx).edit().putBoolean("enviada:${it.uid}", true).apply() }

    fun invites(ctx: Context, list: List<LiveInvite>) = list.forEach {
        // Con la app delante ya sale el aviso dentro de la app
        if (!appVisible) once(ctx, "invitacion:${it.session}") {
            val text = when (it.mode) {
                LiveMode.LISTEN -> "${it.fromName} quiere escucharte tocar."
                LiveMode.SHOW -> "${it.fromName} quiere que le escuches tocar."
                LiveMode.DUO -> "${it.fromName} te invita a tocar a 4 manos."
            }
            notify(ctx, "invitacion:${it.session}", "Invitación de ${it.fromName}", "$text Abre PianoPRO para aceptar.")
        }
    }

    // ---------------- modo profesor
    fun teacherRequests(ctx: Context, list: List<ClassLink>) = list.filter { !it.active }.forEach {
        once(ctx, "clase-pide:${it.uid}:${it.at}") { notify(ctx, "${ClassNotices.ASK}${it.uid}", "${it.name} quiere ser tu profesor", "Podría ver tu progreso y mandarte deberes. Tú decides.", OPEN_CLASS) }
    }

    fun studentsAccepted(ctx: Context, list: List<ClassLink>) = list.filter { it.active }.forEach {
        once(ctx, "clase-permite:${it.uid}:${it.at}") { notify(ctx, "${ClassNotices.ACCEPTED}${it.uid}", "${it.name} ya es tu alumno o alumna", "Ya puedes ver su progreso y mandarle deberes.", OPEN_CLASS) }
    }

    fun homework(ctx: Context, list: List<com.pianopro.core.teaching.Homework>, names: Map<String, String>) = list.filter { !it.done }.forEach {
        once(ctx, "deberes:${it.id}") { notify(ctx, "${ClassNotices.HOMEWORK}${it.id}", "Deberes de ${names[it.teacher] ?: "tu profesor"}", it.task.title, OPEN_CLASS) }
    }

    /** Ejercicios que ha aplazado un alumno. Los de hace más de una semana ya no son noticia (por ejemplo, al estrenar tablet). */
    fun postponed(ctx: Context, student: String, name: String, list: List<com.pianopro.core.teaching.ExerciseNotice>) =
        list.filter { it.resolvedAt == null && it.at > System.currentTimeMillis() - 7L * 24 * 3600 * 1000 }.forEach {
            once(ctx, "aplazado:$student:${it.id}") { notify(ctx, "${ClassNotices.POSTPONED}$student:${it.id}", "$name ha aplazado un ejercicio",
                "${it.label}: ${it.title}" + (if (it.where.isBlank()) "" else " (${it.where})") + if (it.comment.isBlank()) "" else ". «${it.comment}»", OPEN_CLASS) {
                putExtra(EXTRA_STUDENT, student).putExtra(EXTRA_ITEM, it.itemId).putExtra(EXTRA_PIECE, it.pieceId) } }
        }

    /** Quita los avisos de clase de la cuenta [uid] que ya no tienen sentido. Los demás ni se tocan ni vuelven a sonar. */
    fun retireClass(ctx: Context, uid: String, state: ClassNotices.State) {
        val old = oldAccount(ctx)
        val shown = runCatching { ctx.getSystemService(NotificationManager::class.java).activeNotifications }.getOrNull().orEmpty()
            .mapNotNull { n -> n.tag?.let { ClassNotices.Shown(it, n.postTime, n.notification.extras.getString(ACCOUNT) ?: old) } }
        for (tag in ClassNotices.stale(uid, shown, state)) NotificationManagerCompat.from(ctx).cancel(tag, 1)
    }

    /**
     * Los avisos de antes de la 0.27.2 no dicen de qué cuenta son: se dan por hechos de la que había al actualizar
     * (vacío = ninguna). Se llama al arrancar, antes de que se pueda entrar con otra.
     */
    fun oldAccount(ctx: Context): String = prefs(ctx).getString(OLD_ACCOUNT, null)
        ?: (FirebaseAuth.getInstance().currentUser?.uid ?: "").also { prefs(ctx).edit().putString(OLD_ACCOUNT, it).apply() }

    fun cancelInvite(ctx: Context, session: String) = NotificationManagerCompat.from(ctx).cancel("invitacion:$session", 1)

    private inline fun once(ctx: Context, key: String, show: () -> Unit) {
        val p = prefs(ctx)
        if (p.getBoolean(key, false)) return
        p.edit().putBoolean(key, true).apply()
        show()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun notify(ctx: Context, tag: String, title: String, text: String, open: String = OPEN_FRIENDS, extras: Intent.() -> Unit = {}) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(ctx)
        val intent = Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN, open).apply(extras)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, tag.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (tag.startsWith("invitacion")) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_SOCIAL)
            .setContentIntent(pi).setAutoCancel(true)
            .addExtras(Bundle().apply { putString(ACCOUNT, FirebaseAuth.getInstance().currentUser?.uid ?: "") })
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(tag, 1, n) }
    }

    private const val JOB = 2_000_000_001   // lejos de los números que reparte WorkManager

    /**
     * Programa la comprobación periódica (en segundo plano o con la app cerrada). Es una tarea del sistema y no de WorkManager:
     * con el proceso vivo, WorkManager la hace por su cuenta, y Android solo da internet en segundo plano a las tareas del sistema.
     */
    fun schedule(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork("amigos")   // la de versiones anteriores
        val jobs = ctx.getSystemService(JobScheduler::class.java)
        if (jobs.getPendingJob(JOB) != null) return
        jobs.schedule(JobInfo.Builder(JOB, ComponentName(ctx, FriendsCheckService::class.java))
            .setPeriodic(TimeUnit.MINUTES.toMillis(15)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
    }

    fun unschedule(ctx: Context) { ctx.getSystemService(JobScheduler::class.java).cancel(JOB) }
}

/** Comprobación en segundo plano: canciones nuevas, solicitudes, solicitudes aceptadas y deberes; y los avisos de clase que sobran. */
class FriendsCheckService : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = CoroutineScope(Dispatchers.Default).launch {
            val ok = try { withTimeoutOrNull(120_000) { check() } == true } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
            android.util.Log.i("PianoPRO", "comprobación de avisos: ${if (ok) "hecha" else "sin conexión"}")
            jobFinished(params, false)   // si falla, la siguiente vuelta lo intenta otra vez
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean { work?.cancel(); return false }

    private suspend fun check(): Boolean {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return true
        if (!refresh()) return false
        val db = FirebaseDatabase.getInstance(Social.DB_URL).reference
        val inbox = db.child("inbox").child(uid).get().await().children.mapNotNull { c -> SharedSong.from(c) }
        // Hora de antes de preguntar: lo que se lea no sirve para juzgar un aviso que salga mientras tanto
        val friendsAt = System.currentTimeMillis()
        val friends = db.child("friends").child(uid).get().await().children.mapNotNull { c ->
            Friend(c.key ?: return@mapNotNull null, c.child("name").getValue(String::class.java) ?: "",
                c.child("email").getValue(String::class.java) ?: "", c.child("state").getValue(String::class.java) ?: "")
        }
        Notifier.songs(applicationContext, inbox)
        Notifier.requests(applicationContext, friends)
        Notifier.accepted(applicationContext, friends)
        // Clase: aparte, para que un fallo aquí no quite los demás avisos
        val students = HashMap<String, ClassNotices.Read<String?>>()
        var state = ClassNotices.State(ClassNotices.Read(friendsAt, friends.associate { it.uid to it.state }))
        runCatching {
            val names = friends.filter { it.isFriend }.associate { it.uid to it.name }
            fun link(c: com.google.firebase.database.DataSnapshot, id: String) = names[id]?.let {
                ClassLink(id, it, c.child("state").getValue(String::class.java) == Classroom.ACTIVE, c.child("at").getValue(Long::class.java) ?: 0L) }
            val teachersAt = System.currentTimeMillis()
            val teachers = db.child("teaching").child(uid).get().await()
            state = state.copy(teachers = ClassNotices.Read(teachersAt, Classroom.statesOf(teachers)))
            Notifier.teacherRequests(applicationContext, teachers.children.mapNotNull { c -> c.key?.let { link(c, it) } })
            val homeworkAt = System.currentTimeMillis()
            val homework = db.child("homework").child(uid).get().await()
            state = state.copy(homework = ClassNotices.Read(homeworkAt, Classroom.tasksOf(homework)))
            Notifier.homework(applicationContext, Classroom.homeworkOf(homework).filter { it.teacher in names }, names)
            Notifier.studentsAccepted(applicationContext, names.keys.mapNotNull { f ->
                val at = System.currentTimeMillis()
                val s = db.child("teaching").child(f).child(uid).get().await()
                students[f] = ClassNotices.Read(at, Classroom.stateOf(s))
                s.takeIf { it.exists() }?.let { link(it, f) } })
            for ((f, r) in students) if (r.value == Classroom.ACTIVE) runCatching { StudentNews.check(applicationContext, db, f, names[f] ?: "Tu alumno") }
        }
        // Lo que no se haya podido leer queda sin saberse, y sus avisos se quedan. Sin conexión, Firebase contesta de memoria: tampoco vale
        if (FirebaseAuth.getInstance().currentUser?.uid == uid && connected(5_000))
            Notifier.retireClass(applicationContext, uid, state.copy(students = students))
        return true
    }

    /**
     * Con el proceso vivo en segundo plano, Firebase contesta con lo que tenía en memoria y no con lo del servidor.
     * Se abre otra conexión: al volver, sus escuchas traen lo nuevo. Con la app delante o tocando con alguien no se toca.
     */
    private suspend fun refresh(): Boolean {
        val app = applicationContext as PianoProApp
        if (Notifier.appVisible || app.playingLive) return true
        val db = FirebaseDatabase.getInstance(Social.DB_URL)
        db.goOffline(); db.goOnline()
        if (!connected(45_000)) return false
        delay(4_000)   // lo que tardan en llegar las escuchas ya abiertas
        return true
    }

    /** Espera a estar conectado con el servidor, como mucho [ms]. */
    private suspend fun connected(ms: Long): Boolean {
        val db = FirebaseDatabase.getInstance(Social.DB_URL)
        return withTimeoutOrNull(ms) {
            callbackFlow {
                val ref = db.getReference(".info/connected")
                val l = object : ValueEventListener {
                    override fun onDataChange(s: DataSnapshot) { trySend(s.getValue(Boolean::class.java) == true) }
                    override fun onCancelled(e: DatabaseError) { close(e.toException()) }
                }
                ref.addValueEventListener(l)
                awaitClose { ref.removeEventListener(l) }
            }.first { it }
        } ?: false
    }
}
