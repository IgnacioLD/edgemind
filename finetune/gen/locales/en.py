WRAP = ["{}", "{}", "{}", "please {}", "{} please", "hey {}", "ok {}", "nico {}"]
UNITS = {"seconds": ("second", "seconds"), "minutes": ("minute", "minutes"), "hours": ("hour", "hours")}
_WEEK = ["monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"]
DAYS = {"today": ["today"], "tomorrow": ["tomorrow"]} | {d: [d, f"on {d}", f"next {d}", f"this {d}"] for d in _WEEK}


def _per(h):
    return "in the morning" if h < 12 else "in the afternoon" if h < 18 else "in the evening" if h < 22 else "at night"


def time(h, m):
    h12, ap = h % 12 or 12, "am" if h < 12 else "pm"
    nh = (h + 1) % 24
    out = [f"{h12}:{m:02d} {ap}", f"{h}:{m:02d}"]
    if m == 0:
        out += [f"{h12} {ap}", f"{h12} {_per(h)}"] + ([f"{h12} o'clock"] if 0 < h < 12 else [])
        out += ["noon"] * (h == 12) + ["midnight"] * (h == 0)
    else:
        out.append(f"{h12} {m:02d} {ap}")
    if m == 30:
        out.append(f"half past {h12} {_per(h)}")
    if m == 15:
        out.append(f"quarter past {h12} {_per(h)}")
    if m == 45:
        out.append(f"quarter to {nh % 12 or 12} {_per(nh)}")
    return [f"{p} {t}" for t in out for p in ("at", "for")]


DURS = [("30 minutes", 30), ("half an hour", 30), ("an hour", 60), ("1 hour", 60), ("2 hours", 120),
        ("45 minutes", 45), ("90 minutes", 90), ("15 minutes", 15), ("an hour and a half", 90), ("3 hours", 180)]

