package com.faixa.javisfull

import kotlin.math.sin
import kotlin.math.PI
import java.util.zip.ZipInputStream
import java.net.Socket
import java.net.InetSocketAddress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import android.provider.OpenableColumns
import android.os.StatFs
import android.os.Environment
import android.os.Build
import android.os.BatteryManager
import android.net.NetworkCapabilities
import android.net.ConnectivityManager
import android.media.AudioTrack
import android.media.AudioManager
import android.media.AudioFormat
import android.graphics.pdf.PdfRenderer
import android.content.IntentFilter
import android.app.ActivityManager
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
    var showUpdaterDialog by remember { mutableStateOf(false) }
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
                    runCatching { loadSmartAttachment(context, uri) }.getOrNull()
                }
                if (loaded != null && (loaded.text.isNotBlank() || loaded.framesB64.isNotEmpty())) {
                    attachedFileName = loaded.name
                    attachedFileText = loaded.text
                    if (loaded.framesB64.isNotEmpty()) {
                        attachedFramesB64 = loaded.framesB64
                        attachedMediaLabel = "📎 ${loaded.name} (${loaded.framesB64.size} pág.)"
                    } else if (attachedFramesB64.isEmpty()) {
                        attachedMediaLabel = "📎 ${loaded.name}"
                    }
                    Toast.makeText(context, "Anexo pronto: ${loaded.name}", Toast.LENGTH_SHORT).show()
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
            // HEADER CIBERNÉTICO MARK 11.1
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
                                Text("MARK 11.1", color = StarkGold, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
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
                    HudChip("🔄", ArcCyan, ArcCyan) { showUpdaterDialog = true }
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
                                        "TERMINAL LIVRE // MARK 11.1",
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
    if (showUpdaterDialog) {
        SelfUpdateDialog("aprigioromulo12-hash/javis_completo", "javis_latest.apk", "app/src/main/java/com/faixa/javisfull/JavisBrain.kt", apiKey) { showUpdaterDialog = false }
    }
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


private data class LoadedAttachment(
    val name: String,
    val text: String,
    val framesB64: List<String> = emptyList()
)

private fun loadSmartAttachment(context: Context, uri: Uri): LoadedAttachment {
    var fname = uri.lastPathSegment?.substringAfterLast('/') ?: "arquivo"
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) fname = c.getString(0) ?: fname
        }
    }
    val lower = fname.lowercase(Locale.ROOT)
    val mime = (context.contentResolver.getType(uri) ?: "").lowercase(Locale.ROOT)

    // 1. Imagem anexada via Files
    if (mime.startsWith("image/") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return LoadedAttachment(fname, "")
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return LoadedAttachment(fname, "")
        val scaled = scaleBitmapForAi(bmp, 1024)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        return LoadedAttachment(fname, "[IMAGEM ANEXADA VIA ARQUIVOS: $fname]", listOf(b64))
    }

    // 2. PDF nativo via PdfRenderer (sem jogar binario na IA)
    if (mime == "application/pdf" || lower.endsWith(".pdf")) {
        val frames = mutableListOf<String>()
        var totalPages = 0
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    totalPages = renderer.pageCount
                    val maxPages = minOf(4, totalPages)
                    for (i in 0 until maxPages) {
                        renderer.openPage(i).use { page ->
                            val pw = (page.width * 2).coerceIn(720, 1400)
                            val ph = (page.height * 2).coerceIn(720, 1900)
                            val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
                            android.graphics.Canvas(bmp).drawColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val scaled = scaleBitmapForAi(bmp, 1280)
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                            frames.add(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
                            if (scaled !== bmp) scaled.recycle()
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        if (frames.isNotEmpty()) {
            return LoadedAttachment(
                fname,
                "[PDF REAL: $fname | $totalPages pagina(s) no documento, ${frames.size} enviada(s) em imagem para leitura fiel]",
                frames
            )
        }
    }

    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return LoadedAttachment(fname, "")
    val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() && bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()

    // 3. Word / Excel / PowerPoint (.docx, .xlsx, .pptx) -> extrai texto real do XML
    if (isZip && (lower.endsWith(".docx") || lower.endsWith(".xlsx") || lower.endsWith(".pptx"))) {
        val sb = StringBuilder()
        runCatching {
            ZipInputStream(bytes.inputStream()).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    val en = e.name.lowercase(Locale.ROOT)
                    if (en.endsWith(".xml") && (en.contains("document") || en.contains("sharedstrings") || en.contains("slide") || en.contains("sheet"))) {
                        val xml = zis.readBytes().toString(Charsets.UTF_8)
                        val clean = xml
                            .replace(Regex("</w:p>|</w:tr>|</si>|</a:p>|<w:br[^>]*/>"), "\n")
                            .replace(Regex("<[^>]+>"), " ")
                            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
                            .replace(Regex("[ \t]+"), " ")
                            .replace(Regex("\n\\s*\n+"), "\n")
                            .trim()
                        if (clean.isNotBlank()) {
                            sb.append(clean).append("\n")
                        }
                    }
                    zis.closeEntry()
                    e = zis.nextEntry
                }
            }
        }
        val outTxt = sb.toString().trim().take(18000)
        if (outTxt.isNotBlank()) return LoadedAttachment(fname, "[DOCUMENTO OFFICE: $fname]\n$outTxt")
    }

    // 4. APK / ZIP / JAR -> lista entradas reais sem vazar bytes binarios
    if (isZip || lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".jar")) {
        val entries = mutableListOf<String>()
        var total = 0
        runCatching {
            ZipInputStream(bytes.inputStream()).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    total++
                    if (entries.size < 45) entries.add(" - ${e.name} (${e.size.coerceAtLeast(0L) / 1024L} KB)")
                    zis.closeEntry()
                    e = zis.nextEntry
                }
            }
        }
        val resumo = buildString {
            append("[PACOTE BINARIO COMPACTADO: ").append(fname).append(" | ").append(bytes.size / 1024).append(" KB]\n")
            append("AVISO: Este e um pacote binario ZIP/APK compilado (nao e codigo-fonte legivel). ")
            append("Relate APENAS as entradas reais listadas abaixo e NUNCA invente erros de compilacao ou dados ocultos.\n")
            append("Total de entradas: ").append(total).append("\n")
            entries.forEach { append(it).append("\n") }
        }.trim()
        return LoadedAttachment(fname, resumo)
    }

    // 5. Outros binarios nao-texto
    val sample = bytes.take(1500)
    val ctrlCount = sample.count { b -> val v = b.toInt() and 0xFF; v < 9 || (v in 14..31) }
    if (sample.isNotEmpty() && ctrlCount > sample.size / 8) {
        return LoadedAttachment(fname, "[ARQUIVO BINARIO: $fname | ${bytes.size / 1024} KB] (Formato binario nao-texto; nao invente conteudo.)")
    }

    // 6. Texto / Codigo fonte legivel
    var txt = bytes.toString(Charsets.UTF_8).replace("\u0000", "")
    if (txt.count { it == '\uFFFD' } > (txt.length / 25).coerceAtLeast(2)) {
        txt = String(bytes, Charsets.ISO_8859_1).replace("\u0000", "")
    }
    return LoadedAttachment(fname, txt.take(18000))
}

