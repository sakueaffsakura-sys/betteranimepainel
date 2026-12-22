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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Person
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
import com.betteranime.app.ui.components.StripedScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URL

// Cores e medidas tiradas do print da tela "Membro" (720 px de largura = 360 dp).
private val LabelBlue = Color(0xFF5DB8EE)
private val TitleBlue = Color(0xFF6EC3F2)
private val DimBlue = Color(0xFF3B6FD8)
private val FieldBg = Color(0xFF16151B)
private val ReadOnlyBg = Color(0xFF0E0E10)
private val PasswordBg = Color(0x3316151B)
private val FieldText = Color(0xFFD2D2D6)
private val HintText = Color(0xFFB9B9BE)
private val Divider = Color(0xFF55555C)
private val SaveBlue = Color(0xFF1E3796)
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

    StripedScreen {
        Column(Modifier.fillMaxSize().imePadding()) {
            BATopBar(onMenu, onSearch)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .navigationBarsPadding().padding(horizontal = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(16.dp))
                // Foto 94 dp com o ícone de edição sobreposto no canto superior direito.
                Box(Modifier.size(width = 112.dp, height = 112.dp)) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).size(94.dp).background(Color(0xFF1C1B22))
                            .clickable(enabled = !uploading) { showGallery = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Avatar(AppState.profileAvatar)
                        if (uploading) CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.5.dp)
                    }
                    // Ícone "editar": quadrado com lápis, como no print.
                    Box(
                        Modifier.align(Alignment.TopEnd).size(24.dp).border(1.6.dp, Color(0xFF8E8E95), RoundedCornerShape(3.dp))
                            .clickable(enabled = !uploading) { showGallery = true },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Outlined.Edit, "Trocar foto", tint = Color(0xFF9A9AA0), modifier = Modifier.size(17.dp).offset(x = 3.dp, y = (-3).dp)) }
                }
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth(0.79f).height(1.5.dp).background(Divider))
                Spacer(Modifier.height(10.dp))
                Text(if (AppState.isVip) "VIP" else "MEMBRO", color = if (AppState.isVip) Gold else TitleBlue, fontSize = 19.sp)
                AppState.vipUntil?.takeIf { AppState.isVip }?.let {
                    Text("Válido até " + java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(it)),
                        color = Color(0xFFB59A3E), fontSize = 11.sp)
                }
                Spacer(Modifier.height(22.dp))

                Text("Usuário", color = LabelBlue, fontSize = 14.5.sp, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Field(name, { name = it.take(30) }, "Nome de usuário", FieldBg)
                Spacer(Modifier.height(18.dp))

                Text(buildAnnotatedString {
                    append("Email ")
                    withStyle(SpanStyle(color = DimBlue)) { append("(não editável)") }
                }, color = LabelBlue, fontSize = 14.5.sp, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Field(AppState.email, {}, "Email", ReadOnlyBg, readOnly = true)
                Spacer(Modifier.height(36.dp))

                Text("Se pretende mudar a senha, preencha os seguintes campos:", color = LabelBlue, fontSize = 9.5.sp,
                    modifier = Modifier.fillMaxWidth().padding(start = 2.dp))
                Spacer(Modifier.height(8.dp))
                Field(current, { current = it.take(64) }, "Senha atual", PasswordBg, password = true)
                Spacer(Modifier.height(14.dp))
                Field(newPass, { newPass = it.take(64) }, "Nova senha", PasswordBg, password = true)
                Spacer(Modifier.height(14.dp))
                Field(confirm, { confirm = it.take(64) }, "Confirmar nova senha", PasswordBg, password = true)
                Spacer(Modifier.height(48.dp))

                Box(
                    Modifier.width(112.dp).height(37.dp).clip(RoundedCornerShape(6.dp)).background(SaveBlue)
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
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    else Text("Salvar", color = Color.White, fontSize = 15.sp)
                }
                Spacer(Modifier.height(36.dp))
                Box(Modifier.fillMaxWidth(0.79f).height(1.dp).background(Divider))
                Spacer(Modifier.height(16.dp))
                Text("Política de privacidade", color = LabelBlue, fontSize = 13.sp,
                    modifier = Modifier.clickable { Legal.open(context, Legal.PRIVACY) }.padding(6.dp))
                Spacer(Modifier.height(6.dp))
                Text("Excluir minha conta", color = Color(0xFFE5484D), fontSize = 13.sp,
                    modifier = Modifier.clickable { focus.clearFocus(); askDelete = true }.padding(6.dp))
                Spacer(Modifier.height(40.dp))
            }
        }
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
                    Field(pass, { pass = it.take(64) }, "Digite sua senha para confirmar", PasswordBg, password = true)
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

@Composable
private fun Field(
    value: String, onChange: (String) -> Unit, hint: String, bg: Color,
    password: Boolean = false, readOnly: Boolean = false
) {
    Box(
        Modifier.fillMaxWidth().height(if (password) 46.dp else 37.dp).background(bg, RoundedCornerShape(3.dp))
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) Text(hint, color = HintText, fontSize = 12.5.sp)
        BasicTextField(
            value = value, onValueChange = onChange, readOnly = readOnly, singleLine = true,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            textStyle = TextStyle(color = if (readOnly) Color(0xFFE6E6EA) else FieldText, fontSize = 12.5.sp),
            cursorBrush = SolidColor(Color.White),
            visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text, autoCorrect = false)
        )
    }
}

/** Foto do perfil (link do Supabase). Sem foto: ícone de pessoa. */
@Composable
internal fun Avatar(url: String) {
    val bitmap by produceState<Bitmap?>(AvatarCache.get(url), url) {
        if (value == null && url.startsWith("https://")) value = withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL(url).openConnection().apply { connectTimeout = 8000; readTimeout = 8000 }
                conn.getInputStream().use { BitmapFactory.decodeStream(it) }
            }.getOrNull()?.also { AvatarCache.put(url, it) }
        }
    }
    val b = bitmap
    if (b != null) Image(remember(b) { b.asImageBitmap() }, "Foto de perfil", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Icon(Icons.Filled.Person, "Sem foto", tint = Color(0xFF6E6E78), modifier = Modifier.fillMaxSize(0.7f))
}

private object AvatarCache {
    private var url = ""; private var bmp: Bitmap? = null
    fun get(u: String) = if (u == url) bmp else null
    fun put(u: String, b: Bitmap) { url = u; bmp = b }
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
