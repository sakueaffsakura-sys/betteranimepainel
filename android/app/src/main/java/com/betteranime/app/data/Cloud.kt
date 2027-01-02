package com.betteranime.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Ligação com o servidor do Better Anime (betteranime.org, banco MySQL): login, perfil/VIP, perfis, lista,
 * comentários, avisos e configuração. As mesmas contas e dados do site.
 */
object Cloud {
    const val SITE = "https://betteranime.org"
    private const val API = "$SITE/api/app/v1"

    data class Profile(val id: String, val name: String, val email: String, val validityMillis: Long?, val avatarUrl: String = "",
                       /** Capa do perfil escolhida na galeria de banners do painel ("" = imagem padrão do app). */
                       val bannerUrl: String = "", val isAdmin: Boolean = false) {
        val isVip get() = validityMillis != null && validityMillis > System.currentTimeMillis()
    }
    data class Notice(val id: Long, val about: String, val message: String, val kind: String, val createdAt: Long = 0L,
                      /** Para onde o aviso leva (ex.: "/sala/<id>" num convite para assistir junto). */
                      val link: String = "") {
        /** Convite de amigo para uma sala (vale por 3 horas). */
        val roomLink: String? get() = link.takeIf { kind == "sala" && ROOM_PATH.matches(it) }
        val stale: Boolean get() = kind == "sala" && createdAt > 0 && System.currentTimeMillis() - createdAt > 3 * 3_600_000L
        /** Aviso social que leva ao perfil de quem seguiu/respondeu. */
        val profileLink: String? get() = link.takeIf { kind == "social" && USER_PATH.matches(it) }
    }
    /** Endereços do site que o app abre por dentro (sala e perfil público). */
    val ROOM_PATH = Regex("^/sala/[a-z0-9]{16}$")
    val USER_PATH = Regex("^/u/[0-9]{1,19}$")

    data class Config(
        val unityGameId: String, val unityAdUnit: String, val unityTest: Boolean,
        val latestVersion: Int, val updateRequired: Boolean, val updateNotice: String, val apkUrl: String,
        val bgImageUrl: String = "", val bgDim: Int = 35, val stripeColor: String = "", val logoUrl: String = "",
        val unityBannerUnit: String = "", val adEveryEpisodes: Int = 5,
        val links: Map<String, String> = emptyMap(), val helpMoreEvery: Int = 3,
        val seasonalTheme: String = "none", val snowAmount: Int = 40,
        /** "break": episódio em card ao lado de um banner grande; "interstitial": anúncio de tela cheia. */
        val adFormat: String = "break", val adBreakSeconds: Int = 10,
        val downloadsAnime: Boolean = false, val downloadsFilms: Boolean = false,
        /** Modo manutenção (painel): o app mostra a mensagem e não deixa usar (menos administradores). */
        val maintenance: Boolean = false, val maintenanceMessage: String = "",
        /** Logo azul no canto do player no começo de cada episódio (segundos; 0 = desligado). */
        val watermarkSeconds: Int = 20,
        val privacyUrl: String = "$SITE/privacidade", val deleteAccountUrl: String = "$SITE/excluir-conta"
    )
    open class CloudError(msg: String, val status: Int = 0) : Exception(msg)
    /** Sessão realmente inválida (conta apagada, saiu de todos os aparelhos). Só isso encerra o login. */
    class SessionInvalid(msg: String) : CloudError(msg, 401)

