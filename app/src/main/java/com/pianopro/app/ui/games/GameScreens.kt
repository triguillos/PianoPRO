package com.pianopro.app.ui.games

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import com.pianopro.core.game.PixelCanvas
import com.pianopro.core.game.ZinnoSprites

fun PixelCanvas.toImage(): ImageBitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

/** El mando del botón «Modo Juego». */
val gamepadIcon: ImageBitmap by lazy { PixelCanvas(40, 30).also { ZinnoSprites.gamepad(it, 0, 2) }.toImage() }

/** Los juegos que hay, en el orden en que salen. */
val GAMES: List<GameDef> = listOf(ZinnoGame, TristeGame, CorreGame, RebotaGame)
fun gameOf(store: String): GameDef? = GAMES.firstOrNull { it.store == store }

/** Modo Juego: la lista de juegos. */
@Composable
fun GamesScreen(vm: MainViewModel) {
    val uid = vm.store.currentUser?.id ?: return
    PScaffold(vm, "Modo Juego") {
        for (g in GAMES) SectionCard(onClick = { vm.go(Screen.GameLevelsS(g.store)) }) {
            val picture = remember { g.sample().toImage() }
            Image(picture, "Una partida de ${g.title}", Modifier.fillMaxWidth().aspectRatio(400f / 240).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth, filterQuality = FilterQuality.None)
            Text(g.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
            Text(g.about, style = MaterialTheme.typography.bodyMedium)
            val stars = GameStore.stars(uid, g.store); val got = g.items.map { stars[it.id] ?: 0 }; val done = got.count { it > 0 }
            Text(if (done == 0) "Sin empezar" else "$done de ${got.size} pantallas · ${got.sum()} ★", style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
        }
    }
}

/** Las pantallas de un juego: una fila por cosa nueva, con la lenta, la media y la rápida. */
@Composable
fun GameLevelsScreen(vm: MainViewModel, game: GameDef) {
    val uid = vm.store.currentUser?.id ?: return
    val stars = GameStore.stars(uid, game.store)
    val next = game.next(stars)
    fun play(l: GameItem) = vm.go(Screen.GamePlayS(game.store, l.number))
    var skip by remember { mutableStateOf<GameItem?>(null) }
    skip?.let { l ->
        AlertDialog(onDismissRequest = { skip = null }, title = { Text("¿Saltar a la pantalla ${l.number}?") },
            text = { Text("Aún no has pasado las anteriores. En esta sale: ${l.uses}." + if (l.fresh) " Antes de empezar te explica lo nuevo." else "") },
            confirmButton = { Button(onClick = { skip = null; play(l) }) { Text("Saltar") } },
            dismissButton = { TextButton(onClick = { skip = null }) { Text("Cancelar") } })
    }
    PScaffold(vm, game.title) {
        SectionCard(container = Navy) {
            Text(if (stars.isEmpty()) game.story else "Vas por la pantalla ${next.number}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Sale: ${next.uses}. Velocidad ${next.speed.label}.", color = Color(0xFFDCE3EE))
            Button(onClick = { play(next) }, colors = ButtonDefaults.buttonColors(containerColor = com.pianopro.app.ui.Gold, contentColor = Navy), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (stars.isEmpty()) "Empezar" else "Jugar", fontWeight = FontWeight.Bold)
            }
        }
        game.Options()
        for (w in game.rows) SectionCard {
            Text(w.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (l in w.items) {
                    val got = stars[l.id] ?: 0
                    val label: @Composable () -> Unit = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${l.number} · ${l.speed.label}", maxLines = 1)
                            Text(if (got > 0) "★".repeat(got) + "☆".repeat(3 - got) else if (l.number > next.number) "🔒" else "☆☆☆", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    val open = { if (got > 0 || l.number <= next.number) play(l) else skip = l }
                    val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    if (l.number == next.number) Button(onClick = open, modifier = Modifier.weight(1f), contentPadding = pad) { label() }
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
