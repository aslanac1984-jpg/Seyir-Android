package tr.seyir.jarvis

import android.content.Context
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File

/**
 * "Hey Jarvis" dinleyicisi: Vosk ile internetsiz, yalnızca uyandırma kelimesini arar.
 * Ses paketi (≈40 MB) Ayarlar'dan bir kez indirilir.
 */
class WakeWord(ctx: Context, modelDir: File, private val onWake: () -> Unit) : RecognitionListener {

    companion object {
        const val URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

        fun root(ctx: Context) = File(ctx.filesDir, "vosk")

        /** İndirilmiş ve açılmış ses paketinin klasörü (yoksa null). */
        fun modelDir(ctx: Context): File? {
            val r = root(ctx)
            return r.listFiles()?.firstOrNull { it.isDirectory && File(it, "am").exists() }
        }
    }

    private val model = Model(modelDir.path)
    private var service: SpeechService? = null
    var active = false
        private set
    private var lastWake = 0L

    private fun newService(): SpeechService {
        val grammar = "[\"hey jarvis\", \"jarvis\", \"[unk]\"]"
        val rec = Recognizer(model, 16000f, grammar)
        return SpeechService(rec, 16000f)
    }

    fun resume() {
        if (active) return
        try {
            val s = newService()
            service = s
            s.startListening(this)
            active = true
        } catch (_: Throwable) {
            active = false
        }
    }

    fun pause() {
        if (!active) return
        try {
            service?.stop()
            service?.shutdown()
        } catch (_: Throwable) {
        }
        service = null
        active = false
    }

    fun release() {
        pause()
        try {
            model.close()
        } catch (_: Throwable) {
        }
    }

    private fun check(json: String?, key: String) {
        if (json == null) return
        val text = try {
            JSONObject(json).optString(key)
        } catch (_: Throwable) {
            ""
        }
        if (text.contains("jarvis")) {
            val now = System.currentTimeMillis()
            if (now - lastWake < 2500) return
            lastWake = now
            pause()
            onWake()
        }
    }

    override fun onPartialResult(hypothesis: String?) = check(hypothesis, "partial")
    override fun onResult(hypothesis: String?) = check(hypothesis, "text")
    override fun onFinalResult(hypothesis: String?) = check(hypothesis, "text")
    override fun onError(exception: Exception?) {
        pause()
    }

    override fun onTimeout() {
        pause()
        resume()
    }
}
