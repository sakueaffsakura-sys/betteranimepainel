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
    private fun historyEntry(x: JSONObject): WatchEntry? = runCatching {
        val r = ref(x.getJSONObject("ref")) ?: return null
        WatchEntry(r, CatalogEpisode(x.getInt("episode"), x.optString("episodeTitle"), x.optString("language"), x.optInt("season", 1).coerceIn(1,100), x.optString("episodeId").takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,80}")) }),
            x.optString("language"), x.getLong("time"), x.optLong("position"), x.optLong("duration"), x.optBoolean("hidden"))
    }.getOrNull()
    private fun historyJson(h: WatchEntry) = JSONObject().put("ref", json(h.ref))
        .put("season", h.episode.season).put("episodeId", h.episode.episodeId).put("episode", h.episode.number).put("episodeTitle", h.episode.title).put("language", h.language)
        .put("time", h.timeMillis).put("position", h.positionMs).put("duration", h.durationMs).put("hidden", h.hidden)

    // ---------- Biblioteca na conta (favoritos, completos, episódios marcados, histórico) ----------
    private var lastLibrary = ""
    private val syncScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    private var pushJob: kotlinx.coroutines.Job? = null

    private fun exportLibrary(): JSONObject = JSONObject()
        .put("favorites", JSONArray(favorites.map { json(it) }))
        .put("completed", JSONArray(completed.map { json(it) }))
        .put("history", JSONArray(history.map { historyJson(it) }))
        .put("watched", JSONObject().also { o -> watched.forEach { (k, v) -> if (v.isNotEmpty()) o.put(k, JSONArray(v.sorted())) } })

    private fun importLibrary(o: JSONObject) {
        fun refs(key: String) = o.optJSONArray(key)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::ref) } }.orEmpty()
        favorites.clear(); favorites.addAll(refs("favorites").distinctBy { it.path })
        completed.clear(); completed.addAll(refs("completed").distinctBy { it.path })
        history.clear(); o.optJSONArray("history")?.let { a -> for (i in 0 until minOf(a.length(), 100)) a.optJSONObject(i)?.let(::historyEntry)?.let(history::add) }
        val w = o.optJSONObject("watched")
        watched.keys.toList().forEach { watched[it] = emptySet() }
        w?.keys()?.forEach { k -> val arr = w.optJSONArray(k); watched[k] = (0 until (arr?.length() ?: 0)).map { arr!!.optInt(it) }.toSet() }
    }

    /** Deixa a biblioteca local igual à da conta. Conta sem biblioteca ainda recebe a deste aparelho. */
    suspend fun syncLibrary(): Boolean {
        if (!signedIn) return false
        val p = prefs ?: return false
        val server = runCatching { Cloud.loadLibrary(profileId) }.getOrElse { return false }
        val localChanged = p.getLong("lib_changed", 0L)
        val owner = p.getString("lib_owner", "")
        if (server == null) {
            // Perfil novo: começa com a lista vazia (não herda a do perfil anterior).
            if (owner != libraryOwner) { importLibrary(JSONObject()); lastLibrary = exportLibrary().toString(); persist() }
            return pushLibraryNow()
        }
        val (data, serverAt) = server
        if (serverAt >= localChanged || owner != libraryOwner) {
            importLibrary(data)
            lastLibrary = exportLibrary().toString()
            p.edit().putLong("lib_changed", serverAt).putString("lib_owner", libraryOwner).apply()
            persist()
            return true
        }
        return pushLibraryNow()
    }

    private suspend fun pushLibraryNow(): Boolean {
        val p = prefs ?: return false
        val data = exportLibrary()
        val owner = libraryOwner
        val target = profileId
        return runCatching { Cloud.saveLibrary(data, target) }.onSuccess { at ->
            p.edit().putLong("lib_changed", at).putString("lib_owner", owner).apply()
        }.isSuccess
    }

    /** Mudou algo na biblioteca: envia 15 s depois da última mudança (o progresso do player muda a cada 5 s). */
    private fun libraryChanged() {
        val p = prefs ?: return
        p.edit().putLong("lib_changed", System.currentTimeMillis()).putString("lib_owner", libraryOwner).apply()
        if (!signedIn) return
        pushJob?.cancel()
        pushJob = syncScope.launch { kotlinx.coroutines.delay(15_000); pushLibraryNow() }
    }

    /** App indo para segundo plano: envia na hora o que estiver pendente. */
    fun flushLibrary() {
        persistNow()
        val job = pushJob ?: return
        if (!job.isActive || !signedIn) return
        job.cancel(); pushJob = syncScope.launch { pushLibraryNow() }
    }

    // ---------- Perfis (cada um com favoritos, completos, histórico e episódios marcados) ----------
    /** Perfil em uso. null = perfil principal (o da conta). */
    var profileId by mutableStateOf<String?>(null); private set
    val profiles = mutableStateListOf<Cloud.ViewerProfile>()
    /** Mostra a tela "Quem vai assistir?" (ao abrir o app com 2+ perfis, ou pelo menu). */
    var choosingProfile by mutableStateOf(false)
    /** Como abrir a tela de perfis: 0 = escolher, 1 = adicionar perfil, 2 = gerenciar perfis. */
    var profileFlowStart = 0
    private var profilesChecked = false
    /** Dono da biblioteca guardada no aparelho: a conta (perfil principal) ou conta:perfil. */
    private val libraryOwner get() = profileId?.takeIf { it != Cloud.userId }?.let { "${Cloud.userId}:$it" } ?: Cloud.userId.orEmpty()
    val currentProfile get() = profiles.firstOrNull { it.id == (profileId ?: Cloud.userId) }
    val profileName get() = currentProfile?.name?.ifBlank { null } ?: displayName
    val profileAvatar get() = currentProfile?.avatarUrl ?: avatarUrl
    /** Quem ainda não criou o perfil: pede nome, foto e (se quiser) senha ao entrar. */
    val needsProfileSetup get() = signedIn && profiles.firstOrNull { it.isMain }?.setupDone == false
    /** Toda vez que o app abre (ou depois de entrar na conta), mostra "Quem vai assistir?". */
    private fun shouldAsk() = true

    private fun saveProfilesCache() {
        prefs?.edit()?.putString("profiles", JSONArray(profiles.map { JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatarUrl).put("setup", it.setupDone).put("pin", it.hasPin) }).toString())
            ?.putString("profile_id", profileId)?.apply()
    }
    private fun loadProfilesCache(p: SharedPreferences) {
        runCatching {
            val a = JSONArray(p.getString("profiles", "[]"))
            profiles.clear()
            for (i in 0 until a.length()) a.getJSONObject(i).let { profiles.add(Cloud.ViewerProfile(it.getString("id"), it.optString("name"), it.optString("avatar"),
                it.optBoolean("setup", true), it.optBoolean("pin", false))) }
        }
        profileId = p.getString("profile_id", null)
    }

    /** Busca os perfis da conta. Com 2 ou mais, pergunta quem vai assistir (uma vez por abertura). */
    suspend fun refreshProfiles(askOnStart: Boolean = true): Boolean {
        if (!signedIn) return false
        val list = runCatching { Cloud.viewerProfiles() }.getOrElse { return false }
        profiles.clear(); profiles.addAll(list)
        if (profileId != null && list.none { it.id == profileId }) { profileId = null; syncLibrary() }
        saveProfilesCache()
        if (askOnStart && !profilesChecked && shouldAsk()) choosingProfile = true
        profilesChecked = true
        return true
    }

    /** Troca de perfil: envia a lista do perfil atual e carrega a do novo. Retorna erro ou null. */
    suspend fun switchProfile(id: String): String? {
        val target = id.takeIf { it != Cloud.userId }
        if (target == profileId) { choosingProfile = false; return null }
        persistNow()
        pushJob?.cancel()
        if (!pushLibraryNow()) return "Sem conexão. Tente de novo para trocar de perfil."
        profileId = target
        saveProfilesCache()
        importLibrary(JSONObject()); lastLibrary = exportLibrary().toString(); persist()
        prefs?.edit()?.putLong("lib_changed", 0L)?.putString("lib_owner", "")?.apply()
        syncLibrary()
        choosingProfile = false
        return null
    }

    suspend fun createProfile(name: String, avatar: String): String? {
        val n = name.trim()
        if (n.isEmpty()) return "Dê um nome ao perfil."
        if (profiles.size >= 5) return "Cada conta pode ter até 5 perfis."
        return runCatching { profiles.add(Cloud.createViewerProfile(n.take(30), avatar)); saveProfilesCache() }
            .exceptionOrNull()?.let { if (it is java.io.IOException) "Sem conexão com o servidor." else it.message ?: "Erro ao criar o perfil." }
    }

    suspend fun editProfile(id: String, name: String, avatar: String): String? {
        val n = name.trim()
        if (n.isEmpty()) return "Dê um nome ao perfil."
        return runCatching {
            Cloud.updateViewerProfile(id, n.take(30), avatar)
            val i = profiles.indexOfFirst { it.id == id }
            if (i >= 0) profiles[i] = profiles[i].copy(name = n.take(30), avatarUrl = avatar, setupDone = true)
            if (id == Cloud.userId) { avatarUrl = avatar; prefs?.edit()?.putString("avatar", avatar)?.apply() }
            saveProfilesCache()
        }.exceptionOrNull()?.let { if (it is java.io.IOException) "Sem conexão com o servidor." else it.message ?: "Erro ao salvar o perfil." }
    }

    private fun err(e: Throwable, fallback: String) = if (e is java.io.IOException) "Sem conexão com o servidor." else e.message ?: fallback
    private fun markPin(id: String, has: Boolean) {
        val i = profiles.indexOfFirst { it.id == id }
        if (i >= 0) { profiles[i] = profiles[i].copy(hasPin = has); saveProfilesCache() }
    }

    /** Confere a senha do perfil. Retorna erro ou null (senha certa). */
    suspend fun unlockProfile(id: String, pin: String): String? {
        if (!pin.matches(Regex("[0-9]{4}"))) return "A senha tem 4 números."
        return runCatching { if (!Cloud.checkProfilePin(id, pin)) "Senha incorreta." else null }.getOrElse { err(it, "Erro ao conferir a senha.") }
    }

    /** Coloca, troca ou tira (pin vazio) a senha do perfil. */
    suspend fun setProfilePin(id: String, pin: String, current: String?): String? {
        if (pin.isNotEmpty() && !pin.matches(Regex("[0-9]{4}"))) return "A senha do perfil deve ter 4 números."
        return runCatching {
            if (!Cloud.setProfilePin(id, pin, current)) "Senha atual do perfil incorreta." else { markPin(id, pin.isNotEmpty()); null }
        }.getOrElse { err(it, "Erro ao salvar a senha.") }
    }

    /** Esqueceu a senha do perfil: confirma a senha da conta e tira a senha. */
    suspend fun forgotProfilePin(id: String, accountPassword: String): String? {
        if (accountPassword.isEmpty()) return "Digite a senha da conta."
        return runCatching { Cloud.resetProfilePin(id, email, accountPassword); markPin(id, false); null }.getOrElse { err(it, "Erro ao tirar a senha.") }
    }

    suspend fun deleteProfile(id: String): String? {
        if (id == Cloud.userId) return "O perfil principal não pode ser apagado."
        return runCatching {
            if (profileId == id) switchProfile(Cloud.userId.orEmpty())?.let { error(it) }
            Cloud.deleteViewerProfile(id)
            profiles.removeAll { it.id == id }; saveProfilesCache()
        }.exceptionOrNull()?.let { if (it is java.io.IOException) "Sem conexão com o servidor." else it.message ?: "Erro ao apagar o perfil." }
    }

    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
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
        // Migração da versão antiga: roda só uma vez (antes refazia a leitura de catálogos em toda abertura).
        val firstRun = !p.contains("migrated")
        if (firstRun) {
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
        }
        p.all.keys.filter { it.startsWith("watched_") }.forEach { k ->
            watched[k.removePrefix("watched_")] = p.getStringSet(k, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
        }
        Cloud.init(context)
        signedIn = p.getBoolean("session", false) && Cloud.hasSession
        email = p.getString("email", "") ?: ""
        vipUntil = p.getLong("vip", 0L).takeIf { it > 0 }
        avatarUrl = p.getString("avatar", "") ?: ""
        bannerUrl = p.getString("banner", "") ?: ""
        helpMore = p.getBoolean("help_more", false)
        displayName = p.getString("name", "Visitante") ?: "Visitante"
        slideAutoPlay = p.getBoolean("slides", true)
        loadProfilesCache(p)
        // Abrindo o app com vários perfis já conhecidos: pergunta quem vai assistir antes da Home.
        if (signedIn && shouldAsk()) choosingProfile = true
        profilesChecked = choosingProfile
        if (firstRun) { p.edit().putBoolean("migrated", true).apply(); persist() }
        else lastLibrary = exportLibrary().toString()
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
        val lib = exportLibrary().toString()
        if (lastLibrary.isNotEmpty() && lib != lastLibrary) libraryChanged()
        lastLibrary = lib
    }
    var email by mutableStateOf(""); private set
    var vipUntil by mutableStateOf<Long?>(null); private set
    /** Administrador (passa pelo modo manutenção para testar). */
    var isAdmin by mutableStateOf(false); private set
    var avatarUrl by mutableStateOf(""); private set
    /** Capa do perfil (banner da galeria do painel); vazio = imagem padrão do app. */
    var bannerUrl by mutableStateOf(""); private set
    /** Troca o banner do perfil. Retorna erro ou null. */
    suspend fun setBanner(url: String): String? = runCatching {
        Cloud.setBanner(url); bannerUrl = url; prefs?.edit()?.putString("banner", url)?.apply()
    }.exceptionOrNull()?.let { e ->
        val m = e.message.orEmpty()
        if ("galeria" in m) "Esse banner não está mais disponível." else "Sem conexão. Tente de novo."
    }
    /** "Ajudar mais": o usuário aceita anúncio a cada 3 episódios (em vez de 5) para apoiar o app. */
    var helpMore by mutableStateOf(false); private set
    /** Links das redes vindos do painel (discord, facebook, instagram, twitter, site). */
    var socialLinks by mutableStateOf<Map<String, String>>(emptyMap())
    fun updateHelpMore(value: Boolean) { helpMore = value; prefs?.edit()?.putBoolean("help_more", value)?.apply() }
    val isVip get() = vipUntil?.let { it > System.currentTimeMillis() } == true

    private fun applyProfile(p: Cloud.Profile) {
        displayName = p.name.ifBlank { p.email.substringBefore('@') }; email = p.email; vipUntil = p.validityMillis
        avatarUrl = p.avatarUrl; bannerUrl = p.bannerUrl; isAdmin = p.isAdmin
        prefs?.edit()?.putString("banner", bannerUrl)?.putString("email", email)?.putLong("vip", vipUntil ?: 0L)?.putString("avatar", avatarUrl)?.putString("name", displayName)?.apply()
    }

    /** Cria a conta no servidor do Better Anime e entra. Retorna a mensagem de erro, ou null. */
    suspend fun register(username: String, email: String, password: String): String? {
        val name = username.trim()
        if (name.length !in 3..30) return "O nome de usuário deve ter de 3 a 30 caracteres."
        if (!email.contains('@')) return "Informe um email válido."
        if (password.length < 6) return "A senha deve ter pelo menos 6 caracteres."
        // Cada nome de conta é único: avisa antes de criar (o servidor confere de novo).
        Cloud.nameAvailable(name).takeIf { it.isNotBlank() }?.let { return it }
        return runCatching { Cloud.signUp(name, email, password); applyProfile(Cloud.profile()); signedIn = true; profileId = null; persist(); syncLibrary(); refreshProfiles() }
            .exceptionOrNull()?.let { it.message ?: "Sem conexão." }
    }

    /** Entra com email e senha da conta do painel. Retorna a mensagem de erro, ou null. */
    suspend fun signIn(email: String, password: String): String? {
        if (email.isBlank() || password.isEmpty()) return "Informe o email e a senha."
        return runCatching { Cloud.signIn(email, password); applyProfile(Cloud.profile()); signedIn = true; profileId = null; persist(); syncLibrary(); refreshProfiles() }
            .exceptionOrNull()?.let { if (it is java.io.IOException) "Sem conexão com o servidor." else it.message ?: "Erro ao entrar." }
    }

    /** TV: confere se o celular aprovou o código. Retorna o status ("ok" já deixa a conta aberta). */
    suspend fun tvLoginPoll(c: Cloud.TvCode): String {
        val st = Cloud.tvLoginPoll(c)
        if (st == "ok") { applyProfile(Cloud.profile()); signedIn = true; profileId = null; persist(); syncLibrary(); refreshProfiles() }
        return st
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
        if (n != displayName) Cloud.nameAvailable(n).takeIf { it.isNotBlank() }?.let { return it }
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
    /** Exclui a conta no servidor e limpa o aparelho. Retorna a mensagem de erro, ou null se deu certo. */
    suspend fun deleteAccount(password: String): String? {
        if (password.isEmpty()) return "Informe sua senha."
        return runCatching { Cloud.deleteAccount(email, password) }.fold(
            onSuccess = { logout(); null },
            onFailure = { it.message ?: "Não foi possível excluir a conta." })
    }
    fun logout() {
        pushJob?.cancel()
        // A biblioteca fica na conta: sai do aparelho junto com o login (a próxima conta não herda).
        favorites.clear(); completed.clear(); history.clear(); watched.keys.toList().forEach { watched[it] = emptySet() }
        lastLibrary = ""
        prefs?.edit()?.remove("lib_changed")?.remove("lib_owner")?.remove("profiles")?.remove("profile_id")?.apply()
        profiles.clear(); profileId = null; choosingProfile = false; profilesChecked = false
        appContext?.let { NotifyWorker.cancel(it); WatchNext.clear(it) }
        Ads.reset(); signedIn = false; vipUntil = null; email = ""; avatarUrl = ""; bannerUrl = ""
        prefs?.edit()?.remove("banner")?.apply(); Cloud.clear(); persist() }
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
    fun clearHistory() { history.clear(); persist(); appContext?.let { WatchNext.clear(it) } }
    fun recordPlayback(ref: CatalogRef, ep: CatalogEpisode, language: String, position: Long, duration: Long) {
        if (position <= 0 || duration <= 0) return
        Ads.onProgress("${ref.path}:${ep.season}:${ep.number}", position, duration)
        history.removeAll { it.ref.path == ref.path && it.episode.number == ep.number && it.episode.season == ep.season && it.language == language }
        val entry = WatchEntry(ref, ep, language, System.currentTimeMillis(), position, duration)
        history.add(0, entry)
        while (history.size > 100) history.removeAt(history.lastIndex)
        persistSoon()
        // TV: "Continuar assistindo" da tela inicial da TV.
        appContext?.let { WatchNext.publish(it, entry) }
    }

    // O player informa o progresso a cada 5 s: grava no máximo a cada 10 s (antes serializava
    // e gravava favoritos + histórico + episódios a cada 5 s na thread da tela).
    private var persistJob: kotlinx.coroutines.Job? = null
    private fun persistSoon() {
        if (persistJob?.isActive == true) return
        persistJob = syncScope.launch { kotlinx.coroutines.delay(10_000); persist() }
    }
    /** Grava pendências na hora (app indo para segundo plano). */
    fun persistNow() { if (persistJob?.isActive == true) { persistJob?.cancel(); persist() } }
    fun hideContinue(entry: WatchEntry) {
        val index = history.indexOf(entry)
        if (index >= 0) { history[index] = entry.copy(hidden = true); persist() }
        appContext?.let { WatchNext.remove(it, entry.ref.path) }
    }
}
