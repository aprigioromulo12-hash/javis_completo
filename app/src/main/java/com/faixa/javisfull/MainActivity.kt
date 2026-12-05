package com.faixa.javisfull

import androidx.compose.ui.draw.rotate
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

private val BgHud = Color(0xFF040912)
private val PanelHud = Color(0xFF091424)
private val PanelInner = Color(0xFF0E1F36)
private val BorderHud = Color(0xFF173A5E)
private val ArcCyan = Color(0xFF00E5FF)
private val StarkGold = Color(0xFFFFC107)
private val ArmorRed = Color(0xFFFF4D4D)
private val GreenOk = Color(0xFF00E676)
private val TextMain = Color(0xFFEAF6FF)
private val TextDim = Color(0xFF7FA2C4)

private val CyberCardShape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp, topEnd = 3.dp, bottomStart = 3.dp)
private val CyberChipShape = CutCornerShape(topStart = 7.dp, bottomEnd = 7.dp, topEnd = 2.dp, bottomStart = 2.dp)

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
private fun ArcReactorCore(size: Dp, active: Boolean, boost: Boolean) {
    val transition = rememberInfiniteTransition(label = "arc_core")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (boost) 1500 else 5500, easing = LinearEasing)
        ),
        label = "spin"
    )
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val padOuter = w * 0.08f
        val padInner = w * 0.24f
        val strokeOuter = (w * 0.07f).coerceAtLeast(2f)
        val strokeInner = (w * 0.055f).coerceAtLeast(1.5f)
        val mainCol = if (boost) StarkGold else ArcCyan
        val secCol = if (active) ArcCyan.copy(alpha = 0.78f) else ArmorRed.copy(alpha = 0.75f)

        rotate(degrees = spin) {
            drawArc(
                color = mainCol,
                startAngle = 0f,
                sweepAngle = 105f,
                useCenter = false,
                topLeft = Offset(padOuter, padOuter),
                size = Size(w - padOuter * 2f, h - padOuter * 2f),
                style = Stroke(width = strokeOuter)
            )
            drawArc(
                color = mainCol,
                startAngle = 180f,
                sweepAngle = 105f,
                useCenter = false,
                topLeft = Offset(padOuter, padOuter),
                size = Size(w - padOuter * 2f, h - padOuter * 2f),
                style = Stroke(width = strokeOuter)
            )
        }

        rotate(degrees = -spin * 1.4f) {
            drawArc(
                color = secCol,
                startAngle = 45f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(padInner, padInner),
                size = Size(w - padInner * 2f, h - padInner * 2f),
                style = Stroke(width = strokeInner)
            )
            drawArc(
                color = secCol,
                startAngle = 225f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(padInner, padInner),
                size = Size(w - padInner * 2f, h - padInner * 2f),
                style = Stroke(width = strokeInner)
            )
        }

        drawCircle(
            color = if (boost) StarkGold else secCol,
            radius = w * 0.14f,
            center = Offset(w / 2f, h / 2f)
        )
    }
}

