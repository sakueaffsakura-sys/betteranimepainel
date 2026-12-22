package com.betteranime.app.data

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/** Áudio de cada obra para o card ("Dub | Leg"), aprendido da busca, do catálogo próprio e dos detalhes já abertos. */
object AudioLabels {
    private val known = ConcurrentHashMap<String, String>()

    fun remember(path: String, audio: String) { if (audio.isNotBlank()) known[path] = audio }

    /** Rótulo curto já conhecido, sem tocar no disco. */
    fun peek(path: String): String? = known[path]?.let(::short)

    /** Procura também nos detalhes salvos (chamar fora da thread da tela). */
    fun resolve(context: Context, ref: CatalogRef): String? {
        peek(ref.path)?.let { return it }
        val langs = DetailSource.snapshot(context, ref)?.episodes?.map { it.language.lowercase() }.orEmpty()
        if (langs.isEmpty()) return null
        val dub = langs.any { "dub" in it }
        val leg = langs.any { "leg" in it }
        val label = when { dub && leg -> "Dublado & Legendado"; dub -> "Dublado"; leg -> "Legendado"; else -> return null }
        known[ref.path] = label
        return short(label)
    }

    private fun short(audio: String): String? {
        val a = audio.lowercase()
        val dub = "dub" in a; val leg = "leg" in a
        return when { dub && leg -> "Dub | Leg"; dub -> "Dub"; leg -> "Leg"; else -> null }
    }
}
