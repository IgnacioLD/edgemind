"""Generate router training data from tools.json and gen/locales/*.

Run from finetune/:  uv run --no-project --with num2words python gen/build.py
Writes data/{train,eval}.{lang,multi}.jsonl. Every 5th template and slot value is eval-only, so
eval never shares a template or a slot value with train.
"""
import importlib
import json
import random
import re
import sys
from collections import Counter
from pathlib import Path

from num2words import num2words

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
sys.path.insert(0, str(HERE))
from locales import shared  # noqa: E402

LANGS = sys.argv[1:] or ["en", "es", "pt", "fr", "de", "it"]
DEV = "You are a model that can do function calling with the following functions"
TOOLS = json.loads((ROOT / "tools.json").read_text())
CORE = {t["function"]["name"]: t["function"] for t in TOOLS["core"]}
OBSIDIAN = {t["function"]["name"]: t["function"] for t in TOOLS["obsidian"]}
ALL = CORE | OBSIDIAN
DAYS = CORE["read_agenda"]["parameters"]["properties"]["day"]["enum"]
N = {"train": 300, "eval": 75}
WEB_FACTOR = 5  # answer_web is the catch-all class, about 20% of the data
TIMER_RANGE = {"seconds": [10, 15, 20, 30, 45, 50, 90], "minutes": list(range(1, 61)), "hours": [1, 2, 3, 4, 5, 6, 8]}
QUESTIONS = {"get_time", "read_agenda", "now_playing", "battery_status", "lookup_contact", "read_note"}


def part(items, split):
    assert len(items) >= 5, f"need at least 5 entries to hold some out: {items[:3]}"
    keep = (lambda i: i % 5 == 4) if split == "eval" else (lambda i: i % 5 != 4)
    return [(i, x) for i, x in enumerate(items) if keep(i)]


def pick(rng, items, split):
    return rng.choice(part(items, split))[1]


def spell(text, lang):
    # Standalone integers only: leaves 7:30, 7h30 and all'1 alone. 1 is skipped (gendered forms).
    return re.sub(
        r"(?<![\w:.,'])\d+(?![\w:%])",
        lambda m: num2words(int(m[0]), lang=lang) if int(m[0]) > 1 else m[0],
        text,
    )


def sample(tool, L, lang, split, rng):
    """Returns (template_id, text, args) for one utterance of `tool`."""
    fixed = part(L.FIXED[tool], split) if tool in L.FIXED else []
    temps = part(L.T[tool], split) if tool in L.T else []
    if fixed and (not temps or rng.random() < len(fixed) / (len(fixed) + 3 * len(temps))):
        i, (text, args) = rng.choice(fixed)
        return f"{tool}.f{i}", text, dict(args)
    i, tpl = rng.choice(temps)
    s, args = {}, {}
    if tool == "set_timer":
        unit = rng.choice(list(TIMER_RANGE))
        n = rng.choice(TIMER_RANGE[unit])
        s["dur"] = f"{n} {L.UNITS[unit][n != 1]}"
        args = {"amount": n, "unit": unit}
    elif tool in ("set_alarm", "create_event"):
        h = rng.randrange(24)
        m = rng.choices([0, 30, 15, 45, rng.choice([5, 10, 20, 25, 35, 40, 50, 55])], [50, 20, 8, 7, 15])[0]
        s["time"] = rng.choice(L.time(h, m))
        args = {"hour": h, "minute": m}
        if tool == "create_event":
            day = rng.choice(DAYS)
            s["title"] = pick(rng, L.TITLES, split)
            s["day"] = rng.choice(L.DAYS[day])
            args = {"title": s["title"], "day": day, **args}
            if "{dur}" in tpl:
                s["dur"], args["duration_minutes"] = rng.choice(L.DURS)
    elif tool == "read_agenda":
        day = rng.choice(DAYS)
        s["day"] = rng.choice(L.DAYS[day])
        args = {"day": day}
    elif tool == "play_music":
        s["q"] = pick(rng, shared.MUSIC + L.MUSIC, split)
        args = {"query": s["q"]}
    elif tool == "search_music":
        s["q"] = pick(rng, shared.MUSIC + L.MUSIC, split)
        args = {"query": s["q"]}
    elif tool == "search_maps":
        s["p"] = pick(rng, shared.CITIES + L.PLACES, split)
        args = {"query": s["p"]}
    elif tool == "set_volume":
        pct = rng.choice(range(0, 101, 5))
        s["pct"] = str(pct)
        args = {"percent": pct}
    elif tool == "open_app":
        s["app"] = pick(rng, shared.APPS + L.APPS, split)
        args = {"name": s["app"]}
    elif tool == "lookup_contact":
        s["name"] = pick(rng, L.NAMES, split)
        args = {"name": s["name"]}
    elif tool in ("append_note", "read_note"):
        s["note"] = pick(rng, L.NOTES, split)
        args = {"note": s["note"]}
        if tool == "append_note":
            s["text"] = pick(rng, L.NOTE_TEXT, split)
            args["text"] = s["text"]
    elif tool == "answer_web":
        s = {
            "person": pick(rng, shared.PEOPLE, split),
            "city": pick(rng, shared.CITIES, split),
            "country": pick(rng, L.COUNTRIES, split),
            "thing": pick(rng, L.THINGS, split),
        }
    return f"{tool}.t{i}", tpl.format(**s), args


