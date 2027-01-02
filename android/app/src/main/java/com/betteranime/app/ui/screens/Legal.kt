package com.betteranime.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Páginas públicas exigidas pelo Google Play (hospedadas no GitHub Pages do painel). */
object Legal {
    // Páginas do próprio site (as mesmas que ficam no Play Console).
    const val PRIVACY = "https://betteranime.org/privacidade"
    const val DELETE_ACCOUNT = "https://betteranime.org/excluir-conta"

    fun open(context: Context, url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