T = {
    "set_timer": [
        "set a timer for {dur}", "start a {dur} timer", "timer for {dur}", "{dur} timer", "count down {dur}",
        "start a countdown of {dur}", "put a timer on for {dur}", "set a {dur} countdown", "time {dur}",
        "i need a timer for {dur}", "let me know in {dur}", "start a timer for {dur}",
    ],
    "set_alarm": [
        "set an alarm {time}", "wake me up {time}", "alarm {time}", "set the alarm {time}", "i need an alarm {time}",
        "wake me {time}", "put an alarm {time}", "create an alarm {time}", "wake me up tomorrow {time}",
        "get me up {time}", "set an alarm for tomorrow {time}", "i have to get up {time} set an alarm",
    ],
    "get_time": [
        "what time is it", "what's the time", "tell me the time", "do you have the time", "what day is it",
        "what's today's date", "what is the date today", "which day is today", "current time", "what's the date",
        "what time is it now", "tell me today's date",
    ],
    "read_agenda": [
        "what do i have {day}", "what's on my calendar {day}", "do i have anything {day}", "any events {day}",
        "what are my plans {day}", "am i busy {day}", "check my calendar {day}", "my agenda {day}",
        "what meetings do i have {day}", "do i have any appointments {day}", "what's my schedule {day}",
        "is there anything on the calendar {day}",
    ],
    "create_event": [
        "add {title} to my calendar {day} {time}", "schedule {title} {day} {time}", "create an event {title} {day} {time}",
        "put {title} on my calendar {day} {time}", "new event {title} {day} {time}",
        "{day} {time} i have {title} add it to the calendar", "book {title} {day} {time}",
        "add an event called {title} {day} {time}", "create an appointment {title} {day} {time}",
        "calendar {title} {day} {time}", "schedule {title} {day} {time} for {dur}",
        "add {title} {day} {time} lasting {dur}", "create a {dur} event {title} {day} {time}",
        "put {title} {day} {time} on my calendar for {dur}", "new {dur} event {title} {day} {time}",
    ],
    "play_music": [
        "play {q}", "put on {q}", "play some {q}", "i want to listen to {q}", "listen to {q}", "play music by {q}",
        "put some {q} on", "start playing {q}", "i want to hear {q}", "play the song {q}", "play me {q}",
        "i feel like listening to {q}",
    ],
    "pause_music": [
        "pause", "pause the music", "stop the music", "stop playing", "pause playback", "stop the song", "pause it",
        "hold the music", "pause the song", "stop that", "stop the music for a moment", "pause this",
    ],
    "resume_music": [
        "resume", "resume the music", "continue playing", "keep playing", "unpause", "resume playback",
        "continue the music", "play again", "carry on with the music", "continue", "press play", "resume the song",
    ],
    "next_track": [
        "next song", "next track", "skip", "skip this song", "play the next one", "next", "skip this one",
        "go to the next song", "i don't like this one skip it", "skip track", "another song", "change the song",
    ],
    "previous_track": [
        "previous song", "previous track", "go back a song", "play the previous one", "last song",
        "go back one song", "the one before", "back to the previous track", "play the last song again", "previous",
        "rewind to the previous song", "go back a track",
    ],
    "now_playing": [
        "what song is this", "what's playing", "what is this song", "who sings this", "what am i listening to",
        "which song is playing", "name of this song", "what's this track", "what band is this",
        "tell me what's playing", "what's the name of this song", "who is this artist",
    ],
    "set_volume": [
        "set the volume to {pct}", "volume {pct}", "volume at {pct} percent", "put the volume at {pct}",
        "volume to {pct} percent", "change volume to {pct}", "make the volume {pct}", "set volume {pct} percent",
        "{pct} percent volume", "turn the volume to {pct}", "turn the volume up to {pct}", "lower the volume to {pct}",
    ],
    "open_app": [
        "open {app}", "launch {app}", "start {app}", "open the {app} app", "go to {app}", "show me {app}", "run {app}",
        "i want to open {app}", "open up {app}", "bring up {app}", "launch the {app} app",
    ],
    "battery_status": [
        "how much battery do i have", "battery level", "what's my battery", "how much charge is left",
        "battery percentage", "is my phone charged", "how's the battery", "check the battery", "battery status",
        "do i need to charge my phone", "how much battery is left", "what percent is my battery",
    ],
    "lookup_contact": [
        "what's {name}'s number", "find {name}'s phone number", "look up {name} in my contacts",
        "what is the number of {name}", "do i have {name}'s number", "search contacts for {name}",
        "give me {name}'s phone", "{name}'s number", "phone number for {name}", "find {name} in contacts",
        "what number does {name} have", "show me the contact for {name}",
    ],
    "append_note": [
        "add {text} to my {note} note", "write {text} in my {note} note", "append {text} to the {note} note",
        "note {text} in {note}", "put {text} in my {note} note", "add {text} to {note}",
        "in my {note} note add {text}", "save {text} to the {note} note", "jot down {text} in {note}",
        "add to my {note} note {text}",
    ],
    "read_note": [
        "read my {note} note", "read the {note} note", "what's in my {note} note", "open my {note} note and read it",
        "read me {note}", "what does my {note} note say", "read out the {note} note",
        "tell me what my {note} note says", "read note {note}", "tell me what's in the {note} note",
    ],
    "answer_web": [
        "who is {person}", "who was {person}", "when was {person} born", "what is the capital of {country}",
        "how many people live in {city}", "tell me about {person}", "where is {city}",
        "what is {thing}", "how does {thing} work", "explain {thing}", "what is the population of {country}",
        "search for {thing}", "what language do they speak in {country}", "how old is {person}",
        "what did {person} do", "look up {thing}", "how far is {city}", "is {city} bigger than {country}",
        "what is {person} famous for",
    ],
}

_ON = ["turn on the flashlight", "flashlight on", "switch on the torch", "torch on", "i need light",
       "turn the flashlight on", "enable the flashlight", "turn on the torch", "it's dark turn on the light",
       "light up the flashlight"]
_OFF = ["turn off the flashlight", "flashlight off", "switch off the torch", "torch off", "turn the flashlight off",
        "disable the flashlight", "kill the light", "turn off the torch", "stop the flashlight",
        "i don't need the flashlight anymore"]
_UP = ["turn it up", "louder", "volume up", "turn up the volume", "raise the volume", "increase the volume",
       "a bit louder", "i can't hear it turn it up", "make it louder", "crank it up"]
_DOWN = ["turn it down", "quieter", "volume down", "lower the volume", "turn down the volume", "decrease the volume",
         "a bit quieter", "it's too loud", "make it quieter", "not so loud"]

