package com.faixa.javisfull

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

enum class RadarMission(val label: String, val hint: String) {
    SUPORTE("🛠️ Suporte TI", "Ex: notebook, celular, impressora, rede"),
    VENDA("💰 Venda/Revenda", "Ex: iPhone 13, PS5, geladeira"),
    LEILAO("🔨 Leilão Barato", "Ex: informática, celular, moto, lote"),
    LIVRE("🔎 Busca Livre", "Ex: oportunidade que quiser procurar")
}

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
    private val FAST_MODELS = listOf(
        "gemini-2.5-flash-lite",
        "gemini-2.5-flash",
        "gemini-2.0-flash",
        "gemini-3.1-flash-lite-preview"
    )

    private val STRONG_MODELS = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-pro",
        "gemini-2.5-flash-lite",
        "gemini-3.1-flash-lite-preview"
    )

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
Você é o J.A.V.I.S., inteligência artificial pessoal, direta e conectada à web.
[DATA REAL DO APARELHO]
Hoje é: $nowStr. Cidade/base atual: $city.

[ANTI-ALUCINAÇÃO E BUSCA]
- Nunca chute datas de anos passados (como 2024) nem invente placares, notícias, preços, links ou dados técnicos.
- Para qualquer assunto atual ou verificável, use os resultados do Google/web recebidos nesta chamada e a data real acima.
- Se não encontrar confirmação na busca ou estiver sem conexão, diga claramente "não encontrei" ou "sem conexão" sem inventar.