def validate(name, args):
    spec = ALL[name]["parameters"]
    props = spec["properties"]
    assert set(spec.get("required", [])) <= set(args) <= set(props), (name, args)
    for k, v in args.items():
        kind = {"integer": int, "string": str, "boolean": bool}[props[k]["type"]]
        assert type(v) is kind and v != "", (name, k, v)
        assert "enum" not in props[k] or v in props[k]["enum"], (name, k, v)


def build(lang, split):
    L = importlib.import_module(f"locales.{lang}")
    rows, seen = [], set()
    for tool in ALL:
        rng = random.Random(f"{lang}-{tool}-{split}")
        want = N[split] * (WEB_FACTOR if tool == "answer_web" else 1)
        got = 0
        for _ in range(want * 30):
            if got == want:
                break
            tid, text, args = sample(tool, L, lang, split, rng)
            if rng.random() < 0.4:
                text = spell(text, lang)
            text = rng.choice(L.WRAP).format(text)
            if rng.random() < 0.3:
                text = text[0].upper() + text[1:] + ("?" if tool in QUESTIONS else ".")
            if text in seen:
                continue
            seen.add(text)
            got += 1
            # Note tools exist only when the user enabled Obsidian. Without them, a note request
            # must fall through to the catch-all like any other unsupported request.
            name = tool
            toolset = "obsidian" if tool in OBSIDIAN or rng.random() < 0.15 else "core"
            if tool in OBSIDIAN and rng.random() < 0.5:
                name, toolset = "answer_web", "core"
            if name == "answer_web":
                args = {}  # the app answers the utterance itself; the model has nothing to copy
            validate(name, args)
            rows.append({
                "lang": lang, "tool": name, "template_id": f"{lang}.{tid}", "toolset": toolset,
                "messages": [
                    {"role": "developer", "content": DEV},
                    {"role": "user", "content": text},
                    {"role": "assistant", "tool_calls": [{"type": "function", "function": {"name": name, "arguments": args}}]},
                ],
            })
    random.Random(f"{lang}-{split}").shuffle(rows)
    return rows


def main():
    out = ROOT / "data"
    out.mkdir(exist_ok=True)
    multi = {"train": [], "eval": []}
    for lang in LANGS:
        rows = {split: build(lang, split) for split in N}
        user = lambda r: r["messages"][1]["content"]  # noqa: E731
        assert not {user(r) for r in rows["train"]} & {user(r) for r in rows["eval"]}, f"{lang}: text leak"
        assert not {r["template_id"] for r in rows["train"]} & {r["template_id"] for r in rows["eval"]}, f"{lang}: template leak"
        for split, rs in rows.items():
            (out / f"{split}.{lang}.jsonl").write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in rs))
            multi[split] += rs
        counts = Counter(r["tool"] for r in rows["train"])
        print(f"{lang}: train={len(rows['train'])} eval={len(rows['eval'])} smallest class: {counts.most_common()[-1]}")
    for split, rs in multi.items():
        random.Random(split).shuffle(rs)
        (out / f"{split}.multi.jsonl").write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in rs))
        print(f"multi {split}: {len(rs)}")


if __name__ == "__main__":
    main()
