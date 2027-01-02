package com.betteranime.app.ui.screens

import com.betteranime.app.ui.components.tvFieldEscape
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import android.widget.Toast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.produceState
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import com.betteranime.app.ui.components.CatalogPoster
import com.betteranime.app.ui.components.RemoteArt
import com.betteranime.app.ui.components.CatalogCover
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.HomeCatalog
import com.betteranime.app.data.DetailSource
import com.betteranime.app.data.SearchApiSource
import com.betteranime.app.data.SearchHit
import kotlinx.coroutines.delay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.Person
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.PageTitle
import com.betteranime.app.ui.components.StripedScreen
import com.betteranime.app.ui.theme.BAColors

@Composable
private fun InfoRow(label: String, value: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp, vertical = 8.dp)
            .background(Color(0xFF4B4D55), RoundedCornerShape(6.dp))
            .padding(12.dp)
    ) {
        Text(label, color = Color(0xFFA0A2AA), fontSize = 14.sp)
        Text(value, color = Color.White, fontSize = 18.sp)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp, vertical = 8.dp)
            .background(Color(0xFF4B4D55), RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun LibraryScreen(title: String, ids: List<CatalogRef>, onMenu: () -> Unit, onSearch: () -> Unit, onOpenAnime: (CatalogRef) -> Unit,
                  mangas: List<com.betteranime.app.data.Cloud.MangaCard> = emptyList(), onOpenManga: ((com.betteranime.app.data.Cloud.MangaCard) -> Unit)? = null) {
    // Favoritos: busca os mangás salvos do perfil (aparecem embaixo dos animes).
    if (onOpenManga != null) LaunchedEffect(com.betteranime.app.data.AppState.profileId) { MangaRepo.loadLibrary() }
    StripedScreen {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            BATopBar(onMenu, onSearch)
            Spacer(Modifier.height(16.dp))
            PageTitle(title)
            if (ids.isEmpty() && mangas.isEmpty()) {
                Text("Nenhuma obra nesta lista.", color = BAColors.TextDim, modifier = Modifier.padding(25.dp))
            } else {
                LazyVerticalGrid(columns = GridCells.Adaptive(118.dp),
                    contentPadding = PaddingValues(15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Com mangás salvos, separa em "Animes" e "Mangás".
                    if (mangas.isNotEmpty() && ids.isNotEmpty()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "h-animes") {
                        Text("ANIMES", color = Color.White, fontSize = 16.sp)
                    }
                    items(ids, key = { it.path }) { ref -> CatalogPoster(ref, onClick = { onOpenAnime(ref) }, expand = true) }
                    if (mangas.isNotEmpty()) {
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "h-mangas") {
                            Text("MANGÁS", color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = if (ids.isNotEmpty()) 10.dp else 0.dp))
                        }
                        items(mangas, key = { "m:" + it.slug }) { c -> MangaPoster(c, onClick = { onOpenManga?.invoke(c) }, expand = true) }
                    }
                }
            }
        }
    }
}

