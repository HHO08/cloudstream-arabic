#!/usr/bin/env bash
# اختبار حقيقي للمزوّدين: يترجم الكود مع ستَب مطابق لمكتبة CloudStream،
# ثم يشغّل getMainPage/search/load/loadLinks فعلياً على الشبكة.
#
# الاستخدام:  bash tools/harness/run.sh [مسار kotlinc]
set -euo pipefail

KOTLINC="${1:-kotlinc}"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

CORE="$ROOT/core/src/main/kotlin/com/arcloud/core"
CP_DIR="$WORK/lib"
mkdir -p "$CP_DIR"

echo "→ تنزيل الاعتماديات (مرة واحدة)..."
[ -f "$CP_DIR/coroutines.jar" ] || curl -sL -m 120 -o "$CP_DIR/coroutines.jar" \
  "https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.8.1/kotlinx-coroutines-core-jvm-1.8.1.jar"
[ -f "$CP_DIR/json.jar" ] || curl -sL -m 60 -o "$CP_DIR/json.jar" \
  "https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar"

SRC="$CORE/ArText.kt $CORE/ArQuality.kt $CORE/ArEpisodes.kt $CORE/ArSubs.kt $CORE/ArLive.kt"
SRC="$SRC $CORE/ArRss.kt $CORE/ArHttp.kt $CORE/ArLinks.kt"
SRC="$SRC $ROOT/LiveArabic/src/main/kotlin/com/arcloud/live/IptvArabic.kt"
SRC="$SRC $ROOT/LiveArabic/src/main/kotlin/com/arcloud/live/ArabicNews.kt"
SRC="$SRC $ROOT/WorldTV/src/main/kotlin/com/arcloud/worldtv/WorldLive.kt"
SRC="$SRC $ROOT/WorldTV/src/main/kotlin/com/arcloud/worldtv/ArabicRadio.kt"
SRC="$SRC $ROOT/CinemaArabic/src/main/kotlin/com/arcloud/cinema/ArchiveArabic.kt"
SRC="$SRC $ROOT/CinemaArabic/src/main/kotlin/com/arcloud/cinema/PublicDomain.kt"
SRC="$SRC $ROOT/OpenMedia/src/main/kotlin/com/arcloud/open/Podcasts.kt"
SRC="$SRC $ROOT/OpenMedia/src/main/kotlin/com/arcloud/open/QuranRecitations.kt"
SRC="$SRC $ROOT/OpenMedia/src/main/kotlin/com/arcloud/open/Audiobooks.kt"
SRC="$SRC $ROOT/OpenMedia/src/main/kotlin/com/arcloud/open/WikimediaVideos.kt"
SRC="$SRC $ROOT/OpenMedia/src/main/kotlin/com/arcloud/open/NasaVideos.kt"

echo "→ ترجمة (ستَب + المحرّك + 11 مزوّداً)..."
# shellcheck disable=SC2086
"$KOTLINC" "$ROOT"/tools/harness/stubs/*.kt $SRC "$ROOT/tools/harness/Harness.kt" \
  -cp "$CP_DIR/coroutines.jar:$CP_DIR/json.jar" -include-runtime -d "$WORK/harness.jar" 2>&1 \
  | grep -E "error:" && { echo "فشلت الترجمة"; exit 1; } || true

echo "→ تشغيل الاختبار على الشبكة..."
java -Dfile.encoding=UTF-8 -cp "$WORK/harness.jar:$CP_DIR/coroutines.jar:$CP_DIR/json.jar" HarnessKt
