"""Rewrite the generated utterances the way the phone hears them.

Each utterance is spoken by a Piper voice and transcribed by Parakeet, the same recognizer the app
runs. The transcript replaces the typed text: it carries Parakeet's capitals, punctuation, digits
("60%") and mistakes ("Nico" written as "Niko"), which typed templates never have.

Run from finetune/:  .venv/bin/python gen/stt_pass.py [lang ...]
Reads data/{train,eval}.{lang}.jsonl, writes data/{train,eval}.{lang}.stt.jsonl.
Needs out/sherpa/ to hold the unpacked Parakeet model and at least one vits-piper-<locale>-* voice
per language, both from the sherpa-onnx GitHub releases (asr-models, tts-models).
"""
import glob
import json
import random
import re
import sys
import unicodedata
from pathlib import Path

import numpy as np
import sherpa_onnx

ROOT = Path(__file__).resolve().parent.parent
MODELS = ROOT / "out/sherpa"
PARAKEET = MODELS / "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8"
VOICE_LOCALES = {"en": ("en_US", "en_GB"), "es": ("es_ES", "es_MX"), "pt": ("pt_BR", "pt_PT"),
                 "fr": ("fr_FR",), "de": ("de_DE",), "it": ("it_IT",)}
# Arguments the model copies out of the utterance. If the recognizer garbled one, the row has no
# correct label any more and is dropped rather than teaching the model to invent the value.
COPIED = {"query", "name", "title", "note", "text", "place"}


def fold(text):
    text = unicodedata.normalize("NFD", text.lower())
    return re.sub(r"[^a-z0-9 ]", "", "".join(c for c in text if not unicodedata.combining(c)))


def voices(lang):
    out = []
    for locale in VOICE_LOCALES[lang]:
        for d in sorted(glob.glob(str(MODELS / f"vits-piper-{locale}-*"))):
            out.append(sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
                vits=sherpa_onnx.OfflineTtsVitsModelConfig(
                    model=glob.glob(d + "/*.onnx")[0], tokens=d + "/tokens.txt", data_dir=d + "/espeak-ng-data"),
                num_threads=2))))
    assert out, f"no Piper voice for {lang} in {MODELS}"
    return out


def recase(value, heard):
    """The span of `heard` that spells `value`, as the recognizer wrote it ("José", not "josé"), or
    None. A label in another case than the transcript makes the model rewrite the name while
    copying it, and it garbles it ("joé"); copying it verbatim is what it does well."""
    words = heard.split()
    n = len(value.split())
    for i in range(len(words) - n + 1):
        span = " ".join(words[i:i + n]).strip(".,;:!?¿¡\"'«»")
        if fold(span) == fold(value):
            return span
    return None


def hear(recognizer, voice, text, rng):
    audio = voice.generate(text, sid=rng.randrange(voice.num_speakers), speed=rng.uniform(0.9, 1.15))
    x = np.asarray(audio.samples, dtype=np.float32)
    n = int(len(x) * 16000 / audio.sample_rate)
    x = np.interp(np.linspace(0, len(x), n, endpoint=False), np.arange(len(x)), x).astype(np.float32)
    stream = recognizer.create_stream()
    stream.accept_waveform(16000, x)
    recognizer.decode_stream(stream)
    return stream.result.text.strip()


def main():
    recognizer = sherpa_onnx.OfflineRecognizer.from_transducer(
        *(str(PARAKEET / f) for f in ("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt")),
        model_type="nemo_transducer", num_threads=2)
    for lang in sys.argv[1:] or list(VOICE_LOCALES):
        speakers = voices(lang)
        for split in ("train", "eval"):
            rng = random.Random(f"stt-{lang}-{split}")
            kept, dropped, changed = [], 0, 0
            for line in open(ROOT / f"data/{split}.{lang}.jsonl"):
                row = json.loads(line)
                typed = row["messages"][1]["content"]
                # A request with context is "previous\nnew": two utterances, each heard on its own.
                lines = [hear(recognizer, rng.choice(speakers), line, rng) for line in typed.split("\n")]
                heard = "\n".join(lines) if all(lines) else ""
                args = row["messages"][2]["tool_calls"][0]["function"]["arguments"]
                if not heard or any(fold(v) not in fold(heard) for k, v in args.items() if k in COPIED):
                    dropped += 1
                    continue
                changed += heard != typed
                for k, v in args.items():
                    if k in COPIED:
                        args[k] = recase(v, heard) or v
                row["messages"][1]["content"] = heard
                kept.append(row)
            path = ROOT / f"data/{split}.{lang}.stt.jsonl"
            path.write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in kept))
            print(f"{lang} {split}: kept {len(kept)}, dropped {dropped} (garbled argument), {changed} differ from typed", flush=True)


if __name__ == "__main__":
    assert fold("¿Tía Pilar, 60%?") == "tia pilar 60"
    assert recase("josé", "Vale, llama a José.") == "José"
    assert recase("tía pilar", "¿Tía Pilar, 60%?") == "Tía Pilar"
    main()
