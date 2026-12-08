package tr.seyir.jarvis

/** İndirilebilir yapay zekâ modelleri (Qwen 3.5, GGUF Q4_K_M). */
object Models {
    data class Model(val key: String, val title: String, val size: String, val url: String, val visionSize: String) {
        val fileName get() = url.substringAfterLast('/')
        /** Fotoğrafları anlamak için görme dosyası (mmproj). */
        val mmprojUrl get() = url.replace(fileName, "mmproj-" + fileName.substringBefore("-Q4_K_M") + "-BF16.gguf")
        val mmprojName get() = mmprojUrl.substringAfterLast('/')
    }

    val all = listOf(
        Model(
            "2b", "Orta (2B) · önerilen", "≈1,3 GB · Türkçesi daha iyi, 6 GB+ RAM",
            "https://huggingface.co/lmstudio-community/Qwen3.5-2B-GGUF/resolve/main/Qwen3.5-2B-Q4_K_M.gguf", "≈0,7 GB"
        ),
        Model(
            "0.8b", "Küçük (0.8B)", "≈0,5 GB · hızlı ama Türkçesi zayıf",
            "https://huggingface.co/lmstudio-community/Qwen3.5-0.8B-GGUF/resolve/main/Qwen3.5-0.8B-Q4_K_M.gguf", "≈0,2 GB"
        ),
        Model(
            "4b", "Büyük (4B)", "≈2,7 GB · en akıllı ama yavaş, 8 GB+ RAM",
            "https://huggingface.co/lmstudio-community/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_K_M.gguf", "≈0,7 GB"
        ),
    )

    fun byKey(k: String?) = all.firstOrNull { it.key == k }
}
