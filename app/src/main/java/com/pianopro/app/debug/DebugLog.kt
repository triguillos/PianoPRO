package com.pianopro.app.debug

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Registro de depuración del ensayo (notas recibidas, decisiones del seguimiento, cursor, vueltas, pasos del guiado).
 * Se escribe en logcat (etiqueta "PianoPRO") y en files/debug/ensayo.log (máx. ~1 MB, con una copia anterior .1).
 *
 * Para leerlo por adb (wifi):
 *   adb shell run-as com.pianopro.app cat files/debug/ensayo.log
 *   adb logcat -s PianoPRO
 */
object DebugLog {
    private const val TAG = "PianoPRO"
    private const val MAX = 1_000_000L
    private var file: File? = null
    private val io = Executors.newSingleThreadExecutor()
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)

    fun init(ctx: Context) {
        if (file != null) return
        val dir = File(ctx.filesDir, "debug").apply { mkdirs() }
        file = File(dir, "ensayo.log")
        log("app", "--- PianoPRO arrancada ---")
    }

    fun log(area: String, msg: String) {
        val line = "${fmt.format(Date())} [$area] $msg"
        Log.d(TAG, line)
        val f = file ?: return
        io.execute {
            runCatching {
                if (f.length() > MAX) { val old = File(f.parentFile, "ensayo.log.1"); old.delete(); f.renameTo(old) }
                f.appendText(line + "\n")
            }
        }
    }
}
