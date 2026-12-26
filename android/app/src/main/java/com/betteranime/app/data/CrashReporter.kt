package com.betteranime.app.data

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.io.File

/**
 * Relatório de falhas do próprio app (sem Firebase): quando o app fecha sozinho, guarda o erro no
 * celular e, na próxima abertura com internet, manda para o painel (aba Falhas), agrupado pelo lugar do erro.
 * Guarda no máximo 10 falhas esperando envio.
 */
object CrashReporter {
    @Volatile var screen: String = ""
    private var dir: File? = null

    fun install(context: Context) {
        if (dir != null) return
        val d = File(context.filesDir, "falhas").apply { mkdirs() }
        dir = d
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching { save(d, e, thread.name) }
            previous?.uncaughtException(thread, e)
        }
    }

    private fun save(d: File, e: Throwable, thread: String) {
        val root = generateSequence(e) { it.cause }.last()
        val stack = android.util.Log.getStackTraceString(e).take(6000)
        // Assinatura: tipo do erro + primeira linha do código do app (mesmo erro no mesmo lugar = um grupo só).
        val where = (root.stackTrace + e.stackTrace).firstOrNull { it.className.startsWith("com.betteranime") }
        val signature = root.javaClass.simpleName + "@" + (where?.let { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" } ?: "?")
        val o = JSONObject()
            .put("version", "${com.betteranime.app.BuildConfig.VERSION_NAME} (${com.betteranime.app.BuildConfig.VERSION_CODE})")
            .put("device", "${Build.MANUFACTURER} ${Build.MODEL}".take(80))
            .put("android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            .put("screen", screen.ifBlank { thread }.take(80))
            .put("error", "${root.javaClass.name}: ${root.message.orEmpty()}".take(500))
            .put("stack", stack).put("signature", signature.take(200)).put("at", System.currentTimeMillis())
        File(d, "${System.currentTimeMillis()}.json").writeText(o.toString())
        d.listFiles()?.sortedByDescending { it.name }?.drop(10)?.forEach { it.delete() }
    }

    /** Manda as falhas guardadas (chamado ao abrir o app, já com login). */
    suspend fun sendPending() {
        val d = dir ?: return
        for (f in d.listFiles().orEmpty().sortedBy { it.name }) {
            val o = runCatching { JSONObject(f.readText()) }.getOrNull()
            if (o == null) { f.delete(); continue }
            if (runCatching { Cloud.reportCrash(o) }.isSuccess) f.delete() else return
        }
    }
}
