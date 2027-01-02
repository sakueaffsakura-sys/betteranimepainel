package com.betteranime.app.ui.screens

import androidx.compose.material.icons.filled.WorkspacePremium
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betteranime.app.R
import com.betteranime.app.data.AppState

// Cores e medidas extraídas dos prints (densidade 2: 1 dp = 2 px).
private val AuthBg = Color(0xFF302C47)
private val NavStrip = Color(0xFF131218)
private val Navy = Color(0xFF123247)
private val HintGray = Color(0xFFA5A5A5)
private val MutedGray = Color(0xFF7F7F7F)
private val FieldDivider = Color(0xFFF2F2F2)
private val AuthBlue = Color(0xFF4A6AD9)
private val CursorTeal = Color(0xFF59C2B2)
private val ErrorRed = Color(0xFFD32F2F)
private val ButtonBrush = Brush.verticalGradient(listOf(Color(0xFF2F3FF7), Color(0xFF4A6AD9)))
private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val ButtonShape = RoundedCornerShape(10.dp)

@Composable
fun SplashScreen() {
    Box(Modifier.fillMaxSize().background(AuthBg), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.logo_ba_light), "Better Anime", Modifier.fillMaxWidth(0.65f).widthIn(max = 360.dp))
    }
}

private enum class AuthStep { WELCOME, LOGIN, REGISTER, PLANS, TV }

/** Boas-vindas → Login → Registro, como nos prints. A conta fica no servidor do Better Anime (a mesma do site). */
@Composable
fun AuthFlow() {
    // TV: abre direto no QR Code (digitar email e senha com o controle é ruim).
    val tv = com.betteranime.app.ui.components.Tv.isTv(LocalContext.current)
    val home = if (tv) AuthStep.TV else AuthStep.WELCOME
    var step by rememberSaveable { mutableStateOf(home) }
    when (step) {
        AuthStep.TV -> TvLoginScreen(onEmail = { step = AuthStep.LOGIN }, onPlans = { step = AuthStep.PLANS })
        AuthStep.WELCOME -> WelcomeScreen(onLogin = { step = AuthStep.LOGIN }, onPlans = { step = AuthStep.PLANS })
        AuthStep.PLANS -> VipLanding(onBack = { step = home }, onLogin = { step = AuthStep.LOGIN }, onRegister = { step = AuthStep.REGISTER })
        AuthStep.LOGIN -> {
            BackHandler { step = home }
            LoginForm(onRegister = { step = AuthStep.REGISTER })
        }
        AuthStep.REGISTER -> {
            BackHandler { step = AuthStep.LOGIN }
            RegisterForm(onBack = { step = AuthStep.LOGIN })
        }
    }
}

@Composable
private fun AuthFrame(content: @Composable BoxWithConstraintsScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(NavStrip)) {
        BoxWithConstraints(
            Modifier.fillMaxSize().navigationBarsPadding().imePadding().clipToBounds().background(AuthBg),
            content = content
        )
    }
}

/** Cabeçalho escuro com o título + painel branco. Com o teclado, o cabeçalho encolhe até o mínimo. */
@Composable
private fun AuthSheetScreen(title: String, sheetHeight: Dp, minHeader: Dp, content: @Composable ColumnScope.() -> Unit) {
    AuthFrame {
        val header = (maxHeight - sheetHeight).coerceAtLeast(minHeader)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(header), contentAlignment = Alignment.BottomStart) {
                Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 19.dp, bottom = 49.dp))
            }
            Column(
                Modifier.fillMaxWidth().heightIn(min = sheetHeight).background(Color.White, SheetShape)
                    .padding(top = 30.dp, start = 19.dp, end = 19.dp),
                content = content
            )
        }
    }
}

