package com.betteranime.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.Appearance
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.ScheduleEntry
import com.betteranime.app.data.ScheduleSource
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.CatalogCover
import com.betteranime.app.ui.components.PageTitle
import com.betteranime.app.ui.components.StripedScreen
import com.betteranime.app.ui.theme.BAColors
import java.util.Calendar
import kotlinx.coroutines.launch

private val shortDays = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")
private val weekDays = listOf("Domingo", "Segunda-feira", "Terça-feira", "Quarta-feira", "Quinta-feira", "Sexta-feira", "Sábado")

/**
 * Calendário igual ao do site: abas redondas com os dias (o de hoje marcado "hoje"), e em cada dia a capa,
 * o título, "Episódio novo"/"Nova temporada" e o horário aproximado num selo com relógio.
 * Arrastar para o lado também troca de dia.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalendarScreen(onMenu: () -> Unit, onSearch: () -> Unit, onOpenRemote: (ScheduleEntry) -> Unit) {
    val context = LocalContext.current
    var week by remember { mutableStateOf(ScheduleSource.snapshot(context)) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try { week = ScheduleSource.load(context.applicationContext) } finally { loading = false }
    }
    // A semana começa no domingo. O calendário abre no dia local do aparelho.
    val today = remember { Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1 }
    val pager = rememberPagerState(initialPage = today, pageCount = { 7 })
    val scope = rememberCoroutineScope()
    // Destaque na cor do tema: vermelho no Natal, azul do app no resto do ano.
    val natal = Appearance.seasonal == "natal"
    val accent = if (natal) Color(0xFFD9363E) else Color(0xFF3B64E6)
    val chipBg = if (natal) Color(0x33D9363E) else Color(0x333B64E6)
    val chipText = if (natal) Color(0xFFFF9A96) else BAColors.AccentLight

    StripedScreen {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            BATopBar(onMenu, onSearch)
            Spacer(Modifier.height(10.dp))
            PageTitle("Calendário")
            Spacer(Modifier.height(18.dp))

            Column(
                Modifier.padding(horizontal = 12.dp).padding(bottom = 14.dp).weight(1f).fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1C1F2B).copy(alpha = 0.88f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            ) {
                // Abas dos dias: a selecionada fica cheia na cor de destaque.
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    shortDays.forEachIndexed { i, label ->
                        val selected = pager.targetPage == i
                        Row(
                            Modifier
                                .then(if (selected) Modifier.shadow(6.dp, CircleShape) else Modifier)
                                .clip(CircleShape)
                                .background(if (selected) accent else Color.Transparent)
                                .clickable { scope.launch { pager.animateScrollToPage(i) } }
                                .semantics {
                                    role = Role.Tab
                                    this.selected = selected
                                    contentDescription = weekDays[i] + if (i == today) ", hoje" else ""
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                label, color = if (selected) Color.White else Color(0xFFC9CBD6),
                                fontSize = 14.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                            if (i == today) {
                                Spacer(Modifier.width(5.dp))
                                Text("hoje", color = Color.White.copy(alpha = if (selected) 0.85f else 0.55f), fontSize = 10.5.sp)
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))

                HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    beyondViewportPageCount = 1,
                    verticalAlignment = Alignment.Top,
                ) { page ->
                    val entries = week[page].orEmpty()
                    when {
                        entries.isNotEmpty() -> LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 6.dp),
                        ) {
                            items(entries, key = { it.path }) { entry ->
                                ScheduleRow(entry, chipBg, chipText) { onOpenRemote(entry) }
                            }
                        }
                        loading && week.isEmpty() -> Message("Carregando…")
                        week.isEmpty() -> Message("Programação indisponível agora. Tente de novo mais tarde.")
                        else -> Message("Nenhum lançamento neste dia.")
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, color = BAColors.TextDim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp))
}

@Composable
private fun ScheduleRow(entry: ScheduleEntry, chipBg: Color, chipText: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CatalogCover(
            remember(entry.path, entry.imageUrl) { CatalogRef(entry.title, entry.path, imageUrl = entry.imageUrl) },
            Modifier.size(width = 48.dp, height = 70.dp).clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(if (entry.newSeason) "Nova temporada" else "Episódio novo", color = Color(0xFFA3A6B4), fontSize = 12.5.sp)
        }
        if (entry.time.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.clip(CircleShape).background(chipBg).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Schedule, contentDescription = null, tint = chipText, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(entry.time, color = chipText, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
