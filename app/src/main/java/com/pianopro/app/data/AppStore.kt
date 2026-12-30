package com.pianopro.app.data

import android.content.Context
import android.util.Base64
import com.pianopro.core.progress.AppData
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.ExportFile
import com.pianopro.core.progress.FunPiece
import com.pianopro.core.progress.LevelRef
import com.pianopro.core.progress.ProgressJson
import com.pianopro.core.progress.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.UUID

/**
 * Guarda los usuarios, su historial y la biblioteca del modo diversión en un fichero JSON privado.
 */
class AppStore(private val ctx: Context) {
    private val file = File(ctx.filesDir, "pianopro.json")
    val funDir: File = File(ctx.filesDir, "fun").apply { mkdirs() }

    private val _data = MutableStateFlow(load())
    val data: StateFlow<AppData> = _data

    val currentUser: UserProfile? get() = _data.value.currentUser

    private fun load(): AppData = runCatching { ProgressJson.decode(file.readText()) }.getOrElse { AppData() }

    @Synchronized private fun update(f: (AppData) -> AppData) {
        val nd = f(_data.value)
        _data.value = nd
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(ProgressJson.encode(nd))
        tmp.renameTo(file)
    }

    private fun updateUser(id: String, f: (UserProfile) -> UserProfile) =
        update { d -> d.copy(users = d.users.map { if (it.id == id) f(it) else it }) }

    private fun updateCurrent(f: (UserProfile) -> UserProfile) { currentUser?.let { updateUser(it.id, f) } }

    // ---------------- usuarios
    fun addUser(name: String, level: LevelRef?): UserProfile {
        val u = UserProfile(UUID.randomUUID().toString(), name.trim().ifEmpty { "Alumno" }, System.currentTimeMillis(), level)
        update { it.copy(users = it.users + u, currentUserId = u.id) }
        return u
    }
    fun selectUser(id: String) = update { it.copy(currentUserId = id) }
    fun renameUser(id: String, name: String) = updateUser(id) { it.copy(name = name.trim().ifEmpty { it.name }) }
    fun deleteUser(id: String) = update { d ->
        val rest = d.users.filter { it.id != id }
        d.copy(users = rest, currentUserId = if (d.currentUserId == id) rest.firstOrNull()?.id else d.currentUserId)
    }
    fun setManualLevel(level: LevelRef?) = updateCurrent { it.copy(manualLevel = level) }

    /** Lo que abarcan las manos del alumno actual (null = quitar la medida). */
    fun setHands(hands: com.pianopro.core.fingering.HandProfile?) = updateCurrent { it.copy(hands = hands) }

    // ---------------- progreso
    fun setPlacement(courseId: String, t: com.pianopro.core.progress.PlacementTest?) =
        updateCurrent { it.copy(placement = if (t == null) it.placement - courseId else it.placement + (courseId to t)) }
    /** Unidades dadas por superadas por la prueba de nivel (0 = quitar la convalidación); cierra la prueba. */
    fun setPlacedUnits(courseId: String, n: Int) = updateCurrent {
        it.copy(placement = it.placement - courseId, placedUnits = if (n <= 0) it.placedUnits - courseId else it.placedUnits + (courseId to n)) }
    fun addRecord(r: EvalRecord) = updateCurrent { u ->
        // Lo primero que se toca de un día de repaso lo estrena: su lista queda apuntada
        val v = runCatching { com.pianopro.core.progress.Reviews.settle(u, r, com.pianopro.app.ui.startOfToday()) }.getOrDefault(u)
        v.copy(history = v.history + r)
    }
    /** Empieza a mano un día de repaso (el primero, el mismo día en que se abre la unidad, o el siguiente sin esperar a mañana). */
    fun startReview(stepId: String) = updateCurrent { com.pianopro.core.progress.Reviews.start(it, stepId, System.currentTimeMillis(), com.pianopro.app.ui.startOfToday()) }
    fun postpone(p: com.pianopro.core.progress.Postponed) = updateCurrent { it.copy(postponed = it.postponed + p) }
    /** Apunta algo de un estudio a medida (abrirlo, cambiarlo por otro o quitarlo de la lista). */
    fun noteStudy(id: String, f: (com.pianopro.core.progress.StudyNote) -> com.pianopro.core.progress.StudyNote = { it }) =
        updateCurrent { com.pianopro.core.progress.Studies.note(it, id, System.currentTimeMillis(), f) }
    /** Hoy se ha aprendido un tramo de esa obra (ver Locks). Lo de otros días ya no cuenta y se quita. */
    fun rest(itemId: String, day: Long) { if (currentUser?.resting?.get(itemId) != day) updateCurrent { u -> u.copy(resting = u.resting.filterValues { it == day } + (itemId to day)) } }
    fun addRecitalTake(userId: String, t: com.pianopro.core.progress.RecitalTake) = updateUser(userId) { it.copy(recitalTakes = it.recitalTakes + t) }
    fun starTake(file: String, on: Boolean) = updateCurrent { it.copy(starredTakes = if (on) it.starredTakes + file else it.starredTakes - file) }
    /** Quita de los recitales las grabaciones ya borradas (las evaluaciones siguen en el historial con su nota). */
    fun forgetRecitalTakes(userId: String, files: Set<String>) = updateUser(userId) { it.copy(recitalTakes = it.recitalTakes.filter { t -> t.grabacion !in files }) }
    /** Suma tiempo de estudio de una pieza al día de hoy. */
    fun addPractice(userId: String, pieceId: String, start: Long, seconds: Int, startOfDay: Long) = updateUser(userId) {
        it.copy(practice = com.pianopro.core.progress.PracticeTime.add(it.practice, pieceId, start, seconds, startOfDay, CloudBackup.deviceId(ctx))) }
    fun setChoice(itemId: String, pieceIds: List<String>) = updateCurrent { it.copy(choices = it.choices + (itemId to pieceIds)) }

