package com.pianopro.app.social

import android.content.Context
import com.pianopro.core.teaching.HomeworkAttempt
import com.pianopro.core.teaching.HomeworkLog
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Los intentos de los deberes que ha comprobado la app, en filesDir/deberes/{cuenta}.json. De cada encargo quedan la mejor toma y la
 * última. Se guardan en la tablet aunque el alumno no deje oírlas; al profesor solo le llegan con su permiso (ver [ClassSync]).
 */
object HomeworkStore {
    /** Encargos que se recuerdan: los últimos que se han tocado. */
    private const val MAX = 60
    private val json = Json { ignoreUnknownKeys = true }
    private val memo = HashMap<String, Map<String, HomeworkLog>>()
    private fun file(ctx: Context, uid: String) = File(File(ctx.filesDir, "deberes").apply { mkdirs() }, "$uid.json")

    @Synchronized fun all(ctx: Context, uid: String): Map<String, HomeworkLog> = memo.getOrPut(uid) {
        runCatching { json.decodeFromString(ListSerializer(HomeworkLog.serializer()), file(ctx, uid).readText()).associateBy { it.id } }.getOrDefault(emptyMap())
    }

    @Synchronized fun add(ctx: Context, uid: String, id: String, a: HomeworkAttempt): HomeworkLog =
        (all(ctx, uid)[id] ?: HomeworkLog(id)).plus(a).also { save(ctx, uid, all(ctx, uid) + (id to it)) }

    /** El alumno ha deshecho el «hecho»: habrá que volver a tocarlo bien para que se marque solo. */
    @Synchronized fun reopen(ctx: Context, uid: String, id: String) {
        val log = all(ctx, uid)[id]?.takeIf { it.passedAt != null } ?: return
        save(ctx, uid, all(ctx, uid) + (id to log.copy(passedAt = null)))
    }

    /** Lo que queda al juntarlo con otro dispositivo (ver CloudSync). */
    @Synchronized fun replace(ctx: Context, uid: String, logs: List<HomeworkLog>) = save(ctx, uid, logs.associateBy { it.id })

    private fun save(ctx: Context, uid: String, logs: Map<String, HomeworkLog>) {
        val keep = logs.values.sortedByDescending { it.last?.at ?: 0 }.take(MAX)
        memo[uid] = keep.associateBy { it.id }
        runCatching {
            val f = file(ctx, uid); val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(ListSerializer(HomeworkLog.serializer()), keep))
            check(tmp.renameTo(f))
        }
    }
}
