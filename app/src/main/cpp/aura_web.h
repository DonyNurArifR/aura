// The part of AURA's web tools that touches the marauders C ABI. No JNI in here, so a computer can build and test it.
#pragma once

#include <cstdint>
#include <string>

namespace aura {

// What one fetch came back with. `plan` is "use_http", "needs_browser", "skip", "stop" or "error".
// For "stop" `detail` is the library's reason (robots_disallowed, login_wall, ssrf_blocked...); for "error" it is the message.
struct Fetched {
    std::string plan;
    std::string detail;
    std::string kind;
    std::string final_url;
    std::string body;
    int status = 0;
    bool has_body = false;
};

// Fetches one URL. Every guard is on and none of it can be changed by the caller: robots.txt is respected, private,
// loopback, link-local and metadata addresses are refused, no cookies are kept, no proxy is used, requests to one host
// are spaced at least one second apart, and the body is capped at `max_body_bytes` (kept between kMinBodyBytes and kMaxBodyBytes).
Fetched fetch(const std::string &url, const std::string &accept, uint64_t max_body_bytes);

// The page's title and its headings and paragraphs in document order, as the library's JSON:
// {"url":..,"fields":{"title":"..","blocks":[..]},...}. On failure `ok` is false and `json` is the message.
struct Extracted {
    bool ok = false;
    std::string json;
};
Extracted extract_text(const std::string &url, const std::string &html);

// The library accepts 64 KiB to 100 MiB; the bridge keeps a page between 64 KiB and 2 MiB.
constexpr uint64_t kMinBodyBytes = 64u * 1024u;
constexpr uint64_t kMaxBodyBytes = 2u * 1024u * 1024u;

}  // namespace aura
