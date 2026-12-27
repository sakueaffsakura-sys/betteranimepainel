package com.betteranime.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.border
import androidx.compose.ui.focus.onFocusChanged
import com.betteranime.app.ui.components.tvFieldEscape
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.draw.blur
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.betteranime.app.ui.theme.BAColors
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.components.BATopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URL

// Cores padrão do app (azuis do Better Anime); layout no modelo de perfil com capa, foto à direita e números.
private val LabelBlue = BAColors.AccentLight
private val LabelDim = Color(0xFF8FA6E8)
private val FieldBg = Color(0xCC0E0F17)
private val ReadOnlyBg = Color(0xCC0B0B12)
private val FieldBorder = Color(0xFF2C3354)
private val FieldText = Color(0xFFEDEEF4)
private val HintText = Color(0xFFB9BBC6)
private val SaveBlueEnd = Color(0xFF2A4CF0)
private val PlusBlue = Color(0xFF2A8CF0)
private val AvatarRing = Color(0xFF3A3F55)
private val CoverTop = Color(0xFF1B2450)
private val CoverMid = Color(0xFF12121A)
private val DangerRed = Color(0xFFE5484D)
private val Gold = Color(0xFFF5C542)

@Composable
fun AccountScreen(onMenu: () -> Unit, onSearch: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(AppState.displayName) }
    var current by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var showGallery by remember { mutableStateOf(false) }
    var showBanners by remember { mutableStateOf(false) }
    var editMenu by remember { mutableStateOf(false) }
    // "Mudar de perfil" (setinha ao lado do nome), no modelo do TikTok.
    var switchSheet by remember { mutableStateOf(false) }
    if (switchSheet) ProfileSwitchSheet(onDismiss = { switchSheet = false })
    // 0 = fechado, 1 = digitar o código da TV, 2 = já abre a câmera para ler o QR.
    var tvDialog by remember { mutableIntStateOf(0) }
    if (tvDialog > 0) TvApproveDialog(onClose = { tvDialog = 0 }, scanFirst = tvDialog == 2)
    var headerPx by remember { mutableIntStateOf(0) }
    // Proporção do banner (largura/altura), para a capa acompanhar o tamanho da imagem, GIF ou vídeo.
    var bannerRatio by remember(AppState.bannerUrl) { mutableStateOf(knownBannerRatio(AppState.bannerUrl)) }
    // Som do banner em vídeo: começa ligado toda vez; o botão de som silencia só agora.
    var muted by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val nameFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Avisos ainda não vistos (o número no sino).
    var unread by remember { mutableIntStateOf(0) }
    LaunchedEffect(Cloud.userId) { unread = com.betteranime.app.data.NoticeStore.unread(context) }
    var savingBanner by remember { mutableStateOf(false) }
    var usedCode by remember { mutableStateOf<String?>(null) }
    var refCode by remember { mutableStateOf("") }
    var refBusy by remember { mutableStateOf(false) }
    LaunchedEffect(Cloud.userId) { usedCode = runCatching { Cloud.myReferral() }.getOrNull() }
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    // Atualiza nome/VIP/foto ao abrir a tela.
    LaunchedEffect(Unit) { AppState.refreshProfile(); if (name.isBlank()) name = AppState.displayName }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null || uploading) return@rememberLauncherForActivityResult
        uploading = true
        scope.launch {
            val jpeg = withContext(Dispatchers.IO) { runCatching { squareJpeg(context, uri) }.getOrNull() }
            val error = if (jpeg == null) "Não foi possível ler a imagem." else AppState.changeAvatar(jpeg)
            uploading = false
            toast(error ?: "Foto atualizada")
        }
    }

    // Seguindo / Seguidores e selo de verificado (mesmos números do perfil público).
    var card by remember { mutableStateOf<Cloud.MyCard?>(null) }
    LaunchedEffect(Cloud.userId) { card = Cloud.myCard() }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    fun copy(label: String, text: String) {
        if (text.isBlank()) return
        clipboard.setText(androidx.compose.ui.text.AnnotatedString(text)); toast("$label copiado")
    }

    Box(Modifier.fillMaxSize().background(BAColors.Background)) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(scroll).navigationBarsPadding()) {
            // ---------- Capa no modelo de perfil: banner (anima GIF), botões redondos, nome, números e foto ----------
            // A capa segue o tamanho do banner (como no TikTok): banner largo = capa baixa; alto = capa alta.
            val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
            val coverH = (bannerRatio?.let { screenW / it } ?: 300f).coerceIn(250f, 560f).dp
            val coverPx = with(androidx.compose.ui.platform.LocalDensity.current) { coverH.roundToPx() }
            Box(Modifier.fillMaxWidth().onSizeChanged { headerPx = it.height }) {
                val art = com.betteranime.app.data.Appearance.background
                Box(Modifier.fillMaxWidth().height(coverH)) {
                    // Capa: o banner escolhido (imagem, GIF ou vídeo com som); sem banner, a imagem de fundo do app.
                    if (AppState.bannerUrl.isNotBlank())
                        BannerArt(AppState.bannerUrl, Modifier.matchParentSize(), sound = !muted && !showBanners && !showGallery,
                            play = !com.betteranime.app.data.DataSaver.active,
                            active = !showBanners && scroll.value < coverPx, onRatio = { bannerRatio = it })
                    else if (art != null) Image(remember(art) { art.asImageBitmap() }, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                    else Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(CoverTop, CoverMid))))
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                        0f to BAColors.Background.copy(alpha = 0.35f), 0.25f to Color.Transparent,
                        0.6f to BAColors.Background.copy(alpha = 0.45f), 1f to BAColors.Background)))
                }
                Column(Modifier.fillMaxWidth().heightIn(min = coverH), verticalArrangement = Arrangement.SpaceBetween) {
                    // Topo: editar, VIP | avisos, adicionar amigo, menu.
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            RoundButton(Icons.Outlined.Edit, "Editar perfil") { editMenu = true }
                            androidx.compose.material3.DropdownMenu(expanded = editMenu, onDismissRequest = { editMenu = false },
                                containerColor = Color(0xFF1E2030)) {
                                MenuRow(Icons.Outlined.Wallpaper, "Trocar banner") { editMenu = false; showBanners = true }
                                MenuRow(Icons.Outlined.Face, "Trocar foto") { editMenu = false; showGallery = true }
                                MenuRow(Icons.Filled.Person, "Editar nome") {
                                    editMenu = false
                                    scope.launch { scroll.animateScrollTo(headerPx); runCatching { nameFocus.requestFocus() } }
                                }
                                MenuRow(Icons.Outlined.Public, "Ver meu perfil público") {
                                    editMenu = false; Cloud.userId?.let { com.betteranime.app.ui.SiteNav.open("/u/$it") }
                                }
                                MenuRow(Icons.Outlined.PersonAddAlt, "Convidar amigos") {
                                    editMenu = false
                                    Cloud.userId?.let { id ->
                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                            .putExtra(android.content.Intent.EXTRA_TEXT, "Vem assistir anime comigo no Better Anime! Entre por aqui e a gente vira amigo: https://betteranime.org/?convite=$id")
                                        runCatching { context.startActivity(android.content.Intent.createChooser(send, "Convidar amigos")) }
                                    }
                                }
                                MenuRow(Icons.Outlined.Tv, "Entrar na TV") { editMenu = false; tvDialog = 2 }
                                MenuRow(Icons.Outlined.Share, "Compartilhar meu perfil") {
                                    editMenu = false
                                    Cloud.userId?.let { id ->
                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                            .putExtra(android.content.Intent.EXTRA_TEXT, "Me segue no Better Anime: https://betteranime.org/u/$id")
                                        runCatching { context.startActivity(android.content.Intent.createChooser(send, "Compartilhar perfil")) }
                                    }
                                }
                            }
                        }
                        if (isVideoBanner(AppState.bannerUrl)) {
                            Spacer(Modifier.width(10.dp))
                            RoundButton(if (muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                if (muted) "Ligar o som do banner" else "Tirar o som do banner") { muted = !muted }
                        }
                        if (AppState.isVip) {
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.size(34.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFFFD45C), Color(0xFFE2A21B))))
                                .border(2.dp, Color(0xFFFFF1B8), CircleShape).clickable { com.betteranime.app.ui.SiteNav.vip() },
                                contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.WorkspacePremium, "Meu VIP", tint = Color(0xFF5A3A00), modifier = Modifier.size(19.dp))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Box {
                            RoundButton(Icons.Outlined.Notifications, "Avisos") { com.betteranime.app.ui.SiteNav.notices() }
                            if (unread > 0) Box(Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 2.dp).clip(RoundedCornerShape(6.dp))
                                .background(Color.White).padding(horizontal = 5.dp, vertical = 1.dp)) {
                                Text(if (unread > 99) "99+" else unread.toString(), color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        RoundButton(Icons.Outlined.PersonAddAlt, "Adicionar amigos") { com.betteranime.app.ui.SiteNav.open("/amigos") }
                        Spacer(Modifier.width(10.dp))
                        RoundButton(Icons.Filled.Menu, "Menu", onClick = onMenu)
                    }
                    Column(Modifier.fillMaxWidth().padding(top = 40.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            // Nome do perfil em uso; a setinha troca de perfil.
                            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { switchSheet = true }.padding(end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(AppState.profileName.ifBlank { AppState.displayName }, color = Color.White, fontSize = 31.sp,
                                    fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                if (card?.verified == true) { Spacer(Modifier.width(6.dp)); VerifiedBadge(22.dp) }
                                Icon(Icons.Filled.KeyboardArrowDown, "Mudar de perfil", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            val handle = com.betteranime.app.data.Privacy.handle(AppState.displayName)
                            Text(handle, color = Color(0xFFB9BCCB), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { copy("Usuário", handle) })
                        }
                        // Foto com o "+" para trocar e o balão VIP para quem é VIP.
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (AppState.isVip) {
                                Row(Modifier.offset(x = 6.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF2EEF0F7)).padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.WorkspacePremium, null, tint = Color(0xFFC98A0B), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("VIP", color = Color(0xFF1B1D2A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                            Box(Modifier.size(104.dp)) {
                                Box(
                                    // Moldura dourada para quem é VIP.
                                    Modifier.size(104.dp).clip(CircleShape)
                                        .then(if (AppState.isVip) Modifier.border(3.5.dp, Brush.sweepGradient(listOf(Color(0xFFFFE08A), Color(0xFFE2A21B), Color(0xFFFFF1B8), Color(0xFFE2A21B), Color(0xFFFFE08A))), CircleShape)
                                            else Modifier.border(3.dp, AvatarRing, CircleShape)).background(Color(0xFF1C1B22))
                                        .clickable(enabled = !uploading) { showGallery = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Avatar(AppState.profileAvatar)
                                    if (uploading) CircularProgressIndicator(Modifier.size(30.dp), color = Color.White, strokeWidth = 2.5.dp)
                                }
                                Box(
                                    Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(PlusBlue)
                                        .border(2.dp, BAColors.Background, CircleShape).clickable(enabled = !uploading) { showGallery = true },
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Filled.Add, "Trocar foto", tint = Color.White, modifier = Modifier.size(22.dp)) }
                            }
                        }
                    }
                    // Números: Seguindo, Seguidores e episódios assistidos (linha inteira: a foto não corta mais nenhum).
                    val watchedCount by remember { derivedStateOf { AppState.watched.values.sumOf { it.size } } }
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Stat(card?.following, "Seguindo") { com.betteranime.app.ui.SiteNav.open("/amigos") }
                        StatDivider()
                        Stat(card?.followers, "Seguidores") { com.betteranime.app.ui.SiteNav.open("/amigos") }
                        StatDivider()
                        Stat(watchedCount, "Assistidos") { com.betteranime.app.ui.SiteNav.history() }
                    }
                    Row(Modifier.padding(start = 20.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable { com.betteranime.app.ui.SiteNav.vip() }) { StatusChip() }
                        // Selo da equipe: Parceiro, Uploader ou Moderador.
                        card?.role?.takeIf { it.isNotBlank() }?.let { role ->
                            Spacer(Modifier.width(8.dp))
                            RoleChip(role)
                        }
                        if (savingBanner) {
                            Spacer(Modifier.width(10.dp))
                            CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                            Text("  Salvando banner…", color = Color(0xFFB9BCCB), fontSize = 12.sp)
                        }
                    }
                    }
                }
            }
            Box(Modifier.padding(horizontal = 22.dp).fillMaxWidth().height(1.dp).background(Color(0x33FFFFFF)))

            // ---------- Nível e conquistas ----------
            Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) { LevelCard(verified = card?.verified == true) }

            // ---------- Dados da conta ----------
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
                Spacer(Modifier.height(24.dp))
                Label(Icons.Filled.Person, "Usuário")
                Field(name, { name = it.take(30) }, "Nome de usuário", trailing = Icons.Outlined.ContentCopy, onTrailing = { copy("Nome", name) },
                    focus = nameFocus)
                Spacer(Modifier.height(22.dp))
                Label(Icons.Filled.Email, buildAnnotatedString { append("Email "); withStyle(SpanStyle(color = LabelDim)) { append("(privado)") } })
                PrivateEmailField(AppState.email, onCopy = { copy("Email", AppState.email) })
                Spacer(Modifier.height(22.dp))
                // Resgatar código (de parceiro): uma vez por conta.
                Label(Icons.Outlined.Redeem, "Resgatar código")
                if (usedCode != null) {
                    Field(usedCode.orEmpty(), {}, "Código", readOnly = true)
                    Text("Código já resgatado nesta conta. Obrigado pelo apoio!", color = Color(0xFF8E93A6), fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp))
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(refCode, { refCode = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(20) }, "Digite o código") }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.height(56.dp).clip(RoundedCornerShape(14.dp)).background(if (refCode.length >= 3 && !refBusy) SaveBlueEnd else Color(0x332A4CF0))
                        .clickable(enabled = refCode.length >= 3 && !refBusy) {
                            refBusy = true
                            scope.launch {
                                val r = runCatching { Cloud.useReferral(refCode) }.getOrElse { "Sem conexão. Tente de novo." }
                                refBusy = false
                                if (r.isBlank()) { usedCode = refCode; toast("Código $refCode resgatado!") } else toast(r)
                            }
                        }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        if (refBusy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Resgatar", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(22.dp))
                // Entrar na TV: lê o QR Code da TV ou digita o código que aparece nela.
                Label(Icons.Outlined.Tv, "Entrar na TV")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(Triple(Icons.Outlined.QrCodeScanner, "Escanear QR", 2), Triple(Icons.Outlined.Keyboard, "Digitar código", 1)).forEach { (ic, t, mode) ->
                        Row(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (mode == 2) SaveBlueEnd else Color(0xFF242734))
                            .clickable { tvDialog = mode }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(ic, null, tint = Color.White, modifier = Modifier.size(21.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(t, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text("Abra o Better Anime na TV: ela mostra o QR Code e o código.", color = Color(0xFF8E93A6), fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(26.dp))

                Text("Se pretende mudar a senha, preencha os seguintes campos:", color = Color(0xFFB4B8C8), fontSize = 14.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(12.dp))
                Field(current, { current = it.take(64) }, "Senha atual", leading = Icons.Filled.Lock, password = true)
                Spacer(Modifier.height(10.dp))
                Field(newPass, { newPass = it.take(64) }, "Nova senha", leading = Icons.Filled.Lock, password = true)
                Spacer(Modifier.height(10.dp))
                Field(confirm, { confirm = it.take(64) }, "Confirmar nova senha", leading = Icons.Filled.Lock, password = true)
                Spacer(Modifier.height(24.dp))

                Box(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.horizontalGradient(listOf(BAColors.Accent, SaveBlueEnd)))
                        .clickable(enabled = !saving) {
                            focus.clearFocus()
                            saving = true
                            scope.launch {
                                val changing = current.isNotEmpty() || newPass.isNotEmpty() || confirm.isNotEmpty()
                                val error = AppState.saveAccount(name, current, newPass, confirm)
                                saving = false
                                if (error == null) {
                                    current = ""; newPass = ""; confirm = ""
                                    toast(if (changing) "Senha alterada e perfil salvo" else "Perfil salvo")
                                } else toast(error)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (saving) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    else Text("Salvar alterações", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(28.dp))
                OutlineButton(Icons.Filled.Shield, "Política de privacidade", BAColors.AccentLight, Color(0x331A3190)) {
                    Legal.open(context, Legal.PRIVACY)
                }
                Spacer(Modifier.height(14.dp))
                OutlineButton(Icons.AutoMirrored.Filled.Logout, "Excluir minha conta", DangerRed, Color.Transparent) {
                    focus.clearFocus(); askDelete = true
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }

    // Banners da capa: só os liberados no painel.
    if (showBanners) androidx.compose.ui.window.Dialog(onDismissRequest = { showBanners = false },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BannerPickerScreen(AppState.bannerUrl, onPick = { url ->
            showBanners = false; savingBanner = true
            scope.launch {
                val error = AppState.setBanner(url)
                savingBanner = false
                toast(error ?: if (url.isBlank()) "Capa padrão de volta" else "Banner atualizado")
            }
        }, onBack = { showBanners = false })
    }
    // Fotos de perfil: só as liberadas no painel (por colunas).
    if (showGallery) androidx.compose.ui.window.Dialog(onDismissRequest = { showGallery = false },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        AvatarPickerScreen(AppState.profileAvatar, onPick = { url ->
            showGallery = false; uploading = true
            scope.launch {
                val p = AppState.currentProfile
                val error = AppState.editProfile(p?.id ?: Cloud.userId.orEmpty(), p?.name ?: AppState.displayName, url)
                uploading = false
                toast(error ?: "Foto atualizada")
            }
        }, onBack = { showGallery = false })
    }
    if (askDelete) {
        var pass by remember { mutableStateOf("") }
        var deleting by remember { mutableStateOf(false) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!deleting) askDelete = false },
            title = { Text("Excluir conta?") },
            text = {
                Column {
                    Text("Isso apaga para sempre sua conta, perfil, foto, biblioteca, histórico, comentários e avaliações. " +
                        "Não dá para desfazer. Os episódios baixados continuam no aparelho até você apagá-los.", fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Field(pass, { pass = it.take(64) }, "Sua senha", leading = Icons.Filled.Lock, password = true)
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(enabled = !deleting && pass.isNotEmpty(), onClick = {
                    deleting = true
                    scope.launch {
                        val error = AppState.deleteAccount(pass)
                        deleting = false
                        if (error == null) { askDelete = false; toast("Conta excluída") } else toast(error)
                    }
                }) { Text(if (deleting) "Excluindo…" else "Excluir", color = Color(0xFFE5484D)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(enabled = !deleting, onClick = { askDelete = false }) { Text("Cancelar") }
            }
        )
    }
}

/** Selo da equipe (Parceiro, Uploader ou Moderador). */
@Composable
internal fun RoleChip(role: String) {
    val (label, color, icon) = when (role) {
        "parceiro" -> Triple("PARCEIRO", Color(0xFF34D399), Icons.Outlined.Handshake)
        "uploader" -> Triple("UPLOADER", Color(0xFF60A5FA), Icons.Outlined.CloudUpload)
        else -> Triple("MODERADOR", Color(0xFFF472B6), Icons.Outlined.Shield)
    }
    Row(Modifier.clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.16f))
        .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** VIP (dourado, com a validade) ou Membro (azul do app). */
@Composable
private fun StatusChip() {
    val vip = AppState.isVip
    val until = AppState.vipUntil?.takeIf { vip }?.let {
        java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(it))
    }
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(if (vip) Color(0x33F5C542) else Color(0x401A3190))
            .border(1.dp, if (vip) Gold.copy(alpha = 0.6f) else BAColors.AccentLight.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (vip) Icons.Filled.WorkspacePremium else Icons.Outlined.PersonOutline, null, tint = if (vip) Gold else BAColors.AccentLight,
            modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(if (vip) "VIP" else "MEMBRO", color = if (vip) Gold else BAColors.AccentLight, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (until != null) Text("  ·  até $until", color = Color(0xFFD9C27A), fontSize = 12.sp)
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.padding(horizontal = 16.dp).width(1.dp).height(26.dp).background(Color(0x33FFFFFF)))
}

@Composable
private fun Stat(value: Int?, label: String, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 2.dp, horizontal = 2.dp)) {
        Text(value?.let { java.text.NumberFormat.getIntegerInstance(java.util.Locale("pt", "BR")).format(it) } ?: "–",
            color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = Color(0xFFB9BCCB), fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
}

/** Botão redondo translúcido do topo do perfil. */
@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x73101018)).border(1.dp, Color(0x33FFFFFF), CircleShape)
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(23.dp))
    }
}

@Composable
private fun MenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(text, color = Color.White, fontSize = 15.sp) },
        leadingIcon = { Icon(icon, null, tint = LabelBlue) }, onClick = onClick)
}

