package com.betteranime.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.ScheduleEntry
import com.betteranime.app.data.ScheduleSource
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.PageTitle
import com.betteranime.app.ui.components.StripedScreen
import com.betteranime.app.ui.theme.BAColors
import java.util.Calendar
import kotlin.math.abs
import kotlinx.coroutines.launch

private val weekDays = listOf("Domingo", "Segunda-feira", "Terça-feira", "Quarta-feira", "Quinta-feira", "Sexta-feira", "Sábado")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalendarScreen(onMenu: () -> Unit, onSearch: () -> Unit, onOpenRemote: (ScheduleEntry) -> Unit) {
    val context = LocalContext.current
    var week by remember { mutableStateOf(ScheduleSource.snapshot(context)) }
    LaunchedEffect(Unit) {
        week = ScheduleSource.load(context.applicationContext)
    }
    // A semana começa no domingo. O calendário abre no dia local do aparelho.
    val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1
    val pager = rememberPagerState(initialPage = today, pageCount = { 7 })
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        pager.scrollToPage(Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1)
    }

    StripedScreen {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            BATopBar(onMenu, onSearch)
            Spacer(Modifier.height(10.dp))
            PageTitle("Calendário")
            Spacer(Modifier.height(43.dp))

            // O dia e sua lista formam uma página única. A página central sobe
            // gradualmente conforme a posição real do gesto, sem saltos.
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 18.dp),
                pageSpacing = 6.dp,
                beyondViewportPageCount = 1,
                verticalAlignment = Alignment.Top
            ) { page ->
                Column(
                    Modifier.fillMaxWidth().graphicsLayer {
                        val distance = abs((pager.currentPage - page) + pager.currentPageOffsetFraction)
                            .coerceIn(0f, 1f)
                        translationY = 18.dp.toPx() * distance
                    }
                ) {
                    Text(
                        weekDays[page],
                        color = BAColors.DayTitle,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(18.dp))
                    Column(
                        Modifier.fillMaxWidth()
                            .weight(1f, fill = false)
                            .background(Color(0xFF292D37).copy(alpha = 0.86f), RoundedCornerShape(5.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 5.dp)
                    ) {
                        if (week.isNotEmpty()) {
                            val entries = week[page].orEmpty()
                            if (entries.isEmpty()) {
                                Text("Sem lançamentos", color = Color(0xFF8E8E98), fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 10.dp))
                            }
                            entries.forEach { a ->
                                ScheduleTitle(a.title) { onOpenRemote(a) }
                            }
                        } else {
                            Text("Programação indisponível", color = BAColors.TextDim, fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 10.dp))
                        }
                    }
                }
            }

            // Sete pontos; o branco passa suavemente de um para o outro
            // enquanto o usuário arrasta a página.
            Row(
                Modifier.fillMaxWidth().padding(bottom = 36.dp, top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterHorizontally)
            ) {
                repeat(7) { i ->
                    Box(
                        Modifier.size(20.dp)
                            .semantics {
                                contentDescription = weekDays[i]
                                selected = pager.currentPage == i
                            }
                            .clickable { scope.launch { pager.animateScrollToPage(i) } },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.size(10.dp)) {
                            drawCircle(Color(0xFF77777C))
                            val position = pager.currentPage + pager.currentPageOffsetFraction
                            val delta = position - i
                            val fraction = (1f - abs(delta)).coerceIn(0f, 1f)
                            if (fraction > 0f) {
                                val w = size.width * fraction
                                clipRect(
                                    left = if (delta >= 0f) size.width - w else 0f,
                                    right = if (delta >= 0f) size.width else w
                                ) { drawCircle(Color(0xFFF4F4F6)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleTitle(title: String, onClick: () -> Unit) {
    Text(
        title, color = Color(0xFFC8C8D0), fontSize = 14.sp,
        lineHeight = 19.sp,
        modifier = Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 9.dp)
    )
}