@Composable
private fun WelcomeScreen(onLogin: () -> Unit, onPlans: () -> Unit) {
    AuthFrame {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.568f).fillMaxWidth().padding(top = 33.dp), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.logo_ba_light), "Better Anime",
                    Modifier.fillMaxWidth(0.778f).widthIn(max = 360.dp), contentScale = ContentScale.Fit)
            }
            Column(
                Modifier.weight(0.432f).fillMaxWidth().background(Color.White, SheetShape)
                    .padding(start = 28.dp, end = 28.dp, top = 42.dp)
            ) {
                Text("Junte-se a nós!", color = Navy, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text("This application was built for Portuguese speakers only.", color = Color(0xFFFF0000),
                    fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(26.dp))
                Text("Entrar com a minha conta", color = MutedGray, fontSize = 13.5.sp)
                Spacer(Modifier.height(29.dp))
                Box(
                    Modifier.align(Alignment.End).width(140.5.dp).height(37.dp).clip(CircleShape)
                        .background(ButtonBrush).clickable(onClick = onLogin)
                ) {
                    Row(Modifier.fillMaxSize().padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Iniciar sessão", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onPlans).padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.WorkspacePremium, null, tint = Navy, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Conheça o VIP", color = Navy, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                val ctx = LocalContext.current
                Text("Política de privacidade", color = MutedGray, fontSize = 12.sp,
                    modifier = Modifier.clickable { Legal.open(ctx, Legal.PRIVACY) }.padding(vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun LoginForm(onRegister: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var user by rememberSaveable { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun submit() { if (busy) return; busy = true; scope.launch { error = AppState.signIn(user, pass); busy = false } }
    fun unavailable(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    AuthSheetScreen("Bem-vindo", sheetHeight = 544.5.dp, minHeader = 154.dp) {
        AuthField(
            label = "Email", hint = "seu@email.com", value = user,
            onValue = { user = it.trim().take(120); error = null },
            icon = { Image(painterResource(R.drawable.ic_auth_user), null) },
            imeAction = ImeAction.Next, email = true,
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) })
        )
        Spacer(Modifier.height(20.dp))
        AuthField(
            label = "Senha", hint = "Sua senha", value = pass,
            onValue = { pass = it.take(64); error = null },
            icon = { Image(painterResource(R.drawable.ic_auth_lock), null) },
            password = true, visible = show, onToggle = { show = !show },
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); submit() })
        )
        Spacer(Modifier.height(16.dp))
        Text("Esqueci minha senha...", color = MutedGray, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.End).padding(end = 10.dp)
                .clickable { unavailable("Peça a troca de senha ao administrador do Better Anime.") })
        Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
            error?.let { Text(it, color = ErrorRed, fontSize = 12.sp, textAlign = TextAlign.Center) }
        }
        FilledAuthButton(if (busy) "Entrando..." else "Iniciar sessão") { focus.clearFocus(); submit() }
        // Entrada com Google/Discord não existe no projeto: os ícones saíram para não parecerem botões quebrados.
        Spacer(Modifier.height(30.dp))
        Box(
            Modifier.fillMaxWidth().height(46.dp).clip(ButtonShape).border(1.dp, Color(0xFF302D40), ButtonShape)
                .clickable(onClick = onRegister),
            contentAlignment = Alignment.Center
        ) { Text("Registrar", color = AuthBlue, fontSize = 16.5.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun RegisterForm(onBack: () -> Unit) {
    val focus = LocalFocusManager.current
    var user by rememberSaveable { mutableStateOf("") }
    var mail by rememberSaveable { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun submit() {
        if (busy) return
        if (pass != confirm) { error = "As senhas não coincidem."; return }
        busy = true
        scope.launch { error = AppState.register(user, mail, pass); busy = false }
    }

    AuthSheetScreen("Registre-se!", sheetHeight = 598.5.dp, minHeader = 129.dp) {
        AuthField(
            label = "Nome de Usuário", hint = "Nome de usuário", value = user,
            onValue = { user = it.take(30); error = null },
            icon = { Image(painterResource(R.drawable.ic_auth_user), null) },
            imeAction = ImeAction.Next,
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) })
        )
        Spacer(Modifier.height(20.dp))
        AuthField(
            label = "Email", hint = "seu@email.com", value = mail,
            onValue = { mail = it.trim().take(120); error = null },
            icon = { Image(painterResource(R.drawable.ic_auth_user), null) },
            imeAction = ImeAction.Next, email = true,
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) })
        )
        Spacer(Modifier.height(20.dp))
        AuthField(
            label = "Senha", hint = "Sua senha", value = pass,
            onValue = { pass = it.take(64); error = null },
            icon = { Image(painterResource(R.drawable.ic_auth_lock), null) },
            password = true, visible = showPass, onToggle = { showPass = !showPass },
            imeAction = ImeAction.Next,
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) })
        )
        Spacer(Modifier.height(20.dp))
        AuthField(
            label = "Confirmar Senha", hint = "Confirmar senha", value = confirm,
            onValue = { confirm = it.take(64); error = null },
            icon = { Image(painterResource(R.drawable.ic_auth_lock), null) },
            password = true, visible = showConfirm, onToggle = { showConfirm = !showConfirm },
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); submit() })
        )
        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            error?.let { Text(it, color = ErrorRed, fontSize = 12.sp, textAlign = TextAlign.Center) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 1.5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            CircleArrow(forward = false, onClick = { focus.clearFocus(); onBack() })
            CircleArrow(forward = true, onClick = { focus.clearFocus(); submit() })
        }
    }
}

@Composable
private fun AuthField(
    label: String, hint: String, value: String, onValue: (String) -> Unit,
    icon: @Composable () -> Unit, imeAction: ImeAction, keyboardActions: KeyboardActions,
    password: Boolean = false, visible: Boolean = false, onToggle: () -> Unit = {}, email: Boolean = false
) {
    Text(label, color = Navy, fontSize = 17.sp)
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        icon()
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value, onValueChange = onValue, modifier = Modifier.weight(1f), singleLine = true,
            textStyle = TextStyle(color = Navy, fontSize = 14.sp),
            cursorBrush = SolidColor(CursorTeal),
            visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password) KeyboardType.Password else if (email) KeyboardType.Email else KeyboardType.Text,
                imeAction = imeAction, autoCorrect = false
            ),
            keyboardActions = keyboardActions,
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, color = HintGray, fontSize = 13.sp)
                    inner()
                }
            }
        )
        if (password) {
            Box(Modifier.size(40.dp).clickable(onClick = onToggle), contentAlignment = Alignment.CenterEnd) {
                Icon(if (visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    if (visible) "Ocultar senha" else "Mostrar senha", tint = MutedGray, modifier = Modifier.size(22.dp))
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(FieldDivider))
}

@Composable
private fun FilledAuthButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(46.5.dp).clip(ButtonShape).background(ButtonBrush).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun CircleArrow(forward: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).border(2.5.dp, AuthBlue, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(if (forward) Icons.AutoMirrored.Filled.ArrowForward else Icons.AutoMirrored.Filled.ArrowBack,
            if (forward) "Avançar" else "Voltar", tint = AuthBlue, modifier = Modifier.size(22.dp))
    }
}
