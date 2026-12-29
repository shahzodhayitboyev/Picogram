#include <jni.h>
#include <string>
#include "whisper.h"

// Natija UTF-8 baytlar: NewStringUTF emoji va buzuq ketma-ketlikda ilovani yiqitadi.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_org_picogram_messenger_Whisper_run(JNIEnv *env, jclass, jstring model, jfloatArray audio, jstring lang, jint threads) {
    const char *path = env->GetStringUTFChars(model, nullptr);
    whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);
    env->ReleaseStringUTFChars(model, path);
    if (ctx == nullptr) return nullptr;

    const char *language = env->GetStringUTFChars(lang, nullptr);
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads;
    params.language = language;
    params.translate = false;
    params.no_timestamps = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_special = false;
    params.print_timestamps = false;

    jfloat *samples = env->GetFloatArrayElements(audio, nullptr);
    int status = whisper_full(ctx, params, samples, env->GetArrayLength(audio));
    env->ReleaseFloatArrayElements(audio, samples, JNI_ABORT);
    env->ReleaseStringUTFChars(lang, language);

    jbyteArray result = nullptr;
    if (status == 0) {
        std::string text;
        for (int i = 0; i < whisper_full_n_segments(ctx); i++) text += whisper_full_get_segment_text(ctx, i);
        result = env->NewByteArray((jsize) text.size());
        if (result != nullptr) {
            env->SetByteArrayRegion(result, 0, (jsize) text.size(), reinterpret_cast<const jbyte *>(text.data()));
        }
    }
    whisper_free(ctx);
    return result;
}
