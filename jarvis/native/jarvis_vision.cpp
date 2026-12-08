// Jarvis: fotoğrafı anlama (Qwen 3.5 + görme modeli, llama.cpp mtmd).
// Sohbet modelinden bağımsız çalışır: modeli ve görme dosyasını açar, cevabı üretir, hepsini kapatır.

#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <string>
#include <thread>

#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"

#define TAG "JarvisVision"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)

static std::string to_str(JNIEnv *env, jstring s) {
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string r(c ? c : "");
    env->ReleaseStringUTFChars(s, c);
    return r;
}

static jbyteArray to_bytes(JNIEnv *env, const std::string &s) {
    jbyteArray a = env->NewByteArray((jsize) s.size());
    env->SetByteArrayRegion(a, 0, (jsize) s.size(), reinterpret_cast<const jbyte *>(s.data()));
    return a;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_tr_seyir_jarvis_Vision_describe(JNIEnv *env, jobject /*thiz*/,
                                     jstring jModel, jstring jMmproj, jstring jImage,
                                     jstring jSystem, jstring jQuestion, jint maxTokens) {
    const std::string model_path = to_str(env, jModel);
    const std::string mmproj_path = to_str(env, jMmproj);
    const std::string image_path = to_str(env, jImage);
    const std::string system = to_str(env, jSystem);
    const std::string question = to_str(env, jQuestion);

    const int hw = (int) std::thread::hardware_concurrency();
    const int n_threads = std::max(2, std::min(6, hw - 2));

    llama_model_params mp = llama_model_default_params();
    llama_model *model = llama_model_load_from_file(model_path.c_str(), mp);
    if (!model) return to_bytes(env, "!HATA: model açılamadı");

    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = 4096;
    cp.n_batch = 1024;
    cp.n_ubatch = 1024;
    cp.n_threads = n_threads;
    cp.n_threads_batch = n_threads;
    llama_context *ctx = llama_init_from_model(model, cp);
    if (!ctx) {
        llama_model_free(model);
        return to_bytes(env, "!HATA: bellek yetmedi");
    }

    mtmd_context_params mcp = mtmd_context_params_default();
    mcp.use_gpu = false;
    mcp.n_threads = n_threads;
    mcp.print_timings = false;
    mcp.warmup = false;
    mcp.image_max_tokens = 512; // telefonda hızlı olsun diye resmi sınırla
    mtmd_context *mctx = mtmd_init_from_file(mmproj_path.c_str(), model, mcp);
    if (!mctx) {
        llama_free(ctx);
        llama_model_free(model);
        return to_bytes(env, "!HATA: görme dosyası açılamadı");
    }

    std::string out;
    mtmd_helper_bitmap_wrapper bw = mtmd_helper_bitmap_init_from_file(
            mctx, image_path.c_str(), false, mtmd_helper_init_opt_default());
    mtmd_bitmap *bmp = bw.bitmap;
    mtmd_input_chunks *chunks = mtmd_input_chunks_init();
    llama_sampler *smpl = nullptr;

    do {
        if (!bmp) {
            out = "!HATA: fotoğraf okunamadı";
            break;
        }
        std::string prompt =
                "<|im_start|>system\n" + system + "<|im_end|>\n"
                "<|im_start|>user\n" + std::string(mtmd_default_marker()) + "\n" + question + "<|im_end|>\n"
                "<|im_start|>assistant\n<think>\n\n</think>\n\n";
        mtmd_input_text txt{prompt.c_str(), prompt.size(), true, true};
        const mtmd_bitmap *bitmaps[1] = {bmp};
        if (mtmd_tokenize(mctx, chunks, &txt, bitmaps, 1) != 0) {
            out = "!HATA: fotoğraf işlenemedi";
            break;
        }
        llama_pos n_past = 0;
        LOGI("eval: %zu tokens", mtmd_helper_get_n_tokens(chunks));
        if (mtmd_helper_eval_chunks(mctx, ctx, chunks, 0, 0, (int32_t) cp.n_batch, true, &n_past) != 0) {
            out = "!HATA: fotoğraf değerlendirilemedi";
            break;
        }

        const llama_vocab *vocab = llama_model_get_vocab(model);
        smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
        llama_sampler_chain_add(smpl, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.1f, 0.0f, 0.0f));
        llama_sampler_chain_add(smpl, llama_sampler_init_top_k(20));
        llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.8f, 1));
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(0.6f));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

        for (int i = 0; i < maxTokens; i++) {
            llama_token tok = llama_sampler_sample(smpl, ctx, -1);
            if (llama_vocab_is_eog(vocab, tok)) break;
            char buf[256];
            int n = llama_token_to_piece(vocab, tok, buf, sizeof(buf), 0, false);
            if (n > 0) out.append(buf, n);
            llama_batch b = llama_batch_get_one(&tok, 1);
            if (llama_decode(ctx, b) != 0) break;
        }
    } while (false);

    if (smpl) llama_sampler_free(smpl);
    mtmd_input_chunks_free(chunks);
    if (bmp) mtmd_bitmap_free(bmp);
    mtmd_free(mctx);
    llama_free(ctx);
    llama_model_free(model);
    return to_bytes(env, out);
}
