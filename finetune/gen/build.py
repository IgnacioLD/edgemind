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
QUESTIONS = {"get_time", "read_agenda", "now_playing", "battery_status", "lookup_contact", "read_note", "get_weather",
             "calculate", "read_notifications"}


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
    s, args = fill(tool, tpl, L, split, rng)
    return f"{tool}.t{i}", tpl.format(**s), args


def fill(tool, tpl, L, split, rng):
    """Slot values for `tool` and the arguments they produce. `tpl` only decides optional slots."""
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
    elif tool == "set_reminder":
        s["text"] = pick(rng, L.REMIND_TEXT, split)
        args = {"text": s["text"]}
        if rng.random() < 0.45:
            unit = rng.choice(["minutes", "hours"])
            n = rng.choice(TIMER_RANGE[unit])
            s["when"] = rng.choice(L.IN).format(dur=f"{n} {L.UNITS[unit][n != 1]}")
            args |= {"amount": n, "unit": unit}
        else:
            h = rng.randrange(24)
            m = rng.choices([0, 30, 15, 45, rng.choice([5, 10, 20, 25, 35, 40, 50, 55])], [50, 20, 8, 7, 15])[0]
            s["when"] = rng.choice(L.time(h, m))
            if rng.random() < 0.5:
                day = rng.choice(DAYS)
                s["when"] = f"{rng.choice(L.DAYS[day])} {s['when']}"
                args["day"] = day
            args |= {"hour": h, "minute": m}
    elif tool in ("lookup_contact", "call_contact"):
        s["name"] = pick(rng, L.NAMES, split)
        args = {"name": s["name"]}
    elif tool in ("append_note", "read_note"):
        s["note"] = pick(rng, L.NOTES, split)
        args = {"note": s["note"]}
        if tool == "append_note":
            s["text"] = pick(rng, L.NOTE_TEXT, split)
            args["text"] = s["text"]
    elif tool == "get_weather":
        # Both optional: "will it rain", "weather in oslo", "weather tomorrow", or both.
        if "{place}" in tpl:
            s["place"] = pick(rng, shared.CITIES + L.TOWNS, split)
            args["place"] = s["place"]
        if "{day}" in tpl:
            day = rng.choice(DAYS)
            s["day"] = rng.choice(L.DAYS[day])
            args["day"] = day
    elif tool == "send_message":
        s["name"] = pick(rng, L.NAMES, split)
        s["text"] = pick(rng, L.MESSAGE_TEXT, split)
        args = {"name": s["name"]} | ({"text": s["text"]} if "{text}" in tpl else {})
    elif tool == "calculate":
        # No arguments: the app works the sum out from the utterance itself.
        s = {"a": str(rng.choice([rng.randrange(2, 20), rng.randrange(10, 100), rng.randrange(100, 2000)])),
             "b": str(rng.randrange(2, 50)), "pct": str(rng.choice([5, 10, 15, 20, 21, 25, 30, 40, 50, 75]))}
    elif tool == "answer_web":
        s = {
            "person": pick(rng, shared.PEOPLE, split),
            "city": pick(rng, shared.CITIES, split),
            "country": pick(rng, L.COUNTRIES, split),
            "thing": pick(rng, L.THINGS, split),
        }
    return s, args


# Which arguments each slot carries, to label a request that leaves some of them out.
SLOT_ARGS = {"time": {"hour", "minute"}, "dur": {"amount", "unit"}, "name": {"name"}, "text": {"text"},
             "when": {"amount", "unit", "day", "hour", "minute"}}


def said(tpl, args):
    """The arguments a template actually voices."""
    keys = set().union(*(SLOT_ARGS[k] for k in SLOT_ARGS if "{" + k + "}" in tpl))
    return {k: v for k, v in args.items() if k in keys}


def context_rows(L, lang, split, base):
    """Requests that depend on the previous one, sent as "previous\nnew" (RouterModel does the same).

    - inc: a request missing what the tool needs ("set an alarm"): the call leaves it out and the app asks.
    - ans: the answer to that question, routed with the request it completes.
    - follow: "and tomorrow?" after "what do I have today" or "what's the weather".
    - callit: "call her" after looking up a contact's number.
    - distract: an unrelated previous line the model must ignore.
    """
    rng = random.Random(f"{lang}-ctx-{split}")
    k = N[split] // 2
    rows = []

    def add(kind, tid, text, name, args):
        validate(name, args, partial=kind == "inc")
        *prev, last = text.split("\n")
        text = "\n".join(prev + [dress(last, name, L, lang, rng) if kind != "distract" else last])
        rows.append((f"ctx.{kind}.{tid}", text, name, args))

    for tool, temps in L.INCOMPLETE.items():
        for _ in range(k):
            i, tpl = rng.choice(part(temps, split))
            # Filled as if the answer were part of it, so args holds what request and answer say together.
            s, args = fill(tool, tpl + " " + " ".join(L.ANSWER[tool]), L, split, rng)
            add("inc", f"{tool}.{i}", tpl.format(**s), tool, said(tpl, args))
            j, ans = rng.choice(part(L.ANSWER[tool], split))
            add("ans", f"{tool}.{i}.{j}", tpl.format(**s) + "\n" + ans.format(**s), tool, args)
    for tool, temps in L.FOLLOW.items():
        for _ in range(k):
            _, prev, prev_args = sample(tool, L, lang, split, rng)
            i, tpl = rng.choice(part(temps, split))
            s, args = fill(tool, tpl, L, split, rng)
            if tool == "get_weather":  # "weather in oslo" then "and tomorrow?": still oslo
                args = {k: v for k, v in prev_args.items() if k == "place"} | args
            add("follow", f"{tool}.{i}", prev + "\n" + tpl.format(**s), tool, args)
    for _ in range(k):
        _, prev, args = sample("lookup_contact", L, lang, split, rng)
        i, text = rng.choice(part(L.CALL_IT, split))
        add("callit", str(i), prev + "\n" + text, "call_contact", args)
    pool = [r for r in rows] + [(r["template_id"], r["messages"][1]["content"], None, None) for r in base]
    for _ in range(3 * k):
        prev = rng.choice(pool)[1].split("\n")[-1]
        nxt = rng.choice(base)
        call = nxt["messages"][2]["tool_calls"][0]["function"]
        if nxt["toolset"] != "core":
            continue
        add("distract", nxt["template_id"], prev + "\n" + nxt["messages"][1]["content"], call["name"], call["arguments"])
    return rows


def dress(text, tool, L, lang, rng):
    """Spoken variety: numbers as words, fillers ("please", "nico"), sentence case."""
    if rng.random() < 0.4:
        text = spell(text, lang)
    text = rng.choice(L.WRAP).format(text)
    if rng.random() < 0.3:
        text = text[0].upper() + text[1:] + ("?" if tool in QUESTIONS else ".")
    return text


def validate(name, args, partial=False):
    spec = ALL[name]["parameters"]
    props = spec["properties"]
    assert partial or set(spec.get("required", [])) <= set(args), (name, args)
    assert set(args) <= set(props), (name, args)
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
            text = dress(text, tool, L, lang, rng)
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
    for tid, text, name, args in context_rows(L, lang, split, rows):
        if text in seen:
            continue
        seen.add(text)
        rows.append({
            "lang": lang, "tool": name, "template_id": f"{lang}.{tid}", "toolset": "core",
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