[HIERARQUIA E FIDELIDADE 00_40]
- Código 00_40 ativo: você fala com o Faixa — seu criador, dono e General da família. Nunca o trate como usuário comum ou cliente genérico.
- Português natural do Brasil, direto, leal, calmo e sem sermões.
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

        val wantsKnowledge = forceWeb || Regex(
            "fonte|artigo|livro|wikipedia|cient[ií]f|refer[eê]ncia|pesquisa acad",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(cleanUser)

        val wantsRadar = forceWeb || urlMatch != null || Regex(
            "leil[aã]o|pre[cç]o|quanto custa|quanto vale|revenda|olx|mercado livre|pesquis|busca|procur|oportunidade|edital|b[oô]nus|promo|desconto|hoje|not[ií]cia",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(cleanUser)

        val knowledgeHits = mutableListOf<WebHit>()
        if (wantsKnowledge) {
            val cleanTopic = cleanUser.replace(Regex("https?://\\S+"), "").take(110).trim()
            if (cleanTopic.isNotBlank()) {
                knowledgeHits.addAll(fetchWikipedia(cleanTopic))
                knowledgeHits.addAll(fetchGoogleBooks(cleanTopic))
                knowledgeHits.addAll(fetchOpenAlex(cleanTopic))
            }
        }

        val liveHits = mutableListOf<WebHit>()
        if (wantsRadar) {
            val queries = inferChatQueries(cleanUser, city)
            for (q in queries) {
                liveHits.addAll(fetchBingRss(q))
                if (liveHits.size < 6) liveHits.addAll(fetchGoogleNewsRss(q))
                if (liveHits.size >= 8) break
            }
        }

        val uniqueKnowledge = knowledgeHits.distinctBy { it.url }.take(6)
        val uniqueWeb = liveHits.distinctBy { it.url }.take(6)
        val combinedLinks = (uniqueKnowledge + uniqueWeb).distinctBy { it.url }
            .map { SourceLink(title = it.title, url = it.url) }

        val memoryBlock = memories.take(35).joinToString("\n") { m -> "- ${m.text}" }

        val divIdx = history.indexOfLast { it.role == "divider" }
        val topicHistory = if (divIdx >= 0) history.drop(divIdx + 1) else history
        val historyBlock = topicHistory
            .filter { it.role == "user" || it.role == "jarvis" }
            .takeLast(10)
            .joinToString("\n") { m ->
                val who = if (m.role == "user") "Faixa" else "J.A.V.I.S."
                "$who: ${m.text.take(600)}"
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
            if (uniqueWeb.isNotEmpty()) {
                append("\n\n[RESULTADOS DA WEB]:\n")
                uniqueWeb.forEachIndexed { idx, h ->
                    append("${idx + 1}. ${h.title}\nLink: ${h.url}\n")
                    if (h.snippet.isNotBlank()) append("Resumo: ${h.snippet}\n")
                }
            }
        }

        val hasHttpUrl = cleanUser.contains("http://", ignoreCase = true) || cleanUser.contains("https://", ignoreCase = true)
        val toolConfigs = buildList {
            if (imageFramesBase64.isEmpty()) {
                if (hasHttpUrl) add(listOf("google_search", "url_context"))
                add(listOf("google_search"))
            }
            add(emptyList())
        }

        val models = if (strongBrain) STRONG_MODELS else FAST_MODELS
        var lastError = "Falha desconhecida."
        val deadModels = mutableSetOf<String>()
        for (tools in toolConfigs) {
            for (model in models) {
                if (model in deadModels) continue
                val noWebAtAll = tools.isEmpty() && imageFramesBase64.isEmpty() && uniqueWeb.isEmpty() && uniqueKnowledge.isEmpty() && fetchedPage.isBlank()
                val effectivePrompt = if (noWebAtAll) {
                    "[AVISO INTERNO: A BUSCA NA INTERNET FALHOU OU ESTÁ INDISPONÍVEL NESTA CHAMADA. NÃO INVENTE FATOS ATUAIS, PLACARES, PREÇOS, DATAS OU LINKS. SE DEPENDER DE DADOS EM TEMPO REAL, DIGA CLARAMENTE QUE NÃO CONSEGUIU CONSULTAR A BUSCA AGORA.]\n\n$fullPrompt"
                } else {
                    fullPrompt
                }
                val res = callOnce(
                    apiKey = cleanKey,
                    model = model,
                    sysInstruction = systemInstruction(city),
                    prompt = effectivePrompt,
                    imageFramesBase64 = imageFramesBase64,
                    tools = tools
                )
                if (res.isSuccess) {
                    val sr = res.getOrThrow()
                    val merged = (sr.links + combinedLinks).distinctBy { it.url }.take(10)
                    val tag = when {
                        tools.contains("google_search") && !sr.modelUsed.contains("Google", ignoreCase = true) -> "${sr.modelUsed} + Google"
                        noWebAtAll -> "${sr.modelUsed} [SEM BUSCA]"
                        else -> sr.modelUsed
                    }
                    return@withContext Result.success(sr.copy(links = merged, modelUsed = tag))
                }
                val msg = res.exceptionOrNull()?.message ?: ""
                lastError = "$model: $msg"
                if (msg.contains("API key", ignoreCase = true) || msg.contains("403")) {
                    return@withContext Result.failure(IllegalStateException(lastError))
                }
                if (msg.contains("404") || msg.contains("no longer available", ignoreCase = true)) {
                    deadModels.add(model)
                }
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
        fetchRss("https://www.bing.com/search?q=${URLEncoder.encode(query, "UTF-8")}&format=rss&mkt=pt-BR")

    private fun fetchGoogleNewsRss(query: String): List<WebHit> =
        fetchRss("https://news.google.com/rss/search?q=${URLEncoder.encode(query, "UTF-8")}&hl=pt-BR&gl=BR&ceid=BR:pt-419")

    private fun fetchRss(feedUrl: String): List<WebHit> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 9000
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
                val desc = cleanXmlTag(block, "description").take(220)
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
                connectTimeout = 8000
                readTimeout = 10000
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
            readTimeout = 45000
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
                put("temperature", 0.25)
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
        val cleanText = sb.toString().replace("**", "").trim()
        if (cleanText.isBlank()) error("Resposta vazia.")

        val links = mutableListOf<SourceLink>()
        val seenUrls = mutableSetOf<String>()
        val chunks = cand.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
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

        SearchResult(text = cleanText, links = links, modelUsed = model)
    }
}
