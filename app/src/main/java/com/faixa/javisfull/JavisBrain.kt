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

data class SourceLink(
    val title: String,
    val url: String
)

data class SearchResult(
    val text: String,
    val links: List<SourceLink>,
    val modelUsed: String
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

    @Volatile
    private var lastSearchContext: Triple<RadarMission, String, String>? = null

    fun buildRadarPrompt(mission: RadarMission, query: String, city: String): String {
        val regiao = city.ifBlank { "Brasil" }
        lastSearchContext = Triple(mission, query.trim(), regiao)
        return when (mission) {
            RadarMission.SUPORTE ->
                "Você é o J.A.V.I.S., caçador de oportunidades de serviço técnico no Brasil ($regiao).\n" +
                "Analise as oportunidades reais encontradas na web para suporte técnico em \"$query\" ($regiao) e entregue:\n" +
                "1) Melhores canais/oportunidades reais encontrados nos resultados abaixo (cite título e contexto real sem inventar telefones).\n" +
                "2) Termos exatos para achar mais clientes hoje no Google, OLX e grupos locais.\n" +
                "3) Mensagem curta e profissional pronta para abordar o cliente no WhatsApp."

            RadarMission.VENDA ->
                "Você é o J.A.V.I.S., especialista em compra e revenda no Brasil ($regiao).\n" +
                "Com base nos resultados reais da web para \"$query\" ($regiao), entregue:\n" +
                "1) Faixa real de preço encontrado (barato, médio e caro).\n" +
                "2) Preço máximo seguro para comprar e revender com lucro líquido.\n" +
                "3) Defeitos ou golpes comuns desse item antes de pagar."

            RadarMission.LEILAO ->
                "Você é o J.A.V.I.S., caçador de leilões baratos no Brasil ($regiao).\n" +
                "Com base nos resultados reais encontrados na web para leilão de \"$query\" ($regiao ou online Brasil), entregue:\n" +
                "1) Editais, leiloeiros ou lotes reais encontrados nos resultados abaixo com datas/valores quando houver.\n" +
                "2) Alerta de custos extras (5% leiloeiro, frete/retirada, lote no estado).\n" +
                "3) Critério rápido de lance máximo para não tomar prejuízo."

            RadarMission.LIVRE ->
                "Você é o J.A.V.I.S., radar de oportunidades na internet ($regiao).\n" +
                "Resuma de forma prática e honesta o que apareceu de útil nos resultados reais da web para \"$query\" ($regiao)."
        }
    }

    suspend fun searchWithGemini(
        apiKey: String,
        prompt: String,
        enableSearch: Boolean = true,
        enableUrlContext: Boolean = false
    ): Result<SearchResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.replace(Regex("\\s+"), "")
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Cole sua Chave API do Google Gemini primeiro."))
        }

        val liveHits = mutableListOf<WebHit>()
        var fetchedPageBlock = ""

        if (enableUrlContext) {
            val urlMatch = Regex("https?://\\S+").find(prompt)?.value
            if (!urlMatch.isNullOrBlank()) {
                val pageText = fetchUrlText(urlMatch)
                if (pageText.isNotBlank()) {
                    fetchedPageBlock = "\n\n[CONTEÚDO LIDO DO LINK ($urlMatch)]:\n$pageText"
                }
            }
        }

        if (enableSearch) {
            val ctx = lastSearchContext
            val queries = if (ctx != null) buildWebQueries(ctx.first, ctx.second, ctx.third)
            else listOf(prompt.take(100))

            for (q in queries) {
                liveHits.addAll(fetchBingRss(q))
                if (liveHits.size < 6) liveHits.addAll(fetchGoogleNewsRss(q))
                if (liveHits.size >= 8) break
            }
        }

        val uniqueHits = liveHits.distinctBy { it.url }.take(8)
        val webLinks = uniqueHits.map { SourceLink(title = it.title, url = it.url) }

        val enrichedPrompt = buildString {
            append(prompt)
            if (fetchedPageBlock.isNotBlank()) append(fetchedPageBlock)
            if (uniqueHits.isNotEmpty()) {
                append("\n\n[RESULTADOS REAIS COLETADOS AGORA NA INTERNET]:\n")
                uniqueHits.forEachIndexed { idx, h ->
                    append("${idx + 1}. ${h.title}\nLink: ${h.url}\n")
                    if (h.snippet.isNotBlank()) append("Resumo: ${h.snippet}\n")
                }
            }
        }

        val toolConfigs = buildList {
            if (uniqueHits.isEmpty() && enableSearch) {
                add(listOf("google_search"))
            }
            add(emptyList())
        }

        var lastError = "Falha desconhecida."
        for (model in MODELS) {
            for (tools in toolConfigs) {
                val res = callOnce(cleanKey, model, enrichedPrompt, tools)
                if (res.isSuccess) {
                    val sr = res.getOrThrow()
                    val mergedLinks = (webLinks + sr.links).distinctBy { it.url }.take(10)
                    val note = if (enableSearch && mergedLinks.isEmpty() && tools.isEmpty()) {
                        "(Sem retorno automático da web agora — toque nos botões Google / OLX / ML acima para abrir direto.)\n\n"
                    } else ""
                    return@withContext Result.success(sr.copy(text = note + sr.text, links = mergedLinks))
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

    private fun buildWebQueries(mission: RadarMission, query: String, city: String): List<String> {
        val q = query.trim()
        val c = city.trim()
        return when (mission) {
            RadarMission.SUPORTE -> listOf(
                "\"preciso de tecnico\" OR \"conserto\" $q $c",
                "assistencia tecnica suporte $q $c olx OR getninjas"
            )
            RadarMission.VENDA -> listOf(
                "$q preco usado olx mercado livre $c",
                "$q promocao barato Brasil"
            )
            RadarMission.LEILAO -> listOf(
                "leilao $q receita federal OR detran OR sodre OR superbid $c",
                "edital leilao barato $q informatica eletronicos Brasil"
            )
            RadarMission.LIVRE -> listOf("$q $c")
        }
    }

    private fun fetchBingRss(query: String): List<WebHit> {
        return fetchRss("https://www.bing.com/search?q=${URLEncoder.encode(query, "UTF-8")}&format=rss&mkt=pt-BR")
    }

    private fun fetchGoogleNewsRss(query: String): List<WebHit> {
        return fetchRss("https://news.google.com/rss/search?q=${URLEncoder.encode(query, "UTF-8")}&hl=pt-BR&gl=BR&ceid=BR:pt-419")
    }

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
        prompt: String,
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

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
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
