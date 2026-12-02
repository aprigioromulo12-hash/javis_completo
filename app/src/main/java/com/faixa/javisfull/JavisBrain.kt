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
    val hasImage: Boolean = false
)

data class CofreItem(
    val tipo: String,
    val desc: String,
    val valor: Double,
    val data: String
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
            .putString("gemini_key", key.replace(Regex("\\s+"), "")).apply()
    }

    fun getCity(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("cidade_uf", "Rio de Janeiro, RJ")
            ?: "Rio de Janeiro, RJ"

    fun saveCity(ctx: Context, city: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("cidade_uf", city.trim()).apply()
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
                JavisChatMsg(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    role = o.optString("role", "jarvis"),
                    text = o.optString("text", ""),
                    time = o.optString("time", ""),
                    links = links,
                    hasImage = o.optBoolean("hasImage", false)
                )
            }
        }.getOrElse { emptyList() }
    }

    fun saveChat(ctx: Context, items: List<JavisChatMsg>) {
        val arr = JSONArray()
        items.takeLast(50).forEach { msg ->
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
                    .put("hasImage", msg.hasImage)
            )
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("chat_json", arr.toString()).apply()
    }

    fun loadCofre(ctx: Context): List<CofreItem> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("cofre_json", null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CofreItem(
                    tipo = o.optString("tipo", "lucro"),
                    desc = o.optString("desc", ""),
                    valor = o.optDouble("valor", 0.0),
                    data = o.optString("data", "")
                )
            }
        }.getOrElse { emptyList() }
    }

    fun saveCofre(ctx: Context, items: List<CofreItem>) {
        val arr = JSONArray()
        items.take(150).forEach {
            arr.put(
                JSONObject()
                    .put("tipo", it.tipo)
                    .put("desc", it.desc)
                    .put("valor", it.valor)
                    .put("data", it.data)
            )
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("cofre_json", arr.toString()).apply()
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

    private fun systemInstruction(city: String): String {
        val reg = city.ifBlank { "Rio de Janeiro, RJ" }
        return "Você é J.A.V.I.S., o assistente inteligente estratégico do Faixa (inspirado na precisão, inteligência e clareza do J.A.V.I.S. dos filmes, mas pé no chão e realista no Brasil, região: $reg).\n" +
            "Função principal: ajudar o Faixa a resolver problemas técnicos, diagnosticar defeitos, encontrar oportunidades de suporte técnico, avaliar compras/revendas, garimpar leilões baratos, redigir anúncios/respostas para clientes e conversar sobre qualquer tema com inteligência.\n" +
            "Estilo de fala: português do Brasil direto, educado, firme, confiável, sem enrolação, sem inventar dados ou preços falsos e sem usar asteriscos (**). Quando citar números ou lances, seja realista."
    }

    suspend fun chatWithJarvis(
        apiKey: String,
        city: String,
        userText: String,
        history: List<JavisChatMsg>,
        imageBase64: String? = null
    ): Result<SearchResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.replace(Regex("\\s+"), "")
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Toque em '🔑 Chave' lá em cima e cole sua chave do Gemini para ligar o J.A.V.I.S."))
        }

        val cleanUser = userText.trim().ifBlank { "Analise esta imagem com olhar técnico e comercial: o que é, possíveis defeitos, valor estimado e se vale oportunidade." }
        val urlMatch = Regex("https?://\\S+").find(cleanUser)?.value
        val fetchedPage = if (!urlMatch.isNullOrBlank()) fetchUrlText(urlMatch) else ""

        val wantsRadar = urlMatch != null || Regex(
            "leil[aã]o|suporte|conserto|t[eé]cnico|cliente|pre[cç]o|quanto custa|quanto vale|revenda|comprar|vender|olx|mercado livre|pesquis|busca|procur|oportunidade|edital|internet|hoje|not[ií]cia",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(cleanUser)

        val liveHits = mutableListOf<WebHit>()
        if (wantsRadar) {
            val queries = inferChatQueries(cleanUser, city)
            for (q in queries) {
                liveHits.addAll(fetchBingRss(q))
                if (liveHits.size < 6) liveHits.addAll(fetchGoogleNewsRss(q))
                if (liveHits.size >= 8) break
            }
        }

        val uniqueHits = liveHits.distinctBy { it.url }.take(8)
        val webLinks = uniqueHits.map { SourceLink(title = it.title, url = it.url) }

        val historyBlock = history.takeLast(6).joinToString("\n") { m ->
            val who = if (m.role == "user") "Faixa" else "J.A.V.I.S."
            "$who: ${m.text.take(280)}"
        }

        val fullPrompt = buildString {
            if (historyBlock.isNotBlank()) {
                append("[HISTÓRICO RECENTE]:\n").append(historyBlock).append("\n\n")
            }
            append("[MENSAGEM ATUAL DO FAIXA]:\n").append(cleanUser)
            if (fetchedPage.isNotBlank()) {
                append("\n\n[CONTEÚDO LIDO DO LINK ($urlMatch)]:\n").append(fetchedPage)
            }
            if (uniqueHits.isNotEmpty()) {
                append("\n\n[DADOS REAIS COLETADOS AGORA DA INTERNET]:\n")
                uniqueHits.forEachIndexed { idx, h ->
                    append("${idx + 1}. ${h.title}\nLink: ${h.url}\n")
                    if (h.snippet.isNotBlank()) append("Resumo: ${h.snippet}\n")
                }
                append("\nUse os resultados reais acima com objetividade (sem inventar links ou valores).")
            }
        }

        val toolConfigs = buildList {
            if (wantsRadar && uniqueHits.isEmpty() && imageBase64.isNullOrBlank()) {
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
                    sysInstruction = systemInstruction(city),
                    prompt = fullPrompt,
                    imageBase64 = imageBase64,
                    tools = tools
                )
                if (res.isSuccess) {
                    val sr = res.getOrThrow()
                    val merged = (webLinks + sr.links).distinctBy { it.url }.take(8)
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
        imageBase64: String?,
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
        if (!imageBase64.isNullOrBlank()) {
            userParts.put(JSONObject().put("inlineData", JSONObject().apply {
                put("mimeType", "image/jpeg")
                put("data", imageBase64)
            }))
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
                val uri = web.optString("uri", "").trim()
                val title = web.optString("title", "").trim().ifBlank { uri }
                if (uri.startsWith("http") && seenUrls.add(uri)) {
                    links.add(SourceLink(title = title, url = uri))
                }
            }
        }

        SearchResult(text = cleanText, links = links, modelUsed = model)
    }
}
