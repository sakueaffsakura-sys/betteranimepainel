package com.betteranime.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.RatePrompt
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.delay

/**
 * Pede, com gentileza, uma avaliação na Play Store para quem ainda não avaliou (regras em RatePrompt).
 * Só aparece na tela inicial, alguns segundos depois de abrir, nunca durante um episódio.
 */
@Composable
fun RateRequest(active: Boolean) {
    val context = LocalContext.current.applicationContext
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        delay(6_000)
        if (RatePrompt.shouldAsk(context)) show = true
    }
    if (!show) return
    fun answer(a: RatePrompt.Answer) { show = false; RatePrompt.answer(context, a) }
    AlertDialog(
        onDismissRequest = { answer(RatePrompt.Answer.LATER) },
        containerColor = BAColors.Surface,
        shape = RoundedCornerShape(16.dp),
        icon = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(5) { Icon(Icons.Filled.Star, null, tint = Color(0xFFFFC107)) }
            }
        },
        title = {
            Text("Pode nos ajudar com uma avaliação?", color = BAColors.TextPrimary, fontWeight = FontWeight.Bold,
                fontSize = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        },
        text = {
            Text("Você já usa o Better Anime há alguns dias. Se tiver um minutinho, por gentileza, deixe sua avaliação " +
                "na Play Store. Isso ajuda muito o app a crescer e a chegar a mais pessoas.",
                color = BAColors.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(
                    onClick = { answer(RatePrompt.Answer.RATE) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2F6BFF), contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()
                ) { Text("Avaliar agora", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { answer(RatePrompt.Answer.ALREADY) }) { Text("Já avaliei", color = BAColors.TextSecondary) }
                    TextButton(onClick = { answer(RatePrompt.Answer.LATER) }) { Text("Agora não", color = BAColors.TextDim) }
                }
            }
        }
    )
}
