package com.faixa.javisfull

import android.content.Context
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

object JavisBrain {
    private val MODELS = listOf(
        "gemini-3.1-flash-lite-preview",
        "gemini-3.1-flash-lite",
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite"
    )

    fun buildRadarPrompt(mission: RadarMission, query: String, city: String): String {
        val regiao = city.ifBlank { "Brasil" }
        return when (mission) {
            RadarMission.SUPORTE ->
                "Você é o J.A.V.I.S., caçador de oportunidades de serviço técnico no Brasil ($regiao).\n" +
                "Use a busca na internet agora para encontrar pedidos reais/recentes, classificados, anúncios de demanda ou locais onde pessoas ou empresas estão precisando de suporte técnico relacionado a: \"$query\" em \"$regiao\".\n" +
                "Entregue de forma direta e honesta:\n" +
                "1) Oportunidades ou canais concretos encontrados agora (com contexto real e sem inventar nomes ou telefones).\n" +
                "2) Melhores termos exatos para buscar hoje em classificados/Google/redes locais.\n" +
                "3) Uma mensagem curta pronta para abordar o cliente no WhatsApp oferecendo diagnóstico e suporte."

            RadarMission.VENDA ->
                "Você é o J.A.V.I.S., especialista em pesquisa de compra e revenda no Brasil ($regiao).\n" +
                "Use a busca na internet agora para pesquisar preços reais de venda e ofertas de: \"$query\" em \"$regiao\".\n" +
                "Entregue de forma prática:\n" +
                "1) Faixa real de preço encontrado (barato, médio e caro).\n" +
                "2) Preço máximo seguro para comprar e revender com lucro real.\n" +
                "3) Defeitos ou golpes comuns desse item para conferir antes de pagar."

            RadarMission.LEILAO ->
                "Você é o J.A.V.I.S., caçador de oportunidades de leilão barato no Brasil ($regiao).\n" +
                "Use a busca na internet agora para encontrar leilões abertos ou próximos (Receita Federal, Detran, Sodré Santoro, Superbid, Mega Leilões, leilões judiciais ou lotes de informática/bens) relacionados a: \"$query\" (preferência $regiao ou online Brasil).\n" +
                "Entregue de forma clara:\n" +
                "1) Editais, sites ou lotes reais encontrados com datas e valores quando houver.\n" +
                "2) Alerta de custos extras (5% comissão do leiloeiro, frete/retirada, impostos ou lote no estado).\n" +
                "3) Dica rápida para não pagar caro no lance."

            RadarMission.LIVRE ->
                "Você é o J.A.V.I.S., radar de oportunidades na internet ($regiao).\n" +
                "Pesquise na web agora informações reais, recentes e úteis sobre: \"$query\" ($regiao).\n" +
                "Seja direto, honesto e prático. Não invente dados."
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

        val toolConfigs = buildList {
            if (enableSearch && enableUrlContext) {
                add(listOf("google_search", "url_context"))
            }
            if (enableSearch) {
                add(listOf("google_search"))
            }
            add(emptyList())
        }

        var lastError = "Falha desconhecida."
        for (model in MODELS) {
            for (tools in toolConfigs) {
                val res = callOnce(cleanKey, model, prompt, tools)
                if (res.isSuccess) return@withContext res
                val msg = res.exceptionOrNull()?.message ?: ""
                lastError = "$model: $msg"
                if (msg.contains("API key", ignoreCase = true) || msg.contains("403")) {
                    return@withContext Result.failure(IllegalStateException(lastError))
                }
                if (!msg.contains("tool", ignoreCase = true) && !msg.contains("400")) {
                    break
                }
            }
        }
        Result.failure(IllegalStateException(lastError))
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
