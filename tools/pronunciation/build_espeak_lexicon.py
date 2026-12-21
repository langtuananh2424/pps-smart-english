#!/usr/bin/env python3
"""FR-AI-05 (D-242): dựng từ điển âm IPA espeak cho mô hình facebook/wav2vec2-lv-60-espeak-cv-ft.

Mô hình học trên nhãn do phonemizer + espeak-ng sinh ra, mỗi token là một đơn vị âm của espeak ("oʊ", "ɑːɹ", "əl", "n̩"),
nên chuỗi âm đích phải sinh đúng cách đó thì mới khớp token. Dùng đúng phiên bản speaking engine đang chạy
(phonemizer 3.4.0, espeak-ng 1.51, giọng en-us, không dấu nhấn) để chấm trên web và trên server ra cùng một chuỗi âm.

Danh sách từ lấy từ CMUdict đóng gói trong backend (đã có giấy phép BSD), mỗi từ phonemize riêng như engine làm.
Đầu ra: TSV "từ<TAB>các token cách nhau một dấu cách", sắp theo từ, bỏ từ espeak không đọc ra âm nào.

    sudo apt-get install espeak-ng          # Ubuntu 24.04: 1.51
    python3 -m venv .venv && .venv/bin/pip install phonemizer==3.4.0
    .venv/bin/python tools/pronunciation/build_espeak_lexicon.py
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CMUDICT = ROOT / "Backend/src/main/resources/pronunciation/cmudict.dict"
OUT = ROOT / "Backend/src/main/resources/pronunciation/espeak-en-us.tsv"
EXPECTED_ESPEAK = "1.51"
# Từ CMUdict chỉ gồm chữ thường a-z, nháy đơn, dấu chấm, gạch nối; dòng "từ(2)" là cách đọc phụ, bỏ.
WORD = re.compile(r"^[a-z][a-z'.\-]*$|^'[a-z][a-z'.\-]*$")


def cmudict_words(path: Path) -> list[str]:
    words = set()
    for line in path.read_text(encoding="utf-8").splitlines():
        s = line.split("#", 1)[0].strip()
        if not s or s.startswith(";;;"):
            continue
        w = s.split()[0].lower()
        if "(" not in w and WORD.match(w):
            words.add(w)
    return sorted(words)


def espeak_version() -> str:
    out = subprocess.run(["espeak-ng", "--version"], capture_output=True, text=True, check=True).stdout
    m = re.search(r"text-to-speech:\s*(\S+)", out)
    return m.group(1) if m else out.strip()


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--out", type=Path, default=OUT)
    ap.add_argument("--jobs", type=int, default=4)
    args = ap.parse_args()

    version = espeak_version()
    if not version.startswith(EXPECTED_ESPEAK):
        print(f"espeak-ng {version} khác bản speaking engine dùng ({EXPECTED_ESPEAK}); vài từ có thể ra âm khác.", file=sys.stderr)
        return 1

    from phonemizer.backend import EspeakBackend
    from phonemizer.separator import Separator

    words = cmudict_words(CMUDICT)
    backend = EspeakBackend("en-us", preserve_punctuation=False, with_stress=False)
    # word=" | " để phát hiện espeak tách một mục thành nhiều từ (vd "a.m."); vẫn ghép lại thành một chuỗi token.
    phones = backend.phonemize(words, separator=Separator(phone=" ", word=" | ", syllable=""), strip=True, njobs=args.jobs)
    rows = []
    for w, p in zip(words, phones):
        tokens = [t for t in p.split() if t != "|"]
        if tokens:
            rows.append(f"{w}\t{' '.join(tokens)}")
    header = (f"# espeak-ng {version}, phonemizer 3.4.0, en-us, không dấu nhấn. Sinh bằng tools/pronunciation/build_espeak_lexicon.py,"
              f" không sửa tay.\n")
    args.out.write_text(header + "\n".join(rows) + "\n", encoding="utf-8")
    inventory = sorted({t for r in rows for t in r.split("\t")[1].split()})
    print(f"{len(rows)} từ, {len(inventory)} token: {' '.join(inventory)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
