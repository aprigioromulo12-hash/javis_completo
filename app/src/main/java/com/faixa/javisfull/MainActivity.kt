package com.faixa.javisfull

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BgHud = Color(0xFF050A12)
private val PanelHud = Color(0xFF0A1422)
private val PanelInner = Color(0xFF0F1E33)
private val BorderHud = Color(0xFF1A3A5C)
private val ArcCyan = Color(0xFF00E5FF)
private val StarkGold = Color(0xFFFFC107)
private val ArmorRed = Color(0xFFE53935)
private val GreenOk = Color(0xFF00E676)
private val TextMain = Color(0xFFEAF4FF)
private val TextDim = Color(0xFF8AA6C1)

data class VoiceOption(
    val id: String,
    val label: String
)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isSpeakingState by mutableStateOf(false)
    private var voiceOptionsState by mutableStateOf<List<VoiceOption>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = BgHud, surface = PanelHud)) {
                JavisAppRoot(
                    isSpeaking = isSpeakingState,
                    voiceOptions = voiceOptionsState,
                    onSpeak = ::speakText,
                    onStopSpeak = ::stopSpeaking,
                    onRefreshVoices = ::refreshVoices
                )
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("pt", "BR")
            ttsReady = true
            refreshVoices()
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

    private fun refreshVoices() {
        if (!ttsReady) return
        val opts = runCatching {
            tts?.voices.orEmpty()
                .filter { it.locale?.language.equals("pt", ignoreCase = true) }
                .sortedWith(
                    compareByDescending<android.speech.tts.Voice> {
                        it.locale?.country.equals("BR", ignoreCase = true)
                    }.thenBy { it.isNetworkConnectionRequired }.thenBy { it.name }
                )
                .map { v ->
                    val tag = v.locale?.toLanguageTag() ?: "pt-BR"
                    val shortName = v.name.substringAfterLast("-").take(20)
                    val net = if (v.isNetworkConnectionRequired) "online" else "local"
                    VoiceOption(v.name, "$tag • $shortName ($net)")
                }
        }.getOrDefault(emptyList())
        mainHandler.post { voiceOptionsState = opts }
    }

    private fun speakText(raw: String) {
        if (!ttsReady || raw.isBlank()) return
        val clean = raw.replace(Regex("https?://\\S+"), "").replace("**", "").take(1100).trim()
        if (clean.isBlank()) return

        val savedName = JavisStorage.getVoiceName(this)
        val rate = JavisStorage.getVoiceRate(this)
        val pitch = JavisStorage.getVoicePitch(this)

        runCatching {
            if (savedName.isNotBlank()) {
                val match = tts?.voices?.firstOrNull { it.name == savedName }
                if (match != null) tts?.voice = match else tts?.language = Locale("pt", "BR")
            } else {
                tts?.language = Locale("pt", "BR")
            }
        }
        tts?.setSpeechRate(rate)
        tts?.setPitch(pitch)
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

private fun scaleBitmapForAi(bmp: Bitmap, maxDim: Int): Bitmap {
    val curMax = maxOf(bmp.width, bmp.height)
    if (curMax <= maxDim) return bmp
    val ratio = maxDim.toFloat() / curMax.toFloat()
    val w = (bmp.width * ratio).toInt().coerceAtLeast(1)
    val h = (bmp.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bmp, w, h, true)
}

private suspend fun extractVideoFramesBase64(context: Context, uri: Uri): List<String> =
    withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<String>()
        try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val pointsUs = if (durMs > 1200L) {
                listOf(0.10, 0.35, 0.65, 0.85).map { (durMs * 1000.0 * it).toLong() }
            } else {
                listOf(0L)
            }
            for (tUs in pointsUs) {
                val bmp = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                val scaled = scaleBitmapForAi(bmp, 640)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 74, out)
                frames.add(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()
            }
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

@Composable
fun JavisAppRoot(
    isSpeaking: Boolean,
    voiceOptions: List<VoiceOption>,
    onSpeak: (String) -> Unit,
    onStopSpeak: () -> Unit,
    onRefreshVoices: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var tabIndex by remember { mutableStateOf(0) }
    var apiKey by remember { mutableStateOf(JavisStorage.getKey(context)) }
    var cityUf by remember { mutableStateOf(JavisStorage.getCity(context)) }
    var showConfigBox by remember { mutableStateOf(apiKey.isBlank()) }

    var activeMode by remember { mutableStateOf(JavisStorage.getMode(context)) }
    var chatMessages by remember { mutableStateOf(JavisStorage.loadChat(context)) }
    var memories by remember { mutableStateOf(JavisStorage.loadMemories(context)) }
    var inputText by remember { mutableStateOf("") }
    var attachedFramesB64 by remember { mutableStateOf<List<String>>(emptyList()) }
    var attachedMediaLabel by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }

    var autoVoice by remember { mutableStateOf(JavisStorage.getAutoVoice(context)) }
    var voiceName by remember { mutableStateOf(JavisStorage.getVoiceName(context)) }
    var voiceRate by remember { mutableStateOf(JavisStorage.getVoiceRate(context)) }
    var voicePitch by remember { mutableStateOf(JavisStorage.getVoicePitch(context)) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var newMemoryText by remember { mutableStateOf("") }

    var mission by remember { mutableStateOf(RadarMission.LEILAO) }
    var radarQuery by remember { mutableStateOf("") }
    var calcCompra by remember { mutableStateOf("") }
    var calcExtra by remember { mutableStateOf("") }
    var calcMargem by remember { mutableStateOf("25") }
    var calcText by remember { mutableStateOf("") }

    var sentQuery by remember { mutableStateOf("") }
    var sentMinutes by remember { mutableStateOf("5") }
    var sentActive by remember { mutableStateOf(false) }
    var sentLogs by remember { mutableStateOf(listOf("Sentinela em espera. Defina o alvo e ative o rastreamento.")) }
    var sentLinks by remember { mutableStateOf<List<SourceLink>>(emptyList()) }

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
        context.startActivity(Intent.createChooser(intent, "Compartilhar com"))
    }

    fun saveFact(raw: String, tag: String = activeMode.label) {
        val clean = raw.trim().take(280)
        if (clean.isBlank()) return
        if (memories.any { it.text.equals(clean, ignoreCase = true) }) {
            Toast.makeText(context, "Já está salvo na memória.", Toast.LENGTH_SHORT).show()
            return
        }
        val updated = listOf(MemoryFact(text = clean, tag = tag, time = nowTime())) + memories
        memories = updated
        JavisStorage.saveMemories(context, updated)
        Toast.makeText(context, "Salvo na memória fixa!", Toast.LENGTH_SHORT).show()
    }

    fun submitToJarvis(rawPrompt: String, framesOverride: List<String>? = null, mediaLabelOverride: String? = null) {
        val text = rawPrompt.trim()
        val frames = framesOverride ?: attachedFramesB64
        val mLabel = mediaLabelOverride ?: attachedMediaLabel
        if ((text.isBlank() && frames.isEmpty()) || isThinking) return
        if (apiKey.isBlank()) {
            showConfigBox = true
            Toast.makeText(context, "Cole sua chave Gemini ali em cima primeiro.", Toast.LENGTH_SHORT).show()
            return
        }

        onStopSpeak()
        inputText = ""
        attachedFramesB64 = emptyList()
        attachedMediaLabel = ""

        var currentMemories = memories
        val memCandidate = JavisBrain.extractMemoryCandidate(text)
        if (memCandidate != null && currentMemories.none { it.text.equals(memCandidate, ignoreCase = true) }) {
            currentMemories = listOf(MemoryFact(text = memCandidate, tag = activeMode.label, time = nowTime())) + currentMemories
            memories = currentMemories
            JavisStorage.saveMemories(context, currentMemories)
            Toast.makeText(context, "Memória anotada automaticamente!", Toast.LENGTH_SHORT).show()
        }

        val userMsg = JavisChatMsg(
            role = "user",
            text = if (text.isBlank()) "[$mLabel enviado para análise]" else text,
            time = nowTime(),
            mediaLabel = mLabel,
            modeTag = activeMode.label
        )
        val afterUser = chatMessages + userMsg
        chatMessages = afterUser
        JavisStorage.saveChat(context, afterUser)
        isThinking = true

        val modeSnapshot = activeMode
        scope.launch {
            val res = JavisBrain.chatWithJarvis(
                apiKey = apiKey,
                city = cityUf,
                userText = text,
                history = afterUser.dropLast(1),
                memories = currentMemories,
                mode = modeSnapshot,
                imageFramesBase64 = frames
            )
            isThinking = false
            res.onSuccess { sr ->
                val replyMsg = JavisChatMsg(
                    role = "jarvis",
                    text = sr.text,
                    time = nowTime(),
                    links = sr.links,
                    modeTag = "${modeSnapshot.label} • ${sr.modelUsed}"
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
            if (spoken.isNotBlank()) submitToJarvis(spoken)
        }
    }

    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val b64 = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
                        val scaled = scaleBitmapForAi(bmp, 1024)
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                        val res = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        if (scaled !== bmp) scaled.recycle()
                        bmp.recycle()
                        res
                    }.getOrNull()
                }
                if (b64 != null) {
                    attachedFramesB64 = listOf(b64)
                    attachedMediaLabel = "📷 Foto pronta"
                    Toast.makeText(context, "Foto anexada! Digite ou envie.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Não consegui ler essa foto.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            Toast.makeText(context, "Lendo quadros do vídeo...", Toast.LENGTH_SHORT).show()
            scope.launch {
                val frames = runCatching { extractVideoFramesBase64(context, uri) }.getOrDefault(emptyList())
                if (frames.isNotEmpty()) {
                    attachedFramesB64 = frames
                    attachedMediaLabel = "🎬 Vídeo (${frames.size} quadros)"
                    Toast.makeText(context, "Vídeo pronto (${frames.size} quadros)!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Não consegui ler esse vídeo.", Toast.LENGTH_SHORT).show()
                }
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
                userText = "Varredura rápida e realista agora para: $sentQuery em $cityUf. Resuma em até 6 linhas objetivas o que há de mais vantajoso.",
                history = emptyList(),
                memories = memories,
                mode = JavisMode.NEGOCIOS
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
            .background(BgHud)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // MARK IV HUD TOP BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelHud)
                .border(1.dp, BorderHud)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("◎", color = ArcCyan, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("J.A.V.I.S.", color = ArcCyan, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, letterSpacing = 1.sp)
                    Text("MARK IV", color = StarkGold, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                }
                Text(
                    text = if (apiKey.isBlank()) "SISTEMA OFFLINE • COLE A CHAVE" else "STARK HUD • ${activeMode.subtitle.uppercase()}",
                    color = if (apiKey.isBlank()) ArmorRed else GreenOk,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isSpeaking) {
                    HudChip("⏹️", ArmorRed, ArmorRed) { onStopSpeak() }
                }
                HudChip("⚙️ Voz", if (autoVoice) ArcCyan else BorderHud, if (autoVoice) ArcCyan else TextDim) {
                    onRefreshVoices()
                    showVoiceDialog = true
                }
                HudChip("🧠 ${memories.size}", StarkGold, StarkGold) {
                    showMemoryDialog = true
                }
                HudChip(
                    label = if (showConfigBox) "▲" else "🔑",
                    borderColor = if (apiKey.isBlank()) ArmorRed else BorderHud,
                    textColor = if (apiKey.isBlank()) ArmorRed else TextMain
                ) { showConfigBox = !showConfigBox }
            }
        }

        if (showConfigBox) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF08111D))
                    .border(1.dp, StarkGold.copy(alpha = 0.5f))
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
                    Text("Chave salva localmente! Toque em '▲' acima para recolher.", color = GreenOk, fontSize = 11.sp)
                }
            }
        }

        val tabs = listOf("J.A.V.I.S.", "RADAR", "SENTINELA")
        TabRow(selectedTabIndex = tabIndex, containerColor = PanelHud, contentColor = ArcCyan) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = {
                        Text(
                            title,
                            fontSize = 11.sp,
                            fontWeight = if (tabIndex == idx) FontWeight.ExtraBold else FontWeight.Normal,
                            color = if (tabIndex == idx) ArcCyan else TextDim,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        when (tabIndex) {
            // ================= ABA 0: J.A.V.I.S. MARK IV HUD =================
            0 -> Column(modifier = Modifier.fillMaxSize()) {
                // 4 NÚCLEOS DO FAIXA
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF07101C))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    JavisMode.entries.forEach { m ->
                        val selected = activeMode == m
                        HudChip(
                            label = m.label,
                            borderColor = if (selected) StarkGold else BorderHud,
                            textColor = if (selected) StarkGold else TextDim
                        ) {
                            activeMode = m
                            JavisStorage.saveMode(context, m)
                        }
                    }
                }

                // ATALHOS CONTEXTUAIS POR NÚCLEO
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF060E18))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (activeMode) {
                        JavisMode.NEGOCIOS -> {
                            HudChip("🏷️ Criar Anúncio", ArcCyan, ArcCyan) {
                                inputText = "Jarvis, monte um anúncio campeão (título, descrição, preço âncora, piso mínimo e msg WhatsApp) para vender: "
                            }
                            HudChip("🤝 Fechar Cliente", GreenOk, GreenOk) {
                                inputText = "Jarvis, o cliente mandou a seguinte proposta/objeção, me dê a melhor resposta firme pra fechar: "
                            }
                            HudChip("🔎 Buscar Preço/Leilão", StarkGold, StarkGold) {
                                inputText = "Jarvis, pesquise preço real de mercado, margem segura e oportunidades em $cityUf para: "
                            }
                        }
                        JavisMode.ESTUDIO -> {
                            HudChip("🪝 Gancho 3s TikTok", StarkGold, StarkGold) {
                                inputText = "Jarvis, crie 5 ganchos de 3 segundos que prendem atenção no TikTok para o tema: "
                            }
                            HudChip("📱 Tendências Hoje", ArcCyan, ArcCyan) {
                                inputText = "Jarvis, o que está em alta no TikTok Brasil hoje para conteúdo de: "
                            }
                            HudChip("✂️ Roteiro & Cortes", GreenOk, GreenOk) {
                                inputText = "Jarvis, monte roteiro curto com marcação de cortes, áudio, legenda SEO e CTA para: "
                            }
                        }
                        JavisMode.ESTUDOS -> {
                            HudChip("📖 Explicar + Fontes", ArcCyan, ArcCyan) {
                                inputText = "Jarvis, me explique com clareza e traga fontes reais (Wikipedia, livros e artigos) sobre: "
                            }
                            HudChip("📚 Indicar Livros", StarkGold, StarkGold) {
                                inputText = "Jarvis, busque livros reais e confiáveis com links verificados para estudar: "
                            }
                            HudChip("🔬 Artigos & Resumo", GreenOk, GreenOk) {
                                inputText = "Jarvis, busque artigos reais e resuma os pontos principais de: "
                            }
                        }
                        JavisMode.COMANDO -> {
                            HudChip("🧭 Diagnóstico Stark", ArcCyan, ArcCyan) {
                                inputText = "Jarvis, faça leitura fria de cenário, brecha inteligente e próximo passo hoje para: "
                            }
                            HudChip("⚖️ Risco x Retorno", StarkGold, StarkGold) {
                                inputText = "Jarvis, analise riscos ocultos, margem de segurança e se vale entrar nisso: "
                            }
                            HudChip("🎯 Plano 7 Dias", GreenOk, GreenOk) {
                                inputText = "Jarvis, trace um plano enxuto de 7 dias com metas reais para: "
                            }
                        }
                    }
                    HudChip("🆕 Novo Assunto", ArcCyan, ArcCyan) {
                        onStopSpeak()
                        val div = JavisChatMsg(
                            role = "divider",
                            text = "Novo assunto — foco zerado",
                            time = nowTime()
                        )
                        val updated = chatMessages + div
                        chatMessages = updated
                        JavisStorage.saveChat(context, updated)
                    }
                    HudChip("🗑️ Limpar", BorderHud, TextDim) {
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
                                    .background(PanelHud)
                                    .border(1.dp, ArcCyan.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("◎ INTERFACE MARK IV ONLINE", color = ArcCyan, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                Text(
                                    "Às suas ordens, Faixa. Escolha um núcleo acima (Negócios, Estúdio, Estudos ou Comando) ou fale direto no microfone.\n\n" +
                                        "• Foto (📷) ou Vídeo (🎬): analiso produtos para venda ou ritmo de corte para TikTok.\n" +
                                        "• Estudos (📚): pesquisa conectada a Wikipedia, Google Books e OpenAlex com links reais.\n" +
                                        "• Memória (🧠): diga \"lembra que...\" ou toque em 💾 em qualquer mensagem.",
                                    color = TextMain,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )
                            }
                        }
                    }

                    items(chatMessages, key = { it.id }) { msg ->
                        if (msg.role == "divider") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "--- ◎ ${msg.text.uppercase()} • ${msg.time} ---",
                                    color = StarkGold,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            return@items
                        }
                        val isUser = msg.role == "user"
                        val isSys = msg.role == "system"
                        val borderCol = when {
                            isUser -> StarkGold
                            isSys -> ArmorRed
                            else -> ArcCyan
                        }
                        val bgCol = when {
                            isUser -> Color(0xFF1B1609)
                            isSys -> Color(0xFF230F12)
                            else -> PanelHud
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 340.dp)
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
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                        if (msg.role == "jarvis") {
                                            Text("🔊", fontSize = 13.sp, modifier = Modifier.clickable { onSpeak(msg.text) })
                                        }
                                        Text("📋", fontSize = 13.sp, modifier = Modifier.clickable {
                                            clipboard.setText(AnnotatedString(msg.text))
                                            Toast.makeText(context, "Copiado!", Toast.LENGTH_SHORT).show()
                                        })
                                        Text("💾", fontSize = 13.sp, modifier = Modifier.clickable {
                                            saveFact(msg.text, msg.modeTag.ifBlank { activeMode.label })
                                        })
                                        Text("📤", fontSize = 13.sp, modifier = Modifier.clickable { shareText(msg.text) })
                                    }
                                }

                                if (msg.modeTag.isNotBlank() && msg.role == "jarvis") {
                                    Text(msg.modeTag, color = TextDim, fontSize = 10.sp)
                                }
                                if (msg.mediaLabel.isNotBlank()) {
                                    Text(msg.mediaLabel, color = StarkGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }

                                SelectionContainer {
                                    Text(msg.text, color = TextMain, fontSize = 14.sp, lineHeight = 20.sp)
                                }

                                if (msg.links.isNotEmpty()) {
                                    Text("🔎 Fontes Verificadas:", color = ArcCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    msg.links.take(8).forEach { lk ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(PanelInner)
                                                .border(1.dp, ArcCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                                .clickable { openExternal(lk.url) }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text("🔗 ${lk.title}", color = ArcCyan, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                                    .background(PanelHud)
                                    .border(1.dp, ArcCyan, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(color = ArcCyan, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Text("J.A.V.I.S. processando telemetria e fontes...", color = ArcCyan, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (attachedFramesB64.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0D2032))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$attachedMediaLabel — pronto para envio", color = GreenOk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("✖ Remover", color = ArmorRed, fontSize = 12.sp, modifier = Modifier.clickable {
                            attachedFramesB64 = emptyList()
                            attachedMediaLabel = ""
                        })
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PanelHud)
                        .border(1.dp, BorderHud)
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { imageLauncher.launch(arrayOf("image/*")) },
                        modifier = Modifier.size(34.dp)
                    ) { Text("📷", fontSize = 18.sp) }

                    IconButton(
                        onClick = { videoLauncher.launch(arrayOf("video/*")) },
                        modifier = Modifier.size(34.dp)
                    ) { Text("🎬", fontSize = 18.sp) }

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
                        modifier = Modifier.size(34.dp)
                    ) { Text("🎙️", fontSize = 18.sp) }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Comando pro J.A.V.I.S....", color = TextDim, fontSize = 13.sp) },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ArcCyan,
                            unfocusedBorderColor = BorderHud,
                            focusedTextColor = TextMain,
                            unfocusedTextColor = TextMain
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )

                    Button(
                        onClick = { submitToJarvis(inputText) },
                        enabled = !isThinking && (inputText.isNotBlank() || attachedFramesB64.isNotEmpty()),
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan),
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
                Text("Atalhos diretos de garimpo na web + Calculadora de margem:", color = TextDim, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadarMission.entries.forEach { m ->
                        val selected = mission == m
                        HudChip(m.label, if (selected) ArcCyan else BorderHud, if (selected) ArcCyan else TextMain) {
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
                    }, border = BorderStroke(1.dp, ArcCyan)) { Text("🌐 Google", color = ArcCyan, fontSize = 12.sp) }

                    OutlinedButton(onClick = {
                        val url = if (mission == RadarMission.SUPORTE) "https://www.olx.com.br/servicos?q=$prodEnc"
                        else "https://www.olx.com.br/brasil?q=$prodEnc"
                        openExternal(url)
                    }, border = BorderStroke(1.dp, StarkGold)) { Text("🟠 OLX", color = StarkGold, fontSize = 12.sp) }

                    OutlinedButton(onClick = {
                        openExternal("https://lista.mercadolivre.com.br/$slug")
                    }, border = BorderStroke(1.dp, StarkGold)) { Text("🟡 Mercado Livre", color = StarkGold, fontSize = 12.sp) }
                }

                Button(
                    onClick = {
                        val q = radarQuery.trim().ifBlank { "oportunidades" }
                        activeMode = JavisMode.NEGOCIOS
                        JavisStorage.saveMode(context, JavisMode.NEGOCIOS)
                        tabIndex = 0
                        submitToJarvis("Jarvis, faça varredura na internet no modo ${mission.label} para: $q em $cityUf", emptyList(), "")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("◎ MANDAR O J.A.V.I.S. VARRER NO CHAT", color = Color.Black, fontWeight = FontWeight.ExtraBold)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PanelHud)
                        .border(1.dp, GreenOk.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🧮 Calculadora Rápida de Revenda", color = GreenOk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
                        colors = ButtonDefaults.buttonColors(containerColor = GreenOk),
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
                JavisField(sentQuery, { sentQuery = it }, "Alvo (ex: leilão notebook RJ, cliente suporte)")
                JavisField(sentMinutes, { sentMinutes = it }, "Intervalo em minutos (ex: 5)", isDecimal = true)
                Button(
                    onClick = {
                        if (sentActive) sentActive = false
                        else if (apiKey.isBlank() || sentQuery.isBlank()) {
                            Toast.makeText(context, "Cole a chave Gemini e o alvo.", Toast.LENGTH_SHORT).show()
                        } else sentActive = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (sentActive) ArmorRed else GreenOk),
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
                        .background(PanelHud)
                        .border(1.dp, BorderHud, RoundedCornerShape(12.dp))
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
                                .background(PanelInner)
                                .clickable { openExternal(lk.url) }
                                .padding(8.dp)
                        ) { Text("🔗 ${lk.title}", color = ArcCyan, fontSize = 12.sp, maxLines = 2) }
                    }
                }
            }
        }
    }

    // ================= MODAL: CONFIGURAÇÕES DE VOZ =================
    if (showVoiceDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceDialog = false },
            containerColor = PanelHud,
            title = { Text("⚙️ Voz do J.A.V.I.S.", color = ArcCyan, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ler respostas automaticamente", color = TextMain, fontSize = 13.sp)
                        Switch(
                            checked = autoVoice,
                            onCheckedChange = {
                                autoVoice = it
                                JavisStorage.saveAutoVoice(context, it)
                                if (!it) onStopSpeak()
                            }
                        )
                    }

                    Text("Velocidade: %.2fx".format(voiceRate), color = StarkGold, fontSize = 12.sp)
                    Slider(
                        value = voiceRate,
                        onValueChange = {
                            voiceRate = it
                            JavisStorage.saveVoiceRate(context, it)
                        },
                        valueRange = 0.70f..1.45f
                    )

                    Text("Tom da voz: %.2fx".format(voicePitch), color = StarkGold, fontSize = 12.sp)
                    Slider(
                        value = voicePitch,
                        onValueChange = {
                            voicePitch = it
                            JavisStorage.saveVoicePitch(context, it)
                        },
                        valueRange = 0.70f..1.30f
                    )

                    Text("Voz instalada (Português):", color = ArcCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelInner)
                            .border(1.dp, if (voiceName.isBlank()) ArcCyan else BorderHud, RoundedCornerShape(8.dp))
                            .clickable {
                                voiceName = ""
                                JavisStorage.saveVoiceName(context, "")
                            }
                            .padding(8.dp)
                    ) {
                        Text("Padrão PT-BR do sistema", color = if (voiceName.isBlank()) ArcCyan else TextMain, fontSize = 12.sp)
                    }
                    voiceOptions.take(10).forEach { opt ->
                        val selected = voiceName == opt.id
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(PanelInner)
                                .border(1.dp, if (selected) ArcCyan else BorderHud, RoundedCornerShape(8.dp))
                                .clickable {
                                    voiceName = opt.id
                                    JavisStorage.saveVoiceName(context, opt.id)
                                }
                                .padding(8.dp)
                        ) {
                            Text(opt.label, color = if (selected) ArcCyan else TextMain, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSpeak("Sistemas Mark 4 calibrados e prontos, Faixa.") },
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan)
                ) { Text("🔊 Testar", color = Color.Black, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showVoiceDialog = false }) { Text("Fechar", color = TextDim) }
            }
        )
    }

    // ================= MODAL: MEMÓRIA FIXA DO FAIXA =================
    if (showMemoryDialog) {
        AlertDialog(
            onDismissRequest = { showMemoryDialog = false },
            containerColor = PanelHud,
            title = { Text("🧠 Memória Fixa (${memories.size})", color = StarkGold, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    JavisField(newMemoryText, { newMemoryText = it }, "Anotar algo importante pro J.A.V.I.S.")
                    Button(
                        onClick = {
                            if (newMemoryText.isNotBlank()) {
                                saveFact(newMemoryText, "Manual")
                                newMemoryText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StarkGold),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("💾 Salvar na Memória", color = Color.Black, fontWeight = FontWeight.Bold) }

                    if (memories.isEmpty()) {
                        Text("Nenhuma memória fixa ainda. Diga \"lembra que...\" no chat ou toque em 💾 nas mensagens.", color = TextDim, fontSize = 12.sp)
                    } else {
                        memories.forEach { m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PanelInner)
                                    .border(1.dp, BorderHud, RoundedCornerShape(8.dp))
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("[${m.tag}] ${m.time}", color = StarkGold, fontSize = 10.sp)
                                    Text(m.text, color = TextMain, fontSize = 12.sp)
                                }
                                Text("🗑️", fontSize = 15.sp, modifier = Modifier.clickable {
                                    val updated = memories.filterNot { it.id == m.id }
                                    memories = updated
                                    JavisStorage.saveMemories(context, updated)
                                })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (memories.isNotEmpty()) {
                    TextButton(onClick = {
                        memories = emptyList()
                        JavisStorage.saveMemories(context, emptyList())
                    }) { Text("Limpar Tudo", color = ArmorRed) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showMemoryDialog = false }) { Text("Fechar", color = TextDim) }
            }
        )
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
            .background(Color(0xFF0A1624))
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
            focusedBorderColor = ArcCyan,
            unfocusedBorderColor = BorderHud,
            focusedTextColor = TextMain,
            unfocusedTextColor = TextMain
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    )
}
