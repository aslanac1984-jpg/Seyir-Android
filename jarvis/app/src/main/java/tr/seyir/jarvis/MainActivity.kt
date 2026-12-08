package tr.seyir.jarvis

import android.Manifest
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Jarvis: telefonda internetsiz çalışan Türkçe sesli asistan.
 * Yapay zekâ: llama.cpp + Qwen 3.5 (GGUF). Ses: Android'in kendi ses tanıma ve seslendirmesi.
 */
class MainActivity : AppCompatActivity() {

    private data class Model(val key: String, val title: String, val size: String, val url: String) {
        val fileName get() = url.substringAfterLast('/')
    }

    private val models = listOf(
        Model("0.8b", "Küçük (0.8B)", "≈0,5 GB · hızlı, her telefonda çalışır",
            "https://huggingface.co/lmstudio-community/Qwen3.5-0.8B-GGUF/resolve/main/Qwen3.5-0.8B-Q4_K_M.gguf"),
        Model("2b", "Orta (2B)", "≈1,3 GB · daha akıllı, 6 GB+ RAM önerilir",
            "https://huggingface.co/lmstudio-community/Qwen3.5-2B-GGUF/resolve/main/Qwen3.5-2B-Q4_K_M.gguf"),
        Model("4b", "Büyük (4B)", "≈2,7 GB · en akıllı, yavaş, 8 GB+ RAM gerekir",
            "https://huggingface.co/lmstudio-community/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_K_M.gguf"),
    )

    private lateinit var prefs: SharedPreferences
    private var engine: InferenceEngine? = null
    private var modelReady = false
    private var busy = false
    private var genJob: Job? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var voiceConversation = false

    private lateinit var status: TextView
    private lateinit var chatBox: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var micBtn: TextView
    private lateinit var orb: View

    private val gold = 0xFFD9B25E.toInt()
    private val history = JSONArray()

    // ---------------------------------------------------------------- yaşam döngüsü

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("jarvis", Context.MODE_PRIVATE)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(buildUi())
        loadHistory()
        initTts()

