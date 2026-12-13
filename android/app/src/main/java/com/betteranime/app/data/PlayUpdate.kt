package com.betteranime.app.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Atualizações pelo Google Play (única forma permitida para apps publicados lá).
 * - Obrigatória: fluxo IMEDIATO (tela cheia do Play; o app só continua depois de instalar).
 * - Opcional: fluxo FLEXÍVEL (baixa em segundo plano e pede para reiniciar).
 * Quem decide se é obrigatória é o painel (update_required + versão) ou a prioridade 4–5 do Play.
 */
object PlayUpdate {
    /** Atualização flexível já baixada, esperando o usuário reiniciar. */
    var downloaded by mutableStateOf(false)
        private set
    /** Progresso (0–100) do download flexível; null quando não há download. */
    var progress by mutableStateOf<Int?>(null)
        private set

    private var manager: AppUpdateManager? = null
    private var listening = false

    private fun manager(context: Context): AppUpdateManager =
        manager ?: AppUpdateManagerFactory.create(context.applicationContext).also { manager = it }

    private val listener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                val total = state.totalBytesToDownload()
                progress = if (total > 0) (state.bytesDownloaded() * 100 / total).toInt() else 0
            }
            InstallStatus.DOWNLOADED -> { progress = null; downloaded = true }
            InstallStatus.FAILED, InstallStatus.CANCELED -> progress = null
            else -> Unit
        }
    }

    /** Consulta o Play. Retorna null se o app não veio do Play ou se o Play não respondeu. */
    suspend fun info(context: Context): AppUpdateInfo? = suspendCancellableCoroutine { cont ->
        runCatching {
            manager(context).appUpdateInfo
                .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        }.onFailure { if (cont.isActive) cont.resume(null) }
    }

    fun available(info: AppUpdateInfo?): Boolean =
        info?.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE

    /** Prioridade 4 ou 5 definida no envio ao Play também torna a atualização obrigatória. */
    fun highPriority(info: AppUpdateInfo?): Boolean = (info?.updatePriority() ?: 0) >= 4

    /** Abre a tela de atualização imediata do Play. Falso se não foi possível. */
    fun startImmediate(context: Context, info: AppUpdateInfo?, launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean {
        if (info == null) return false
        val resumable = info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
        if (!resumable && !(available(info) && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE))) return false
        return runCatching {
            manager(context).startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build())
        }.getOrDefault(false)
    }

    /** Começa o download flexível. Falso se o Play não permitir (aí abre a página da loja). */
    fun startFlexible(context: Context, info: AppUpdateInfo?, launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean {
        if (info == null || !available(info) || !info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) return false
        if (!listening) { manager(context).registerListener(listener); listening = true }
        return runCatching {
            manager(context).startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build())
        }.getOrDefault(false)
    }

    /** Ao voltar para o app: retoma a imediata interrompida e detecta flexível já baixada. */
    fun onResume(info: AppUpdateInfo?) {
        if (info?.installStatus() == InstallStatus.DOWNLOADED) downloaded = true
    }

    /** Instala a atualização flexível baixada (o app reinicia). */
    fun completeFlexible(context: Context) { runCatching { manager(context).completeUpdate() } }

    /** Plano B: página do app na Play Store. */
    fun openStore(context: Context) {
        val pkg = context.packageName
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).setPackage("com.android.vending")
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
        listOf(market, web).forEach { intent ->
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
    }
}
