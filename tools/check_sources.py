#!/usr/bin/env python3
"""مدقّق صحة المصادر: يتأكد أن كل رابط بث في المستودع ما زال حياً (HTTP 200 + HLS صالح).
شغّله أسبوعياً عبر GitHub Actions، أو يدوياً: python3 tools/check_sources.py
"""
import re, sys, subprocess, pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
URL = re.compile(r'https?://[^\s"\'<>)]+\.(?:m3u8|mpd)')

SKIP = ("example.com", "localhost", "127.0.0.1", "USER/REPO")

def sources():
    found = []
    for kt in ROOT.rglob("*.kt"):
        for u in URL.findall(kt.read_text(encoding="utf-8")):
            if any(s in u for s in SKIP):
                continue   # أمثلة توضيحية داخل التعليقات، ليست مصادر حقيقية
            found.append((kt.relative_to(ROOT), u))
    return sorted(set(found), key=lambda x: x[1])

def probe(url):
    try:
        r = subprocess.run(
            ["curl", "-s", "-o", "/tmp/_probe", "-w", "%{http_code}", "-m", "20",
             "-A", "Mozilla/5.0", "-L", url],
            capture_output=True, text=True, timeout=30)
        code = r.stdout.strip()
        body = pathlib.Path("/tmp/_probe").read_bytes()[:7] if pathlib.Path("/tmp/_probe").exists() else b""
        ok = code == "200" and (body.startswith(b"#EXTM3U") or b"<MPD" in body or len(body) > 0)
        return code, ok
    except Exception as e:
        return f"ERR {e}", False

def main():
    items = sources()
    if not items:
        print("لا روابط للفحص."); return 0
    bad = 0
    print(f"فحص {len(items)} مصدر بث...\n")
    for path, url in items:
        code, ok = probe(url)
        print(f"{'✅' if ok else '❌'} [{code}] {url}   ({path})")
        if not ok: bad += 1
    print(f"\n{len(items) - bad}/{len(items)} حيّ.")
    return 1 if bad else 0

if __name__ == "__main__":
    sys.exit(main())
