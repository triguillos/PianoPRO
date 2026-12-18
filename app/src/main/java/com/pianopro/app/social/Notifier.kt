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
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.pianopro.app.MainActivity
import com.pianopro.app.R
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Notificaciones de Amigos: canción recibida, solicitud de amistad e invitación a tocar.
 * Con la app abierta o en segundo plano llegan al momento (escucha de Firebase); con la app cerrada,
 * una comprobación periódica de Android (cada ~15 minutos) avisa de canciones y solicitudes.
 */
object Notifier {
    private const val CHANNEL = "amigos"
    private const val PREFS = "notificaciones-amigos"
    const val EXTRA_OPEN = "abrir"
    const val OPEN_FRIENDS = "amigos"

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

    fun cancelInvite(ctx: Context, session: String) = NotificationManagerCompat.from(ctx).cancel("invitacion:$session", 1)

    private inline fun once(ctx: Context, key: String, show: () -> Unit) {
        val p = prefs(ctx)
        if (p.getBoolean(key, false)) return
        p.edit().putBoolean(key, true).apply()
        show()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun notify(ctx: Context, tag: String, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(ctx)
        val open = Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN, OPEN_FRIENDS)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, tag.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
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
            ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<FriendsCheckWorker>(15, TimeUnit.MINUTES).build())
    }

    fun unschedule(ctx: Context) { WorkManager.getInstance(ctx).cancelUniqueWork("amigos") }
}

/** Comprobación en segundo plano: canciones nuevas, solicitudes y solicitudes aceptadas. */
class FriendsCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.success()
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
            Result.success()
        }.getOrElse { Result.retry() }
    }
}
