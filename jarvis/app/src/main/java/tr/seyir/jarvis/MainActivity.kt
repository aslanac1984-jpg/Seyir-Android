package tr.seyir.jarvis

import android.Manifest
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.util.zip.ZipInputStream

/** Jarvis'in ekranı. Asıl iş JarvisService'te; bu ekran ona bağlanıp gösterir. */
class MainActivity : AppCompatActivity(), JarvisService.Ui {

    private lateinit var prefs: SharedPreferences
    private var svc: JarvisService? = null

    private lateinit var status: TextView
    private lateinit var chatBox: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var micBtn: ImageView
    private lateinit var sendBtn: ImageView
    private var listeningNow = false
    private var pendingPhoto: File? = null
    private lateinit var photoBox: FrameLayout
    private lateinit var photoThumb: ImageView
    private var cameraFile: File? = null

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attachPhoto(uri)
    }
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile
        if (ok && f != null && f.length() > 0) attachPhoto(Uri.fromFile(f))
    }
    private lateinit var orb: View
    private var partialView: TextView? = null

    private val gold = 0xFFD9B25E.toInt()

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val s = (binder as JarvisService.LocalBinder).service
            svc = s
            s.ui = this@MainActivity
            onStatus(s.status)
            onListening(s.listening)
            if (intent?.action == JarvisService.ACTION_LISTEN) {
                intent.action = null
                s.startConversation()
            } else if (prefs.getBoolean("auto_listen", false) && s.modelReady) s.startConversation()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            svc = null
        }
    }

    // ---------------------------------------------------------------- yaşam döngüsü

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("jarvis", Context.MODE_PRIVATE)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(buildUi())
        loadHistory()
        if (chatBox.childCount == 0) addBubble(
            "Merhaba, ben Jarvis. Mikrofona dokunup konuşun. Örnek: \"annemi ara\", " +
                    "\"Power FM aç\", \"yarın 7'ye alarm kur\", \"fener aç\".", false
        )
        askPermissions()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == JarvisService.ACTION_LISTEN) svc?.startConversation()
    }

    override fun onStart() {
        super.onStart()
        startJarvis()
    }

    override fun onStop() {
        svc?.ui = null
        try {
            unbindService(conn)
        } catch (_: Throwable) {
        }
        svc = null
        if (!prefs.getBoolean("background", true) && !isChangingConfigurations) {
            stopService(Intent(this, JarvisService::class.java))
        }
        super.onStop()
    }

    private fun micGranted() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun startJarvis() {
        if (!micGranted()) return // izin gelince başlatılır
        JarvisService.start(this)
        bindService(Intent(this, JarvisService::class.java), conn, Context.BIND_AUTO_CREATE)
        lifecycleScope.launch {
            delay(600)
            val pending = prefs.getLong("download_id", -1L)
            val m = Models.byKey(prefs.getString("model", null))
            if (m == null) showModelPicker(true)
            else if (!modelFile(m).exists() && pending >= 0) watchDownload(m, pending)
            else if (!modelFile(m).exists()) showModelPicker(true)
        }
    }

    private fun askPermissions() {
        val need = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS,
        )
        if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = need.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), 7)
        else askBatteryOnce()
    }

    /**
     * Samsung pil tasarrufu Jarvis'i arka planda kapatıyor; sonra her açılışta model baştan yükleniyordu.
     * Pil kısıtlamasından muaf tutulursa model bellekte hazır bekler.
     */
    private fun batteryFree(): Boolean =
        (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isIgnoringBatteryOptimizations(packageName)

    private fun askBattery() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        } catch (_: Throwable) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Throwable) {
            }
        }
    }

    private fun askBatteryOnce() {
        if (batteryFree() || prefs.getBoolean("battery_asked", false)) return
        prefs.edit().putBoolean("battery_asked", true).apply()
        askBattery()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (micGranted()) startJarvis()
        else addBubble("Jarvis'in sizi duyabilmesi için mikrofon izni gerekiyor. Ayarlar > Uygulamalar > Jarvis > İzinler.", false)
        if (!Settings.canDrawOverlays(this) && !prefs.getBoolean("overlay_asked", false)) {
            prefs.edit().putBoolean("overlay_asked", true).apply()
            AlertDialog.Builder(this)
                .setTitle("Bir izin daha")
                .setMessage(
                    "Jarvis'in arka plandayken alarm kurabilmesi, uygulama ve harita açabilmesi için " +
                            "\"Diğer uygulamaların üzerinde göster\" iznini açın."
                )
                .setPositiveButton("İzin ver") { _, _ -> openOverlaySettings() }
                .setNegativeButton("Sonra", null)
                .show()
        }
    }

    private fun openOverlaySettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (_: Throwable) {
        }
    }

    // ---------------------------------------------------------------- JarvisService.Ui

    override fun onMessage(text: String, user: Boolean) = runOnUiThread {
        partialView?.let { chatBox.removeView(it) }
        partialView = null
        addBubble(text, user)
    }

    override fun onPartial(text: String) = runOnUiThread {
        if (text.isEmpty()) {
            partialView?.let { chatBox.removeView(it) }; partialView = null
            return@runOnUiThread
        }
        val v = partialView ?: addBubble(text, svc?.listening == true).also { partialView = it }
        v.text = text
        scrollDown()
    }

    override fun onStatus(text: String) = runOnUiThread { status.text = text }

    override fun onListening(on: Boolean) = runOnUiThread {
        listeningNow = on
        updateComposer()
        if (!on) {
            orb.scaleX = 1f; orb.scaleY = 1f
        }
    }

    override fun onLevel(rms: Float) = runOnUiThread {
        val s = 1f + (rms.coerceIn(0f, 10f) / 12f)
        orb.scaleX = s; orb.scaleY = s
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
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        orb = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(gold) }
        }
        header.addView(orb, LinearLayout.LayoutParams(dp(16), dp(16)))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        titles.addView(TextView(this).apply {
            text = "JARVIS"; textSize = 24f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); letterSpacing = 0.15f
        })
        status = TextView(this).apply {
            textSize = 13f; setTextColor(0xFFB8B9BE.toInt()); text = "Hazırlanıyor…"
        }
        titles.addView(status)
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(this).apply {
            text = "⚙"; textSize = 24f; setTextColor(gold); gravity = Gravity.CENTER
            background = round(0xFF17181C.toInt(), 24, 0xFF2C2D33.toInt())
            setOnClickListener { showSettings() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(header)

        scroll = ScrollView(this).apply {
            isFillViewport = true
            isFocusable = false
        }
        chatBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        scroll.addView(chatBox)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Yazma kutusu: üstte metin, altta [+]  ...  [mikrofon] [gönder]
        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = round(0xFF1E1F23.toInt(), 26, 0xFF2C2D33.toInt())
            setPadding(dp(6), dp(4), dp(6), dp(6))
        }
        input = EditText(this).apply {
            hint = "Jarvis'e yaz…"
            setHintTextColor(0xFF8E8F95.toInt()); setTextColor(Color.WHITE); textSize = 17f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 5
            background = null
            setPadding(dp(12), dp(10), dp(12), dp(4))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun afterTextChanged(e: android.text.Editable?) = updateComposer()
            })
        }
        photoBox = FrameLayout(this).apply { visibility = View.GONE; setPadding(dp(8), dp(8), 0, 0) }
        photoThumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = round(0xFF2C2D33.toInt(), 12)
        }
        photoBox.addView(photoThumb, FrameLayout.LayoutParams(dp(72), dp(72)))
        photoBox.addView(TextView(this).apply {
            text = "✕"; textSize = 12f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xCC000000.toInt()) }
            setOnClickListener { clearPhoto() }
        }, FrameLayout.LayoutParams(dp(22), dp(22)).apply { leftMargin = dp(54); topMargin = dp(-4) })
        composer.addView(photoBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        composer.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        fun iconBtn(res: Int, desc: String, bg: Int, stroke: Int, tint: Int, click: () -> Unit) = ImageView(this).apply {
            setImageResource(res)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(9), dp(9), dp(9), dp(9))
            contentDescription = desc
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(bg); if (stroke != 0) setStroke(dp(1), stroke)
            }
            setColorFilter(tint)
            setOnClickListener { click() }
        }
        row.addView(iconBtn(R.drawable.ic_plus, "Ekle", 0x00000000, 0xFF3A3B42.toInt(), 0xFFD0D1D6.toInt()) { showPlusMenu() },
            LinearLayout.LayoutParams(dp(40), dp(40)))
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        micBtn = iconBtn(R.drawable.ic_mic, "Konuş", 0x00000000, 0, 0xFFD0D1D6.toInt()) {
            val s = svc
            if (s == null) askPermissions() else s.toggleConversation()
        }
        row.addView(micBtn, LinearLayout.LayoutParams(dp(40), dp(40)))
        sendBtn = iconBtn(R.drawable.ic_send, "Gönder", gold, 0, 0xFF0B0B0C.toInt()) { sendTyped() }
        row.addView(sendBtn, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginStart = dp(6) })
        composer.addView(row)
        root.addView(composer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        updateComposer()
        val frame = FrameLayout(this).apply { addView(root) }
        // Durum çubuğu, gezinme tuşları ve klavye için boşluk bırak
        ViewCompat.setOnApplyWindowInsetsListener(frame) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            scrollDown()
            WindowInsetsCompat.CONSUMED
        }
        return frame
    }

    /** Yazı varken gönder düğmesi, yokken dolu mikrofon; dinlerken kırmızı. */
    private fun updateComposer() {
        if (!::sendBtn.isInitialized) return
        val hasText = input.text.isNotBlank() || pendingPhoto != null
        sendBtn.visibility = if (hasText) View.VISIBLE else View.GONE
        val bg = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        when {
            listeningNow -> { bg.setColor(0xFFE5484D.toInt()); micBtn.setColorFilter(Color.WHITE) }
            hasText -> { bg.setColor(0x00000000); micBtn.setColorFilter(0xFFD0D1D6.toInt()) }
            else -> { bg.setColor(gold); micBtn.setColorFilter(0xFF0B0B0C.toInt()) }
        }
        micBtn.background = bg
    }

    private fun showPlusMenu() {
        val items = arrayOf("Fotoğraf çek", "Galeriden fotoğraf", "Yeni sohbet", "Hatırladıklarım", "Neler yapabilirim?")
        AlertDialog.Builder(this)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> try {
                        val f = File(cacheDir, "kamera.jpg").also { it.delete() }
                        cameraFile = f
                        takePhoto.launch(FileProvider.getUriForFile(this, "tr.seyir.jarvis.files", f))
                    } catch (_: Throwable) {
                        Toast.makeText(this, "Kamera açılamadı", Toast.LENGTH_SHORT).show()
                    }
                    1 -> pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    2 -> {
                        chatBox.removeAllViews(); prefs.edit().remove("history").apply(); svc?.resetChat()
                    }
                    3 -> showNotes()
                    4 -> showHelp()
                }
            }
            .show()
    }

    private fun addBubble(text: String, user: Boolean): TextView {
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

    /**
     * Sohbetin sonuna kaydırır. fullScroll() odağı yazı kutusundan alıyordu (klavye açılınca
     * ikinci kez dokunmak gerekiyordu); scrollTo odağa dokunmaz.
     */
    private fun scrollDown() = scroll.post { scroll.scrollTo(0, maxOf(0, chatBox.height - scroll.height)) }

    private fun loadHistory() {
        val a = JSONArray(prefs.getString("history", "[]"))
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            addBubble(o.getString("t"), o.getBoolean("u"))
        }
    }

    // ---------------------------------------------------------------- fotoğraf

    /** Fotoğrafı küçültüp (en uzun kenar 1280) önizlemeye koyar. */
    private fun attachPhoto(uri: Uri) {
        lifecycleScope.launch {
            val f = withContext(Dispatchers.IO) {
                try {
                    val src = ImageDecoder.createSource(contentResolver, uri)
                    val bmp = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val w = info.size.width
                        val h = info.size.height
                        val k = 1280f / maxOf(w, h)
                        if (k < 1f) dec.setTargetSize((w * k).toInt(), (h * k).toInt())
                    }
                    val out = File(cacheDir, "foto_${System.currentTimeMillis()}.jpg")
                    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    out
                } catch (_: Throwable) {
                    null
                }
            }
            if (f == null) {
                Toast.makeText(this@MainActivity, "Fotoğraf açılamadı", Toast.LENGTH_SHORT).show()
                return@launch
            }
            pendingPhoto?.delete()
            pendingPhoto = f
            photoThumb.setImageURI(Uri.fromFile(f))
            photoBox.visibility = View.VISIBLE
            input.hint = "Fotoğraf hakkında sor…"
            updateComposer()
        }
    }

    private fun clearPhoto() {
        pendingPhoto = null
        photoBox.visibility = View.GONE
        input.hint = "Jarvis'e yaz…"
        updateComposer()
    }

    private fun addPhotoBubble(f: File) {
        val iv = ImageView(this).apply {
            setImageURI(Uri.fromFile(f))
            adjustViewBounds = true
            maxHeight = dp(220)
            maxWidth = dp(220)
            scaleType = ImageView.ScaleType.FIT_END
            clipToOutline = true
            background = round(0xFF1E1F23.toInt(), 16)
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.END
        lp.topMargin = dp(6)
        chatBox.addView(iv, lp)
        scrollDown()
    }

    private fun sendPhoto(photo: File, question: String) {
        val s = svc ?: run { Toast.makeText(this, "Jarvis hazırlanıyor…", Toast.LENGTH_SHORT).show(); return }
        val m = Models.byKey(prefs.getString("model", null))
        if (m == null || !modelFile(m).exists()) {
            Toast.makeText(this, "Önce bir model indirin", Toast.LENGTH_SHORT).show(); return
        }
        val mm = File(modelsDir(), m.mmprojName)
        val go = {
            clearPhoto()
            input.setText("")
            addPhotoBubble(photo)
            addBubble(question, true)
            s.askImage(photo.path, question)
        }
        if (mm.exists()) {
            go(); return
        }
        AlertDialog.Builder(this)
            .setTitle("Fotoğraf için görme dosyası")
            .setMessage(
                "Jarvis'in fotoğrafları anlayabilmesi için bir kez ${m.visionSize} indirilecek. " +
                        "Wi-Fi önerilir. İndirme bitince fotoğrafınıza bakacağım."
            )
            .setPositiveButton("İndir") { _, _ ->
                val id = enqueue(m.mmprojUrl, "Jarvis: görme dosyası", "models", m.mmprojName + ".part")
                addBubble("Görme dosyası indiriliyor…", false)
                lifecycleScope.launch {
                    val ok = waitDownload(id, "Görme dosyası")
                    if (ok && File(modelsDir(), m.mmprojName + ".part").renameTo(mm)) go()
                    else addBubble("Görme dosyası indirilemedi. İnternet bağlantınızı kontrol edin.", false)
                    svc?.let { onStatus(it.status) }
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun sendTyped() {
        val t = input.text.toString().trim()
        pendingPhoto?.let { p ->
            sendPhoto(p, t.ifEmpty { "Bu fotoğrafta ne var? Kısaca anlat." })
            return
        }
        if (t.isEmpty()) return
        input.setText("")
        val s = svc ?: run { Toast.makeText(this, "Jarvis hazırlanıyor…", Toast.LENGTH_SHORT).show(); return }
        s.ask(t, false)
    }

    // ---------------------------------------------------------------- model indirme

    private fun modelsDir() = File(getExternalFilesDir(null), "models").apply { mkdirs() }
    private fun modelFile(m: Models.Model) = File(modelsDir(), m.fileName)

    private fun showModelPicker(firstRun: Boolean) {
        if (isFinishing) return
        val names = Models.all.map { m ->
            val have = if (modelFile(m).exists()) " ✓ indirildi" else ""
            "${m.title}$have\n${m.size}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(if (firstRun) "Jarvis için yapay zekâ modeli seçin" else "Model seç")
            .setItems(names) { _, which ->
                val m = Models.all[which]
                prefs.edit().putString("model", m.key).apply()
                if (modelFile(m).exists()) svc?.loadSelectedModel()
                else {
                    addBubble("${m.title} indiriliyor. Wi-Fi önerilir; bitince Jarvis internetsiz çalışır.", false)
                    startModelDownload(m)
                }
            }
            .setCancelable(!firstRun)
            .show()
    }

    private fun enqueue(url: String, title: String, sub: String, name: String): Long {
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        File(getExternalFilesDir(sub), name).delete()
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle(title)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(this, sub, name)
            .setAllowedOverMetered(true)
        return dm.enqueue(req)
    }

    private fun startModelDownload(m: Models.Model) {
        val id = enqueue(m.url, "Jarvis modeli: ${m.title}", "models", m.fileName + ".part")
        prefs.edit().putLong("download_id", id).apply()
        lifecycleScope.launch { watchDownload(m, id) }
    }

    /** İndirmeyi izler; true = başarılı. */
    private suspend fun waitDownload(id: Long, label: String): Boolean {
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
                DownloadManager.STATUS_SUCCESSFUL -> return true
                DownloadManager.STATUS_FAILED, -1 -> return false
                else -> {
                    val pct = if (total > 0) (done * 100 / total) else 0
                    status.text = "$label indiriliyor: %$pct (${done / (1024 * 1024)} MB)"
                }
            }
            delay(1000)
        }
    }

    private suspend fun watchDownload(m: Models.Model, id: Long) {
        val ok = waitDownload(id, "Model")
        prefs.edit().remove("download_id").apply()
        if (ok) {
            File(modelsDir(), m.fileName + ".part").renameTo(modelFile(m))
            svc?.loadSelectedModel()
        } else {
            status.text = "İndirme başarısız"
            addBubble("Model indirilemedi. İnternet bağlantınızı kontrol edip ayarlardan tekrar deneyin.", false)
        }
    }

    private fun downloadWakeModel() {
        addBubble("\"Hey Jarvis\" ses paketi indiriliyor (≈40 MB).", false)
        val id = enqueue(WakeWord.URL, "Jarvis: Hey Jarvis ses paketi", "vosk", "wake.zip")
        lifecycleScope.launch {
            val ok = waitDownload(id, "Ses paketi")
            if (!ok) {
                addBubble("Ses paketi indirilemedi.", false); return@launch
            }
            status.text = "Ses paketi açılıyor…"
            val unzipped = withContext(Dispatchers.IO) {
                try {
                    val zip = File(getExternalFilesDir("vosk"), "wake.zip")
                    val root = WakeWord.root(this@MainActivity)
                    root.deleteRecursively(); root.mkdirs()
                    ZipInputStream(zip.inputStream().buffered()).use { zis ->
                        var e = zis.nextEntry
                        while (e != null) {
                            val out = File(root, e.name)
                            if (!out.canonicalPath.startsWith(root.canonicalPath)) throw SecurityException()
                            if (e.isDirectory) out.mkdirs() else {
                                out.parentFile?.mkdirs()
                                out.outputStream().use { zis.copyTo(it) }
                            }
                            e = zis.nextEntry
                        }
                    }
                    zip.delete()
                    true
                } catch (_: Throwable) {
                    false
                }
            }
            if (unzipped) {
                prefs.edit().putBoolean("wake", true).apply()
                svc?.updateWake()
                addBubble("Hazır. Artık \"Hey Jarvis\" diyerek beni çağırabilirsiniz.", false)
            } else addBubble("Ses paketi açılamadı.", false)
            svc?.let { onStatus(it.status) }
        }
    }

    // ---------------------------------------------------------------- ayarlar

    /** Ayarlar: alttan açılan sade ekran, aç/kapa düğmeleri ve birkaç satır. */
    private fun showSettings() {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(24))
            background = GradientDrawable().apply {
                setColor(0xFF16171A.toInt())
                cornerRadii = floatArrayOf(dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), 0f, 0f, 0f, 0f)
            }
        }
        // tutamak
        box.addView(View(this).apply { background = round(0xFF3A3B42.toInt(), 3) },
            LinearLayout.LayoutParams(dp(40), dp(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14) })
        box.addView(TextView(this).apply {
            text = "Ayarlar"; textSize = 22f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(10))
        })

        fun section(title: String) = box.addView(TextView(this).apply {
            text = title.uppercase(java.util.Locale("tr")); textSize = 12f; letterSpacing = 0.08f
            setTextColor(0xFF8E8F95.toInt()); setPadding(dp(4), dp(16), 0, dp(6))
        })

        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = round(0xFF1E1F23.toInt(), 18, 0xFF2C2D33.toInt())
        }.also { box.addView(it) }

        fun divider(c: LinearLayout) {
            if (c.childCount > 0) c.addView(View(this).apply { setBackgroundColor(0xFF2C2D33.toInt()) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply { marginStart = dp(16) })
        }

        fun toggle(c: LinearLayout, title: String, sub: String, key: String, def: Boolean,
                   onChange: (Boolean, com.google.android.material.materialswitch.MaterialSwitch) -> Unit = { _, _ -> }) {
            divider(c)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(12), dp(12))
            }
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(this).apply { text = title; textSize = 16f; setTextColor(Color.WHITE) })
            texts.addView(TextView(this).apply { text = sub; textSize = 13f; setTextColor(0xFF8E8F95.toInt()) })
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val sw = com.google.android.material.materialswitch.MaterialSwitch(this).apply {
                isChecked = prefs.getBoolean(key, def)
                setOnCheckedChangeListener { b, on ->
                    if (b.tag == "set") return@setOnCheckedChangeListener
                    prefs.edit().putBoolean(key, on).apply()
                    onChange(on, this)
                }
            }
            row.addView(sw)
            row.setOnClickListener { sw.toggle() }
            c.addView(row)
        }

        fun link(c: LinearLayout, title: String, value: String, click: () -> Unit) {
            divider(c)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                setOnClickListener { sheet.dismiss(); click() }
            }
            row.addView(TextView(this).apply { text = title; textSize = 16f; setTextColor(Color.WHITE) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(TextView(this).apply {
                text = if (value.isEmpty()) "›" else "$value  ›"; textSize = 14f; setTextColor(0xFF8E8F95.toInt())
            })
            c.addView(row)
        }

        /** Jarvis'in sesi: Kadın / Erkek (dokununca kısa bir deneme cümlesi okunur). */
        fun voiceChoice(c: LinearLayout) {
            divider(c)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(12), dp(12))
            }
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(this).apply { text = "Jarvis'in sesi"; textSize = 16f; setTextColor(Color.WHITE) })
            texts.addView(TextView(this).apply {
                text = "Seçince örnek okur · Motor: " + (svc?.ttsInfo ?: "—"); textSize = 13f; setTextColor(0xFF8E8F95.toInt())
            })
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(3), dp(3), dp(3), dp(3))
                background = round(0xFF2A2B30.toInt(), 20)
            }
            val opts = listOf("female" to "Kadın", "male" to "Erkek")
            val btns = mutableListOf<TextView>()
            fun paint() {
                val cur = prefs.getString("voice", "female")
                opts.forEachIndexed { i, (k, _) ->
                    val on = k == cur
                    btns[i].background = if (on) round(0xFFD9B25E.toInt(), 17) else null
                    btns[i].setTextColor(if (on) 0xFF16171A.toInt() else 0xFFC9CAD0.toInt())
                }
            }
            opts.forEach { (k, label) ->
                val b = TextView(this).apply {
                    text = label; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(dp(14), dp(7), dp(14), dp(7))
                    setOnClickListener {
                        prefs.edit().putString("voice", k).apply()
                        paint()
                        val s = svc
                        if (s == null || !s.testVoice())
                            Toast.makeText(this@MainActivity,
                                "Telefonda Türkçe konuşma sesi yok. Diğer → Türkçe sesler'den indirin.",
                                Toast.LENGTH_LONG).show()
                    }
                }
                btns.add(b)
                pill.addView(b)
            }
            paint()
            row.addView(pill)
            c.addView(row)
        }

        section("Ses")
        val ses = card()
        toggle(ses, "Hey Jarvis", "Dokunmadan sesle uyandır", "wake", false) { on, sw ->
            if (on && WakeWord.modelDir(this) == null) {
                prefs.edit().putBoolean("wake", false).apply()
                sw.tag = "set"; sw.isChecked = false; sw.tag = null
                sheet.dismiss()
                downloadWakeModel()
            } else svc?.updateWake()
        }
        toggle(ses, "Sesli yanıt", "Cevapları sesli oku", "speak", true)
        voiceChoice(ses)
        toggle(ses, "Açılınca dinle", "Jarvis açılır açılmaz mikrofonu aç", "auto_listen", false)
        toggle(ses, "İnternetsiz ses tanıma", "Daha az doğru, internet gerekmez", "offline_stt", false)

        section("Araç")
        val arac = card()
        toggle(arac, "Arka planda hazır bekle", "Seyir araç ekranından çağırabilmek için", "background", true)
        divider(arac)
        arac.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addView(TextView(this@MainActivity).apply {
                text = "Modeli bellekte tut"; textSize = 16f; setTextColor(Color.WHITE)
            })
            addView(TextView(this@MainActivity).apply {
                text = if (batteryFree()) "Açık · Jarvis her girişte yeniden yüklenmez"
                else "Kapalı · dokunun: pil kısıtlamasını kaldırın"
                textSize = 13f
                setTextColor(if (batteryFree()) 0xFFD9B25E.toInt() else 0xFF8E8F95.toInt())
            })
            setOnClickListener { if (!batteryFree()) askBattery() }
        })

        section("Yapay zekâ")
        val ai = card()
        link(ai, "Model", Models.byKey(prefs.getString("model", null))?.title?.substringBefore(" ·") ?: "Yok") {
            showModelPicker(false)
        }
        link(ai, "Hatırladıklarım", notes().size.toString()) { showNotes() }
        link(ai, "Yeni sohbet", "") {
            chatBox.removeAllViews(); prefs.edit().remove("history").apply(); svc?.resetChat()
        }

        section("Diğer")
        val other = card()
        link(other, "İzinler", "") {
            askPermissions()
            if (!Settings.canDrawOverlays(this)) openOverlaySettings()
        }
        link(other, "Türkçe sesler", "") {
            try {
                startActivity(Intent("com.android.settings.TTS_SETTINGS"))
            } catch (_: Throwable) {
                Toast.makeText(this, "Ayarlar açılamadı", Toast.LENGTH_SHORT).show()
            }
        }
        link(other, "Neler yapabilirim?", "") { showHelp() }

        box.addView(TextView(this).apply {
            text = "Jarvis sürüm " + try {
                packageManager.getPackageInfo(packageName, 0).versionName
            } catch (_: Throwable) { "?" }
            textSize = 12f; setTextColor(0xFF6B6C72.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        })

        val scrollBox = ScrollView(this).apply { addView(box) }
        sheet.setContentView(scrollBox)
        (scrollBox.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)
        sheet.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        sheet.behavior.skipCollapsed = true
        sheet.show()
    }

    private fun notes(): List<String> {
        val a = JSONArray(prefs.getString("notes", "[]"))
        return (0 until a.length()).map { a.getString(it) }
    }

    private fun showNotes() {
        val n = notes()
        val msg = if (n.isEmpty()) "Henüz not yok.\n\nÖrnek: \"Hatırla eşimin doğum günü 12 Mayıs\" deyin."
        else n.joinToString("\n• ", prefix = "• ")
        AlertDialog.Builder(this)
            .setTitle("Hatırladıklarım")
            .setMessage(msg)
            .setPositiveButton("Tamam", null)
            .apply {
                if (n.isNotEmpty()) setNegativeButton("Hepsini sil") { _, _ ->
                    prefs.edit().putString("notes", "[]").apply()
                }
            }
            .show()
    }

    private fun showHelp() {
        AlertDialog.Builder(this)
            .setTitle("Neler yapabilirim?")
            .setMessage(
                """
                Telefon
                • "Annemi ara", "Ahmet'i ara", "0532… ara"
                • "Ahmet'e geliyorum diye mesaj at" (göndermeden önce sorarım)
                • "Yarın 7'ye alarm kur", "10 dakikalık zamanlayıcı kur"
                • "Fener aç / kapat", "Sesi aç / kıs", "Şarj kaç?"
                • "WhatsApp'ı aç", "Taksim'e git"

                Seyir
                • "Radyo aç", "Power FM aç", "Müzik çal"
                • "Durdur", "Devam et", "Sonraki", "Önceki", "Televizyon aç"

                Hafıza
                • "Hatırla …", "Neleri hatırlıyorsun?", "Notları sil"

                Sohbet
                • Diğer her şey yapay zekâya sorulur. "Teşekkürler" deyince dinlemeyi bırakırım.
                """.trimIndent()
            )
            .setPositiveButton("Tamam", null)
            .show()
    }
}
