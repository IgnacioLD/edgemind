WRAP = ["{}", "{}", "{}", "bitte {}", "{} bitte", "hey {}", "ok {}", "nico {}"]
UNITS = {"seconds": ("sekunde", "sekunden"), "minutes": ("minute", "minuten"), "hours": ("stunde", "stunden")}
_WEEK = {"monday": "montag", "tuesday": "dienstag", "wednesday": "mittwoch", "thursday": "donnerstag",
         "friday": "freitag", "saturday": "samstag", "sunday": "sonntag"}
DAYS = {"today": ["heute"], "tomorrow": ["morgen"]} | {
    k: [f"am {d}", f"nächsten {d}", f"diesen {d}", f"am kommenden {d}"] for k, d in _WEEK.items()}


def _per(h):
    return "nachts" if h < 5 else "morgens" if h < 12 else "nachmittags" if h < 18 else "abends"


def time(h, m):
    h12, nh = h % 12 or 12, (h + 1) % 24
    out = [f"um {h} uhr {m}" if m else f"um {h} uhr", f"um {h}:{m:02d} uhr"]
    if m == 0:
        out.append(f"um {h12} uhr {_per(h)}")
        out += ["um 12 uhr mittags"] * (h == 12) + ["um mitternacht"] * (h == 0)
    elif m == 30:
        out.append(f"um halb {nh % 12 or 12} {_per(h)}")
    elif m == 15:
        out.append(f"um viertel nach {h12} {_per(h)}")
    elif m == 45:
        out.append(f"um viertel vor {nh % 12 or 12} {_per(nh)}")
    else:
        out.append(f"um {h12} uhr {m} {_per(h)}")
    return out


DURS = [("30 minuten", 30), ("eine halbe stunde", 30), ("eine stunde", 60), ("1 stunde", 60), ("2 stunden", 120),
        ("45 minuten", 45), ("90 minuten", 90), ("15 minuten", 15), ("anderthalb stunden", 90), ("3 stunden", 180)]