FIXED = {
    "set_flashlight": [(u, {"on": True}) for u in _ON] + [(u, {"on": False}) for u in _OFF],
    "change_volume": [(u, {"direction": "up"}) for u in _UP] + [(u, {"direction": "down"}) for u in _DOWN],
    "set_volume": [("mute", {"percent": 0}), ("mute the phone", {"percent": 0}), ("volume to the max", {"percent": 100}),
                   ("maximum volume", {"percent": 100}), ("full volume", {"percent": 100}),
                   ("silence the phone", {"percent": 0}), ("turn the volume all the way up", {"percent": 100}),
                   ("half volume", {"percent": 50}), ("volume at half", {"percent": 50}),
                   ("turn the sound off", {"percent": 0})],
    "set_timer": [("set a timer for half an hour", {"amount": 30, "unit": "minutes"}),
                  ("timer for an hour", {"amount": 1, "unit": "hours"}),
                  ("count down a minute", {"amount": 1, "unit": "minutes"}),
                  ("let me know in half an hour", {"amount": 30, "unit": "minutes"}),
                  ("set a timer for a quarter of an hour", {"amount": 15, "unit": "minutes"}),
                  ("timer for an hour and a half", {"amount": 90, "unit": "minutes"}),
                  ("give me a minute timer", {"amount": 1, "unit": "minutes"}),
                  ("let me know in an hour", {"amount": 1, "unit": "hours"}),
                  ("start a one hour timer", {"amount": 1, "unit": "hours"}),
                  ("half an hour timer", {"amount": 30, "unit": "minutes"})],
    "answer_web": [(u, {}) for u in [
        "how are you", "tell me a joke", "what's your name", "thank you", "what can you do",
        "send an email to james", "translate hello to french",
        "how many ounces in a cup", "what's the news today", "who won the game last night", "how do i make pancakes", "take a photo",
        "turn on wifi", "turn on bluetooth", "how tall is mount everest",
        "what is the meaning of life", "write a poem about the sea", "good morning", "what year did world war two end", "how old is the universe", "spell necessary",
        "order a pizza", "book a taxi", "how many calories in an apple",
        "define serendipity", "sing a song", "are you there", "never mind", "what movies are in theaters",
        "convert 10 miles to kilometers", "how do i tie a tie", "why is the sky blue", "what's the traffic like", "how do you spell rhythm", "who invented the telephone", "i'm bored",
    ]],
}

APPS = ["camera", "calculator", "settings", "clock", "calendar", "gallery", "messages", "phone", "notes", "files"]
MUSIC = ["relaxing music", "my favourites playlist", "something upbeat", "classical music", "country music",
         "the top hits", "workout music", "bruce springsteen", "fleetwood mac", "some hip hop"]
NAMES = ["james", "mary", "john smith", "sarah", "doctor patel", "mom", "dad", "emily", "michael", "aunt susan",
         "paul carter", "olivia", "david jones", "grandma", "liam", "sophie", "martha lewis", "chris", "anna", "peter"]
TITLES = ["dentist", "team meeting", "lunch with ana", "gym", "doctor appointment", "call with the bank",
          "dinner with mom", "haircut", "yoga class", "project review", "parent teacher meeting", "flight to lisbon",
          "birthday party", "car service", "coffee with james", "piano lesson", "job interview", "vet appointment",
          "movie night", "grocery shopping"]
NOTES = ["shopping list", "ideas", "todo", "groceries", "work", "journal", "recipes", "books to read", "travel",
         "meeting notes", "gifts", "projects"]
NOTE_TEXT = ["milk", "buy eggs and bread", "call the electrician", "book flights", "pay the rent", "renew passport",
             "email laura", "two tomatoes", "pick up the package", "water the plants", "finish the report",
             "new project idea"]
COUNTRIES = ["france", "japan", "brazil", "germany", "italy", "portugal", "mexico", "argentina", "canada", "egypt",
             "australia", "india", "norway", "greece", "peru", "morocco", "china", "sweden", "chile", "turkey"]
THINGS = ["photosynthesis", "a black hole", "inflation", "the blockchain", "the theory of relativity",
          "an electric motor", "artificial intelligence", "the greenhouse effect", "a vaccine", "the stock market",
          "dna", "an earthquake", "solar energy", "wifi", "a volcano", "democracy", "bitcoin", "a mortgage",
          "gravity", "cholesterol"]

# Added with the search tools.
T["search_music"] = ["search for {q} in my music app", "search music by {q}", "find songs by {q}", "look up {q} in metrolist", "search {q} in metrolist", "search for the song {q}", "find {q} in the music app", "show me songs by {q}", "search for music by {q}", "look for {q} in my music", "find the album {q}", "search metrolist for {q}"]
T["search_maps"] = ["find {p} on the map", "search for {p} in google maps", "show me {p} on the map", "directions to {p}", "how do i get to {p}", "take me to {p}", "navigate to {p}", "look up {p} on maps", "search maps for {p}", "find {p} in maps", "show {p} in google maps", "route to {p}", "i need to get to {p}"]
PLACES = ["the nearest pharmacy", "an italian restaurant", "a gas station", "the airport", "home", "work", "a supermarket nearby", "the train station", "coffee shops near me", "central park", "the eiffel tower", "a hospital", "an atm", "the city centre", "a parking lot", "the nearest bakery", "a hotel in madrid", "the beach", "a pizza place", "the library", "42 main street", "the bus station", "a vegan restaurant", "the cinema", "a hardware store"]

