// JNI side of com.aura.app.tools.MaraudersNative. Strings cross as UTF-8 byte arrays: JNI's own string functions use
// "modified UTF-8", which cannot hold a page's emoji.
#include <jni.h>

#include <string>

#include "aura_web.h"

namespace {

std::string to_string(JNIEnv *env, jbyteArray bytes) {
    if (bytes == nullptr) return "";
    const jsize n = env->GetArrayLength(bytes);
    std::string out(static_cast<size_t>(n), '\0');
    if (n > 0) env->GetByteArrayRegion(bytes, 0, n, reinterpret_cast<jbyte *>(out.data()));
    return out;
}

jbyteArray to_bytes(JNIEnv *env, const std::string &s) {
    jbyteArray out = env->NewByteArray(static_cast<jsize>(s.size()));
    if (out != nullptr && !s.empty()) env->SetByteArrayRegion(out, 0, static_cast<jsize>(s.size()), reinterpret_cast<const jbyte *>(s.data()));
    return out;
}

}  // namespace

extern "C" {

// fetch(url, accept, maxBodyBytes): [plan, detail, status, kind, finalUrl, body or null]
JNIEXPORT jobjectArray JNICALL Java_com_aura_app_tools_MaraudersNative_fetch(
    JNIEnv *env, jobject, jbyteArray url, jbyteArray accept, jlong max_body_bytes) {
    const aura::Fetched f = aura::fetch(to_string(env, url), to_string(env, accept), max_body_bytes < 0 ? 0 : static_cast<uint64_t>(max_body_bytes));
    jclass bytes = env->FindClass("[B");
    jobjectArray out = env->NewObjectArray(6, bytes, nullptr);
    if (out == nullptr) return nullptr;
    env->SetObjectArrayElement(out, 0, to_bytes(env, f.plan));
    env->SetObjectArrayElement(out, 1, to_bytes(env, f.detail));
    env->SetObjectArrayElement(out, 2, to_bytes(env, std::to_string(f.status)));
    env->SetObjectArrayElement(out, 3, to_bytes(env, f.kind));
    env->SetObjectArrayElement(out, 4, to_bytes(env, f.final_url));
    if (f.has_body) env->SetObjectArrayElement(out, 5, to_bytes(env, f.body));
    return out;
}

// extractText(url, html): [ "1" or "0", json or error message ]
JNIEXPORT jobjectArray JNICALL Java_com_aura_app_tools_MaraudersNative_extractText(
    JNIEnv *env, jobject, jbyteArray url, jbyteArray html) {
    const aura::Extracted e = aura::extract_text(to_string(env, url), to_string(env, html));
    jclass bytes = env->FindClass("[B");
    jobjectArray out = env->NewObjectArray(2, bytes, nullptr);
    if (out == nullptr) return nullptr;
    env->SetObjectArrayElement(out, 0, to_bytes(env, e.ok ? "1" : "0"));
    env->SetObjectArrayElement(out, 1, to_bytes(env, e.json));
    return out;
}

}  // extern "C"
