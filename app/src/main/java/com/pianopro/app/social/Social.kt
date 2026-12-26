package com.pianopro.app.social

import android.content.Context
import android.util.Base64
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.pianopro.core.teaching.ClassNotices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

/** Una persona de tu lista de amigos (o con una solicitud pendiente). */
data class Friend(val uid: String, val name: String, val email: String, val state: String, val online: Boolean = false) {
    val isFriend get() = state == STATE_FRIENDS
    val sentByMe get() = state == STATE_SENT
    val pendingForMe get() = state == STATE_RECEIVED
    companion object { const val STATE_SENT = "sent"; const val STATE_RECEIVED = "received"; const val STATE_FRIENDS = "friends" }
}

/** Canción que te ha enviado un amigo y aún no has guardado. */
data class SharedSong(
    val id: String, val fromUid: String, val fromName: String, val title: String, val fileName: String, val atMs: Long,
    /** "song" o "playlist" (el aviso de una playlist compartida: sus canciones llegan aparte con el mismo [group]). */
    val kind: String = "song",
    /** Playlist a la que pertenece la canción (o la propia playlist), null si es una canción suelta. */
    val group: String? = null,
    /** Posición de la canción en la playlist. */
    val pos: Int = 0,
    /** En el aviso de playlist: cuántas canciones trae. */
    val count: Int = 0,
) {
    val isPlaylist get() = kind == "playlist"

    companion object {
        fun from(c: com.google.firebase.database.DataSnapshot): SharedSong? {
            fun s(k: String) = c.child(k).getValue(String::class.java) ?: ""
            fun n(k: String) = c.child(k).getValue(Long::class.java) ?: 0L
            return SharedSong(c.key ?: return null, s("from"), s("fromName"), s("title"), s("fileName"), n("at"),
                s("kind").ifEmpty { "song" }, c.child("group").getValue(String::class.java), n("pos").toInt(), n("count").toInt())
        }
    }
}

/**
 * Modos de tocar a distancia, vistos desde quien invita:
 * - LISTEN: yo escucho lo que toca el otro (suena en su piano y en el mío).
 * - SHOW: el otro escucha lo que toco yo.
 * - DUO: piano a 4 manos / 2 pianos: lo de los dos suena en los dos.
 */
enum class LiveMode(val id: String) {
    LISTEN("listen"), SHOW("show"), DUO("duo");
    /** ¿Manda sus notas esta persona? [inviter] = la que creó la sesión. */
    fun sends(inviter: Boolean) = when (this) { DUO -> true; LISTEN -> !inviter; SHOW -> inviter }
    fun receives(inviter: Boolean) = when (this) { DUO -> true; LISTEN -> inviter; SHOW -> !inviter }
    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } }
}

/** Invitación a tocar que te llega de un amigo. */
data class LiveInvite(val session: String, val fromUid: String, val fromName: String, val mode: LiveMode, val atMs: Long, val call: CallKind = CallKind.NONE)

/** Llamada durante la sesión: ninguna, solo voz o vídeo. */
enum class CallKind(val id: String, val label: String) {
    NONE("none", "Sin llamada"), AUDIO("audio", "Con voz"), VIDEO("video", "Con vídeo");
    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } ?: NONE }
}

/**
 * Cuenta de Google, amigos, canciones compartidas e invitaciones, guardado en Firebase (Realtime Database).
 *
 * Estructura en la base de datos (las reglas de seguridad están en database.rules.json):
 *   users/{uid}             nombre, online, última visita (el correo no se guarda aquí: solo lo ven tus amigos)
 *   emails/{email}          uid (para buscar a alguien por su Gmail; los puntos van como comas)
 *   friends/{uid}/{otro}    state = sent | received | friends, name, email
 *   inbox/{uid}/{id}        canción que te envía un amigo (fichero en base64)
 *   invites/{uid}/{sesión}  invitación a tocar
 *   teaching, progress, homework   modo profesor (ver Classroom)
 *   sessions/{sesión}       a (invita), b, mode, state, cand/{uid} (direcciones), relay/{uid} (notas por el servidor)
 */
class Social(private val ctx: Context) {
    private val auth = FirebaseAuth.getInstance()
    private val db: DatabaseReference = FirebaseDatabase.getInstance(DB_URL).reference

    data class Me(val uid: String, val name: String, val email: String)

