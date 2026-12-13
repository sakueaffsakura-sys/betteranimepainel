package com.betteranime.app.data

import org.json.JSONObject

/**
 * Temporada vinda da API. Filmes e especiais vêm com "season": null (ou sem o campo):
 * contam como temporada 1, senão o episódio some da lista e o player recusa a resposta.
 */
internal fun JSONObject.seasonOrOne(key: String = "season"): Int =
    if (!has(key) || isNull(key)) 1 else optInt(key)

/** Texto da API: null vira "" (o optString do Android devolveria a palavra "null"). */
internal fun JSONObject.text(key: String): String =
    if (!has(key) || isNull(key)) "" else optString(key)
