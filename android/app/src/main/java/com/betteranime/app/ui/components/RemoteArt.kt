package com.betteranime.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.ArtCache
import com.betteranime.app.ui.theme.BAColors

@Composable
fun RemoteArt(url: String, title: String, modifier: Modifier = Modifier, skeleton: Boolean = false) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(ArtCache.peek(url)) }
    var loading by remember(url) { mutableStateOf(bitmap == null && url.isNotBlank()) }
    LaunchedEffect(url) {
        if (bitmap == null && url.isNotBlank()) bitmap = ArtCache.load(context.applicationContext, url)
        loading = false
    }
    Box(modifier.background(BAColors.Surface), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) Image(remember(image) { image.asImageBitmap() }, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (loading && (skeleton || com.betteranime.app.data.Perf.lite)) ArtworkSkeleton(Modifier.fillMaxSize())
        else if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else Text("Imagem indisponível", color = BAColors.TextDim, fontSize = 10.sp)
    }
}


/** Cartões de obras resolvem a capa por ID quando o catálogo não enviou a URL. */
@Composable
internal fun CatalogCover(ref: com.betteranime.app.data.CatalogRef, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val source = com.betteranime.app.data.CatalogPosterSource
    var bitmap by remember(ref.path, ref.title, ref.imageUrl) {
        mutableStateOf<Bitmap?>(ArtCache.peek(source.snapshot(context, ref)))
    }
    var loading by remember(ref.path, ref.title, ref.imageUrl) { mutableStateOf(bitmap == null) }
    LaunchedEffect(ref.path, ref.title, ref.imageUrl) {
        try {
            if (bitmap == null) bitmap = source.load(context.applicationContext, ref)
        } finally { loading = false }
    }
    Box(modifier.background(BAColors.Surface), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) Image(remember(image) { image.asImageBitmap() }, ref.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (loading) ArtworkSkeleton(Modifier.fillMaxSize())
        else Text("Imagem indisponível", color = BAColors.TextDim, fontSize = 10.sp)
    }
}