# Added for router v4: the MASSIVE eval sent many plain music and alarm requests to answer_web.
T["play_music"] += ['hey play {q}', 'can you play {q}', 'could you put on {q}', 'play a bit of {q}', 'put some {q} on', 'start playing {q}', "i'd like to hear {q}", 'play me {q}', "let's hear {q}", 'i feel like {q}', 'play {q} please', 'please put on {q}', 'can you put on some {q}', 'play the album {q}', 'play the playlist {q}', 'shuffle {q}', 'play songs by {q}', 'i need some {q}', 'throw on {q}', 'queue up {q}']
T["set_alarm"] += ['set my alarm {time}', 'set an alarm for tomorrow {time}', 'i need to get up {time}', 'please wake me {time}', 'can you wake me up {time}', 'turn on an alarm {time}', 'alarm for tomorrow {time}', 'i want an alarm {time}', 'make an alarm {time}', 'i have to wake up {time}', 'hey set an alarm {time}', 'tomorrow wake me up {time}']
MUSIC += ['80s music', '90s rock', 'sleep music', 'music to focus', 'lo-fi beats', 'chill music', 'country music', 'the radio', 'my playlist', 'calm music', 'love songs', 'hip hop', 'electronic music', 'the new taylor swift album', 'my liked songs', 'music for cooking', 'smooth jazz', 'indie music', "today's top hits", 'classic rock']

# Added for router v5: calls, reminders, and requests that depend on the previous one.
T["call_contact"] = ['call {name}', 'phone {name}', 'give {name} a call', 'ring {name}', 'dial {name}', 'make a call to {name}', 'i want to call {name}', 'can you call {name}', "call {name}'s mobile", 'start a call with {name}', 'call {name} now', 'get {name} on the phone']
T["set_reminder"] = ['remind me to {text} {when}', '{when} remind me to {text}', 'set a reminder {when} to {text}', 'remind me {when} to {text}', 'create a reminder to {text} {when}', "don't let me forget to {text} {when}", '{when} i need to {text} remind me', 'reminder {when} {text}', 'add a reminder to {text} {when}', 'can you remind me to {text} {when}', 'i need a reminder to {text} {when}', 'ping me {when} to {text}']
REMIND_TEXT = ['buy bread', 'call mom', 'take the laundry out', 'take my pills', 'water the plants', 'pay the electricity bill', 'take out the trash', 'call the dentist', 'pick up the kids', 'send the report', 'turn off the oven', 'buy milk', 'check my email', 'stretch', 'drink water', 'walk the dog', 'book the table', 'call the plumber', "make a doctor's appointment", 'return the library book']
IN = ['in {dur}']
INCOMPLETE = {'set_alarm': ['set an alarm', 'wake me up', 'set my alarm', 'create an alarm', 'i need an alarm', 'i want an alarm', 'set the alarm clock'], 'set_timer': ['set a timer', 'start a timer', 'i need a timer', 'create a timer', 'put on a timer', 'can you set a timer'], 'call_contact': ['make a call', 'call someone', 'i want to call', 'i need to make a call', 'place a call', 'start a call'], 'set_reminder': ['remind me to {text}', 'set a reminder to {text}', "don't let me forget to {text}", 'create a reminder to {text}', 'i need to {text} remind me', 'add a reminder to {text}']}
ANSWER = {'set_alarm': ['{time}', '{time} please', 'make it {time}', 'uh {time}', 'set it {time}'], 'set_timer': ['{dur}', 'for {dur}', '{dur} please', 'make it {dur}', 'uh {dur}'], 'call_contact': ['{name}', 'call {name}', '{name} please', 'to {name}', 'uh {name}'], 'set_reminder': ['{when}', '{when} please', 'remind me {when}', 'uh {when}', 'do it {when}']}
FOLLOW = {'read_agenda': ['and {day}', 'what about {day}', 'and {day}?', 'how about {day}', 'and what do i have {day}'], 'set_alarm': ['and another one {time}', 'another one {time}', 'one more {time}', 'and one more {time}', 'add another {time}'], 'set_timer': ['and another one for {dur}', 'another one for {dur}', 'one more for {dur}', 'and a second one for {dur}', 'add another for {dur}'], 'lookup_contact': ["and {name}'s", 'what about {name}', 'and {name}?', "and {name}'s number", "also {name}'s"]}
CALL_IT = ['call them', 'call her', 'call him', 'ok call', 'call that number', 'dial it', 'go ahead and call', 'ring them', 'call her now', 'phone him']

