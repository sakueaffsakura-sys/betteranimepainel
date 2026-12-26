package com.betteranime.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.Net
import kotlinx.coroutines.delay

/**
 * Faixa no topo quando a internet cai ("Sem internet") e, por 2 s, quando volta ("Conectado de novo").
 * As telas e o player tentam de novo sozinhos quando a conexão volta.
 */
@Composable
fun OfflineBar() {
    val online = Net.online
    var wasOffline by remember { mutableStateOf(false) }
    var back by remember { mutableStateOf(false) }
    LaunchedEffect(online) {
        if (!online) { wasOffline = true; back = false }
        else if (wasOffline) { back = true; delay(2_000); back = false; wasOffline = false }
    }
    AnimatedVisibility(!online || back, enter = expandVertically(), exit = shrinkVertically()) {
        Row(Modifier.fillMaxWidth().background(if (online) Color(0xFF1F7A45) else Color(0xFF8A2430)).statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center) {
            Icon(if (online) Icons.Outlined.Wifi else Icons.Outlined.CloudOff, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (online) "Conectado de novo" else "Sem internet — mostrando o que já está salvo",
                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}