T = {
    "set_timer": [
        "stell einen timer auf {dur}", "timer auf {dur}", "starte einen countdown von {dur}",
        "sag mir in {dur} bescheid", "zähle {dur} runter", "starte einen timer für {dur}",
        "stell mir einen timer auf {dur}", "{dur} timer", "erinnere mich in {dur}",
        "erstelle einen timer für {dur}", "stoppe {dur}", "timer für {dur} stellen",
    ],
    "set_alarm": [
        "stell einen wecker {time}", "weck mich {time}", "wecker {time}", "stell den alarm {time}",
        "stell den wecker {time}", "ich brauche einen wecker {time}", "weck mich morgen {time}",
        "erstelle einen alarm {time}", "programmiere einen wecker {time}",
        "ich will {time} aufstehen stell einen wecker", "stell einen wecker für morgen {time}",
        "alarm {time} stellen",
    ],
    "get_time": [
        "wie spät ist es", "sag mir die uhrzeit", "wie viel uhr ist es", "hast du die uhrzeit",
        "welcher tag ist heute", "den wievielten haben wir heute", "welches datum ist heute",
        "weißt du wie spät es ist", "aktuelle uhrzeit", "wie spät ist es jetzt", "sag mir welcher tag heute ist",
        "was für ein datum haben wir",
    ],
    "read_agenda": [
        "was habe ich {day}", "was steht {day} in meinem kalender", "habe ich {day} etwas",
        "welche termine habe ich {day}", "was habe ich {day} vor", "bin ich {day} beschäftigt",
        "schau {day} in meinen kalender", "welche meetings habe ich {day}", "habe ich {day} einen termin",
        "wie sieht mein kalender {day} aus", "nenn mir meine termine {day}", "steht {day} etwas im kalender",
    ],
    "create_event": [
        "trag {title} {day} {time} in den kalender ein", "erstelle einen termin {title} {day} {time}",
        "notiere {title} {day} {time}", "setz {title} {day} {time} in den kalender", "plane {title} {day} {time}",
        "neuer termin {title} {day} {time}", "{day} {time} habe ich {title} trag das in den kalender ein",
        "lege {title} {day} {time} an", "füge einen termin {day} {time} namens {title} hinzu",
        "mach einen termin {title} {day} {time}", "trag {title} {day} {time} für {dur} ein",
        "erstelle einen termin {title} {day} {time} für {dur}", "plane {title} {day} {time} mit einer dauer von {dur}",
        "notiere {title} {day} {time} das dauert {dur}", "neuer termin {title} {day} {time} dauer {dur}",
    ],
    "play_music": [
        "spiel {q}", "spiele {q} ab", "spiel musik von {q}", "ich möchte {q} hören", "mach {q} an",
        "spiel etwas von {q}", "{q} hören", "spiel das lied {q}", "ich will {q} hören", "leg {q} auf",
        "spiel mir {q}", "ich habe lust auf {q}",
    ],
    "pause_music": [
        "pause", "pausiere die musik", "stopp die musik", "stopp", "halte die musik an", "pausiere das lied",
        "stopp das lied", "halt das an", "mach die musik aus", "stopp die wiedergabe", "pausiere das",
        "halte die musik kurz an",
    ],
    "resume_music": [
        "weiter", "mach weiter", "setz die musik fort", "weiter mit der musik", "wiedergabe fortsetzen",
        "mach die musik wieder an", "drück auf play", "fortsetzen", "spiel weiter", "weiter mit dem lied",
        "pause beenden", "lass die musik weiterlaufen",
    ],
    "next_track": [
        "nächstes lied", "nächstes", "überspringe das lied", "überspring diesen song", "spiel das nächste",
        "überspringen", "ein anderes lied", "wechsle das lied", "weiter zum nächsten",
        "das gefällt mir nicht überspring es", "nächster titel", "nächster song",
    ],
    "previous_track": [
        "vorheriges lied", "zurück", "geh zum vorherigen zurück", "spiel das vorherige", "das davor",
        "ein lied zurück", "vorheriger titel", "spiel das lied von vorhin", "geh ein lied zurück",
        "zurück zum vorherigen lied", "das vorherige nochmal", "spiel das letzte nochmal",
    ],
    "now_playing": [
        "welches lied ist das", "was läuft gerade", "was läuft", "wer singt das", "was höre ich gerade",
        "wie heißt dieses lied", "von wem ist dieses lied", "welcher song läuft", "sag mir was gerade läuft",
        "welche band ist das", "name von diesem lied", "was ist das für ein titel",
    ],
    "set_volume": [
        "stell die lautstärke auf {pct}", "lautstärke auf {pct}", "lautstärke auf {pct} prozent",
        "mach die lautstärke auf {pct}", "setz die lautstärke auf {pct} prozent", "lautstärke {pct}",
        "lass die lautstärke bei {pct}", "ich will die lautstärke auf {pct} prozent",
        "ändere die lautstärke auf {pct}", "dreh die lautstärke auf {pct}", "lautstärke runter auf {pct}",
        "stell den ton auf {pct} prozent",
    ],
    "open_app": [
        "öffne {app}", "{app} öffnen", "starte {app}", "geh zu {app}", "öffne die app {app}", "mach {app} auf",
        "ich möchte {app} öffnen", "öffne mir {app}", "öffne die {app} app",
        "zeig mir {app}", "starte die app {app}",
    ],
    "battery_status": [
        "wie viel akku habe ich", "akkustand", "wie viel akku habe ich noch", "wie steht es um den akku",
        "akku in prozent", "habe ich noch akku", "ist das handy geladen", "schau nach dem akku",
        "akkustatus", "muss ich das handy laden", "wie viel ladung ist noch da", "sag mir den akkustand",
    ],
    "lookup_contact": [
        "wie ist die nummer von {name}", "such die telefonnummer von {name}", "such {name} in meinen kontakten",
        "sag mir die nummer von {name}", "habe ich die nummer von {name}", "nummer von {name}",
        "gib mir die telefonnummer von {name}", "finde {name} in den kontakten", "welche nummer hat {name}",
        "finde den kontakt von {name}", "ich brauche die nummer von {name}", "zeig mir den kontakt von {name}",
    ],
    "append_note": [
        "füge {text} zu meiner notiz {note} hinzu", "schreib {text} in die notiz {note}",
        "schreibe {text} in meine notiz {note}", "notiere {text} in {note}", "füge {text} zu {note} hinzu",
        "in meiner notiz {note} ergänze {text}", "speichere {text} in der notiz {note}",
        "setz {text} in meine notiz {note}", "ergänze {text} in der notiz {note}",
        "füge zur notiz {note} {text} hinzu",
    ],
    "read_note": [
        "lies meine notiz {note}", "lies mir die notiz {note} vor", "was steht in meiner notiz {note}",
        "lies die notiz {note}", "was sagt meine notiz {note}", "öffne meine notiz {note} und lies sie vor",
        "sag mir was in der notiz {note} steht", "lies mir {note} vor", "lies die notiz {note} laut vor",
        "was habe ich in {note} notiert",
    ],
    "answer_web": [
        "wer ist {person}", "wer war {person}", "wann wurde {person} geboren", "was ist die hauptstadt von {country}",
        "wie viele menschen leben in {city}", "erzähl mir von {person}",
        "wo liegt {city}", "was ist {thing}", "wie funktioniert {thing}", "erklär mir {thing}",
        "wie viele einwohner hat {country}", "such nach {thing}", "welche sprache spricht man in {country}",
        "wie alt ist {person}", "was hat {person} gemacht", "such informationen über {thing}",
        "wie weit ist {city} entfernt", "ist {city} größer als {country}", "warum ist {person} berühmt",
    ],
}

