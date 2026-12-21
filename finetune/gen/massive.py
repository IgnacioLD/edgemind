"""Add human-written assistant requests from Amazon's MASSIVE dataset (CC BY 4.0).

The generated data has about 65 distinct non-tool requests per language, so the model learned the
phrasings instead of the boundary and fired tools on unseen questions ("what's 15 times 12" set a
timer). MASSIVE has thousands of real requests per language for things Nico has no tool for.

Run from finetune/:  .venv/bin/python gen/massive.py
Needs out/massive/1.1/data/{locale}.jsonl, unpacked from
https://amazon-massive-nlu-dataset.s3.amazonaws.com/amazon-massive-dataset-1.1.tar.gz
Writes data/train.{lang}.massive.jsonl (MASSIVE train split) and data/eval.{lang}.massive.jsonl
(MASSIVE test split). Eval rows for tools carry "tool_only": MASSIVE has no arguments in Nico's
shape, so only the tool choice is scored.
"""
import importlib
import json
import random
import re
from pathlib import Path

from build import DAYS, DEV

ROOT = Path(__file__).resolve().parent.parent
LOCALES = {"en": "en-US", "es": "es-ES", "pt": "pt-PT", "fr": "fr-FR", "de": "de-DE", "it": "it-IT"}
# Intents Nico has no tool for. Left out on purpose: anything a person could fairly expect a Nico
# tool to take (lights vs flashlight, lists vs notes, radio/podcasts vs music, date and time,
# places and directions vs the map).
NO_TOOL = {
    "alarm_query", "calendar_remove", "cooking_query", "cooking_recipe", "datetime_convert",
    "email_query", "email_sendemail", "general_greet", "general_joke", "general_quirky", "iot_cleaning", "iot_coffee",
    "iot_wemo_off", "iot_wemo_on", "news_query", "play_game", "qa_currency", "qa_definition", "qa_factoid",
    "qa_stock", "recommendation_events", "recommendation_movies", "social_post",
    "social_query", "takeaway_order", "takeaway_query", "transport_taxi", "transport_ticket",
}
# Left out of both: qa_maths mixes sums (calculate) with formulas and definitions (answer_web).
# Intents that are one Nico tool whatever the wording. Arguments are known only for the volume pair.
TOOL = {"audio_volume_up": ("change_volume", {"direction": "up"}), "audio_volume_down": ("change_volume", {"direction": "down"}),
        "alarm_set": ("set_alarm", None), "play_music": ("play_music", None),
        "weather_query": ("get_weather", None), "alarm_remove": ("cancel_alarm", None)}
TRAIN_NO_TOOL = 1500  # per language; about as many as the generated catch-all rows
# Weather requests are trained on too: the templates covered "will it rain" but not "should I take an
# umbrella" or "this week's forecast", and v7 sent ~45% of MASSIVE's to answer_web. Their slots give
# Nico's arguments: place_name is the place, a date that names one day is the day.
FILLER = {"de", "del", "d", "para", "el", "la", "le", "este", "esta", "this", "on", "for", "the", "s", "di", "il",
          "questo", "per", "do", "da", "o", "a", "pour", "ce", "am", "von", "für", "diesen", "den", "dem", "nächsten", "feira", "das"}
# German says "das heutige Wetter".
ADJECTIVES = {"heutige": "heute", "heutigen": "heute", "heutiger": "heute", "morgige": "morgen", "morgigen": "morgen", "morgiger": "morgen"}


def day_words(lang):
    """Words that name each day in a locale ("lunes", "monday"), from the generator's day phrases."""
    phrases = importlib.import_module(f"locales.{lang}").DAYS
    return {day: set.intersection(*(set(re.findall(r"\w+", p.lower())) for p in phrases[day])) - FILLER for day in DAYS}


def weather_args(r, words):
    slots = re.findall(r"\[(\w+) : ([^\]]+)\]", r["annot_utt"])
    args = {}
    for name, value in slots:
        if name == "place_name":
            args["place"] = value
        elif name == "date":
            said = {ADJECTIVES.get(w, w) for w in re.findall(r"\w+", value.lower().replace("'s", ""))} - FILLER
            said = {w[:-1] if w.endswith("s") and w[:-1] in set().union(*words.values()) else w for w in said}
            match = [d for d, w in words.items() if said and said <= w]
            if len(match) == 1:  # "this week", "yesterday": no day Nico can name
                args["day"] = match[0]
    return args


# Music requests too (v5-v7 sent a third of MASSIVE's to answer_web). The query is what the slots name,
# in the order said: "pon yesterday de los beatles" plays "yesterday beatles". A mood ("algo tranquilo")
# is the query only when nothing else is named. Requests that name nothing ("play my favourites") and
# ones about a time ("remind me to play this tonight") are left out: there is no query to label.
QUERY_SLOTS = ("song_name", "artist_name", "playlist_name", "music_genre", "music_album")


def music_args(r):
    slots = re.findall(r"\[(\w+) : ([^\]]+)\]", r["annot_utt"])
    if any(name in ("date", "time", "timeofday", "movie_name") for name, _ in slots):
        return None
    query = " ".join(v for name, v in slots if name in QUERY_SLOTS) or " ".join(v for name, v in slots if name == "music_descriptor")
    return {"query": query} if query else None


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
        words = day_words(lang)
        rows += [row(lang, r, "get_weather", weather_args(r, words)) for r in train if r["intent"] == "weather_query"]
        rows += [row(lang, r, "play_music", a) for r in train if r["intent"] == "play_music" and (a := music_args(r))]
        rng.shuffle(rows)
        ev = [row(lang, r, "answer_web", {}) for r in test if r["intent"] in NO_TOOL]
        ev += [row(lang, r, TOOL[r["intent"]][0], TOOL[r["intent"]][1], tool_only=TOOL[r["intent"]][1] is None)
               for r in test if r["intent"] in TOOL]
        for split, out in (("train", rows), ("eval", ev)):
            (ROOT / f"data/{split}.{lang}.massive.jsonl").write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in out))
        print(f"{lang}: train {len(rows)}, eval {len(ev)} ({sum(r['tool'] != 'answer_web' for r in ev)} tool requests)")


if __name__ == "__main__":
    main()