    private val _me = MutableStateFlow<Me?>(null)
    val me: StateFlow<Me?> = _me
    private val _friends = MutableStateFlow<List<Friend>>(emptyList())
    val friends: StateFlow<List<Friend>> = _friends
    private val _friendStates = MutableStateFlow<ClassNotices.Read<Map<String, String>>?>(null)
    /** Estado de cada amistad tal como llegó del servidor; null mientras no ha llegado ([friends] vacío no distingue «aún no» de «ninguno»). */
    val friendStates: StateFlow<ClassNotices.Read<Map<String, String>>?> = _friendStates
    private val _inbox = MutableStateFlow<List<SharedSong>>(emptyList())
    val inbox: StateFlow<List<SharedSong>> = _inbox
    private val _invites = MutableStateFlow<List<LiveInvite>>(emptyList())
    val invites: StateFlow<List<LiveInvite>> = _invites

    private val online = HashMap<String, Boolean>()
    private val friendRaw = LinkedHashMap<String, Friend>()
    private val watching = ArrayList<Pair<DatabaseReference, Any>>()

    init { Notifier.oldAccount(ctx); auth.currentUser?.let { onSignedIn(it.uid, it.displayName, it.email) } }

    // ------------------------------------------------------------------ cuenta
    /** Abre el selector de cuentas de Google del móvil. [activity] debe ser la actividad (Credential Manager lo necesita). */
    suspend fun signIn(activity: Context) {
        val clientId = ctx.getString(ctx.resources.getIdentifier("default_web_client_id", "string", ctx.packageName))
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val res = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
        val c = res.credential
        require(c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Tipo de cuenta no admitido" }
        val token = GoogleIdTokenCredential.createFrom(c.data).idToken
        val user = auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await().user ?: error("No se pudo iniciar sesión")
        onSignedIn(user.uid, user.displayName, user.email)
    }

    fun signOut() {
        _me.value?.let { db.child("users").child(it.uid).child("online").setValue(false) }
        stopWatching(); auth.signOut(); _me.value = null
        Notifier.unschedule(ctx)
        _friends.value = emptyList(); _friendStates.value = null; _inbox.value = emptyList(); _invites.value = emptyList()
    }

    private fun onSignedIn(uid: String, name: String?, email: String?) {
        val mail = (email ?: "").lowercase()
        _friendStates.value = null
        val me = Me(uid, name?.takeIf { it.isNotBlank() } ?: mail.substringBefore('@'), mail)
        _me.value = me
        db.child("users").child(uid).updateChildren(mapOf("name" to me.name, "email" to null, "seen" to ServerValue.TIMESTAMP))
        if (mail.isNotEmpty()) db.child("emails").child(emailKey(mail)).setValue(uid)
        // Conectado / desconectado (Firebase lo pone a false solo si se pierde la conexión)
        val presence = db.child("users").child(uid).child("online")
        watch(FirebaseDatabase.getInstance(DB_URL).getReference(".info/connected"), value { s ->
            if (s.getValue(Boolean::class.java) == true) { presence.onDisconnect().setValue(false); presence.setValue(true) }
        })
        watch(db.child("friends").child(uid), value { s ->
            val seen = HashSet<String>()
            for (c in s.children) {
                val fid = c.key ?: continue; seen += fid
                // Si está conectado solo se puede leer (y solo interesa) cuando ya sois amigos
                val isNew = c.str("state") == Friend.STATE_FRIENDS && friendRaw[fid]?.isFriend != true
                friendRaw[fid] = Friend(fid, c.str("name"), c.str("email"), c.str("state"))
                if (isNew) watch(db.child("users").child(fid).child("online"), value { o -> online[fid] = o.getValue(Boolean::class.java) == true; publishFriends() })
            }
            friendRaw.keys.retainAll(seen)
            publishFriends()
            _friendStates.value = ClassNotices.Read(System.currentTimeMillis(), friendRaw.mapValues { it.value.state })
            val list = friendRaw.values.toList()
            Notifier.sent(ctx, list); Notifier.requests(ctx, list); Notifier.accepted(ctx, list)
        })
        watch(db.child("inbox").child(uid), value { s ->
            _inbox.value = s.children.mapNotNull { c -> SharedSong.from(c) }.sortedByDescending { it.atMs }
            Notifier.songs(ctx, _inbox.value)
        })
        watch(db.child("invites").child(uid), value { s ->
            val now = System.currentTimeMillis()
            _invites.value = s.children.mapNotNull { c ->
                val m = LiveMode.of(c.str("mode")) ?: return@mapNotNull null
                LiveInvite(c.key ?: return@mapNotNull null, c.str("from"), c.str("fromName"), m, c.long("at"), CallKind.of(c.str("call")))
            }.filter { now - it.atMs < 10 * 60_000 }     // las invitaciones de hace más de 10 minutos ya no valen
            Notifier.invites(ctx, _invites.value)
        })
        Notifier.schedule(ctx)
    }

    private fun publishFriends() {
        _friends.value = friendRaw.values.map { it.copy(online = online[it.uid] == true) }
            .sortedWith(compareBy<Friend>({ !it.pendingForMe }, { !it.isFriend }, { !it.online }, { it.name.lowercase() }))
    }

    // ------------------------------------------------------------------ amigos
    /** Envía una solicitud de amistad a quien use PianoPRO con ese Gmail. Devuelve un mensaje para mostrar. */
    suspend fun addFriend(emailRaw: String): String {
        val me = _me.value ?: return "Inicia sesión primero."
        val email = emailRaw.trim().lowercase()
        if (!email.contains('@')) return "Escribe su correo completo (por ejemplo, nombre@gmail.com)."
        if (email == me.email) return "Ese es tu propio correo."
        val uid = db.child("emails").child(emailKey(email)).get().await().getValue(String::class.java)
            ?: return "Nadie ha entrado todavía en PianoPRO con $email. Pídele que abra Amigos e inicie sesión con esa cuenta."
        friendRaw[uid]?.let { if (it.isFriend) return "Ya sois amigos." }
        if (friendRaw[uid]?.pendingForMe == true) { accept(uid); return "Ya teníais una solicitud: ahora sois amigos." }
        val name = db.child("users").child(uid).child("name").get().await().getValue(String::class.java) ?: email.substringBefore('@')
        db.updateChildren(mapOf(
            "friends/${me.uid}/$uid" to mapOf("state" to Friend.STATE_SENT, "name" to name, "email" to email),
            "friends/$uid/${me.uid}" to mapOf("state" to Friend.STATE_RECEIVED, "name" to me.name, "email" to me.email),
        )).await()
        return "Solicitud enviada a $name. Cuando la acepte, aparecerá en tu lista."
    }

    suspend fun accept(uid: String) {
        val me = _me.value ?: return
        db.updateChildren(mapOf(
            "friends/${me.uid}/$uid/state" to Friend.STATE_FRIENDS,
            "friends/$uid/${me.uid}/state" to Friend.STATE_FRIENDS,
        )).await()
    }

    /** Rechazar una solicitud, cancelarla o dejar de ser amigos. */
    suspend fun remove(uid: String) {
        val me = _me.value ?: return
        // Con la amistad se acaba también la clase, en los dos sentidos: si volvéis a ser amigos, el permiso se da de nuevo
        for (path in listOf("homework/${me.uid}/$uid", "homework/$uid/${me.uid}", "teaching/${me.uid}/$uid", "teaching/$uid/${me.uid}"))
            runCatching { db.child(path).removeValue().await() }
        db.updateChildren(mapOf("friends/${me.uid}/$uid" to null, "friends/$uid/${me.uid}" to null)).await()
    }

    // ------------------------------------------------------------------ canciones
    suspend fun sendSong(toUid: String, title: String, fileName: String, bytes: ByteArray): String {
        val me = _me.value ?: error("Inicia sesión primero.")
        require(bytes.size <= MAX_SONG_BYTES) { "La canción es demasiado grande para enviarla (máximo ${MAX_SONG_BYTES / 1024} KB)." }
        val ref = db.child("inbox").child(toUid).push()
        ref.setValue(mapOf(
            "from" to me.uid, "fromName" to me.name, "title" to title, "fileName" to fileName,
            "data" to Base64.encodeToString(bytes, Base64.NO_WRAP), "at" to ServerValue.TIMESTAMP,
        )).await()
        return ref.key!!
    }

    /**
     * Comparte una playlist: primero sus canciones (cada una con su posición) y al final el aviso de la playlist,
     * para que al otro le aparezca cuando ya ha llegado todo. [songs] = (título, nombre de fichero, contenido).
     */
    suspend fun sendPlaylist(toUid: String, name: String, songs: List<Triple<String, String, ByteArray>>) {
        val me = _me.value ?: error("Inicia sesión primero.")
        require(songs.isNotEmpty()) { "La playlist está vacía." }
        songs.firstOrNull { it.third.size > MAX_SONG_BYTES }?.let { error("«${it.first}» es demasiado grande para enviarla (máximo ${MAX_SONG_BYTES / 1024} KB).") }
        val inbox = db.child("inbox").child(toUid)
        val group = inbox.push().key!!
        songs.forEachIndexed { i, (title, fileName, bytes) ->
            inbox.push().setValue(mapOf(
                "from" to me.uid, "fromName" to me.name, "title" to title, "fileName" to fileName,
                "data" to Base64.encodeToString(bytes, Base64.NO_WRAP), "at" to ServerValue.TIMESTAMP,
                "group" to group, "pos" to i,
            )).await()
        }
        inbox.child(group).setValue(mapOf(
            "from" to me.uid, "fromName" to me.name, "title" to name, "fileName" to "", "data" to "",
            "kind" to "playlist", "group" to group, "count" to songs.size, "at" to ServerValue.TIMESTAMP,
        )).await()
    }

    /** Una canción de la bandeja por su envío (la que acompaña a unos deberes), o null si ya se guardó o se descartó. */
    fun shared(id: String): SharedSong? = _inbox.value.firstOrNull { it.id == id }

    /** Descarga una canción recibida y la quita de la bandeja. */
    suspend fun takeSong(s: SharedSong): ByteArray {
        val me = _me.value ?: error("Inicia sesión primero.")
        val ref = db.child("inbox").child(me.uid).child(s.id)
        val data = ref.child("data").get().await().getValue(String::class.java) ?: error("La canción ya no está.")
        ref.removeValue()
        return Base64.decode(data, Base64.DEFAULT)
    }

    suspend fun discardSong(s: SharedSong) { _me.value?.let { db.child("inbox").child(it.uid).child(s.id).removeValue().await() } }

    // ------------------------------------------------------------------ sesiones en directo
    /** Crea una sesión con [friendUid] y le manda la invitación. Devuelve el id de la sesión. */
    suspend fun invite(friendUid: String, mode: LiveMode, call: CallKind = CallKind.NONE): String {
        val me = _me.value ?: error("Inicia sesión primero.")
        val ref = db.child("sessions").push()
        val sid = ref.key!!
        ref.setValue(mapOf("a" to me.uid, "b" to friendUid, "mode" to mode.id, "call" to call.id, "state" to "invited", "at" to ServerValue.TIMESTAMP)).await()
        db.child("invites").child(friendUid).child(sid).setValue(mapOf("from" to me.uid, "fromName" to me.name, "mode" to mode.id, "call" to call.id, "at" to ServerValue.TIMESTAMP)).await()
        return sid
    }

    suspend fun dismissInvite(i: LiveInvite, accepted: Boolean) {
        val me = _me.value ?: return
        db.child("invites").child(me.uid).child(i.session).removeValue()
        Notifier.cancelInvite(ctx, i.session)
        if (!accepted) db.child("sessions").child(i.session).child("state").setValue("declined").await()
    }

    fun sessionRef(sid: String): DatabaseReference = db.child("sessions").child(sid)

    // ------------------------------------------------------------------ utilidades
    private fun watch(ref: DatabaseReference, l: ValueEventListener) { ref.addValueEventListener(l); watching += ref to l }
    private fun stopWatching() {
        watching.forEach { (r, l) -> when (l) { is ValueEventListener -> r.removeEventListener(l); is ChildEventListener -> r.removeEventListener(l) } }
        watching.clear(); friendRaw.clear(); online.clear()
    }

    companion object {
        const val DB_URL = "https://pianopro-de402-default-rtdb.europe-west1.firebasedatabase.app"
        const val MAX_SONG_BYTES = 700 * 1024
        fun emailKey(email: String) = email.trim().lowercase().replace('.', ',')

        fun value(f: (DataSnapshot) -> Unit) = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { runCatching { f(s) } }
            override fun onCancelled(e: DatabaseError) {}
        }
        fun DataSnapshot.str(k: String) = child(k).getValue(String::class.java) ?: ""
        fun DataSnapshot.long(k: String) = child(k).getValue(Long::class.java) ?: 0L
    }
}
