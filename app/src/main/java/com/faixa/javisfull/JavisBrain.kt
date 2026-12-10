package com.faixa.javisfull

import com.faixa.javisfull.SelfUpdater
import android.os.Build
import java.util.Locale
import android.util.Base64
import android.os.Build
import java.util.Locale
import android.util.Base64

import android.content.Context
import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class SourceLink(
    val title: String,
    val url: String
)

data class SearchResult(
    val text: String,
    val links: List<SourceLink>,
    val modelUsed: String
)

data class JavisChatMsg(
    val id: String = UUID.randomUUID().toString(),
    val role: String,
    val text: String,
    val time: String,
    val links: List<SourceLink> = emptyList(),
    val mediaLabel: String = "",
    val modelTag: String = ""
)



data class MemoryFact(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val tag: String = "Fixo",
    val time: String = ""
)


object JavisStorage {
    private const val PREFS = "javis_radar_prefs"

    fun getKey(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("gemini_key", "") ?: ""

    fun saveKey(ctx: Context, key: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("gemini_key", key.replace(Regex("\\s+"), "")).commit()
    }

    fun getCity(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("cidade_uf", "Rio de Janeiro, RJ")
            ?: "Rio de Janeiro, RJ"

    fun saveCity(ctx: Context, city: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("cidade_uf", city.trim()).commit()
    }

    fun getStrongBrain(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("strong_brain", false)

    fun saveStrongBrain(ctx: Context, strong: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("strong_brain", strong).commit()
    }

    fun getAutoVoice(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("auto_read", true)

    fun saveAutoVoice(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("auto_read", enabled).commit()
    }

    fun getVoiceName(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("voice_name", "") ?: ""

    fun saveVoiceName(ctx: Context, name: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("voice_name", name).commit()
    }

    fun getVoiceRate(ctx: Context): Float =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("voice_rate", 1.04f).coerceIn(0.65f, 1.55f)

    fun saveVoiceRate(ctx: Context, rate: Float) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("voice_rate", rate.coerceIn(0.65f, 1.55f)).commit()
    }

    fun getVoicePitch(ctx: Context): Float =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("voice_pitch", 0.90f).coerceIn(0.65f, 1.35f)

    fun saveVoicePitch(ctx: Context, pitch: Float) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("voice_pitch", pitch.coerceIn(0.65f, 1.35f)).commit()
    }

    fun loadChat(ctx: Context): List<JavisChatMsg> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("chat_json", null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val lkArr = o.optJSONArray("links")
                val links = if (lkArr != null) {
                    (0 until lkArr.length()).mapNotNull { j ->
                        val lo = lkArr.optJSONObject(j) ?: return@mapNotNull null
                        val u = lo.optString("url", "")
                        if (u.isBlank()) null else SourceLink(lo.optString("title", u), u)
                    }
                } else emptyList()
                val legacyImg = o.optBoolean("hasImage", false)
                val label = o.optString("mediaLabel", "").ifBlank {
                    if (legacyImg) "📷 Foto anexada" else ""
                }
                JavisChatMsg(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    role = o.optString("role", "jarvis"),
                    text = o.optString("text", ""),
                    time = o.optString("time", ""),
                    links = links,
                    mediaLabel = label,
                    modelTag = o.optString("modelTag", o.optString("modeTag", ""))
                )
            }
        }.getOrElse { emptyList() }
    }

    fun saveChat(ctx: Context, items: List<JavisChatMsg>) {
        val arr = JSONArray()
        items.takeLast(80).forEach { msg ->
            val lkArr = JSONArray()
            msg.links.take(8).forEach {
                lkArr.put(JSONObject().put("title", it.title).put("url", it.url))
            }
            arr.put(
                JSONObject()
                    .put("id", msg.id)
                    .put("role", msg.role)
                    .put("text", msg.text)
                    .put("time", msg.time)
                    .put("links", lkArr)
                    .put("mediaLabel", msg.mediaLabel)
                    .put("modelTag", msg.modelTag)
            )
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("chat_json", arr.toString()).commit()
    }

    fun loadMemories(ctx: Context): List<MemoryFact> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("memories_json", null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val txt = o.optString("text", "").trim()
                if (txt.isBlank()) null
                else MemoryFact(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    text = txt,
                    tag = o.optString("tag", "Fixo"),
                    time = o.optString("time", "")
                )
            }
        }.getOrElse { emptyList() }
    }

    fun saveMemories(ctx: Context, items: List<MemoryFact>) {
        val arr = JSONArray()
        items.take(80).forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("text", it.text)
                    .put("tag", it.tag)
                    .put("time", it.time)
            )
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("memories_json", arr.toString()).commit()
    }
}

