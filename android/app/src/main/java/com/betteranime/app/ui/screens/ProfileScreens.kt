package com.betteranime.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import androidx.compose.ui.graphics.asImageBitmap
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.launch

private val ScreenTop = Color(0xFF0D1426)
private val ScreenBottom = Color(0xFF07080D)
private val Ring = Color.White
private val BlueRing = Color(0xFF2A4CF0)
private val BlueButton = Color(0xFF0D2FA7)
private val BlueGlow = Color(0x400D2FA7)
/** Cor do anel de cada perfil, na ordem em que aparecem (igual ao site). */
private val RINGS = listOf(Color(0xFF35C6C1), Color(0xFFF08A4B), Color(0xFFE0607E), Color(0xFF9B7BF0), Color(0xFFF2C94C))

/** Foto redonda do perfil (vazia: ícone de pessoa). */
@Composable
fun ProfileAvatar(url: String, size: Dp, modifier: Modifier = Modifier, ring: Color = Ring, ringWidth: Dp = 3.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color(0xFF1C1C26)).border(ringWidth, ring, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        var bitmap by remember(url) { mutableStateOf(com.betteranime.app.data.AvatarImages.peek(url)) }
        var loading by remember(url) { mutableStateOf(bitmap == null && url.startsWith("https://")) }
        LaunchedEffect(url) { if (bitmap == null && url.startsWith("https://")) { bitmap = com.betteranime.app.data.AvatarImages.load(url); loading = false } }
        val b = bitmap
        when {
            b != null -> androidx.compose.foundation.Image(remember(b) { b.asImageBitmap() }, "Foto do perfil",
                Modifier.fillMaxSize().padding(ringWidth).clip(CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            loading -> CircularProgressIndicator(Modifier.size(size * 0.22f), color = Color(0xFF8E8E98), strokeWidth = 2.dp)
            else -> Icon(Icons.Filled.Person, "Sem foto", tint = Color(0xFF6E6E78), modifier = Modifier.fillMaxSize(0.6f))
        }
    }
}

private sealed interface ProfileStep {
    data object Pick : ProfileStep
    /** [pin]: senha já conferida do perfil (para trocar ou tirar sem pedir de novo). */
    data class Edit(val profile: Cloud.ViewerProfile?, val pin: String? = null) : ProfileStep
}

/** "Quem vai assistir?": escolher, criar, editar e apagar perfis. Cada perfil tem a sua lista. */
@Composable
fun ProfilesFlow() {
    // Vindo do "Mudar de perfil" do perfil: já abre em "Adicionar" ou em "Gerenciar".
    val start = remember { AppState.profileFlowStart.also { AppState.profileFlowStart = 0 } }
    var step by remember { mutableStateOf<ProfileStep>(if (start == 1) ProfileStep.Edit(null) else ProfileStep.Pick) }
    LaunchedEffect(Unit) { AppState.refreshProfiles(askOnStart = false) }
    when (val s = step) {
        ProfileStep.Pick -> ProfilePickScreen(
            startManaging = start == 2,
            onEdit = { p, pin -> step = ProfileStep.Edit(p, pin) },
            onAdd = { step = ProfileStep.Edit(null) },
            onClose = { AppState.choosingProfile = false }
        )
        is ProfileStep.Edit -> ProfileEditScreen(s.profile, s.pin, onDone = { step = ProfileStep.Pick })
    }
}

/** Primeira entrada depois da atualização (ou conta nova): cria o perfil principal. */
@Composable
fun ProfileSetupScreen() {
    val main = AppState.profiles.firstOrNull { it.isMain } ?: return
    ProfileEditScreen(main, null, setup = true, onDone = { AppState.choosingProfile = false })
}

@Composable
private fun ProfileBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ScreenTop, ScreenBottom)))) {
        // Brilhos azuis nos cantos (como no site).
        Box(Modifier.align(Alignment.TopStart).offset((-110).dp, (-110).dp).size(340.dp)
            .background(Brush.radialGradient(listOf(BlueGlow, Color.Transparent))))
        Box(Modifier.align(Alignment.BottomEnd).offset(110.dp, 110.dp).size(340.dp)
            .background(Brush.radialGradient(listOf(BlueGlow, Color.Transparent))))
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), content = content)
    }
}