@Composable
private fun CyberGridBackground() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val step = 42.dp.toPx()
        val lineColor = ArcCyan.copy(alpha = 0.045f)
        var x = step
        while (x < size.width) {
            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            x += step
        }
        var y = step
        while (y < size.height) {
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += step
        }
        val b = 18.dp.toPx()
        val brCol = ArcCyan.copy(alpha = 0.35f)
        val sw = 2.dp.toPx()
        // Canto superior esquerdo e direito
        drawLine(brCol, Offset(8f, 8f), Offset(8f + b, 8f), sw)
        drawLine(brCol, Offset(8f, 8f), Offset(8f, 8f + b), sw)
        drawLine(brCol, Offset(size.width - 8f, 8f), Offset(size.width - 8f - b, 8f), sw)
        drawLine(brCol, Offset(size.width - 8f, 8f), Offset(size.width - 8f, 8f + b), sw)
    }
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

    var showBoot by remember { mutableStateOf(true) }
    var tabIndex by remember { mutableStateOf(0) }
    var apiKey by remember { mutableStateOf(JavisStorage.getKey(context)) }
    var cityUf by remember { mutableStateOf(JavisStorage.getCity(context)) }
    var showConfigBox by remember { mutableStateOf(apiKey.isBlank()) }

    var chatMessages by remember { mutableStateOf(JavisStorage.loadChat(context)) }
    var memories by remember { mutableStateOf(JavisStorage.loadMemories(context)) }
    var inputText by remember { mutableStateOf("") }
    var forceWeb by remember { mutableStateOf(true) }
    var strongBrain by remember { mutableStateOf(JavisStorage.getStrongBrain(context)) }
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

    var attachedFileName by remember { mutableStateOf("") }
    var attachedFileText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        delay(2500)
        showBoot = false
    }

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

    fun saveFact(raw: String, tag: String = "Fixo") {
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

    fun submitToJarvis(
        rawPrompt: String,
        framesOverride: List<String>? = null,
        mediaLabelOverride: String? = null,
        forceWebOverride: Boolean? = null
    ) {
        val text = rawPrompt.trim()
        val frames = framesOverride ?: attachedFramesB64
        val mLabel = mediaLabelOverride ?: attachedMediaLabel
        val useWeb = forceWebOverride ?: forceWeb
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
            currentMemories = listOf(MemoryFact(text = memCandidate, tag = "Auto", time = nowTime())) + currentMemories
            memories = currentMemories
            JavisStorage.saveMemories(context, currentMemories)
            Toast.makeText(context, "Memória anotada automaticamente!", Toast.LENGTH_SHORT).show()
        }

        val userMsg = JavisChatMsg(
            role = "user",
            text = if (text.isBlank()) "[$mLabel enviado para análise]" else text,
            time = nowTime(),
            mediaLabel = mLabel
        )
        val afterUser = chatMessages + userMsg
        chatMessages = afterUser
        JavisStorage.saveChat(context, afterUser)
        isThinking = true

        val strongSnapshot = strongBrain
        scope.launch {
            val res = JavisBrain.chatWithJarvis(
                apiKey = apiKey,
                city = cityUf,
                userText = text,
                history = afterUser.dropLast(1),
                memories = currentMemories,
                forceWeb = useWeb,
                strongBrain = strongSnapshot,
                imageFramesBase64 = frames
            )
            isThinking = false
            res.onSuccess { sr ->
                val replyMsg = JavisChatMsg(
                    role = "jarvis",
                    text = sr.text,
                    time = nowTime(),
                    links = sr.links,
                    modelTag = sr.modelUsed
                )
                val updated = chatMessages + replyMsg
                chatMessages = updated
                JavisStorage.saveChat(context, updated)
                if (autoVoice) onSpeak(sr.text)
                if (text.isNotBlank()) {
                    scope.launch {
                        val autoFact = JavisBrain.extractAutoMemory(apiKey, text, sr.text, memories)
                        if (!autoFact.isNullOrBlank() && memories.none { it.text.equals(autoFact, ignoreCase = true) }) {
                            val nextMem = listOf(MemoryFact(text = autoFact, tag = "Auto", time = nowTime())) + memories
                            memories = nextMem
                            JavisStorage.saveMemories(context, nextMem)
                        }
                    }
                }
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
                    Toast.makeText(context, "Foto anexada! Escreva ou envie.", Toast.LENGTH_SHORT).show()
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
            Toast.makeText(context, "Extraindo quadros do vídeo...", Toast.LENGTH_SHORT).show()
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

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        var fname = uri.lastPathSegment?.substringAfterLast('/') ?: "arquivo"
                        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && c.moveToFirst()) fname = c.getString(idx) ?: fname
                        }
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                        val txt = bytes.toString(Charsets.UTF_8).replace("\u0000", "").take(16000)
                        fname to txt
                    }.getOrNull()
                }
                if (loaded != null && loaded.second.isNotBlank()) {
                    attachedFileName = loaded.first
                    attachedFileText = loaded.second
                    if (attachedFramesB64.isEmpty()) attachedMediaLabel = "📎 ${loaded.first}"
                    Toast.makeText(context, "Arquivo anexado: ${loaded.first}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Não consegui ler este arquivo.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(BgHud)) {
        CyberGridBackground()

        IronManHudFrame(active = apiKey.isNotBlank(), busy = isThinking || isSpeaking)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // HEADER CIBERNÉTICO MARK 10.3
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PanelHud.copy(alpha = 0.94f))
                    .border(1.dp, BorderHud)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ArcReactorCore(
                        size = 32.dp,
                        active = apiKey.isNotBlank(),
                        boost = isThinking || isSpeaking
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("J.A.V.I.S.", color = ArcCyan, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, letterSpacing = 1.4.sp)
                            Box(
                                modifier = Modifier
                                    .clip(CyberChipShape)
                                    .background(StarkGold.copy(alpha = 0.14f))
                                    .border(1.dp, StarkGold.copy(alpha = 0.7f), CyberChipShape)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text("MARK 10.3", color = StarkGold, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        Text(
                            text = when {
                                isThinking -> "PROCESSANDO TELEMETRIA..."
                                isSpeaking -> "TRANSMISSÃO DE VOZ ATIVA"
                                apiKey.isBlank() -> "OFFLINE • INSIRA A CHAVE"
                                else -> "NÚCLEO LIVRE • ${cityUf.uppercase()}"
                            },
                            color = when {
                                isThinking -> StarkGold
                                isSpeaking -> ArcCyan
                                apiKey.isBlank() -> ArmorRed
                                else -> GreenOk
                            },
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isSpeaking) {
                        HudChip("⏹️", ArmorRed, ArmorRed) { onStopSpeak() }
                    }
                    HudChip("⚙️", if (autoVoice) ArcCyan else BorderHud, if (autoVoice) ArcCyan else TextDim) {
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
                        .background(Color(0xFF07101C))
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
                        Text("Chave salva localmente! Toque em '▲' para fechar.", color = GreenOk, fontSize = 11.sp)
                    }
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                    // APENAS OS ATALHOS ESSENCIAIS
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HudChip("🆕 Novo", ArcCyan, ArcCyan) {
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
                        HudChip(
                            label = if (strongBrain) "🧠 Forte" else "🧠 Rápido",
                            borderColor = if (strongBrain) StarkGold else BorderHud,
                            textColor = if (strongBrain) StarkGold else TextMain
                        ) {
                            strongBrain = !strongBrain
                            JavisStorage.saveStrongBrain(context, strongBrain)
                        }
                        HudChip(
                            label = if (forceWeb) "🌐 +Fontes" else "🌐 Google",
                            borderColor = if (forceWeb) StarkGold else BorderHud,
                            textColor = if (forceWeb) StarkGold else TextMain
                        ) { forceWeb = !forceWeb }
                        HudChip("🗑️", BorderHud, TextDim) {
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
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (chatMessages.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CyberCardShape)
                                        .background(PanelHud.copy(alpha = 0.92f))
                                        .border(1.dp, ArcCyan.copy(alpha = 0.55f), CyberCardShape)
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    ArcReactorCore(size = 54.dp, active = apiKey.isNotBlank(), boost = false)
                                    Text(
                                        "TERMINAL LIVRE // MARK 10.3",
                                        color = ArcCyan,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        letterSpacing = 1.2.sp
                                    )
                                    Text(
                                        "Visor HUD ativo: busca real na web, arquivos (📎), foto (📷), vídeo (🎬) e voz (🎙️).\n\n" +
                                            "• Peça atalhos, análises pessoais, bônus, vendas, estudos ou links.\n" +
                                            "• Mudou de tema? Toque em '🆕 Novo Assunto' pra zerar o foco sem apagar a tela.",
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
                                isUser -> Color(0xFF191407)
                                isSys -> Color(0xFF220E12)
                                else -> PanelHud.copy(alpha = 0.94f)
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = 342.dp)
                                        .clip(CyberCardShape)
                                        .background(bgCol)
                                        .border(1.dp, borderCol.copy(alpha = 0.85f), CyberCardShape)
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
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            if (msg.role == "jarvis") {
                                                Text("🔊", fontSize = 13.sp, modifier = Modifier.clickable { onSpeak(msg.text) })
                                            }
                                            Text("📋", fontSize = 13.sp, modifier = Modifier.clickable {
                                                clipboard.setText(AnnotatedString(msg.text))
                                                Toast.makeText(context, "Copiado!", Toast.LENGTH_SHORT).show()
                                            })
                                            Text("💾", fontSize = 13.sp, modifier = Modifier.clickable {
                                                saveFact(msg.text)
                                            })
                                            Text("📤", fontSize = 13.sp, modifier = Modifier.clickable { shareText(msg.text) })
                                        }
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
                                                    .clip(CyberChipShape)
                                                    .background(PanelInner)
                                                    .border(1.dp, ArcCyan.copy(alpha = 0.45f), CyberChipShape)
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
                                        .clip(CyberChipShape)
                                        .background(PanelHud)
                                        .border(1.dp, StarkGold, CyberChipShape)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ArcReactorCore(size = 18.dp, active = true, boost = true)
                                    Text("J.A.V.I.S. analisando...", color = StarkGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (attachedFramesB64.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0C1E30))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("$attachedMediaLabel — pronto", color = GreenOk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("✖ Remover", color = ArmorRed, fontSize = 12.sp, modifier = Modifier.clickable {
                                attachedFramesB64 = emptyList()
                                attachedMediaLabel = ""
                            })
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PanelHud.copy(alpha = 0.96f))
                            .border(1.dp, BorderHud)
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { fileLauncher.launch(arrayOf("text/*", "application/json", "application/xml", "*/*")) },
                            modifier = Modifier.size(34.dp)
                        ) { Text("📎", fontSize = 18.sp) }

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
                            placeholder = { Text("Comando livre pro J.A.V.I.S....", color = TextDim, fontSize = 13.sp) },
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ArcCyan,
                                unfocusedBorderColor = BorderHud,
                                focusedTextColor = TextMain,
                                unfocusedTextColor = TextMain
                            ),
                            shape = CyberChipShape,
                            modifier = Modifier.weight(1f)
                        )

                        Button(
                            onClick = {
                                val msgOut = if (attachedFileText.isNotBlank()) {
                                    "[ARQUIVO ANEXADO: $attachedFileName]\n${attachedFileText.take(12000)}\n\n${inputText.ifBlank { "Analise este arquivo." }}"
                                } else {
                                    inputText
                                }
                                attachedFileName = ""
                                attachedFileText = ""
                                if (attachedMediaLabel.startsWith("📎")) attachedMediaLabel = ""
                                submitToJarvis(msgOut)
                            },
                            enabled = !isThinking && (inputText.isNotBlank() || attachedFramesB64.isNotEmpty() || attachedFileText.isNotBlank()),
                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            shape = CyberChipShape
                        ) {
                            Text("➤", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        }
                    }
                }

        }

        // TELA DE ABERTURA CIBERNÉTICA (1.1s • TOQUE PARA PULAR)
        AnimatedVisibility(
            visible = showBoot,
            exit = fadeOut(animationSpec = tween(380))
        ) {
            IronManHelmetBoot(onSkip = { showBoot = false })
        }
    }

    // ================= MODAL: VOZ =================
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
                            .clip(CyberChipShape)
                            .background(PanelInner)
                            .border(1.dp, if (voiceName.isBlank()) ArcCyan else BorderHud, CyberChipShape)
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
                                .clip(CyberChipShape)
                                .background(PanelInner)
                                .border(1.dp, if (selected) ArcCyan else BorderHud, CyberChipShape)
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
                    onClick = { onSpeak("Sistemas Mark 7 calibrados e prontos, Faixa.") },
                    colors = ButtonDefaults.buttonColors(containerColor = ArcCyan)
                ) { Text("🔊 Testar", color = Color.Black, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showVoiceDialog = false }) { Text("Fechar", color = TextDim) }
            }
        )
    }

    // ================= MODAL: MEMÓRIA FIXA =================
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
                    JavisField(newMemoryText, { newMemoryText = it }, "Guardar regra ou preferência fixa")
                    Button(
                        onClick = {
                            if (newMemoryText.isNotBlank()) {
                                saveFact(newMemoryText, "Manual")
                                newMemoryText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StarkGold),
                        shape = CyberChipShape,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("💾 Salvar na Memória", color = Color.Black, fontWeight = FontWeight.Bold) }

                    if (memories.isEmpty()) {
                        Text("Nenhuma memória fixa ainda. Diga \"lembra que...\" no chat ou toque em 💾 nas mensagens.", color = TextDim, fontSize = 12.sp)
                    } else {
                        memories.forEach { m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CyberChipShape)
                                    .background(PanelInner)
                                    .border(1.dp, BorderHud, CyberChipShape)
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
            .clip(CyberChipShape)
            .background(Color(0xFF0A1626))
            .border(1.dp, borderColor, CyberChipShape)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp)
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
        shape = CyberChipShape,
        modifier = modifier
    )
}


