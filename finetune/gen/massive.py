"""Add human-written assistant requests from Amazon's MASSIVE dataset (CC BY 4.0).

The generated data has about 65 distinct non-tool requests per language, so the model learned the
phrasings instead of the boundary and fired tools on unseen questions ("what's 15 times 12" set a
timer). MASSIVE has thousands of real requests per language for things Vela has no tool for.

Run from finetune/:  .venv/bin/python gen/massive.py
Needs out/massive/1.1/data/{locale}.jsonl, unpacked from
https://amazon-massive-nlu-dataset.s3.amazonaws.com/amazon-massive-dataset-1.1.tar.gz
Writes data/train.{lang}.massive.jsonl (MASSIVE train split) and data/eval.{lang}.massive.jsonl
(MASSIVE test split). Eval rows for tools carry "tool_only": MASSIVE has no arguments in Vela's
shape, so only the tool choice is scored.
"""
import json
import random
from pathlib import Path

from build import DEV

ROOT = Path(__file__).resolve().parent.parent
LOCALES = {"en": "en-US", "es": "es-ES", "pt": "pt-PT", "fr": "fr-FR", "de": "de-DE", "it": "it-IT"}
# Intents Vela has no tool for. Left out on purpose: anything a person could fairly expect a Vela
# tool to take (lights vs flashlight, lists vs notes, radio/podcasts vs music, date and time).
NO_TOOL = {
    "alarm_query", "alarm_remove", "calendar_remove", "cooking_query", "cooking_recipe", "datetime_convert",
    "email_query", "email_sendemail", "general_greet", "general_joke", "general_quirky", "iot_cleaning", "iot_coffee",
    "iot_wemo_off", "iot_wemo_on", "news_query", "play_game", "qa_currency", "qa_definition", "qa_factoid", "qa_maths",
    "qa_stock", "recommendation_events", "recommendation_locations", "recommendation_movies", "social_post",
    "social_query", "takeaway_order", "takeaway_query", "transport_query", "transport_taxi", "transport_ticket",
    "transport_traffic", "weather_query",
}
# Intents that are one Vela tool whatever the wording. Arguments are known only for the volume pair.
TOOL = {"audio_volume_up": ("change_volume", {"direction": "up"}), "audio_volume_down": ("change_volume", {"direction": "down"}),
        "alarm_set": ("set_alarm", None), "play_music": ("play_music", None)}
TRAIN_NO_TOOL = 1500  # per language; about as many as the generated catch-all rows


def row(lang, r, name, args, tool_only=False):
    out = {"lang": lang, "tool": name, "template_id": f"{lang}.massive.{r['intent']}", "toolset": "core",
           "messages": [{"role": "developer", "content": DEV}, {"role": "user", "content": r["utt"]},
                        {"role": "assistant", "tool_calls": [{"type": "function", "function": {"name": name, "arguments": args or {}}}]}]}
    if tool_only:
        out["tool_only"] = True
    return out


def main():
    for lang, locale in LOCALES.items():
        data = [json.loads(line) for line in open(ROOT / f"out/massive/1.1/data/{locale}.jsonl")]
        train, test = ([r for r in data if r["partition"] == p] for p in ("train", "test"))
        rng = random.Random(f"massive-{lang}")
        rows = [row(lang, r, "answer_web", {}) for r in rng.sample([r for r in train if r["intent"] in NO_TOOL], TRAIN_NO_TOOL)]
        rows += [row(lang, r, *TOOL[r["intent"]]) for r in train if TOOL.get(r["intent"], (0, None))[1]]
        rng.shuffle(rows)
        ev = [row(lang, r, "answer_web", {}) for r in test if r["intent"] in NO_TOOL]
        ev += [row(lang, r, TOOL[r["intent"]][0], TOOL[r["intent"]][1], tool_only=TOOL[r["intent"]][1] is None)
               for r in test if r["intent"] in TOOL]
        for split, out in (("train", rows), ("eval", ev)):
            (ROOT / f"data/{split}.{lang}.massive.jsonl").write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in out))
        print(f"{lang}: train {len(rows)}, eval {len(ev)} ({sum(r['tool'] != 'answer_web' for r in ev)} tool requests)")


if __name__ == "__main__":
    main()