_ON = ["mach die taschenlampe an", "taschenlampe an", "schalte die taschenlampe ein",
       "aktiviere die taschenlampe", "mach das licht an", "ich brauche licht", "taschenlampe einschalten",
       "gib mir licht", "mach mir die taschenlampe an", "ich sehe nichts mach die taschenlampe an"]
_OFF = ["mach die taschenlampe aus", "taschenlampe aus", "schalte die taschenlampe aus",
        "deaktiviere die taschenlampe", "mach das licht aus", "ich brauche die taschenlampe nicht mehr",
        "taschenlampe ausschalten", "licht aus", "du kannst die taschenlampe ausmachen",
        "mach mir die taschenlampe aus"]
_UP = ["mach lauter", "lauter", "dreh auf", "mach ein bisschen lauter", "mach die musik lauter",
       "ich höre nichts mach lauter", "mehr lautstärke", "erhöhe die lautstärke", "etwas lauter",
       "dreh den ton auf"]
_DOWN = ["mach leiser", "leiser", "dreh runter", "mach ein bisschen leiser", "mach die musik leiser",
         "das ist zu laut", "weniger lautstärke", "verringere die lautstärke", "etwas leiser",
         "dreh den ton runter"]

FIXED = {
    "set_flashlight": [(u, {"on": True}) for u in _ON] + [(u, {"on": False}) for u in _OFF],
    "change_volume": [(u, {"direction": "up"}) for u in _UP] + [(u, {"direction": "down"}) for u in _DOWN],
    "set_volume": [("stell das handy stumm", {"percent": 0}), ("schalte das telefon stumm", {"percent": 0}),
                   ("lautstärke auf maximum", {"percent": 100}), ("dreh die lautstärke voll auf", {"percent": 100}),
                   ("volle lautstärke", {"percent": 100}), ("mach den ton aus", {"percent": 0}),
                   ("lautstärke auf die hälfte", {"percent": 50}), ("halbe lautstärke", {"percent": 50}),
                   ("stell das handy auf lautlos", {"percent": 0}), ("maximale lautstärke", {"percent": 100})],
    "set_timer": [("stell einen timer auf eine halbe stunde", {"amount": 30, "unit": "minutes"}),
                  ("timer auf eine stunde", {"amount": 1, "unit": "hours"}),
                  ("countdown von einer minute", {"amount": 1, "unit": "minutes"}),
                  ("sag mir in einer halben stunde bescheid", {"amount": 30, "unit": "minutes"}),
                  ("stell einen timer auf eine viertelstunde", {"amount": 15, "unit": "minutes"}),
                  ("timer auf anderthalb stunden", {"amount": 90, "unit": "minutes"}),
                  ("stell mir eine minute timer", {"amount": 1, "unit": "minutes"}),
                  ("sag mir in einer stunde bescheid", {"amount": 1, "unit": "hours"}),
                  ("starte einen timer für eine stunde", {"amount": 1, "unit": "hours"}),
                  ("eine halbe stunde timer", {"amount": 30, "unit": "minutes"})],
    "answer_web": [(u, {}) for u in [
        "wie geht es dir", "erzähl mir einen witz", "wie heißt du", "danke", "was kannst du",
        "schick eine e-mail an lukas", "übersetze hallo ins französische", "wie viel gramm hat eine unze",
        "was gibt es heute neues", "wer hat gestern das spiel gewonnen",
        "wie macht man pfannkuchen", "mach ein foto", "schalte das wlan ein", "aktiviere bluetooth",
        "wie hoch ist der mount everest", "was ist der sinn des lebens",
        "schreib ein gedicht über das meer", "guten morgen", "in welchem jahr endete der zweite weltkrieg", "wie alt ist das universum",
        "wie schreibt man rhythmus", "bestell eine pizza", "ruf ein taxi",
        "wie viele kalorien hat ein apfel", "was bedeutet vergänglich", "sing ein lied", "bist du da",
        "vergiss es", "welche filme laufen im kino", "rechne 10 meilen in kilometer um",
        "wie bindet man eine krawatte", "warum ist der himmel blau", "wie ist der verkehr", "wie schreibt man portemonnaie", "wer hat das telefon erfunden",
        "mir ist langweilig",
    ]],
}

