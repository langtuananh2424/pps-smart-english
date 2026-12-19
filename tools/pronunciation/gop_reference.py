"""Đáp án tham chiếu cho module gop (FR-AI-05, system-design 5.9).

Duyệt hết mọi đường khung (V^T) thay vì Viterbi, nên độc lập với cài đặt TypeScript/Dart.
Chỉ dùng cho ca nhỏ. Sinh Web/src/features/pronunciation/gop.vectors.json:

    python3 tools/pronunciation/gop_reference.py
"""
import itertools
import json
import math
import random
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "Web/src/features/pronunciation/gop.vectors.json"


def log_softmax(row):
    m = max(row)
    lse = m + math.log(sum(math.exp(x - m) for x in row))
    return [x - lse for x in row]


def collapse(path, blank):
    out, prev = [], None
    for p in path:
        if p != prev and p != blank:
            out.append(p)
        prev = p
    return out


def owner(path, blank):
    """Âm đích (chỉ số) mà mỗi khung phát ra, -1 nếu blank."""
    res, idx, prev = [], -1, None
    for p in path:
        if p == blank:
            res.append(-1)
        else:
            if p != prev:
                idx += 1
            res.append(idx)
        prev = p
    return res


def score(logits, blank, target):
    T, V = len(logits), len(logits[0])
    lp = [log_softmax(r) for r in logits]
    # Không khung nào nghe ra âm (mọi khung blank mạnh nhất): coi như không nghe rõ.
    if all(max(range(V), key=lambda v: r[v]) == blank for r in lp):
        return None
    best, best_path = -math.inf, None
    for path in itertools.product(range(V), repeat=T):
        if collapse(path, blank) != target:
            continue
        s = sum(lp[t][path[t]] for t in range(T))
        if s > best:
            best, best_path = s, path
    if best_path is None:
        return None
    own = owner(best_path, blank)
    free = sum(max(r) for r in lp)
    phones = []
    for i, q in enumerate(target):
        ts = [t for t in range(T) if own[t] == i]
        gop = sum(lp[t][q] - max(lp[t][v] for v in range(V) if v != blank) for t in ts) / len(ts)
        mean = [sum(lp[t][v] for t in ts) for v in range(V)]
        heard = max((v for v in range(V) if v != blank), key=lambda v: mean[v])
        phones.append({"phone": q, "gop": gop, "score": round(100 * math.exp(gop)), "heardAs": None if heard == q else heard})
    word = round(sum(100 * math.exp(p["gop"]) for p in phones) / len(phones))
    return {"wordScore": word, "phones": phones, "deviation": (free - best) / T}


def main():
    rng = random.Random(20261219)
    cases = []
    for T, V, target in [(4, 3, [1, 2]), (5, 4, [1, 1]), (6, 4, [2, 3, 1]), (6, 3, [1, 2, 1]), (5, 4, [3]), (6, 4, [1, 2, 2]), (3, 4, [1, 2, 3])]:
        for _ in range(3):
            logits = [[rng.uniform(-4, 4) for _ in range(V)] for _ in range(T)]
            cases.append({"T": T, "V": V, "blankId": 0, "target": target, "logits": [x for r in logits for x in r],
                          "expected": score(logits, 0, target)})
    # Không căn được: T nhỏ hơn số khung tối thiểu (hai âm giống nhau cần blank xen giữa).
    cases.append({"T": 2, "V": 3, "blankId": 0, "target": [1, 1], "logits": [0.0] * 6, "expected": None})
    # Toàn blank (ồn, thở): không được điểm cao giả.
    cases.append({"T": 4, "V": 3, "blankId": 0, "target": [1, 2], "logits": [5.0, 0.0, 0.0] * 4, "expected": None})
    OUT.write_text(json.dumps(cases, indent=1) + "\n")
    print(f"{len(cases)} ca -> {OUT}")


if __name__ == "__main__":
    main()
