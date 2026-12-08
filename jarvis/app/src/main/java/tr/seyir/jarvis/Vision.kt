package tr.seyir.jarvis

/** Fotoğraf anlama (yerel kod: jarvis_vision.cpp). */
object Vision {
    init {
        System.loadLibrary("ai-chat")
    }

    /** Cevabı UTF-8 bayt olarak döndürür; "!HATA: …" ile başlıyorsa hata vardır. */
    external fun describe(
        model: String, mmproj: String, image: String,
        system: String, question: String, maxTokens: Int
    ): ByteArray
}
