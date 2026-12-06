"""Score an exported router bundle the way the app runs it: LiteRT-LM on CPU, greedy, no declared
tools, developer text as the system message. Never scores the PyTorch checkpoint.

Run from finetune/:  .venv/bin/python eval.py out/multi/model.litertlm data/eval.??.stt.jsonl [--limit N]

Gates per language: tool >= 97%, full call >= 92%, action fired on a non-tool request <= 1%.
"""
import argparse
import json
import random
import re
import time
from collections import Counter, defaultdict

import litert_lm
from litert_lm import interfaces

from train import NOTES_ON

GATES = {"tool": 97.0, "call": 92.0, "false_action": 1.0}


def parse(text):
    """Mirror of parseRouterCall in the app (RouterCall.kt)."""
    m = re.search(r"call:(\w+)\{", text)
    if not m:
        return None
    args, i = {}, m.end()
    while i < len(text) and text[i] != "}":
        colon = text.find(":", i)
        if colon < 0:
            return None
        key, i = text[i:colon].strip(), colon + 1
        if text.startswith("<escape>", i):
            end = text.find("<escape>", i + 8)
            if end < 0:
                return None
            args[key], i = text[i + 8:end], end + 8
        else:
            end = min((p for p in (text.find(",", i), text.find("}", i)) if p >= 0), default=-1)
            if end < 0:
                return None
            raw = text[i:end].strip()
            args[key] = {"true": True, "false": False}.get(raw, int(raw) if re.fullmatch(r"-?\d+", raw) else raw)
            i = end
        if i < len(text) and text[i] == ",":
            i += 1
    return (m[1], args) if i < len(text) else None


def same(got, want):
    """Arguments match ignoring case and surrounding spaces in strings, as the app compares them
    (contacts, apps and music are matched case-insensitively)."""
    norm = lambda a: {k: v.strip().lower() if isinstance(v, str) else v for k, v in a.items()}  # noqa: E731
    return norm(got) == norm(want)


def predict(engine, row):
    system, user = row["messages"][0]["content"], row["messages"][1]["content"]
    if row["toolset"] == "obsidian":
        system += NOTES_ON
    conv = engine.create_conversation(
        system_message=system,
        automatic_tool_calling=False,
        sampler_config=interfaces.SamplerConfig(top_k=1, top_p=1.0, temperature=0.0, seed=0),
    )
    try:
        reply = conv.send_message(user)
    finally:
        conv.close()
    if reply.get("tool_calls"):
        f = reply["tool_calls"][0]["function"]
        return f["name"], dict(f.get("arguments") or {})
    text = "".join(c.get("text", "") for c in reply.get("content") or [])
    return parse(text) or ("<no call>", {"text": text[:80]})


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("model")
    ap.add_argument("data", nargs="+")
    ap.add_argument("--limit", type=int, default=0, help="rows per language, 0 = all")
    args = ap.parse_args()

    by_lang = defaultdict(list)
    for path in args.data:
        for line in open(path):
            row = json.loads(line)
            by_lang[row["lang"]].append(row)
    engine = litert_lm.Engine(args.model, max_num_tokens=512)
    failed, started, total = False, time.time(), 0
    for lang, rows in sorted(by_lang.items()):
        if args.limit:
            rows = random.Random(0).sample(rows, min(args.limit, len(rows)))
        n = Counter()
        confusions, wrong_args = Counter(), []
        ctx, ctx_ok = Counter(), Counter()  # requests routed with the previous one, by kind
        for row in rows:
            want = row["messages"][2]["tool_calls"][0]["function"]
            name, got = predict(engine, row)
            total += 1
            n["tool"] += name == want["name"]
            # tool_only: a human-written request whose arguments are not labelled.
            n["call"] += name == want["name"] and (row.get("tool_only") or same(got, want["arguments"]))
            if want["name"] == "answer_web":
                n["negatives"] += 1
                n["false_action"] += name not in ("answer_web", "<no call>")
            if ".ctx." in row.get("template_id", ""):
                kind = row["template_id"].split(".")[2]
                ctx[kind] += 1
                ctx_ok[kind] += name == want["name"] and same(got, want["arguments"])
            if name != want["name"]:
                confusions[f"{want['name']} -> {name}"] += 1
            elif not row.get("tool_only") and not same(got, want["arguments"]) and len(wrong_args) < 5:
                wrong_args.append(f"{row['messages'][1]['content']!r}: want {want['arguments']} got {got}")
        score = {
            "tool": 100 * n["tool"] / len(rows),
            "call": 100 * n["call"] / len(rows),
            "false_action": 100 * n["false_action"] / max(n["negatives"], 1),
        }
        ok = score["tool"] >= GATES["tool"] and score["call"] >= GATES["call"] and score["false_action"] <= GATES["false_action"]
        failed |= not ok
        print(f"{lang}: n={len(rows)} tool={score['tool']:.1f} call={score['call']:.1f} "
              f"false_action={score['false_action']:.1f} {'PASS' if ok else 'FAIL'}")
        if ctx:
            print("    context: " + " ".join(f"{k}={100 * ctx_ok[k] / v:.0f}%" for k, v in sorted(ctx.items())))
        for pair, count in confusions.most_common(6):
            print(f"    {count:4d}  {pair}")
        for line in wrong_args:
            print(f"    args  {line}")
    print(f"{total} requests, {1000 * (time.time() - started) / total:.0f} ms each")
    raise SystemExit(1 if failed else 0)


if __name__ == "__main__":
    assert parse("x call:a{b:<escape>c, {d}<escape>,e:5,f:true}<end>") == ("a", {"b": "c, {d}", "e": 5, "f": True})
    assert parse("call:a{}") == ("a", {}) and parse("call:a{b:5") is None and parse("hello") is None
    main()
