package com.betteranime.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Páginas públicas exigidas pelo Google Play (hospedadas no GitHub Pages do painel). */
object Legal {
    private const val BASE = "https://sakueaffsakura-sys.github.io/betteranimepainel/"
    const val PRIVACY = BASE + "privacidade.html"
    const val DELETE_ACCOUNT = BASE + "excluir-conta.html"

    fun open(context: Context, url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