APPS = ["kamera", "rechner", "einstellungen", "uhr", "kalender", "galerie", "nachrichten", "telefon", "notizen",
        "dateien"]
MUSIC = ["entspannte musik", "meine lieblingsplaylist", "etwas fröhliches", "klassische musik", "schlager",
         "die aktuellen hits", "musik zum trainieren", "herbert grönemeyer", "nena", "ein bisschen rap"]
NAMES = ["lukas", "maria", "peter müller", "anna", "frau doktor weber", "mama", "papa", "lena", "michael",
         "tante ingrid", "herr schneider", "sophie", "thomas schmidt", "oma", "felix", "julia", "frau becker",
         "jonas", "laura", "paul"]
TITLES = ["zahnarzt", "teammeeting", "mittagessen mit anna", "fitnessstudio", "arzttermin",
          "telefonat mit der bank", "abendessen mit mama", "friseur", "yogakurs", "projektbesprechung",
          "elternabend", "flug nach lissabon", "geburtstag von peter", "autoinspektion", "kaffee mit lukas",
          "klavierstunde", "vorstellungsgespräch", "tierarzt", "kinoabend", "wocheneinkauf"]
NOTES = ["einkaufsliste", "ideen", "aufgaben", "einkäufe", "arbeit", "tagebuch", "rezepte", "leseliste",
         "reisen", "besprechungsnotizen", "geschenke", "projekte"]
NOTE_TEXT = ["milch", "eier und brot kaufen", "den elektriker anrufen", "flüge buchen", "die miete zahlen",
             "reisepass verlängern", "laura schreiben", "zwei tomaten", "das paket abholen",
             "die pflanzen gießen", "den bericht fertig machen", "neue projektidee"]
COUNTRIES = ["frankreich", "japan", "brasilien", "deutschland", "italien", "portugal", "mexiko", "argentinien",
             "kanada", "ägypten", "australien", "indien", "norwegen", "griechenland", "peru", "marokko", "china",
             "schweden", "chile", "spanien"]
