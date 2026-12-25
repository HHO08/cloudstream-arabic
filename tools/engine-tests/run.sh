#!/usr/bin/env bash
# اختبار المحرّك بلا Android SDK ولا Gradle: kotlinc عادي.
# الاستخدام:  bash tools/engine-tests/run.sh /path/to/kotlinc
set -euo pipefail
KOTLINC="${1:-kotlinc}"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
CORE="$ROOT/core/src/main/kotlin/com/arcloud/core"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

echo "→ تنزيل بيانات حقيقية للاختبار..."
curl -sL -m 60 -o "$TMP/ara.m3u" "https://iptv-org.github.io/iptv/languages/ara.m3u"
curl -sL -m 60 -o "$TMP/feed.xml" "https://feeds.simplecast.com/54nAGcIl"
curl -sL -m 60 -o "$TMP/ar.srt" "https://archive.org/download/The_Night_of_Counting_the_Years/the-night-of-counting-the-years-1.ar.srt"

"$KOTLINC" \
  "$CORE/ArText.kt" "$CORE/ArRss.kt" "$CORE/ArQuality.kt" "$CORE/ArEpisodes.kt" "$CORE/ArSubs.kt" "$CORE/ArLive.kt" \
  "$ROOT/tools/engine-tests/EngineTest.kt" \
  -include-runtime -d "$TMP/engine-test.jar" 2>&1 | grep -v "^warning:" || true

cd "$TMP" && java -Dfile.encoding=UTF-8 -jar engine-test.jar
