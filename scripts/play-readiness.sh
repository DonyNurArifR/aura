#!/usr/bin/env bash
# Mechanical Google Play readiness checks for AURA (items 1 to 9 of the readiness list). Prints one line per check:
#   PASS, FAIL (a rule is broken), or BLOCKED (cannot be done here and needs the owner, e.g. placeholder store art).
# Exit code: 0 all pass, 1 any FAIL, 2 no FAIL but something is BLOCKED. It never prints a password, a key or a token.
#
# Needs: JAVA_HOME (JDK 21), AURA_DESKTOP_JDK (JDK 25 or newer, for the desktop tests; without it they fail with UnsupportedClassVersionError), python3 with Pillow, bundletool (BUNDLETOOL=/path/to/bundletool.jar, or `bundletool` on PATH).
# Options: --no-build   reuse the last build and lint output instead of building again
#          --reproducible   also build the bundle a second time from clean and compare (slow)
# Device results (instrumented tests) are read from app/build/outputs/androidTest-results; run them first:
#   ./gradlew :app:connectedLiveDebugAndroidTest :app:connectedDemoDebugAndroidTest   (arm64 emulator, API 33 or newer)
set -uo pipefail
cd "$(dirname "$0")/.."

BUILD=1; REPRO=0
for a in "$@"; do case "$a" in --no-build) BUILD=0 ;; --reproducible) REPRO=1 ;; *) echo "unknown option $a"; exit 64 ;; esac; done

FAILS=0; BLOCKED=0
pass()    { echo "PASS     $1"; }
fail()    { echo "FAIL     $1"; FAILS=$((FAILS+1)); }
blocked() { echo "BLOCKED  $1"; BLOCKED=$((BLOCKED+1)); }
check()   { if eval "$2" >/dev/null 2>&1; then pass "$1"; else fail "$1"; fi; }

