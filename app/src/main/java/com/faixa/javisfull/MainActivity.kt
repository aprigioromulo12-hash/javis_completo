package com.faixa.javisfull

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BgDark = Color(0xFF090F17)
private val CardDark = Color(0xFF111B28)
private val BorderDark = Color(0xFF213349)
private val Cyan = Color(0xFF00E5FF)
private val Green = Color(0xFF00E676)
private val Amber = Color(0xFFFFAB00)
private val RedSoft = Color(0xFFFF5252)
private val TextMain = Color(0xFFEAF2FA)
private val TextDim = Color(0xFF8FA7BF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = BgDark, surface = CardDark)) {
                JavisAppRoot()
            }
        }
    }
}

@Composable
fun JavisAppRoot() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var tabIndex by remember { mutableStateOf(0) }
    var apiKey by remember { mutableStateOf(JavisStorage.getKey(context)) }
    var cityUf by remember { mutableStateOf(JavisStorage.getCity(context)) }

    var mission by remember { mutableStateOf(RadarMission.SUPORTE) }
    var radarQuery by remember { mutableStateOf("") }
    var radarLoading by remember { mutableStateOf(false) }
    var radarOutput by remember { mutableStateOf("Escolha a missão acima e toque em VARRER INTERNET para caçar oportunidades reais com links.") }
    var radarLinks by remember { mutableStateOf<List<SourceLink>>(emptyList()) }
    var showCalc by remember { mutableStateOf(false) }
    var calcCompra by remember { mutableStateOf("") }
    var calcExtra by remember { mutableStateOf("") }
    var calcMargem by remember { mutableStateOf("25") }
    var calcText by remember { mutableStateOf("") }

    var iaInput by remember { mutableStateOf("") }
    var iaLoading by remember { mutableStateOf(false) }
    var iaOutput by remember { mutableStateOf("Cole um link de leilão, anúncio ou pedido de cliente para avaliar lucro ou criar resposta.") }
    var iaLinks by remember { mutableStateOf<List<SourceLink>>(emptyList()) }

    var sentMission by remember { mutableStateOf(RadarMission.LEILAO) }
    var sentQuery by remember { mutableStateOf("") }
    var sentMinutes by remember { mutableStateOf("5") }
    var sentActive by remember { mutableStateOf(false) }
    var sentLogs by remember { mutableStateOf(listOf("Sentinela parado. Escolha o alvo e ative para vigiar enquanto o app estiver aberto.")) }
    var sentLinks by remember { mutableStateOf<List<SourceLink>>(emptyList()) }

    var cofreList by remember { mutableStateOf(JavisStorage.loadCofre(context)) }
    var cofreDesc by remember { mutableStateOf("") }
    var cofreValor by remember { mutableStateOf("") }

    fun openExternal(url: String) {
        runCatching { uriHandler.openUri(url) }
            .onFailure { Toast.makeText(context, "Não deu pra abrir o link.", Toast.LENGTH_SHORT).show() }
    }

    fun shareText(text: String) {
        if (text.isBlank()) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Enviar oportunidade"))
    }

    LaunchedEffect(sentActive) {
        if (!sentActive) return@LaunchedEffect
        val mins = (sentMinutes.toIntOrNull() ?: 5).coerceIn(1, 60)
        while (sentActive) {
            val hora = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            val prompt = JavisBrain.buildRadarPrompt(sentMission, sentQuery, cityUf) +
                "\nResuma em no máximo 6 linhas objetivas o que há de mais barato/urgente agora."
            val res = JavisBrain.searchWithGemini(apiKey, prompt, enableSearch = true)
            res.onSuccess { sr ->
                sentLogs = (listOf("[$hora] (${sr.modelUsed})\n${sr.text}") + sentLogs).take(12)
                if (sr.links.isNotEmpty()) sentLinks = sr.links
            }.onFailure { err ->
                sentLogs = (listOf("[$hora] Erro: ${err.message}") + sentLogs).take(12)
            }
            for (s in 0 until mins * 60) {
                if (!sentActive) break
                delay(1000)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardDark)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("J.A.V.I.S. RADAR", color = Cyan, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            Text(
                text = if (apiKey.isBlank()) "Sem chave IA" else "IA + Web pronta",
                color = if (apiKey.isBlank()) Amber else Green,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        val tabs = listOf("RADAR", "IA", "SENTINELA", "COFRE")
        TabRow(selectedTabIndex = tabIndex, containerColor = CardDark, contentColor = Cyan) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = {
                        Text(
                            title,
                            fontSize = 12.sp,
                            fontWeight = if (tabIndex == idx) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        when (tabIndex) {
            0 -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Escolha o alvo da varredura:", color = TextDim, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadarMission.entries.forEach { m ->
                        val selected = mission == m
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) Cyan.copy(alpha = 0.2f) else CardDark)
                                .border(1.dp, if (selected) Cyan else BorderDark, RoundedCornerShape(10.dp))
                                .clickable { mission = m }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(m.label, color = if (selected) Cyan else TextMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                JavisField(value = radarQuery, onChange = { radarQuery = it }, label = mission.hint)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JavisField(
                        value = cityUf,
                        onChange = {
                            cityUf = it
                            JavisStorage.saveCity(context, it)
                        },
                        label = "Cidade / UF",
                        modifier = Modifier.weight(1f)
                    )
                    JavisField(
                        value = apiKey,
                        onChange = {
                            apiKey = it
                            JavisStorage.saveKey(context, it)
                        },
                        label = "Chave Gemini (salva local)",
                        isPassword = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = {
                        if (radarQuery.isBlank()) {
                            radarOutput = "Digite o que deseja caçar (ex: notebook, iPhone, leilão informática)."
                            return@Button
                        }
                        JavisStorage.saveKey(context, apiKey)
                        JavisStorage.saveCity(context, cityUf)
                        radarLoading = true
                        radarLinks = emptyList()
                        radarOutput = "Varrendo a internet com Google Search ao vivo..."
                        scope.launch {
                            val prompt = JavisBrain.buildRadarPrompt(mission, radarQuery.trim(), cityUf)
                            val res = JavisBrain.searchWithGemini(apiKey, prompt, enableSearch = true)
                            radarLoading = false
                            res.onSuccess { sr ->
                                radarOutput = "[${sr.modelUsed}]\n\n${sr.text}"
                                radarLinks = sr.links
                            }.onFailure { err ->
                                radarOutput = "Erro: ${err.message}"
                            }
                        }
                    },
                    enabled = !radarLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = Green),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(
                        if (radarLoading) "VARRENDO INTERNET..." else "🔎 VARRER INTERNET (IA + GOOGLE)",
                        color = Color.Black,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val qEnc = URLEncoder.encode("${radarQuery.trim()} ${cityUf.trim()}".trim(), "UTF-8")
                    val prodEnc = URLEncoder.encode(radarQuery.trim().ifBlank { "notebook" }, "UTF-8")
                    val slug = radarQuery.trim().ifBlank { "notebook" }.replace(" ", "-")

                    OutlinedButton(
                        onClick = {
                            val googleQ = when (mission) {
                                RadarMission.SUPORTE -> "preciso de tecnico OR conserto $qEnc"
                                RadarMission.LEILAO -> "leilao barato OR receita federal OR sodre OR superbid $qEnc"
                                else -> "$qEnc preco"
                            }
                            openExternal("https://www.google.com/search?q=${URLEncoder.encode(googleQ, "UTF-8")}")
                        },
                        border = BorderStroke(1.dp, Cyan)
                    ) { Text("🌐 Google", color = Cyan, fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = {
                            val olxUrl = if (mission == RadarMission.SUPORTE)
                                "https://www.olx.com.br/servicos?q=$prodEnc"
                            else
                                "https://www.olx.com.br/brasil?q=$prodEnc"
                            openExternal(olxUrl)
                        },
                        border = BorderStroke(1.dp, Amber)
                    ) { Text("🟠 OLX", color = Amber, fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = { openExternal("https://lista.mercadolivre.com.br/$slug") },
                        border = BorderStroke(1.dp, Amber)
                    ) { Text("🟡 Mercado Livre", color = Amber, fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = { showCalc = !showCalc },
                        border = BorderStroke(1.dp, Green)
                    ) { Text(if (showCalc) "✖ Fechar Calc" else "🧮 Calc Lucro", color = Green, fontSize = 12.sp) }
                }

                if (showCalc) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardDark)
                            .border(1.dp, Green.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Calculadora Rápida de Revenda / Serviço", color = Green, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            JavisField(calcCompra, { calcCompra = it }, "Compra R$", isDecimal = true, modifier = Modifier.weight(1f))
                            JavisField(calcExtra, { calcExtra = it }, "Frete/Peça R$", isDecimal = true, modifier = Modifier.weight(1f))
                            JavisField(calcMargem, { calcMargem = it }, "Lucro %", isDecimal = true, modifier = Modifier.weight(0.8f))
                        }
                        Button(
                            onClick = {
                                val c = calcCompra.replace(",", ".").toDoubleOrNull() ?: 0.0
                                val e = calcExtra.replace(",", ".").toDoubleOrNull() ?: 0.0
                                val m = calcMargem.replace(",", ".").toDoubleOrNull() ?: 25.0
                                val total = c + e
                                if (total <= 0) {
                                    calcText = "Informe o valor de compra/peça."
                                } else {
                                    val direta = total * (1.0 + m / 100.0)
                                    val lucro = direta - total
                                    val mlC = direta / 0.88
                                    val mlP = direta / 0.83
                                    calcText = "Custo total: R$ %.2f\nDireta (Pix/OLX): R$ %.2f (Lucro +R$ %.2f)\nML Clássico (12%%): R$ %.2f\nML Premium (17%%): R$ %.2f".format(
                                        total, direta, lucro, mlC, mlP
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Green),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("CALCULAR", color = Color.Black, fontWeight = FontWeight.Bold) }
                        if (calcText.isNotBlank()) {
                            Text(calcText, color = TextMain, fontSize = 13.sp)
                        }
                    }
                }

                ResultBox(
                    text = radarOutput,
                    links = radarLinks,
                    onOpenUrl = ::openExternal,
                    onShare = { shareText(radarOutput) }
                )
            }

            1 -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                JavisField(
                    value = apiKey,
                    onChange = {
                        apiKey = it
                        JavisStorage.saveKey(context, it)
                    },
                    label = "Chave API Google Gemini (salva local)",
                    isPassword = true
                )

                OutlinedTextField(
                    value = iaInput,
                    onValueChange = { iaInput = it },
                    label = { Text("Cole aqui link de leilão/anúncio, preço ou pedido de cliente", color = TextDim, fontSize = 12.sp) },
                    minLines = 4,
                    maxLines = 7,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cyan,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextMain,
                        unfocusedTextColor = TextMain
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (iaInput.isBlank()) return@Button
                            iaLoading = true
                            iaLinks = emptyList()
                            iaOutput = "Analisando negócio/leilão..."
                            val hasUrl = iaInput.contains("http://") || iaInput.contains("https://")
                            val prompt = "Você é especialista em compra, leilão barato e revenda no Brasil (${cityUf}). " +
                                "Avalie os dados/link abaixo: diga se vale a pena, lance/preço máximo de compra, custos escondidos/defeitos e faixa de revenda.\n\nDados:\n$iaInput"
                            scope.launch {
                                val res = JavisBrain.searchWithGemini(apiKey, prompt, enableSearch = true, enableUrlContext = hasUrl)
                                iaLoading = false
                                res.onSuccess { sr ->
                                    iaOutput = "[${sr.modelUsed}]\n\n${sr.text}"
                                    iaLinks = sr.links
                                }.onFailure { iaOutput = "Erro: ${it.message}" }
                            }
                        },
                        enabled = !iaLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = Green),
                        modifier = Modifier.weight(1f)
                    ) { Text("AVALIAR NEGÓCIO", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                    Button(
                        onClick = {
                            if (iaInput.isBlank()) return@Button
                            iaLoading = true
                            iaLinks = emptyList()
                            iaOutput = "Gerando anúncio..."
                            val prompt = "Crie um anúncio pronto para vender rápido no WhatsApp, OLX e Facebook Marketplace em português do Brasil.\nEntregue: Título forte, descrição clara e chamada para ação.\n\nProduto:\n$iaInput"
                            scope.launch {
                                val res = JavisBrain.searchWithGemini(apiKey, prompt, enableSearch = false)
                                iaLoading = false
                                res.onSuccess { sr -> iaOutput = sr.text }.onFailure { iaOutput = "Erro: ${it.message}" }
                            }
                        },
                        enabled = !iaLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = Amber),
                        modifier = Modifier.weight(1f)
                    ) { Text("CRIAR ANÚNCIO", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }

                OutlinedButton(
                    onClick = {
                        if (iaInput.isBlank()) return@OutlinedButton
                        iaLoading = true
                        iaLinks = emptyList()
                        iaOutput = "Montando resposta profissional para cliente de suporte..."
                        val prompt = "Você é técnico de informática e celular no Brasil (${cityUf}). " +
                            "Escreva uma resposta educada, clara e confiável para enviar no WhatsApp a este pedido de suporte técnico, sem prometer valor fechado antes de avaliar:\n\n$iaInput"
                        scope.launch {
                            val res = JavisBrain.searchWithGemini(apiKey, prompt, enableSearch = false)
                            iaLoading = false
                            res.onSuccess { sr -> iaOutput = sr.text }.onFailure { iaOutput = "Erro: ${it.message}" }
                        }
                    },
                    enabled = !iaLoading,
                    border = BorderStroke(1.dp, Cyan),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("💬 GERAR RESPOSTA CLIENTE (SUPORTE TI)", color = Cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                ResultBox(
                    text = iaOutput,
                    links = iaLinks,
                    onOpenUrl = ::openExternal,
                    onShare = { shareText(iaOutput) }
                )
            }

            2 -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Vigia automático (funciona enquanto o app estiver aberto)", color = TextDim, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadarMission.entries.forEach { m ->
                        val selected = sentMission == m
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) Cyan.copy(alpha = 0.2f) else CardDark)
                                .border(1.dp, if (selected) Cyan else BorderDark, RoundedCornerShape(10.dp))
                                .clickable { if (!sentActive) sentMission = m }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(m.label, color = if (selected) Cyan else TextMain, fontSize = 12.sp)
                        }
                    }
                }

                JavisField(sentQuery, { sentQuery = it }, "Alvo do Sentinela (ex: leilão notebook, suporte PC)")
                JavisField(sentMinutes, { sentMinutes = it }, "Intervalo em minutos (ex: 5)", isDecimal = true)

                Button(
                    onClick = {
                        if (sentActive) {
                            sentActive = false
                        } else {
                            if (apiKey.isBlank() || sentQuery.isBlank()) {
                                Toast.makeText(context, "Preencha a Chave Gemini e o alvo.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            sentActive = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (sentActive) RedSoft else Green),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(
                        if (sentActive) "PARAR SENTINELA" else "ATIVAR SENTINELA",
                        color = if (sentActive) Color.White else Color.Black,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                ResultBox(
                    text = sentLogs.joinToString("\n\n----------------\n\n"),
                    links = sentLinks,
                    onOpenUrl = ::openExternal,
                    onShare = { shareText(sentLogs.firstOrNull().orEmpty()) }
                )
            }

            3 -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val entradas = cofreList.filter { it.tipo == "lucro" }.sumOf { it.valor }
                val saidas = cofreList.filter { it.tipo == "custo" }.sumOf { it.valor }
                val saldo = entradas - saidas

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardDark)
                        .border(1.dp, if (saldo >= 0) Green else RedSoft, RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Text("SALDO LÍQUIDO: R$ %.2f".format(saldo), color = if (saldo >= 0) Green else RedSoft, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Entradas: R$ %.2f  |  Saídas: R$ %.2f".format(entradas, saidas), color = TextDim, fontSize = 13.sp)
                }

                JavisField(cofreDesc, { cofreDesc = it }, "Descrição (Ex: Formatação PC, Revenda iPhone)")
                JavisField(cofreValor, { cofreValor = it }, "Valor R$ (Ex: 250.00)", isDecimal = true)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val v = cofreValor.replace(",", ".").toDoubleOrNull() ?: 0.0
                            if (v > 0) {
                                val data = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())
                                val updated = listOf(CofreItem("lucro", cofreDesc.ifBlank { "Lucro" }, v, data)) + cofreList
                                cofreList = updated
                                JavisStorage.saveCofre(context, updated)
                                cofreDesc = ""
                                cofreValor = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Green),
                        modifier = Modifier.weight(1f)
                    ) { Text("+ LUCRO", color = Color.Black, fontWeight = FontWeight.Bold) }

                    Button(
                        onClick = {
                            val v = cofreValor.replace(",", ".").toDoubleOrNull() ?: 0.0
                            if (v > 0) {
                                val data = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())
                                val updated = listOf(CofreItem("custo", cofreDesc.ifBlank { "Gasto" }, v, data)) + cofreList
                                cofreList = updated
                                JavisStorage.saveCofre(context, updated)
                                cofreDesc = ""
                                cofreValor = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RedSoft),
                        modifier = Modifier.weight(1f)
                    ) { Text("- GASTO", color = Color.White, fontWeight = FontWeight.Bold) }

                    OutlinedButton(
                        onClick = {
                            cofreList = emptyList()
                            JavisStorage.saveCofre(context, emptyList())
                        },
                        border = BorderStroke(1.dp, BorderDark)
                    ) { Text("Limpar", color = TextDim) }
                }

                val histText = if (cofreList.isEmpty()) "Nenhum movimento registrado ainda."
                else cofreList.joinToString("\n") {
                    val s = if (it.tipo == "lucro") "+" else "-"
                    "[${it.data}] $s R$ %.2f — ${it.desc}".format(it.valor)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CardDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .padding(12.dp)
                ) {
                    Text(histText, color = TextMain, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun JavisField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    isPassword: Boolean = false,
    isDecimal: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, color = TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (isDecimal) KeyboardType.Decimal else KeyboardType.Text),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Cyan,
            unfocusedBorderColor = BorderDark,
            focusedTextColor = TextMain,
            unfocusedTextColor = TextMain
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    )
}

@Composable
private fun ResultBox(
    text: String,
    links: List<SourceLink>,
    onOpenUrl: (String) -> Unit,
    onShare: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardDark)
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SelectionContainer {
            Text(text, color = TextMain, fontSize = 14.sp, lineHeight = 20.sp)
        }
        if (links.isNotEmpty()) {
            Text("🔎 Fontes / Links encontrados (toque para abrir):", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            links.take(8).forEach { lk ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF152436))
                        .border(1.dp, Cyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .clickable { onOpenUrl(lk.url) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text("🔗 ${lk.title}", color = Cyan, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onShare) {
                Text("📲 Compartilhar / WhatsApp", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
