package com.betteranime.app.ui.screens
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.HomeCatalog
import com.betteranime.app.ui.components.*
import com.betteranime.app.ui.theme.BAColors

@Composable
fun SeasonScreen(onMenu: () -> Unit, onSearch: () -> Unit, onOpenAnime: (CatalogRef) -> Unit) {
    val context = LocalContext.current
    var data by remember { mutableStateOf(HomeCatalog.initial(context)) }
    LaunchedEffect(Unit) { data = HomeCatalog.refresh(context.applicationContext) }
    val entries = data.releases.mapNotNull { r -> r.detailPath?.let { CatalogRef(r.title, it, imageUrl = r.imageUrl) } }.distinctBy { it.path }
    StripedScreen {
        Column(Modifier.fillMaxSize()) {
            BATopBar(onMenu, onSearch)
            Spacer(Modifier.height(12.dp))
            PageTitle("Temporada")
            Text("Obras dos lançamentos disponíveis", color = BAColors.TextDim, modifier = Modifier.padding(15.dp))
            if (entries.isEmpty()) Text(data.status, color = BAColors.TextDim, modifier = Modifier.padding(15.dp))
            LazyVerticalGrid(GridCells.Adaptive(108.dp), modifier = Modifier.weight(1f).navigationBarsPadding(),
                contentPadding = PaddingValues(15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(entries, key = { it.path }) { ref -> CatalogPoster(ref, onClick = { onOpenAnime(ref) }, expand = true) }
            }
        }
    }
}
