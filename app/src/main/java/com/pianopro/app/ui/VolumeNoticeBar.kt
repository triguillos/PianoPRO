package com.pianopro.app.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.pianopro.core.audio.VolumeNotice

/** Volumen multimedia: el de la salida que esté usando Android en ese momento. */
private data class MediaVolume(val now: Int, val max: Int, val muted: Boolean)

private fun read(am: AudioManager) = MediaVolume(am.getStreamVolume(AudioManager.STREAM_MUSIC),
    // En un aparato con el volumen fijo no hay nada que avisar ni que subir
    if (am.isVolumeFixed) 0 else am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), am.isStreamMute(AudioManager.STREAM_MUSIC))

/** El volumen multimedia, al día mientras la pantalla está a la vista (botones, ajustes, o al enchufar otra salida de audio). */
@Composable
private fun mediaVolume(): MediaVolume {
    val ctx = LocalContext.current.applicationContext
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var volume by remember { mutableStateOf(read(am)) }
    LifecycleStartEffect(am) {
        val changes = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { volume = read(am) } }
        val devices = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) { volume = read(am) }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) { volume = read(am) }
        }
        ContextCompat.registerReceiver(ctx, changes, IntentFilter().apply {
            addAction("android.media.VOLUME_CHANGED_ACTION"); addAction("android.media.STREAM_MUTE_CHANGED_ACTION")
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        am.registerAudioDeviceCallback(devices, null)
        volume = read(am)
        onStopOrDispose { ctx.unregisterReceiver(changes); am.unregisterAudioDeviceCallback(devices) }
    }
    return volume
}

/**
 * Aviso de volumen apagado o muy bajo, con un botón para subirlo (nunca se sube solo). No ocupa nada si no hace falta.
 * [toPiano] = lo que suena aquí lo toca el piano. [hold] = no mover lo de debajo (nota o ritmo en marcha):
 * si el aviso se va, deja su hueco, y si hiciera falta uno nuevo, espera a que termine.
 */
@Composable
fun VolumeNoticeBar(toPiano: Boolean, hold: Boolean = false) {
    val ctx = LocalContext.current
    val volume = mediaVolume()
    val notice = VolumeNotice.of(volume.now, volume.max, volume.muted, toPiano)
    val last = remember { arrayOf(notice) }          // lo último que se ha visto: es lo que ocupa sitio
    val shown = if (hold) last[0]?.let { notice ?: it } else notice
    SideEffect { last[0] = shown }
    if (shown == null) return
    Row(
        Modifier.fillMaxWidth().then(if (notice == null) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier)
            .clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFE9C7)).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (shown == VolumeNotice.APAGADO) "🔇" else "🔈")
        Text(shown.text, modifier = Modifier.weight(1f), color = Navy, fontWeight = FontWeight.Bold)
        Button(enabled = notice != null, onClick = {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            runCatching {
                if (am.isStreamMute(AudioManager.STREAM_MUSIC)) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            }
        }) { Text("Subir volumen") }
    }
}
