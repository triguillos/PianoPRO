package com.pianopro.app.ui.games

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.screens.OptionSwitch
import com.pianopro.core.game.PixelCanvas
import com.pianopro.core.game.ZinnoLevel
import com.pianopro.core.game.ZinnoLevels
import com.pianopro.core.game.ZinnoRun
import com.pianopro.core.game.ZinnoScene
import com.pianopro.core.game.ZinnoSprites

fun PixelCanvas.toImage(): ImageBitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

/** El mando del botón «Modo Juego». */
val gamepadIcon: ImageBitmap by lazy { PixelCanvas(40, 30).also { ZinnoSprites.gamepad(it, 0, 2) }.toImage() }

const val ZINNO_TITLE = "Zinno Kong"

/** Modo Juego: los juegos que hay. */
@Composable
fun GamesScreen(vm: MainViewModel) {
    val uid = vm.store.currentUser?.id ?: return
    val stars = GameStore.stars(uid, GameStore.ZINNO)
    val picture = remember { ZinnoScene(ZinnoRun(ZinnoLevels.of().all[3], rnd = kotlin.random.Random(1)).apply { update(9.2) }).draw().toImage() }
    PScaffold(vm, "Modo Juego") {
        SectionCard(onClick = { vm.go(Screen.ZinnoS) }) {
            Image(picture, "Una partida de $ZINNO_TITLE", Modifier.fillMaxWidth().aspectRatio(400f / 240).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth, filterQuality = FilterQuality.None)
            Text(ZINNO_TITLE, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
            Text("Toca a tiempo el acorde del cartel para que Hator salte lo que le tira Zinno y rescate a Zinna. El juego te enseña cada acorde nuevo.", style = MaterialTheme.typography.bodyMedium)
            val levels = ZinnoLevels.of(GameStore.zinnoExtras); val got = levels.all.map { stars[it.id] ?: 0 }; val done = got.count { it > 0 }
            Text(if (done == 0) "Sin empezar" else "$done de ${levels.count} pantallas · ${got.sum()} ★", style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
        }
    }
}

/** Las pantallas de «Zinno Kong»: una fila por acorde nuevo, con la lenta, la media y la rápida. */
@Composable
fun ZinnoScreen(vm: MainViewModel) {
    val uid = vm.store.currentUser?.id ?: return
    val stars = GameStore.stars(uid, GameStore.ZINNO)
    val extras = GameStore.zinnoExtras
    val levels = ZinnoLevels.of(extras)
    val next = levels.next(stars)
    var skip by remember { mutableStateOf<ZinnoLevel?>(null) }
    skip?.let { l ->
        AlertDialog(onDismissRequest = { skip = null }, title = { Text("¿Saltar a la pantalla ${l.number}?") },
            text = { Text("Aún no has pasado las anteriores. Usa ${l.pool.joinToString(", ") { it.symbol }}." + if (l.fresh.isNotEmpty()) " Antes de empezar te explica lo nuevo." else "") },
            confirmButton = { Button(onClick = { skip = null; vm.go(Screen.ZinnoPlayS(l.number)) }) { Text("Saltar") } },
            dismissButton = { TextButton(onClick = { skip = null }) { Text("Cancelar") } })
    }
    PScaffold(vm, ZINNO_TITLE) {
        val going = levels.level(next)!!
        SectionCard(container = Navy) {
            Text(if (stars.isEmpty()) "Hator tiene que rescatar a Zinna" else "Vas por la pantalla $next", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Acordes: ${going.pool.joinToString(", ") { it.symbol }}. Velocidad ${going.speed.label}.", color = Color(0xFFDCE3EE))
            Button(onClick = { vm.go(Screen.ZinnoPlayS(next)) }, colors = ButtonDefaults.buttonColors(containerColor = com.pianopro.app.ui.Gold, contentColor = Navy), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (stars.isEmpty()) "Empezar" else "Jugar", fontWeight = FontWeight.Bold)
            }
        }
        SectionCard {
            Text("Para ir más allá", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
            OptionSwitch("Cambio de octava", "Desde la pantalla 11 el cartel puede decir en qué octava: primero la 4 y la 5, y más adelante también la 3.", extras.octaves) { GameStore.zinnoExtras = extras.copy(octaves = it) }
            OptionSwitch("Inversiones", "Añade 18 pantallas, repartidas desde La menor, con seis acordes con otra nota en el bajo, como C/E. Cada una se explica antes.", extras.inversions) { GameStore.zinnoExtras = extras.copy(inversions = it) }
            Text("Puedes activarlos y quitarlos cuando quieras: las estrellas que ya tienes no se pierden.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
        }
        for (w in levels.all.chunked(3)) SectionCard {
            Text(w[0].fresh.joinToString(" y ") { "${it.symbol} · ${it.name}" + if (it.inversion > 0) " con ${it.bassName} en el bajo" else "" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (l in w) {
                    val got = stars[l.id] ?: 0
                    val label: @Composable () -> Unit = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${l.number} · ${l.speed.label}", maxLines = 1)
                            Text(if (got > 0) "★".repeat(got) + "☆".repeat(3 - got) else if (l.number > next) "🔒" else "☆☆☆", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    val open = { if (got > 0 || l.number <= next) vm.go(Screen.ZinnoPlayS(l.number)) else skip = l }
                    val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    if (l.number == next) Button(onClick = open, modifier = Modifier.weight(1f), contentPadding = pad) { label() }
                    else OutlinedButton(onClick = open, modifier = Modifier.weight(1f), contentPadding = pad) { label() }
                }
            }
        }
    }
}

/** Tarjeta que se pone encima del juego: preparados, pausa y final. */
@Composable
fun GameCard(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    androidx.compose.material3.Surface(Modifier.widthIn(max = 460.dp).padding(8.dp), shape = RoundedCornerShape(18.dp), color = Color.White, shadowElevation = 12.dp) {
        Column(Modifier.padding(18.dp).then(Modifier), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            content()
        }
    }
}
