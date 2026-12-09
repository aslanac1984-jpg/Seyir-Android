package tr.seyir.jarvis

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Yapay zekâya sormadan, kurallarla anlaşılan komutlar:
 * telefon (arama, mesaj, alarm, zamanlayıcı, fener, ses, pil, uygulama, yol tarifi),
 * Seyir (radyo/müzik çal, durdur, sonraki, önceki, TV) ve hafıza notları.
 */
class Commands(private val svc: JarvisService) {

    class Result(
        val reply: String,
        val keepListening: Boolean = true,
        val endConversation: Boolean = false
    )

    private val tr = Locale("tr", "TR")
    private val ctx: Context get() = svc

    /** Onay bekleyen mesaj: "Ahmet'e 'geliyorum' göndereyim mi?" */
    private var pendingSms: Pair<Contact, String>? = null
    /** Mesaj metni bekleniyor: "Ne yazayım?" */
    private var awaitingSmsBody: Contact? = null

    data class Contact(val name: String, val number: String)

    fun handle(input: String): Result? {
        var t = input.lowercase(tr).trim().trimEnd('.', '!', '?')
        t = t.removePrefix("hey ").removePrefix("jarvis").trim().trimStart(',').trim()
        if (t.isEmpty()) return Result("Efendim?")

        // ---- onay / bekleyen işler
        pendingSms?.let { (c, body) ->
            pendingSms = null
            return if (isYes(t)) sendSms(c, body)
            else Result("Tamam, mesajı göndermedim.")
        }
        awaitingSmsBody?.let { c ->
            awaitingSmsBody = null
            if (isNo(t)) return Result("Tamam, vazgeçtim.")
            pendingSms = c to input.trim()
            return Result("${c.name} kişisine \"${input.trim()}\" yazayım mı?")
        }

        // ---- sohbeti bitir
        if (t in setOf("tamam", "teşekkürler", "teşekkür ederim", "sağ ol", "sağol", "kapat", "sus",
                "yeter", "görüşürüz", "iptal", "vazgeç", "boş ver", "boşver")
        ) return Result("Rica ederim.", keepListening = false, endConversation = true)

        // ---- saat / tarih / pil
        if (t.contains("saat kaç") || t == "saat") return Result("Saat " + fmt("HH:mm") + ".")
        if (t.contains("günlerden ne") || t.contains("tarih ne") || t.contains("bugünün tarihi") ||
            t.contains("bugün ayın kaçı") || t.contains("hangi gün")
        ) return Result("Bugün " + fmt("d MMMM yyyy, EEEE") + ".")
        if ((t.contains("şarj") || t.contains("pil") || t.contains("batarya")) &&
            (t.contains("kaç") || t.contains("ne kadar") || t.contains("durum") || t.contains("yüzde"))
        ) {
            val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val p = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val ch = if (bm.isCharging) ", şarj oluyor" else ""
            return Result("Pil yüzde $p$ch.")
        }

        // ---- hafıza
        for (k in listOf("hatırla ", "aklında tut ", "unutma ", "not al ")) {
            if (t.startsWith(k)) {
                val note = input.trim().substring(input.trim().lowercase(tr).indexOf(k.trim()) + k.length)
                    .trim().trimEnd('.', '!')
                if (note.isEmpty()) return Result("Neyi hatırlamamı istersiniz?")
                svc.saveNotes(svc.notes() + note)
                return Result("Tamam, aklımda tutacağım.")
            }
        }
        if (t.contains("neleri hatırlıyorsun") || t.contains("ne hatırlıyorsun") || t == "notlarım") {
            val n = svc.notes()
            return Result(
                if (n.isEmpty()) "Henüz bana hatırlamam için bir şey söylemediniz."
                else "Hatırladıklarım: " + n.joinToString(", ") + "."
            )
        }
        if (t.contains("notları sil") || t.contains("hepsini unut") || t.contains("hafızanı sil")) {
            svc.saveNotes(emptyList())
            return Result("Tamam, notların hepsini sildim.")
        }

        // ---- YouTube'da ara / çal: "youtube ferdi tayfur", "youtube'da cengiz kurtoğlu aç"
        youtube(t)?.let { return it }

        // ---- Seyir: radyo / müzik / TV
        seyir(t)?.let { return it }

        // ---- fener
        if (t.contains("fener") || t.contains("flaş")) {
            val on = !(t.contains("kapat") || t.contains("söndür"))
            return torch(on)
        }

        // ---- ses seviyesi
        if (t.startsWith("sesi ") || t.contains("sesi aç") || t.contains("sesi kıs") || t.contains("sesi artır") ||
            t.contains("sesi azalt") || t.contains("sesi yükselt") || t.contains("sessiz")
        ) {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val s = AudioManager.STREAM_MUSIC
            return when {
                t.contains("sessiz") -> {
                    am.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, 0); Result("Ses kapatıldı.", false, true)
                }
                t.contains("kıs") || t.contains("azalt") || t.contains("düşür") -> {
                    repeat(3) { am.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, 0) }
                    Result("Sesi kıstım.", false, true)
                }
                else -> {
                    am.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, 0)
                    repeat(3) { am.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, 0) }
                    Result("Sesi açtım.", false, true)
                }
            }
        }

        // ---- alarm / zamanlayıcı
        if (t.contains("zamanlayıcı") || t.contains("sayaç") || t.contains("geri sayım")) return timer(t)
        if (t.contains("alarm") || t.contains("beni uyandır")) return alarm(t)

        // ---- mesaj
        if (t.contains("mesaj") || t.contains("sms")) return message(input, t)

        // ---- arama
        if (Regex("(^|\\s)(ara|arar mısın|arayın|aramanı)$").containsMatchIn(t) || t.startsWith("ara ")) {
            return call(t)
        }

        // ---- yol tarifi
        Regex("^(.+?)\\s+(nasıl giderim|yol tarifi|yol tarifi ver|götür|git|gidelim|navigasyon(u)? (başlat|aç))$")
            .find(t)?.let { m ->
                val place = stripCase(m.groupValues[1].removePrefix("haritada ").trim())
                return navigate(place)
            }

        // ---- uygulama aç ("bana youtube aç", "youtubu ac", "whatsapp'ı açar mısın", "aç instagram")
        openAppCommand(t)?.let { return it }

        return null
    }

    // ================================================================ yardımcılar

    private fun fmt(p: String) = SimpleDateFormat(p, tr).format(Date())

    private fun isYes(t: String) = Regex("^(evet|olur|tamam|gönder|yolla|onayla|evet gönder|aynen|tabii|tabi)").containsMatchIn(t)
    private fun isNo(t: String) = Regex("^(hayır|iptal|vazgeç|gönderme|boş ver)").containsMatchIn(t)

    private fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    /** Aksan ve büyük/küçük harf farkını kaldırır (karşılaştırma için). */
    private fun norm(s: String): String {
        val l = s.lowercase(tr).replace('ı', 'i')
        return Normalizer.normalize(l, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    }

    /** "ahmet'i", "annemi", "taksim'e" gibi hal eklerini atar. */
    private fun stripCase(w: String): String {
        val s = w.trim()
        val apo = s.indexOf('\'')
        if (apo > 0) return s.substring(0, apo)
        return s
    }

    private fun candidates(raw: String): List<String> {
        val s = raw.replace("’", "'").trim()
        val out = linkedSetOf(stripCase(s), s)
        val suffixes = listOf("yı", "yi", "yu", "yü", "ya", "ye", "nı", "ni", "nu", "nü", "na", "ne", "ı", "i", "u", "ü", "a", "e")
        for (suf in suffixes) if (s.length > suf.length + 2 && s.endsWith(suf)) out.add(s.dropLast(suf.length))
        return out.toList()
    }

    /**
     * Arka plandan (Hey Jarvis, bildirim, Seyir) bir ekran açar.
     * Android 15 ve sonrası, arka plandaki uygulamanın ekran açmasına ancak o an ekranda bir
     * "üstte göster" penceresi varsa izin veriyor; bu yüzden açmadan hemen önce görünmez,
     * 1 piksellik bir pencere koyup biraz sonra kaldırıyoruz. (Arama bu yüzden çalışıyordu:
     * arama ekran açmadan başlatılıyor.)
     */
    private fun startActivity(i: Intent): Boolean {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Jarvis ekranı açık değilse ve izin yoksa Android ekranı sessizce engeller: izni isteyelim
        if (svc.ui == null && !Settings.canDrawOverlays(ctx)) return false
        val anchor = showAnchor()
        return try {
            ctx.startActivity(i)
            true
        } catch (_: Throwable) {
            false
        } finally {
            if (anchor != null) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                try {
                    (ctx.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).removeView(anchor)
                } catch (_: Throwable) {
                }
            }, 2500)
        }
    }

    private fun showAnchor(): android.view.View? {
        if (!Settings.canDrawOverlays(ctx)) return null
        return try {
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
            val v = android.view.View(ctx)
            val lp = android.view.WindowManager.LayoutParams(
                1, 1,
                android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSLUCENT
            ).apply { gravity = android.view.Gravity.TOP or android.view.Gravity.START }
            wm.addView(v, lp)
            v
        } catch (_: Throwable) {
            null
        }
    }

    private fun overlayHint(ok: Boolean, done: String): Result =
        if (ok) Result(done, keepListening = false, endConversation = true)
        else Result("Bunu açamadım. Jarvis ayarlarından \"Diğer uygulamaların üzerinde göster\" iznini verin.")

    // ================================================================ rehber

    private fun findContact(raw: String): Contact? {
        if (!has(Manifest.permission.READ_CONTACTS)) return null
        val cands = candidates(raw).map { norm(it) }.filter { it.isNotEmpty() }
        if (cands.isEmpty()) return null
        var best: Contact? = null
        var bestScore = 0
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ), null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val num = c.getString(1) ?: continue
                val n = norm(name)
                for (q in cands) {
                    val score = when {
                        n == q -> 100
                        n.startsWith("$q ") -> 80
                        n.split(' ').contains(q) -> 70
                        n.startsWith(q) && q.length >= 3 -> 50
                        n.contains(q) && q.length >= 4 -> 30
                        else -> 0
                    } + q.length
                    if (score > bestScore && score > q.length) {
                        bestScore = score; best = Contact(name, num)
                    }
                }
            }
        }
        return best
    }

    // ================================================================ arama

    private fun call(t: String): Result {
        val who = t.removePrefix("ara ").replace(Regex("\\s*(ara|arar mısın|arayın|aramanı)$"), "").trim()
        if (who.isEmpty()) return Result("Kimi arayayım?")
        val digits = who.replace(Regex("[^0-9+]"), "")
        val number: String
        val label: String
        if (digits.length >= 5) {
            number = digits; label = who
        } else {
            if (!has(Manifest.permission.READ_CONTACTS))
                return Result("Rehbere erişim iznim yok. Jarvis'i açıp izin verin.")
            val c = findContact(who) ?: return Result("Rehberde \"$who\" bulamadım.")
            number = c.number; label = c.name
        }
        if (!has(Manifest.permission.CALL_PHONE)) {
            val ok = startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
            return overlayHint(ok, "$label numarasını açtım, aramak için dokunun.")
        }
        return try {
            val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            tm.placeCall(Uri.fromParts("tel", number, null), null)
            Result("$label aranıyor.", keepListening = false, endConversation = true)
        } catch (_: Throwable) {
            Result("Arama başlatılamadı.")
        }
    }

    // ================================================================ mesaj

    private fun message(input: String, t: String): Result {
        if (!has(Manifest.permission.READ_CONTACTS)) return Result("Rehbere erişim iznim yok. Jarvis'i açıp izin verin.")
        // "<kişi>(e/a) <metin> diye mesaj at"  |  "<kişi>(e/a) mesaj at <metin>"
        val diye = Regex("^(.+?)\\s+(.+?)\\s+diye\\s+(bir\\s+)?(mesaj|sms)").find(t)
        val after = Regex("^(.+?)\\s+(bir\\s+)?(mesaj|sms)\\s*(at|gönder|yolla|yaz)?\\s*(:)?\\s*(.*)$").find(t)
        val whoRaw: String
        var body: String
        if (diye != null) {
            whoRaw = diye.groupValues[1]
            body = diye.groupValues[2]
        } else if (after != null) {
            whoRaw = after.groupValues[1]
            body = after.groupValues[6]
        } else return Result("Kime mesaj göndereyim?")
        // "ahmet'e" — çok kelimeli isimlerde ilk kelimeler
        val words = whoRaw.split(' ')
        var c: Contact? = null
        for (n in words.size downTo 1) {
            c = findContact(words.take(n).joinToString(" "))
            if (c != null) {
                if (diye != null && n < words.size) body = words.drop(n).joinToString(" ") + " " + body
                break
            }
        }
        if (c == null) return Result("Rehberde \"${stripCase(whoRaw)}\" bulamadım.")
        body = body.trim()
        if (body.isEmpty()) {
            awaitingSmsBody = c
            return Result("${c.name} kişisine ne yazayım?")
        }
        // Orijinal yazımı (büyük harf) korumaya çalış
        val idx = input.lowercase(tr).indexOf(body)
        if (idx >= 0) body = input.substring(idx, idx + body.length)
        pendingSms = c to body
        return Result("${c.name} kişisine \"$body\" yazayım mı?")
    }

    private fun sendSms(c: Contact, body: String): Result {
        if (!has(Manifest.permission.SEND_SMS)) {
            val ok = startActivity(
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(c.number))).putExtra("sms_body", body)
            )
            return overlayHint(ok, "Mesajı hazırladım, göndermek için dokunun.")
        }
        return try {
            @Suppress("DEPRECATION")
            val sm = ctx.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
            sm.sendMultipartTextMessage(c.number, null, sm.divideMessage(body), null, null)
            Result("Mesaj gönderildi.", keepListening = false, endConversation = true)
        } catch (_: Throwable) {
            Result("Mesaj gönderilemedi.")
        }
    }

    // ================================================================ alarm / zamanlayıcı

    private fun alarm(t: String): Result {
        val m = Regex("(\\d{1,2})(?:[:.\\s](\\d{2}))?").find(t)
            ?: return Result("Saat kaça alarm kurayım?")
        var h = m.groupValues[1].toInt()
        var min = m.groupValues[2].toIntOrNull() ?: 0
        if (t.contains("buçuk")) min = 30
        if ((t.contains("akşam") || t.contains("öğleden sonra") || t.contains("gece")) && h in 1..11) h += 12
        if (h > 23 || min > 59) return Result("Saati anlayamadım.")
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, min)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return overlayHint(startActivity(i), "Alarm %02d:%02d için kuruldu.".format(h, min))
    }

    private fun timer(t: String): Result {
        val n = Regex("(\\d+)").find(t)?.groupValues?.get(1)?.toIntOrNull()
            ?: return Result("Kaç dakikalık zamanlayıcı kurayım?")
        val sec = when {
            t.contains("saniye") -> n
            t.contains("saat") -> n * 3600
            else -> n * 60
        }
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, sec)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val unit = when {
            t.contains("saniye") -> "saniyelik"; t.contains("saat") -> "saatlik"; else -> "dakikalık"
        }
        return overlayHint(startActivity(i), "$n $unit zamanlayıcı kuruldu.")
    }

    // ================================================================ fener

    private fun torch(on: Boolean): Result = try {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.first {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        cm.setTorchMode(id, on)
        Result(if (on) "Fener açık." else "Fener kapandı.", keepListening = false, endConversation = true)
    } catch (_: Throwable) {
        Result("Feneri kontrol edemedim.")
    }

    // ================================================================ yol tarifi / uygulama

    private fun navigate(place: String): Result {
        if (place.isEmpty()) return Result("Nereye gitmek istiyorsunuz?")
        val q = when (place) {
            "ev", "eve" -> "Ev"
            "iş", "işe" -> "İş"
            else -> place
        }
        val ok = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(q))))
            || startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q))))
        return overlayHint(ok, "$q için yol tarifi açılıyor.")
    }

    // ================================================================ YouTube

    private val ytWords = setOf(
        "cal", "calsana", "caliver", "calar", "calarmisin", "calabilir", "calabilirmisin", "dinle", "dinlet",
        "dinlemek", "oynat", "izle", "izlet", "izlemek", "koy", "ara", "arat", "bul", "getir", "ac",
        "muzik", "muzikte", "muzikten", "muzigi", "muzikleri", "sarki", "sarkisi", "sarkisini", "sarkilari",
        "sarkilarini", "sarkilarindan", "video", "videosu", "videosunu", "videolari", "klip", "klibi", "klibini",
        "acik", "biraz", "birkac", "bize", "dan", "den", "tan", "ten", "da", "de", "ta", "te"
    )

    private fun isYoutubeWord(w: String) =
        w.startsWith("youtub") || w.startsWith("yutub") || w.startsWith("youtup") || w.startsWith("yutup")

    /** "YouTube <arama>" → YouTube'u açıp arar; "YouTube Müzik'te <arama>" → YouTube Music'te çalar. */
    private fun youtube(t: String): Result? {
        val s = norm(t.replace('’', '\'').replace(Regex("'\\p{L}+"), ""))
        val all = s.split(' ').filter { it.isNotEmpty() }
        val yi = all.indexOfFirst { isYoutubeWord(it) }
        if (yi < 0) return null
        val music = all.getOrNull(yi + 1)?.startsWith("muzik") == true
        val q = all.filterIndexed { i, w -> i != yi && !isYoutubeWord(w) && !isOpenVerb(w) && w !in fillers && w !in ytWords }
            .joinToString(" ")
        if (q.isEmpty()) return null // sadece "youtube aç": normal uygulama açma
        if (music) {
            val i = Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .setPackage("com.google.android.apps.youtube.music")
                .putExtra(android.app.SearchManager.QUERY, q)
            if (startActivity(i)) return Result("YouTube Müzik'te $q çalınıyor.", keepListening = false, endConversation = true)
        }
        val search = Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube")
            .putExtra(android.app.SearchManager.QUERY, q)
        val ok = startActivity(search) || startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q)))
        )
        return overlayHint(ok, "YouTube'da $q açılıyor.")
    }

    /** "aç" fiilinin her hâli: aç, açar mısın, acarmisin, açabilir misin, açsana, açıver, açmanı istiyorum… */
    private fun isOpenVerb(w: String): Boolean =
        w in setOf("ac", "acsana", "aciver", "acin", "acar", "acabilir", "acarmisin", "acarmisiniz", "acmani",
            "acmanizi", "acalim", "acarsin", "acarsan", "acmak", "baslat", "baslatir", "calistir", "calistirir",
            "acarmisin") ||
                w.startsWith("acabilir") || w.startsWith("acarmi") || w.startsWith("baslatir") ||
                w.startsWith("calistirir") || w.startsWith("acmani")

    private val fillers = setOf(
        "bana", "beni", "bi", "bir", "lutfen", "su", "hemen", "jarvis", "hey", "telefonda", "telefondan", "telefonu",
        "uygulamasini", "uygulamasi", "uygulamayi", "uygulama", "uygulamasin", "uygulamasina", "misin", "misiniz",
        "musun", "musunuz", "mi", "mu", "istiyorum", "rica", "ederim", "bakalim", "simdi", "acaba", "sen", "senden",
        "icin", "benim", "da", "de", "ve", "ile"
    )

    /** Cümlede "aç"ın herhangi bir hâli varsa, kalan kelimelerden telefondaki uygulamayı bulur. */
    private fun openAppCommand(t: String): Result? {
        val s = norm(t.replace('’', '\'').replace(Regex("'\\p{L}+"), ""))
        val all = s.split(' ').filter { it.isNotEmpty() }
        if (all.none { isOpenVerb(it) }) return null
        val words = all.filter { !isOpenVerb(it) && it !in fillers }
        if (words.isEmpty()) return Result("Hangi uygulamayı açayım?")
        for (len in words.size downTo 1) {
            for (start in words.size - len downTo 0) {
                openApp(words.subList(start, start + len).joinToString(" "))?.let { return it }
            }
        }
        return Result("Telefonda \"${words.joinToString(" ")}\" adında bir uygulama bulamadım.")
    }

    private fun openApp(name: String): Result? {
        val qs = candidates(name).map { norm(it) }.filter { it.length >= 2 }.distinct()
        if (qs.isEmpty()) return null
        val pm = ctx.packageManager
        val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
        val labels = list.map { norm(it.loadLabel(pm).toString()) }
        fun find(test: (String, String) -> Boolean): Int {
            for (q in qs) labels.forEachIndexed { i, l -> if (test(l, q)) return i }
            return -1
        }
        var idx = find { l, q -> l == q }
        if (idx < 0) idx = find { l, q -> l.startsWith(q) && q.length >= 3 }
        if (idx < 0) idx = find { l, q -> l.split(' ').contains(q) && q.length >= 3 }
        if (idx < 0) idx = find { l, q -> l.contains(q) && q.length >= 4 }
        if (idx < 0) return null
        val hit = list[idx]
        val label = hit.loadLabel(pm).toString()
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(hit.activityInfo.packageName, hit.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return overlayHint(startActivity(i), "$label açılıyor.")
    }

    // ================================================================ Seyir

    private fun seyirPackage(): String? {
        val pm = ctx.packageManager
        return pm.queryIntentServices(Intent("me.aap.fermata.action.MediaService"), 0)
            .map { it.serviceInfo.packageName }
            .sortedByDescending { it.startsWith("tr.seyir") }
            .firstOrNull()
    }

    /**
     * Seyir komutu hemen değil, Jarvis sustuktan ve ses odağını bıraktıktan sonra çalışır.
     * Araçta Android Auto, Jarvis konuşurken / dinlerken Seyir'i duraklatıyordu; komut o arada
     * gidince boşa çıkıyordu.
     */
    private var pendingSeyir: (() -> Unit)? = null

    fun takePending(): (() -> Unit)? = pendingSeyir.also { pendingSeyir = null }

    private fun withSeyir(action: (MediaController) -> Unit): Boolean {
        if (seyirPackage() == null) return false
        pendingSeyir = { runSeyir(action) }
        return true
    }

    /** Seyir'in medya servisine bağlanıp işi yapar; çalma komutunda çalmazsa bir kez daha "çal" der. */
    private var wantPlay = false

    private fun runSeyir(action: (MediaController) -> Unit): Boolean {
        val pkg = seyirPackage() ?: return false
        val cn = ComponentName(pkg, "me.aap.fermata.media.service.FermataMediaService")
        var browser: MediaBrowser? = null
        browser = MediaBrowser(ctx, cn, object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() {
                try {
                    val b = browser ?: return
                    val c = MediaController(ctx, b.sessionToken)
                    action(c)
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        try {
                            val st = c.playbackState?.state
                            // durdurma dışındaki komutlardan sonra hâlâ çalmıyorsa başlat
                            if (wantPlay && st != android.media.session.PlaybackState.STATE_PLAYING &&
                                st != android.media.session.PlaybackState.STATE_BUFFERING &&
                                st != android.media.session.PlaybackState.STATE_CONNECTING
                            ) c.transportControls.play()
                        } catch (_: Throwable) {
                        }
                    }, 2500)
                } catch (_: Throwable) {
                }
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ browser?.disconnect() }, 5000)
            }
        }, null)
        browser.connect()
        return true
    }

    private fun openSeyir(): Boolean {
        val pkg = seyirPackage() ?: return false
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return startActivity(i)
    }

    private fun seyir(t: String): Result? {
        val media = listOf("radyo", "müzik", "şarkı", "parça", "kanal", "seyir", "televizyon", "tv")
        val isMedia = media.any { t.contains(it) }
        val stop = Regex("^(durdur|duraklat|dur|müziği durdur|radyoyu durdur|radyoyu kapat|müziği kapat|kapat radyoyu)$")
        val next = Regex("(sonraki|ileri|geç|değiştir|başka (kanal|şarkı|radyo))")
        val prev = Regex("(önceki|geri al|bir önceki)")

        if (stop.containsMatchIn(t) || (isMedia && (t.contains("durdur") || t.contains("kapat")))) {
            if (seyirPackage() == null) return Result("Seyir yüklü değil.")
            withSeyir { wantPlay = false; it.transportControls.pause() }
            return Result("Durdurdum.", keepListening = false, endConversation = true)
        }
        if (t == "devam" || t == "devam et" || t == "oynat" || t == "çal") {
            withSeyir { wantPlay = true; it.transportControls.play() }
            return Result("", keepListening = false, endConversation = true)
        }
        if (isMedia && next.containsMatchIn(t) || t == "sonraki" || t == "geç") {
            withSeyir { wantPlay = true; it.transportControls.skipToNext() }
            return Result("", keepListening = false, endConversation = true)
        }
        if (isMedia && prev.containsMatchIn(t) || t == "önceki") {
            withSeyir { wantPlay = true; it.transportControls.skipToPrevious() }
            return Result("", keepListening = false, endConversation = true)
        }
        if (t.contains("televizyon") || Regex("(^|\\s)tv(\\s|$)").containsMatchIn(t) || t.contains("seyir")) {
            if (t.contains("aç") || t.contains("başlat") || t.contains("göster")) {
                return overlayHint(openSeyir(), "Seyir açılıyor.")
            }
        }
        if (!isMedia && !t.endsWith(" çal") && !t.endsWith(" fm aç") && !t.contains(" fm")) return null

        val playVerb = Regex("\\s*(aç|çal|başlat|oynat|dinlet|koy)$")
        if (!playVerb.containsMatchIn(t)) return null
        // "power fm aç", "kral radyoyu aç", "tarkan çal", "radyo aç", "müzik çal"
        var q = t.replace(playVerb, "").trim()
        q = q.replace(Regex("\\b(radyoyu|radyosunu|radyosu|müziği|müzik|şarkıyı|şarkısını|şarkı|bir|biraz|kanalını|kanalı|kanal|radyo|seyir'de|seyirde)\\b"), " ")
            .replace(Regex("\\s+"), " ").trim()
        if (seyirPackage() == null) return Result("Seyir yüklü değil.")
        return if (q.isEmpty()) {
            withSeyir { wantPlay = true; it.transportControls.play() }
            Result("", keepListening = false, endConversation = true)
        } else {
            withSeyir { wantPlay = true; it.transportControls.playFromSearch(q, null) }
            Result("$q açılıyor.", keepListening = false, endConversation = true)
        }
    }

    /** Ayarlar: "Diğer uygulamaların üzerinde göster" izni var mı? */
    fun canOverlay() = Settings.canDrawOverlays(ctx)
}
