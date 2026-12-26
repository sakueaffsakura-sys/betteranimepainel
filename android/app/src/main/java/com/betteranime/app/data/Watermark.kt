package com.betteranime.app.data

/** Marca d'água do player: o logo azul fica no canto nos primeiros segundos de cada episódio (painel > Atualização). */
object Watermark {
    @Volatile var seconds: Int = 20
}