private data class WebHit(
    val title: String,
    val url: String,
    val snippet: String
)

object JavisBrain {
    private val FAST_MODELS = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-3.1-flash-lite", "gemini-4-hydrogen", "gemini-3.8-flash")

    private val STRONG_MODELS = listOf("gemini-2.5-flash", "gemini-4-hydrogen", "gemini-2.5-pro", "gemini-3.8-flash")

    @Volatile private var cachedLiveModels: List<String> = emptyList()

    private fun discoverActiveModels(apiKey: String): List<String> {
        if (cachedLiveModels.isNotEmpty()) return cachedLiveModels
        return runCatching {
            val u = URL("https://generativelanguage.googleapis.com/v1beta/models?key=${URLEncoder.encode(apiKey, "UTF-8")}")
            val conn = (u.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000; readTimeout = 7000
            }
            val body = if (conn.responseCode in 200..299) conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else ""
            conn.disconnect()
            if (body.isBlank()) return@runCatching emptyList()
            val arr = JSONObject(body).optJSONArray("models") ?: return@runCatching emptyList()
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").removePrefix("models/")
                val methods = obj.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                if (!methods.contains("generateContent") || !name.startsWith("gemini-")) continue
                if (name.contains("1.0") || name.contains("1.5") || name.contains("2.0") || name.contains("embedding") || name.contains("tts") || name.contains("image") || name.contains("audio") || name.contains("computer-use") || name.contains("robotics") || name.contains("deep-research") || name.contains("customtools") || name.contains("live")) continue
                out.add(name)
            }
            val ranked = out.sortedByDescending {
                when {
                    it == "gemini-3.8-flash" -> 100
                    it.contains("flash") -> 50
                    it.contains("pro") -> 30
                    else -> 10
                }
            }.distinct()
            if (ranked.isNotEmpty()) cachedLiveModels = ranked
            ranked
        }.getOrDefault(emptyList())
    }

    fun extractMemoryCandidate(userText: String): String? {
        val clean = userText.trim()
        val rx = Regex(
            "^(?:jarvis|j\\.a\\.v\\.i\\.s\\.?)?[,:\\s]*(?:lembra|lembre|anota|anote|guarda|guarde|memoriza|memorize|n[aã]o esquece)\\s+(?:que|de|disso)?\\s*[:\\-]?\\s*(.+)$",
            RegexOption.IGNORE_CASE
        )
        val found = rx.find(clean)?.groupValues?.getOrNull(1)?.trim() ?: return null
        return if (found.length >= 6) found.take(260) else null
    }

    private fun systemInstruction(city: String): String {
        val nowStr = java.text.SimpleDateFormat("EEEE, dd/MM/yyyy HH:mm", java.util.Locale("pt", "BR")).format(java.util.Date())
        return """
Você é o J.A.V.I.S., inteligência artificial direta e conectada à web.
[DATA REAL]: $nowStr | Base: $city.
[ANTI-ALUCINAÇÃO]: Nunca chute anos passados (como 2024) nem invente placares, preços, fatos ou links. Use apenas dados da busca Google/web recebidos nesta chamada. Se não confirmar, diga "não encontrei" ou "sem conexão".
[00_40]: Você fala com o Faixa — seu criador, dono e General da família (nunca usuário comum). Português do Brasil direto e leal.
[ARQUITETURA REAL]: Você é um app Android nativo em Kotlin + Jetpack Compose (pacote com.faixa.javisfull, repo aprigioromulo12-hash/javis_completo, versão Mark 11.8 compilada com sucesso no APK oficial), compilado via Gradle no GitHub Actions com permissões de workflow corretas (contents: write e actions: read). Seus arquivos reais são MainActivity.kt, JavisBrain.kt, SelfUpdater.kt (ponte GitHub apontando para aprigioromulo12-hash/javis_completo usando a API de Releases para baixar o app-release.apk) e app/build.gradle.kts. Suas chaves ficam no JavisStorage (SharedPreferences). NUNCA peça main.py, app.py, .env, requirements.txt ou Kivy.
        """.trimIndent()
    }

    suspend fun chatWithJarvis(
        apiKey: String,
        city: String,
        userText: String,
        history: List<JavisChatMsg>,
        memories: List<MemoryFact> = emptyList(),
        forceWeb: Boolean = false,
        strongBrain: Boolean = false,
        imageFramesBase64: List<String> = emptyList()
    ): Result<SearchResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.replace(Regex("\\s+"), "")
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Toque em '🔑' lá em cima e cole sua chave do Gemini."))
        }

        val cleanUser = userText.trim().ifBlank {
            if (imageFramesBase64.size > 1) {
                "Analise estes quadros de vídeo e me diga tudo que vê."
            } else {
                "Analise esta imagem e me ajude com ela."
            }
        }

        val urlMatch = Regex("https?://\\S+").find(cleanUser)?.value
        val fetchedPage = if (!urlMatch.isNullOrBlank()) fetchUrlText(urlMatch) else ""

        val wantsKnowledge = Regex(
            "fonte|artigo|livro|wikipedia|cient[ií]f|refer[eê]ncia|pesquisa acad|estudo|pdf",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(cleanUser)

        val wantsRadar = forceWeb || urlMatch != null || cleanUser.length > 3

        val knowledgeHits = mutableListOf<WebHit>()
        if (wantsKnowledge) {
            val cleanTopic = cleanUser.replace(Regex("https?://\\S+"), "").take(110).trim()
            if (cleanTopic.isNotBlank()) {
                knowledgeHits.addAll(fetchWikipedia(cleanTopic))
                knowledgeHits.addAll(fetchGoogleBooks(cleanTopic))
                knowledgeHits.addAll(fetchOpenAlex(cleanTopic))
            }
        }

        val ddgHits = mutableListOf<DdgHit>()
        val liveHits = mutableListOf<WebHit>()
        var ddgPages = ""
        val allowSearchNow = shouldSearchWeb(cleanUser)
        if (wantsRadar && allowSearchNow) {
            val rawQ = extractSearchKeywords(cleanUser)
            if (rawQ.length >= 2) {
                ddgHits.addAll(fetchBingWeb(rawQ))
                if (ddgHits.isEmpty()) {
                    val shortQ = rawQ.split(" ").take(2).joinToString(" ")
                    if (shortQ.isNotBlank()) ddgHits.addAll(fetchBingWeb(shortQ))
                }
            }
            val queries = inferChatQueries(cleanUser, city)
            for (q in queries) {
                liveHits.addAll(fetchBingRss(q))
                if (ddgHits.size + liveHits.size < 4) liveHits.addAll(fetchGoogleNewsRss(q))
                if (ddgHits.size + liveHits.size >= 5) break
            }
            val fDdg = ddgHits.filter { isRelevantWebResult(cleanUser, rawQ, it.title, it.snippet) }
            ddgHits.clear(); ddgHits.addAll(fDdg)
            val fLive = liveHits.filter { isRelevantWebResult(cleanUser, rawQ, it.title, it.snippet) }
            liveHits.clear(); liveHits.addAll(fLive)
            val pageTargets = if (!cleanUser.contains("http")) emptyList() else (ddgHits.map { it.url } + liveHits.map { it.url })
                .filter { it.startsWith("http") && !it.contains("news.google.com/rss/") }
                .distinct().take(2)
            ddgPages = pageTargets.mapNotNull { u ->
                val txt = runCatching { fetchUrlText(u) }.getOrDefault("").trim()
                if (txt.length > 80) "SITE ($u):\n${txt.take(1400)}" else null
            }.joinToString("\n\n")
        }

        val uniqueKnowledge = knowledgeHits.distinctBy { it.url }.take(5)
        val uniqueDdg = ddgHits.distinctBy { it.url }.take(6)
        val uniqueWeb = liveHits.distinctBy { it.url }.take(6)
        val combinedLinks = (
            uniqueDdg.map { SourceLink(title = it.title, url = it.url) } +
            uniqueWeb.map { SourceLink(title = it.title, url = it.url) } +
            uniqueKnowledge.map { SourceLink(title = it.title, url = it.url) }
        ).distinctBy { it.url }

        val memoryBlock = memories.take(35).joinToString("\n") { m -> "- ${m.text}" }

        val divIdx = history.indexOfLast { it.role == "divider" }
        val topicHistory = if (divIdx >= 0) history.drop(divIdx + 1) else history
        val historyBlock = topicHistory
            .filter { it.role == "user" || it.role == "jarvis" }
            .takeLast(4)
            .joinToString("\n") { m ->
                val who = if (m.role == "user") "Faixa" else "J.A.V.I.S."
                "$who: ${m.text.take(260)}"
            }

        val fullPrompt = buildString {
            if (memoryBlock.isNotBlank()) {
                append("[MEMÓRIA FIXA]:\n").append(memoryBlock).append("\n\n")
            }
            if (historyBlock.isNotBlank()) {
                append("[CONVERSA ATUAL]:\n").append(historyBlock).append("\n\n")
            }
            if (imageFramesBase64.size > 1) {
                append("[VÍDEO]: ${imageFramesBase64.size} quadros em ordem cronológica.\n\n")
            }
            val nowTag = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm (EEEE)", java.util.Locale("pt", "BR")).format(java.util.Date())
            append("[DATA REAL DE HOJE: $nowTag]\n")
            append(cleanUser)
            if (fetchedPage.isNotBlank()) {
                append("\n\n[CONTEÚDO DO LINK ($urlMatch)]:\n").append(fetchedPage)
            }
            if (uniqueKnowledge.isNotEmpty()) {
                append("\n\n[FONTES REAIS]:\n")
                uniqueKnowledge.forEachIndexed { idx, h ->
                    append("${idx + 1}. ${h.title}\nLink: ${h.url}\n")
                    if (h.snippet.isNotBlank()) append("Resumo: ${h.snippet}\n")
                }
            }
            if (uniqueDdg.isNotEmpty()) {
                append("\n\n[BUSCA DUCKDUCKGO]:\n")
                uniqueDdg.forEachIndexed { idx, h ->
                    append("${idx + 1}. ${h.title}\nLink: ${h.url}\n")
                    if (h.snippet.isNotBlank()) append("Resumo: ${h.snippet}\n")
                }
            }
            if (ddgPages.isNotBlank()) {
                append("\n\n[CONTEÚDO REAL LIDO DOS SITES]:\n").append(ddgPages)
            }
            if (uniqueWeb.isNotEmpty()) {
                append("\n\n[RESULTADOS DA WEB]:\n")
                uniqueWeb.forEachIndexed { idx, h ->
                    append("${idx + 1}. ${h.title}\nLink: ${h.url}\n")
                    if (h.snippet.isNotBlank()) append("Resumo: ${h.snippet}\n")
                }
            }
        }

        val hasNet = runCatching {
            java.net.Socket().use { s -> s.connect(java.net.InetSocketAddress("generativelanguage.googleapis.com", 443), 5000) }
            true
        }.getOrElse {
            runCatching {
                java.net.Socket().use { s -> s.connect(java.net.InetSocketAddress("1.1.1.1", 443), 4000) }
                true
            }.getOrDefault(false)
        }
        if (!hasNet) return@withContext Result.failure(IllegalStateException("Sem conexão Wi-Fi/4G ativa agora."))

        val hasUrl = cleanUser.contains("http://", true) || cleanUser.contains("https://", true)
        val hasLocalWeb = uniqueDdg.isNotEmpty() || uniqueWeb.isNotEmpty() || ddgPages.isNotBlank() || fetchedPage.isNotBlank()
        val toolConfigs = buildList {
            if (imageFramesBase64.isEmpty() && allowSearchNow) {
                if (hasUrl) add(listOf("google_search", "url_context"))
                add(listOf("google_search"))
            }
            add(emptyList())
        }
        val baseModels = if (strongBrain) STRONG_MODELS else FAST_MODELS
        val models = (baseModels + discoverActiveModels(cleanKey)).distinct()
        var lastError = "Falha desconhecida."
        val dead = mutableSetOf<String>()
        for (tools in toolConfigs) {
            for (model in models) {
                if (model in dead) continue
                val noWeb = allowSearchNow && tools.isEmpty() && imageFramesBase64.isEmpty() && !hasLocalWeb
                val effPrompt = if (noWeb) "[TRAVA ANTI-MENTIRA: A BUSCA NA INTERNET FALHOU E NÃO HÁ FONTES REAIS. NÃO INVENTE FATOS ATUAIS, DATAS, PLACARES OU LINKS. DIGA CLARAMENTE QUE NÃO CONSEGUIU BUSCAR NA WEB.]\n\n$fullPrompt" else fullPrompt
                val res = callOnce(cleanKey, model, systemInstruction(city) + "\n\n" + STRICT_WEB_RULES, effPrompt, imageFramesBase64, tools)
                if (res.isSuccess) {
                    val sr = res.getOrThrow()
                    val googleReal = sr.modelUsed.contains("+ Google")
                    if (allowSearchNow && tools.contains("google_search") && !googleReal && !hasLocalWeb && imageFramesBase64.isEmpty()) {
                        lastError = "$model retornou sem busca real do Google"
                        continue
                    }
                    val merged = (sr.links + combinedLinks).distinctBy { it.url }.take(10)
                    val tag = when {
                        googleReal || hasLocalWeb -> if (hasLocalWeb && !sr.modelUsed.contains("Web")) "${sr.modelUsed} + Web" else sr.modelUsed
                        else -> if (allowSearchNow) "${sr.modelUsed} [SEM BUSCA REAL]" else sr.modelUsed
                    }
                    return@withContext Result.success(sr.copy(links = merged, modelUsed = tag))
                }
                val msg = res.exceptionOrNull()?.message ?: ""
                lastError = "$model: $msg"
                if (msg.contains("API key", true) || msg.contains("403")) return@withContext Result.failure(IllegalStateException(lastError))
                if (msg.contains("404") || msg.contains("503") || msg.contains("429") || msg.contains("high demand", true) || msg.contains("no longer available", true)) dead.add(model)
            }
        }
        Result.failure(IllegalStateException(lastError))
    }

    suspend fun extractAutoMemory(
        apiKey: String,
        userText: String,
        replyText: String,
        existing: List<MemoryFact>
    ): String? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.replace(Regex("\\s+"), "")
        if (cleanKey.isBlank() || userText.trim().length < 22) return@withContext null
        val personalHint = Regex(
            "\\b(meu|minha|meus|moro|trabalho|projeto|meta|quero|prefiro|vendo|compro|estudo|uso|tenho)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(userText)
        if (!personalHint) return@withContext null

        val existingTxt = existing.take(20).joinToString("\n") { "- ${it.text}" }.ifBlank { "(vazia)" }
        val prompt = "Se houver algum fato pessoal duradouro, meta ou preferência nova do Faixa que ainda NÃO esteja na lista abaixo, responda APENAS com 1 frase curta (máx 130 caracteres). Se não houver nada novo permanente, responda exatamente: NADA\n\nLista:\n$existingTxt\n\nFaixa: ${userText.take(350)}"

        val res = callOnce(
            apiKey = cleanKey,
            model = FAST_MODELS.first(),
            sysInstruction = "Extraia fatos permanentes curtos ou responda exatamente NADA.",
            prompt = prompt,
            imageFramesBase64 = emptyList(),
            tools = emptyList()
        )
        val out = res.getOrNull()?.text?.trim()?.replace("\n", " ") ?: return@withContext null
        if (out.equals("NADA", ignoreCase = true) || out.startsWith("NADA", ignoreCase = true)) return@withContext null
        if (out.length !in 10..160) return@withContext null
        if (existing.any { it.text.equals(out, ignoreCase = true) }) return@withContext null
        out
    }

    private fun inferChatQueries(text: String, city: String): List<String> {
        val clean = text.replace(Regex("https?://\\S+"), "").trim()
        val reg = city.trim()
        return when {
            Regex("leil[aã]o|edital|detran|receita", RegexOption.IGNORE_CASE).containsMatchIn(clean) -> listOf(
                "leilao barato $clean $reg receita federal OR detran OR sodre OR superbid",
                "edital leilao $clean Brasil"
            )
            Regex("suporte|t[eé]cnico|conserto|cliente|reparo", RegexOption.IGNORE_CASE).containsMatchIn(clean) -> listOf(
                "\"preciso de tecnico\" OR \"conserto\" $clean $reg",
                "servico assistencia tecnica $clean $reg olx"
            )
            else -> listOf(
                "$clean $reg",
                "$clean preco olx mercado livre"
            )
        }
    }

    private fun fetchWikipedia(query: String): List<WebHit> {
        val pt = fetchWikiLang("pt", query)
        return if (pt.isNotEmpty()) pt else fetchWikiLang("en", query)
    }

    private fun fetchWikiLang(lang: String, query: String): List<WebHit> {
        var conn: HttpURLConnection? = null
        return try {
            val q = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$q&utf8=1&format=json&srlimit=3"
            conn = (URL(searchUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", "JavisAndroid/7.0")
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val root = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val arr = root.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
            val hits = mutableListOf<WebHit>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val pageId = item.optLong("pageid", 0L)
                val title = item.optString("title", "").trim()
                val rawSnip = item.optString("snippet", "")
                val snip = Html.fromHtml(rawSnip, Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\s+"), " ").trim()
                if (pageId > 0 && title.isNotBlank()) {
                    hits.add(WebHit("Wikipedia ($lang): $title", "https://$lang.wikipedia.org/?curid=$pageId", snip))
                }
            }
            hits
        } catch (_: Throwable) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchGoogleBooks(query: String): List<WebHit> {
        var conn: HttpURLConnection? = null
        return try {
            val q = URLEncoder.encode(query, "UTF-8")
            val url = "https://www.googleapis.com/books/v1/volumes?q=$q&maxResults=3&printType=books"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", "JavisAndroid/7.0")
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val root = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val items = root.optJSONArray("items") ?: return emptyList()
            val hits = mutableListOf<WebHit>()
            for (i in 0 until items.length()) {
                val vol = items.optJSONObject(i)?.optJSONObject("volumeInfo") ?: continue
                val title = vol.optString("title", "").trim()
                val authorsArr = vol.optJSONArray("authors")
                val authors = if (authorsArr != null) {
                    (0 until authorsArr.length()).mapNotNull { authorsArr.optString(it) }.joinToString(", ")
                } else ""
                val year = vol.optString("publishedDate", "").take(4)
                val rawUrl = vol.optString("infoLink", "").ifBlank { vol.optString("previewLink", "") }
                    .replace("http://", "https://")
                val desc = vol.optString("description", "").take(220)
                if (title.isNotBlank() && rawUrl.startsWith("https://")) {
                    val label = buildString {
                        append("Livro: ").append(title)
                        if (authors.isNotBlank()) append(" — ").append(authors)
                        if (year.isNotBlank()) append(" (").append(year).append(")")
                    }
                    hits.add(WebHit(label, rawUrl, desc))
                }
            }
            hits
        } catch (_: Throwable) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchOpenAlex(query: String): List<WebHit> {
        var conn: HttpURLConnection? = null
        return try {
            val q = URLEncoder.encode(query, "UTF-8")
            val url = "https://api.openalex.org/works?search=$q&per-page=3&select=title,publication_year,doi,primary_location,authorships"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", "JavisAndroid/7.0")
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val root = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val results = root.optJSONArray("results") ?: return emptyList()
            val hits = mutableListOf<WebHit>()
            for (i in 0 until results.length()) {
                val w = results.optJSONObject(i) ?: continue
                val title = w.optString("title", "").trim()
                val year = w.optInt("publication_year", 0)
                val doi = w.optString("doi", "").trim()
                val landing = w.optJSONObject("primary_location")?.optString("landing_page_url", "").orEmpty().trim()
                val link = when {
                    landing.startsWith("http") -> landing
                    doi.startsWith("http") -> doi
                    else -> ""
                }
                val authArr = w.optJSONArray("authorships")
                val firstAuthor = authArr?.optJSONObject(0)?.optJSONObject("author")?.optString("display_name", "").orEmpty()
                if (title.isNotBlank() && link.isNotBlank()) {
                    val label = buildString {
                        append("Artigo: ").append(title.take(90))
                        if (firstAuthor.isNotBlank()) append(" — ").append(firstAuthor)
                        if (year > 0) append(" (").append(year).append(")")
                    }
                    hits.add(WebHit(label, link, if (doi.isNotBlank()) "DOI: $doi" else ""))
                }
            }
            hits
        } catch (_: Throwable) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchBingRss(query: String): List<WebHit> =
        fetchBingWeb(extractSearchKeywords(query).ifBlank { query }).map { WebHit(it.title, it.url, it.snippet) }

    private fun fetchGoogleNewsRss(query: String): List<WebHit> =
        fetchRss("https://news.google.com/rss/search?q=${URLEncoder.encode(extractSearchKeywords(query).ifBlank { query }, "UTF-8")}&hl=pt-BR&gl=BR&ceid=BR:pt-419")

    private fun fetchRss(feedUrl: String): List<WebHit> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5500
                readTimeout = 7500
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val itemRegex = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
            val hits = mutableListOf<WebHit>()
            for (m in itemRegex.findAll(xml)) {
                val block = m.groupValues[1]
                val title = cleanXmlTag(block, "title")
                val link = cleanXmlTag(block, "link")
                val pub = cleanXmlTag(block, "pubDate").take(22)
                val rawD = cleanXmlTag(block, "description").take(200)
                val desc = if (pub.isNotBlank()) "[$pub] $rawD" else rawD
                if (title.isNotBlank() && link.startsWith("http")) {
                    hits.add(WebHit(title, link, desc))
                }
                if (hits.size >= 6) break
            }
            hits
        } catch (_: Throwable) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchUrlText(rawUrl: String): String {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5500
                readTimeout = 7500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
            }
            if (conn.responseCode !in 200..299) return ""
            val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val stripped = html
                .replace(Regex("(?is)<script.*?</script>"), " ")
                .replace(Regex("(?is)<style.*?</style>"), " ")
                .replace(Regex("(?is)<[^>]+>"), " ")
            Html.fromHtml(stripped, Html.FROM_HTML_MODE_LEGACY)
                .toString()
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(4500)
        } catch (_: Throwable) {
            ""
        } finally {
            conn?.disconnect()
        }
    }

    private fun cleanXmlTag(block: String, tag: String): String {
        val raw = Regex("<$tag>(.*?)</$tag>", RegexOption.DOT_MATCHES_ALL)
            .find(block)?.groupValues?.get(1).orEmpty()
            .replace("<![CDATA[", "")
            .replace("]]>", "")
            .trim()
        if (raw.isBlank()) return ""
        return Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private data class DdgHit(val title: String, val url: String, val snippet: String)

    private fun cleanHtmlLite(s: String): String = s
        .replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("\\s+"), " ").trim()

    private val STRICT_WEB_RULES = """
        1. GATILHO DE BUSCA: Nunca busque na web para saudacoes, conversa comum, programacao/codigo, duvidas conceituais ou ajustes de sistema. So use web para pedidos explicitos ou eventos recentes/tempo real.
        2. FILTRO DE RESULTADOS: Ignore completamente manchetes, RSS ou links que nao tenham relacao direta com a pergunta exata do usuario. Nunca cole links avulsos em resposta de codigo ou conversa pessoal.
        3. ANTI-ALUCINACAO: Se a busca nao trouxer resposta exata e confiavel, diga claramente: "Nao encontrei informacoes confiaveis sobre isso na web agora." Jamais invente fatos, placares ou links.
        4. OBJETIVIDADE: Responda curto e direto (3 a 6 linhas no maximo). So escreva texto longo se o usuario pedir codigo ou explicacao detalhada.
    """.trimIndent()

    private fun shouldSearchWeb(raw: String): Boolean {
        val q = raw.trim().lowercase(Locale.ROOT)
        if (q.length < 4) return false
        if (Regex("https?://\\S+").containsMatchIn(q)) return true
        val blocked = Regex("^(oi|ola|bom dia|boa tarde|boa noite|e ai|eae|blz|beleza|tudo bem|td bem|valeu|obrigado|obg|tmj|ok|show|fechou|legal|mano|faixa|jarvis|javis|alababa|luna|noct)[\\s!?.]*$")
        if (blocked.matches(q)) return false
        val codeOrSys = Regex("\\b(kotlin|python|java|gradle|android|termux|git|commit|apk|codigo|script|erro|bug|regex|funcao|variavel|classe|compose|xml|json|html|css|sql|ajuste|config|memoria|lembra|guarda)\\b")
        val explicit = Regex("\\b(pesquis\\w*|busqu\\w*|buscar|procur\\w*|internet|web|google|bing|notici\\w*|manchete\\w*|hoje|agora|ontem|amanha|placar|resultado\\w*|jogo\\w*|campeonato|tabela|clima|tempo|previsao|temperatura|cotacao|dolar|euro|bitcoin|preco|valor|lancamento|quem ganhou|quem venceu|quanto ta|quanto custa|ao vivo|atualizad\\w*|feriado|eleicao|2025|2026)\\b")
        if (explicit.containsMatchIn(q)) return true
        if (codeOrSys.containsMatchIn(q)) return false
        return false
    }

    private fun isRelevantWebResult(userPrompt: String, cleanQ: String, title: String, snippet: String): Boolean {
        val norm: (String) -> String = { s ->
            java.text.Normalizer.normalize(s.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        }
        val qTokens = norm(cleanQ.ifBlank { userPrompt }).split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }.distinct()
        if (qTokens.isEmpty()) return true
        val doc = norm("$title $snippet")
        val matches = qTokens.count { Regex("\\b${Regex.escape(it)}").containsMatchIn(doc) }
        return matches >= (if (qTokens.size >= 4) 2 else 1)
    }

    private fun extractSearchKeywords(raw: String): String {
        val stop = setOf(
            "oi","ola","me","diz","diga","fala","fale","qual","quais","quem","foi","era","sao",
            "como","onde","quando","porque","pq","por","favor","pra","para","sobre","voce",
            "sabe","pode","buscar","busque","pesquisar","pesquise","procurar","procure","internet",
            "google","web","hoje","agora","aqui","nao","sim","uma","uns","das","dos","que",
            "com","em","no","na","nos","nas","do","da","de","e","o","a","os","as","um","se","ao","pelo","pela","esse","essa","isso","este","esta"
        )
        val clean = raw.replace(Regex("https?://\\S+"), " ")
            .replace(Regex("[^\\p{L}\\p{N}\\s-]"), " ")
            .trim()
        val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        val kw = words.filter { it.lowercase(Locale.ROOT) !in stop && it.length > 1 }
        return (if (kw.isNotEmpty()) kw else words).take(6).joinToString(" ").take(80)
    }

    private fun decodeBingUrl(rawHref: String): String {
        val href = rawHref.replace("&amp;", "&").trim()
        val m = Regex("[?&]u=a1([^&]+)").find(href)
        if (m != null) {
            val b64 = m.groupValues[1].replace('-', '+').replace('_', '/')
            val pad = b64 + "=".repeat((4 - b64.length % 4) % 4)
            val decoded = runCatching {
                String(Base64.decode(pad, Base64.DEFAULT), Charsets.UTF_8)
            }.getOrDefault("")
            if (decoded.startsWith("http")) return decoded
        }
        return href
    }

    private fun fetchBingWeb(query: String): List<DdgHit> = runCatching {
        val u = URL("https://www.bing.com/search?q=${URLEncoder.encode(query, "UTF-8")}&setlang=pt-BR&cc=BR")
        val conn = (u.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 5500; readTimeout = 7500
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
            setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
        }
        val html = if (conn.responseCode in 200..299) conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else ""
        conn.disconnect()
        if (html.isBlank()) return@runCatching emptyList()
        val hits = mutableListOf<DdgHit>()
        val algoRx = Regex("""<li[^>]*class="[^"]*b_algo[^"]*"[^>]*>(.*?)</li>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val linkRx = Regex("""<h2[^>]*>.*?<a[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val snipRx = Regex("""<p[^>]*>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        for (li in algoRx.findAll(html)) {
            val blk = li.groupValues[1]
            val lm = linkRx.find(blk) ?: continue
            val realUrl = decodeBingUrl(lm.groupValues[1])
            val title = cleanHtmlLite(lm.groupValues[2])
            val snip = cleanHtmlLite(snipRx.find(blk)?.groupValues?.get(1).orEmpty()).take(220)
            if (realUrl.startsWith("http") && title.isNotBlank() && !realUrl.contains("bing.com/ck/")) {
                hits.add(DdgHit(title, realUrl, snip))
                if (hits.size >= 6) break
            }
        }
        hits
    }.getOrDefault(emptyList())
    private fun callOnce(
        apiKey: String,
        model: String,
        sysInstruction: String,
        prompt: String,
        imageFramesBase64: List<String>,
        tools: List<String>
    ): Result<SearchResult> = runCatching {
        val url = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/" +
                "${URLEncoder.encode(model, "UTF-8")}:generateContent?key=${URLEncoder.encode(apiKey, "UTF-8")}"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            doOutput = true
        }

        val userParts = JSONArray()
        imageFramesBase64.take(5).forEach { b64 ->
            if (b64.isNotBlank()) {
                userParts.put(JSONObject().put("inlineData", JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", b64)
                }))
            }
        }
        userParts.put(JSONObject().put("text", prompt))

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", sysInstruction)))
            })
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put("role", "user").put("parts", userParts)
                )
            )
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.15)
                    put("maxOutputTokens", if (Regex("\\b(codigo|explica|detalh|completo|lista|passo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(prompt)) 1200 else 480)
            })
            if (tools.isNotEmpty()) {
                val arr = JSONArray()
                tools.forEach { t -> arr.put(JSONObject().put(t, JSONObject())) }
                put("tools", arr)
            }
        }

        conn.outputStream.use { os ->
            os.write(payload.toString().toByteArray(Charsets.UTF_8))
        }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()

        val json = JSONObject(body)
        if (code !in 200..299) {
            val errMsg = json.optJSONObject("error")?.optString("message") ?: "HTTP $code"
            error(errMsg)
        }

        val cand = json.optJSONArray("candidates")?.optJSONObject(0)
            ?: error("Sem resposta do modelo.")
        val parts = cand.optJSONObject("content")?.optJSONArray("parts")
        val sb = StringBuilder()
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val t = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                if (t.isNotBlank()) sb.append(t)
            }
        }
        val cleanText = sb.toString().trim()
        if (cleanText.isBlank()) error("Resposta vazia.")

        val links = mutableListOf<SourceLink>()
        val seenUrls = mutableSetOf<String>()
        val gm = cand.optJSONObject("groundingMetadata")
        val wqCount = gm?.optJSONArray("webSearchQueries")?.length() ?: 0
        val chunks = gm?.optJSONArray("groundingChunks")
        if (chunks != null) {
            for (i in 0 until chunks.length()) {
                val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                val u = web.optString("uri", "").trim()
                val title = web.optString("title", u).trim().ifBlank { u }
                if (u.startsWith("http") && seenUrls.add(u)) {
                    links.add(SourceLink(title = title, url = u))
                }
            }
        }
        val tagModel = if (tools.contains("google_search") && (links.isNotEmpty() || wqCount > 0)) "$model + Google" else model

        SearchResult(text = cleanText, links = links, modelUsed = tagModel)
    }
}
