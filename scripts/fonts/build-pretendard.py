#!/usr/bin/env python3
"""Pretendard 가변 폰트를 자체 호스팅용 WOFF2로 다시 잘라 낸다.

산출물(모두 저장소에 커밋)
- static/fonts/pretendard/pretendard-core.<hash>.woff2      : 사이트 공통 글자(라틴·기호·사이트에 실제로 쓰이는 한글) 1파일
- static/fonts/pretendard/pretendard-s<N>.<hash>.woff2      : core에 없는 글자용 폴백 슬라이스(공식 dynamic-subset 분할과 동일한 범위)
- static/fonts/pretendard/pretendard-plus-w300.<hash>.woff2 : 케미스트리 '+' 기호용 가는 굵기(300) 정적 인스턴스
- static/css/pretendard-fallback.css                        : 폴백 슬라이스 @font-face (비차단 로드)
- templates/layout/site-fonts.mustache                      : core preload + core @font-face 인라인 + 폴백 CSS 링크

사용법 (Python 3, `pip install fonttools brotli` 필요)
    python3 scripts/fonts/build-pretendard.py [--cache DIR]

원본은 Pretendard v1.3.9(SIL OFL 1.1, https://github.com/orioncactus/pretendard)를 jsDelivr에서 내려받는다.
글자 집합은 scripts/fonts/pretendard-core-chars.txt 로 관리한다(공개 화면 텍스트 + 템플릿/JS/Java의 한글 문자열 기준).
OFL의 Reserved Font Name 조항을 지키기 위해 파생 폰트 내부 이름은 `tripleS Web Sans`로 바꾼다.
"""
import argparse
import hashlib
import re
import sys
import urllib.request
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

VERSION = "1.3.9"
CDN = f"https://cdn.jsdelivr.net/gh/orioncactus/pretendard@v{VERSION}"
FULL_URL = f"{CDN}/packages/pretendard/dist/web/variable/woff2/PretendardVariable.woff2"
DYN_CSS_URL = f"{CDN}/dist/web/variable/pretendardvariable-dynamic-subset.min.css"

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "src/main/resources"
FONT_DIR = RES / "static/fonts/pretendard"
WGHT_MIN, WGHT_MAX = 400, 900
FAMILY = "Pretendard Variable"


def fetch(url, cache):
    cache.mkdir(parents=True, exist_ok=True)
    dest = cache / re.sub(r"[^A-Za-z0-9_.-]", "_", url.split("/")[-1])
    if not dest.exists():
        with urllib.request.urlopen(url) as r:
            dest.write_bytes(r.read())
    return dest


def parse_ranges(text):
    cps = set()
    for part in text.split(","):
        part = part.strip()
        if not part:
            continue
        part = part[2:] if part[:2].upper() == "U+" else part
        if "-" in part:
            a, b = part.split("-")
            cps.update(range(int(a, 16), int(b, 16) + 1))
        else:
            cps.add(int(part, 16))
    return cps


def to_ranges(cps):
    out, items = [], sorted(cps)
    i = 0
    while i < len(items):
        j = i
        while j + 1 < len(items) and items[j + 1] == items[j] + 1:
            j += 1
        out.append(f"U+{items[i]:X}" if i == j else f"U+{items[i]:X}-{items[j]:X}")
        i = j + 1
    return ",".join(out)


def rename(font):
    name = font["name"]
    for rec in list(name.names):
        if rec.nameID in (1, 16):
            rec.string = "tripleS Web Sans"
        elif rec.nameID in (4,):
            rec.string = "tripleS Web Sans Variable"
        elif rec.nameID in (3,):
            rec.string = "tripleS Web Sans Variable subset"
        elif rec.nameID == 6:
            rec.string = "tripleSWebSans-Variable"
        elif rec.nameID in (2, 17):
            pass


def subset_font(src, cps, out_path_tmp):
    opts = subset.Options()
    opts.flavor = "woff2"
    opts.layout_features = ["*"]
    opts.hinting = False
    opts.notdef_outline = True
    opts.name_IDs = ["*"]
    opts.name_languages = ["*"]
    opts.legacy_kern = False
    font = TTFont(src, lazy=False)
    sub = subset.Subsetter(opts)
    sub.populate(unicodes=sorted(cps))
    sub.subset(font)
    rename(font)
    font.flavor = "woff2"
    font.save(out_path_tmp)
    data = Path(out_path_tmp).read_bytes()
    return data


