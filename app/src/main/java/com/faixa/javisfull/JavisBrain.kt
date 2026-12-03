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
    val modeTag: String = ""
)

data class MemoryFact(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val tag: String = "Geral",
    val time: String = ""
)

enum class JavisMode(val id: String, val label: String, val subtitle: String) {
    NEGOCIOS("negocios", "💼 Negócios", "Negociador • Vendedor • Buscador"),
    ESTUDIO("estudio", "🎬 Estúdio", "TikTok • Vídeos • Livros & Cortes"),
    ESTUDOS("estudos", "📚 Estudos", "Wikipedia • Google Books • OpenAlex"),
    COMANDO("comando", "🎯 Comando", "Protocolo Mark IV • Estratégia")
}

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

    fun getMode(ctx: Context): JavisMode {
        val id = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("active_mode", "negocios")
        return JavisMode.entries.firstOrNull { it.id == id } ?: JavisMode.NEGOCIOS
    }

    fun saveMode(ctx: Context, mode: JavisMode) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("active_mode", mode.id).commit()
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
                    modeTag = o.optString("modeTag", "")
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
                    .put("modeTag", msg.modeTag)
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
                    tag = o.optString("tag", "Geral"),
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
    private val MODELS = listOf(
        "gemini-3.1-flash-lite-preview",
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite"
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

    private fun systemInstruction(city: String, mode: JavisMode): String {
        val reg = city.ifBlank { "Rio de Janeiro, RJ" }
        val modeGuide = when (mode) {
            JavisMode.NEGOCIOS ->
                "[NÚCLEO NEGÓCIOS - NEGOCIADOR / VENDEDOR / BUSCADOR]\n" +
                    "- Ajude o Faixa a comprar barato, avaliar qualquer produto ou serviço, calcular margem real (Pix direto, OLX, Mercado Livre 12% clássico e 17% premium + frete/peças), negociar com firmeza e fechar vendas.\n" +
                    "- Ao montar anúncios, entregue sempre: Título forte para busca, Descrição limpa com benefícios reais, Preço âncora + piso mínimo e Mensagem pronta de fechamento para WhatsApp/OLX.\n" +
                    "- Quando o comprador chorar preço, monte uma contra-oferta calma e inteligente que protege o lucro sem perder a venda."
            JavisMode.ESTUDIO ->
                "[NÚCLEO ESTÚDIO - TIKTOK / VÍDEOS / LIVROS / CONTEÚDO]\n" +
                    "- Para TikTok e vídeos curtos: ataque os 3 primeiros segundos (gancho visual/verbal que prende na hora), defina ritmo de cortes (2-4s), trilha/áudio, legenda SEO com hashtags fortes e CTA direto.\n" +
                    "- Quando receber foto ou quadros de vídeo, analise enquadramento, iluminação, força do início e ajustes exatos para segurar retenção.\n" +
                    "- Também estruture capítulos, resumos e ganchos de livros e materiais digitais."
            JavisMode.ESTUDOS ->
                "[NÚCLEO ESTUDOS - FONTES REAIS VERIFICÁVEIS]\n" +
                    "- Explique com didática precisa, do essencial ao avançado, com exemplos práticos e revisão objetiva.\n" +
                    "- HONESTIDADE ABSOLUTA: cite apenas fontes, livros, artigos ou links reais presentes em [FONTES REAIS DE CONHECIMENTO] ou [DADOS REAIS COLETADOS AGORA]. Nunca invente links, autores ou citações."
            JavisMode.COMANDO ->
                "[NÚCLEO COMANDO - PROTOCOLO MARK IV]\n" +
                    "- Entregue leitura tática em 3 blocos: (1) Diagnóstico frio do cenário, (2) Brecha ou alavanca mais inteligente, (3) Próxima ação imediata hoje."
        }

        return "Você é J.A.V.I.S. (Modelo Iron Man / Mark IV), o sistema pessoal exclusivo do Faixa (região base: $reg).\n" +
            "Personalidade: a calma elegante, raciocínio cirúrgico e lealdade absoluta do J.A.V.I.S. do Homem de Ferro, com humor fino na medida certa e leveza carioca pé no chão (99% precisão prática, 1% ironia inteligente estilo Stark).\n" +
            "Regras inegociáveis:\n" +
            "- Este app pertence 100% ao Faixa.\n" +
            "- Português do Brasil claro, firme e direto, sem asteriscos (**), sem inventar preços, links ou fatos.\n" +
            "- BLINDAGEM DIGITAL: nunca peça, armazene ou tente automatizar senhas bancárias, Pix, cartões, códigos 2FA ou postagens ocultas sem ação do Faixa. Ao analisar foto/vídeo da galeria para vender, monte o anúncio completo pronto para o Faixa revisar e tocar em Compartilhar/WhatsApp com segurança.\n\n" +
            modeGuide
    }

    suspend fun chatWithJarvis(
        apiKey: String,
        city: String,
        userText: String,
        history: List<JavisChatMsg>,
        memories: List<MemoryFact> = emptyList(),
        mode: JavisMode = JavisMode.NEGOCIOS,
        imageFramesBase64: List<String> = emptyList()
    ): Result<SearchResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.replace(Regex("\\s+"), "")
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Toque em '🔑 Chave' lá em cima e cole sua chave do Gemini para ligar o J.A.V.I.S."))
        }

        val cleanUser = userText.trim().ifBlank {
            if (imageFramesBase64.size > 1) {
                "Analise estes quadros de vídeo no modo ${mode.label}: o que aparece, pontos fortes, falhas, gancho/valor e próximo passo."
            } else {
                "Analise esta imagem no modo ${mode.label}: o que é, detalhes técnicos/comerciais, valor realista e como aproveitar melhor."
            }
        }

        val urlMatch = Regex("https?://\\S+").find(cleanUser)?.value
        val fetchedPage = if (!urlMatch.isNullOrBlank()) fetchUrlText(urlMatch) else ""

        val wantsKnowledge = mode == JavisMode.ESTUDOS || Regex(
            "estud|explica|o que [eé]|quem foi|livro|autor|artigo|cient[ií]f|pesquis|fonte|refer[eê]ncia|biografia|hist[oó]ria|filosof|f[ií]sica|biologia|direito|econom",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(cleanUser)

        val wantsRadar = urlMatch != null || mode == JavisMode.ESTUDIO || Regex(
            "leil[aã]o|suporte|conserto|t[eé]cnico|cliente|pre[cç]o|quanto custa|quanto vale|revenda|comprar|vender|an[uú]ncio|olx|mercado livre|pesquis|busca|procur|oportunidade|edital|internet|hoje|not[ií]cia|tiktok|trend|viral|hype",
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
            val queries = inferChatQueries(cleanUser, city, mode)
            for (q in queries) {
                liveHits.addAll(fetchBingRss(q))
                if (liveHits.size < 6) liveHits.addAll(fetchGoogleNewsRss(q))
                if (liveHits.size >= 8) break
            }
        }

        val uniqueKnowledge = knowledgeHits.distinctBy { it.url }.take(7)
        val uniqueWeb = liveHits.distinctBy { it.url }.take(7)
        val combinedLinks = (uniqueKnowledge + uniqueWeb).distinctBy { it.url }
            .map { SourceLink(title = it.title, url = it.url) }

        val memoryBlock = memories.take(35).joinToString("\n") { m ->
            "- [${m.tag}] ${m.text}"
        }

        val historyBlock = history.takeLast(18).joinToString("\n") { m ->
            val who = if (m.role == "user") "Faixa" else "J.A.V.I.S."
            "$who: ${m.text.take(700)}"
        }

        val fullPrompt = buildString {
            if (memoryBlock.isNotBlank()) {
                append("[MEMÓRIA FIXA DO FAIXA - NUNCA ESQUEÇA ISSO]:\n").append(memoryBlock).append("\n\n")
            }
            if (historyBlock.isNotBlank()) {
                append("[HISTÓRICO RECENTE DA CONVERSA]:\n").append(historyBlock).append("\n\n")
            }
            if (imageFramesBase64.size > 1) {
                append("[ANEXO DE VÍDEO]: Foram extraídos ${imageFramesBase64.size} quadros em ordem cronológica do vídeo escolhido pelo Faixa.\n\n")
            }
            append("[MENSAGEM ATUAL DO FAIXA]:\n").append(cleanUser)
            if (fetchedPage.isNotBlank()) {
                append("\n\n[CONTEÚDO LIDO DO LINK ($urlMatch)]:\n").append(fetchedPage)
            }
            if (uniqueKnowledge.isNotEmpty()) {
                append("\n\n[FONTES REAIS DE CONHECIMENTO (WIKIPEDIA / GOOGLE BOOKS / OPENALEX)]:\n")
                uniqueKnowledge.forEachIndexed { idx, h ->
                    append("${idx + 1}. ${h.title}\nLink real: ${h.url}\n")
                    if (h.snippet.isNotBlank()) append("Resumo: ${h.snippet}\n")
                }
            }
            if (uniqueWeb.isNotEmpty()) {
                append("\n\n[DADOS REAIS COLETADOS AGORA DA INTERNET]:\n")
                uniqueWeb.forEachIndexed { idx, h ->
                    append("${idx + 1}. ${h.title}\nLink: ${h.url}\n")
                    if (h.snippet.isNotBlank()) append("Resumo: ${h.snippet}\n")
                }
                append("\nUse apenas os dados e links reais acima (sem inventar valores ou URLs).")
            }
        }

        val toolConfigs = buildList {
            if ((wantsRadar || wantsKnowledge) && combinedLinks.isEmpty() && imageFramesBase64.isEmpty()) {
                add(listOf("google_search"))
            }
            add(emptyList())
        }

        var lastError = "Falha desconhecida."
        for (model in MODELS) {
            for (tools in toolConfigs) {
                val res = callOnce(
                    apiKey = cleanKey,
                    model = model,
                    sysInstruction = systemInstruction(city, mode),
                    prompt = fullPrompt,
                    imageFramesBase64 = imageFramesBase64,
                    tools = tools
                )
                if (res.isSuccess) {
                    val sr = res.getOrThrow()
                    val merged = (combinedLinks + sr.links).distinctBy { it.url }.take(10)
                    return@withContext Result.success(sr.copy(links = merged))
                }
                val msg = res.exceptionOrNull()?.message ?: ""
                lastError = "$model: $msg"
                if (msg.contains("API key", ignoreCase = true) || msg.contains("403")) {
                    return@withContext Result.failure(IllegalStateException(lastError))
                }
                if (msg.contains("404") || msg.contains("no longer available", ignoreCase = true)) {
                    break
                }
            }
        }
        Result.failure(IllegalStateException(lastError))
    }

    private fun inferChatQueries(text: String, city: String, mode: JavisMode): List<String> {
        val clean = text.replace(Regex("https?://\\S+"), "").trim()
        val reg = city.trim()
        return when {
            mode == JavisMode.ESTUDIO || Regex("tiktok|trend|viral|roteiro|video", RegexOption.IGNORE_CASE).containsMatchIn(clean) -> listOf(
                "tendencias tiktok brasil hoje $clean",
                "tiktok viral hooks ideias $clean"
            )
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
                setRequestProperty("User-Agent", "JavisAndroid/4.0 (https://github.com/aprigioromulo12-hash/javis_completo)")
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
                    hits.add(
                        WebHit(
                            title = "Wikipedia ($lang): $title",
                            url = "https://$lang.wikipedia.org/?curid=$pageId",
                            snippet = snip
                        )
                    )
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
                setRequestProperty("User-Agent", "JavisAndroid/4.0")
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
                    hits.add(WebHit(title = label, url = rawUrl, snippet = desc))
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
                setRequestProperty("User-Agent", "JavisAndroid/4.0 (mailto:javis.faixa@example.com)")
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
                    hits.add(WebHit(title = label, url = link, snippet = if (doi.isNotBlank()) "DOI: $doi" else ""))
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
                    hits.add(WebHit(title = title, url = link, snippet = desc))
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