THINGS = ["die photosynthese", "ein schwarzes loch", "die inflation", "die blockchain",
          "die relativitätstheorie", "ein elektromotor", "künstliche intelligenz", "der treibhauseffekt",
          "ein impfstoff", "die börse", "die dna", "ein erdbeben", "solarenergie", "wlan", "ein vulkan",
          "die demokratie", "bitcoin", "eine hypothek", "die schwerkraft", "cholesterin"]

# Added with the search tools.
T["search_music"] = ["suche {q} in metrolist", "suche lieder von {q}", "suche musik von {q}", "such {q} in der musik-app", "suche das lied {q}", "finde lieder von {q}", "zeig mir lieder von {q}", "suche {q} in meiner musik", "suche das album {q}", "such mir musik von {q}", "zeig mir songs von {q}", "suche in metrolist nach {q}"]
T["search_maps"] = ["suche {p} auf der karte", "suche {p} in google maps", "zeig mir {p} auf der karte", "wie komme ich zu {p}", "bring mich zu {p}", "navigiere zu {p}", "route zu {p}", "suche in maps nach {p}", "finde {p} auf der karte", "zeig {p} in google maps", "wegbeschreibung zu {p}", "ich möchte zu {p}", "führe mich zu {p}"]
PLACES = ["apotheke in der nähe", "italienisches restaurant", "tankstelle", "flughafen", "zuhause", "arbeit", "supermarkt in der nähe", "hauptbahnhof", "cafés in meiner nähe", "englischer garten", "brandenburger tor", "krankenhaus", "geldautomat", "stadtmitte", "parkplatz", "nächste bäckerei", "hotel in hamburg", "strand", "pizzeria", "bibliothek", "hauptstraße 12", "busbahnhof", "veganes restaurant", "kino", "baumarkt"]

# Added for router v4: the MASSIVE eval sent many plain music and alarm requests to answer_web.
T["play_music"] += ['hey spiel {q}', 'kannst du {q} spielen', 'spiel mir {q}', 'spiel ein bisschen {q}', 'leg {q} auf', 'mach {q} an', 'starte {q}', 'ich will {q} hören', 'ich hätte gern {q}', 'lass {q} laufen', 'spiel bitte {q}', 'bitte spiel {q}', 'kannst du {q} anmachen', 'spiel das album {q}', 'spiel die playlist {q}', 'spiel lieder von {q}', 'ich brauche {q}', 'mach mal {q} an', 'spiel doch {q}', 'ich habe lust auf {q}']
T["set_alarm"] += ['stell meinen wecker {time}', 'stell einen wecker für morgen {time}', 'ich muss {time} aufstehen', 'weck mich bitte {time}', 'kannst du mich {time} wecken', 'aktivier einen wecker {time}', 'wecker für morgen {time}', 'ich möchte einen wecker {time}', 'richte einen wecker {time} ein', 'ich muss {time} aufwachen', 'hey stell einen wecker {time}', 'morgen weck mich {time}']
MUSIC += ['musik aus den achtzigern', 'rock aus den neunzigern', 'musik zum einschlafen', 'musik zum konzentrieren', 'schlager', 'chillige musik', 'deutschrap', 'das radio', 'meine playlist', 'ruhige musik', 'liebeslieder', 'hip hop', 'elektronische musik', 'das neue album von rammstein', 'meine lieblingssongs', 'musik zum kochen', 'sanften jazz', 'indie musik', 'die aktuellen charts', 'klassikradio']

