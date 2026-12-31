package com.pianopro.core.sync

import com.pianopro.core.away.AwayCard
import com.pianopro.core.away.AwayDay
import com.pianopro.core.away.AwayState
import com.pianopro.core.concert.Recital
import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.practice.Known
import com.pianopro.core.practice.Tramos
import com.pianopro.core.progress.AppData
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.FunPiece
import com.pianopro.core.progress.LevelRef
import com.pianopro.core.progress.PlacementTest
import com.pianopro.core.progress.Postponed
import com.pianopro.core.progress.PracticeEntry
import com.pianopro.core.progress.RecitalTake
import com.pianopro.core.progress.ReviewDay
import com.pianopro.core.progress.StudyNote
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.teaching.HomeworkLog
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Qué se comparte. La clave de cada dato es «código, usuario, identificador», separados por tabuladores; sin usuario, es de todo el
 * dispositivo. [forever] = nunca se borra. [joins] = si se cambia en dos dispositivos a la vez se pueden juntar los dos cambios; en los
 * demás vale el último.
 */
enum class SyncKind(val code: String, val forever: Boolean = false, val joins: Boolean = false) {
    // Del usuario
    NAME("name"), CREATED("created"), LEVEL("level"), HAND("hand"),
    HISTORY("h", forever = true), PRACTICE("p", forever = true), POSTPONED("pp", forever = true),
    /** Estudios a medida: no se borran, se apuntan como quitados. */
    STUDY("es", forever = true),
    /** Días de las unidades de repaso. */
    REVIEW("rv", forever = true),
    CHOICE("c"), SONG("f"), PLACEMENT("pt"), PLACED("pu"), RESTING("rs"),
    RECITAL_TAKE("rt"), STAR("st"),
    /** Fichero de una grabación: existe o se ha borrado (al hacer limpieza). */
    TAKE_FILE("k"),
    TUTOR_MARK("tm"), TUTOR_PASSED("td"), TUTOR_TEXT("tx", joins = true), TRAMOS("tr", joins = true),
    LAST_ACTIVITY("la"), CLASS_SEEN("cv"), PLAYLIST("pl", joins = true), LAST_SONG("ls"), PINNED("pn"), RECITAL("rc", joins = true),
    WEAKNESS("wk"), AWAY_CARD("ac"), AWAY_DAY("ad", joins = true), AWAY_PACE("ap"), REHEARSED("ge"),
    /** Estrellas de cada pantalla de los juegos: vale la mejor. */
    GAME_STARS("jg", joins = true),
    // Del dispositivo: la app no los guarda por usuario
    GUIDED("g"), GUIDED_SPEED("gv"), ARRANGEMENT("ar"), FINGER("fg"), TROUBLE("tb"),
    HOMEWORK("hw", joins = true), CLASS_USER("cs"), CLASS_TAKES("ct");

    /** Junta dos cambios hechos sin conocerse. [new] es el más reciente. */
    internal fun join(old: String, new: String): String = when (this) {
        PRACTICE -> if ((old.substringBefore('|').toIntOrNull() ?: 0) > (new.substringBefore('|').toIntOrNull() ?: 0)) old else new
        STUDY -> SyncState.json.run { encodeToString(StudyNote.serializer(), decodeFromString(StudyNote.serializer(), old).join(decodeFromString(StudyNote.serializer(), new))) }
        GAME_STARS -> maxOf(old.toIntOrNull() ?: 0, new.toIntOrNull() ?: 0).toString()
        REVIEW -> SyncState.json.run { encodeToString(ReviewDay.serializer(), ReviewDay.join(decodeFromString(ReviewDay.serializer(), old), decodeFromString(ReviewDay.serializer(), new))) }
        TRAMOS -> SyncState.joinTramos(old, new)
        TUTOR_TEXT -> SyncState.joinKnown(old, new)
        PLAYLIST -> SyncState.joinPlaylist(old, new)
        RECITAL -> {
            val a = SyncState.json.decodeFromString(Recital.serializer(), old); val b = SyncState.json.decodeFromString(Recital.serializer(), new)
            SyncState.json.encodeToString(Recital.serializer(), b.add(a.pieces).copy(concerts = (a.concerts + b.concerts).distinctBy { it.at }.sortedBy { it.at }.takeLast(Recital.MAX_CONCERTS)))
        }
        AWAY_DAY -> {
            val a = SyncState.json.decodeFromString(AwayDay.serializer(), old); val b = SyncState.json.decodeFromString(AwayDay.serializer(), new)
            SyncState.json.encodeToString(AwayDay.serializer(), AwayDay(maxOf(a.ok, b.ok), maxOf(a.ko, b.ko), maxOf(a.sessions, b.sessions)))
        }
        HOMEWORK -> {
            val a = SyncState.json.decodeFromString(HomeworkLog.serializer(), old); val b = SyncState.json.decodeFromString(HomeworkLog.serializer(), new)
            SyncState.json.encodeToString(HomeworkLog.serializer(), a.join(b))
        }
        else -> new
    }

