package com.betteranime.app.data

/** Privacidade: o email nunca aparece inteiro na tela (só quando a pessoa toca no olho). */
internal object Privacy {
    /**
     * Email "picado": mostra só o começo de cada parte, o resto vira pontos.
     * debora.silva@gmail.com → de••••••••@g••••.com
     */
    fun maskEmail(email: String): String {
        val at = email.indexOf('@')
        if (at <= 0) return if (email.isBlank()) "" else email.take(1) + "•".repeat((email.length - 1).coerceIn(3, 10))
        val user = email.substring(0, at)
        val domain = email.substring(at + 1)
        val dot = domain.lastIndexOf('.')
        val host = if (dot > 0) domain.substring(0, dot) else domain
        val tld = if (dot > 0) domain.substring(dot) else ""
        val keep = if (user.length > 4) 2 else 1
        return user.take(keep) + "•".repeat((user.length - keep).coerceIn(3, 10)) + "@" +
            host.take(1) + "•".repeat((host.length - 1).coerceIn(3, 8)) + tld
    }

    /** "@nome" do perfil: vem do nome de usuário (antes vinha do começo do email e mostrava parte dele). */
    fun handle(name: String): String {
        val clean = java.text.Normalizer.normalize(name.trim(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").lowercase().replace(Regex("[^a-z0-9._]+"), "")
        return "@" + clean.ifBlank { "usuario" }.take(24)
    }
}
