package com.pianopro.app.data

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.app.debug.DebugLog
import com.pianopro.core.fingering.FingerChange
import com.pianopro.core.fingering.FingerLogData
import com.pianopro.core.fingering.FingerSource
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Registro de digitación: cada dedo que se cambia a mano, con su motivo.
 * Se guarda en files/registro/digitacion.json (no se borra al actualizar y va en la copia de la nube) y, para leerlo por
 * adb sin sacarlo de la tablet, hay siempre un duplicado en la carpeta externa de la app, que otras apps no pueden ver:
 *   adb shell cat /sdcard/Android/data/com.pianopro.app/files/registro/digitacion.json
 * Para borrar lo ya leído (y solo eso) se deja al lado un fichero con el «at» del último cambio leído; la app lo borra al abrirse:
 *   adb shell "echo 1766650000000 > /sdcard/Android/data/com.pianopro.app/files/registro/borrar-hasta.txt"
 */
object FingerLog {
    private const val DIR = "registro"
    private const val FILE = "digitacion.json"
    private var file: File? = null
    private var mirror: File? = null
    private var who: () -> String = { "" }
    private val io = Executors.newSingleThreadExecutor()

    var data by mutableStateOf(FingerLogData()); private set
    /** Cambios de esta edición por los que aún no se ha preguntado el motivo. */
    private var fresh by mutableStateOf(emptySet<String>())
    val pending: List<FingerChange> get() = data.changes.filter { it.id in fresh && it.reason == null }
    /** Cambios para los que se está escribiendo el motivo (null = el cuadro está cerrado). */
    var asking by mutableStateOf<List<FingerChange>?>(null); private set

    fun init(ctx: Context, who: () -> String) {
        this.who = who
        val f = File(File(ctx.filesDir, DIR).apply { mkdirs() }, FILE)
        file = f
        mirror = ctx.getExternalFilesDir(DIR)?.let { File(it, FILE) }
        if (f.exists()) runCatching { data = FingerLogData.decode(f.readText()) }.onFailure {
            // Si no se entiende, se aparta en vez de escribir encima
            DebugLog.log("digitación", "registro ilegible: $it")
            f.renameTo(File(f.parentFile, "digitacion-ilegible-${System.currentTimeMillis()}.json"))
        }
        save()
        purgeIfAsked()
    }

    /** Borra lo ya leído si se ha pedido desde fuera (borrar-hasta.txt). */
    fun purgeIfAsked() {
        val order = File(mirror?.parentFile ?: return, "borrar-hasta.txt")
        if (!order.exists()) return
        val until = runCatching { order.readText().trim().toLong() }.getOrNull()
        if (until != null) { change(data.purge(until)); DebugLog.log("digitación", "registro borrado hasta $until") }
        order.delete()
    }

    private fun change(d: FingerLogData) { if (d != data) { data = d; save() } }

    private fun save() {
        val txt = data.encode()
        val f = file ?: return
        val m = mirror
        val empty = data.changes.isEmpty()
        io.execute {
            for (x in listOfNotNull(f, m)) runCatching {
                // Vacío no se guarda: así, al recuperar una copia de la nube, se recupera también el registro
                if (x === f && empty) { f.delete(); return@runCatching }
                val tmp = File(x.parentFile, x.name + ".tmp")
                tmp.writeText(txt)
                check(tmp.renameTo(x)) { "no se ha podido renombrar" }
            }.onFailure { DebugLog.log("digitación", "registro sin guardar en $x: $it") }
        }
    }

    /** Apunta que [note] pasa a llevar el dedo [after] (null = automático). [fingers] son los dedos que se veían hasta ahora. */
    fun record(score: Score, note: ScoreNote, fingers: Map<ScoreNote, Int>, source: FingerSource, after: Int?) {
        val old = data.changes.toSet()
        val d = data.record(FingerLogData.change(score, note, fingers, source, after, UUID.randomUUID().toString(), System.currentTimeMillis(), who()))
        // También si se ha juntado con un cambio reciente por el que ya se preguntó
        fresh = fresh + d.changes.filter { it !in old }.map { it.id }
        change(d)
    }

    fun ask(list: List<FingerChange>) { if (list.isNotEmpty()) asking = list }
    fun closeAsking(forget: Boolean) { asking = null; if (forget) fresh = emptySet() }
    fun explain(ids: Set<String>, text: String) = change(data.explain(ids, text, UUID.randomUUID().toString()))
    fun clear() { fresh = emptySet(); change(FingerLogData()) }

    fun date(ms: Long): String = SimpleDateFormat("d/M/yy HH:mm", Locale.ROOT).format(Date(ms))

    fun share(ctx: Context) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Registro de digitación")
            .putExtra(Intent.EXTRA_TEXT, "Registro de digitación de PianoPRO\n\n" + data.text(::date))
        ctx.startActivity(Intent.createChooser(send, "Compartir registro"))
    }
}