    companion object {
        private val byCode = entries.associateBy { it.code }
        fun of(key: String): SyncKind? = byCode[key.substringBefore('\t')]
        /** El usuario al que pertenece, o "" si es de todo el dispositivo. */
        fun scope(key: String): String = key.split('\t', limit = 3).getOrElse(1) { "" }
        internal fun group(key: String): String = key.split('\t', limit = 3).take(2).joinToString("\t")
        fun id(key: String): String = key.split('\t', limit = 3).getOrElse(2) { "" }
    }
}

/**
 * Los datos de la app en un dispositivo, tal como los guarda: [prefs] = fichero de preferencias -> clave -> valor; [homework] = intentos
 * de los deberes por cuenta; [takeFiles] = grabaciones que están aquí; [noFile] = canciones (su id) cuyo fichero falta o no cabe.
 */
data class SyncState(
    val app: AppData,
    val prefs: Map<String, Map<String, Any?>> = emptyMap(),
    val homework: Map<String, List<HomeworkLog>> = emptyMap(),
    val takeFiles: Set<String> = emptySet(),
    val noFile: Set<String> = emptySet(),
) {
    private fun pref(file: String) = prefs[file].orEmpty()

    /** Cuándo se usó por última vez para estudiar: un usuario, o cualquiera ([uid] = ""). */
    fun lastUse(uid: String): Long = app.users.filter { uid.isEmpty() || it.id == uid }.maxOfOrNull { u ->
        maxOf(u.history.maxOfOrNull { it.timestamp } ?: 0, u.practice.maxOfOrNull { it.start + it.seconds * 1000L } ?: 0,
            (pref(AJUSTES)[LAST_ACTIVITY + u.id] as? String)?.substringBefore('#')?.toLongOrNull() ?: 0)
    } ?: 0

    /** Todo lo que se comparte, dato a dato. */
    fun snapshot(): Map<String, String> {
        val out = HashMap<String, String>()
        for (u in app.users) {
            fun put(k: SyncKind, id: String, v: String) { out[key(k, u.id, id)] = v }
            put(SyncKind.NAME, "", u.name); put(SyncKind.CREATED, "", u.createdAt.toString())
            u.manualLevel?.let { put(SyncKind.LEVEL, "", json.encodeToString(LevelRef.serializer(), it)) }
            u.hands?.let { put(SyncKind.HAND, "", json.encodeToString(HandProfile.serializer(), it)) }
            for (r in u.history) put(SyncKind.HISTORY, "${r.itemId}\t${r.pieceId}\t${r.timestamp}", json.encodeToString(EvalRecord.serializer(), r))
            for (p in u.practice) put(SyncKind.PRACTICE, "${p.pieceId}\t${p.start}", "${p.seconds}|${p.device ?: ""}")
            for (p in u.postponed) put(SyncKind.POSTPONED, p.id, json.encodeToString(Postponed.serializer(), p))
            for (s in u.studies) put(SyncKind.STUDY, s.id, json.encodeToString(StudyNote.serializer(), s))
            for (r in u.reviews) put(SyncKind.REVIEW, r.id, json.encodeToString(ReviewDay.serializer(), r))
            for ((k, v) in u.choices) put(SyncKind.CHOICE, k, json.encodeToString(LIST, v))
            for (f in u.funPieces) if (f.id !in noFile) put(SyncKind.SONG, f.id, json.encodeToString(FunPiece.serializer(), f.copy(pdfUri = null, dataBase64 = null)))
            for ((k, v) in u.placement) put(SyncKind.PLACEMENT, k, json.encodeToString(PlacementTest.serializer(), v))
            for ((k, v) in u.placedUnits) put(SyncKind.PLACED, k, v.toString())
            for ((k, v) in u.resting) put(SyncKind.RESTING, k, v.toString())
            for (t in u.recitalTakes) put(SyncKind.RECITAL_TAKE, t.grabacion, json.encodeToString(RecitalTake.serializer(), t))
            for (s in u.starredTakes) put(SyncKind.STAR, s, "1")
            for (f in u.takeNames()) if (f in takeFiles) put(SyncKind.TAKE_FILE, f, "1")

            for ((k, v) in pref(TUTOR)) {
                if (!k.startsWith("${u.id}|")) continue
                val piece = k.removePrefix("${u.id}|").substringBeforeLast('|'); val field = k.substringAfterLast('|')
                when (field) {
                    "hechos" -> set(v).forEach { put(SyncKind.TUTOR_MARK, "$piece\t$it", "1") }
                    "pasados" -> set(v).forEach { put(SyncKind.TUTOR_PASSED, "$piece\t$it", "1") }
                    "fallos", "paso", "sabe" -> (v as? String)?.let { put(SyncKind.TUTOR_TEXT, "$piece\t$field", it) }
                    "tramos" -> (v as? String)?.let { put(SyncKind.TRAMOS, piece, it + "\n" + (pref(TUTOR)["${u.id}|$piece|quedan"] as? String).orEmpty()) }
                }
            }
            val a = pref(AJUSTES)
            (a[LAST_ACTIVITY + u.id] as? String)?.let { put(SyncKind.LAST_ACTIVITY, "", it) }
            set(a[CLASS_SEEN + u.id]).forEach { put(SyncKind.CLASS_SEEN, it, "1") }
            for ((id, v) in playlists(a[PLAYLISTS + u.id])) put(SyncKind.PLAYLIST, id, v)
            (a[LAST_SONG + u.id] as? String)?.let { put(SyncKind.LAST_SONG, "", it) }
            (a[PINNED + u.id] as? String)?.let { put(SyncKind.PINNED, "", it) }
            for (r in recitals(a[RECITALS + u.id])) put(SyncKind.RECITAL, r.id, json.encodeToString(Recital.serializer(), r))
            (pref(WEAKNESS)[u.id] as? String)?.let { put(SyncKind.WEAKNESS, "", it) }
            (pref(AWAY)["estado_${u.id}"] as? String)?.let { AwayState.decode(it) }?.let { s ->
                for ((k, c) in s.cards) put(SyncKind.AWAY_CARD, k, json.encodeToString(AwayCard.serializer(), c))
                for ((d, n) in s.days) put(SyncKind.AWAY_DAY, d.toString(), json.encodeToString(AwayDay.serializer(), n))
                put(SyncKind.AWAY_PACE, "", s.paceMs.toString())
            }
            for ((k, v) in pref(GAMES)) if (k.endsWith("_${u.id}")) for ((n, s) in pairs(v, ';', '=')) put(SyncKind.GAME_STARS, "${k.removeSuffix("_${u.id}")}\t$n", s)
            for ((k, v) in pref(GUIDED)) if (k.endsWith(".ensayada.${u.id}") && v == true) put(SyncKind.REHEARSED, k.removeSuffix(".ensayada.${u.id}"), "1")
        }
        fun put(k: SyncKind, id: String, v: String) { out[key(k, "", id)] = v }
        val g = pref(GUIDED)
        for ((k, v) in g) {
            if (v !is String) continue
            // El estado del ensayo de una obra lleva al lado el tempo al que se guardó
            (g["$k.tempo"] as? Float)?.let { put(SyncKind.GUIDED, k, json.encodeToString(Guided.serializer(), Guided(v, it, g["$k.dia"] as? String, g["$k.calculo2"] == true))) }
            if (k.endsWith(".velocidad") && g[k.removeSuffix(".velocidad") + ".ajuste2"] == true) put(SyncKind.GUIDED_SPEED, k.removeSuffix(".velocidad"), v)
        }
        for ((k, v) in pref(ARRANGEMENTS)) if (v is String) put(SyncKind.ARRANGEMENT, k, v)
        for ((k, v) in pref(FINGERS)) for ((n, f) in pairs(v, ';', '=')) put(SyncKind.FINGER, "$k\t$n", f)
        for ((k, v) in pref(TROUBLE)) for ((b, n) in pairs(v, ',', ':')) put(SyncKind.TROUBLE, "$k\t$b", n)
        for ((account, l) in homework) for (h in l) put(SyncKind.HOMEWORK, "$account\t${h.id}", json.encodeToString(HomeworkLog.serializer(), h))
        for ((k, v) in pref(CLASS)) when {
            k.startsWith("usuario_") && v is String && app.users.any { it.id == v } -> put(SyncKind.CLASS_USER, k.removePrefix("usuario_"), v)
            k.startsWith("tomas_") && v is Boolean -> put(SyncKind.CLASS_TAKES, k.removePrefix("tomas_"), v.toString())
        }
        return out
    }

    /** Cómo queda todo al aplicar [changes] (ver [Sync.changes]). Un dato que no se entienda se salta y no estropea el resto. */
    fun apply(changes: Map<String, String?>): SyncState {
        val byUser = changes.toSortedMap().entries.groupBy { SyncKind.scope(it.key) }
        val p = prefs.mapValues { HashMap(it.value) }.toMutableMap()
        fun file(n: String) = p.getOrPut(n) { HashMap() }
        fun text(m: MutableMap<String, Any?>, k: String, v: String?) { if (v == null) m.remove(k) else m[k] = v }
        fun element(m: MutableMap<String, Any?>, k: String, e: String, on: Boolean) {
            val s = set(m[k]).let { if (on) it + e else it - e }
            if (s.isEmpty()) m.remove(k) else m[k] = s
        }
        fun entry(m: MutableMap<String, Any?>, k: String, sep: Char, eq: Char, id: String, v: String?) {
            val l = pairs(m[k], sep, eq).toMutableMap()
            if (v == null) l.remove(id) else l[id] = v
            if (l.isEmpty()) m.remove(k) else m[k] = l.entries.joinToString(sep.toString()) { "${it.key}$eq${it.value}" }
        }
        val users = app.users.map { u ->
            val mine = byUser[u.id] ?: return@map u
            val t = file(TUTOR); val a = file(AJUSTES)
            val away = (file(AWAY)["estado_${u.id}"] as? String)?.let { AwayState.decode(it) } ?: AwayState()
            val cards = HashMap(away.cards); val days = HashMap(away.days); var pace = away.paceMs; var awayTouched = false
            val lists = LinkedHashMap(playlists(a[PLAYLISTS + u.id])); var listsTouched = false
            val rec = LinkedHashMap(recitals(a[RECITALS + u.id]).associateBy { it.id }); var recTouched = false
            val b = UserEdit(u)
            for ((k, v) in mine) runCatching {
                val id = SyncKind.id(k)
                val piece = id.substringBefore('\t'); val rest = id.substringAfter('\t', "")
                when (SyncKind.of(k)) {
                    SyncKind.TUTOR_MARK -> element(t, "${u.id}|$piece|hechos", rest, v != null)
                    SyncKind.TUTOR_PASSED -> element(t, "${u.id}|$piece|pasados", rest, v != null)
                    SyncKind.TUTOR_TEXT -> text(t, "${u.id}|$piece|$rest", v)
                    SyncKind.TRAMOS -> {
                        text(t, "${u.id}|$id|tramos", v?.substringBefore('\n'))
                        text(t, "${u.id}|$id|quedan", v?.substringAfter('\n', "")?.ifEmpty { null })
                    }
                    SyncKind.LAST_ACTIVITY -> text(a, LAST_ACTIVITY + u.id, v)
                    SyncKind.CLASS_SEEN -> element(a, CLASS_SEEN + u.id, id, v != null)
                    SyncKind.PLAYLIST -> { listsTouched = true; if (v == null) lists.remove(id) else lists[id] = v }
                    SyncKind.LAST_SONG -> text(a, LAST_SONG + u.id, v)
                    SyncKind.PINNED -> text(a, PINNED + u.id, v)
                    SyncKind.RECITAL -> { if (v == null) rec.remove(id) else rec[id] = json.decodeFromString(Recital.serializer(), v); recTouched = true }
                    SyncKind.WEAKNESS -> text(file(WEAKNESS), u.id, v)
                    SyncKind.AWAY_CARD -> { if (v == null) cards.remove(id) else cards[id] = json.decodeFromString(AwayCard.serializer(), v); awayTouched = true }
                    SyncKind.AWAY_DAY -> { if (v == null) days.remove(id.toLong()) else days[id.toLong()] = json.decodeFromString(AwayDay.serializer(), v); awayTouched = true }
                    SyncKind.AWAY_PACE -> { pace = v?.toDouble() ?: AwayState.START_PACE; awayTouched = true }
                    SyncKind.GAME_STARS -> entry(file(GAMES), "${piece}_${u.id}", ';', '=', rest, v)
                    SyncKind.REHEARSED -> if (v == null) file(GUIDED).remove("$id.ensayada.${u.id}") else file(GUIDED)["$id.ensayada.${u.id}"] = true
                    else -> b.apply(SyncKind.of(k), id, v)
                }
            }
            if (awayTouched) file(AWAY)["estado_${u.id}"] = AwayState(cards, days, pace).encode()
            if (listsTouched) a[PLAYLISTS + u.id] = lists.values.joinToString(",", "[", "]")
            if (recTouched) a[RECITALS + u.id] = Recital.encode(rec.values.toList())
            b.build()
        }
        val hw = homework.mapValues { (_, l) -> LinkedHashMap(l.associateBy { it.id }) }.toMutableMap()
        for ((k, v) in byUser[""].orEmpty()) runCatching {
            val id = SyncKind.id(k); val first = id.substringBefore('\t'); val rest = id.substringAfter('\t', "")
            when (SyncKind.of(k)) {
                SyncKind.GUIDED -> file(GUIDED).let { g ->
                    val s = v?.let { json.decodeFromString(Guided.serializer(), it) }
                    if (s == null) { g.remove(id); g.remove("$id.tempo"); g.remove("$id.dia") }
                    else { g[id] = s.state; g["$id.tempo"] = s.tempo; text(g, "$id.dia", s.day); if (s.checked) g["$id.calculo2"] = true else g.remove("$id.calculo2") }
                }
                SyncKind.GUIDED_SPEED -> { text(file(GUIDED), "$id.velocidad", v); if (v != null) file(GUIDED)["$id.ajuste2"] = true }
                SyncKind.ARRANGEMENT -> text(file(ARRANGEMENTS), id, v)
                SyncKind.FINGER -> entry(file(FINGERS), first, ';', '=', rest, v)
                SyncKind.TROUBLE -> entry(file(TROUBLE), first, ',', ':', rest, v)
                SyncKind.HOMEWORK -> hw.getOrPut(first) { LinkedHashMap() }.let { m -> if (v == null) m.remove(rest) else m[rest] = json.decodeFromString(HomeworkLog.serializer(), v) }
                // Solo si ese usuario está aquí: si no, no habría nada que mandar
                SyncKind.CLASS_USER -> if (v == null || app.users.any { it.id == v }) text(file(CLASS), "usuario_$id", v)
                SyncKind.CLASS_TAKES -> if (v == null) file(CLASS).remove("tomas_$id") else file(CLASS)["tomas_$id"] = v.toBoolean()
                else -> {}
            }
        }
        val files = changes.entries.filter { SyncKind.of(it.key) == SyncKind.TAKE_FILE }
        val deleted = files.filter { it.value == null }
        // Una grabación puede ser de dos usuarios (historial importado): solo se quita si al otro no le hace falta
        val kept = if (deleted.isEmpty()) emptySet() else app.users.flatMapTo(HashSet()) { u -> u.takeNames().filter { f -> key(SyncKind.TAKE_FILE, u.id, f).let { it !in changes || changes[it] != null } } }
        return copy(app = app.copy(users = users), prefs = p, homework = hw.mapValues { it.value.values.toList() },
            takeFiles = takeFiles - (deleted.mapTo(HashSet()) { SyncKind.id(it.key) } - kept) + files.filter { it.value != null }.map { SyncKind.id(it.key) })
    }

    /**
     * Junta una copia de seguridad con lo que hay aquí. Lo que falte vuelve y, en lo que sea distinto, vale lo de quien estudió más
     * tarde: recuperar una copia vieja no hace retroceder nada.
     */
    fun restore(copy: SyncState): SyncState {
        val here = app.users.map { it.id }.toSet()
        val base = copy(app = app.copy(users = app.users + copy.app.users.filter { it.id !in here }.map { UserProfile(it.id, it.name, it.createdAt) }))
        val users = base.app.users.map { it.id }.toSet()
        val mine = Sync.stamp(SyncDoc(), base.snapshot(), users, 0, "aqui") { base.lastUse(it) }
        val theirs = Sync.stamp(SyncDoc(), copy.snapshot(), users, 0, "Copia") { copy.lastUse(it) }
        // Un compás que ya no se resiste, o un día de reposo, no vuelven
        val passing = setOf(SyncKind.TROUBLE, SyncKind.RESTING)
        val back = SyncDoc(entries = theirs.entries.filterKeys { k -> SyncKind.of(k) !in passing || SyncKind.scope(k).let { if (it.isEmpty()) here.isEmpty() else it !in here } })
        return base.apply(Sync.changes(Sync.merge(mine, back, users), base.snapshot()))
    }

    /** El usuario [from] de este dispositivo pasa a ser [to], el de otro: son la misma persona. */
    fun renameUser(from: String, to: String): SyncState {
        require(app.users.none { it.id == to }) { "Ese usuario ya está en este dispositivo." }
        fun name(file: String, k: String): String = when {
            file == TUTOR && k.startsWith("$from|") -> to + k.removePrefix(from)
            file == GUIDED && k.endsWith(".ensayada.$from") -> k.removeSuffix(from) + to
            k == from -> to
            k.endsWith("_$from") -> k.removeSuffix(from) + to
            else -> k
        }
        return copy(app = app.copy(users = app.users.map { if (it.id == from) it.copy(id = to) else it }, currentUserId = if (app.currentUserId == from) to else app.currentUserId),
            prefs = prefs.mapValues { (f, m) -> m.entries.associate { (k, v) -> name(f, k) to if (f == CLASS && v == from) to else v } })
    }

    @Serializable internal data class Guided(val state: String, val tempo: Float, val day: String? = null, val checked: Boolean = false)

    /** Cambios en el perfil de un usuario, sin rehacer las listas en cada uno. */
    private class UserEdit(val u: UserProfile) {
        private var name = u.name; private var created = u.createdAt; private var level = u.manualLevel; private var hands = u.hands
        private val history = LinkedHashMap(u.history.associateBy { "${it.itemId}\t${it.pieceId}\t${it.timestamp}" })
        private val practice = LinkedHashMap(u.practice.associateBy { "${it.pieceId}\t${it.start}" })
        private val postponed = LinkedHashMap(u.postponed.associateBy { it.id })
        private val studies = LinkedHashMap(u.studies.associateBy { it.id })
        private val reviews = LinkedHashMap(u.reviews.associateBy { it.id })
        private val choices = LinkedHashMap(u.choices); private val songs = LinkedHashMap(u.funPieces.associateBy { it.id })
        private val placement = LinkedHashMap(u.placement); private val placed = LinkedHashMap(u.placedUnits); private val resting = LinkedHashMap(u.resting)
        private val takes = LinkedHashMap(u.recitalTakes.associateBy { it.grabacion }); private val stars = LinkedHashSet(u.starredTakes)

        private fun <V : Any> MutableMap<String, V>.put(id: String, v: String?, f: (String) -> V) { if (v == null) remove(id) else this[id] = f(v) }

        fun apply(kind: SyncKind?, id: String, v: String?) {
            when (kind) {
                SyncKind.NAME -> if (v != null) name = v
                SyncKind.CREATED -> if (v != null) created = v.toLong()
                SyncKind.LEVEL -> level = v?.let { json.decodeFromString(LevelRef.serializer(), it) }
                SyncKind.HAND -> hands = v?.let { json.decodeFromString(HandProfile.serializer(), it) }
                SyncKind.HISTORY -> history.put(id, v) { json.decodeFromString(EvalRecord.serializer(), it) }
                SyncKind.PRACTICE -> practice.put(id, v) { PracticeEntry(id.substringBeforeLast('\t'), id.substringAfterLast('\t').toLong(), it.substringBefore('|').toInt(), it.substringAfter('|', "").ifEmpty { null }) }
                SyncKind.POSTPONED -> postponed.put(id, v) { json.decodeFromString(Postponed.serializer(), it) }
                SyncKind.STUDY -> studies.put(id, v) { json.decodeFromString(StudyNote.serializer(), it) }
                SyncKind.REVIEW -> reviews.put(id, v) { json.decodeFromString(ReviewDay.serializer(), it) }
                SyncKind.CHOICE -> choices.put(id, v) { json.decodeFromString(LIST, it) }
                // El PDF enlazado es un fichero de este dispositivo: no viaja, y el de aquí se queda
                SyncKind.SONG -> songs.put(id, v) { json.decodeFromString(FunPiece.serializer(), it).copy(pdfUri = songs[id]?.pdfUri) }
                SyncKind.PLACEMENT -> placement.put(id, v) { json.decodeFromString(PlacementTest.serializer(), it) }
                SyncKind.PLACED -> placed.put(id, v) { it.toInt() }
                SyncKind.RESTING -> resting.put(id, v) { it.toLong() }
                SyncKind.RECITAL_TAKE -> takes.put(id, v) { json.decodeFromString(RecitalTake.serializer(), it) }
                SyncKind.STAR -> if (v == null) stars.remove(id) else stars.add(id)
                else -> {}
            }
        }
        fun build() = u.copy(name = name, createdAt = created, manualLevel = level, hands = hands,
            history = history.values.sortedBy { it.timestamp }, practice = practice.values.sortedBy { it.start }, postponed = postponed.values.sortedBy { it.at },
            choices = choices, funPieces = songs.values.sortedBy { it.addedAt }, placement = placement, placedUnits = placed, resting = resting,
            recitalTakes = takes.values.sortedBy { it.timestamp }, starredTakes = stars, studies = studies.values.sortedBy { it.at }, reviews = reviews.values.sortedBy { it.at })
    }

    companion object {
        const val TUTOR = "tutor"; const val AJUSTES = "ajustes"; const val WEAKNESS = "a_medida"; const val AWAY = "sin_piano"
        const val GUIDED = "ensayo_guiado"; const val ARRANGEMENTS = "arreglos"; const val FINGERS = "dedos_corregidos"
        const val TROUBLE = "profesor_tropiezos"; const val CLASS = "clase"; const val GAMES = "juegos"
        /** Los ficheros de preferencias donde hay algo que se comparte. */
        val FILES = listOf(TUTOR, AJUSTES, WEAKNESS, AWAY, GUIDED, ARRANGEMENTS, FINGERS, TROUBLE, CLASS, GAMES)

        private const val LAST_ACTIVITY = "ultima_actividad_"; private const val CLASS_SEEN = "clase_vista_"
        private const val PLAYLISTS = "playlists_"; private const val LAST_SONG = "diversion_ultima_"
        private const val PINNED = "diversion_fijadas_"; private const val RECITALS = "recitales_"

        internal val json = Json { ignoreUnknownKeys = true }
        private val LIST = kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>())

        fun key(kind: SyncKind, uid: String, id: String) = "${kind.code}\t$uid\t$id"
        /** Grabaciones que nombra el historial de un usuario, estén o no en el dispositivo. */
        fun UserProfile.takeNames(): Set<String> = history.mapNotNullTo(HashSet()) { it.grabacion } + recitalTakes.map { it.grabacion }

        private fun set(v: Any?): Set<String> = (v as? Set<*>)?.mapNotNullTo(LinkedHashSet()) { it as? String }.orEmpty()
        private fun pairs(v: Any?, sep: Char, eq: Char): Map<String, String> = (v as? String).orEmpty().split(sep).mapNotNull { e ->
            val i = e.lastIndexOf(eq); if (i <= 0) null else e.take(i) to e.drop(i + 1) }.toMap(LinkedHashMap())
        private fun recitals(v: Any?): List<Recital> = (v as? String)?.let { runCatching { Recital.decode(it) }.getOrNull() }.orEmpty()

        /** Cada playlist, escrita siempre igual (la app no guarda sus campos en un orden fijo). */
        private fun playlists(v: Any?): Map<String, String> = (v as? String)?.let { s -> runCatching {
            json.parseToJsonElement(s).jsonArray.map { it.jsonObject }.associateTo(LinkedHashMap()) { o -> o.getValue("id").jsonPrimitive.content to playlist(o, songs(o)) }
        }.getOrNull() }.orEmpty()
        private fun songs(o: JsonObject) = (o["songs"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }
        private fun playlist(o: JsonObject, songs: List<String>): String = JsonObject(linkedMapOf(
            "id" to o.getValue("id"), "name" to JsonPrimitive(o["name"]?.jsonPrimitive?.contentOrNull ?: "Playlist"),
            "rest" to JsonPrimitive(o["rest"]?.jsonPrimitive?.intOrNull ?: 5), "songs" to JsonArray(songs.map { JsonPrimitive(it) }))).toString()
        internal fun joinPlaylist(old: String, new: String): String {
            val a = json.parseToJsonElement(old).jsonObject; val b = json.parseToJsonElement(new).jsonObject
            return playlist(b, (songs(b) + songs(a)).distinct())
        }

        /** De cada tramo, lo último que se hizo. Si los tramos ya no son los mismos o se ha olvidado la obra, vale lo más reciente. */
        internal fun joinTramos(old: String, new: String): String {
            val a = Tramos.parse(old.substringBefore('\n')) ?: return new
            val b = Tramos.parse(new.substringBefore('\n')) ?: return new
            if (a.list.map { it.bars } != b.list.map { it.bars } || b.list.all { it.learned == null }) return new
            val list = a.list.zip(b.list) { x, y -> if (compareValuesBy(x, y, { it.last }, { it.learned ?: -1 }) > 0) x else y }
            val hard = (a.hard.keys + b.hard.keys).associateWith { k -> listOfNotNull(b.hard[k], a.hard[k]).maxWith(compareBy({ it.last }, { it.days })) }.toSortedMap()
            return Tramos(list, hard).save() + "\n" + new.substringAfter('\n', "")
        }

        /** Lo que se sabe de cada frase: lo más avanzado. Los demás textos del Tutor no son listas de estas y vale el último. */
        internal fun joinKnown(old: String, new: String): String {
            fun read(s: String) = s.split(",").map { n -> Known.entries.firstOrNull { it.name == n } }
            val a = read(old); val b = read(new)
            if (a.size != b.size || (a + b).any { it == null }) return new
            return a.zip(b) { x, y -> maxOf(x!!, y!!).name }.joinToString(",")
        }
    }
}
