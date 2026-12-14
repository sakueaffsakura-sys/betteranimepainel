package com.betteranime.app.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Pedido de avaliação na Play Store.
 *
 * O Google não informa ao app quem avaliou. Por isso o app guarda a resposta da própria pessoa:
 * quem toca em "Avaliar agora" ou "Já avaliei" fica marcado na conta (profiles.rated_app_at) e nunca
 * mais é perguntado, nem em outro aparelho nem depois de reinstalar.
 *
 * Quem ainda não avaliou vê o pedido 5 dias depois de instalar o app. Tocando em "Agora não",
 * o pedido volta depois de mais 5 dias, no máximo 3 vezes no total.
 * Sem perguntas antes ("está gostando?") e sem recompensa, como pede a política do Google Play.
 */
object RatePrompt {
    private const val PREFS = "rate_prompt"
    private const val DAY = 24 * 60 * 60 * 1000L
    private const val WAIT_DAYS = 5
    private const val MAX_ASKS = 3
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var checkedThisSession = false

    enum class Answer { RATE, ALREADY, LATER }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Uma verificação por abertura do app. true = mostrar o pedido agora. */
    suspend fun shouldAsk(context: Context): Boolean {
        if (checkedThisSession) return false
        checkedThisSession = true
        val p = prefs(context)
        if (p.getBoolean("rated", false)) return false
        val now = System.currentTimeMillis()
        val installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrDefault(now)
        if (now - installed < WAIT_DAYS * DAY) return false
        // A conta guarda a resposta: vale para outros aparelhos e para quem reinstalou o app.
        val server = Cloud.rateState()
        if (server?.rated == true) {
            p.edit().putBoolean("rated", true).apply()
            return false
        }
        val count = maxOf(p.getInt("count", 0), server?.count ?: 0)
        val last = maxOf(p.getLong("last", 0L), server?.lastPromptMillis ?: 0L)
        return count < MAX_ASKS && now - last >= WAIT_DAYS * DAY
    }

    fun answer(context: Context, answer: Answer) {
        val p = prefs(context)
        val count = p.getInt("count", 0) + 1
        val rated = answer != Answer.LATER
        p.edit().putInt("count", count).putLong("last", System.currentTimeMillis()).putBoolean("rated", rated).apply()
        scope.launch { Cloud.saveRateAnswer(rated, count) }
        if (answer == Answer.RATE) openStore(context)
    }

    /** Abre a página do app na Play Store (no app da Play Store; sem ele, no navegador). */
    private fun openStore(context: Context) {
        val id = context.packageName
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))
            .setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(market)
        } catch (_: ActivityNotFoundException) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