private fun playHudTone(freqStart: Double, freqEnd: Double, durationMs: Int, gain: Double = 0.14) {
    Thread {
        runCatching {
            val sr = 22050
            val count = (sr * durationMs / 1000).coerceAtLeast(100)
            val buf = ShortArray(count)
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / count
                val env = when {
                    t < 0.12 -> t / 0.12
                    t > 0.72 -> (1.0 - t) / 0.28
                    else -> 1.0
                }
                val freq = freqStart + (freqEnd - freqStart) * t
                phase += 2.0 * PI * freq / sr
                buf[i] = (sin(phase) * env * gain * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            @Suppress("DEPRECATION")
            val track = AudioTrack(
                AudioManager.STREAM_MUSIC,
                sr,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                buf.size * 2,
                AudioTrack.MODE_STATIC
            )
            track.write(buf, 0, buf.size)
            track.play()
            Thread.sleep((durationMs + 45).toLong())
            runCatching { track.stop() }
            track.release()
        }
    }.start()
}

@Composable
private fun IronManHudFrame(active: Boolean, busy: Boolean) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val pad = 10f
        val arm = 30f
        val goldA = if (busy) 0.34f else if (active) 0.18f else 0.10f
        val cyanA = if (busy) 0.24f else 0.10f
        val goldCol = Color(0xFFFFA826).copy(alpha = goldA)
        val cyanCol = Color(0xFF45C4FF).copy(alpha = cyanA)

        drawLine(goldCol, Offset(pad, pad), Offset(pad + arm, pad), 2.5f)
        drawLine(goldCol, Offset(pad, pad), Offset(pad, pad + arm), 2.5f)
        drawLine(goldCol, Offset(w - pad, pad), Offset(w - pad - arm, pad), 2.5f)
        drawLine(goldCol, Offset(w - pad, pad), Offset(w - pad, pad + arm), 2.5f)
        drawLine(goldCol, Offset(pad, h - pad), Offset(pad + arm, h - pad), 2.5f)
        drawLine(goldCol, Offset(pad, h - pad), Offset(pad, h - pad - arm), 2.5f)
        drawLine(goldCol, Offset(w - pad, h - pad), Offset(w - pad - arm, h - pad), 2.5f)
        drawLine(goldCol, Offset(w - pad, h - pad), Offset(w - pad, h - pad - arm), 2.5f)

        drawLine(cyanCol, Offset(w * 0.24f, pad), Offset(w * 0.76f, pad), 1.3f)
        drawLine(cyanCol, Offset(w * 0.24f, h - pad), Offset(w * 0.76f, h - pad), 1.3f)
    }
}

