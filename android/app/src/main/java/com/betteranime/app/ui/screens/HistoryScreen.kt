package com.betteranime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.WatchEntry
import com.betteranime.app.ui.components.BATopBar
import com.betteranime.app.ui.components.PageTitle
import com.betteranime.app.ui.components.StripedScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(onMenu: () -> Unit, onSearch: () -> Unit, onPlay: (WatchEntry) -> Unit) {
    val fmt = remember { SimpleDateFormat("dd 'de' MMMM yyyy", Locale("pt", "BR")) }
    StripedScreen {
        Column(Modifier.fillMaxSize()) {
            BATopBar(onMenu, onSearch)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
            ) {
                Spacer(Modifier.height(10.dp))
                PageTitle("Histórico", startPadding = 30)
                Spacer(Modifier.height(20.dp))
                if (AppState.history.isEmpty()) Text("Nenhum episódio no histórico.", color = com.betteranime.app.ui.theme.BAColors.TextDim, modifier = Modifier.padding(30.dp))
                Column(
                    Modifier
                        .padding(horizontal = 30.dp)
                        .clip(RoundedCornerShape(6.dp))
                ) {
                    AppState.history.toList().forEach { h ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF4B4D55))
                                .clickable { onPlay(h) }
                                .padding(start = 10.dp, end = 9.dp, top = 15.dp, bottom = 9.dp)
                        ) {
                            Text(
                                "${h.ref.title} - " + (if (h.episode.season > 1) "T${h.episode.season} " else "") + "Episódio %02d".format(h.episode.number),
                                color = Color.White, fontSize = 18.sp
                            )
                            Spacer(Modifier.height(22.dp))
                            Text(
                                fmt.format(Date(h.timeMillis)),
                                color = Color(0xFFA0A2AA), fontSize = 16.sp,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(1.5.dp).background(Color(0xFF6A6C74)))
                    }
                }
            }
        }
    }
}