private fun dateBR(ms: Long) = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(ms))

@Composable
private fun Label(icon: androidx.compose.ui.graphics.vector.ImageVector, text: androidx.compose.ui.text.AnnotatedString) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = LabelBlue, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, color = LabelBlue, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Label(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) = Label(icon, androidx.compose.ui.text.AnnotatedString(text))

@Composable
private fun OutlineButton(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, color: Color, fill: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(14.dp)).background(fill)
            .border(2.dp, color, RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Campo com borda arredondada: ícone de cadeado nas senhas e botão de copiar no nome e no email. */
@Composable
private fun Field(
    value: String, onChange: (String) -> Unit, hint: String,
    leading: androidx.compose.ui.graphics.vector.ImageVector? = null,
    password: Boolean = false, readOnly: Boolean = false,
    trailing: androidx.compose.ui.graphics.vector.ImageVector? = null, onTrailing: () -> Unit = {},
    focus: androidx.compose.ui.focus.FocusRequester? = null
) {
    // TV: passar pelo campo com o controle não abre o teclado (abre ao apertar OK); borda branca mostra onde está.
    val tv = com.betteranime.app.data.Perf.tv
    var fieldFocused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(if (readOnly) ReadOnlyBg else FieldBg)
            .border(if (tv && fieldFocused) 3.dp else 1.5.dp, if (tv && fieldFocused) Color.White else FieldBorder, RoundedCornerShape(14.dp)).padding(start = if (leading != null) 14.dp else 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            Icon(leading, null, tint = LabelBlue, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(if (tv && fieldFocused && !readOnly) "$hint (aperte OK para digitar)" else hint, color = HintText, fontSize = 16.sp)
            BasicTextField(
                value = value, onValueChange = onChange, readOnly = readOnly, singleLine = true,
                modifier = Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                    .onFocusChanged { fieldFocused = it.isFocused }
                    .tvFieldEscape()
                    .semantics { contentDescription = hint },
                textStyle = TextStyle(color = FieldText, fontSize = 17.sp),
                cursorBrush = SolidColor(Color.White),
                visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text, autoCorrectEnabled = false,
                    showKeyboardOnFocus = !tv)
            )
        }
        if (trailing != null) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onTrailing), contentAlignment = Alignment.Center) {
                Icon(trailing, "Copiar", tint = LabelBlue, modifier = Modifier.size(24.dp))
            }
        } else Spacer(Modifier.width(10.dp))
    }
}