    // ---------------- modo diversión
    fun addFunPiece(title: String, bytes: ByteArray, format: String, pdfUri: String?): FunPiece {
        val id = UUID.randomUUID().toString()
        val fileName = "$id.$format"
        File(funDir, fileName).writeBytes(bytes)
        val p = FunPiece(id, title, fileName, format, pdfUri, System.currentTimeMillis(), hash = hashOf(bytes))
        updateCurrent { it.copy(funPieces = it.funPieces + p) }
        return p
    }
    /**
     * Canción del modo diversión del usuario actual con exactamente el mismo fichero (misma huella), o null.
     * Las canciones antiguas, que no tenían huella guardada, la calculan aquí la primera vez.
     */
    @Synchronized fun findFunByHash(hash: String): FunPiece? {
        val u = currentUser ?: return null
        if (u.funPieces.any { it.hash == null }) {
            val filled = u.funPieces.map { fp ->
                if (fp.hash != null) fp else fp.copy(hash = runCatching { hashOf(File(funDir, fp.fileName).readBytes()) }.getOrNull())
            }
            updateUser(u.id) { it.copy(funPieces = filled) }
        }
        return currentUser?.funPieces?.firstOrNull { it.hash == hash }
    }

    fun setFunChords(id: String, chords: String?) = updateCurrent { u -> u.copy(funPieces = u.funPieces.map { if (it.id == id) it.copy(chords = chords) else it }) }
    fun removeFunPiece(id: String) = updateCurrent { u ->
        u.funPieces.firstOrNull { it.id == id }?.let { File(funDir, it.fileName).delete() }
        u.copy(funPieces = u.funPieces.filter { it.id != id })
    }

    companion object {
        /** Huella del fichero (SHA-256 en hexadecimal): dos ficheros con la misma huella son la misma canción. */
        fun hashOf(bytes: ByteArray): String =
            java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    /** Cambia los datos de golpe con lo que llega de otro dispositivo o de una copia (ver [CloudSync]). */
    fun replace(f: (AppData) -> AppData) = update(f)

    /** Combina con los datos de una copia de la nube: usuarios nuevos se añaden, los que ya hay combinan su historial. */
    fun mergeData(incoming: AppData): String {
        var added = 0; var merged = 0
        update { d ->
            var users = d.users
            for (u in incoming.users) {
                users = if (users.any { it.id == u.id }) { merged++; users.map { if (it.id == u.id) ProgressJson.merge(it, u) else it } }
                else { added++; users + u }
            }
            d.copy(users = users, currentUserId = d.currentUserId ?: incoming.currentUserId ?: users.firstOrNull()?.id)
        }
        return listOfNotNull("$added usuario(s) nuevo(s)".takeIf { added > 0 }, "$merged combinado(s)".takeIf { merged > 0 })
            .joinToString(", ").ifEmpty { "sin usuarios" }
    }

    // ---------------- exportar / importar
    /** JSON con el historial de los usuarios indicados (incluye los ficheros del modo diversión). */
    fun exportJson(userIds: Collection<String>): String {
        val users = _data.value.users.filter { it.id in userIds }.map { u ->
            u.copy(funPieces = u.funPieces.map { fp ->
                val f = File(funDir, fp.fileName)
                fp.copy(dataBase64 = if (f.exists()) Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) else null, pdfUri = null)
            })
        }
        return ProgressJson.encodeExport(ExportFile(exportedAt = System.currentTimeMillis(), users = users))
    }

    /** Importa un historial. Si el usuario ya existe (mismo identificador) se combinan los historiales. Devuelve un resumen. */
    fun importJson(json: String): String {
        val ex = ProgressJson.decodeExport(json)
        var added = 0; var merged = 0
        update { d ->
            var users = d.users
            for (incoming0 in ex.users) {
                val incoming = incoming0.copy(funPieces = incoming0.funPieces.map { fp ->
                    fp.dataBase64?.let { File(funDir, fp.fileName).writeBytes(Base64.decode(it, Base64.NO_WRAP)) }
                    fp.copy(dataBase64 = null)
                })
                val existing = users.firstOrNull { it.id == incoming.id }
                users = if (existing != null) { merged++; users.map { if (it.id == incoming.id) ProgressJson.merge(it, incoming) else it } }
                else { added++; users + incoming }
            }
            d.copy(users = users, currentUserId = d.currentUserId ?: users.firstOrNull()?.id)
        }
        return buildString {
            if (added > 0) append("$added usuario(s) nuevo(s). ")
            if (merged > 0) append("$merged usuario(s) actualizado(s) combinando su historial.")
        }.trim()
    }
}
