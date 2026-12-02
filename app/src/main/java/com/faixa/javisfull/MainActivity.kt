package com.faixa.javisfull

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BgDark = Color(0xFF060C14)
private val CardDark = Color(0xFF0E1824)
private val BorderDark = Color(0xFF1A334D)
private val Cyan = Color(0xFF00E5FF)
private val Green = Color(0xFF00E676)
private val Amber = Color(0xFFFFB300)
private val RedSoft = Color(0xFFFF5252)
private val TextMain = Color(0xFFEAF4FF)
private val TextDim = Color(0xFF8AA6C1)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isSpeakingState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = BgDark, surface = CardDark)) {
                JavisAppRoot(
                    isSpeaking = isSpeakingState,
                    onSpeak = ::speakText,
                    onStopSpeak = ::stopSpeaking
                )
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("pt", "BR")
            ttsReady = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post { isSpeakingState = true }
                }
                override fun onDone(utteranceId: String?) {
                    mainHandler.post { isSpeakingState = false }
                }
                override fun onError(utteranceId: String?) {
                    mainHandler.post { isSpeakingState = false }
                }
            })
        }
    }

    private fun speakText(raw: String) {
        if (!ttsReady || raw.isBlank()) return
        val clean = raw.replace(Regex("https?://\\S+"), "").replace("**", "").take(900).trim()
        if (clean.isBlank()) return
        tts?.setPitch(0.90f)
        tts?.setSpeechRate(1.06f)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jarvis_msg")
    }

    private fun stopSpeaking() {
        tts?.stop()
        isSpeakingState = false
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
fun JavisAppRoot(
    isSpeaking: Boolean,
    onSpeak: (String) -> Unit,
    onStopSpeak: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var tabIndex by remember { mutableStateOf(0) }
    var apiKey by remember { mutableStateOf(JavisStorage.getKey(context)) }
    var cityUf by remember { mutableStateOf(JavisStorage.getCity(context)) }
    var showConfigBox by remember { mutableStateOf(apiKey.isBlank()) }

    var chatMessages by remember { mutableStateOf(JavisStorage.loadChat(context)) }
    var inputText by remember { mutableStateOf("") }
    var attachedImageB64 by remember { mutableStateOf<String?>(null) }
    var isThinking by remember { mutableStateOf(false) }
    var autoVoice by remember { mutableStateOf(true) }

    var mission by remember { mutableStateOf(RadarMission.LEILAO) }
    var radarQuery by remember { mutableStateOf("") }
    var calcCompra by remember { mutableStateOf("") }
    var calcExtra by remember { mutableStateOf("") }
    var calcMargem by remember { mutableStateOf("25") }
    var calcText by remember { mutableStateOf("") }

    var sentQuery by remember { mutableStateOf("") }
    var sentMinutes by remember { mutableStateOf("5") }
    var sentActive by remember { mutableStateOf(false) }
    var sentLogs by remember { mutableStateOf(listOf("Sentinela parado. Defina o alvo e ative para vigiar automaticamente.")) }
    var sentLinks by remember { mutableStateOf<List<SourceLink>>(emptyList()) }

    var cofreList by remember { mutableStateOf(JavisStorage.loadCofre(context)) }
    var cofreDesc by remember { mutableStateOf("") }
    var cofreValor by remember { mutableStateOf("") }

    LaunchedEffect(chatMessages.size, tabIndex) {
        if (chatMessages.isNotEmpty() && tabIndex == 0) {
            listState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    fun nowTime(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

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
        context.startActivity(Intent.createChooser(intent, "Enviar"))
    }

    fun submitToJarvis(rawPrompt: String, imgB64: String? = attachedImageB64) {
        val text = rawPrompt.trim()
        if ((text.isBlank() && imgB64.isNullOrBlank()) || isThinking) return
        if (apiKey.isBlank()) {
            showConfigBox = true
            Toast.makeText(context, "Cole sua chave Gemini ali em cima primeiro.", Toast.LENGTH_SHORT).show()
            return
        }

        onStopSpeak()
        inputText = ""
        attachedImageB64 = null

        val userMsg = JavisChatMsg(
            role = "user",
            text = if (text.isBlank()) "[Foto enviada para análise]" else text,
            time = nowTime(),
            hasImage = !imgB64.isNullOrBlank()
        )
        val afterUser = chatMessages + userMsg
        chatMessages = afterUser
        JavisStorage.saveChat(context, afterUser)
        isThinking = true

        scope.launch {
            val res = JavisBrain.chatWithJarvis(
                apiKey = apiKey,
                city = cityUf,
                userText = text,
                history = afterUser.dropLast(1),
                imageBase64 = imgB64
            )
            isThinking = false
            res.onSuccess { sr ->
                val replyMsg = JavisChatMsg(
                    role = "jarvis",
                    text = sr.text,
                    time = nowTime(),
                    links = sr.links
                )
                val updated = chatMessages + replyMsg
                chatMessages = updated
                JavisStorage.saveChat(context, updated)
                if (autoVoice) onSpeak(sr.text)
            }.onFailure { err ->
                val errMsg = JavisChatMsg(
                    role = "system",
                    text = "Erro: ${err.message}",
                    time = nowTime()
                )
                val updated = chatMessages + errMsg
                chatMessages = updated
                JavisStorage.saveChat(context, updated)
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                submitToJarvis(spoken)
            }
        }
    }

    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching
                val maxDim = maxOf(bmp.width, bmp.height)
                val scaled = if (maxDim > 1024) {
                    val ratio = 1024f / maxDim.toFloat()
                    Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true)
                } else bmp
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                attachedImageB64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                Toast.makeText(context, "Foto anexada! Digite ou envie.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Não consegui ler essa foto.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(sentActive) {
        if (!sentActive) return@LaunchedEffect
        val mins = (sentMinutes.toIntOrNull() ?: 5).coerceIn(1, 60)
        while (sentActive) {
            val hora = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            val res = JavisBrain.chatWithJarvis(
                apiKey = apiKey,
                city = cityUf,
                userText = "Faça varredura rápida de oportunidades reais agora para: $sentQuery em $cityUf. Resuma em até 6 linhas objetivas com o que achou de mais barato/urgente.",
                history = emptyList()
            )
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
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("J.A.V.I.S.", color = Cyan, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, letterSpacing = 1.sp)
                Text(
                    text = if (apiKey.isBlank()) "OFFLINE • Cole a chave" else "ONLINE • VOZ + WEB RADAR",
                    color = if (apiKey.isBlank()) Amber else Green,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                HudChip(
                    label = if (autoVoice) "🔊 Voz ON" else "🔇 Mudo",
                    borderColor = if (autoVoice) Cyan else BorderDark,
                    textColor = if (autoVoice) Cyan else TextDim
                ) {
                    autoVoice = !autoVoice
                    if (!autoVoice) onStopSpeak()
                }
                if (isSpeaking) {
                    HudChip(label = "⏹️", borderColor = RedSoft, textColor = RedSoft) { onStopSpeak() }
                }
                HudChip(
                    label = if (showConfigBox) "▲ Fechar" else "🔑 Chave",
                    borderColor = if (apiKey.isBlank()) Amber else BorderDark,
                    textColor = if (apiKey.isBlank()) Amber else TextMain
                ) { showConfigBox = !showConfigBox }
            }
        }

        if (showConfigBox) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1420))
                    .border(1.dp, BorderDark)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JavisField(
                        value = apiKey,
                        onChange = {
                            apiKey = it
                            JavisStorage.saveKey(context, it)
                        },
                        label = "Chave API Gemini",
                        isPassword = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    JavisField(
                        value = cityUf,
                        onChange = {
                            cityUf = it
                            JavisStorage.saveCity(context, it)
                        },
                        label = "Cidade / UF",
                        modifier = Modifier.weight(0.8f)
                    )
                }
                if (apiKey.isNotBlank()) {
                    Text("Chave salva localmente! Toque em '▲ Fechar' acima.", color = Green, fontSize = 11.sp)
                }
            }
        }

        val tabs = listOf("J.A.V.I.S.", "RADAR", "SENTINELA", "COFRE")
        TabRow(selectedTabIndex = tabIndex, containerColor = CardDark, contentColor = Cyan) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = {
                        Text(
                            title,
                            fontSize = 11.sp,
                            fontWeight = if (tabIndex == idx) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        when (tabIndex) {
            // ================= ABA 0: J.A.V.I.S. CHAT + VOZ + FOTO + WEB =================
            0 -> Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF09121D))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudChip("🔨 Leilão Barato", Cyan, Cyan) {
                        inputText = "Jarvis, procura leilão barato hoje de informática e eletrônicos em $cityUf"
                    }
                    HudChip("🛠️ Suporte TI", Green, Green) {
                        inputText = "Jarvis, procura oportunidades e onde achar gente precisando de técnico de computador e celular em $cityUf"
                    }
                    HudChip("💰 Avaliar Preço", Amber, Amber) {
                        inputText = "Jarvis, qual o preço real de mercado e margem segura para revender: "
                    }
                    HudChip("🗑️ Limpar Chat", BorderDark, TextDim) {
                        onStopSpeak()
                        chatMessages = emptyList()
                        JavisStorage.saveChat(context, emptyList())
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (chatMessages.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(CardDark)
                                    .border(1.dp, Cyan.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("⚡ SISTEMA J.A.V.I.S. ATIVO", color = Cyan, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                Text(
                                    "Fale no microfone (🎙️), envie foto (📷) ou escreva qualquer coisa aqui embaixo.\n\n" +
                                        "Exemplos prontos:\n" +
                                        "• \"Jarvis, acha leilão barato de notebook no RJ\"\n" +
                                        "• \"Jarvis, cliente pediu conserto de iPhone, quanto cobrar?\"\n" +
                                        "• Cole um link de anúncio para eu analisar se dá lucro.",
                                    color = TextMain,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )
                            }
                        }
                    }

                    items(chatMessages, key = { it.id }) { msg ->
                        val isUser = msg.role == "user"
                        val isSys = msg.role == "system"
                        val borderCol = when {
                            isUser -> Amber
                            isSys -> RedSoft
                            else -> Cyan
                        }
                        val bgCol = when {
                            isUser -> Color(0xFF1D180E)
                            isSys -> Color(0xFF231114)
                            else -> CardDark
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 335.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bgCol)
                                    .border(1.dp, borderCol, RoundedCornerShape(12.dp))
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = when {
                                            isUser -> "FAIXA • ${msg.time}"
                                            isSys -> "ALERTA • ${msg.time}"
                                            else -> "J.A.V.I.S. • ${msg.time}"
                                        },
                                        color = borderCol,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (msg.role == "jarvis") {
                                            Text("🔊", fontSize = 13.sp, modifier = Modifier.clickable { onSpeak(msg.text) })
                                        }
                                        Text("📲", fontSize = 13.sp, modifier = Modifier.clickable { shareText(msg.text) })
                                    }
                                }

                                if (msg.hasImage) {
                                    Text("📷 Foto anexada", color = Amber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }

                                SelectionContainer {
                                    Text(msg.text, color = TextMain, fontSize = 14.sp, lineHeight = 20.sp)
                                }

                                if (msg.links.isNotEmpty()) {
                                    Text("🔎 Fontes / Links:", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    msg.links.take(6).forEach { lk ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF132538))
                                                .border(1.dp, Cyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                                .clickable { openExternal(lk.url) }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text("🔗 ${lk.title}", color = Cyan, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isThinking) {
                        item {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CardDark)
                                    .border(1.dp, Cyan, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(color = Cyan, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Text("J.A.V.I.S. analisando e varrendo a web...", color = Cyan, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (attachedImageB64 != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF102230))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📷 Foto pronta para enviar com sua pergunta", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("✖ Remover", color = RedSoft, fontSize = 12.sp, modifier = Modifier.clickable { attachedImageB64 = null })
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CardDark)
                        .border(1.dp, BorderDark)
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { imageLauncher.launch(arrayOf("image/*")) },
                        modifier = Modifier.size(38.dp)
                    ) { Text("📷", fontSize = 19.sp) }

                    IconButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com o J.A.V.I.S.")
                                }
                                voiceLauncher.launch(intent)
                            }.onFailure {
                                Toast.makeText(context, "Microfone indisponível neste aparelho.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.size(38.dp)
                    ) { Text("🎙️", fontSize = 19.sp) }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Fale com o J.A.V.I.S....", color = TextDim, fontSize = 13.sp) },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Cyan,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextMain,
                            unfocusedTextColor = TextMain
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )

                    Button(
                        onClick = { submitToJarvis(inputText) },
                        enabled = !isThinking && (inputText.isNotBlank() || attachedImageB64 != null),
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("➤", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    }
                }
            }

            // ================= ABA 1: RADAR DIRETO + CALCULADORA =================
            1 -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Atalhos diretos de garimpo na internet + Calculadora:", color = TextDim, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadarMission.entries.forEach { m ->
                        val selected = mission == m
                        HudChip(m.label, if (selected) Cyan else BorderDark, if (selected) Cyan else TextMain) {
                            mission = m
                        }
                    }
                }

                JavisField(radarQuery, { radarQuery = it }, mission.hint)

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val qEnc = URLEncoder.encode("${radarQuery.trim()} ${cityUf.trim()}".trim(), "UTF-8")
                    val prodEnc = URLEncoder.encode(radarQuery.trim().ifBlank { "notebook" }, "UTF-8")
                    val slug = radarQuery.trim().ifBlank { "notebook" }.replace(" ", "-")

                    OutlinedButton(onClick = {
                        val googleQ = when (mission) {
                            RadarMission.SUPORTE -> "preciso de tecnico OR conserto $qEnc"
                            RadarMission.LEILAO -> "leilao barato OR receita federal OR sodre OR superbid $qEnc"
                            else -> "$qEnc preco"
                        }
                        openExternal("https://www.google.com/search?q=${URLEncoder.encode(googleQ, "UTF-8")}")
                    }, border = BorderStroke(1.dp, Cyan)) { Text("🌐 Google", color = Cyan, fontSize = 12.sp) }

                    OutlinedButton(onClick = {
                        val url = if (mission == RadarMission.SUPORTE) "https://www.olx.com.br/servicos?q=$prodEnc"
                        else "https://www.olx.com.br/brasil?q=$prodEnc"
                        openExternal(url)
                    }, border = BorderStroke(1.dp, Amber)) { Text("🟠 OLX", color = Amber, fontSize = 12.sp) }

                    OutlinedButton(onClick = {
                        openExternal("https://lista.mercadolivre.com.br/$slug")
                    }, border = BorderStroke(1.dp, Amber)) { Text("🟡 Mercado Livre", color = Amber, fontSize = 12.sp) }
                }

                Button(
                    onClick = {
                        val q = radarQuery.trim().ifBlank { "oportunidades" }
                        tabIndex = 0
                        submitToJarvis("Jarvis, faça varredura na internet no modo ${mission.label} para: $q em $cityUf", null)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("⚡ MANDAR O J.A.V.I.S. VARRER ISSO NO CHAT", color = Color.Black, fontWeight = FontWeight.ExtraBold)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardDark)
                        .border(1.dp, Green.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🧮 Calculadora Rápida de Revenda", color = Green, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
                                calcText = "Informe o valor de compra ou peça."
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
                    ) { Text("CALCULAR LUCRO", color = Color.Black, fontWeight = FontWeight.Bold) }
                    if (calcText.isNotBlank()) {
                        Text(calcText, color = TextMain, fontSize = 13.sp)
                    }
                }
            }

            // ================= ABA 2: SENTINELA =================
            2 -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Vigia automático (roda enquanto o app estiver aberto)", color = TextDim, fontSize = 12.sp)
                JavisField(sentQuery, { sentQuery = it }, "Alvo (ex: leilão notebook RJ, suporte PC)")
                JavisField(sentMinutes, { sentMinutes = it }, "Intervalo em minutos (ex: 5)", isDecimal = true)
                Button(
                    onClick = {
                        if (sentActive) sentActive = false
                        else if (apiKey.isBlank() || sentQuery.isBlank()) {
                            Toast.makeText(context, "Cole a chave Gemini e o alvo.", Toast.LENGTH_SHORT).show()
                        } else sentActive = true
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
                        Text(sentLogs.joinToString("\n\n----------------\n\n"), color = TextMain, fontSize = 13.sp)
                    }
                    sentLinks.take(6).forEach { lk ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF132538))
                                .clickable { openExternal(lk.url) }
                                .padding(8.dp)
                        ) { Text("🔗 ${lk.title}", color = Cyan, fontSize = 12.sp, maxLines = 2) }
                    }
                }
            }

            // ================= ABA 3: COFRE =================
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

                JavisField(cofreDesc, { cofreDesc = it }, "Descrição (Ex: Suporte PC, Revenda)")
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
                ) { Text(histText, color = TextMain, fontSize = 13.sp) }
            }
        }
    }
}

@Composable
private fun HudChip(
    label: String,
    borderColor: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0C1724))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(label, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