# Added for router v5: calls, reminders, and requests that depend on the previous one.
T["call_contact"] = ['ruf {name} an', 'ruf bei {name} an', 'telefoniere mit {name}', 'ich will {name} anrufen', 'kannst du {name} anrufen', 'wähl die nummer von {name}', 'ruf {name} auf dem handy an', 'starte einen anruf mit {name}', 'ruf jetzt {name} an', 'ich muss {name} anrufen', '{name} anrufen', 'mach einen anruf bei {name}']
T["set_reminder"] = ['erinnere mich {when} an {text}', '{when} erinnere mich an {text}', 'stell eine erinnerung {when} für {text}', 'erinner mich an {text} {when}', 'erstelle eine erinnerung für {text} {when}', 'lass mich {text} {when} nicht vergessen', 'erinnerung {when} {text}', 'kannst du mich {when} an {text} erinnern', 'sag mir {when} bescheid wegen {text}', 'mach eine erinnerung {when} für {text}', 'ich brauche {when} eine erinnerung an {text}', 'erinnere mich bitte {when} an {text}']
REMIND_TEXT = ['das brot', 'den anruf bei mama', 'die wäsche', 'meine tabletten', 'die pflanzen', 'die stromrechnung', 'den müll', 'den zahnarzttermin', 'die kinder', 'den bericht', 'den ofen', 'die milch', 'meine e-mails', 'das training', 'den hund', 'die tischreservierung', 'den klempner', 'den arzttermin', 'das paket', 'die geburtstagskarte']
IN = ['in {dur}']
INCOMPLETE = {'set_alarm': ['stell einen wecker', 'weck mich', 'stell den wecker', 'ich brauche einen wecker', 'erstelle einen wecker', 'mach einen wecker'], 'set_timer': ['stell einen timer', 'starte einen timer', 'ich brauche einen timer', 'erstelle einen timer', 'mach einen timer'], 'call_contact': ['ruf jemanden an', 'ich will anrufen', 'mach einen anruf', 'ich muss telefonieren', 'starte einen anruf', 'ich möchte jemanden anrufen'], 'set_reminder': ['erinnere mich an {text}', 'stell eine erinnerung für {text}', 'erstelle eine erinnerung für {text}', 'lass mich {text} nicht vergessen', 'erinner mich an {text}', 'mach eine erinnerung für {text}']}
ANSWER = {'set_alarm': ['{time}', '{time} bitte', 'stell ihn {time}', 'also {time}', 'äh {time}'], 'set_timer': ['{dur}', 'auf {dur}', '{dur} bitte', 'also {dur}', 'äh {dur}'], 'call_contact': ['{name}', 'ruf {name} an', '{name} bitte', 'also {name}', 'äh {name}'], 'set_reminder': ['{when}', '{when} bitte', 'erinnere mich {when}', 'also {when}', 'äh {when}']}
FOLLOW = {'read_agenda': ['und {day}', 'und {day}?', 'was ist mit {day}', 'und wie sieht es {day} aus', 'und was habe ich {day}'], 'set_alarm': ['und noch einen {time}', 'noch einen {time}', 'einen weiteren {time}', 'und einen {time}', 'noch einen wecker {time}'], 'set_timer': ['und noch einen auf {dur}', 'noch einen auf {dur}', 'einen weiteren auf {dur}', 'und einen auf {dur}', 'noch einen timer auf {dur}'], 'lookup_contact': ['und die von {name}', 'und {name}?', 'und die nummer von {name}', 'auch die von {name}', 'was ist mit {name}']}
CALL_IT = ['ruf an', 'ruf ihn an', 'ruf sie an', 'ok ruf an', 'wähl die nummer', 'ruf die nummer an', 'ruf jetzt an', 'dann ruf an', 'ruf da an', 'ruf sie bitte an']

# Added with weather, messages, cancelling, do not disturb, sums and notifications.
for _t in ("get_weather", "send_message", "cancel_timer", "cancel_alarm", "read_notifications", "calculate"):
    assert _t not in T
