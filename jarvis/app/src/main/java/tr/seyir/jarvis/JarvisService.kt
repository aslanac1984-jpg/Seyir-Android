package tr.seyir.jarvis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.util.Locale

/**
 * Jarvis'in beyni: yapay zekâ modeli, ses tanıma, seslendirme, komutlar ve "Hey Jarvis".
 * Ekran kapalıyken, Seyir araç ekranındayken de çalışır.
 */
class JarvisService : Service() {

    /** Ekrana (MainActivity) olayları bildirir. */
    interface Ui {
        fun onMessage(text: String, user: Boolean) {}
        fun onPartial(text: String) {}
        fun onStatus(text: String) {}
        fun onListening(on: Boolean) {}
        fun onLevel(rms: Float) {}
    }

    inner class LocalBinder : Binder() {
        val service get() = this@JarvisService
    }

    companion object {
        const val ACTION_LISTEN = "tr.seyir.jarvis.action.LISTEN"
        const val ACTION_STOP = "tr.seyir.jarvis.action.STOP"
        const val ACTION_START = "tr.seyir.jarvis.action.START"
        private const val CHANNEL = "jarvis"
        private const val NOTIF_ID = 42

        @Volatile
        var running = false

        fun start(ctx: Context, action: String = ACTION_START) {
            val i = Intent(ctx, JarvisService::class.java).setAction(action)
            ContextCompat.startForegroundService(ctx, i)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val binder = LocalBinder()
    var ui: Ui? = null

    lateinit var prefs: android.content.SharedPreferences
    private var engine: InferenceEngine? = null
    private var loadedModel: String? = null
    var modelReady = false
        private set
    var status = "Hazırlanıyor…"
        private set
    var busy = false
        private set
    private var genJob: Job? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    var listening = false
        private set
    /** Sesli sohbet sürüyor mu (cevaptan sonra yeniden dinlenir). */
    private var conversation = false
    private var focusReq: AudioFocusRequest? = null
    private lateinit var audio: AudioManager

    private lateinit var commands: Commands
    private var wake: WakeWord? = null

    // ---------------------------------------------------------------- yaşam döngüsü

    override fun onCreate() {
        super.onCreate()
        running = true
        prefs = getSharedPreferences("jarvis", Context.MODE_PRIVATE)
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        commands = Commands(this)
        goForeground()
        initTts()
        scope.launch {
            try {
                val e = withContext(Dispatchers.Default) { AiChat.getInferenceEngine(applicationContext) }
                engine = e
                e.state.first { it is InferenceEngine.State.Initialized || it is InferenceEngine.State.Error }
                loadSelectedModel()
            } catch (t: Throwable) {
                setStatus("Yapay zekâ motoru başlatılamadı: ${t.message}")
            }
        }
        updateWake()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        when (intent?.action) {
            ACTION_LISTEN -> startConversation()
            ACTION_STOP -> {
                endConversation()
                if (!prefs.getBoolean("background", true)) stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        running = false
        wake?.release()
        genJob?.cancel()
        recognizer?.destroy()
        tts?.shutdown()
        abandonFocus()
        scope.cancel()
        try {
            engine?.cleanUp()
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    private fun goForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Jarvis", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val listen = PendingIntent.getService(
            this, 1, Intent(this, JarvisService::class.java).setAction(ACTION_LISTEN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, JarvisService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = if (prefs.getBoolean("wake", false) && wake?.active == true)
            "\"Hey Jarvis\" deyin ya da Konuş'a dokunun" else "Konuşmak için dokunun"
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_jarvis)
            .setContentTitle("Jarvis hazır")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Konuş", listen)
            .addAction(0, "Durdur", stop)
            .build()
        val mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        val type = if (mic) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        else ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, n, type)
        } catch (_: Throwable) {
            try {
                ServiceCompat.startForeground(this, NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } catch (_: Throwable) {
            }
        }
    }

    fun setStatus(s: String) {
        status = s
        ui?.onStatus(s)
    }

    // ---------------------------------------------------------------- model

    fun modelsDir() = File(getExternalFilesDir(null), "models").apply { mkdirs() }

    fun loadSelectedModel() {
        val key = prefs.getString("model", null) ?: run { setStatus("Model seçin"); return }
        val m = Models.byKey(key) ?: return
        val f = File(modelsDir(), m.fileName)
        if (!f.exists()) {
            setStatus("Model indirilmedi"); return
        }
        loadModel(f.path, m.title)
    }

    private fun loadModel(path: String, title: String) {
        val e = engine ?: return
        modelReady = false
        setStatus("Model yükleniyor: $title…")
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (e.state.value !is InferenceEngine.State.Initialized) e.cleanUp()
                    e.loadModel(path)
                    e.setSystemPrompt(systemPrompt())
                }
                loadedModel = path
                modelReady = true
                setStatus("Hazır · $title · internetsiz")
                pendingQuestion?.let { (q, v) ->
                    pendingQuestion = null
                    answer(q, v)
                }
            } catch (t: Throwable) {
                setStatus("Model yüklenemedi")
                post("Model açılamadı (${t.message ?: t.javaClass.simpleName}). Ayarlardan daha küçük bir model deneyin.")
            }
        }
    }

    /** Yeni sohbet: modelin kısa süreli hafızasını sıfırlar, notları yeniden okur. */
    fun resetChat() {
        genJob?.cancel()
        busy = false
        loadSelectedModel()
    }

    private fun systemPrompt(): String {
        val sb = StringBuilder()
        sb.append("Sen Jarvis'sin: kullanıcının Türkçe konuşan kişisel sesli asistanı. ")
        sb.append("Telefonda internetsiz çalışıyorsun. Her zaman doğru ve akıcı Türkçe ile cevap ver. ")
        sb.append("Kullanıcı genelde araç kullanırken seni dinliyor: cevapların kısa olsun, en fazla iki cümle. ")
        sb.append("Liste, başlık, emoji ya da işaret kullanma. Emin olmadığın bir şeyi uydurma, bilmiyorum de. ")
        sb.append("Güncel haberleri, hava durumunu ve trafiği bilemezsin.")
        val notes = notes()
        if (notes.isNotEmpty()) {
            sb.append(" Kullanıcının hatırlamanı istediği bilgiler: ")
            sb.append(notes.joinToString("; "))
            sb.append(".")
        }
        return sb.toString()
    }

    // ---------------------------------------------------------------- sohbet

    /** Ekrana ve sohbet geçmişine Jarvis'in cevabını yazar. */
    fun post(text: String) {
        saveMsg(text, false)
        ui?.onMessage(text, false)
    }

    /** Kullanıcının söylediği ya da yazdığı bir şeyi işler. */
    fun ask(text: String, byVoice: Boolean) {
        if (busy) return
        if (!byVoice) conversation = false
        saveMsg(text, true)
        ui?.onMessage(text, true)

        val r = commands.handle(text)
        commands.takePending()?.let { afterAction = it }
        if (r != null) {
            if (r.reply.isNotEmpty()) {
                post(r.reply)
                speak(r.reply, keepListening = r.keepListening)
            } else if (!r.keepListening) endConversation()
            if (r.endConversation) conversation = false
            return
        }

        val e = engine
        if (!modelReady || e == null) {
            if (status.startsWith("Model yükleniyor") || status.startsWith("Hazırlanıyor") ||
                status.startsWith("Fotoğrafa")
            ) {
                // Beklet ama soruyu kaybetme: model hazır olunca kendiliğinden cevaplanır
                pendingQuestion = text to byVoice
                post("Bir saniye, hazırlanıyorum; hazır olunca hemen cevaplayacağım.")
                return
            }
            val msg = "Yapay zekâ modeli hazır değil. Ayarlar → Model'den bir model seçin. Komutları yine de kullanabilirsiniz."
            post(msg)
            speak(msg)
            return
        }

        answer(text, byVoice)
    }

    private var pendingQuestion: Pair<String, Boolean>? = null

    /** Soruyu modele sorar (komut değilse). */
    private fun answer(text: String, @Suppress("UNUSED_PARAMETER") byVoice: Boolean) {
        val e = engine ?: return
        if (busy) return
        busy = true
        setStatus("Düşünüyor…")
        val raw = StringBuilder()
        // Cevap yazılırken her cümle biter bitmez okunur (yazının bitmesini beklemeden)
        val stream = prefs.getBoolean("speak", true) && ttsReady
        var spoken = 0
        var parts = 0
        fun speakReady(c: String) {
            if (!stream || spoken >= c.length) return
            val rest = c.substring(spoken)
            val m = Regex("[.!?…:;](\\s|$)|\n").findAll(rest).lastOrNull() ?: return
            val end = m.range.last + 1
            if (m.groupValues[1].isEmpty() && m.value != "\n") return // nokta en sonda: cümle bitti mi henüz belli değil
            val chunk = rest.substring(0, end).trim()
            spoken += end
            if (chunk.isNotEmpty()) {
                sayPart(chunk, first = parts == 0)
                parts++
            }
        }
        genJob = scope.launch {
            try {
                e.sendUserPrompt(text, 256).collect { token ->
                    raw.append(token)
                    val c = clean(raw.toString())
                    ui?.onPartial(c)
                    speakReady(c)
                }
            } catch (t: Throwable) {
                if (raw.isEmpty()) raw.append("Bir hata oldu: ${t.message}")
            }
            busy = false
            val answer = clean(raw.toString()).ifEmpty { "Bunu cevaplayamadım." }
            post(answer)
            setStatus("Hazır · internetsiz")
            if (!stream || parts == 0) {
                speak(answer)
                return@launch
            }
            // kalan son parça (ya da yalnızca bitiş işareti) — bitince dinlemeye / kapanışa geçilir
            val rest = if (spoken < answer.length) answer.substring(spoken).trim() else ""
            val id = "keep"
            if (rest.isNotEmpty()) tts?.speak(rest, TextToSpeech.QUEUE_ADD, speakParams(), id)
            else tts?.playSilentUtterance(1, TextToSpeech.QUEUE_ADD, id)
        }
    }

    private fun speakParams() = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f) }

    /** Cevabın bir cümlesini sıraya ekler; ilk cümle sesi açar ve önceki konuşmayı keser. */
    private fun sayPart(text: String, first: Boolean) {
        if (first) {
            requestFocus()
            try {
                tts?.setAudioAttributes(speechAttrs())
            } catch (_: Throwable) {
            }
        }
        tts?.speak(text, if (first) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, speakParams(), "part")
    }

    /**
     * Fotoğraf hakkında soru: sohbet modeli kapatılır, model + görme dosyası ile cevap üretilir,
     * sonra sohbet modeli yeniden açılır (telefonun belleği iki modele birden yetmeyebilir).
     */
    fun askImage(imagePath: String, question: String) {
        if (busy) return
        val m = Models.byKey(prefs.getString("model", null))
        val model = m?.let { File(modelsDir(), it.fileName) }
        val mm = m?.let { File(modelsDir(), it.mmprojName) }
        if (m == null || model == null || mm == null || !model.exists() || !mm.exists()) {
            post("Fotoğraf için model ya da görme dosyası eksik.")
            return
        }
        conversation = false
        saveMsg("[Fotoğraf] $question", true)
        busy = true
        modelReady = false
        setStatus("Fotoğrafa bakıyor… (biraz sürebilir)")
        val sys = "Sen Jarvis'sin, Türkçe konuşan bir asistansın. Fotoğrafı dikkatle incele ve soruyu " +
                "doğru, akıcı Türkçe ile en fazla dört cümlede cevapla. Fotoğrafta yazı varsa olduğu gibi oku."
        genJob = scope.launch {
            val ans = withContext(Dispatchers.IO) {
                try {
                    engine?.cleanUp()
                } catch (_: Throwable) {
                }
                try {
                    String(Vision.describe(model.path, mm.path, imagePath, sys, question, 320), Charsets.UTF_8)
                } catch (t: Throwable) {
                    "!HATA: ${t.message ?: t.javaClass.simpleName}"
                }
            }
            busy = false
            val text = if (ans.startsWith("!HATA")) "Fotoğrafı inceleyemedim: ${ans.removePrefix("!HATA: ")}."
            else clean(ans).ifEmpty { "Fotoğrafta bir şey çıkaramadım." }
            post(text)
            speak(text, keepListening = false)
            loadSelectedModel()
        }
    }

    /** Düşünme bölümlerini ve özel etiketleri gizler. */
    fun clean(s: String): String {
        var t = s.replace(Regex("(?s)<think>.*?</think>"), "")
        val open = t.indexOf("<think>")
        if (open >= 0) t = t.substring(0, open)
        t = t.replace(Regex("<\\|[^|]*\\|>"), "").replace("</think>", "")
        t = t.replace(Regex("[*#`_]+"), "")
        return t.trim()
    }

    // ---------------------------------------------------------------- hafıza

    fun notes(): List<String> {
        val a = JSONArray(prefs.getString("notes", "[]"))
        return (0 until a.length()).map { a.getString(it) }
    }

    fun saveNotes(list: List<String>) {
        prefs.edit().putString("notes", JSONArray(list).toString()).apply()
    }

    private fun saveMsg(text: String, user: Boolean) {
        val h = JSONArray(prefs.getString("history", "[]"))
        h.put(org.json.JSONObject().put("u", user).put("t", text))
        while (h.length() > 60) h.remove(0)
        prefs.edit().putString("history", h.toString()).apply()
    }

    // ---------------------------------------------------------------- ses: konuşma

    /** Konuşma motorunun durumu (ayarlarda gösterilir). */
    var ttsInfo = "Hazırlanıyor…"
        private set
    private var ttsWarned = false

    /**
     * Konuşma motorunu başlatır. Önce Google'ın sesini, olmazsa telefondaki diğer motorları dener;
     * Türkçe konuşabilen ilk motoru kullanır (Samsung'un kendi motorunda çoğu zaman Türkçe yoktur).
     */
    private fun initTts() {
        val order = mutableListOf<String?>()
        try {
            val probe = TextToSpeech(this) { }
            val engines = probe.engines.map { it.name }
            probe.shutdown()
            if ("com.google.android.tts" in engines) order.add("com.google.android.tts")
            engines.filter { it != "com.google.android.tts" }.forEach { order.add(it) }
        } catch (_: Throwable) {
        }
        if (order.isEmpty()) order.add(null)
        tryEngine(order, 0)
    }

    private fun tryEngine(order: List<String?>, i: Int) {
        if (i >= order.size) {
            ttsReady = false
            ttsInfo = "Türkçe ses yok"
            if (!ttsWarned) {
                ttsWarned = true
                post("Telefonda Türkçe konuşma sesi bulunamadı, bu yüzden sesli cevap veremiyorum. " +
                        "Ayarlar → Türkçe sesler'den \"Google Konuşma Hizmetleri\"ni seçip Türkçe sesi indirin, " +
                        "sonra Jarvis'i kapatıp açın.")
            }
            return
        }
        var t: TextToSpeech? = null
        val listener = TextToSpeech.OnInitListener { st -> scope.launch { onEngineInit(t, st, order, i) } }
        t = if (order[i] == null) TextToSpeech(this, listener) else TextToSpeech(this, listener, order[i])
    }

    private fun onEngineInit(t: TextToSpeech?, st: Int, order: List<String?>, i: Int) {
            val e = t ?: run { tryEngine(order, i + 1); return }
            val r = if (st == TextToSpeech.SUCCESS) e.setLanguage(Locale("tr", "TR")) else TextToSpeech.LANG_NOT_SUPPORTED
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                try { e.shutdown() } catch (_: Throwable) {}
                tryEngine(order, i + 1)
                return
            }
            tts = e
            ttsReady = true
            try {
                e.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
            } catch (_: Throwable) {
            }
            ttsInfo = if (order[i] == "com.google.android.tts") "Google" else (order[i] ?: "Telefon")
            applyVoice()
            e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {
                    scope.launch { started = true }
                }

                override fun onDone(id: String?) {
                    if (id == "test" || id == "beep" || id == "part") return
                    scope.launch { afterSpeech(id == "keep") }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    scope.launch { speechFailed(id, "hata") }
                }

                override fun onError(id: String?, code: Int) {
                    scope.launch { speechFailed(id, "hata kodu $code") }
                }
            })
    }

    /**
     * Ayarlardaki "Kadın / Erkek" ses seçimi. Telefondaki Türkçe seslerden uygun olanı seçer;
     * o cinsiyette ses yüklü değilse aynı sesi daha kalın / ince tonda okutur.
     */
    fun applyVoice() {
        val t = tts ?: return
        val male = prefs.getString("voice", "female") == "male"
        val voices = try {
            t.voices?.filter {
                it.locale.language == "tr" && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            } ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
        val local = voices.filter { !it.isNetworkConnectionRequired }
        val pool = if (local.isNotEmpty()) local else voices
        val pick = if (plainVoice) null else pool.filter { voiceIsMale(it.name) == male }
            .sortedBy { it.name }
            .firstOrNull()
        try {
            if ((pick != null) && (t.setVoice(pick) == TextToSpeech.SUCCESS)) {
                t.setPitch(1.0f)
            } else {
                t.setLanguage(Locale("tr", "TR"))
                t.setPitch(if (male) 0.72f else 1.12f)
            }
        } catch (_: Throwable) {
            t.setPitch(if (male) 0.72f else 1.12f)
        }
    }

    /** Ses adından cinsiyet tahmini (Google: mfm/tmc erkek; cfs/efu/ama kadın). */
    private fun voiceIsMale(name: String): Boolean? {
        val n = name.lowercase(Locale.ROOT)
        if (n.contains("female") || n.contains("kadin")) return false
        if (n.contains("male") || n.contains("erkek")) return true
        if (n.contains("-mfm") || n.contains("-tmc")) return true
        if (n.contains("-cfs") || n.contains("-efu") || n.contains("-ama")) return false
        return null
    }

    /** Seçilen sesi denemek için kısa bir cümle okur. */
    fun testVoice(): Boolean {
        plainVoice = false
        ttsWarned = false
        applyVoice()
        if (!ttsReady) return false
        speakTry = 0
        say("Merhaba, ben Jarvis. Bu sesle konuşacağım.", "test")
        return true
    }

    private var started = false
    private var plainVoice = false
    private var lastText: String? = null
    private var lastId: String? = null
    private var speakTry = 0
    private var soundWarned = false
    private var sayToken = 0

    fun speak(text: String, keepListening: Boolean = true) {
        if (!prefs.getBoolean("speak", true) || !ttsReady) {
            afterSpeech(keepListening)
            return
        }
        speakTry = 0
        say(text, if (keepListening) "keep" else "end")
    }

    private fun say(text: String, id: String) {
        requestFocus()
        try {
            tts?.setAudioAttributes(speechAttrs())
        } catch (_: Throwable) {
        }
        if (!inCar() && audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 && !soundWarned) {
            soundWarned = true
            post("Telefonun medya sesi kısık. Ses tuşuyla açın; Jarvis medya sesinden konuşur.")
        }
        lastText = text
        lastId = id
        started = false
        val p = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f) }
        val r = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, p, id) ?: TextToSpeech.ERROR
        if (r != TextToSpeech.SUCCESS) {
            speechFailed(id, "konuşma başlatılamadı")
            return
        }
        val token = ++sayToken
        scope.launch {
            kotlinx.coroutines.delay(5000)
            if (!started && token == sayToken && tts?.isSpeaking != true)
                speechFailed(id, "ses başlamadı")
        }
    }

    /** Ses çıkmadıysa bir kez telefonun varsayılan Türkçe sesiyle yeniden dener, olmazsa nedenini yazar. */
    private fun speechFailed(id: String?, why: String) {
        if (id == "beep" || id == "part") return
        val text = lastText
        if (speakTry == 0 && text != null && id != null) {
            speakTry = 1
            plainVoice = true
            try {
                tts?.setLanguage(Locale("tr", "TR"))
                tts?.setPitch(1f)
            } catch (_: Throwable) {
            }
            say(text, id)
            return
        }
        if (!ttsWarned) {
            ttsWarned = true
            post("Sesli cevap verilemedi ($why, motor: $ttsInfo). Ayarlar → Türkçe sesler'den " +
                    "\"Google Konuşma Hizmetleri\"ni tercih edilen motor yapın ve Türkçe ses verisini indirin.")
        }
        if (id != "test") afterSpeech(id == "keep")
    }

    private fun afterSpeech(keepListening: Boolean) {
        if (conversation && keepListening) startListening()
        else endConversation()
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    // ---------------------------------------------------------------- ses: dinleme

    /** Mikrofon düğmesi, "Hey Jarvis", bildirim ya da Seyir'den gelen konuşma isteği. */
    fun startConversation() {
        tts?.stop()
        conversation = true
        wake?.pause()
        requestFocus()
        try {
            if (!inCar()) ToneGenerator(AudioManager.STREAM_MUSIC, 60).startTone(ToneGenerator.TONE_PROP_BEEP, 120)
            else say("Efendim", "beep")
        } catch (_: Throwable) {
        }
        val wait = if (inCar()) 1200L else 250L
        scope.launch {
            kotlinx.coroutines.delay(wait)
            startListening()
        }
    }

    /** Jarvis sustuktan sonra yapılacak Seyir komutu. */
    private var afterAction: (() -> Unit)? = null

    fun endConversation() {
        conversation = false
        if (listening) recognizer?.cancel()
        listening = false
        ui?.onListening(false)
        abandonFocus()
        afterAction?.let { a ->
            afterAction = null
            scope.launch {
                kotlinx.coroutines.delay(if (inCar()) 700L else 200L)
                a()
            }
        }
        if (modelReady && !busy) setStatus("Hazır · internetsiz")
        wake?.resume()
    }

    fun toggleConversation() {
        if (listening || conversation) {
            stopSpeaking()
            endConversation()
        } else startConversation()
    }

    private fun startListening() {
        if (listening || busy) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            post("Mikrofon izni yok. Jarvis'i açıp izin verin.")
            endConversation()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            post("Telefonda ses tanıma bulunamadı. Google uygulamasının yüklü olması gerekiyor.")
            endConversation()
            return
        }
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) {
                listening = true
                ui?.onListening(true)
                setStatus("Dinliyorum…")
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rms: Float) {
                ui?.onLevel(rms)
            }

            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                listening = false
                ui?.onListening(false)
                endConversation()
            }

            override fun onResults(results: Bundle?) {
                listening = false
                ui?.onListening(false)
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                ui?.onPartial("")
                if (text.isNullOrBlank()) endConversation() else ask(text, true)
            }

            override fun onPartialResults(p: Bundle?) {
                val text = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) ui?.onPartial(text)
            }

            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, prefs.getBoolean("offline_stt", false))
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        try {
            r.startListening(i)
        } catch (t: Throwable) {
            endConversation()
        }
    }

    // Diğer sesleri (radyo, müzik) konuşma boyunca kısar
    /** Telefon Android Auto'ya bağlı mı (araç modu)? */
    fun inCar(): Boolean = try {
        (getSystemService(Context.UI_MODE_SERVICE) as android.app.UiModeManager).currentModeType ==
                android.content.res.Configuration.UI_MODE_TYPE_CAR
    } catch (_: Throwable) {
        false
    }

    /**
     * Ses kanalı: telefonda medya sesi; araçta navigasyon sesi kanalı. Android Auto, çalan
     * müziği kısıp navigasyon kanalını araç hoparlöründen her zaman verir; medya kanalındaki
     * ikinci bir uygulamanın sesini ise araca aktarmıyordu.
     */
    private fun speechAttrs(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (inCar()) AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE else AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    private fun requestFocus() {
        abandonFocus()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(speechAttrs())
            .setOnAudioFocusChangeListener { }
            .build()
        audio.requestAudioFocus(req)
        focusReq = req
    }

    private fun abandonFocus() {
        focusReq?.let { audio.abandonAudioFocusRequest(it) }
        focusReq = null
    }

    // ---------------------------------------------------------------- Hey Jarvis

    /** Ayara göre "Hey Jarvis" dinleyicisini açar / kapatır. */
    fun updateWake() {
        val want = prefs.getBoolean("wake", false)
        if (!want) {
            wake?.release(); wake = null
            goForeground()
            return
        }
        val dir = WakeWord.modelDir(this)
        if (dir == null) {
            setStatus("Hey Jarvis için ses paketi indirilmedi")
            return
        }
        if (wake == null) {
            wake = WakeWord(this, dir) { scope.launch { startConversation() } }
        }
        if (!conversation) wake?.resume()
        goForeground()
    }
}
