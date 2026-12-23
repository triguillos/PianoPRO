package com.pianopro.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pianopro.core.curriculum.TheoryFigures

/** Dibujos de teoría ya leídos de assets (se reutilizan al volver a la misma clase). */
private object TheoryBitmaps {
    private val cache = HashMap<String, ImageBitmap?>()
    fun get(ctx: android.content.Context, asset: String): ImageBitmap? = synchronized(cache) {
        cache.getOrPut(asset) { runCatching { ctx.assets.open(asset).use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull() }
    }
}

/** Un dibujo de teoría (ver [TheoryFigures]) a todo el ancho de la tarjeta, como mucho 640 dp. Si falta el fichero no muestra nada. */
@Composable
fun TheoryFigure(id: String) {
    val fig = TheoryFigures.all[id] ?: return
    val ctx = LocalContext.current
    val bmp = remember(id) { TheoryBitmaps.get(ctx, fig.asset) } ?: return
    Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
        Image(bmp, contentDescription = fig.caption, contentScale = ContentScale.FillWidth, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth())
    }
}
