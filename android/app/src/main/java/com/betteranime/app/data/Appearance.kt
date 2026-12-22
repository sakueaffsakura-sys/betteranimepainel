package com.betteranime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.security.MessageDigest

/**
 * Fundo e logo definidos no painel (aba Aparência).
 * As imagens ficam salvas no aparelho: na próxima abertura aparecem na hora, sem esperar a rede.
 * Sem imagem configurada, o app usa o fundo listrado desenhado em código e o logo embutido.
 */
object Appearance {
    var background by mutableStateOf<Bitmap?>(null); private set
    var logo by mutableStateOf<Bitmap?>(null); private set
    var dim by mutableStateOf(0.35f); private set
    var stripeColor by mutableStateOf(Color(0xFF1B3A6B)); private set
    /** Tema sazonal ligado no painel ("natal" = neve caindo) e quantidade de flocos. */
    var seasonal by mutableStateOf("none"); private set
    /** O tema de Natal só vale em dezembro: em janeiro desliga sozinho (o painel também é zerado em 1º de janeiro). */
    private fun seasonFor(theme: String) =
        if (theme == "natal" && java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) != java.util.Calendar.DECEMBER) "none" else theme
    var snowAmount by mutableStateOf(40); private set
    /** Preferência do usuário (Definições): pode desligar a neve no próprio aparelho. */
    var snowEnabledByUser by mutableStateOf(true); private set
    private var prefs: android.content.SharedPreferences? = null
    fun setSnowEnabled(value: Boolean) { snowEnabledByUser = value; prefs?.edit()?.putBoolean("snow_user", value)?.apply() }
    private var bgUrl = ""
    private var logoUrl = ""
    private var loaded = false

    /** Lê o que ficou salvo da última vez (chamado na abertura, antes da primeira tela). */
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        bgUrl = p.getString("bg", "").orEmpty()
        logoUrl = p.getString("logo", "").orEmpty()
        dim = p.getFloat("dim", 0.35f)
        prefs = p
        seasonal = seasonFor(p.getString("seasonal", "none") ?: "none")
        snowAmount = p.getInt("snow", 40)
        snowEnabledByUser = p.getBoolean("snow_user", true)
        stripeColor = parseColor(p.getString("stripe", "")) ?: stripeColor
        val screen = context.resources.displayMetrics
        // Decodifica fora da thread principal: não atrasa a abertura do app.
        val app = context.applicationContext
        Thread {
            if (bgUrl.isNotBlank()) decode(file(app, bgUrl), maxOf(screen.widthPixels, screen.heightPixels))?.let { background = it }
            if (logoUrl.isNotBlank()) decode(file(app, logoUrl), 900)?.let { logo = it }
        }.apply { priority = Thread.NORM_PRIORITY - 1 }.start()
    }

    /** Aplica a configuração do painel; baixa só o que mudou. */
    suspend fun apply(context: Context, cfg: Cloud.Config) = withContext(Dispatchers.IO) {
        init(context)
        val p = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val newDim = (cfg.bgDim / 100f).coerceIn(0f, 0.85f)
        val newStripe = parseColor(cfg.stripeColor)
        if (newDim != dim) dim = newDim
        val theme = seasonFor(cfg.seasonalTheme)
        if (theme != seasonal) seasonal = theme
        if (cfg.snowAmount != snowAmount) snowAmount = cfg.snowAmount.coerceIn(10, 100)
        if (newStripe != null && newStripe != stripeColor) stripeColor = newStripe
        val screen = context.resources.displayMetrics
        if (cfg.bgImageUrl != bgUrl) {
            val bmp = if (cfg.bgImageUrl.isBlank()) null else download(context, cfg.bgImageUrl)?.let { decode(it, maxOf(screen.widthPixels, screen.heightPixels)) }
            if (cfg.bgImageUrl.isBlank() || bmp != null) { cleanup(context, bgUrl); bgUrl = cfg.bgImageUrl; background = bmp }
        }
        if (cfg.logoUrl != logoUrl) {
            val bmp = if (cfg.logoUrl.isBlank()) null else download(context, cfg.logoUrl)?.let { decode(it, 900) }
            if (cfg.logoUrl.isBlank() || bmp != null) { cleanup(context, logoUrl); logoUrl = cfg.logoUrl; logo = bmp }
        }
        p.edit().putString("bg", bgUrl).putString("logo", logoUrl).putFloat("dim", dim).putString("stripe", cfg.stripeColor)
            .putString("seasonal", seasonal).putInt("snow", snowAmount).apply()
    }

    private fun parseColor(hex: String?): Color? = runCatching {
        val h = hex.orEmpty().trim().removePrefix("#")
        if (h.length != 6) return null
        Color(0xFF000000 or h.toLong(16))
    }.getOrNull()

    private fun file(context: Context, url: String): File {
        val name = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "appearance").apply { mkdirs() }, name)
    }

    private fun cleanup(context: Context, url: String) { if (url.isNotBlank()) file(context, url).delete() }

    private fun download(context: Context, url: String): File? = runCatching {
        if (!url.startsWith("https://")) return null
        val target = file(context, url)
        if (target.isFile && target.length() > 0) return target
        val conn = URL(url).openConnection().apply { connectTimeout = 10_000; readTimeout = 20_000 }
        val tmp = File(target.parentFile, target.name + ".tmp")
        conn.getInputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
        if (tmp.length() > 6L * 1024 * 1024) { tmp.delete(); return null }
        tmp.renameTo(target); target
    }.getOrNull()

    /** Decodifica reduzindo para o tamanho da tela (não carrega uma foto 4K inteira na memória). */
    private fun decode(file: File, maxSide: Int): Bitmap? = runCatching {
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}