        lifecycleScope.launch {
            try {
                val e = withContext(Dispatchers.Default) { AiChat.getInferenceEngine(applicationContext) }
                engine = e
                e.state.first { it is InferenceEngine.State.Initialized || it is InferenceEngine.State.Error }
                prepareModel()
            } catch (t: Throwable) {
                setStatus("Yapay zekâ motoru başlatılamadı: ${t.message}")
            }
        }
    }

    override fun onDestroy() {
        genJob?.cancel()
        recognizer?.destroy()
        tts?.shutdown()
        try {
            engine?.destroy()
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    // ---------------------------------------------------------------- arayüz

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, radius: Int, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B0B0C.toInt())
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }

        // Başlık: JARVIS + durum + ayarlar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        orb = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(gold)
            }
        }
        header.addView(orb, LinearLayout.LayoutParams(dp(14), dp(14)))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        titles.addView(TextView(this).apply {
            text = "JARVIS"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            letterSpacing = 0.15f
        })
        status = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFB8B9BE.toInt())
            text = "Hazırlanıyor…"
        }
        titles.addView(status)
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val settings = TextView(this).apply {
            text = "⚙"
            textSize = 24f
            setTextColor(gold)
            gravity = Gravity.CENTER
            background = round(0xFF17181C.toInt(), 24, 0xFF2C2D33.toInt())
            setOnClickListener { showSettings() }
        }
        header.addView(settings, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(header)

        // Sohbet
        scroll = ScrollView(this).apply { isFillViewport = true }
        chatBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        scroll.addView(chatBox)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Alt: yazı alanı + gönder + büyük mikrofon
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        input = EditText(this).apply {
            hint = "Bir şey sor…"
            setHintTextColor(0xFF8E8F95.toInt())
            setTextColor(Color.WHITE)
            textSize = 17f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            background = round(0xFF17181C.toInt(), 26, 0xFF2C2D33.toInt())
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_SEND) {
                    sendTyped(); true
                } else false
            }
        }
        bottom.addView(input, LinearLayout.LayoutParams(0, dp(56), 1f))
        val send = TextView(this).apply {
            text = "➤"
            textSize = 22f
            setTextColor(gold)
            gravity = Gravity.CENTER
            background = round(0xFF17181C.toInt(), 28, 0xFF2C2D33.toInt())
            setOnClickListener { sendTyped() }
        }
        bottom.addView(send, LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginStart = dp(8) })
        micBtn = TextView(this).apply {
            text = "🎤"
            textSize = 28f
            gravity = Gravity.CENTER
            background = round(gold, 36)
            setOnClickListener { toggleListen() }
        }
        bottom.addView(micBtn, LinearLayout.LayoutParams(dp(72), dp(72)).apply { marginStart = dp(8) })
        root.addView(bottom)

        return FrameLayout(this).apply { addView(root) }
    }

    private fun setStatus(s: String) = runOnUiThread { status.text = s }

    private fun bubble(text: String, user: Boolean): TextView {
        val tv = TextView(this).apply {
            this.text = text
            textSize = 17f
            setTextColor(if (user) 0xFF0B0B0C.toInt() else Color.WHITE)
            background = if (user) round(gold, 18) else round(0xFF1E1F23.toInt(), 18, 0xFF2C2D33.toInt())
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setTextIsSelectable(true)
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = if (user) Gravity.END else Gravity.START
        lp.topMargin = dp(6)
        if (user) lp.marginStart = dp(48) else lp.marginEnd = dp(48)
        chatBox.addView(tv, lp)
        scrollDown()
        return tv
    }

    private fun scrollDown() = scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }

    // ---------------------------------------------------------------- model

    private fun modelsDir() = File(getExternalFilesDir(null), "models").apply { mkdirs() }

    private fun selectedModel() = models.firstOrNull { it.key == prefs.getString("model", null) }

    private fun modelFile(m: Model) = File(modelsDir(), m.fileName)

    private suspend fun prepareModel() {
        val m = selectedModel()
        if (m == null || !modelFile(m).exists()) {
            val pending = prefs.getLong("download_id", -1L)
            if (m != null && pending >= 0) {
                watchDownload(m, pending)
            } else {
                setStatus("Model seçin")
                showModelPicker(firstRun = true)
            }
            return
        }
        loadModel(m)
    }

    private suspend fun loadModel(m: Model) {
        val e = engine ?: return
        modelReady = false
        setStatus("Model yükleniyor: ${m.title}…")
        try {
            withContext(Dispatchers.IO) {
                val st = e.state.value
                if (st !is InferenceEngine.State.Initialized) e.cleanUp()
                e.loadModel(modelFile(m).path)
                e.setSystemPrompt(systemPrompt())
            }
            modelReady = true
            setStatus("Hazır · ${m.title} · internetsiz")
            if (chatBox.childCount == 0) bubble("Merhaba, ben Jarvis. Mikrofona dokunup konuşabilir ya da yazabilirsiniz.", false)
            if (prefs.getBoolean("auto_listen", false)) startListening()
        } catch (t: Throwable) {
            setStatus("Model yüklenemedi")
            bubble("Model açılamadı (${t.message ?: t.javaClass.simpleName}). Ayarlardan daha küçük bir model deneyin.", false)
        }
    }

    private fun systemPrompt(): String {
        val sb = StringBuilder()
        sb.append("Senin adın Jarvis. Kullanıcının kişisel sesli asistanısın ve telefonda internetsiz çalışıyorsun. ")
        sb.append("Her zaman Türkçe konuş. Kullanıcı çoğu zaman araç kullanırken seni dinliyor; bu yüzden cevapların kısa, ")
        sb.append("net ve en fazla 2-3 cümle olsun. Liste, tablo, emoji ve işaret kullanma. Bilmediğin bir şeyi uydurma; ")
        sb.append("internete bağlı olmadığını, güncel haberleri bilemeyeceğini söyle.")
        val notes = notes()
        if (notes.isNotEmpty()) {
            sb.append(" Kullanıcının senden hatırlamanı istediği bilgiler: ")
            sb.append(notes.joinToString("; "))
            sb.append(".")
        }
        return sb.toString()
    }

    private fun startDownload(m: Model) {
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val part = File(modelsDir(), m.fileName + ".part")
        part.delete()
        val req = DownloadManager.Request(Uri.parse(m.url))
            .setTitle("Jarvis modeli: ${m.title}")
            .setDescription("Yapay zekâ modeli indiriliyor")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(this, "models", m.fileName + ".part")
            .setAllowedOverMetered(true)
        val id = dm.enqueue(req)
        prefs.edit().putString("model", m.key).putLong("download_id", id).apply()
        lifecycleScope.launch { watchDownload(m, id) }
    }

    private suspend fun watchDownload(m: Model, id: Long) {
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        while (true) {
            var st = -1
            var done = 0L
            var total = 0L
            dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                if (c.moveToFirst()) {
                    st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                }
            }
            when (st) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    prefs.edit().remove("download_id").apply()
                    val part = File(modelsDir(), m.fileName + ".part")
                    part.renameTo(modelFile(m))
                    loadModel(m)
                    return
                }
                DownloadManager.STATUS_FAILED, -1 -> {
                    prefs.edit().remove("download_id").apply()
                    setStatus("İndirme başarısız")
                    bubble("Model indirilemedi. İnternet bağlantınızı kontrol edip ayarlardan tekrar deneyin.", false)
                    return
                }
                else -> {
                    val pct = if (total > 0) (done * 100 / total) else 0
                    val mb = done / (1024 * 1024)
                    setStatus("Model indiriliyor: %$pct ($mb MB) · bir kez indirilir")
                }
            }
            delay(1000)
        }
    }

    private fun showModelPicker(firstRun: Boolean) {
        val names = models.map { m ->
            val have = if (modelFile(m).exists()) " ✓ indirildi" else ""
            "${m.title}$have\n${m.size}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(if (firstRun) "Jarvis için yapay zekâ modeli seçin" else "Model seç")
            .setItems(names) { _, which ->
                val m = models[which]
                prefs.edit().putString("model", m.key).apply()
                if (modelFile(m).exists()) lifecycleScope.launch { loadModel(m) }
                else {
                    bubble("${m.title} indiriliyor. Wi-Fi önerilir; indirme bitince Jarvis internetsiz çalışır.", false)
                    startDownload(m)
                }
            }
            .setCancelable(!firstRun)
            .show()
    }

    // ---------------------------------------------------------------- sohbet

    private fun sendTyped() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        input.setText("")
        voiceConversation = false
        ask(t)
    }

    private fun ask(text: String) {
        if (busy) return
        bubble(text, true)
        saveMsg(text, true)

        local(text)?.let { reply ->
            bubble(reply, false)
            saveMsg(reply, false)
            speak(reply)
            return
        }

        val e = engine
        if (!modelReady || e == null) {
            val r = "Yapay zekâ modeli henüz hazır değil."
            bubble(r, false)
            speak(r)
            return
        }

        busy = true
        setStatus("Düşünüyor…")
        val tv = bubble("…", false)
        val raw = StringBuilder()
        genJob = lifecycleScope.launch {
            try {
                e.sendUserPrompt(text, 384).collect { token ->
                    raw.append(token)
                    val shown = clean(raw.toString())
                    withContext(Dispatchers.Main) {
                        tv.text = if (shown.isEmpty()) "…" else shown
                        scrollDown()
                    }
                }
            } catch (t: Throwable) {
                raw.append("\n(Hata: ${t.message})")
            }
            busy = false
            val answer = clean(raw.toString()).ifEmpty { "Bunu cevaplayamadım." }
            tv.text = answer
            saveMsg(answer, false)
            setStatus("Hazır · internetsiz")
            speak(answer)
        }
    }

    /** <think> … </think> düşünme bölümlerini ve kalan özel etiketleri gizler. */
    private fun clean(s: String): String {
        var t = s.replace(Regex("(?s)<think>.*?</think>"), "")
        val open = t.indexOf("<think>")
        if (open >= 0) t = t.substring(0, open)
        t = t.replace(Regex("<\\|[^|]*\\|>"), "")
        return t.trim()
    }

    /** Modele gerek olmadan cevaplanan komutlar: saat, tarih, hatırlatma notları. */
    private fun local(text: String): String? {
        val t = text.lowercase(Locale("tr"))
        val now = Date()
        val tr = Locale("tr")
        if (t.contains("saat kaç") || t == "saat") {
            return "Saat " + SimpleDateFormat("HH:mm", tr).format(now) + "."
        }
        if (t.contains("bugün günlerden") || t.contains("tarih ne") || t.contains("bugünün tarihi") ||
            t.contains("hangi gün")) {
            return "Bugün " + SimpleDateFormat("d MMMM yyyy, EEEE", tr).format(now) + "."
        }
        val memKeys = listOf("hatırla ", "aklında tut ", "unutma ", "not al ")
        for (k in memKeys) {
            if (t.startsWith(k)) {
                val note = text.substring(k.length).trim().trimEnd('.', '!')
                if (note.isEmpty()) return "Neyi hatırlamamı istersiniz?"
                val list = notes().toMutableList()
                list.add(note)
                saveNotes(list)
                return "Tamam, aklımda tutacağım: $note."
            }
        }
        if (t.contains("neleri hatırlıyorsun") || t.contains("notlarım") || t.contains("ne hatırlıyorsun")) {
            val n = notes()
            return if (n.isEmpty()) "Henüz bana hatırlamam için bir şey söylemediniz."
            else "Hatırladıklarım: " + n.joinToString(", ") + "."
        }
        if (t.contains("hafızanı sil") || t.contains("notları sil") || t.contains("hepsini unut")) {
            saveNotes(emptyList())
            return "Tamam, notların hepsini sildim."
        }
        return null
    }

    // ---------------------------------------------------------------- hafıza

    private fun notes(): List<String> {
        val a = JSONArray(prefs.getString("notes", "[]"))
        return (0 until a.length()).map { a.getString(it) }
    }

    private fun saveNotes(list: List<String>) {
        prefs.edit().putString("notes", JSONArray(list).toString()).apply()
    }

    private fun saveMsg(text: String, user: Boolean) {
        history.put(JSONObject().put("u", user).put("t", text))
        while (history.length() > 60) history.remove(0)
        prefs.edit().putString("history", history.toString()).apply()
    }

    private fun loadHistory() {
        val a = JSONArray(prefs.getString("history", "[]"))
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            history.put(o)
            bubble(o.getString("t"), o.getBoolean("u"))
        }
    }

    private fun newChat() {
        genJob?.cancel()
        busy = false
        chatBox.removeAllViews()
        while (history.length() > 0) history.remove(0)
        prefs.edit().remove("history").apply()
        val m = selectedModel()
        if (m != null && modelFile(m).exists()) lifecycleScope.launch { loadModel(m) }
    }

    // ---------------------------------------------------------------- ses

    private fun initTts() {
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("tr", "TR")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        if (voiceConversation) runOnUiThread { startListening() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                    }
                })
            }
        }
    }

    private fun speak(text: String) {
        if (!prefs.getBoolean("speak", true) || !ttsReady) {
            if (voiceConversation) startListening()
            return
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    private fun toggleListen() {
        if (listening) {
            recognizer?.stopListening()
            voiceConversation = false
            return
        }
        tts?.stop()
        voiceConversation = true
        startListening()
    }

    private fun startListening() {
        if (listening || busy) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 7)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Telefonda ses tanıma bulunamadı", Toast.LENGTH_LONG).show()
            return
        }
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) {
                listening = true
                micBtn.background = round(0xFFE5484D.toInt(), 36)
                setStatus("Dinliyorum…")
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rms: Float) {
                val s = 1f + (rms.coerceIn(0f, 10f) / 20f)
                orb.scaleX = s; orb.scaleY = s
            }

            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                stopUi()
                voiceConversation = false
                setStatus(if (modelReady) "Hazır · internetsiz" else status.text.toString())
            }

            override fun onResults(results: Bundle?) {
                stopUi()
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                input.setText("")
                if (!text.isNullOrBlank()) ask(text) else voiceConversation = false
            }

            override fun onPartialResults(p: Bundle?) {
                val text = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) input.setText(text)
            }

            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        try {
            r.startListening(i)
        } catch (t: Throwable) {
            stopUi()
        }
    }

    private fun stopUi() {
        listening = false
        micBtn.background = round(gold, 36)
        orb.scaleX = 1f; orb.scaleY = 1f
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == 7 && res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) startListening()
    }

    // ---------------------------------------------------------------- ayarlar

    private fun showSettings() {
        val speakOn = prefs.getBoolean("speak", true)
        val autoOn = prefs.getBoolean("auto_listen", false)
        val m = selectedModel()
        val items = arrayOf(
            "Model değiştir (şu an: ${m?.title ?: "yok"})",
            "Sesli yanıt: " + if (speakOn) "Açık" else "Kapalı",
            "Açılınca dinlemeye başla: " + if (autoOn) "Açık" else "Kapalı",
            "Yeni sohbet (notları da uygular)",
            "Hatırladıklarım (${notes().size})",
            "Türkçe sesleri yükle / ayarla",
        )
        AlertDialog.Builder(this)
            .setTitle("Jarvis ayarları")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showModelPicker(false)
                    1 -> prefs.edit().putBoolean("speak", !speakOn).apply()
                    2 -> prefs.edit().putBoolean("auto_listen", !autoOn).apply()
                    3 -> newChat()
                    4 -> showNotes()
                    5 -> try {
                        startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Throwable) {
                        Toast.makeText(this, "Ayarlar açılamadı", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun showNotes() {
        val n = notes()
        val msg = if (n.isEmpty())
            "Henüz not yok.\n\nÖrnek: \"Hatırla eşimin doğum günü 12 Mayıs\" deyin."
        else n.joinToString("\n• ", prefix = "• ")
        AlertDialog.Builder(this)
            .setTitle("Hatırladıklarım")
            .setMessage(msg)
            .setPositiveButton("Tamam", null)
            .apply { if (n.isNotEmpty()) setNegativeButton("Hepsini sil") { _, _ -> saveNotes(emptyList()) } }
            .show()
    }
}