MIN_TARGET=36                # Google Play: new apps and updates must target API 36 or higher from 2026-08-31
LAST_GITHUB_VERSIONCODE=16   # v2.1.0, the last build anyone could have installed
LAST_PLAY_VERSIONCODE=0      # nothing has been published to Google Play yet
GRADLE=./gradlew
AAB=app/build/outputs/bundle/liveRelease/app-live-release.aab
MANIFEST=$(ls app/build/intermediates/merged_manifests/liveRelease/*/AndroidManifest.xml 2>/dev/null | head -1)

echo "== 1. Release bundle"
if [ $BUILD = 1 ]; then
  if $GRADLE -q :app:bundleLiveRelease >/dev/null 2>&1; then pass "bundleLiveRelease builds with R8"; else fail "bundleLiveRelease builds with R8"; fi
fi
MANIFEST=$(ls app/build/intermediates/merged_manifests/liveRelease/*/AndroidManifest.xml 2>/dev/null | head -1)
if [ -f "$AAB" ]; then
  BT=${BUNDLETOOL:-}
  if [ -n "$BT" ] && [ -f "$BT" ]; then RUN_BT=("${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar "$BT"); elif command -v bundletool >/dev/null; then RUN_BT=(bundletool); else RUN_BT=(); fi
  if [ ${#RUN_BT[@]} -eq 0 ]; then fail "bundletool validate (bundletool not found; set BUNDLETOOL)"
  elif "${RUN_BT[@]}" validate --bundle="$AAB" >/dev/null 2>&1; then pass "bundletool validate"; else fail "bundletool validate"; fi
  LISTING=$(unzip -l "$AAB")   # read once: grep -q closing a pipe early would trip pipefail
  if grep -q "lib/arm64-v8a/libmarauders_ffi.so" <<<"$LISTING" && grep -q "lib/arm64-v8a/libaura_web.so" <<<"$LISTING"; then pass "bundle holds both web libraries"; else fail "bundle holds both web libraries"; fi
  # A bundle signed with the Android debug key must never be uploaded. Unsigned (no key here) or the real upload key is fine.
  if grep -qE "META-INF/.*\.(RSA|DSA|EC)" <<<"$LISTING"; then
    CERT=$(keytool -printcert -jarfile "$AAB" 2>/dev/null || true)
    if grep -q "CN=Android Debug" <<<"$CERT"; then fail "bundle is not signed with the debug key"; else pass "bundle is signed, and not with the debug key"; fi
  else pass "bundle is unsigned here (the upload key does not exist on this machine)"; fi
else fail "release bundle exists at $AAB"; fi
if [ $REPRO = 1 ]; then
  cp "$AAB" /tmp/aura-repro-1.aab 2>/dev/null
  KEEP=$(mktemp -d); [ -d app/build/outputs/androidTest-results ] && cp -R app/build/outputs/androidTest-results "$KEEP/"   # clean would delete the device test results
  $GRADLE -q :app:clean >/dev/null 2>&1; $GRADLE -q :app:bundleLiveRelease >/dev/null 2>&1
  if [ -d "$KEEP/androidTest-results" ]; then mkdir -p app/build/outputs && cp -R "$KEEP/androidTest-results" app/build/outputs/; fi; rm -rf "$KEEP"
  if python3 - "$AAB" /tmp/aura-repro-1.aab <<'PY'
import sys,zipfile,hashlib
a,b=(zipfile.ZipFile(p) for p in sys.argv[1:3])
h=lambda z:{n:hashlib.sha256(z.read(n)).hexdigest() for n in z.namelist()}
x,y=h(a),h(b)
bad=[n for n in x if x[n]!=y.get(n)]
sys.exit(0 if x.keys()==y.keys() and not bad else 1)
PY
  then pass "two clean builds of the same commit give identical bundle contents"; else fail "two clean builds of the same commit give identical bundle contents"; fi
  rm -f /tmp/aura-repro-1.aab
fi
# Nothing secret in the repository.
if git ls-files | grep -qiE '\.(jks|keystore|p12|pfx)$|keystore\.properties$'; then fail "no key store or key properties file is tracked"; else pass "no key store or key properties file is tracked"; fi
if git ls-files -z | xargs -0 grep -IlE '(storePassword|keyPassword)[[:space:]]*=[[:space:]]*[^[:space:]$]' 2>/dev/null | grep -v '^scripts/\|^app/build.gradle.kts$' | grep -q .; then fail "no signing password is written in a tracked file"; else pass "no signing password is written in a tracked file"; fi

echo "== 2. SDK levels"
TARGET=$(sed -n 's/.*targetSdk = \([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)
COMPILE=$(sed -n 's/.*compileSdk { version = release(\([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)
MINSDK=$(sed -n 's/.*minSdk = \([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)
check "targetSdk $TARGET >= $MIN_TARGET" "[ '${TARGET:-0}' -ge $MIN_TARGET ]"
check "compileSdk $COMPILE >= $MIN_TARGET" "[ '${COMPILE:-0}' -ge $MIN_TARGET ]"
check "minSdk is 33 (is $MINSDK)" "[ '${MINSDK:-0}' = 33 ]"

echo "== 3. Version"
VC=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)
VN=$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -1)
check "versionCode $VC > last Google Play code $LAST_PLAY_VERSIONCODE" "[ '${VC:-0}' -gt $LAST_PLAY_VERSIONCODE ]"
check "versionCode $VC > last GitHub release code $LAST_GITHUB_VERSIONCODE (versionName $VN)" "[ '${VC:-0}' -gt $LAST_GITHUB_VERSIONCODE ]"

echo "== 4. Tests"
if [ $BUILD = 1 ]; then
  if $GRADLE -q :core:test :app:testLiveDebugUnitTest :app:testDemoDebugUnitTest :desktop:test --no-build-cache >/dev/null 2>&1; then pass "unit tests: core, live, demo, desktop"; else fail "unit tests: core, live, demo, desktop"; fi
fi
python3 - <<'PY'
import glob,re,sys
def tally(pattern):
    t=f=e=0; files=glob.glob(pattern)
    for x in files:
        m=re.search(r'tests="(\d+)"[^>]*?failures="(\d+)"[^>]*?errors="(\d+)"|tests="(\d+)" skipped="\d+" failures="(\d+)" errors="(\d+)"',open(x).read(900))
        if not m: continue
        g=[v for v in m.groups() if v is not None]; t+=int(g[0]); f+=int(g[1]); e+=int(g[2])
    return len(files),t,f,e
bad=0
for name,pat in (("unit core","core/build/test-results/test/TEST-*.xml"),("unit live","app/build/test-results/testLiveDebugUnitTest/TEST-*.xml"),
                 ("unit demo","app/build/test-results/testDemoDebugUnitTest/TEST-*.xml"),("unit desktop","desktop/build/test-results/test/TEST-*.xml"),
                 ("device live","app/build/outputs/androidTest-results/connected/debug/flavors/live/TEST-*.xml"),
                 ("device demo","app/build/outputs/androidTest-results/connected/debug/flavors/demo/TEST-*.xml")):
    n,t,f,e=tally(pat)
    ok = n>0 and t>0 and f==0 and e==0
    print(("PASS     " if ok else "FAIL     ")+f"{name}: {t} tests, {f} failures, {e} errors"+("" if n else " (no result files: run the connected tests on an emulator)"))
    bad += 0 if ok else 1
sys.exit(bad)
PY
FAILS=$((FAILS+$?))

echo "== 5. Manifest and data"
if [ -z "$MANIFEST" ]; then fail "merged release manifest found (build first)"; else
python3 - "$MANIFEST" <<'PY'
import sys,re,subprocess,pathlib
m=open(sys.argv[1]).read()
src=lambda *pats: subprocess.run(["grep","-rlE","|".join(pats),"app/src","core/src/main","shared/src/main"],capture_output=True,text=True).stdout.strip()!=""
privacy=pathlib.Path("PRIVACY.md").read_text().lower()
res=[]
perms=sorted(set(re.findall(r'<uses-permission[^>]*android:name="([^"]+)"',m)))
# permission -> (how the code uses it, words PRIVACY.md must contain)
rules={
 "android.permission.INTERNET":(("HttpURLConnection","mm_fetch"),("internet","hugging face")),
 "android.permission.RECORD_AUDIO":(("RECORD_AUDIO",),("microphone",)),
 "android.permission.FOREGROUND_SERVICE":(("startForeground",),("foreground service",)),
 "android.permission.FOREGROUND_SERVICE_DATA_SYNC":(("FOREGROUND_SERVICE_TYPE_DATA_SYNC",),("foreground service",)),
 "android.permission.POST_NOTIFICATIONS":(("POST_NOTIFICATIONS",),("notifications",)),
 "com.android.alarm.permission.SET_ALARM":(("ACTION_SET_ALARM",),("alarm",)),
 "android.permission.READ_CONTACTS":(("READ_CONTACTS",),("contacts",)),
 "android.permission.READ_CALENDAR":(("READ_CALENDAR",),("calendar",)),
 "android.permission.WRITE_CALENDAR":(("WRITE_CALENDAR",),("calendar",)),
}
for p in perms:
    if p == "com.aura.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION":
        res.append((True,"DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION is the signature permission AndroidX Core adds for its own receivers (not a user permission)")); continue
    if p not in rules: res.append((False,f"permission {p} is declared but has no rule: justify it or remove it")); continue
    used,words=rules[p]
    res.append((src(*used),f"{p.split('.')[-1]} is used by the code"))
    res.append((all(w in privacy for w in words),f"{p.split('.')[-1]} is explained in PRIVACY.md"))
banned=[p for p in perms if re.search(r'SMS|CALL_LOG|ACCESSIBILITY|READ_PHONE|SYSTEM_ALERT|MANAGE_EXTERNAL|QUERY_ALL_PACKAGES|ACCESS_.*LOCATION|CAMERA',p)]
res.append((not banned,"no SMS, call log, accessibility, location, camera, all-files or overlay permission"+(f" ({banned})" if banned else "")))
res.append(('android:allowBackup="false"' in m,"allowBackup is false"))
res.append(('dataExtractionRules' in m and pathlib.Path("app/src/main/res/xml/data_extraction_rules.xml").read_text().count("<exclude")>=10,"data extraction rules exclude every domain for backup and transfer"))
res.append(('usesCleartextTraffic="true"' not in m,"no cleartext traffic allowed"))
lit=subprocess.run("grep -rhE '\"http://[a-z0-9]' core/src/main app/src/main/kotlin app/src/live/kotlin shared/src/main | grep -vE 'localhost|127\\.0\\.0\\.1'",shell=True,capture_output=True,text=True).stdout.strip()
res.append((lit=="","no http:// string literal in the code (licence text may mention http:// links)"+(": "+lit[:80] if lit else "")))
# Exported components: only launcher aliases (and the AndroidX profile receiver, protected by the DUMP permission).
exp=re.findall(r'<(activity|activity-alias|service|receiver|provider)\b([^>]*?)android:exported="true"([^>]*)>',m,re.S)
names=[re.search(r'android:name="([^"]+)"',a+b).group(1) for _,a,b in exp if re.search(r'android:name="([^"]+)"',a+b)]
odd=[n for n in names if not re.search(r'\.Icon\d\d$',n) and "ProfileInstallReceiver" not in n]
nicons=len([n for n in names if re.search(r"Icon\d\d$",n)])
res.append((not odd,"exported components are only the %d launcher aliases and the AndroidX profile receiver%s"%(nicons," (unexpected: %s)"%odd if odd else "")))
svc=re.findall(r'<service[^>]*DownloadService[^>]*>',m,re.S)
res.append((bool(svc) and 'foregroundServiceType="dataSync"' in svc[0] and 'specialUse' not in m,"the download service is a dataSync foreground service, and nothing uses specialUse"))
res.append(("onTimeout" in pathlib.Path("app/src/live/kotlin/com/aura/app/live/DownloadService.kt").read_text(),"the download service handles the Android 15 dataSync timeout (onTimeout)"))
res.append(('BIND_ACCESSIBILITY_SERVICE' not in m and 'AccessibilityService' not in subprocess.run("grep -rl AccessibilityService app/src core/src/main shared/src/main || true",shell=True,capture_output=True,text=True).stdout,"no accessibility service"))
bad=0
for ok,msg in res:
    print(("PASS     " if ok else "FAIL     ")+msg); bad+= 0 if ok else 1
sys.exit(bad)
PY
FAILS=$((FAILS+$?))
fi

echo "== 6. Privacy policy"
python3 - <<'PY'
import re,sys,pathlib,subprocess
p=pathlib.Path("PRIVACY.md").read_text().lower()
readme=pathlib.Path("README.md").read_text()
res=[]
res.append(("](privacy.md)" in readme.lower(),"README links PRIVACY.md"))
# Every host a model or voice file is downloaded from must be named in the policy.
hosts=set()
for f in ("core/src/main/kotlin/com/aura/core/ModelCatalog.kt","core/src/main/kotlin/com/aura/core/VoiceCatalog.kt"):
    hosts|=set(re.findall(r'https://([a-z0-9.-]+)',pathlib.Path(f).read_text()))
res.append((bool(hosts) and all(h.lower() in p for h in hosts),f"PRIVACY.md names every download host in the catalogs {sorted(hosts)}"))
res.append(("search address" in p and "only if you turn on" in p and "allow it" in p,"PRIVACY.md describes the user-set search address and per-request approval"))
res.append(("no accounts" in p,"PRIVACY.md says there are no accounts"))
# Judged line by line: a line that names its condition ("off by default", "except", "only if") is not an absolute claim.
absolute=[l for l in p.splitlines() if re.search(r"\b(no network|never leaves|100% offline|fully offline)\b",l) and not re.search(r"off by default|except|only if|unless",l)]
res.append((not absolute,"PRIVACY.md makes no absolute offline claim"))
res.append((("report this reply" in p),"PRIVACY.md covers the report action"))
bad=0
for ok,msg in res: print(("PASS     " if ok else "FAIL     ")+msg); bad+=0 if ok else 1
sys.exit(bad)
PY
FAILS=$((FAILS+$?))

echo "== 7. Store listing text"
L=play/listing/en-US
for spec in "title:30" "short_description:80" "full_description:4000"; do
  f=${spec%%:*}; max=${spec##*:}
  n=$(python3 -c "print(len(open('$L/$f.txt',encoding='utf-8').read().rstrip('\n')))" 2>/dev/null || echo 99999)
  check "$f has $n characters (limit $max)" "[ $n -le $max ] && [ $n -gt 0 ]"
done

echo "== 8. Store assets"
python3 - <<'PY'
import glob,os,sys
from PIL import Image
res=[];blocked=[]
shots=sorted(glob.glob("play/assets/phone/*.png")+glob.glob("play/assets/phone/*.jpg"))
res.append((2<=len(shots)<=8,f"{len(shots)} phone screenshots (2 to 8 allowed)"))
for s in shots:
    im=Image.open(s); w,h=im.size; ok=320<=min(w,h) and max(w,h)<=3840 and max(w,h)/min(w,h)<=2.0 and im.mode in("RGB","P") and os.path.getsize(s)<=8*1024*1024
    res.append((ok,f"{os.path.basename(s)} {w}x{h} {im.mode} ratio {max(w,h)/min(w,h):.2f} (320-3840 per side, ratio <= 2:1, no alpha, <= 8 MB)"))
icon="play/assets/icon-512.png"; feat="play/assets/feature-1024x500.png"
if os.path.exists(icon):
    im=Image.open(icon); res.append((im.size==(512,512) and im.mode=="RGBA" and os.path.getsize(icon)<=1024*1024,f"icon {im.size} {im.mode} {os.path.getsize(icon)//1024} KB (512x512, 32-bit PNG, <= 1024 KB)"))
else: res.append((False,"icon file exists"))
if os.path.exists(feat):
    im=Image.open(feat); res.append((im.size==(1024,500) and im.mode=="RGB",f"feature graphic {im.size} {im.mode} (1024x500, no alpha)"))
else: res.append((False,"feature graphic file exists"))
if os.path.exists("play/assets/PLACEHOLDER.txt"): blocked.append("icon and feature graphic are labelled placeholders: the logo decision is the owner's")
bad=0
for ok,msg in res: print(("PASS     " if ok else "FAIL     ")+msg); bad+=0 if ok else 1
for b in blocked: print("BLOCKED  "+b)
sys.exit(bad+ (100 if blocked else 0))
PY
RC=$?
if [ $RC -ge 100 ]; then BLOCKED=$((BLOCKED+1)); RC=$((RC-100)); echo "(counted as blocked)" >/dev/null; fi
FAILS=$((FAILS+RC))

echo "== 9. Lint"
if [ $BUILD = 1 ]; then $GRADLE -q :app:lintLiveRelease >/dev/null 2>&1; fi
python3 - <<'PY'
import json,sys,os
f="app/build/reports/lint-results-liveRelease.sarif"
if not os.path.exists(f): print("FAIL     release lint report exists"); sys.exit(1)
r=json.load(open(f))["runs"][0]["results"]
errs=[x for x in r if x.get("level")=="error"]
print(("PASS     " if not errs else "FAIL     ")+f"release lint: {len(errs)} errors, {len(r)-len(errs)} warnings")
sys.exit(1 if errs else 0)
PY
FAILS=$((FAILS+$?))

echo
if [ $FAILS -gt 0 ]; then echo "RESULT: $FAILS check(s) FAILED"; exit 1
elif [ $BLOCKED -gt 0 ]; then echo "RESULT: no failures, $BLOCKED blocker(s) for the owner. NOT READY."; exit 2
else echo "RESULT: all checks passed"; exit 0; fi
