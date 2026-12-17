"""Tekrarlanan / benzer metin tespiti.

Karakter 4-gram'ları ve kelime kümeleri üzerinden Jaccard benzerliği hesaplanır.
İkisinin ağırlıklı ortalaması hem birebir kopyaları hem de kelime sırası
değiştirilmiş yakın kopyaları yakalar.
"""
from __future__ import annotations

import re
import unicodedata

_TR = str.maketrans("İIŞĞÜÖÇ", "iışğüöç")
_WORD = re.compile(r"\w+", re.UNICODE)


def normalize(text: str) -> str:
    text = unicodedata.normalize("NFC", text).translate(_TR).lower()
    return " ".join(_WORD.findall(text))


def shingles(text: str, k: int = 4) -> frozenset[str]:
    t = normalize(text)
    if len(t) <= k:
        return frozenset([t]) if t else frozenset()
    return frozenset(t[i : i + k] for i in range(len(t) - k + 1))


def words(text: str) -> frozenset[str]:
    return frozenset(w for w in normalize(text).split() if len(w) > 2)


def jaccard(a: frozenset, b: frozenset) -> float:
    if not a or not b:
        return 0.0
    inter = len(a & b)
    return inter / (len(a) + len(b) - inter)


class Fingerprint:
    __slots__ = ("sh", "wd")

    def __init__(self, text: str):
        self.sh = shingles(text)
        self.wd = words(text)

    def similarity(self, other: "Fingerprint") -> float:
        return round(0.6 * jaccard(self.sh, other.sh) + 0.4 * jaccard(self.wd, other.wd), 4)


def similarity(a: str, b: str) -> float:
    return Fingerprint(a).similarity(Fingerprint(b))


def max_similarity(text: str, corpus: list["Fingerprint"]) -> float:
    fp = Fingerprint(text)
    return max((fp.similarity(c) for c in corpus), default=0.0)


def find_pairs(items: list[tuple[int, str]], threshold: float, limit: int = 200) -> list[dict]:
    """Tüm çiftleri karşılaştırır (O(n²)); büyük kümeler için kelime ön filtresi kullanır."""
    fps = [(i, Fingerprint(t)) for i, t in items]
    out: list[dict] = []
    for a in range(len(fps)):
        ia, fa = fps[a]
        for b in range(a + 1, len(fps)):
            ib, fb = fps[b]
            # Hızlı ön filtre: kelime örtüşmesi çok düşükse atla.
            if jaccard(fa.wd, fb.wd) < threshold * 0.5:
                continue
            s = fa.similarity(fb)
            if s >= threshold:
                out.append({"a": ia, "b": ib, "similarity": s})
    out.sort(key=lambda x: -x["similarity"])
    return out[:limit]