enum class JavisMaskHudState(val colorHex: Long, val topBar: String, val bottomBar: String) {
    RED_IDLE(0xFFFF2A4B, "MASK // STANDBY", "CORE // RED"),
    BLUE_CODE(0xFF00C8FF, "MASK // CODE LOCK", "CORE // BLUE"),
    YELLOW_TYPING(0xFFFFC800, "MASK // TYPING", "CORE // YELLOW")
}


@Composable
private fun IronManHudFrame(active: Boolean, busy: Boolean) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "hudPulse")
    val pulse by inf.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1600),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "pulse"
    )
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val mainC = if (busy) StarkGold else if (active) ArcCyan else ArmorRed
        val a = (0.35f + pulse * 0.35f)
        val bLen = w * 0.09f
        val pad = 12f
        val sw = 2.4f

        // Cantos taticos do visor
        drawLine(mainC.copy(alpha = a), androidx.compose.ui.geometry.Offset(pad, pad + bLen), androidx.compose.ui.geometry.Offset(pad, pad), sw)
        drawLine(mainC.copy(alpha = a), androidx.compose.ui.geometry.Offset(pad, pad), androidx.compose.ui.geometry.Offset(pad + bLen, pad), sw)

        drawLine(mainC.copy(alpha = a), androidx.compose.ui.geometry.Offset(w - pad - bLen, pad), androidx.compose.ui.geometry.Offset(w - pad, pad), sw)
        drawLine(mainC.copy(alpha = a), androidx.compose.ui.geometry.Offset(w - pad, pad), androidx.compose.ui.geometry.Offset(w - pad, pad + bLen), sw)

        drawLine(mainC.copy(alpha = a), androidx.compose.ui.geometry.Offset(pad, h - pad - bLen), androidx.compose.ui.geometry.Offset(pad, h - pad), sw)
        drawLine(mainC.copy(alpha = a), androidx.compose.ui.geometry.Offset(pad, h - pad), androidx.compose.ui.geometry.Offset(pad + bLen, h - pad), sw)

        drawLine(mainC.copy(alpha = a), androidx.compose.ui.geometry.Offset(w - pad - bLen, h - pad), androidx.compose.ui.geometry.Offset(w - pad, h - pad), sw)
        drawLine(mainC.copy(alpha = a), androidx.compose.ui.geometry.Offset(w - pad, h - pad - bLen), androidx.compose.ui.geometry.Offset(w - pad, h - pad), sw)

        // Sobrancelha angular do capacete no topo e queixo embaixo
        val topBevel = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.16f, pad)
            lineTo(w * 0.24f, pad + 18f)
            lineTo(w * 0.76f, pad + 18f)
            lineTo(w * 0.84f, pad)
        }
        drawPath(topBevel, StarkGold.copy(alpha = 0.28f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f))
        val botBevel = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.18f, h - pad)
            lineTo(w * 0.28f, h - pad - 16f)
            lineTo(w * 0.72f, h - pad - 16f)
            lineTo(w * 0.82f, h - pad)
        }
        drawPath(botBevel, ArmorRed.copy(alpha = 0.35f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f))
    }
}

