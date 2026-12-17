#include <jni.h>
#include <string>
#include <vector>
#include <algorithm>
#include <android/log.h>
#include "whisper.h"

#define LOG_TAG "NexoWhisper"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

extern "C" JNIEXPORT jstring JNICALL
Java_com_radolyn_ayugram_nexogram_NexogramLocalVoiceModel_nativeTranscribePcm(
        JNIEnv* env,
        jclass /* clazz */,
        jstring jModelPath,
        jfloatArray jPcm,
        jstring jLang) {
    if (!jModelPath || !jPcm) {
        return env->NewStringUTF("");
    }
    const char* modelPath = env->GetStringUTFChars(jModelPath, nullptr);
    const char* lang = jLang ? env->GetStringUTFChars(jLang, nullptr) : "auto";

    struct whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    struct whisper_context* ctx = whisper_init_from_file_with_params(modelPath, cparams);
    env->ReleaseStringUTFChars(jModelPath, modelPath);

    if (!ctx) {
        if (jLang) env->ReleaseStringUTFChars(jLang, lang);
        LOGE("Failed to init whisper context");
        return env->NewStringUTF("");
    }

    jsize len = env->GetArrayLength(jPcm);
    std::vector<float> pcm(len);
    env->GetFloatArrayRegion(jPcm, 0, len, pcm.data());

    struct whisper_full_params wparams = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    wparams.print_realtime = false;
    wparams.print_progress = false;
    wparams.print_timestamps = false;
    wparams.print_special = false;
    wparams.translate = false;
    wparams.no_context = true;
    wparams.single_segment = false;
    wparams.n_threads = 4;
    wparams.language = lang;

    std::string out;
    if (whisper_full(ctx, wparams, pcm.data(), static_cast<int>(pcm.size())) == 0) {
        int n = whisper_full_n_segments(ctx);
        for (int i = 0; i < n; ++i) {
            const char* seg = whisper_full_get_segment_text(ctx, i);
            if (seg) out += seg;
        }
    } else {
        LOGE("whisper_full failed");
    }

    if (jLang) env->ReleaseStringUTFChars(jLang, lang);
    whisper_free(ctx);
    return env->NewStringUTF(out.c_str());
}