/**
 * Email protegido: aparece picado e borrado (de••••@g•••.com). O olho mostra o email inteiro
 * por 8 segundos e esconde sozinho; o botão de copiar copia o email certo.
 */
@Composable
private fun PrivateEmailField(email: String, onCopy: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(shown) { if (shown) { kotlinx.coroutines.delay(8_000); shown = false } }
    val masked = remember(email) { com.betteranime.app.data.Privacy.maskEmail(email) }
    val blur by androidx.compose.animation.core.animateDpAsState(if (shown) 0.dp else 3.dp, label = "blur")
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(ReadOnlyBg)
            .border(1.5.dp, FieldBorder, RoundedCornerShape(14.dp)).padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (shown) email else masked, color = FieldText, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).then(if (blur > 0.dp) Modifier.blur(blur) else Modifier)
                .semantics { contentDescription = if (shown) "Email $email" else "Email escondido" })
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { shown = !shown }, contentAlignment = Alignment.Center) {
            Icon(if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                if (shown) "Esconder email" else "Mostrar email", tint = LabelBlue, modifier = Modifier.size(23.dp))
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onCopy), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.ContentCopy, "Copiar email", tint = LabelBlue, modifier = Modifier.size(22.dp))
        }
    }
}

/** Foto do perfil. Troca na hora quando o link muda (antes guardava a foto antiga até fechar o app). */
@Composable
internal fun Avatar(url: String) {
    var bitmap by remember(url) { mutableStateOf(com.betteranime.app.data.AvatarImages.peek(url)) }
    LaunchedEffect(url) { if (bitmap == null && url.startsWith("https://")) bitmap = com.betteranime.app.data.AvatarImages.load(url) }
    val b = bitmap
    if (b != null) Image(remember(b) { b.asImageBitmap() }, "Foto de perfil", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Icon(Icons.Filled.Person, "Sem foto", tint = Color(0xFF6E6E78), modifier = Modifier.fillMaxSize(0.7f))
}

/** Recorta no centro, reduz para 256×256 e comprime em JPEG (fica com poucas dezenas de KB). */
private fun squareJpeg(context: android.content.Context, uri: Uri): ByteArray? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 256) sample *= 2
    val src = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val side = minOf(src.width, src.height)
    val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
    val scaled = Bitmap.createScaledBitmap(square, 256, 256, true)
    return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}
