"""Build the word table the app uses to tell which of its six languages a request is in.

Parakeet transcribes all six without saying which one it heard, and replies must come back in the
speaker's language. A word-frequency table from the training requests is enough for six languages.

Run from finetune/:  .venv/bin/python gen/langid.py
Reads data/train.{lang}{,.stt,.massive}.jsonl, writes the app asset langid.tsv (word, then one
log-probability per language in LANGS order) and prints accuracy on the eval files.
"""
import json
import math
import re
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT.parent / "android/app/src/main/assets/langid.tsv"
LANGS = ["en", "es", "pt", "fr", "de", "it"]
MIN_COUNT = 5  # rarer words are mostly names and song titles, which say nothing about the language


def words(text):
    return re.findall(r"[^\W\d_]+", text.lower())


def texts(split, lang):
    for kind in ("", ".stt", ".massive"):
        for line in open(ROOT / f"data/{split}.{lang}{kind}.jsonl"):
            yield json.loads(line)["messages"][1]["content"]


def detect(table, text):
    """Mirror of detectLanguage in the app (LanguageId.kt)."""
    score = [0.0] * len(LANGS)
    known = 0
    for w in words(text):
        if w in table:
            known += 1
            score = [s + x for s, x in zip(score, table[w])]
    return LANGS[score.index(max(score))] if known else None


def main():
    counts = {lang: Counter(w for t in texts("train", lang) for w in words(t)) for lang in LANGS}
    vocab = sorted(w for w in set().union(*counts.values()) if sum(c[w] for c in counts.values()) >= MIN_COUNT)
    totals = {lang: sum(counts[lang][w] for w in vocab) + len(vocab) for lang in LANGS}
    table = {w: [round(math.log((counts[lang][w] + 1) / totals[lang]), 2) for lang in LANGS] for w in vocab}
    OUT.write_text("".join(w + "\t" + "\t".join(map(str, table[w])) + "\n" for w in vocab))
    print(f"{len(vocab)} words, {OUT.stat().st_size // 1024} KB")
    for lang in LANGS:
        got = Counter(detect(table, t) for t in texts("eval", lang))
        n = sum(got.values())
        print(f"{lang}: {100 * got[lang] / n:.1f}% of {n}  wrong: {dict((k, v) for k, v in got.most_common(4) if k != lang)}")


if __name__ == "__main__":
    assert words("¿Qué hora es? It's 5pm") == ["qué", "hora", "es", "it", "s", "pm"]
    main()