T["get_weather"] = ["wie ist das wetter", "wie wird das wetter", "regnet es", "brauche ich einen regenschirm", "wie warm ist es draußen", "wie viel grad sind es", "ist es kalt draußen", "sag mir das wetter", "wettervorhersage", "wird es regnen", "wie wird das wetter {day}", "regnet es {day}", "wie warm wird es {day}", "das wetter {day}", "wie ist das wetter in {place}", "regnet es in {place}", "wie viel grad sind es in {place}", "wetter in {place}", "wie wird das wetter in {place} {day}", "regnet es {day} in {place}", "wettervorhersage für {place}", "scheint in {place} die sonne", "brauche ich {day} eine jacke"]
T["send_message"] = ["schick {name} eine nachricht dass {text}", "schreib {name} dass {text}", "schick {name} eine whatsapp dass {text}", "sag {name} per nachricht dass {text}", "schreib {name} {text}", "nachricht an {name} {text}", "schick {name} eine sms dass {text}", "schreib eine nachricht an {name} dass {text}", "sende {name} die nachricht {text}", "schick {name} eine nachricht", "schreib {name}", "schick eine nachricht an {name}", "schreib eine nachricht an {name}", "schick {name} eine sms", "schick {name} eine whatsapp"]
T["cancel_timer"] = ["brich den timer ab", "stopp den timer", "lösch den timer", "schalte den timer aus", "beende den timer", "timer abbrechen", "timer stoppen", "mach den timer aus", "entferne den timer", "ich brauche den timer nicht mehr", "brich den countdown ab", "stopp den countdown"]
T["cancel_alarm"] = ["lösch meinen wecker", "schalte den wecker aus", "deaktiviere den wecker", "brich den alarm ab", "lösch den alarm", "wecker aus", "entferne den wecker", "ich brauche den wecker nicht mehr", "mach den wecker aus", "deaktiviere den alarm", "lösch den wecker für morgen", "stell den wecker ab"]
T["read_notifications"] = ["lies meine benachrichtigungen vor", "welche benachrichtigungen habe ich", "habe ich nachrichten", "lies meine nachrichten vor", "habe ich neue nachrichten", "was habe ich verpasst", "lies mir die benachrichtigungen vor", "wer hat mir geschrieben", "gibt es neue benachrichtigungen", "zeig meine benachrichtigungen", "lies mir meine nachrichten vor", "habe ich benachrichtigungen"]
T["calculate"] = ["was ist {a} plus {b}", "was ist {a} mal {b}", "{a} mal {b}", "{a} plus {b}", "{a} minus {b}", "was ist {a} geteilt durch {b}", "wie viel ist {a} mal {b}", "rechne {a} mal {b}", "was sind {pct}% von {a}", "was sind {pct} prozent von {a}", "wurzel aus {a}", "was ist die wurzel aus {a}", "{a} geteilt durch {b}", "wie viel ist {a} minus {b}", "addiere {a} und {b}", "multipliziere {a} mit {b}", "teile {a} durch {b}"]
FIXED["set_do_not_disturb"] = [(u, {"on": True}) for u in ["schalte nicht stören ein", "nicht stören an", "aktiviere nicht stören", "nicht stören einschalten", "schalte die benachrichtigungen stumm", "ich will nicht gestört werden", "mach nicht stören an", "aktiviere den nicht stören modus", "stell das handy auf nicht stören", "nicht stören aktivieren"]] + \
    [(u, {"on": False}) for u in ["schalte nicht stören aus", "nicht stören aus", "deaktiviere nicht stören", "nicht stören ausschalten", "mach nicht stören aus", "beende nicht stören", "benachrichtigungen wieder an", "deaktiviere den nicht stören modus", "schalte die benachrichtigungen wieder ein", "nicht stören beenden"]]
TOWNS = ["münchen", "hamburg", "köln", "frankfurt", "stuttgart", "wien", "zürich", "dresden", "leipzig", "bremen"]
MESSAGE_TEXT = ["ich komme später", "ich bin unterwegs", "ruf mich an wenn du kannst", "ich bin zu hause", "bis heute abend", "alles gute zum geburtstag", "das essen ist fertig", "ich habe die schlüssel vergessen", "kauf bitte brot", "danke für alles", "ich bin am bahnhof", "wir sehen uns morgen", "ich rufe dich später an", "vergiss das meeting nicht", "ich bin in zehn minuten da"]
INCOMPLETE["send_message"] = ["schick {name} eine nachricht", "schreib {name}", "schick eine nachricht an {name}", "schreib eine nachricht an {name}", "schick {name} eine sms", "schick {name} eine whatsapp"]
ANSWER["send_message"] = ["{text}", "dass {text}", "sag dass {text}", "schreib dass {text}", "schreib {text}"]
FOLLOW["get_weather"] = ["und {day}", "und {day}?", "und in {place}", "und in {place}?", "und {day} in {place}"]