    private lateinit var prefs: SharedPreferences
    private var appContext: Context? = null
    private var token: String? = null
    /** Login do app antigo (Supabase): trocado uma vez pelo token novo, sem pedir a senha de novo. */
    private var legacyRefresh: String? = null
    var userId: String? = null; private set

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = context.getSharedPreferences("ba_session", Context.MODE_PRIVATE)
        token = prefs.getString("token", null); userId = prefs.getString("uid", null)
        if (token == null) {
            val old = context.getSharedPreferences("cloud_session", Context.MODE_PRIVATE)
            legacyRefresh = old.getString("refresh", null)
            if (legacyRefresh != null) userId = old.getString("uid", null)
        }
    }
    val hasSession get() = token != null || legacyRefresh != null

    private fun saveSession(o: JSONObject) {
        val oldUid = userId
        token = o.getString("token")
        userId = o.getJSONObject("user").getString("id")
        prefs.edit().putString("token", token).putString("uid", userId).apply()
        if (legacyRefresh != null) {
            legacyRefresh = null
            appContext?.getSharedPreferences("cloud_session", Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
            // A lista guardada no aparelho era do id antigo da conta: passa para o id novo (sem perder o que mudou aqui).
            appContext?.getSharedPreferences("catalog_profile_v24", Context.MODE_PRIVATE)?.let { p ->
                val e = p.edit()
                if (oldUid != null && p.getString("lib_owner", "") == oldUid) e.putString("lib_owner", userId)
                e.remove("profile_id").remove("profiles").apply()
            }
        }
    }
    fun clear() {
        // Sai da conta no servidor também (o token deste aparelho para de valer), sem esperar a resposta.
        token?.let { t -> Thread { runCatching {
            val c = URL("$API/auth/logout").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.connectTimeout = 8_000; c.readTimeout = 8_000
            c.setRequestProperty("Authorization", "Bearer $t"); c.setRequestProperty("X-BA-Token", t)
            c.doOutput = true; c.setFixedLengthStreamingMode(0); c.outputStream.close(); c.responseCode; c.disconnect()
        } }.start() }
        token = null; legacyRefresh = null; userId = null; prefs.edit().clear().apply()
        appContext?.getSharedPreferences("cloud_session", Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
        // As páginas do site abertas dentro do app saem junto.
        runCatching { android.webkit.CookieManager.getInstance().removeAllCookies(null) }
    }

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")

    private fun http(method: String, path: String, body: String? = null, auth: Boolean = true,
                     contentType: String = "application/json", raw: ByteArray? = null): String {
        val c = URL(API + path).openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = 12_000; c.readTimeout = 20_000
        c.instanceFollowRedirects = false
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "BetterAnimeApp/" + com.betteranime.app.BuildConfig.VERSION_CODE)
        val t = token
        if (auth && t != null) {
            c.setRequestProperty("Authorization", "Bearer $t")
            c.setRequestProperty("X-BA-Token", t) // hospedagens que apagam o Authorization
        }
        val bytes = raw ?: body?.toByteArray()
        if (bytes != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", contentType)
            c.setFixedLengthStreamingMode(bytes.size)
            c.outputStream.use { it.write(bytes) }
        }
        val code = c.responseCode
        // Lê e fecha o stream sem disconnect(): a conexão TLS é reaproveitada na próxima chamada.
        val text = try { (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty() }
            catch (e: java.io.IOException) { c.disconnect(); throw e }
        if (code !in 200..299) {
            val o = runCatching { JSONObject(text) }.getOrNull()
            val msg = o?.optString("error")?.ifBlank { null } ?: o?.optString("message")?.ifBlank { null } ?: "Erro $code"
            if (code == 401 && auth && t != null) {
                // Token recusado (conta apagada, senha trocada em outro aparelho): sai da conta.
                token = null; prefs.edit().remove("token").apply()
                throw SessionInvalid("Sessão expirada. Entre novamente.")
            }
            throw CloudError(msg, code)
        }
        return text
    }
    private fun get(path: String, auth: Boolean = true) = http("GET", path, auth = auth)
    private fun post(path: String, o: JSONObject = JSONObject(), auth: Boolean = true) = http("POST", path, o.toString(), auth)

    // Uma troca do login antigo por vez.
    private val sessionLock = kotlinx.coroutines.sync.Mutex()

    private suspend fun ensureToken() = sessionLock.withLock {
        if (token != null) return@withLock
        val r = legacyRefresh ?: throw SessionInvalid("Sessão expirada.")
        val o = try { JSONObject(http("POST", "/auth/legacy", JSONObject().put("refresh_token", r).toString(), auth = false)) }
            catch (e: CloudError) {
                if (e.status == 401) { legacyRefresh = null; appContext?.getSharedPreferences("cloud_session", Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
                    throw SessionInvalid("Entre novamente na sua conta.") }
                throw e
            }
        saveSession(o)
    }

    // ---------- Login da TV pelo QR Code ----------
    data class TvCode(val code: String, val key: String)
    /** A TV pede um código de 6 letras (vale 10 minutos). */
    suspend fun tvLoginStart(): TvCode = withContext(Dispatchers.IO) {
        val o = JSONObject(post("/tv/start", JSONObject().put("device", android.os.Build.MODEL.orEmpty()), auth = false))
        TvCode(o.getString("code"), o.getString("key"))
    }
    /** Pergunta se o celular já aprovou. "ok" = entrou (sessão salva); "waiting", "expired" ou "invalid". */
    suspend fun tvLoginPoll(c: TvCode): String = withContext(Dispatchers.IO) {
        val o = JSONObject(post("/tv/poll", JSONObject().put("code", c.code).put("key", c.key), auth = false))
        val st = o.optString("status")
        if (st == "ok") saveSession(o)
        st
    }
    /** No celular: libera a TV que mostra esse código. "" = deu certo; senão, o motivo. */
    suspend fun tvLoginApprove(code: String): String = withContext(Dispatchers.IO) {
        ensureToken()
        JSONObject(post("/tv/approve", JSONObject().put("code", code))).optString("error")
    }

    suspend fun signIn(email: String, password: String) = withContext(Dispatchers.IO) {
        saveSession(JSONObject(post("/auth/login", JSONObject().put("email", email.trim()).put("password", password), auth = false)))
    }

    suspend fun signUp(name: String, email: String, password: String) = withContext(Dispatchers.IO) {
        saveSession(JSONObject(post("/auth/register", JSONObject().put("name", name.trim()).put("email", email.trim()).put("password", password), auth = false)))
    }

    /** Sai da conta no servidor (o token deste aparelho para de valer). */
    suspend fun signOut() = withContext(Dispatchers.IO) {
        if (token != null) runCatching { post("/auth/logout") }
        Unit
    }

    private var meCache: JSONObject? = null
    private suspend fun me(): JSONObject = withContext(Dispatchers.IO) {
        ensureToken()
        JSONObject(get("/me")).getJSONObject("data").also { meCache = it }
    }

    suspend fun profile(): Profile = withContext(Dispatchers.IO) {
        val o = me()
        Profile(o.getString("id"), o.optString("name"), o.optString("email"),
            o.optString("validity").takeIf { !o.isNull("validity") && it.isNotBlank() }?.let { parseTime(it) },
            o.optString("avatar_url").takeIf { it.startsWith("https://") }.orEmpty(),
            o.optString("banner_url").takeIf { it.startsWith("https://") }.orEmpty(), o.optBoolean("is_admin"))
    }

    // ---------- Banners do perfil (galeria do painel) ----------
    /** Banners liberados no painel, na ordem de lá. */
    suspend fun bannerGallery(): List<String> = withContext(Dispatchers.IO) {
        val arr = JSONObject(get("/banners", auth = false)).optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { u -> u.startsWith("https://") } }.distinct()
    }

    /** Troca a capa do perfil ("" volta para a imagem padrão do app). */
    suspend fun setBanner(url: String) = withContext(Dispatchers.IO) {
        ensureToken(); post("/me", JSONObject().put("banner_url", url)); Unit
    }

    // ---------- VIP: sem compra dentro do app (Google Play). Código de sorteio, teste grátis e histórico ----------
    data class VipLook(val enabled: Boolean, val title: String, val accent: Long, val bg: String, val perks: List<String>, val trialDays: Int)
    data class VipItem(val kind: String, val plan: String, val days: Int, val at: Long)
    data class VipHistory(val trialUsed: Boolean, val wasVip: Boolean, val items: List<VipItem>)

    suspend fun vipLook(): VipLook = withContext(Dispatchers.IO) {
        val d = JSONObject(get("/config", auth = false)).getJSONObject("data")
        val v = d.optJSONObject("vip") ?: JSONObject()
        val perks = v.optJSONArray("perks") ?: JSONArray()
        VipLook(v.optBoolean("enabled", true), v.optString("title"),
            v.optString("accent").removePrefix("#").takeIf { Regex("^[0-9a-fA-F]{6}$").matches(it) }?.let { 0xFF000000 or it.toLong(16) } ?: 0xFF3D7BFF,
            v.optString("bg").takeIf { it.startsWith("https://") }.orEmpty(),
            (0 until perks.length()).map { perks.optString(it) }.filter { it.isNotBlank() }, d.optInt("trial_days", 0))
    }
    suspend fun vipHistory(): VipHistory = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(get("/vip")).getJSONObject("data")
        val arr = o.optJSONArray("items") ?: JSONArray()
        VipHistory(o.optBoolean("trial_used"), o.optBoolean("was_vip"), (0 until arr.length()).mapNotNull { i ->
            val x = arr.optJSONObject(i) ?: return@mapNotNull null
            VipItem(x.optString("kind"), x.optString("plan"), x.optInt("days"), parseTime(x.optString("at")) ?: 0L)
        })
    }
    /** Ativa um código VIP de sorteio. "" = deu certo; senão, o motivo. */
    suspend fun redeemVipCode(code: String): String = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(post("/vip/redeem", JSONObject().put("code", code.trim())))
        if (o.optBoolean("ok")) "" else o.optString("error").ifBlank { "Código inválido." }
    }
    /** Começa o teste grátis do VIP. "" = deu certo; senão, o motivo. */
    suspend fun startVipTrial(): String = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(post("/vip/trial"))
        if (o.optBoolean("ok")) "" else o.optString("error").ifBlank { "Não foi possível agora." }
    }

    /** "O que você quer no app?": ideia, pedido de anime ou problema (vai para o painel). */
    suspend fun sendSuggestion(kind: String, body: String) = withContext(Dispatchers.IO) {
        ensureToken(); post("/suggestion", JSONObject().put("kind", kind).put("body", body.trim().take(600))); Unit
    }

    /** Código de parceiro: usa um (uma vez por conta). Devolve "" ou o motivo de não aceitar. */
    suspend fun useReferral(code: String): String = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(post("/referral", JSONObject().put("code", code.trim())))
        if (o.optBoolean("ok")) "" else o.optString("error").ifBlank { "Código não encontrado." }
    }
    /** Código de parceiro já usado nesta conta (ou null). */
    suspend fun myReferral(): String? = withContext(Dispatchers.IO) {
        ensureToken()
        JSONObject(get("/referral")).let { if (it.isNull("code")) null else it.optString("code").takeIf { c -> c.isNotBlank() } }
    }

    /** Manda uma falha do app para o painel (aba App e anúncios → Falhas). */
    suspend fun reportCrash(o: JSONObject) = withContext(Dispatchers.IO) {
        if (hasSession) runCatching { ensureToken() }
        val body = JSONObject().put("version", o.optString("version")).put("device", o.optString("device"))
            .put("android", o.optString("android")).put("screen", o.optString("screen")).put("error", o.optString("error"))
            .put("stack", o.optString("stack")).put("signature", o.optString("signature"))
        post("/crash", body); Unit
    }

    // ---------- Pedido de avaliação (RatePrompt) ----------
    data class RateState(val rated: Boolean, val count: Int, val lastPromptMillis: Long?)

    /** Resposta guardada na conta; null se não deu para ler agora. */
    suspend fun rateState(): RateState? = withContext(Dispatchers.IO) {
        runCatching {
            val o = me()
            RateState(!o.isNull("rated_app_at"), o.optInt("rate_prompt_count", 0),
                o.optString("rate_prompted_at").takeIf { !o.isNull("rate_prompted_at") && it.isNotBlank() }?.let { parseTime(it) })
        }.getOrNull()
    }

    suspend fun saveRateAnswer(rated: Boolean, count: Int) = withContext(Dispatchers.IO) {
        runCatching {
            ensureToken()
            post("/me", JSONObject().put("rate_prompt_count", count.coerceIn(0, 100)).put("rated", rated))
        }
    }

    suspend fun updateName(name: String) = withContext(Dispatchers.IO) {
        ensureToken(); post("/me", JSONObject().put("name", name))
    }

    private fun notices(arr: JSONArray) = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map {
        Notice(it.getLong("id"), it.optString("about"), it.optString("message"), it.optString("kind"),
            parseTime(it.optString("created_at")) ?: 0L, it.optString("link"))
    }

    /** Os últimos avisos da conta (gerais e dela), do mais novo para o mais antigo: a tela Avisos. */
    suspend fun recentNotices(limit: Int = 40): List<Notice> = withContext(Dispatchers.IO) {
        ensureToken()
        notices(JSONObject(get("/notices?limit=$limit")).optJSONArray("data") ?: JSONArray())
    }

    /** Avisos novos para esta conta: os gerais (para todos) e os dela. Nunca os de outra conta. */
    suspend fun notificationsAfter(lastId: Long): List<Notice> = withContext(Dispatchers.IO) {
        ensureToken()
        notices(JSONObject(get("/notices?after=$lastId&limit=20")).optJSONArray("data") ?: JSONArray())
    }

    suspend fun config(): Config = withContext(Dispatchers.IO) {
        val o = JSONObject(get("/config", auth = false)).getJSONObject("data")
        val links = o.optJSONObject("links") ?: JSONObject()
        Config(o.optString("unity_game_id"), o.optString("unity_ad_unit"), o.optBoolean("unity_test_mode"),
            o.optInt("latest_version_code"), o.optBoolean("update_required"), o.optString("update_notice"), o.optString("apk_url"),
            o.optString("bg_image_url").takeIf { it.startsWith("https://") }.orEmpty(), o.optInt("bg_dim", 35),
            o.optString("bg_stripe_color"), o.optString("logo_url").takeIf { it.startsWith("https://") }.orEmpty(),
            o.optString("unity_banner_unit"), o.optInt("ad_every_episodes", 5),
            listOf("discord", "facebook", "instagram", "twitter", "site").associateWith { k ->
                links.optString(k).trim().takeIf { it.startsWith("https://") }.orEmpty()
            }, o.optInt("help_more_every", 3),
            o.optString("seasonal_theme", "none"), o.optInt("snow_amount", 40),
            o.optString("ad_format", "break").ifBlank { "break" }, o.optInt("ad_break_seconds", 10),
            o.optBoolean("downloads_anime", false), o.optBoolean("downloads_films", false),
            o.optBoolean("maintenance", false), o.optString("maintenance_message"),
            o.optInt("watermark_seconds", 20).coerceIn(0, 600),
            o.optString("privacy_url").takeIf { it.startsWith("https://") } ?: "$SITE/privacidade",
            o.optString("delete_account_url").takeIf { it.startsWith("https://") } ?: "$SITE/excluir-conta")
    }

    /** Troca a senha: confirma a senha atual e grava a nova (os outros aparelhos saem da conta). */
    suspend fun changePassword(email: String, current: String, new: String) = withContext(Dispatchers.IO) {
        ensureToken()
        post("/auth/password", JSONObject().put("current", current).put("password", new))
        Unit
    }

    /** Exclui a conta (exigência do Google Play): confirma a senha e apaga a conta e todos os dados dela. */
    suspend fun deleteAccount(email: String, password: String) = withContext(Dispatchers.IO) {
        ensureToken()
        post("/auth/delete", JSONObject().put("password", password))
        Unit
    }

    /** Foto de perfil: vai para o servidor do site e o link fica salvo no perfil. */
    suspend fun uploadAvatar(jpeg: ByteArray): String = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(http("POST", "/avatar", contentType = "image/jpeg", raw = jpeg))
        o.optString("url").takeIf { it.startsWith("http") } ?: throw CloudError("Não foi possível enviar a foto.", 0)
    }

    /** Biblioteca do perfil: (dados, momento da última mudança em ms) ou null se ainda não existe. */
    suspend fun loadLibrary(profileId: String? = null): Pair<JSONObject, Long>? = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(get("/library?profile=" + enc(profileId ?: userId.orEmpty())))
        if (o.isNull("data")) return@withContext null
        o.getJSONObject("data") to o.optLong("at")
    }

    /** Grava a biblioteca inteira. Retorna o momento gravado em ms. */
    suspend fun saveLibrary(data: JSONObject, profileId: String? = null): Long = withContext(Dispatchers.IO) {
        ensureToken()
        JSONObject(post("/library", JSONObject().put("profile", profileId ?: userId.orEmpty()).put("data", data))).getLong("at")
    }

    // ---------- Perfis da conta (cada um com a sua biblioteca) ----------
    /** Id de perfil: o principal usa o id da conta; os outros "p<número>". */
    private val profileIdPattern = Regex("^p?[0-9]{1,19}$")
    data class ViewerProfile(val id: String, val name: String, val avatarUrl: String,
                             val setupDone: Boolean = true, val hasPin: Boolean = false) {
        val isMain get() = id == userId
    }
    private fun viewer(o: JSONObject) = ViewerProfile(o.optString("id"), o.optString("name").take(30), o.optString("avatar_url"),
        o.optBoolean("setup_done", true), o.optBoolean("has_pin", false))

    suspend fun viewerProfiles(): List<ViewerProfile> = withContext(Dispatchers.IO) {
        ensureToken()
        val arr = JSONObject(get("/profiles")).optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).map { viewer(arr.getJSONObject(it)) }.filter { profileIdPattern.matches(it.id) }
    }
    suspend fun createViewerProfile(name: String, avatarUrl: String): ViewerProfile = withContext(Dispatchers.IO) {
        ensureToken()
        viewer(JSONObject(post("/profiles/create", JSONObject().put("name", name).put("avatar_url", avatarUrl))).getJSONObject("data"))
    }
    suspend fun updateViewerProfile(id: String, name: String, avatarUrl: String) = withContext(Dispatchers.IO) {
        require(profileIdPattern.matches(id)); ensureToken()
        post("/profiles/update", JSONObject().put("id", id).put("name", name).put("avatar_url", avatarUrl)); Unit
    }
    suspend fun deleteViewerProfile(id: String) = withContext(Dispatchers.IO) {
        require(profileIdPattern.matches(id) && id != userId); ensureToken()
        post("/profiles/delete", JSONObject().put("id", id)); Unit
    }

    /** Confere a senha de 4 números do perfil (true sem senha). */
    suspend fun checkProfilePin(id: String, pin: String): Boolean = withContext(Dispatchers.IO) {
        require(profileIdPattern.matches(id)); ensureToken()
        val o = JSONObject(post("/profiles/pin-check", JSONObject().put("id", id).put("pin", pin)))
        if (!o.optBoolean("ok") && o.optString("error").contains("bloquead")) throw CloudError(o.optString("error"), 429)
        o.optBoolean("ok")
    }
    /** Cria, troca ou tira (pin vazio) a senha. false = senha atual errada. */
    suspend fun setProfilePin(id: String, pin: String, current: String?): Boolean = withContext(Dispatchers.IO) {
        require(profileIdPattern.matches(id)); ensureToken()
        val o = JSONObject(post("/profiles/pin-set", JSONObject().put("id", id).put("pin", pin).put("current", current ?: JSONObject.NULL)))
        if (!o.optBoolean("ok") && !o.optString("error").contains("atual")) throw CloudError(o.optString("error").ifBlank { "Erro ao salvar a senha." }, 400)
        o.optBoolean("ok")
    }
    /** Esqueceu a senha do perfil: confirma a senha da conta e tira a senha do perfil. */
    suspend fun resetProfilePin(id: String, email: String, accountPassword: String) = withContext(Dispatchers.IO) {
        require(profileIdPattern.matches(id)); ensureToken()
        post("/profiles/pin-reset", JSONObject().put("id", id).put("password", accountPassword)); Unit
    }

    /** Fotos de perfil que o painel liberou, separadas em colunas. */
    data class AvatarGroup(val name: String, val urls: List<String>)
    suspend fun avatarGallery(): List<AvatarGroup> = withContext(Dispatchers.IO) {
        val arr = JSONObject(get("/avatars", auth = false)).optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.mapNotNull { g ->
            val u = g.optJSONArray("urls") ?: JSONArray()
            val urls = (0 until u.length()).map { u.optString(it) }.filter { it.startsWith("https://") }
            if (urls.isEmpty()) null else AvatarGroup(g.optString("name").take(40), urls)
        }
    }

    // ---------- Abertura marcada no painel (por anime) ----------
    private val introCache = java.util.concurrent.ConcurrentHashMap<String, LongRange>()
    private val introMissing = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Trecho da abertura (ms) definido no painel para o anime, ou null. Cache de 30 min. */
    suspend fun manualIntro(animePath: String): LongRange? = withContext(Dispatchers.IO) {
        introCache[animePath]?.let { return@withContext it }
        if (System.currentTimeMillis() - (introMissing[animePath] ?: 0L) < 30 * 60_000L) return@withContext null
        runCatching {
            val o = JSONObject(get("/intro?anime=" + enc(animePath), auth = false)).optJSONObject("data")
            o?.let { it.getLong("start_sec") * 1000..it.getLong("end_sec") * 1000 }
        }.getOrNull().also { if (it != null) introCache[animePath] = it else introMissing[animePath] = System.currentTimeMillis() }
    }

    // ---------- Players próprios (painel > Episódios e players) ----------
    /** kind: "video" (link direto), "embed" (player de outro site) ou "pcloud" (link compartilhado do pCloud). */
    data class CustomMedia(val audio: String, val kind: String, val url: String) { val embed get() = kind == "embed" }
    private val mediaCache = android.util.LruCache<String, Pair<Long, List<CustomMedia>>>(32)

    /** Players cadastrados no painel para o episódio (vídeo direto ou embed). Cache de 60 s. */
    suspend fun customMedia(animePath: String, season: Int, number: Int): List<CustomMedia> = withContext(Dispatchers.IO) {
        val animeId = animePath.removePrefix("/anime/").takeIf { Regex("^[A-Za-z0-9_-]{1,80}$").matches(it) } ?: return@withContext emptyList()
        val key = "$animeId:$season:$number"
        mediaCache.get(key)?.takeIf { System.currentTimeMillis() - it.first < 60_000L }?.let { return@withContext it.second }
        val list = runCatching {
            val arr = JSONObject(get("/media?anime=" + enc(animeId) + "&season=$season&number=$number", auth = false)).optJSONArray("data") ?: JSONArray()
            (0 until minOf(arr.length(), 10)).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val url = o.optString("url")
                if (!url.startsWith("https://") || url.length > 1000) return@mapNotNull null
                val kind = o.optString("kind").ifBlank { "video" }
                if (kind == "partner") return@mapNotNull null // players de parceiros saíram do app
                CustomMedia(o.optString("audio").lowercase(), kind, url)
            }
        }.getOrDefault(emptyList())
        mediaCache.put(key, System.currentTimeMillis() to list)
        list
    }

    // ---------- Lançamentos manuais (episódios cadastrados no painel) ----------
    data class ManualRelease(val animeId: String, val title: String, val season: Int, val number: Int,
                             val audio: String, val episodeId: String?, val createdAt: String)
    @Volatile private var releasesCache: Pair<Long, List<ManualRelease>>? = null

    /** Episódios cadastrados no painel, o mais novo primeiro (data em que foi cadastrado). Cache de 60 s. */
    suspend fun recentReleases(): List<ManualRelease> = withContext(Dispatchers.IO) {
        releasesCache?.takeIf { System.currentTimeMillis() - it.first < 60_000L }?.let { return@withContext it.second }
        val id = Regex("^[A-Za-z0-9_-]{1,80}$")
        val list = runCatching {
            val arr = JSONObject(get("/releases", auth = false)).optJSONArray("data") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                if (o.optString("kind") == "partner") return@mapNotNull null
                val animeId = o.optString("anime_id").takeIf { id.matches(it) } ?: return@mapNotNull null
                ManualRelease(animeId, o.optString("anime_title").take(200), o.optInt("season", 1), o.optInt("number"),
                    o.optString("audio").lowercase(), o.optString("episode_id").takeIf { !o.isNull("episode_id") && id.matches(it) }, o.optString("created_at"))
            }
        }.getOrNull() ?: return@withContext releasesCache?.second ?: emptyList()
        releasesCache = System.currentTimeMillis() to list
        list
    }

    // ---------- Catálogo (painel > Catálogo) ----------
    data class Blocked(val id: String, val titles: List<String>)

    /** Obras bloqueadas manualmente no painel; null se não deu para ler (mantém a lista anterior). */
    suspend fun blockedAnimes(): List<Blocked>? = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONObject(get("/blocked", auth = false)).optJSONArray("data") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("anime_id").takeIf { Regex("^[A-Za-z0-9_-]{1,80}$").matches(it) } ?: return@mapNotNull null
                val t = o.optJSONArray("titles")
                val titles = (listOf(o.optString("title")) + (0 until minOf(t?.length() ?: 0, 6)).map { t!!.optString(it) })
                    .map { it.trim() }.filter { it.isNotBlank() && it.length <= 300 }.distinct()
                Blocked(id, titles)
            }
        }.getOrNull()
    }

    /** Obras próprias visíveis (sem episódios: esses vêm dos players do painel). */
    suspend fun customAnimes(): JSONArray? = withContext(Dispatchers.IO) {
        runCatching { JSONObject(get("/custom", auth = false)).optJSONArray("data") }.getOrNull()
    }

    /** Endereço dos detalhes de uma obra própria no formato da API do catálogo. */
    fun catalogUrl(path: String) = "$API/catalog?path=" + enc(path)
    /** O app só lê do servidor do Better Anime por este endereço (o resto do catálogo vem da API pública). */
    fun isCatalogUrl(url: URL) = url.protocol == "https" && url.host == "betteranime.org" && url.path == "/api/app/v1/catalog"

    // ---------- Comentários dos episódios (os mesmos do site) ----------
    data class Comment(val id: Long, val userId: String, val author: String, val avatar: String, val body: String, val createdAt: Long,
                       /** Selo azul de conta verificada (marcado pelo admin no painel). */
                       val verified: Boolean = false,
                       /** Resposta a outro comentário (um nível só). */
                       val parentId: Long? = null, val spoiler: Boolean = false, val likes: Int = 0, val liked: Boolean = false)

    suspend fun loadComments(episodeKey: String, limit: Int = 80): List<Comment> = withContext(Dispatchers.IO) {
        ensureToken()
        val arr = JSONObject(get("/comments?key=" + enc(episodeKey) + "&limit=$limit")).optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            Comment(it.getLong("id"), it.optString("user_id"), it.optString("author_name").ifBlank { "Usuário" },
                it.optString("author_avatar"), it.optString("body"), parseTime(it.optString("created_at")) ?: 0L,
                it.optBoolean("author_verified", false),
                if (it.isNull("parent_id")) null else it.optLong("parent_id"), it.optBoolean("spoiler"), it.optInt("like_count"), it.optBoolean("liked"))
        }
    }

    /** Curtir / descurtir. Devolve (curtiu, total). */
    suspend fun toggleLike(id: Long): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(post("/comments/like", JSONObject().put("id", id)))
        o.optBoolean("liked") to o.optInt("count")
    }

    suspend fun postComment(episodeKey: String, body: String, parentId: Long? = null, spoiler: Boolean = false) = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject().put("key", episodeKey).put("body", body.trim()).put("spoiler", spoiler)
        if (parentId != null) o.put("parent_id", parentId)
        post("/comments", o)
        Unit
    }

    suspend fun deleteComment(id: Long) = withContext(Dispatchers.IO) {
        ensureToken(); post("/comments/delete", JSONObject().put("id", id)); Unit
    }

    // ---------- Avaliação e reporte do episódio ----------
    /** Nota da conta para o episódio: -1 não gostei, 1 gostei, 2 amei; null = sem nota. */
    suspend fun myRating(episodeKey: String): Int? = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(get("/rating?key=" + enc(episodeKey)))
        if (o.isNull("rating")) null else o.optInt("rating")
    }

    /** Grava (ou apaga, com null) a nota da conta para o episódio. */
    suspend fun rateEpisode(episodeKey: String, animePath: String, animeTitle: String, rating: Int?) = withContext(Dispatchers.IO) {
        ensureToken()
        post("/rating", JSONObject().put("key", episodeKey).put("anime_path", animePath.take(120)).put("anime_title", animeTitle.take(160))
            .put("rating", rating ?: JSONObject.NULL))
        Unit
    }

    /** Reporta um problema do episódio para o painel. */
    suspend fun reportEpisode(episodeKey: String, animePath: String, animeTitle: String, episodeLabel: String,
                              reason: String, details: String) = withContext(Dispatchers.IO) {
        ensureToken()
        post("/report", JSONObject().put("key", episodeKey).put("anime_path", animePath.take(120))
            .put("anime_title", animeTitle.take(160)).put("episode_label", episodeLabel.take(160)).put("reason", reason)
            .put("details", details.trim().take(500)).put("app_version", com.betteranime.app.BuildConfig.VERSION_CODE))
        Unit
    }

    /** Envia eventos de anúncio em lote (JSON array). Retorna true se o servidor aceitou. */
    suspend fun sendAdEvents(rows: JSONArray): Boolean = withContext(Dispatchers.IO) {
        if (rows.length() == 0 || !hasSession) return@withContext true
        runCatching { ensureToken(); http("POST", "/ad-events", rows.toString()); true }.getOrDefault(false)
    }

    private fun parseTime(s: String): Long? = runCatching { java.time.OffsetDateTime.parse(s.replace(" ", "T")).toInstant().toEpochMilli() }.getOrNull()

    // ---------- Contas, amigos e salas (as telas ficam no site, dentro do app) ----------
    /**
     * Código de uso único (2 min) para a página do site abrir já na conta e no perfil do app.
     * null = sem login ou sem conexão (a página abre sem entrar).
     */
    suspend fun webLoginCode(profileId: String?): String? = withContext(Dispatchers.IO) {
        runCatching {
            ensureToken()
            JSONObject(post("/web-session", JSONObject().put("profile", profileId ?: userId.orEmpty()))).optString("code").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /** O nome está livre? "" quando pode usar; senão, o motivo (o nome de cada conta é único). */
    suspend fun nameAvailable(name: String): String = withContext(Dispatchers.IO) {
        runCatching {
            if (hasSession) ensureToken()
            JSONObject(get("/name-available?name=" + enc(name), auth = hasSession)).optString("message")
        }.getOrDefault("")
    }

    /** Selo de verificado da própria conta. */
    suspend fun myVerified(): Boolean = withContext(Dispatchers.IO) {
        runCatching { me().optBoolean("verified") }.getOrDefault(false)
    }

    /** Números do perfil: quantas contas sigo, quantas me seguem e se tenho o selo de verificado. */
    data class MyCard(val following: Int, val followers: Int, val verified: Boolean, val role: String = "")
    suspend fun myCard(): MyCard? = withContext(Dispatchers.IO) {
        runCatching {
            val o = me()
            MyCard(o.optInt("following"), o.optInt("followers"), o.optBoolean("verified"), o.optString("staff_role"))
        }.getOrNull()
    }

    /** "Estou online" para os amigos (a cada 45 s com o app aberto). */
    suspend fun touchPresence() = withContext(Dispatchers.IO) {
        runCatching { ensureToken(); post("/presence") }
        Unit
    }

    /** Sala pública acontecendo agora (para a tela inicial). */
    data class LiveRoom(val id: String, val title: String, val animeTitle: String, val art: String, val episodeLabel: String,
                        val movie: Boolean, val ownerName: String, val ownerAvatar: String, val ownerVerified: Boolean,
                        val ownerHere: Boolean, val people: Int)

    /**
     * Salas públicas ao vivo: dono na sala ou alguém assistindo nos últimos 2 min.
     * Ordem: mais gente primeiro; empate, a que tem o dono presente. Null = sem conexão.
     */
    suspend fun liveRooms(): List<LiveRoom>? = withContext(Dispatchers.IO) {
        runCatching {
            ensureToken()
            val a = JSONObject(get("/rooms")).optJSONArray("data") ?: JSONArray()
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id")
                if (!Regex("^[a-z0-9]{16}$").matches(id)) return@mapNotNull null
                val here = o.optBoolean("owner_here")
                val people = maxOf(o.optInt("people"), if (here) 1 else 0)
                fun str(k: String) = o.optString(k).takeIf { it != "null" }.orEmpty()
                LiveRoom(id, str("title").ifBlank { "Assistindo " + str("anime_title") }.take(80), str("anime_title").take(120),
                    str("backdrop").ifBlank { str("poster") }, str("episode_label").take(40), o.optBoolean("movie"),
                    str("owner_name").ifBlank { "Alguém" }.take(30), str("owner_avatar"), o.optBoolean("owner_verified"), here, people)
            }.filter { it.ownerHere || it.people > 0 }
                .sortedWith(compareByDescending<LiveRoom> { it.people }.thenByDescending { it.ownerHere })
        }.getOrNull()
    }

    /** Cria uma sala para assistir junto e devolve o id. */
    suspend fun createRoom(animeId: String, animeTitle: String, poster: String, episodeId: String, episodeLabel: String,
                           movie: Boolean, language: String, positionSec: Long, public: Boolean): String = withContext(Dispatchers.IO) {
        ensureToken()
        val body = JSONObject().put("anime_id", animeId).put("anime_title", animeTitle.take(200)).put("poster", poster)
            .put("backdrop", "").put("episode_id", episodeId).put("episode_label", episodeLabel.take(80)).put("movie", movie)
            .put("language", language).put("position", positionSec.coerceAtLeast(0)).put("is_public", public).put("title", "")
        JSONObject(post("/rooms", body)).getString("id")
    }

    // ---------- Mangás (as obras do site; o app não recebe as +18) ----------
    data class MangaCard(val slug: String, val title: String, val cover: String, val banner: String, val kind: String,
                         val kindLabel: String, val status: String, val genres: List<String>, val views: Int, val chapters: Int,
                         val lastN: String?, val lastAt: Long?,
                         /** Só no "Continuar lendo": capítulo e página onde parou. */
                         val readN: String? = null, val readPage: Int = 0)
    data class MangaChapterRef(val n: String, val title: String, val at: Long?)
    /** [chapters] do mais novo para o mais antigo. */
    data class MangaDetail(val card: MangaCard, val synopsis: String, val altTitles: List<String>, val chapters: List<MangaChapterRef>)
    data class MangaLib(val saved: Boolean, val lastN: String?, val lastPage: Int, val read: Set<String>)
    data class MangaReactions(val like: Int = 0, val love: Int = 0, val fire: Int = 0, val dislike: Int = 0, val total: Int = 0, val mine: String? = null) {
        fun count(r: String) = when (r) { "like" -> like; "love" -> love; "fire" -> fire; "dislike" -> dislike; else -> 0 }
    }
    data class MangaChapter(val manga: MangaCard, val n: String, val title: String, val pages: List<String>, val text: String,
                            val prev: String?, val next: String?, val index: Int, val count: Int, val commentsKey: String,
                            val reactions: MangaReactions)
    data class MangaHome(val latest: List<MangaCard>, val popular: List<MangaCard>, val news: List<MangaCard>,
                         /** (formato, nome para mostrar) */
                         val kinds: List<Pair<String, String>>,
                         /** Gêneros das obras (para "Pesquisa por gênero"). */
                         val genres: List<String> = emptyList())
    data class MangaPage(val items: List<MangaCard>, val total: Int, val page: Int, val pages: Int)
    data class MangaLibrary(val saved: List<MangaCard>, val reading: List<MangaCard>)

    private fun strings(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } }
    private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).ifBlank { null }
    private fun mangaCard(o: JSONObject) = MangaCard(
        o.optString("slug"), o.optString("title").take(300), o.optString("cover"), o.optString("banner"), o.optString("kind"),
        o.optString("kind_label").ifBlank { o.optString("kind") }, o.optString("status"), strings(o.optJSONArray("genres")),
        o.optInt("views"), o.optInt("chapters"), o.str("last_n"), o.str("last_at")?.let { parseTime(it) },
        o.str("read_n"), o.optInt("read_page"))
    private fun mangaCards(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { mangaCard(a.getJSONObject(it)) }
    private fun reactions(o: JSONObject?) = if (o == null) MangaReactions() else
        MangaReactions(o.optInt("like"), o.optInt("love"), o.optInt("fire"), o.optInt("dislike"), o.optInt("total"), o.str("mine"))
    /** Perfil atual (o principal usa o id da conta). */
    private fun mangaProfile(profile: String?) = profile?.ifBlank { null } ?: userId.orEmpty()

    suspend fun mangaHome(): MangaHome = withContext(Dispatchers.IO) {
        ensureToken()
        val d = JSONObject(get("/mangas/home")).getJSONObject("data")
        val kinds = d.optJSONArray("kinds") ?: JSONArray()
        MangaHome(mangaCards(d.optJSONArray("latest")), mangaCards(d.optJSONArray("popular")), mangaCards(d.optJSONArray("news")),
            (0 until kinds.length()).map { kinds.getJSONObject(it) }.map { it.optString("kind") to it.optString("label").ifBlank { it.optString("kind") } },
            strings(d.optJSONArray("genres")))
    }

    /** [letter]: "A".."Z" ou "#" (número/símbolo); [genre]: nome do gênero. */
    suspend fun mangaList(page: Int, q: String = "", kind: String = "", order: String = "recentes", letter: String = "", genre: String = ""): MangaPage = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(get("/mangas?page=$page&q=" + enc(q) + "&kind=" + enc(kind) + "&order=" + enc(order) +
            (if (letter.isNotBlank()) "&letter=" + enc(letter) else "") + (if (genre.isNotBlank()) "&genre=" + enc(genre) else "")))
        MangaPage(mangaCards(o.optJSONArray("data")), o.optInt("total"), o.optInt("page", page), o.optInt("pages", 1))
    }

    suspend fun manga(slug: String, profile: String?): Pair<MangaDetail, MangaLib?> = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(get("/manga?slug=" + enc(slug) + "&profile=" + enc(mangaProfile(profile))))
        val d = o.getJSONObject("data")
        val list = d.optJSONArray("chapter_list") ?: JSONArray()
        val chapters = (0 until list.length()).map { list.getJSONObject(it) }
            .map { MangaChapterRef(it.optString("n"), it.optString("title"), it.str("at")?.let { t -> parseTime(t) }) }
        val lib = o.optJSONObject("lib")?.let { l ->
            MangaLib(l.optBoolean("saved"), l.str("last_n"), l.optInt("last_page"), strings(l.optJSONArray("read")).toSet())
        }
        MangaDetail(mangaCard(d), d.optString("synopsis"), strings(d.optJSONArray("alt_titles")), chapters) to lib
    }

    suspend fun mangaChapter(slug: String, n: String): MangaChapter = withContext(Dispatchers.IO) {
        ensureToken()
        val d = JSONObject(get("/manga/chapter?slug=" + enc(slug) + "&n=" + enc(n))).getJSONObject("data")
        MangaChapter(mangaCard(d.getJSONObject("manga")), d.optString("n"), d.optString("title"), strings(d.optJSONArray("pages"))
            .filter { it.startsWith("https://") }, d.optString("text"), d.str("prev"), d.str("next"), d.optInt("index"), d.optInt("count"),
            d.optString("comments_key"), reactions(d.optJSONObject("reactions")))
    }

    /** Tocar na mesma reação de novo tira a reação. */
    suspend fun mangaReact(slug: String, n: String, reaction: String): MangaReactions = withContext(Dispatchers.IO) {
        ensureToken()
        reactions(JSONObject(post("/manga/react", JSONObject().put("slug", slug).put("n", n).put("r", reaction))).optJSONObject("data"))
    }

    suspend fun mangaProgress(profile: String?, slug: String, n: String, page: Int) = withContext(Dispatchers.IO) {
        ensureToken()
        post("/manga/progress", JSONObject().put("profile", mangaProfile(profile)).put("slug", slug).put("n", n).put("page", page))
        Unit
    }

    suspend fun mangaSave(profile: String?, slug: String, on: Boolean) = withContext(Dispatchers.IO) {
        ensureToken()
        post("/manga/save", JSONObject().put("profile", mangaProfile(profile)).put("slug", slug).put("on", on))
        Unit
    }

    suspend fun mangaForget(profile: String?, slug: String) = withContext(Dispatchers.IO) {
        ensureToken()
        post("/manga/forget", JSONObject().put("profile", mangaProfile(profile)).put("slug", slug))
        Unit
    }

    suspend fun mangaLibrary(profile: String?): MangaLibrary = withContext(Dispatchers.IO) {
        ensureToken()
        val d = JSONObject(get("/manga/library?profile=" + enc(mangaProfile(profile)))).getJSONObject("data")
        MangaLibrary(mangaCards(d.optJSONArray("saved")), mangaCards(d.optJSONArray("reading")))
    }
}
