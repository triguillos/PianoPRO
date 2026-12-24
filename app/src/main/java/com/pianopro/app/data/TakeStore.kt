package com.pianopro.app.data

import android.content.Context
import com.pianopro.core.eval.Performance
import com.pianopro.core.progress.Take
import com.pianopro.core.progress.Takes
import com.pianopro.core.progress.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.time.ZoneId
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Las grabaciones (teclas, fuerza y pedal; no sonido) de las evaluaciones y los recitales, en filesDir/grabaciones. Las nuevas van
 * comprimidas (.json.gz); las de antes de la 0.24.0, sin comprimir (.json), se leen igual.
 */
class TakeStore(ctx: Context, private val store: AppStore) {
    private val dir = File(ctx.filesDir, "grabaciones")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Guarda lo tocado y devuelve el nombre del fichero (null si no se ha podido). */
    fun save(at: Long, perf: Performance): String? = runCatching {
        dir.mkdirs()
        val name = "$at.json.gz"
        val tmp = File(dir, "$name.tmp")
        GZIPOutputStream(tmp.outputStream()).use { it.write(json.encodeToString(Performance.serializer(), perf).toByteArray()) }
        check(tmp.renameTo(File(dir, name)))
        name
    }.getOrNull()

    fun exists(file: String): Boolean = File(dir, file).isFile

    fun read(file: String): Performance? = runCatching {
        val f = File(dir, file)
        val text = if (file.endsWith(".gz")) GZIPInputStream(f.inputStream()).use { it.readBytes().decodeToString() } else f.readText()
        json.decodeFromString(Performance.serializer(), text)
    }.getOrNull()

    suspend fun load(file: String): Performance? = withContext(Dispatchers.IO) { read(file) }

    /** Las del alumno que siguen en la tablet, de la más antigua a la más reciente. */
    fun of(user: UserProfile): List<Take> {
        val here = dir.list()?.toHashSet() ?: return emptyList()
        return Takes.of(user).filter { it.file in here }
    }

    /** Lo que ocupan, en bytes. */
    fun size(takes: List<Take>): Long = takes.sumOf { File(dir, it.file).length() }

    /** Borra las que ya no hace falta guardar (ver [Takes.expired]). Se hace al abrir la app. */
    fun clean() = scope.launch {
        runCatching {
            val users = store.data.value.users
            val gone = users.associate { u -> u.id to Takes.expired(of(u), System.currentTimeMillis(), ZoneId.systemDefault()).map { it.file } }
            // Un mismo fichero puede ser de dos usuarios (historial importado): solo se borra si a ninguno le hace falta
            val needed = users.flatMapTo(HashSet()) { u -> of(u).map { it.file } - gone.getValue(u.id).toSet() }
            for ((uid, files) in gone) {
                val del = files.filter { it !in needed }
                if (del.isEmpty()) continue
                del.forEach { File(dir, it).delete() }
                store.forgetRecitalTakes(uid, del.toSet())
            }
        }
    }
}
