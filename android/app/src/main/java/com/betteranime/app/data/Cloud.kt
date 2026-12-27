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

/** Ligação com o Supabase do BetterAnime Painel (login, perfil/VIP, notificações e configuração). */
object Cloud {
    const val URL_BASE = "https://rexhwwqjmblsmwfyfnwo.supabase.co"
    const val KEY = "sb_publishable_cSHuHcGW0-zy9Wl4rA-15A_Nq4pNTkG"

    data class Profile(val id: String, val name: String, val email: String, val validityMillis: Long?, val avatarUrl: String = "",
                       /** Capa do perfil escolhida na galeria de banners do painel ("" = imagem padrão do app). */
                       val bannerUrl: String = "", val isAdmin: Boolean = false) {
        val isVip get() = validityMillis != null && validityMillis > System.currentTimeMillis()
    }
    data class Notice(val id: Long, val about: String, val message: String, val kind: String, val createdAt: Long = 0L,
                      /** Para onde o aviso leva (ex.: "/sala/<id>" num convite para assistir junto). */
                      val link: String = "") {
        /** Convite de amigo para uma sala (vale por 3 horas). */
        val roomLink: String? get() = link.takeIf { kind == "sala" && Regex("^/sala/[0-9a-f-]{36}$").matches(it) }
        val stale: Boolean get() = kind == "sala" && createdAt > 0 && System.currentTimeMillis() - createdAt > 3 * 3_600_000L
        /** Aviso social que leva ao perfil de quem seguiu/respondeu. */
        val profileLink: String? get() = link.takeIf { kind == "social" && Regex("^/u/[0-9a-f-]{36}$").matches(it) }
    }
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
        val watermarkSeconds: Int = 20
    )
    open class CloudError(msg: String, val status: Int = 0) : Exception(msg)
    /** Sessão realmente inválida (conta apagada, refresh recusado). Só isso encerra o login. */
    class SessionInvalid(msg: String) : CloudError(msg, 401)

    private lateinit var prefs: SharedPreferences
    private var access: String? = null
    private var refresh: String? = null
    private var expiresAt = 0L
    var userId: String? = null; private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("cloud_session", Context.MODE_PRIVATE)
        access = prefs.getString("access", null); refresh = prefs.getString("refresh", null)
        expiresAt = prefs.getLong("exp", 0); userId = prefs.getString("uid", null)
    }
    val hasSession get() = refresh != null

    private fun saveSession(o: JSONObject) {
        access = o.getString("access_token"); refresh = o.getString("refresh_token")
        expiresAt = System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000 - 60_000
        userId = o.getJSONObject("user").getString("id")
        prefs.edit().putString("access", access).putString("refresh", refresh).putLong("exp", expiresAt).putString("uid", userId).apply()
    }
    fun clear() { access = null; refresh = null; userId = null; prefs.edit().clear().apply() }

    private fun http(method: String, path: String, body: String? = null, auth: Boolean = true, prefer: String? = null): String {
        val c = URL(URL_BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = 12_000; c.readTimeout = 15_000
        c.setRequestProperty("apikey", KEY)
        c.setRequestProperty("Authorization", "Bearer " + (if (auth) access ?: KEY else KEY))
        c.setRequestProperty("Content-Type", "application/json")
        if (prefer != null) { if (prefer.isNotEmpty()) c.setRequestProperty("Prefer", prefer) }
        else if (method == "POST" && path.startsWith("/rest/")) c.setRequestProperty("Prefer", "return=minimal")
        if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
        val code = c.responseCode
        // Lê e fecha o stream sem disconnect(): a conexão TLS é reaproveitada na próxima chamada.
        val text = try { (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty() }
            catch (e: java.io.IOException) { c.disconnect(); throw e }
        if (code !in 200..299) {
            val o = runCatching { JSONObject(text) }.getOrNull()
            val raw = o?.optString("msg")?.ifBlank { null } ?: o?.optString("error_description")?.ifBlank { null } ?: o?.optString("message")?.ifBlank { null } ?: o?.optString("error")?.ifBlank { null } ?: "Erro $code"
            throw CloudError(translate(raw), code)
        }
        return text
    }
    private fun translate(m: String) = when {
        m.contains("Invalid login", true) -> "Email ou senha incorretos."
        m.contains("already registered", true) -> "Este email já está cadastrado."
        m.contains("Email not confirmed", true) -> "Não foi possível entrar agora. Tente de novo em instantes."
        m.contains("Password should", true) -> "A senha deve ter pelo menos 6 caracteres."
        m.contains("valid email", true) || m.contains("invalid format", true) -> "Email inválido."
        else -> m
    }

    // Uma renovação por vez: duas renovações paralelas com o mesmo refresh token derrubariam a sessão.
    private val refreshLock = kotlinx.coroutines.sync.Mutex()

    private suspend fun ensureToken() = refreshLock.withLock { ensureTokenLocked() }

    private fun ensureTokenLocked() {
        if (access != null && System.currentTimeMillis() < expiresAt) return
        val r = refresh ?: throw SessionInvalid("Sessão expirada.")
        val o = try {
            JSONObject(http("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", r).toString(), auth = false))
        } catch (e: CloudError) {
            if (e.status in 400..401) throw SessionInvalid("Sessão expirada. Entre novamente.") else throw e
        }
        saveSession(o)
    }

    // ---------- Login da TV pelo QR Code ----------
    data class TvCode(val code: String, val key: String)
    /** A TV pede um código de 6 letras (vale 10 minutos). */
    suspend fun tvLoginStart(): TvCode = withContext(Dispatchers.IO) {
        val o = JSONObject(http("POST", "/rest/v1/rpc/tv_login_start", JSONObject().put("p_device", android.os.Build.MODEL.orEmpty()).toString(), auth = false, prefer = ""))
        TvCode(o.getString("code"), o.getString("key"))
    }
    /** Pergunta se o celular já aprovou. "ok" = entrou (sessão salva); "waiting", "expired" ou "invalid". */
    suspend fun tvLoginPoll(c: TvCode): String = withContext(Dispatchers.IO) {
        val o = JSONObject(http("POST", "/functions/v1/tv-login", JSONObject().put("code", c.code).put("key", c.key).toString(), auth = false))
        val st = o.optString("status")
        if (st == "ok") saveSession(JSONObject(http("POST", "/auth/v1/verify",
            JSONObject().put("type", "magiclink").put("token_hash", o.getString("token_hash")).toString(), auth = false)))
        st
    }
    /** No celular: libera a TV que mostra esse código. "" = deu certo; senão, o motivo. */
    suspend fun tvLoginApprove(code: String): String = withContext(Dispatchers.IO) {
        ensureToken()
        http("POST", "/rest/v1/rpc/tv_login_approve", JSONObject().put("p_code", code).toString(), prefer = "").trim().trim('"')
    }

    suspend fun signIn(email: String, password: String) = withContext(Dispatchers.IO) {
        saveSession(JSONObject(http("POST", "/auth/v1/token?grant_type=password",
            JSONObject().put("email", email.trim()).put("password", password).toString(), auth = false)))
    }

    suspend fun signUp(name: String, email: String, password: String) = withContext(Dispatchers.IO) {
        val o = JSONObject(http("POST", "/auth/v1/signup", JSONObject().put("email", email.trim()).put("password", password)
            .put("data", JSONObject().put("name", name.trim())).toString(), auth = false))
        // Sem verificação de e-mail: a conta já nasce confirmada, então entra direto.
        if (o.has("access_token")) saveSession(o)
        else saveSession(JSONObject(http("POST", "/auth/v1/token?grant_type=password",
            JSONObject().put("email", email.trim()).put("password", password).toString(), auth = false)))
    }

    suspend fun profile(): Profile = withContext(Dispatchers.IO) {
        ensureToken()
        val arr = JSONArray(http("GET", "/rest/v1/profiles?select=id,name,email,validity,avatar_url,banner_url,is_admin&id=eq.$userId"))
        if (arr.length() == 0) throw SessionInvalid("Conta não encontrada.")
        val o = arr.getJSONObject(0)
        Profile(o.getString("id"), o.optString("name"), o.optString("email"),
            o.optString("validity").takeIf { it.isNotBlank() && it != "null" }?.let { parseTime(it) },
            o.optString("avatar_url").takeIf { it.startsWith("https://") }.orEmpty(),
            o.optString("banner_url").takeIf { it.startsWith("https://") }.orEmpty(), o.optBoolean("is_admin"))
    }

    // ---------- Banners do perfil (galeria do painel) ----------
    /** Banners liberados no painel, na ordem de lá. */
    suspend fun bannerGallery(): List<String> = withContext(Dispatchers.IO) {
        val arr = JSONArray(http("GET", "/rest/v1/profile_banners?select=url&active=eq.true&order=position.asc,id.asc", auth = false))
        (0 until arr.length()).mapNotNull { arr.getJSONObject(it).optString("url").takeIf { u -> u.startsWith("https://") } }.distinct()
    }

    /** Troca a capa do perfil ("" volta para a imagem padrão do app). */
    suspend fun setBanner(url: String) = withContext(Dispatchers.IO) {
        ensureToken()
        http("PATCH", "/rest/v1/profiles?id=eq.$userId", JSONObject().put("banner_url", url).toString(), prefer = "return=minimal")
        Unit
    }

    // ---------- VIP: planos, código de sorteio, teste grátis e histórico ----------
    data class VipBenefit(val text: String, val ok: Boolean)
    data class VipPlan(val id: String, val period: String, val name: String, val months: Int, val price: Double, val oldPrice: Double?,
                       val badge: String, val note: String, val image: String, val button: String, val benefits: List<VipBenefit>)
    data class VipOffer(val month: Double, val year: Double, val buyLink: String, val trialDays: Int,
                        val plans: List<VipPlan> = emptyList(), val bg: String = "", val title: String = "", val subtitle: String = "",
                        val payMode: String = "link", val accent: Long = 0xFF3D7BFF, val terms: String = "")
    data class VipItem(val kind: String, val plan: String, val days: Int, val amount: Double, val at: Long)
    data class VipHistory(val trialUsed: Boolean, val wasVip: Boolean, val items: List<VipItem>)
    suspend fun vipOffer(): VipOffer = withContext(Dispatchers.IO) {
        val o = JSONArray(http("GET", "/rest/v1/app_config?select=vip_price_month,vip_price_year,vip_buy_link,vip_trial_days,vip_plans,vip_bg_url,vip_title,vip_subtitle,pay_mode,vip_accent,vip_terms&id=eq.1", auth = false)).getJSONObject(0)
        val arr = o.optJSONArray("vip_plans") ?: JSONArray()
        val plans = (0 until arr.length()).mapNotNull { i ->
            val p = arr.optJSONObject(i) ?: return@mapNotNull null
            if (!p.optBoolean("active", true)) return@mapNotNull null
            val b = p.optJSONArray("benefits") ?: JSONArray()
            VipPlan(p.optString("id"), if (p.optString("period") == "ano") "ano" else "mes", p.optString("name", "VIP"), p.optInt("months", 1),
                p.optDouble("price", 0.0), p.optDouble("old_price", 0.0).takeIf { it > 0 }, p.optString("badge"), p.optString("note"),
                p.optString("image").takeIf { it.startsWith("https://") }.orEmpty(), p.optString("button").ifBlank { "Assinar agora" },
                (0 until b.length()).mapNotNull { j -> b.optJSONObject(j)?.let { x -> VipBenefit(x.optString("t"), x.optBoolean("ok", true)) }?.takeIf { it.text.isNotBlank() } })
        }.filter { it.id.isNotBlank() && it.price > 0 }
        VipOffer(o.optDouble("vip_price_month", 12.0), o.optDouble("vip_price_year", 119.0),
            o.optString("vip_buy_link").trim().takeIf { it.startsWith("https://") }.orEmpty(), o.optInt("vip_trial_days", 0),
            plans, o.optString("vip_bg_url").trim().takeIf { it.startsWith("https://") }.orEmpty(),
            o.optString("vip_title"), o.optString("vip_subtitle"), o.optString("pay_mode", "link"),
            o.optString("vip_accent").removePrefix("#").takeIf { Regex("^[0-9a-fA-F]{6}$").matches(it) }?.let { 0xFF000000 or it.toLong(16) } ?: 0xFF3D7BFF,
            o.optString("vip_terms"))
    }
    /** Cria o pagamento no Mercado Pago e devolve o link para abrir. */
    suspend fun vipCheckout(planId: String): String = withContext(Dispatchers.IO) {
        ensureToken()
        val r = JSONObject(http("POST", "/functions/v1/mp-checkout", JSONObject().put("plan_id", planId).toString()))
        r.optString("url").takeIf { it.startsWith("https://") } ?: throw CloudError(r.optString("error").ifBlank { "Não foi possível abrir o pagamento." }, 0)
    }
    suspend fun vipHistory(): VipHistory = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(http("POST", "/rest/v1/rpc/my_vip_history", "{}", prefer = ""))
        val arr = o.optJSONArray("items") ?: JSONArray()
        VipHistory(o.optBoolean("trial_used"), o.optBoolean("was_vip"), (0 until arr.length()).mapNotNull { i ->
            val x = arr.optJSONObject(i) ?: return@mapNotNull null
            VipItem(x.optString("kind"), x.optString("plan"), x.optInt("days"), x.optDouble("amount", 0.0),
                runCatching { java.time.OffsetDateTime.parse(x.optString("at")).toInstant().toEpochMilli() }.getOrDefault(0L))
        })
    }
    /** Ativa um código VIP de sorteio. "" = deu certo; senão, o motivo. */
    suspend fun redeemVipCode(code: String): String = withContext(Dispatchers.IO) {
        ensureToken()
        http("POST", "/rest/v1/rpc/redeem_vip_code", JSONObject().put("p_code", code.trim()).toString(), prefer = "").trim().trim('"')
    }
    /** Começa o teste grátis do VIP. "" = deu certo; senão, o motivo. */
    suspend fun startVipTrial(): String = withContext(Dispatchers.IO) {
        ensureToken()
        http("POST", "/rest/v1/rpc/start_vip_trial", "{}", prefer = "").trim().trim('"')
    }

    /** "O que você quer no app?": ideia, pedido de anime ou problema (vai para o painel). */
    suspend fun sendSuggestion(kind: String, body: String) = withContext(Dispatchers.IO) {
        ensureToken()
        http("POST", "/rest/v1/suggestions", JSONObject().put("user_id", userId).put("kind", kind).put("body", body.trim().take(600)).toString())
        Unit
    }

    /** Código de parceiro: usa um (uma vez por conta). Devolve "" ou o motivo de não aceitar. */
    suspend fun useReferral(code: String): String = withContext(Dispatchers.IO) {
        ensureToken()
        http("POST", "/rest/v1/rpc/use_referral_code", JSONObject().put("p_code", code.trim()).toString(), prefer = "").trim().trim('"')
    }
    /** Código de parceiro já usado nesta conta (ou null). */
    suspend fun myReferral(): String? = withContext(Dispatchers.IO) {
        ensureToken()
        http("POST", "/rest/v1/rpc/my_referral", "{}", prefer = "").trim().trim('"').takeIf { it.isNotBlank() && it != "null" }
    }

    /** Manda uma falha do app para o painel (aba Falhas). Sem login, não manda. */
    suspend fun reportCrash(o: JSONObject) = withContext(Dispatchers.IO) {
        if (refresh == null) return@withContext
        ensureToken()
        val body = JSONObject().put("p_version", o.optString("version")).put("p_device", o.optString("device"))
            .put("p_android", o.optString("android")).put("p_screen", o.optString("screen")).put("p_error", o.optString("error"))
            .put("p_stack", o.optString("stack")).put("p_signature", o.optString("signature"))
            .put("p_at", java.time.Instant.ofEpochMilli(o.optLong("at", System.currentTimeMillis())).toString())
        http("POST", "/rest/v1/rpc/report_crash", body.toString(), prefer = ""); Unit
    }

    // ---------- Pedido de avaliação (RatePrompt) ----------
    data class RateState(val rated: Boolean, val count: Int, val lastPromptMillis: Long?)

    /** Resposta guardada na conta; null se não deu para ler agora. */
    suspend fun rateState(): RateState? = withContext(Dispatchers.IO) {
        runCatching {
            ensureToken()
            val arr = JSONArray(http("GET", "/rest/v1/profiles?select=rated_app_at,rate_prompt_count,rate_prompted_at&id=eq.$userId"))
            val o = arr.optJSONObject(0) ?: return@runCatching null
            RateState(!o.isNull("rated_app_at"), o.optInt("rate_prompt_count", 0),
                o.optString("rate_prompted_at").takeIf { !o.isNull("rate_prompted_at") && it.isNotBlank() }?.let { parseTime(it) })
        }.getOrNull()
    }

    suspend fun saveRateAnswer(rated: Boolean, count: Int) = withContext(Dispatchers.IO) {
        runCatching {
            ensureToken()
            val now = java.time.Instant.now().toString()
            val body = JSONObject().put("rate_prompt_count", count.coerceIn(0, 100)).put("rate_prompted_at", now)
            if (rated) body.put("rated_app_at", now)
            http("PATCH", "/rest/v1/profiles?id=eq.$userId", body.toString())
        }
    }

    suspend fun updateName(name: String) = withContext(Dispatchers.IO) {
        ensureToken(); http("PATCH", "/rest/v1/profiles?id=eq.$userId", JSONObject().put("name", name).toString())
    }

    /** Os últimos avisos da conta (gerais e dela), do mais novo para o mais antigo: a tela Avisos. */
    suspend fun recentNotices(limit: Int = 40): List<Notice> = withContext(Dispatchers.IO) {
        ensureToken()
        val uid = userId ?: return@withContext emptyList()
        val arr = JSONArray(http("GET", "/rest/v1/notifications?select=id,about,message,kind,user_id,created_at,link" +
            "&or=(user_id.is.null,user_id.eq.$uid)&order=id.desc&limit=$limit"))
        (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { o -> o.isNull("user_id") || o.optString("user_id") == uid }
            .map { Notice(it.getLong("id"), it.optString("about"), it.optString("message"), it.optString("kind"),
                parseTime(it.optString("created_at")) ?: 0L, it.optString("link")) }
    }

    /** Avisos novos para esta conta: os gerais (para todos) e os dela. Nunca os de outra conta (ex.: o VIP de outra pessoa). */
    suspend fun notificationsAfter(lastId: Long): List<Notice> = withContext(Dispatchers.IO) {
        ensureToken()
        val uid = userId ?: return@withContext emptyList()
        val arr = JSONArray(http("GET", "/rest/v1/notifications?select=id,about,message,kind,user_id,created_at,link&id=gt.$lastId" +
            "&or=(user_id.is.null,user_id.eq.$uid)&order=id.asc&limit=20"))
        (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { o -> o.isNull("user_id") || o.optString("user_id") == uid }
            .map { Notice(it.getLong("id"), it.optString("about"), it.optString("message"), it.optString("kind"),
                parseTime(it.optString("created_at")) ?: 0L, it.optString("link")) }
    }

    suspend fun config(): Config = withContext(Dispatchers.IO) {
        val o = JSONArray(http("GET", "/rest/v1/app_config?select=*&id=eq.1", auth = false)).getJSONObject(0)
        Config(o.optString("unity_game_id"), o.optString("unity_ad_unit"), o.optBoolean("unity_test_mode"),
            o.optInt("latest_version_code"), o.optBoolean("update_required"), o.optString("update_notice"), o.optString("apk_url"),
            o.optString("bg_image_url").takeIf { it.startsWith("https://") }.orEmpty(), o.optInt("bg_dim", 35),
            o.optString("bg_stripe_color"), o.optString("logo_url").takeIf { it.startsWith("https://") }.orEmpty(),
            o.optString("unity_banner_unit"), o.optInt("ad_every_episodes", 5),
            listOf("discord", "facebook", "instagram", "twitter", "site").associateWith { k ->
                o.optString("link_$k").trim().takeIf { it.startsWith("https://") }.orEmpty()
            }, o.optInt("help_more_every", 3),
            o.optString("seasonal_theme", "none"), o.optInt("snow_amount", 40),
            o.optString("ad_format", "break").ifBlank { "break" }, o.optInt("ad_break_seconds", 10),
            o.optBoolean("downloads_anime", false), o.optBoolean("downloads_films", false),
            o.optBoolean("maintenance", false), o.optString("maintenance_message"),
            o.optInt("watermark_seconds", 20).coerceIn(0, 600))
    }

    /** Troca a senha: confirma a senha atual entrando de novo e então grava a nova. */
    suspend fun changePassword(email: String, current: String, new: String) = withContext(Dispatchers.IO) {
        try {
            saveSession(JSONObject(http("POST", "/auth/v1/token?grant_type=password",
                JSONObject().put("email", email).put("password", current).toString(), auth = false)))
        } catch (e: CloudError) { throw CloudError(if (e.status == 400) "Senha atual incorreta." else e.message ?: "Erro", e.status) }
        http("PUT", "/auth/v1/user", JSONObject().put("password", new).toString())
        Unit
    }

    /**
     * Exclui a conta (exigência do Google Play). Confirma a senha entrando de novo e chama a função
     * delete-account, que apaga a foto e o usuário; o resto dos dados sai junto (cascade no banco).
     */
    suspend fun deleteAccount(email: String, password: String) = withContext(Dispatchers.IO) {
        try {
            saveSession(JSONObject(http("POST", "/auth/v1/token?grant_type=password",
                JSONObject().put("email", email).put("password", password).toString(), auth = false)))
        } catch (e: CloudError) { throw CloudError(if (e.status == 400) "Senha incorreta." else e.message ?: "Erro", e.status) }
        http("POST", "/functions/v1/delete-account", JSONObject().put("confirm", "EXCLUIR").toString())
        Unit
    }

    /**
     * Foto de perfil no Cloudinary: pede assinatura à função avatar-sign (o API secret fica no servidor),
     * envia direto ao Cloudinary e grava no perfil o link otimizado (256×256, recorte no rosto, formato/qualidade automáticos).
     */
    suspend fun uploadAvatar(jpeg: ByteArray): String = withContext(Dispatchers.IO) {
        ensureToken()
        val uid = userId ?: throw SessionInvalid("Sessão expirada.")
        // Cloudinary não configurado no painel (503): guarda no armazenamento do próprio Supabase.
        val sign = try { JSONObject(http("POST", "/functions/v1/avatar-sign", "{}")) }
            catch (e: CloudError) { if (e.status == 503) return@withContext uploadAvatarSupabase(uid, jpeg) else throw e }
        val boundary = "----BA" + System.currentTimeMillis()
        val c = URL(sign.getString("upload_url")).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.connectTimeout = 15_000; c.readTimeout = 30_000; c.doOutput = true
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        c.outputStream.buffered().use { out ->
            fun field(name: String, value: String) {
                out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
            }
            for (k in listOf("api_key", "signature", "public_id", "overwrite", "invalidate", "timestamp", "transformation"))
                field(k, sign.getString(k))
            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"avatar.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".toByteArray())
            out.write(jpeg)
            out.write("\r\n--$boundary--\r\n".toByteArray())
        }
        val code = c.responseCode
        val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val msg = runCatching { JSONObject(body).getJSONObject("error").getString("message") }.getOrNull()
            throw CloudError("Não foi possível enviar a foto" + (msg?.let { ": $it" } ?: " (HTTP $code)."), code)
        }
        val version = JSONObject(body).optLong("version")
        val cloud = sign.optString("cloud").filter { it.isLetterOrDigit() || it == '_' || it == '-' }.ifBlank { "r3ilptma" }
        val url = "https://res.cloudinary.com/$cloud/image/upload/c_fill,g_auto,w_256,h_256/f_auto,q_auto/v$version/betteranime/avatars/$uid"
        http("PATCH", "/rest/v1/profiles?id=eq.$uid", JSONObject().put("avatar_url", url).toString())
        url
    }

    /** Alternativa sem Cloudinary: bucket "avatars" do Supabase (cada usuário só grava o próprio arquivo). */
    private fun uploadAvatarSupabase(uid: String, jpeg: ByteArray): String {
        val c = URL("$URL_BASE/storage/v1/object/avatars/$uid.jpg").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.connectTimeout = 12_000; c.readTimeout = 20_000; c.doOutput = true
        c.setRequestProperty("apikey", KEY); c.setRequestProperty("Authorization", "Bearer $access")
        c.setRequestProperty("Content-Type", "image/jpeg"); c.setRequestProperty("x-upsert", "true")
        c.outputStream.use { it.write(jpeg) }
        val code = c.responseCode
        runCatching { (if (code in 200..299) c.inputStream else c.errorStream)?.close() }
        if (code !in 200..299) throw CloudError("Não foi possível enviar a foto (HTTP $code).", code)
        val url = "$URL_BASE/storage/v1/object/public/avatars/$uid.jpg?v=${System.currentTimeMillis()}"
        http("PATCH", "/rest/v1/profiles?id=eq.$uid", JSONObject().put("avatar_url", url).toString())
        return url
    }

    /** Biblioteca do perfil: (dados, momento da última gravação em ms) ou null se ainda não existe.
     *  O perfil principal (id igual ao da conta) fica em user_library; os outros em profile_library. */
    suspend fun loadLibrary(profileId: String? = null): Pair<JSONObject, Long>? = withContext(Dispatchers.IO) {
        ensureToken()
        val extra = profileId != null && profileId != userId && uuid.matches(profileId)
        val arr = JSONArray(http("GET", if (extra) "/rest/v1/profile_library?select=data,updated_at&profile_id=eq.$profileId"
            else "/rest/v1/user_library?select=data,updated_at&user_id=eq.$userId"))
        if (arr.length() == 0) return@withContext null
        val o = arr.getJSONObject(0)
        o.getJSONObject("data") to (parseTime(o.getString("updated_at")) ?: 0L)
    }

    /** Grava a biblioteca inteira (upsert). Retorna o momento gravado em ms. */
    suspend fun saveLibrary(data: JSONObject, profileId: String? = null): Long = withContext(Dispatchers.IO) {
        ensureToken()
        val now = System.currentTimeMillis()
        val extra = profileId != null && profileId != userId && uuid.matches(profileId)
        val row = JSONObject().put("user_id", userId).put("data", data).put("updated_at", java.time.Instant.ofEpochMilli(now).toString())
        if (extra) row.put("profile_id", profileId)
        val target = if (extra) "profile_library?on_conflict=profile_id" else "user_library?on_conflict=user_id"
        val c = URL("$URL_BASE/rest/v1/$target").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.connectTimeout = 12_000; c.readTimeout = 15_000; c.doOutput = true
        c.setRequestProperty("apikey", KEY); c.setRequestProperty("Authorization", "Bearer $access")
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
        c.outputStream.use { it.write(row.toString().toByteArray()) }
        val code = c.responseCode
        runCatching { (if (code in 200..299) c.inputStream else c.errorStream)?.close() }
        if (code !in 200..299) throw CloudError("Falha ao salvar a biblioteca (HTTP $code).", code)
        now
    }

    // ---------- Perfis da conta (cada um com a sua biblioteca) ----------
    private val uuid = Regex("[0-9a-fA-F-]{36}")
    data class ViewerProfile(val id: String, val name: String, val avatarUrl: String,
                             val setupDone: Boolean = true, val hasPin: Boolean = false) {
        val isMain get() = id == userId
    }
    private fun viewer(o: JSONObject) = ViewerProfile(o.optString("id"), o.optString("name").take(30), o.optString("avatar_url"),
        o.optBoolean("setup_done", true), o.optBoolean("has_pin", false))
    private const val VIEWER_COLS = "id,name,avatar_url,setup_done,has_pin"

    suspend fun viewerProfiles(): List<ViewerProfile> = withContext(Dispatchers.IO) {
        ensureToken()
        val arr = JSONArray(http("GET", "/rest/v1/viewer_profiles?select=$VIEWER_COLS&user_id=eq.$userId&order=position.asc,created_at.asc"))
        (0 until arr.length()).map { viewer(arr.getJSONObject(it)) }.filter { uuid.matches(it.id) }
    }
    suspend fun createViewerProfile(name: String, avatarUrl: String): ViewerProfile = withContext(Dispatchers.IO) {
        ensureToken()
        val body = JSONObject().put("user_id", userId).put("name", name).put("avatar_url", avatarUrl)
        viewer(JSONArray(http("POST", "/rest/v1/viewer_profiles?select=$VIEWER_COLS", body.toString(), prefer = "return=representation")).getJSONObject(0))
    }
    suspend fun updateViewerProfile(id: String, name: String, avatarUrl: String) = withContext(Dispatchers.IO) {
        require(uuid.matches(id)); ensureToken()
        http("PATCH", "/rest/v1/viewer_profiles?id=eq.$id", JSONObject().put("name", name).put("avatar_url", avatarUrl).put("setup_done", true).toString())
        // A foto do perfil principal também é a da conta (comentários).
        if (id == userId) runCatching { http("PATCH", "/rest/v1/profiles?id=eq.$userId", JSONObject().put("avatar_url", avatarUrl).toString()) }
        Unit
    }
    suspend fun deleteViewerProfile(id: String) = withContext(Dispatchers.IO) {
        require(uuid.matches(id) && id != userId); ensureToken()
        http("DELETE", "/rest/v1/viewer_profiles?id=eq.$id"); Unit
    }

    /** Confere a senha de 4 números do perfil (true sem senha). */
    suspend fun checkProfilePin(id: String, pin: String): Boolean = withContext(Dispatchers.IO) {
        require(uuid.matches(id)); ensureToken()
        http("POST", "/rest/v1/rpc/check_profile_pin", JSONObject().put("p_profile", id).put("p_pin", pin).toString(), prefer = "").trim() == "true"
    }
    /** Cria, troca ou tira (pin vazio) a senha. false = senha atual errada. */
    suspend fun setProfilePin(id: String, pin: String, current: String?): Boolean = withContext(Dispatchers.IO) {
        require(uuid.matches(id)); ensureToken()
        val body = JSONObject().put("p_profile", id).put("p_pin", pin).put("p_current", current ?: JSONObject.NULL)
        http("POST", "/rest/v1/rpc/set_profile_pin", body.toString(), prefer = "").trim().trim('"') == "ok"
    }
    /** Esqueceu a senha do perfil: confirma a senha da conta e tira a senha do perfil. */
    suspend fun resetProfilePin(id: String, email: String, accountPassword: String) = withContext(Dispatchers.IO) {
        require(uuid.matches(id))
        try {
            saveSession(JSONObject(http("POST", "/auth/v1/token?grant_type=password",
                JSONObject().put("email", email).put("password", accountPassword).toString(), auth = false)))
        } catch (e: CloudError) { throw CloudError(if (e.status == 400) "Senha da conta incorreta." else e.message ?: "Erro", e.status) }
        http("POST", "/rest/v1/rpc/reset_profile_pin", JSONObject().put("p_profile", id).toString(), prefer = ""); Unit
    }

    /** Fotos de perfil que o painel liberou, separadas em colunas. */
    data class AvatarGroup(val name: String, val urls: List<String>)
    suspend fun avatarGallery(): List<AvatarGroup> = withContext(Dispatchers.IO) {
        val arr = JSONArray(http("GET", "/rest/v1/avatar_groups?select=name,position,id,avatar_images(url,position,id)&order=position.asc,id.asc", auth = false))
        (0 until arr.length()).map { arr.getJSONObject(it) }.mapNotNull { g ->
            val imgs = g.optJSONArray("avatar_images") ?: JSONArray()
            val urls = (0 until imgs.length()).map { imgs.getJSONObject(it) }
                .sortedWith(compareBy({ it.optInt("position") }, { it.optLong("id") }))
                .map { it.optString("url") }.filter { it.startsWith("https://") }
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
        val key = java.net.URLEncoder.encode(animePath, "UTF-8")
        runCatching {
            val arr = JSONArray(http("GET", "/rest/v1/anime_intros?select=start_sec,end_sec&anime_path=eq.$key", auth = false))
            if (arr.length() == 0) null else arr.getJSONObject(0).let { it.getLong("start_sec") * 1000..it.getLong("end_sec") * 1000 }
        }.getOrNull().also { if (it != null) introCache[animePath] = it else introMissing[animePath] = System.currentTimeMillis() }
    }

    // ---------- Players próprios (painel > Mídias) ----------
    /** kind: "video" (link direto), "embed" (player de outro site) ou "pcloud" (link compartilhado do pCloud). */
    data class CustomMedia(val audio: String, val kind: String, val url: String) { val embed get() = kind == "embed" }
    private val mediaCache = android.util.LruCache<String, Pair<Long, List<CustomMedia>>>(32)

    /** Players cadastrados no painel para o episódio (vídeo direto ou embed). Cache de 60 s. */
    suspend fun customMedia(animePath: String, season: Int, number: Int): List<CustomMedia> = withContext(Dispatchers.IO) {
        val animeId = animePath.removePrefix("/anime/").takeIf { Regex("^[A-Za-z0-9_-]{1,80}$").matches(it) } ?: return@withContext emptyList()
        val key = "$animeId:$season:$number"
        mediaCache.get(key)?.takeIf { System.currentTimeMillis() - it.first < 60_000L }?.let { return@withContext it.second }
        val list = runCatching {
            val arr = JSONArray(http("GET", "/rest/v1/episode_media?select=audio,kind,url&anime_id=eq.$animeId&season=eq.$season&number=eq.$number", auth = false))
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
            val arr = JSONArray(http("GET", "/rest/v1/episode_media?select=anime_id,anime_title,season,number,audio,episode_id,kind,created_at" +
                "&order=created_at.desc&limit=200", auth = false))
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                if (o.optString("kind") == "partner") return@mapNotNull null
                val animeId = o.optString("anime_id").takeIf { id.matches(it) } ?: return@mapNotNull null
                ManualRelease(animeId, o.optString("anime_title").take(200), o.optInt("season", 1), o.optInt("number"),
                    o.optString("audio").lowercase(), o.optString("episode_id").takeIf { id.matches(it) }, o.optString("created_at"))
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
            val arr = JSONArray(http("GET", "/rest/v1/blocked_animes?select=anime_id,title,titles&limit=5000", auth = false))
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

    /** Obras próprias visíveis (sem episódios: esses vêm de episode_media). */
    suspend fun customAnimes(): JSONArray? = withContext(Dispatchers.IO) {
        runCatching {
            JSONArray(http("GET", "/rest/v1/custom_animes?select=id,title,title_alt,format,audio,year,genres,poster_url" +
                "&visible=eq.true&order=created_at.desc&limit=300", auth = false))
        }.getOrNull()
    }

    // ---------- Comentários dos episódios (do próprio app) ----------
    data class Comment(val id: Long, val userId: String, val author: String, val avatar: String, val body: String, val createdAt: Long,
                       /** Selo azul de conta verificada (marcado pelo admin no painel). */
                       val verified: Boolean = false,
                       /** Resposta a outro comentário (um nível só). */
                       val parentId: Long? = null, val spoiler: Boolean = false, val likes: Int = 0, val liked: Boolean = false)

    suspend fun loadComments(episodeKey: String, limit: Int = 80): List<Comment> = withContext(Dispatchers.IO) {
        ensureToken()
        val key = java.net.URLEncoder.encode(episodeKey, "UTF-8")
        val arr = JSONArray(http("GET", "/rest/v1/episode_comments?select=id,user_id,author_name,author_avatar,author_verified,body,created_at,parent_id,spoiler,like_count" +
            "&episode_key=eq.$key&order=created_at.desc&limit=$limit"))
        val rows = (0 until arr.length()).map { arr.getJSONObject(it) }
        // Quais eu curti (uma consulta só para os comentários da tela).
        val mine = if (rows.isEmpty()) emptySet() else runCatching {
            val ids = rows.joinToString(",") { it.getLong("id").toString() }
            val l = JSONArray(http("GET", "/rest/v1/comment_likes?select=comment_id&user_id=eq.$userId&comment_id=in.($ids)"))
            (0 until l.length()).map { l.getJSONObject(it).getLong("comment_id") }.toSet()
        }.getOrDefault(emptySet())
        rows.map {
            val id = it.getLong("id")
            Comment(id, it.optString("user_id"), it.optString("author_name").ifBlank { "Usuário" },
                it.optString("author_avatar"), it.optString("body"), parseTime(it.optString("created_at")) ?: 0L,
                it.optBoolean("author_verified", false),
                if (it.isNull("parent_id")) null else it.optLong("parent_id"), it.optBoolean("spoiler"), it.optInt("like_count"), id in mine)
        }
    }

    /** Curtir / descurtir. Devolve (curtiu, total). */
    suspend fun toggleLike(id: Long): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject(http("POST", "/rest/v1/rpc/toggle_comment_like", JSONObject().put("p_id", id).toString(), prefer = ""))
        o.optBoolean("liked") to o.optInt("count")
    }

    suspend fun postComment(episodeKey: String, body: String, parentId: Long? = null, spoiler: Boolean = false) = withContext(Dispatchers.IO) {
        ensureToken()
        val o = JSONObject().put("episode_key", episodeKey).put("body", body.trim()).put("spoiler", spoiler)
        if (parentId != null) o.put("parent_id", parentId)
        http("POST", "/rest/v1/episode_comments", o.toString())
        Unit
    }

    suspend fun deleteComment(id: Long) = withContext(Dispatchers.IO) {
        ensureToken(); http("DELETE", "/rest/v1/episode_comments?id=eq.$id"); Unit
    }

    // ---------- Avaliação e reporte do episódio ----------
    /** Nota da conta para o episódio: -1 não gostei, 1 gostei, 2 amei; null = sem nota. */
    suspend fun myRating(episodeKey: String): Int? = withContext(Dispatchers.IO) {
        ensureToken()
        val key = java.net.URLEncoder.encode(episodeKey, "UTF-8")
        val arr = JSONArray(http("GET", "/rest/v1/episode_ratings?select=rating&episode_key=eq.$key&user_id=eq.$userId"))
        if (arr.length() == 0) null else arr.getJSONObject(0).optInt("rating")
    }

    /** Grava (ou apaga, com null) a nota da conta para o episódio. */
    suspend fun rateEpisode(episodeKey: String, animePath: String, animeTitle: String, rating: Int?) = withContext(Dispatchers.IO) {
        ensureToken()
        if (rating == null) {
            val key = java.net.URLEncoder.encode(episodeKey, "UTF-8")
            http("DELETE", "/rest/v1/episode_ratings?episode_key=eq.$key&user_id=eq.$userId")
        } else {
            val c = URL("$URL_BASE/rest/v1/episode_ratings?on_conflict=user_id,episode_key").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.connectTimeout = 12_000; c.readTimeout = 15_000
            c.setRequestProperty("apikey", KEY); c.setRequestProperty("Authorization", "Bearer $access")
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
            c.doOutput = true
            c.outputStream.use { it.write(JSONObject().put("user_id", userId).put("episode_key", episodeKey).put("anime_path", animePath.take(120))
                .put("anime_title", animeTitle.take(160)).put("rating", rating).toString().toByteArray()) }
            val code = c.responseCode
            (if (code in 200..299) c.inputStream else c.errorStream)?.close()
            if (code !in 200..299) throw CloudError("Não foi possível salvar a avaliação.", code)
        }
        Unit
    }

    /** Reporta um problema do episódio para o painel. */
    suspend fun reportEpisode(episodeKey: String, animePath: String, animeTitle: String, episodeLabel: String,
                              reason: String, details: String) = withContext(Dispatchers.IO) {
        ensureToken()
        http("POST", "/rest/v1/episode_reports", JSONObject().put("episode_key", episodeKey).put("anime_path", animePath.take(120))
            .put("anime_title", animeTitle.take(160)).put("episode_label", episodeLabel.take(160)).put("reason", reason)
            .put("details", details.trim().take(500)).put("app_version", com.betteranime.app.BuildConfig.VERSION_CODE).toString())
        Unit
    }

    /** Envia eventos de anúncio em lote (JSON array). Retorna true se o servidor aceitou. */
    suspend fun sendAdEvents(rows: JSONArray): Boolean = withContext(Dispatchers.IO) {
        if (rows.length() == 0 || !hasSession) return@withContext true
        runCatching { ensureToken(); http("POST", "/rest/v1/ad_events", rows.toString()); true }.getOrDefault(false)
    }

    private fun parseTime(s: String): Long? = runCatching { java.time.OffsetDateTime.parse(s.replace(" ", "T")).toInstant().toEpochMilli() }.getOrNull()

    // ---------- Contas, amigos e salas (as telas ficam no site, dentro do app) ----------
    /** Token atual da conta (renova se preciso) para as páginas do site abertas dentro do app. */
    suspend fun freshToken(): String? = withContext(Dispatchers.IO) {
        runCatching { ensureToken(); access }.getOrNull()
    }
    val currentToken: String? get() = access

    /** O nome está livre? "" quando pode usar; senão, o motivo (o nome de cada conta é único). */
    suspend fun nameAvailable(name: String): String = withContext(Dispatchers.IO) {
        runCatching {
            if (hasSession) ensureToken()
            val text = http("POST", "/rest/v1/rpc/name_available", JSONObject().put("p_name", name).toString(), auth = hasSession, prefer = "")
            JSONObject("{\"v\":" + text.trim().ifBlank { "\"\"" } + "}").optString("v")
        }.getOrDefault("")
    }

    /** Selo de verificado da própria conta. */
    suspend fun myVerified(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            ensureToken()
            JSONArray(http("GET", "/rest/v1/profiles?select=verified&id=eq.$userId")).optJSONObject(0)?.optBoolean("verified") ?: false
        }.getOrDefault(false)
    }

    /** Números do perfil: quantas contas sigo, quantas me seguem e se tenho o selo de verificado. */
    data class MyCard(val following: Int, val followers: Int, val verified: Boolean, val role: String = "")
    suspend fun myCard(): MyCard? = withContext(Dispatchers.IO) {
        runCatching {
            ensureToken()
            val o = JSONArray(http("POST", "/rest/v1/rpc/user_card", JSONObject().put("p_id", userId).toString(), prefer = "")).optJSONObject(0)
                ?: return@runCatching null
            MyCard(o.optInt("following"), o.optInt("followers"), o.optBoolean("verified"), o.optString("staff_role"))
        }.getOrNull()
    }

    /** "Estou online" para os amigos (a cada 45 s com o app aberto). */
    suspend fun touchPresence() = withContext(Dispatchers.IO) {
        runCatching {
            ensureToken()
            http("POST", "/rest/v1/rpc/touch_presence", JSONObject().put("p_room", JSONObject.NULL).toString(), prefer = "")
        }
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
            val a = JSONArray(http("POST", "/rest/v1/rpc/list_rooms", JSONObject().put("p_mine", false).toString(), prefer = ""))
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id")
                if (!uuid.matches(id)) return@mapNotNull null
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
        val arr = JSONArray(http("POST", "/rest/v1/watch_rooms?select=id", body.toString(), prefer = "return=representation"))
        arr.getJSONObject(0).getString("id")
    }
}
