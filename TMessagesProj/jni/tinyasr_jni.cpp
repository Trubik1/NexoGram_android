#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdio.h>
#include <string>
#include <vector>
#include <algorithm>
#include <mutex>
#include <android/log.h>
#include "tinyasr/include/tinyasr.h"

#define LOG_TAG "NexoTinyASR"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static std::mutex g_mutex;
static tinyasr_models* g_models = nullptr;
static std::string g_loaded_asr;
static std::string g_loaded_vad;
static std::string g_loaded_para;
static int g_big_cores = 0;

static int pin_to_big_cores() {
    int cap[CPU_SETSIZE];
    int n = 0;
    int max_cap = 0;
    int big = 0;
    for (; n < CPU_SETSIZE; n++) {
        char path[64];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE* f = fopen(path, "r");
        if (!f) break;
        if (fscanf(f, "%d", &cap[n]) != 1) cap[n] = 0;
        fclose(f);
        if (cap[n] > max_cap) max_cap = cap[n];
    }
    if (max_cap <= 0) return 0;
    cpu_set_t set;
    CPU_ZERO(&set);
    for (int i = 0; i < n; i++) {
        if (cap[i] * 10 >= max_cap * 9) {
            CPU_SET(i, &set);
            big++;
        }
    }
    if (big > 0) {
        sched_setaffinity(0, sizeof(set), &set);
    }
    return big;
}

static std::string jstr_to_std(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string out(c ? c : "");
    if (c) env->ReleaseStringUTFChars(s, c);
    return out;
}

