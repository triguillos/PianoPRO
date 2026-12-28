package com.pianopro.app.data

import android.content.Context
import com.pianopro.app.debug.DebugLog
import com.pianopro.core.progress.AppData
import com.pianopro.core.progress.Postponed
import com.pianopro.core.progress.Postponing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Lista de lo aplazado por los usuarios de esta tablet, para revisar qué no se explica o qué falla. Es un duplicado para leerlo por adb
 * (lo de verdad está en cada usuario y se conserva al actualizar):
 *   adb shell cat /sdcard/Android/data/com.pianopro.app/files/registro/aplazados.json
 */
object PostponeLog {
    @Serializable private data class Line(val who: String, val where: String, val resolvedAt: Long?, val postponed: Postponed)
    @Serializable private data class Log(val v: Int = 1, val list: List<Line> = emptyList())
    private val json = Json { prettyPrint = true; encodeDefaults = true }

    fun init(ctx: Context, store: AppStore) {
        val file = File(ctx.getExternalFilesDir("registro") ?: return, "aplazados.json")
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // Se reescribe al aplazar algo y al superarlo; tocar otras cosas no lo cambia
            store.data.distinctUntilChangedBy { d -> d.users.map { u -> Triple(u.id, u.postponed, if (u.postponed.isEmpty()) 0 else u.history.size) } }.collectLatest { d ->
                runCatching {
                    if (d.users.all { it.postponed.isEmpty() }) { file.delete(); return@runCatching }
                    val tmp = File(file.parentFile, file.name + ".tmp")
                    tmp.writeText(json.encodeToString(Log.serializer(), of(d)))
                    check(tmp.renameTo(file)) { "no se ha podido renombrar" }
                }.onFailure { DebugLog.log("aplazados", "lista sin guardar: $it") }
            }
        }
    }

    private fun of(d: AppData) = Log(list = d.users.flatMap { u -> u.postponed.map { Line(u.name, Postponing.where(it.itemId), Postponing.resolvedAt(u, it), it) } }
        .sortedByDescending { it.postponed.at })
}
