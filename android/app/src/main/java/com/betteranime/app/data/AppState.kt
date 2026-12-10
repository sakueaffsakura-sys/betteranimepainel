package com.betteranime.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import com.betteranime.app.R
import kotlinx.coroutines.launch

data class WatchEntry(val ref: CatalogRef, val episode: CatalogEpisode, val language: String,
                      val timeMillis: Long, val positionMs: Long = 0, val durationMs: Long = 0, val hidden: Boolean = false)

object AppState {
    private var prefs: SharedPreferences? = null
    val favorites = mutableStateListOf<CatalogRef>()
    val completed = mutableStateListOf<CatalogRef>()
    val watched = mutableStateMapOf<String, Set<Int>>()
    val history = mutableStateListOf<WatchEntry>()
    var signedIn by mutableStateOf(false)
        private set
    var displayName by mutableStateOf("Visitante")
        private set
    var slideAutoPlay by mutableStateOf(true)
        private set

    private fun json(ref: CatalogRef) = JSONObject().put("title", ref.title).put("path", ref.path).put("image", ref.imageUrl)
    private fun ref(obj: JSONObject): CatalogRef? {
        val path = obj.optString("path")
        val title = obj.optString("title")
        if (!HeroSource.validDetailPath(path) || title.isBlank()) return null
        return CatalogRef(title, path, imageUrl = obj.optString("image"))
    }
    fun initialize(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("catalog_profile_v24", Context.MODE_PRIVATE)
        prefs = p
        fun list(key: String) = runCatching {
            val arr = JSONArray(p.getString(key, "[]"))
            (0 until arr.length()).mapNotNull { ref(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        favorites.addAll(list("favorites"))
        completed.addAll(list("completed"))
        runCatching {
            val array = JSONArray(p.getString("history", "[]"))
            for (i in 0 until array.length()) {
                val x = array.getJSONObject(i)
                val r = ref(x.getJSONObject("ref")) ?: continue
                history.add(WatchEntry(r, CatalogEpisode(x.getInt("episode"), x.optString("episodeTitle"), x.optString("language"), x.optInt("season", 1).coerceIn(1,100), x.optString("episodeId").takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,80}")) }),
                    x.optString("language"), x.getLong("time"), x.optLong("position"), x.optLong("duration"), x.optBoolean("hidden")))
            }
        }
        // Mantém as marcações de obras reais da versão anterior, sem migrar itens fictícios.
        val old = context.getSharedPreferences("online_detail_bookmarks", 0)
        val knownRoutes = runCatching {
            val rows = JSONArray(context.resources.openRawResource(R.raw.catalog_routes).bufferedReader().use { it.readText() })
            (0 until rows.length()).map { rows.getJSONObject(it) }.mapNotNull { ref(it) }
                .associate { it.path to ScheduleEntry(it.title, it.path) }
        }.getOrDefault(emptyMap())
        val known = knownRoutes + ScheduleSource.approvedEntries(context).values.flatten().associateBy { it.path } +
            HomeCatalog.initial(context).let { (it.banners + it.popular).associate { h -> h.path to ScheduleEntry(h.title, h.path) } }
        for ((path, entry) in known) {
            val r = CatalogRef(entry.title, path)
            if (!p.contains("migrated") && old.getBoolean("favorite_$path", false) && favorites.none { it.path == path }) favorites.add(r)
            if (!p.contains("migrated") && old.getBoolean("completed_$path", false) && completed.none { it.path == path }) completed.add(r)
            val saved = p.getStringSet("watched_$path", null) ?: if (!p.contains("migrated")) old.getStringSet("watched_$path", emptySet()) else emptySet()
            watched[path] = saved.orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
        }
        p.all.keys.filter { it.startsWith("watched_") }.forEach { k ->
            watched[k.removePrefix("watched_")] = p.getStringSet(k, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
        }
        Cloud.init(context)
        signedIn = p.getBoolean("session", false) && Cloud.hasSession
        email = p.getString("email", "") ?: ""
        vipUntil = p.getLong("vip", 0L).takeIf { it > 0 }
        avatarUrl = p.getString("avatar", "") ?: ""
        helpMore = p.getBoolean("help_more", false)
        displayName = p.getString("name", "Visitante") ?: "Visitante"
        slideAutoPlay = p.getBoolean("slides", true)
        p.edit().putBoolean("migrated", true).apply()
        persist()
    }
    private fun persist() {
        val p = prefs ?: return
        val editor = p.edit().putString("favorites", JSONArray(favorites.map { json(it) }).toString())
            .putString("completed", JSONArray(completed.map { json(it) }).toString())
            .putString("history", JSONArray(history.map { h -> JSONObject().put("ref", json(h.ref))
                .put("season", h.episode.season).put("episodeId", h.episode.episodeId).put("episode", h.episode.number).put("episodeTitle", h.episode.title).put("language", h.language)
                .put("time", h.timeMillis).put("position", h.positionMs).put("duration", h.durationMs).put("hidden", h.hidden) }).toString())
            .putBoolean("session", signedIn).putString("name", displayName)
            .putBoolean("slides", slideAutoPlay)
        watched.forEach { (path, eps) -> editor.putStringSet("watched_$path", eps.map { it.toString() }.toSet()) }
        editor.apply()
    }
    var email by mutableStateOf(""); private set
    var vipUntil by mutableStateOf<Long?>(null); private set
    var avatarUrl by mutableStateOf(""); private set
    /** "Ajudar mais": o usuário aceita anúncios com o dobro da frequência para apoiar o app. */
    var helpMore by mutableStateOf(false); private set
    /** Links das redes vindos do painel (discord, facebook, instagram, twitter, site). */
    var socialLinks by mutableStateOf<Map<String, String>>(emptyMap())
    fun updateHelpMore(value: Boolean) { helpMore = value; prefs?.edit()?.putBoolean("help_more", value)?.apply() }
    val isVip get() = vipUntil?.let { it > System.currentTimeMillis() } == true

    private fun applyProfile(p: Cloud.Profile) {
        displayName = p.name.ifBlank { p.email.substringBefore('@') }; email = p.email; vipUntil = p.validityMillis
        avatarUrl = p.avatarUrl
        prefs?.edit()?.putString("email", email)?.putLong("vip", vipUntil ?: 0L)?.putString("avatar", avatarUrl)?.putString("name", displayName)?.apply()
    }

    /** Cria a conta no Supabase do painel e entra. Retorna a mensagem de erro, ou null. */
    suspend fun register(username: String, email: String, password: String): String? {
        val name = username.trim()
        if (name.length !in 3..30) return "O nome de usuário deve ter de 3 a 30 caracteres."
        if (!email.contains('@')) return "Informe um email válido."
        if (password.length < 6) return "A senha deve ter pelo menos 6 caracteres."
        return runCatching { Cloud.signUp(name, email, password); applyProfile(Cloud.profile()); signedIn = true; persist() }
            .exceptionOrNull()?.let { it.message ?: "Sem conexão." }
    }

    /** Entra com email e senha da conta do painel. Retorna a mensagem de erro, ou null. */
    suspend fun signIn(email: String, password: String): String? {
        if (email.isBlank() || password.isEmpty()) return "Informe o email e a senha."
        return runCatching { Cloud.signIn(email, password); applyProfile(Cloud.profile()); signedIn = true; persist() }
            .exceptionOrNull()?.let { if (it is java.io.IOException) "Sem conexão com o servidor." else it.message ?: "Erro ao entrar." }
    }

    /** Atualiza nome/VIP a partir do servidor. Se a conta foi apagada no painel, encerra a sessão. */
    suspend fun refreshProfile() {
        if (!signedIn) return
        // Falha de rede ou erro temporário do servidor mantém o usuário logado; só sessão inválida desloga.
        runCatching { applyProfile(Cloud.profile()) }.onFailure { if (it is Cloud.SessionInvalid) logout() }
    }

    fun login(name: String) { displayName = name.trim().take(40).ifBlank { "Visitante" }; signedIn = true; persist() }
    /** Salva a conta: nome e, se preenchidos, troca de senha. Retorna erro ou null. */
    suspend fun saveAccount(name: String, current: String, new: String, confirm: String): String? {
        val n = name.trim()
        if (n.length !in 3..30) return "O nome de usuário deve ter de 3 a 30 caracteres."
        val changingPassword = current.isNotEmpty() || new.isNotEmpty() || confirm.isNotEmpty()
        if (changingPassword) {
            if (current.isEmpty()) return "Informe a senha atual."
            if (new.length < 6) return "A nova senha deve ter pelo menos 6 caracteres."
            if (new != confirm) return "As novas senhas não coincidem."
            if (new == current) return "A nova senha deve ser diferente da atual."
        }
        return runCatching {
            if (n != displayName) { Cloud.updateName(n); displayName = n; persist() }
            if (changingPassword) Cloud.changePassword(email, current, new)
        }.exceptionOrNull()?.let { if (it is java.io.IOException) "Sem conexão com o servidor." else it.message ?: "Erro ao salvar." }
    }

    suspend fun changeAvatar(jpeg: ByteArray): String? = runCatching {
        avatarUrl = Cloud.uploadAvatar(jpeg); prefs?.edit()?.putString("avatar", avatarUrl)?.apply()
    }.exceptionOrNull()?.let { if (it is java.io.IOException) "Sem conexão com o servidor." else it.message ?: "Erro ao enviar a foto." }

    fun updateProfile(name: String) {
        displayName = name.trim().take(40).ifBlank { "Visitante" }; persist()
        val n = displayName
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { runCatching { Cloud.updateName(n) } }
    }
    fun logout() { Ads.reset(); signedIn = false; vipUntil = null; email = ""; avatarUrl = ""; Cloud.clear(); persist() }
    fun updateSlideAutoPlay(value: Boolean) { slideAutoPlay = value; persist() }
    fun isFavorite(ref: CatalogRef) = favorites.any { it.path == ref.path }
    fun isCompleted(ref: CatalogRef) = completed.any { it.path == ref.path }
    fun toggleFavorite(ref: CatalogRef) { if (!favorites.removeAll { it.path == ref.path }) favorites.add(ref); persist() }
    fun toggleCompleted(ref: CatalogRef) { if (!completed.removeAll { it.path == ref.path }) completed.add(ref); persist() }
    private fun watchedKey(ref: CatalogRef, season: Int) = if (season == 1) ref.path else "${ref.path}:season:$season"
    fun isWatched(ref: CatalogRef, ep: Int, season: Int = 1) = ep in watched[watchedKey(ref, season)].orEmpty()
    fun toggleWatched(ref: CatalogRef, ep: Int, season: Int = 1) {
        val key = watchedKey(ref, season)
        val set = watched[key].orEmpty()
        watched[key] = if (ep in set) set - ep else set + ep
        persist()
    }
    fun clearHistory() { history.clear(); persist() }
    fun recordPlayback(ref: CatalogRef, ep: CatalogEpisode, language: String, position: Long, duration: Long) {
        if (position <= 0 || duration <= 0) return
        Ads.onProgress("${ref.path}:${ep.season}:${ep.number}", position, duration)
        history.removeAll { it.ref.path == ref.path && it.episode.number == ep.number && it.episode.season == ep.season && it.language == language }
        history.add(0, WatchEntry(ref, ep, language, System.currentTimeMillis(), position, duration))
        while (history.size > 100) history.removeAt(history.lastIndex)
        persist()
    }
    fun hideContinue(entry: WatchEntry) {
        val index = history.indexOf(entry)
        if (index >= 0) { history[index] = entry.copy(hidden = true); persist() }
    }
}