@Composable
private fun IronManHelmetBoot(onSkip: () -> Unit) {
    val context = LocalContext.current
    var progress by remember { mutableStateOf(0f) }
    var visorLock by remember { mutableStateOf(0f) }
    var leftChars by remember { mutableStateOf(0) }
    var rightChars by remember { mutableStateOf(0) }
    var alive by remember { mutableStateOf(true) }
    var leftText by remember { mutableStateOf("DEV // CARREGANDO...\nSYS // LENDO HARDWARE...") }
    var rightText by remember { mutableStateOf("CLK // SINCRONIZANDO...\nNET // TESTANDO REDE...") }

    DisposableEffect(Unit) {
        onDispose { alive = false }
    }

    LaunchedEffect(Unit) {
        val snap = withContext(Dispatchers.IO) {
            val model = "${Build.MANUFACTURER.uppercase(Locale.ROOT)} ${Build.MODEL}"
            val osVer = "ANDROID ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
            val batIntent = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
            val lvl = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scl = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val batPct = if (lvl >= 0 && scl > 0) (lvl * 100 / scl) else 0
            val plugged = (batIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
            val tempC = (batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0f
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            if (am != null) am.getMemoryInfo(mi)
            val ramFree = mi.availMem / (1024L * 1024L)
            val ramTotal = mi.totalMem / (1024L * 1024L)
            val st = StatFs(Environment.getDataDirectory().path)
            val diskFree = (st.availableBlocksLong * st.blockSizeLong) / (1024L * 1024L * 1024L)
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            val netLabel = when {
                caps == null -> "OFFLINE"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WI-FI ATIVO"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "REDE MOVEL"
                else -> "CONECTADO"
            }
            val nowStr = SimpleDateFormat("dd/MM/yy HH:mm:ss", Locale("pt", "BR")).format(Date())
            val t0 = System.currentTimeMillis()
            val apiOk = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress("generativelanguage.googleapis.com", 443), 900)
                }
                true
            }.getOrDefault(false)
            val pingMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            val keyOk = runCatching { JavisStorage.getKey(context).isNotBlank() }.getOrDefault(false)
            val memN = runCatching { JavisStorage.loadMemories(context).size }.getOrDefault(0)
            val lTxt = listOf(
                "DEV // $model",
                "SYS // $osVer",
                "BAT // $batPct% (${tempC}C)${if (plugged) " +CHG" else ""}",
                "RAM // ${ramFree}MB / ${ramTotal}MB",
                "DSK // ${diskFree}GB LIVRES"
            ).joinToString("\n")
            val rTxt = listOf(
                "CLK // $nowStr",
                "NET // $netLabel",
                "API // ${if (apiOk) "443 OK (${pingMs}ms)" else "443 OFFLINE"}",
                "KEY // ${if (keyOk) "GEMINI ATIVA" else "SEM CHAVE"}",
                "MEM // 00_40 ($memN REG)",
                "HUD // MOTOR REAL ONLINE"
            ).joinToString("\n")
            lTxt to rTxt
        }
        leftText = snap.first
        rightText = snap.second

        playHudTone(115.0, 48.0, 250, 0.22)
        var lastTick = 0L
        var blueChime = false
        var goldChime = false
        val totalMs = 4500
        val stepMs = 40L
        val steps = (totalMs / stepMs).toInt()
        for (i in 0..steps) {
            if (!alive) break
            val p = i.toFloat() / steps.toFloat()
            progress = p
            visorLock = (p / 0.22f).coerceIn(0f, 1f)
            if (p >= 0.34f && !blueChime) {
                blueChime = true
                playHudTone(460.0, 920.0, 170, 0.15)
            }
            if (p >= 0.68f && !goldChime) {
                goldChime = true
                playHudTone(580.0, 1180.0, 240, 0.18)
            }
            val lp = ((p - 0.08f) / 0.45f).coerceIn(0f, 1f)
            val rp = ((p - 0.24f) / 0.56f).coerceIn(0f, 1f)
            val newL = (leftText.length * lp).toInt()
            val newR = (rightText.length * rp).toInt()
            if (newL != leftChars || newR != rightChars) {
                leftChars = newL
                rightChars = newR
                val now = System.currentTimeMillis()
                if (now - lastTick >= 65L) {
                    lastTick = now
                    playHudTone(1720.0, 2120.0, 15, 0.08)
                }
            }
            delay(stepMs)
        }
        if (alive) {
            onSkip()
        }
    }

    val crimson = Color(0xFFFF2A5F)
    val violetBlue = Color(0xFF6B8CFF)
    val starkGold = Color(0xFFFFA826)
    val hudColor = if (progress < 0.34f) {
        lerp(crimson, violetBlue, (progress / 0.34f).coerceIn(0f, 1f))
    } else {
        lerp(violetBlue, starkGold, ((progress - 0.34f) / 0.46f).coerceIn(0f, 1f))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF030508))
            .clickable {
                alive = false
                onSkip()
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f

            val gridAlpha = 0.08f + 0.08f * visorLock
            for (k in 1..8) {
                val y = h * (k / 9f)
                drawLine(hudColor.copy(alpha = gridAlpha * 0.6f), Offset(w * 0.06f, y), Offset(w * 0.94f, y), 1f)
            }
            for (k in 1..6) {
                val x = w * (k / 7f)
                drawLine(hudColor.copy(alpha = gridAlpha * 0.45f), Offset(x, h * 0.14f), Offset(x, h * 0.86f), 1f)
            }

            val plateDepth = h * 0.14f * visorLock
            val topPath = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, plateDepth * 0.72f)
                quadraticBezierTo(cx, plateDepth * 1.25f, 0f, plateDepth * 0.72f)
                close()
            }
            drawPath(topPath, Color(0xFF0A0D14))
            drawPath(topPath, hudColor.copy(alpha = 0.65f), style = Stroke(2.4f))

            val botPath = Path().apply {
                moveTo(0f, h)
                lineTo(w, h)
                lineTo(w, h - plateDepth * 0.72f)
                quadraticBezierTo(cx, h - plateDepth * 1.25f, 0f, h - plateDepth * 0.72f)
                close()
            }
            drawPath(botPath, Color(0xFF0A0D14))
            drawPath(botPath, hudColor.copy(alpha = 0.65f), style = Stroke(2.4f))

            val bx1 = w * 0.09f
            val bx2 = w * 0.91f
            val by1 = h * 0.21f
            val by2 = h * 0.79f
            val arm = w.coerceAtMost(h) * 0.085f * (0.4f + 0.6f * visorLock)
            val bStroke = 4.2f
            val bCol = hudColor.copy(alpha = 0.92f * visorLock)
            drawLine(bCol, Offset(bx1, by1), Offset(bx1 + arm, by1), bStroke, StrokeCap.Round)
            drawLine(bCol, Offset(bx1, by1), Offset(bx1, by1 + arm), bStroke, StrokeCap.Round)
            drawLine(bCol, Offset(bx2, by1), Offset(bx2 - arm, by1), bStroke, StrokeCap.Round)
            drawLine(bCol, Offset(bx2, by1), Offset(bx2, by1 + arm), bStroke, StrokeCap.Round)
            drawLine(bCol, Offset(bx1, by2), Offset(bx1 + arm, by2), bStroke, StrokeCap.Round)
            drawLine(bCol, Offset(bx1, by2), Offset(bx1, by2 - arm), bStroke, StrokeCap.Round)
            drawLine(bCol, Offset(bx2, by2), Offset(bx2 - arm, by2), bStroke, StrokeCap.Round)
            drawLine(bCol, Offset(bx2, by2), Offset(bx2, by2 - arm), bStroke, StrokeCap.Round)

            val chX = w * 0.22f
            val chS = 16f * visorLock
            drawLine(bCol, Offset(cx - chX + chS, cy - chS), Offset(cx - chX, cy), 3f, StrokeCap.Round)
            drawLine(bCol, Offset(cx - chX, cy), Offset(cx - chX + chS, cy + chS), 3f, StrokeCap.Round)
            drawLine(bCol, Offset(cx + chX - chS, cy - chS), Offset(cx + chX, cy), 3f, StrokeCap.Round)
            drawLine(bCol, Offset(cx + chX, cy), Offset(cx + chX - chS, cy + chS), 3f, StrokeCap.Round)

            val coreR = (w.coerceAtMost(h) * 0.14f).coerceAtLeast(16f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.95f), hudColor.copy(alpha = 0.72f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = coreR
                ),
                radius = coreR,
                center = Offset(cx, cy)
            )
            val rOuter = w.coerceAtMost(h) * 0.25f * (0.65f + 0.35f * visorLock)
            val rInner = rOuter * 0.72f
            rotate(degrees = progress * 380f, pivot = Offset(cx, cy)) {
                for (deg in listOf(0f, 90f, 180f, 270f)) {
                    drawArc(
                        color = hudColor.copy(alpha = 0.88f),
                        startAngle = deg,
                        sweepAngle = 54f,
                        useCenter = false,
                        topLeft = Offset(cx - rOuter, cy - rOuter),
                        size = Size(rOuter * 2f, rOuter * 2f),
                        style = Stroke(3.6f, cap = StrokeCap.Round)
                    )
                }
            }
            rotate(degrees = -progress * 290f, pivot = Offset(cx, cy)) {
                for (deg in listOf(30f, 150f, 270f)) {
                    drawArc(
                        color = Color.White.copy(alpha = 0.75f),
                        startAngle = deg,
                        sweepAngle = 68f,
                        useCenter = false,
                        topLeft = Offset(cx - rInner, cy - rInner),
                        size = Size(rInner * 2f, rInner * 2f),
                        style = Stroke(2.4f, cap = StrokeCap.Round)
                    )
                }
            }

            val scanY = h * 0.18f + (h * 0.64f) * ((progress * 2.2f) % 1f)
            drawLine(hudColor.copy(alpha = 0.32f), Offset(w * 0.08f, scanY), Offset(w * 0.92f, scanY), 2f)
        }

        Text(
            text = leftText.take(leftChars) + if (leftChars < leftText.length) "_" else "",
            color = hudColor.copy(alpha = 0.92f),
            fontSize = 10.sp,
            lineHeight = 14.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 18.dp, top = 74.dp)
        )

        Text(
            text = rightText.take(rightChars) + if (rightChars < rightText.length) "_" else "",
            color = hudColor.copy(alpha = 0.92f),
            fontSize = 10.sp,
            lineHeight = 14.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 18.dp, bottom = 74.dp)
        )

        Text(
            text = "J.A.V.I.S. // VISOR REAL ${(progress * 100).toInt()}%",
            color = hudColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 26.dp)
        )

        Text(
            text = "TOQUE PARA PULAR >>",
            color = hudColor.copy(alpha = 0.72f),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 8.dp)
        )
    }
}
