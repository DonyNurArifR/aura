#include "aura_web.h"

#include <algorithm>

#include "marauders.h"

namespace aura {
namespace {

// Frees the config on every path out of fetch().
struct Config {
    mm_config_t *ptr = nullptr;
    ~Config() { mm_config_free(ptr); }
};
struct Result {
    mm_result_t *ptr = nullptr;
    ~Result() { mm_result_free(ptr); }
};
struct ExtractedHandle {
    mm_extracted_t *ptr = nullptr;
    ~ExtractedHandle() { mm_extracted_free(ptr); }
};

Fetched failure(const std::string &message) {
    Fetched f;
    f.plan = "error";
    f.detail = message;
    return f;
}

std::string last_error() {
    const char *message = mm_last_error();
    return (message != nullptr && message[0] != '\0') ? message : "unknown error";
}

const char *or_empty(const char *s) { return s != nullptr ? s : ""; }

// The fields to pull out of every page: no selector for the page's identity beyond its title, and the readable blocks in the
// order they appear. Scripts, styles, forms and navigation are not matched by these tags.
constexpr const char *kSchema =
    R"({"name":"page","fields":{"title":{"css":"title","type":"str"},"blocks":{"css":"h1, h2, h3, p","type":"list[str]"}}})";

// Sets every key with one expectation: it works. A key the library rejects means the pinned version no longer matches this
// bridge, and fetching without the guard is never an option, so the caller gets an error and nothing is sent.
bool apply(mm_config_t *cfg, const std::string &accept, uint64_t max_body, std::string &why) {
    struct U64 { const char *key; uint64_t value; };
    const U64 numbers[] = {
        {"connect_timeout_ms", 8000}, {"read_idle_timeout_ms", 10000}, {"total_timeout_ms", 20000},
        {"per_host_delay_ms", 1000},  {"max_body_bytes", max_body},   {"max_redirects", 5},
        {"per_host_concurrency", 1},  {"retries", 1},
    };
    for (const auto &n : numbers) {
        if (mm_config_set_u64(cfg, n.key, n.value) != MM_OK) { why = last_error(); return false; }
    }
    // Guards. true means the guard is on.
    if (mm_config_set_bool(cfg, "robots_respect", true) != MM_OK) { why = last_error(); return false; }
    if (mm_config_set_bool(cfg, "ssrf_block", true) != MM_OK) { why = last_error(); return false; }
    // No cookie jar: nothing a site sets is kept or sent back.
    if (mm_config_set_bool(cfg, "cookies", false) != MM_OK) { why = last_error(); return false; }
    if (mm_config_set_str(cfg, "user_agent", "AURA/2.0 (+https://github.com/DonyNurArifR/aura)") != MM_OK) { why = last_error(); return false; }
    if (mm_config_set_str(cfg, "accept", accept.c_str()) != MM_OK) { why = last_error(); return false; }
    // No "proxy" key is ever set.
    return true;
}

}  // namespace

Fetched fetch(const std::string &url, const std::string &accept, uint64_t max_body_bytes) {
    if (url.find('\0') != std::string::npos) return failure("The address has a NUL byte.");
    Config cfg;
    if (mm_config_new(&cfg.ptr) != MM_OK) return failure(last_error());
    std::string why;
    if (!apply(cfg.ptr, accept, std::clamp(max_body_bytes, kMinBodyBytes, kMaxBodyBytes), why)) return failure(why);

    Result res;
    if (mm_fetch(cfg.ptr, url.c_str(), &res.ptr) != MM_OK) return failure(last_error());

    Fetched out;
    const char *text = nullptr;
    if (mm_result_plan(res.ptr, &text) != MM_OK) return failure(last_error());
    out.plan = or_empty(text);
    text = nullptr;
    if (mm_result_stop_reason(res.ptr, &text) == MM_OK) out.detail = or_empty(text);
    text = nullptr;
    if (mm_result_kind(res.ptr, &text) == MM_OK) out.kind = or_empty(text);
    text = nullptr;
    if (mm_result_final_url(res.ptr, &text) == MM_OK) out.final_url = or_empty(text);
    uint16_t status = 0;
    if (mm_result_status(res.ptr, &status) == MM_OK) out.status = status;
    text = nullptr;
    const int body_rc = mm_result_body(res.ptr, &text);
    if (body_rc == MM_ERR_NUL_IN_DATA) return failure("The page has a NUL byte and cannot be read.");
    if (body_rc == MM_OK && text != nullptr) {
        out.body = text;
        out.has_body = true;
    }
    return out;
}

Extracted extract_text(const std::string &url, const std::string &html) {
    Extracted out;
    std::string clean = html;
    std::replace(clean.begin(), clean.end(), '\0', ' ');
    ExtractedHandle ex;
    if (mm_extract_json(kSchema, url.c_str(), clean.c_str(), &ex.ptr) != MM_OK) {
        out.json = last_error();
        return out;
    }
    const char *json = nullptr;
    if (mm_extracted_json(ex.ptr, &json) != MM_OK || json == nullptr) {
        out.json = last_error();
        return out;
    }
    out.ok = true;
    out.json = json;
    return out;
}

}  // namespace aura