/** O que fazer depois da senha do perfil (quando ele tem senha). */
private enum class AfterPin { Enter, Edit, Delete }

@Composable
private fun ProfilePickScreen(startManaging: Boolean = false, onEdit: (Cloud.ViewerProfile, String?) -> Unit, onAdd: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var managing by remember { mutableStateOf(startManaging) }
    var switching by remember { mutableStateOf<String?>(null) }
    var locked by remember { mutableStateOf<Pair<Cloud.ViewerProfile, AfterPin>?>(null) }
    var deleting by remember { mutableStateOf<Cloud.ViewerProfile?>(null) }
    var busyDelete by remember { mutableStateOf(false) }
    BackHandler { if (managing) managing = false else onClose() }
    val list = AppState.profiles.toList().ifEmpty {
        // Ainda sem resposta do servidor: mostra ao menos o perfil principal.
        listOf(Cloud.ViewerProfile(Cloud.userId.orEmpty(), AppState.displayName, AppState.avatarUrl))
    }
    fun enter(p: Cloud.ViewerProfile) = scope.launch {
        switching = p.id
        val error = AppState.switchProfile(p.id)
        switching = null
        if (error != null) Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
    }
    fun go(p: Cloud.ViewerProfile, next: AfterPin, pin: String?) {
        when (next) {
            AfterPin.Enter -> enter(p)
            AfterPin.Edit -> onEdit(p.copy(hasPin = pin != null), pin)
            AfterPin.Delete -> deleting = p
        }
    }
    fun open(p: Cloud.ViewerProfile, next: AfterPin) { if (p.hasPin) locked = p to next else go(p, next, null) }

    ProfileBackground {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(44.dp))
            Text(if (managing) "Gerenciar perfis" else "Quem vai assistir?", color = Color.White, fontSize = 28.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(if (managing) "Toque num perfil para editar o nome, a foto ou a senha." else "",
                color = Color(0x99FFFFFF), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.heightIn(min = 20.dp))
            Spacer(Modifier.height(30.dp))
            val cells = list.map<Cloud.ViewerProfile, Cloud.ViewerProfile?> { it } + if (list.size < 5) listOf(null) else emptyList()
            cells.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    row.forEach { p ->
                        Column(Modifier.width(112.dp).padding(horizontal = 4.dp).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (p == null) {
                                Box(Modifier.size(96.dp).clip(CircleShape).background(Color(0x73000000))
                                    .border(3.dp, BlueRing, CircleShape).clickable(onClick = onAdd), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Add, "Adicionar perfil", tint = Color.White, modifier = Modifier.size(48.dp))
                                }
                                Spacer(Modifier.height(12.dp))
                                Text("Adicionar novo", color = Color(0xD9FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            } else {
                                val index = list.indexOf(p)
                                val active = !managing && p.id == (AppState.profileId ?: Cloud.userId)
                                Box(Modifier.size(96.dp)) {
                                    Box(Modifier.size(96.dp).clip(CircleShape).clickable(enabled = switching == null) {
                                        open(p, if (managing) AfterPin.Edit else AfterPin.Enter)
                                    }) {
                                        ProfileAvatar(p.avatarUrl, 96.dp, ring = if (active) BlueRing else RINGS[index.coerceAtLeast(0) % RINGS.size],
                                            ringWidth = if (active) 3.5.dp else 2.5.dp)
                                    }
                                    val badge = Modifier.align(Alignment.BottomEnd).size(32.dp).clip(CircleShape)
                                        .background(Color(0xE62B2C34)).border(1.dp, Color(0x40FFFFFF), CircleShape)
                                    if (managing) Box(badge.clickable { open(p, if (p.isMain) AfterPin.Edit else AfterPin.Delete) }, contentAlignment = Alignment.Center) {
                                        if (p.isMain) Icon(Icons.Filled.Edit, "Editar ${p.name}", tint = Color.White, modifier = Modifier.size(16.dp))
                                        else Icon(Icons.Outlined.DeleteOutline, "Apagar ${p.name}", tint = Color.White, modifier = Modifier.size(18.dp))
                                    } else if (p.hasPin) Box(badge, contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Lock, "Perfil com senha", tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                    if (switching == p.id) CircularProgressIndicator(Modifier.align(Alignment.Center).size(30.dp), color = Color.White)
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(p.name, color = Color(0xD9FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.widthIn(min = 200.dp).height(48.dp).clip(RoundedCornerShape(24.dp)).border(2.dp, Color(0xE6FFFFFF), RoundedCornerShape(24.dp))
                    .clickable { managing = !managing }.padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center
            ) { Text(if (managing) "PRONTO" else "GERENCIAR PERFIS", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp) }
            if (!managing) {
                Spacer(Modifier.height(14.dp))
                TextButton(onClick = { AppState.choosingProfile = false; AppState.logout() }) {
                    Text("Sair da conta", color = Color(0xB3FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    locked?.let { (p, next) ->
        PinDialog(p, onDismiss = { locked = null }, onUnlocked = { pin -> locked = null; go(p, next, pin) })
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { if (!busyDelete) deleting = null },
            containerColor = Color(0xFF1B1B25),
            title = { Text("Apagar o perfil ${p.name}?", color = Color.White) },
            text = { Text("Os favoritos, completos e o histórico deste perfil serão apagados. Os outros perfis não mudam.", color = BAColors.TextSecondary) },
            confirmButton = {
                TextButton(enabled = !busyDelete, onClick = {
                    busyDelete = true
                    scope.launch {
                        val error = AppState.deleteProfile(p.id)
                        busyDelete = false; deleting = null
                        Toast.makeText(context, error ?: "Perfil apagado.", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    if (busyDelete) CircularProgressIndicator(Modifier.size(18.dp), color = Color(0xFFE5484D), strokeWidth = 2.dp)
                    else Text("Apagar", color = Color(0xFFE5484D))
                }
            },
            dismissButton = { TextButton(enabled = !busyDelete, onClick = { deleting = null }) { Text("Cancelar", color = BAColors.TextSecondary) } }
        )
    }
}

/** Pede a senha de 4 números do perfil. [onUnlocked] recebe a senha (ou null se foi tirada por "Esqueci a senha"). */
@Composable
internal fun PinDialog(profile: Cloud.ViewerProfile, onDismiss: () -> Unit, onUnlocked: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf("") }
    fun submit() {
        if (busy) return
        busy = true; error = null
        scope.launch {
            if (forgot) {
                val e = AppState.forgotProfilePin(profile.id, account)
                busy = false
                if (e == null) onUnlocked(null) else error = e
            } else {
                val e = AppState.unlockProfile(profile.id, pin)
                busy = false
                if (e == null) onUnlocked(pin) else { error = e; pin = "" }
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Color(0xFF1B1B25),
        title = { Text(if (forgot) "Esqueci a senha do perfil" else "Senha do perfil ${profile.name}", color = Color.White) },
        text = {
            Column {
                if (forgot) {
                    Text("Digite a senha da sua conta para tirar a senha deste perfil.", color = BAColors.TextSecondary, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    PinField(account, { account = it.take(64) }, "Senha da conta", digits = false, onDone = ::submit)
                } else {
                    PinField(pin, { v -> pin = v.filter(Char::isDigit).take(4); if (pin.length == 4) submit() }, "4 números", onDone = ::submit)
                }
                error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Color(0xFFFF7A8A), fontSize = 13.sp) }
                if (!forgot) TextButton(onClick = { forgot = true; error = null }, contentPadding = PaddingValues(0.dp)) {
                    Text("Esqueci a senha", color = BAColors.AccentLight, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = ::submit) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = BAColors.AccentLight, strokeWidth = 2.dp)
                else Text(if (forgot) "Tirar senha" else "Entrar", color = BAColors.AccentLight)
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancelar", color = BAColors.TextSecondary) } }
    )
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, hint: String, digits: Boolean = true, onDone: () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF12121A))
        .border(1.dp, Color(0xFF34344A), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(hint, color = Color(0xFF6E6E7A), fontSize = 16.sp)
        BasicTextField(value, onChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(color = Color.White, fontSize = 20.sp, letterSpacing = if (digits) 8.sp else 0.sp),
            cursorBrush = SolidColor(BAColors.AccentLight),
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = if (digits) androidx.compose.ui.text.input.KeyboardType.NumberPassword else androidx.compose.ui.text.input.KeyboardType.Password,
                imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }))
    }
}

@Composable
private fun ProfileEditScreen(profile: Cloud.ViewerProfile?, knownPin: String?, setup: Boolean = false, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(profile?.name.orEmpty()) }
    var avatar by remember { mutableStateOf(profile?.avatarUrl.orEmpty()) }
    var picking by remember { mutableStateOf(profile == null) }
    var saving by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    val hadPin = profile?.hasPin == true
    var pinOn by remember { mutableStateOf(hadPin) }
    var changingPin by remember { mutableStateOf(!hadPin) }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()

    if (picking) {
        AvatarPickerScreen(avatar, onPick = { avatar = it; picking = false }, onBack = { picking = false })
        return
    }
    if (!setup) BackHandler(onBack = onDone)
    ProfileBackground {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = if (setup) 20.dp else 6.dp, top = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!setup) IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White) }
                Text(when { setup -> "Crie seu perfil"; profile == null -> "Novo perfil"; else -> "Editar perfil" },
                    color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (setup) Text("Agora cada pessoa pode ter o seu perfil, com a própria lista de favoritos, completos e histórico. Escolha o nome e a foto do seu.",
                    color = BAColors.TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(22.dp))
                Box(Modifier.size(140.dp).clickable { picking = true }) {
                    ProfileAvatar(avatar, 140.dp)
                    Box(Modifier.align(Alignment.BottomEnd).size(40.dp).clip(CircleShape).background(BAColors.AccentLight)
                        .border(3.dp, ScreenBottom, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Edit, "Trocar foto", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.height(26.dp))
                Text("Nome do perfil", color = BAColors.TextDim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1B25))
                    .border(1.dp, Color(0xFF34344A), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    if (name.isEmpty()) Text("Ex.: Maria", color = Color(0xFF6E6E7A), fontSize = 16.sp)
                    BasicTextField(name, { name = it.take(30) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = Color.White, fontSize = 17.sp), cursorBrush = SolidColor(BAColors.AccentLight))
                }

                // ---------- Senha opcional ----------
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1B25)).clickable { pinOn = !pinOn; if (pinOn && !hadPin) changingPin = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, null, tint = BAColors.AccentLight, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Senha do perfil", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (pinOn) "Pede 4 números para entrar neste perfil" else "Opcional: sem senha, qualquer um da conta entra",
                            color = BAColors.TextDim, fontSize = 12.5.sp)
                    }
                    androidx.compose.material3.Switch(checked = pinOn, onCheckedChange = { pinOn = it; if (it && !hadPin) changingPin = true },
                        colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = BAColors.AccentLight, checkedThumbColor = Color.White))
                }
                if (pinOn && hadPin && !changingPin) {
                    TextButton(onClick = { changingPin = true }) { Text("Trocar a senha", color = BAColors.AccentLight) }
                }
                if (pinOn && changingPin) {
                    Spacer(Modifier.height(10.dp))
                    PinField(pin, { pin = it.filter(Char::isDigit).take(4) }, if (hadPin) "Nova senha (4 números)" else "Senha (4 números)")
                    Spacer(Modifier.height(8.dp))
                    PinField(pin2, { pin2 = it.filter(Char::isDigit).take(4) }, "Repita a senha")
                }
                if (!pinOn && hadPin) Text("A senha será tirada ao salvar.", color = BAColors.TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))

                Spacer(Modifier.height(26.dp))
                Box(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp))
                        .background(if (saving) BAColors.AccentLight.copy(alpha = 0.5f) else BAColors.AccentLight)
                        .clickable(enabled = !saving) {
                            val settingPin = pinOn && changingPin
                            if (settingPin && (pin.length != 4 || pin != pin2)) {
                                toast(if (pin.length != 4) "A senha precisa de 4 números." else "As senhas não são iguais."); return@clickable
                            }
                            saving = true
                            scope.launch {
                                var error = if (profile == null) AppState.createProfile(name, avatar) else AppState.editProfile(profile.id, name, avatar)
                                val id = profile?.id ?: AppState.profiles.lastOrNull()?.id
                                if (error == null && id != null) {
                                    if (settingPin) error = AppState.setProfilePin(id, pin, knownPin)
                                    else if (!pinOn && hadPin) error = AppState.setProfilePin(id, "", knownPin)
                                }
                                saving = false
                                if (error == null) onDone() else toast(error)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (saving) CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.5.dp)
                    else Text(when { setup -> "Continuar"; profile == null -> "Criar perfil"; else -> "Salvar" },
                        color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                if (!setup && profile != null && !profile.isMain) {
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { askDelete = true }, enabled = !saving) { Text("Apagar perfil", color = Color(0xFFFF7A8A), fontSize = 16.sp) }
                }
                if (!setup && profile?.isMain == true) {
                    Spacer(Modifier.height(14.dp))
                    Text("Este é o perfil principal da conta e não pode ser apagado.", color = BAColors.TextDim, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (askDelete && profile != null) AlertDialog(
        onDismissRequest = { askDelete = false },
        title = { Text("Apagar o perfil ${profile.name}?") },
        text = { Text("Os favoritos, completos e o histórico deste perfil serão apagados. Os outros perfis não mudam.") },
        confirmButton = {
            TextButton(onClick = {
                askDelete = false; saving = true
                scope.launch {
                    val error = AppState.deleteProfile(profile.id)
                    saving = false
                    if (error == null) onDone() else toast(error)
                }
            }) { Text("Apagar", color = Color(0xFFE5484D)) }
        },
        dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Cancelar") } }
    )
}

/** "Seleção de avatar": a foto escolhida no topo com Cancelar e Salvar, e as colunas de fotos do painel em fileiras. */
@Composable
fun AvatarPickerScreen(selected: String, onPick: (String) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var groups by remember { mutableStateOf<List<Cloud.AvatarGroup>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf(selected) }
    val changed = chosen.isNotBlank() && chosen != selected
    LaunchedEffect(attempt) {
        failed = false
        runCatching { Cloud.avatarGallery() }.onSuccess { groups = it }.onFailure { failed = true }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF24252C)).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            // ---------- Topo: foto escolhida, título, Cancelar e Salvar ----------
            Box(Modifier.fillMaxWidth().background(Color(0xFF2C2D35)).padding(start = 18.dp, end = 14.dp, top = 20.dp, bottom = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(chosen, 84.dp, ring = Color.Transparent, ringWidth = 0.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f).padding(end = 40.dp)) {
                        Text("Seleção de avatar", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Escolha seu avatar! Você pode mudá-lo a qualquer momento.", color = Color(0x99FFFFFF), fontSize = 13.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).border(2.dp, BlueRing, RoundedCornerShape(20.dp))
                                .clickable(onClick = onBack).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                                Text("Cancelar", color = Color(0xFF9DB2FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (changed) BlueButton else Color(0x1AFFFFFF))
                                .clickable(enabled = changed) { onPick(chosen) }.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                                Text("Salvar", color = if (changed) Color.White else Color(0x73FFFFFF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).size(38.dp).clip(CircleShape).border(2.dp, Color(0xCCFFFFFF), CircleShape)
                    .clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Fechar", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1AFFFFFF)))
            val g = groups
            when {
                g == null && !failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = BAColors.AccentLight) }
                g == null -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("Não foi possível carregar as fotos.", color = BAColors.TextDim)
                    TextButton(onClick = { attempt++ }) { Text("Tentar de novo", color = BAColors.AccentLight) }
                }
                g.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("Ainda não há fotos de perfil disponíveis.", color = BAColors.TextDim, textAlign = TextAlign.Center)
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
                    items(g, key = { it.name }) { group ->
                        Text(group.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 10.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(group.urls.withIndex().toList(), key = { (i, url) -> "$i:$url" }) { (_, url) ->
                                val on = url == chosen
                                Box(Modifier.size(82.dp)) {
                                    Box(Modifier.size(82.dp).clip(CircleShape).clickable { chosen = url }) {
                                        ProfileAvatar(url, 82.dp, ring = if (on) BlueRing else Color.Transparent, ringWidth = if (on) 3.dp else 0.dp)
                                    }
                                    if (on) Box(Modifier.align(Alignment.BottomEnd).size(28.dp).clip(CircleShape).background(BlueRing)
                                        .border(2.dp, Color(0xFF24252C), CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Check, "Selecionada", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