static tinyasr_models* ensure_models_locked(
        const std::string& asrPath,
        const std::string& vadPath,
        const std::string& paraPath,
        std::string& errOut) {
    if (g_models && g_loaded_asr == asrPath && g_loaded_vad == vadPath && g_loaded_para == paraPath) {
        return g_models;
    }
    if (g_models) {
        tinyasr_free(g_models);
        g_models = nullptr;
        g_loaded_asr.clear();
        g_loaded_vad.clear();
        g_loaded_para.clear();
    }
    char err[512] = {0};
    tinyasr_models* m = tinyasr_load_file(asrPath.c_str(), vadPath.c_str(), err, sizeof(err));
    if (!m) {
        errOut = err[0] ? err : "tinyasr_load_file failed";
        LOGE("tinyasr_load_file failed: %s", errOut.c_str());
        return nullptr;
    }
    if (!paraPath.empty()) {
        char pErr[256] = {0};
        if (tinyasr_set_para_file(m, paraPath.c_str(), pErr, sizeof(pErr)) != 1) {
            LOGE("tinyasr_set_para_file skipped: %s", pErr);
        }
    }
    g_big_cores = pin_to_big_cores();
    int threads = g_big_cores > 0 ? g_big_cores : 2;
    if (threads > 4) threads = 4;
    tinyasr_set_threads(m, static_cast<uint32_t>(threads));
    LOGI("Loaded tinyasr v%u (threads=%d)", tinyasr_version(), threads);

    g_models = m;
    g_loaded_asr = asrPath;
    g_loaded_vad = vadPath;
    g_loaded_para = paraPath;
    return g_models;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_radolyn_ayugram_nexogram_NexogramLocalVoiceModel_nativeTinyAsrInit(
        JNIEnv* env,
        jclass /* clazz */,
        jstring jAsrPath,
        jstring jVadPath,
        jstring jParaPath) {
    std::string asr = jstr_to_std(env, jAsrPath);
    std::string vad = jstr_to_std(env, jVadPath);
    std::string para = jstr_to_std(env, jParaPath);
    std::lock_guard<std::mutex> lock(g_mutex);
    std::string err;
    tinyasr_models* m = ensure_models_locked(asr, vad, para, err);
    return env->NewStringUTF(m ? "" : err.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_radolyn_ayugram_nexogram_NexogramLocalVoiceModel_nativeTinyAsrFree(
        JNIEnv* /* env */,
        jclass /* clazz */) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_models) {
        tinyasr_free(g_models);
        g_models = nullptr;
        g_loaded_asr.clear();
        g_loaded_vad.clear();
        g_loaded_para.clear();
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_radolyn_ayugram_nexogram_NexogramLocalVoiceModel_nativeTinyAsrTranscribeFile(
        JNIEnv* env,
        jclass /* clazz */,
        jstring jAsrPath,
        jstring jVadPath,
        jstring jParaPath,
        jfloatArray jPcm,
        jstring jLangs) {
    if (!jPcm) return env->NewStringUTF("[]");
    std::string asr = jstr_to_std(env, jAsrPath);
    std::string vad = jstr_to_std(env, jVadPath);
    std::string para = jstr_to_std(env, jParaPath);
    std::string langs = jstr_to_std(env, jLangs);

    jsize len = env->GetArrayLength(jPcm);
    if (len <= 0) return env->NewStringUTF("[]");
    std::vector<float> pcm(len);
    env->GetFloatArrayRegion(jPcm, 0, len, pcm.data());

    std::lock_guard<std::mutex> lock(g_mutex);
    std::string err;
    tinyasr_models* m = ensure_models_locked(asr, vad, para, err);
    if (!m) {
        return env->NewStringUTF("[]");
    }
    pin_to_big_cores();

    tinyasr_file* f = tinyasr_file_new(m, langs.empty() ? nullptr : langs.c_str(), 4);
    if (!f) {
        return env->NewStringUTF("[]");
    }

    // Feed audio in 1-second chunks so sliding window stays bounded
    const size_t chunk = 16000;
    std::string merged = "[";
    bool first = true;

    auto drain = [&]() {
        const char* js = nullptr;
        while ((js = tinyasr_file_next(f)) != nullptr) {
            std::string part(js);
            // Strip outer [ ] and merge objects
            size_t l = part.find('[');
            size_t r = part.rfind(']');
            if (l != std::string::npos && r != std::string::npos && r > l + 1) {
                std::string inner = part.substr(l + 1, r - l - 1);
                if (!inner.empty()) {
                    if (!first) merged += ",";
                    merged += inner;
                    first = false;
                }
            }
        }
    };

    for (size_t off = 0; off < pcm.size(); off += chunk) {
        size_t n = std::min(chunk, pcm.size() - off);
        tinyasr_file_push(f, pcm.data() + off, n);
        drain();
    }
    tinyasr_file_finish(f);
    drain();
    tinyasr_file_free(f);

    merged += "]";
    return env->NewStringUTF(merged.c_str());
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_radolyn_ayugram_nexogram_NexogramLocalVoiceModel_nativeTinyAsrSessionStart(
        JNIEnv* env,
        jclass /* clazz */,
        jstring jAsrPath,
        jstring jVadPath,
        jstring jParaPath,
        jstring jLangs,
        jstring jStartLang) {
    std::string asr = jstr_to_std(env, jAsrPath);
    std::string vad = jstr_to_std(env, jVadPath);
    std::string para = jstr_to_std(env, jParaPath);
    std::string langs = jstr_to_std(env, jLangs);
    std::string startLang = jstr_to_std(env, jStartLang);

    std::lock_guard<std::mutex> lock(g_mutex);
    std::string err;
    tinyasr_models* m = ensure_models_locked(asr, vad, para, err);
    if (!m) return 0L;
    pin_to_big_cores();

    tinyasr_session* s = tinyasr_session_new(
            m,
            langs.empty() ? nullptr : langs.c_str(),
            startLang.empty() ? nullptr : startLang.c_str(),
            nullptr,
            4,
            0);
    return reinterpret_cast<jlong>(s);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_radolyn_ayugram_nexogram_NexogramLocalVoiceModel_nativeTinyAsrSessionPush(
        JNIEnv* env,
        jclass /* clazz */,
        jlong handle,
        jfloatArray jPcm) {
    if (handle == 0L || !jPcm) return env->NewStringUTF("[]");
    jsize len = env->GetArrayLength(jPcm);
    if (len <= 0) return env->NewStringUTF("[]");
    std::vector<float> pcm(len);
    env->GetFloatArrayRegion(jPcm, 0, len, pcm.data());

    std::lock_guard<std::mutex> lock(g_mutex);
    auto* s = reinterpret_cast<tinyasr_session*>(handle);
    const char* js = tinyasr_session_push(s, pcm.data(), pcm.size());
    return env->NewStringUTF(js ? js : "[]");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_radolyn_ayugram_nexogram_NexogramLocalVoiceModel_nativeTinyAsrSessionFinish(
        JNIEnv* env,
        jclass /* clazz */,
        jlong handle) {
    if (handle == 0L) return env->NewStringUTF("[]");
    std::lock_guard<std::mutex> lock(g_mutex);
    auto* s = reinterpret_cast<tinyasr_session*>(handle);
    const char* js = tinyasr_session_finish(s);
    return env->NewStringUTF(js ? js : "[]");
}

extern "C" JNIEXPORT void JNICALL
Java_com_radolyn_ayugram_nexogram_NexogramLocalVoiceModel_nativeTinyAsrSessionFree(
        JNIEnv* /* env */,
        jclass /* clazz */,
        jlong handle) {
    if (handle == 0L) return;
    std::lock_guard<std::mutex> lock(g_mutex);
    auto* s = reinterpret_cast<tinyasr_session*>(handle);
    tinyasr_session_free(s);
}