@Composable
private fun IronManHelmetBoot(onSkip: () -> Unit) {
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        anim.animateTo(
            targetValue = 1f,
            animationSpec = androidx.compose.animation.core.tween(
                durationMillis = 2150,
                easing = androidx.compose.animation.core.FastOutSlowInEasing
            )
        )
    }
    val p = anim.value
    val lockP = (p / 0.38f).coerceIn(0f, 1f)
    val hudP = ((p - 0.30f) / 0.70f).coerceIn(0f, 1f)
    val scanY = ((p - 0.35f) / 0.55f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF02060D))
            .clickable { onSkip() },
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val armorRed = Color(0xFF6B0F1A)
            val armorDark = Color(0xFF0B111C)

            // Placas superior e inferior do capacete fechando
            val topSlide = (1f - lockP) * (h * 0.28f)
            val topPlate = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, -topSlide)
                lineTo(w, -topSlide)
                lineTo(w, h * 0.16f - topSlide)
                lineTo(w * 0.74f, h * 0.23f - topSlide)
                lineTo(w * 0.60f, h * 0.19f - topSlide)
                lineTo(w * 0.40f, h * 0.19f - topSlide)
                lineTo(w * 0.26f, h * 0.23f - topSlide)
                lineTo(0f, h * 0.16f - topSlide)
                close()
            }
            drawPath(topPlate, armorRed.copy(alpha = 0.92f))
            drawPath(topPlate, StarkGold.copy(alpha = 0.85f), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))

            val botSlide = (1f - lockP) * (h * 0.28f)
            val botPlate = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, h + botSlide)
                lineTo(w, h + botSlide)
                lineTo(w, h * 0.84f + botSlide)
                lineTo(w * 0.72f, h * 0.77f + botSlide)
                lineTo(w * 0.58f, h * 0.82f + botSlide)
                lineTo(w * 0.42f, h * 0.82f + botSlide)
                lineTo(w * 0.28f, h * 0.77f + botSlide)
                lineTo(0f, h * 0.84f + botSlide)
                close()
            }
            drawPath(botPlate, armorDark.copy(alpha = 0.96f))
            drawPath(botPlate, StarkGold.copy(alpha = 0.85f), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))

            // Placas laterais encaixando
            val sideSlide = (1f - lockP) * (w * 0.22f)
            val leftPlate = androidx.compose.ui.graphics.Path().apply {
                moveTo(-sideSlide, h * 0.20f)
                lineTo(w * 0.14f - sideSlide, h * 0.30f)
                lineTo(w * 0.10f - sideSlide, h * 0.70f)
                lineTo(-sideSlide, h * 0.80f)
                close()
            }
            drawPath(leftPlate, armorRed.copy(alpha = 0.75f))
            drawPath(leftPlate, StarkGold.copy(alpha = 0.65f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))

            val rightPlate = androidx.compose.ui.graphics.Path().apply {
                moveTo(w + sideSlide, h * 0.20f)
                lineTo(w * 0.86f + sideSlide, h * 0.30f)
                lineTo(w * 0.90f + sideSlide, h * 0.70f)
                lineTo(w + sideSlide, h * 0.80f)
                close()
            }
            drawPath(rightPlate, armorRed.copy(alpha = 0.75f))
            drawPath(rightPlate, StarkGold.copy(alpha = 0.65f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))

            // Olhos do visor acendendo ao travar
            if (lockP > 0.55f) {
                val eyeA = ((lockP - 0.55f) / 0.45f).coerceIn(0f, 1f) * 0.9f
                val eyeL = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.18f, h * 0.31f)
                    lineTo(w * 0.41f, h * 0.335f)
                    lineTo(w * 0.38f, h * 0.355f)
                    lineTo(w * 0.20f, h * 0.335f)
                    close()
                }
                val eyeR = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.82f, h * 0.31f)
                    lineTo(w * 0.59f, h * 0.335f)
                    lineTo(w * 0.62f, h * 0.355f)
                    lineTo(w * 0.80f, h * 0.335f)
                    close()
                }
                drawPath(eyeL, ArcCyan.copy(alpha = eyeA * 0.45f))
                drawPath(eyeR, ArcCyan.copy(alpha = eyeA * 0.45f))
                drawPath(eyeL, Color.White.copy(alpha = eyeA * 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.8f))
                drawPath(eyeR, Color.White.copy(alpha = eyeA * 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.8f))
            }

            // Aneis de mira HUD girando ao redor do reator
            if (hudP > 0f) {
                val rOuter = (w.coerceAtMost(h) * 0.34f) * (0.6f + 0.4f * hudP)
                val rInner = rOuter * 0.76f
                drawCircle(ArcCyan.copy(alpha = 0.16f * hudP), radius = rOuter, center = androidx.compose.ui.geometry.Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
                androidx.compose.ui.graphics.drawscope.rotate(degrees = hudP * 220f, pivot = androidx.compose.ui.geometry.Offset(cx, cy)) {
                    for (deg in listOf(0f, 90f, 180f, 270f)) {
                        drawArc(
                            color = ArcCyan.copy(alpha = 0.85f * hudP),
                            startAngle = deg,
                            sweepAngle = 52f,
                            useCenter = false,
                            topLeft = androidx.compose.ui.geometry.Offset(cx - rOuter, cy - rOuter),
                            size = androidx.compose.ui.geometry.Size(rOuter * 2f, rOuter * 2f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(3.2f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        )
                    }
                }
                androidx.compose.ui.graphics.drawscope.rotate(degrees = -hudP * 180f, pivot = androidx.compose.ui.geometry.Offset(cx, cy)) {
                    for (deg in listOf(30f, 150f, 270f)) {
                        drawArc(
                            color = StarkGold.copy(alpha = 0.8f * hudP),
                            startAngle = deg,
                            sweepAngle = 68f,
                            useCenter = false,
                            topLeft = androidx.compose.ui.geometry.Offset(cx - rInner, cy - rInner),
                            size = androidx.compose.ui.geometry.Size(rInner * 2f, rInner * 2f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(2.2f)
                        )
                    }
                }
            }

            // Feixe scanner horizontal varrendo o visor
            if (scanY in 0.01f..0.98f) {
                val y = h * (0.22f + scanY * 0.56f)
                drawLine(ArcCyan.copy(alpha = 0.65f), androidx.compose.ui.geometry.Offset(w * 0.12f, y), androidx.compose.ui.geometry.Offset(w * 0.88f, y), 2.5f)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 28.dp)
        ) {
            ArcReactorCore(size = 96.dp, active = p > 0.25f, boost = p > 0.35f)
            Text(
                "J.A.V.I.S. // MARK 10.3",
                color = ArcCyan.copy(alpha = (hudP * 1.4f).coerceIn(0f, 1f)),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.4.sp
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.Start) {
                if (p >= 0.36f) Text("> CAPACETE SELADO... OK", color = StarkGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (p >= 0.50f) Text("> REDE WI-FI / 4G + BUSCA WEB... ATIVA", color = ArcCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (p >= 0.64f) Text("> FIDELIDADE 00_40 [FAIXA]... CONFIRMADA", color = GreenOk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (p >= 0.78f) Text("> VISOR HUD ONLINE — PRONTO, GENERAL.", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text("Toque na tela para entrar", color = TextDim, fontSize = 10.sp)
        }
    }
}
