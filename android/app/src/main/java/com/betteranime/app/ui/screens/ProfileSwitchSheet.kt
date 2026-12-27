package com.betteranime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.launch

private val SheetBg = Color(0xFF16171F)
private val RowPressed = Color(0xFF1F2130)
private val SubText = Color(0xFF8E93A6)
private val CheckBlue = Color(0xFF2A4CF0)

/**
 * "Mudar de perfil" (no modelo do "Mudar de conta" do TikTok): abre pela setinha ao lado do nome.
 * Lista os perfis da conta com o atual marcado, troca na hora (pede a senha se o perfil tiver),
 * e tem "Adicionar perfil" e "Gerenciar perfis".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSwitchSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var switching by remember { mutableStateOf<String?>(null) }
    var locked by remember { mutableStateOf<Cloud.ViewerProfile?>(null) }
    LaunchedEffect(Unit) { AppState.refreshProfiles(askOnStart = false) }
    val list = AppState.profiles.toList().ifEmpty {
        listOf(Cloud.ViewerProfile(Cloud.userId.orEmpty(), AppState.displayName, AppState.avatarUrl))
    }
    val currentId = AppState.profileId ?: Cloud.userId

    fun close(then: () -> Unit = {}) {
        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() }
    }
    fun enter(p: Cloud.ViewerProfile) {
        if (switching != null) return
        switching = p.id
        scope.launch {
            val error = AppState.switchProfile(p.id)
            switching = null
            if (error != null) Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            else close { Toast.makeText(context, "Assistindo como ${p.name}", Toast.LENGTH_SHORT).show() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = SheetBg,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text("Mudar de perfil", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp))
            list.forEach { p ->
                val current = p.id == currentId
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = switching == null) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        when {
                            current -> close()
                            p.hasPin -> locked = p
                            else -> enter(p)
                        }
                    }.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileAvatar(p.avatarUrl, 52.dp, ring = if (current) CheckBlue else Color(0xFF3A3F55), ringWidth = 2.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name.ifBlank { AppState.displayName }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = when {
                            p.isMain && current -> "Perfil principal · em uso"
                            p.isMain -> "Perfil principal"
                            current -> "Em uso"
                            else -> ""
                        }
                        if (sub.isNotEmpty()) Text(sub, color = SubText, fontSize = 13.sp, maxLines = 1)
                    }
                    when {
                        switching == p.id -> CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                        current -> Box(Modifier.size(24.dp).clip(CircleShape).background(CheckBlue), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Check, "Perfil em uso", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                        p.hasPin -> Icon(Icons.Filled.Lock, "Perfil com senha", tint = SubText, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (list.size < 5) Row(
                Modifier.fillMaxWidth().clickable(enabled = switching == null) {
                    close { AppState.profileFlowStart = 1; AppState.choosingProfile = true }
                }.padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(RowPressed).border(1.dp, Color(0xFF3A3F55), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text("Adicionar perfil", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
            Row(
                Modifier.fillMaxWidth().clickable(enabled = switching == null) {
                    close { AppState.profileFlowStart = 2; AppState.choosingProfile = true }
                }.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.ManageAccounts, null, tint = BAColors.AccentLight, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Gerenciar perfis", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Nome, foto, senha ou apagar perfil", color = SubText, fontSize = 12.5.sp)
                }
            }
        }
    }
    locked?.let { p ->
        PinDialog(p, onDismiss = { locked = null }, onUnlocked = { locked = null; enter(p.copy(hasPin = it != null)) })
    }
}