# Added with weather, messages, cancelling, do not disturb, sums and notifications.
for _t in ("get_weather", "send_message", "cancel_timer", "cancel_alarm", "read_notifications", "calculate"):
    assert _t not in T
T["get_weather"] = ["what's the weather", "what's the weather like", "how's the weather", "will it rain", "do i need an umbrella", "is it going to rain", "how hot is it outside", "what's the temperature outside", "weather forecast", "is it cold outside", "what's the weather {day}", "will it rain {day}", "what's the forecast {day}", "how cold will it be {day}", "what's the weather in {place}", "how's the weather in {place}", "is it raining in {place}", "weather in {place} {day}", "what's the temperature in {place}", "will it rain in {place} {day}", "what's the forecast for {place}", "is it sunny in {place}", "do i need a jacket {day}"]
T["send_message"] = ["send a message to {name} saying {text}", "text {name} {text}", "message {name} that {text}", "send {name} a text saying {text}", "write to {name} that {text}", "text {name} saying {text}", "send a whatsapp to {name} saying {text}", "tell {name} by message that {text}", "send {name} a message that says {text}", "send a message to {name}", "text {name}", "message {name}", "send {name} a message", "write a message to {name}", "send a text to {name}"]
T["cancel_timer"] = ["cancel the timer", "stop the timer", "turn off the timer", "delete the timer", "cancel my timer", "remove the timer", "stop the countdown", "cancel the countdown", "get rid of the timer", "end the timer", "kill the timer", "dismiss the timer"]
T["cancel_alarm"] = ["cancel my alarm", "turn off my alarm", "delete the alarm", "remove my alarm", "cancel the alarm", "turn off the alarm for tomorrow", "i don't need the alarm anymore", "switch off the alarm", "disable my alarm", "dismiss the alarm", "delete my alarm for tomorrow", "get rid of my alarm"]
T["read_notifications"] = ["read my notifications", "what notifications do i have", "do i have any messages", "read my messages", "any new messages", "what did i miss", "check my notifications", "read me my notifications", "who messaged me", "have i got any notifications", "any notifications", "read the latest messages"]
T["calculate"] = ["what's {a} plus {b}", "what is {a} times {b}", "{a} times {b}", "{a} plus {b}", "{a} minus {b}", "what's {a} divided by {b}", "how much is {a} times {b}", "calculate {a} times {b}", "what's {pct}% of {a}", "what is {pct} percent of {a}", "square root of {a}", "what's the square root of {a}", "{a} divided by {b}", "how much is {a} minus {b}", "add {a} and {b}", "multiply {a} by {b}", "divide {a} by {b}"]
FIXED["set_do_not_disturb"] = [(u, {"on": True}) for u in ["turn on do not disturb", "do not disturb on", "enable do not disturb", "activate do not disturb", "silence my notifications", "put the phone on do not disturb", "switch on do not disturb", "mute all notifications", "i don't want to be disturbed", "go into do not disturb"]] + \
    [(u, {"on": False}) for u in ["turn off do not disturb", "disable do not disturb", "do not disturb off", "switch off do not disturb", "deactivate do not disturb", "unmute notifications", "turn notifications back on", "end do not disturb", "stop do not disturb", "exit do not disturb"]]
TOWNS = ["london", "new york", "manchester", "seattle", "miami", "edinburgh", "denver", "austin", "vancouver", "glasgow"]
MESSAGE_TEXT = ["i'm running late", "i'm on my way", "call me when you can", "i'm home", "see you tonight", "happy birthday", "dinner is ready", "i forgot my keys", "please buy bread", "thanks for everything", "i'm at the station", "let's meet tomorrow", "i'll call you later", "don't forget the meeting", "i'll be there in ten minutes"]
INCOMPLETE["send_message"] = ["send a message to {name}", "text {name}", "message {name}", "write to {name}", "send {name} a message", "send a text to {name}"]
ANSWER["send_message"] = ["{text}", "tell them {text}", "say {text}", "that {text}", "just say {text}"]
FOLLOW["get_weather"] = ["and {day}", "what about {day}", "and in {place}", "what about in {place}", "and {day} in {place}"]
