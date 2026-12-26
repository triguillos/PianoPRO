package com.pianopro.app.social

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.pianopro.app.MainActivity
import com.pianopro.app.PianoProApp
import com.pianopro.app.R
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Notificaciones de Amigos: canción recibida, solicitud de amistad e invitación a tocar.
 * Con la app abierta llegan al momento (escucha de Firebase). En segundo plano Android le corta internet, así que ahí,
 * y con la app cerrada, avisa una comprobación periódica (cada ~15 minutos) que sí tiene conexión.
 */
object Notifier {
    private const val CHANNEL = "amigos"
    private const val PREFS = "notificaciones-amigos"
    const val EXTRA_OPEN = "abrir"
    const val OPEN_FRIENDS = "amigos"
    const val OPEN_CLASS = "clase"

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
        once(ctx, "clase-pide:${it.uid}:${it.at}") { notify(ctx, "clase-pide:${it.uid}", "${it.name} quiere ser tu profesor", "Podría ver tu progreso y mandarte deberes. Tú decides.", OPEN_CLASS) }
    }

    fun studentsAccepted(ctx: Context, list: List<ClassLink>) = list.filter { it.active }.forEach {
        once(ctx, "clase-permite:${it.uid}:${it.at}") { notify(ctx, "clase-permite:${it.uid}", "${it.name} ya es tu alumno o alumna", "Ya puedes ver su progreso y mandarle deberes.", OPEN_CLASS) }
    }

    fun homework(ctx: Context, list: List<com.pianopro.core.teaching.Homework>, names: Map<String, String>) = list.filter { !it.done }.forEach {
        once(ctx, "deberes:${it.id}") { notify(ctx, "deberes:${it.id}", "Deberes de ${names[it.teacher] ?: "tu profesor"}", it.task.title, OPEN_CLASS) }
    }

    fun cancelInvite(ctx: Context, session: String) = NotificationManagerCompat.from(ctx).cancel("invitacion:$session", 1)

    private inline fun once(ctx: Context, key: String, show: () -> Unit) {
        val p = prefs(ctx)
        if (p.getBoolean(key, false)) return
        p.edit().putBoolean(key, true).apply()
        show()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun notify(ctx: Context, tag: String, title: String, text: String, open: String = OPEN_FRIENDS) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(ctx)
        val intent = Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN, open)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, tag.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (tag.startsWith("invitacion")) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_SOCIAL)
            .setContentIntent(pi).setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(tag, 1, n) }
    }

    /** Programa la comprobación periódica (para cuando la app está cerrada). */
    fun schedule(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("amigos",
            // UPDATE: que quien ya la tenía programada reciba también la condición de red (sin reiniciar la cuenta)
            ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<FriendsCheckWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    fun unschedule(ctx: Context) { WorkManager.getInstance(ctx).cancelUniqueWork("amigos") }
}

/** Comprobación en segundo plano: canciones nuevas, solicitudes, solicitudes aceptadas y deberes. */
class FriendsCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.success()
        if (!refresh()) return Result.retry()
        return runCatching {
            val db = FirebaseDatabase.getInstance(Social.DB_URL).reference
            val inbox = db.child("inbox").child(uid).get().await().children.mapNotNull { c -> SharedSong.from(c) }
            val friends = db.child("friends").child(uid).get().await().children.mapNotNull { c ->
                Friend(c.key ?: return@mapNotNull null, c.child("name").getValue(String::class.java) ?: "",
                    c.child("email").getValue(String::class.java) ?: "", c.child("state").getValue(String::class.java) ?: "")
            }
            Notifier.songs(applicationContext, inbox)
            Notifier.requests(applicationContext, friends)
            Notifier.accepted(applicationContext, friends)
            // Clase: aparte, para que un fallo aquí no quite los demás avisos
            runCatching {
                val names = friends.filter { it.isFriend }.associate { it.uid to it.name }
                fun link(c: com.google.firebase.database.DataSnapshot, id: String) = names[id]?.let {
                    ClassLink(id, it, c.child("state").getValue(String::class.java) == Classroom.ACTIVE, c.child("at").getValue(Long::class.java) ?: 0L) }
                Notifier.teacherRequests(applicationContext, db.child("teaching").child(uid).get().await().children.mapNotNull { c -> c.key?.let { link(c, it) } })
                Notifier.homework(applicationContext, Classroom.homeworkOf(db.child("homework").child(uid).get().await()).filter { it.teacher in names }, names)
                Notifier.studentsAccepted(applicationContext, names.keys.mapNotNull { f ->
                    db.child("teaching").child(f).child(uid).get().await().takeIf { it.exists() }?.let { link(it, f) } })
            }
            Result.success()
        }.getOrElse { Result.retry() }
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
        val connected = withTimeoutOrNull(30_000) {
            callbackFlow {
                val ref = db.getReference(".info/connected")
                val l = object : ValueEventListener {
                    override fun onDataChange(s: DataSnapshot) { trySend(s.getValue(Boolean::class.java) == true) }
                    override fun onCancelled(e: DatabaseError) { close(e.toException()) }
                }
                ref.addValueEventListener(l)
                awaitClose { ref.removeEventListener(l) }
            }.first { it }
        } ?: return false
        delay(4_000)   // lo que tardan en llegar las escuchas ya abiertas
        return connected
    }
}
