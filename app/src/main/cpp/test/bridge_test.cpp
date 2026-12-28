// Host test of the native part of the web tools. Builds against the library compiled for this computer, so it needs no phone.
// It sends nothing over the network: every fetch here is refused by the library's own guard before a connection is made.
// Run: scripts/test-web-bridge.sh
#include <cstdio>
#include <string>

#include "../aura_web.h"

static int failures = 0;
#define CHECK(cond)                                                                 \
    do {                                                                            \
        if (!(cond)) { std::printf("FAIL %s:%d  %s\n", __FILE__, __LINE__, #cond); ++failures; } \
    } while (0)

static bool has(const std::string &text, const char *needle) { return text.find(needle) != std::string::npos; }

static void extraction_keeps_titles_and_paragraphs_and_drops_scripts_and_menus() {
    const std::string html =
        "<html><head><title>A story</title><script>var secret='SCRIPT_TEXT'</script><style>.x{}</style></head><body>"
        "<nav><ul><li>MENU_ITEM</li></ul></nav><h1>The headline</h1><p>First paragraph.</p>"
        "<form><p>FORM_TEXT</p></form><p>Second paragraph &amp; more.</p><footer><p>FOOTER_TEXT</p></footer></body></html>";
    const aura::Extracted e = aura::extract_text("https://example.com/story", html);
    CHECK(e.ok);
    CHECK(has(e.json, "A story"));
    CHECK(has(e.json, "The headline"));
    CHECK(has(e.json, "First paragraph."));
    CHECK(has(e.json, "Second paragraph & more."));
    CHECK(!has(e.json, "SCRIPT_TEXT"));
    CHECK(!has(e.json, "MENU_ITEM"));
}

static void extraction_survives_a_nul_byte_and_a_bad_address() {
    std::string html = "<html><body><p>one";
    html.push_back('\0');
    html += "two</p></body></html>";
    CHECK(aura::extract_text("https://example.com/", html).ok);
    CHECK(!aura::extract_text("file:///etc/passwd", "<p>x</p>").ok);
    CHECK(!aura::extract_text("not a url", "<p>x</p>").ok);
}

static void private_and_local_addresses_are_refused_without_a_connection() {
    const char *blocked[] = {
        "http://127.0.0.1:1/", "http://127.0.0.1/", "http://[::1]/", "http://10.0.0.1/", "http://192.168.1.1/",
        "http://172.16.0.1/", "http://169.254.169.254/latest/meta-data/", "http://localhost/", "http://0.0.0.0/",
    };
    for (const char *url : blocked) {
        const aura::Fetched f = aura::fetch(url, "text/html", 1000);
        if (f.plan != "stop" || f.detail != "ssrf_blocked") {
            std::printf("not refused: %s plan=%s detail=%s\n", url, f.plan.c_str(), f.detail.c_str());
            ++failures;
        }
        CHECK(!f.has_body);
    }
}

static void only_http_and_https_are_fetched() {
    for (const char *url : {"file:///etc/passwd", "ftp://example.com/", "javascript:alert(1)", "", "http://"}) {
        CHECK(aura::fetch(url, "text/html", 1000).plan == "error");
    }
    CHECK(aura::fetch(std::string("http://example.com/\0x", 20), "text/html", 1000).plan == "error");
}

int main() {
    extraction_keeps_titles_and_paragraphs_and_drops_scripts_and_menus();
    extraction_survives_a_nul_byte_and_a_bad_address();
    private_and_local_addresses_are_refused_without_a_connection();
    only_http_and_https_are_fetched();
    std::printf(failures == 0 ? "bridge tests passed\n" : "%d check(s) failed\n", failures);
    return failures == 0 ? 0 : 1;
}