def write_hashed(stem, data):
    h = hashlib.sha256(data).hexdigest()[:8]
    name = f"{stem}.{h}.woff2"
    (FONT_DIR / name).write_bytes(data)
    return name


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", default=str(Path.home() / ".cache/triplesweb-fonts"))
    args = ap.parse_args()
    cache = Path(args.cache)

    full = fetch(FULL_URL, cache)
    dyn_css = fetch(DYN_CSS_URL, cache).read_text(encoding="utf8")

    core_text = (ROOT / "scripts/fonts/pretendard-core-chars.txt").read_text(encoding="utf8").rstrip("\n")
    core = {ord(c) for c in core_text}

    base = TTFont(full)
    base = instancer.instantiateVariableFont(base, {"wght": (WGHT_MIN, WGHT_MAX)})
    base_path = cache / "base-400-900.ttf"
    base.save(base_path)
    cmap = set(base.getBestCmap())
    core &= cmap

    FONT_DIR.mkdir(parents=True, exist_ok=True)
    for old in FONT_DIR.glob("*.woff2"):
        old.unlink()
    tmp = cache / "tmp.woff2"

    core_name = write_hashed("pretendard-core", subset_font(base_path, core, tmp))

    # 폴백 슬라이스: 공식 dynamic-subset의 unicode-range에서 core 글자를 뺀 나머지
    faces = re.findall(r"subset\.(\d+)\.woff2[^}]*?unicode-range:([^}]*)\}", dyn_css)
    if len(faces) < 80:
        sys.exit(f"dynamic-subset 파싱 실패: {len(faces)}")
    slice_rules = []
    for n, rng in faces:
        cps = (parse_ranges(rng) & cmap) - core
        if not cps:
            continue
        name = write_hashed(f"pretendard-s{n}", subset_font(base_path, cps, tmp))
        slice_rules.append((int(n), name, cps))
    slice_rules.sort()

    # 케미스트리 '+' 기호(font-weight:300) 전용 정적 인스턴스
    thin = instancer.instantiateVariableFont(TTFont(full), {"wght": 300})
    thin_path = cache / "base-300.ttf"
    thin.save(thin_path)
    plus_name = write_hashed("pretendard-plus-w300", subset_font(thin_path, {0x2B}, tmp))

    css = ["/* 생성물: scripts/fonts/build-pretendard.py — 직접 수정하지 않습니다. */",
           f"/* Pretendard v{VERSION} (SIL OFL 1.1) 폴백 슬라이스: core 서브셋에 없는 글자만 필요할 때 내려받습니다. */"]
    for n, name, cps in slice_rules:
        css.append(
            f"@font-face{{font-family:'{FAMILY}';font-style:normal;font-display:swap;"
            f"font-weight:{WGHT_MIN} {WGHT_MAX};"
            f"src:url(../fonts/pretendard/{name}) format('woff2');unicode-range:{to_ranges(cps)}}}")
    (RES / "static/css/pretendard-fallback.css").write_text("\n".join(css) + "\n", encoding="utf8")

    core_face = (
        f"@font-face{{font-family:'{FAMILY}';font-style:normal;font-display:swap;"
        f"font-weight:{WGHT_MIN} {WGHT_MAX};"
        f"src:url(/fonts/pretendard/{core_name}) format('woff2');unicode-range:{to_ranges(core)}}}"
        f"@font-face{{font-family:'{FAMILY}';font-style:normal;font-display:swap;font-weight:300;"
        f"src:url(/fonts/pretendard/{plus_name}) format('woff2');unicode-range:U+2B}}")
    partial = (
        "{{! 생성물: scripts/fonts/build-pretendard.py — 직접 수정하지 않습니다. }}\n"
        f"<link rel=\"preload\" href=\"/fonts/pretendard/{core_name}\" as=\"font\" type=\"font/woff2\" crossorigin>\n"
        "<link rel=\"stylesheet\" href=\"{{#asset}}/css/pretendard-fallback.css{{/asset}}\" media=\"print\" onload=\"this.media='all'\">\n"
        "<noscript><link rel=\"stylesheet\" href=\"{{#asset}}/css/pretendard-fallback.css{{/asset}}\"></noscript>\n"
        f"<style>{core_face}</style>\n")
    (RES / "templates/layout/site-fonts.mustache").write_text(partial, encoding="utf8")

    total = sum(p.stat().st_size for p in FONT_DIR.glob("*.woff2"))
    print(f"core {len(core)}자 {(FONT_DIR / core_name).stat().st_size} B, 폴백 {len(slice_rules)}개, 전체 {total} B")


if __name__ == "__main__":
    main()
