package com.betteranime.app.data

import android.app.ActivityManager
import android.content.Context

/**
 * Modo leve (automático): TV, TV Box e aparelhos com pouca memória.
 * Desliga o que redesenha a tela o tempo todo (neve, piscadas, carregando animado),
 * usa imagens menores na memória e deixa o player mais econômico. Celular bom não muda nada.
 */
object Perf {
    @Volatile var lite: Boolean = false
        private set
    @Volatile var tv: Boolean = false
        private set
    @Volatile private var ready = false

    fun init(context: Context) {
        if (ready) return
        val app = context.applicationContext
        tv = com.betteranime.app.ui.components.Tv.isTv(app)
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo().also { runCatching { am?.getMemoryInfo(it) } }
        val lowRam = am?.isLowRamDevice == true || info.totalMem in 1 until 3L * 1024 * 1024 * 1024 ||
            (am?.memoryClass ?: 512) <= 128
        lite = tv || lowRam
        ready = true
    }
}
