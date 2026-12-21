WRAP = ["{}", "{}", "{}", "per favore {}", "{} per favore", "ehi {}", "ok {}", "nico {}"]
UNITS = {"seconds": ("secondo", "secondi"), "minutes": ("minuto", "minuti"), "hours": ("ora", "ore")}
_MASC = {"monday": "lunedì", "tuesday": "martedì", "wednesday": "mercoledì", "thursday": "giovedì",
         "friday": "venerdì", "saturday": "sabato"}
DAYS = (
    {"today": ["oggi"], "tomorrow": ["domani"]}
    | {k: [d, f"questo {d}", f"{d} prossimo", f"il prossimo {d}"] for k, d in _MASC.items()}
    | {"sunday": ["domenica", "questa domenica", "domenica prossima", "la prossima domenica"]}
)


def _per(h):
    return "di notte" if h < 5 else "di mattina" if h < 12 else "del pomeriggio" if h < 18 else "di sera"


def _alle(n, words=False):
    if n == 1:
        return "all'una" if words else "all'1"
    return f"alle {n}"


def time(h, m):
    h12, nh = h % 12 or 12, (h + 1) % 24
    out = [f"{_alle(h)}:{m:02d}"]
    if m == 0:
        out += [f"{_alle(h12, True)} {_per(h)}", _alle(h, True)]
        out += ["a mezzogiorno"] * (h == 12) + ["a mezzanotte"] * (h == 0)
    elif m == 30:
        out.append(f"{_alle(h12, True)} e mezza {_per(h)}")
    elif m == 15:
        out.append(f"{_alle(h12, True)} e un quarto {_per(h)}")
    elif m == 45:
        out.append(f"{_alle(nh % 12 or 12, True)} meno un quarto {_per(nh)}")
    else:
        out.append(f"{_alle(h12, True)} e {m} {_per(h)}")
    return out


DURS = [("30 minuti", 30), ("mezz'ora", 30), ("un'ora", 60), ("1 ora", 60), ("2 ore", 120), ("45 minuti", 45),
        ("90 minuti", 90), ("15 minuti", 15), ("un'ora e mezza", 90), ("3 ore", 180)]

T = {
    "set_timer": [
        "imposta un timer di {dur}", "timer di {dur}", "avvia un conto alla rovescia di {dur}",
        "avvisami tra {dur}", "conta {dur}", "avvia un timer di {dur}", "mettimi un timer di {dur}",
        "{dur} di timer", "fammi sapere tra {dur}", "crea un timer di {dur}", "cronometra {dur}",
        "metti {dur} sul timer",
    ],
    "set_alarm": [
        "metti una sveglia {time}", "svegliami {time}", "sveglia {time}", "imposta la sveglia {time}",
        "punta la sveglia {time}", "mi serve una sveglia {time}", "svegliami domani {time}",
        "crea una sveglia {time}", "programma una sveglia {time}", "voglio alzarmi {time} metti una sveglia",
        "metti una sveglia per domani {time}", "imposta un allarme {time}",
    ],
    "get_time": [
        "che ore sono", "dimmi l'ora", "che ora è", "mi dici l'ora", "che giorno è oggi", "quanti ne abbiamo oggi",
        "qual è la data di oggi", "sai che ore sono", "ora attuale", "che ore sono adesso",
        "dimmi che giorno è", "in che giorno siamo",
    ],
    "read_agenda": [
        "cosa ho {day}", "cosa c'è nel mio calendario {day}", "ho qualcosa {day}", "che eventi ho {day}",
        "che programmi ho {day}", "sono impegnato {day}", "guarda il mio calendario {day}",
        "che riunioni ho {day}", "ho qualche appuntamento {day}", "com'è la mia agenda {day}",
        "dimmi i miei eventi {day}", "c'è qualcosa in calendario {day}",
    ],
    "create_event": [
        "aggiungi {title} al calendario {day} {time}", "crea un evento {title} {day} {time}",
        "segna {title} {day} {time}", "metti {title} in calendario {day} {time}", "pianifica {title} {day} {time}",
        "nuovo evento {title} {day} {time}", "{day} {time} ho {title} segnalo in calendario",
        "programma {title} {day} {time}", "aggiungi un evento {day} {time} che si chiama {title}",
        "crea un appuntamento {title} {day} {time}", "aggiungi {title} {day} {time} per {dur}",
        "crea un evento {title} {day} {time} di {dur}", "pianifica {title} {day} {time} con una durata di {dur}",
        "segna {title} {day} {time} che dura {dur}", "nuovo evento di {dur} {title} {day} {time}",
    ],
    "play_music": [
        "metti {q}", "riproduci {q}", "metti musica di {q}", "voglio ascoltare {q}", "mettimi {q}",
        "metti un po' di {q}", "ascoltare {q}", "metti la canzone {q}", "voglio sentire {q}", "suona {q}",
        "fammi ascoltare {q}", "ho voglia di ascoltare {q}",
    ],
    "pause_music": [
        "pausa", "metti in pausa la musica", "ferma la musica", "ferma", "interrompi la musica",
        "metti in pausa la canzone", "ferma la canzone", "fermalo", "togli la musica",
        "interrompi la riproduzione", "metti in pausa", "ferma un attimo la musica",
    ],
    "resume_music": [
        "continua", "riprendi", "riprendi la musica", "continua con la musica", "riprendi la riproduzione",
        "rimetti la musica", "premi play", "fai ripartire la musica", "continua a suonare",
        "continua con la canzone", "togli la pausa", "riprendi la canzone",
    ],
    "next_track": [
        "prossima canzone", "prossima", "salta la canzone", "salta questa canzone", "metti la prossima",
        "saltala", "un'altra canzone", "cambia canzone", "passa alla prossima", "questa non mi piace saltala",
        "brano successivo", "avanti",
    ],
    "previous_track": [
        "canzone precedente", "precedente", "torna alla precedente", "metti la precedente", "quella di prima",
        "torna indietro di una canzone", "brano precedente", "rimetti la canzone di prima",
        "vai indietro di una canzone", "torna alla canzone precedente", "ancora la precedente",
        "risuona quella di prima",
    ],
    "now_playing": [
        "che canzone è questa", "cosa sta suonando", "cosa c'è in riproduzione", "chi canta questa",
        "cosa sto ascoltando", "come si chiama questa canzone", "di chi è questa canzone",
        "quale canzone sta suonando", "dimmi cosa sta suonando", "che gruppo è questo",
        "il nome di questa canzone", "che brano è questo",
    ],
    "set_volume": [
        "metti il volume a {pct}", "volume a {pct}", "volume al {pct} per cento", "alza il volume a {pct}",
        "regola il volume al {pct} per cento", "imposta il volume su {pct}", "volume {pct}",
        "lascia il volume a {pct}", "voglio il volume al {pct} per cento", "cambia il volume a {pct}",
        "abbassa il volume a {pct}", "metti l'audio al {pct} per cento",
    ],
    "open_app": [
        "apri {app}", "aprire {app}", "avvia {app}", "vai su {app}", "apri l'applicazione {app}", "lancia {app}",
        "voglio aprire {app}", "aprimi {app}", "apri l'app {app}", "mostrami {app}",
        "avvia l'app {app}",
    ],
    "battery_status": [
        "quanta batteria ho", "livello della batteria", "quanta batteria mi resta", "com'è la batteria",
        "percentuale della batteria", "ho batteria", "il telefono è carico", "controlla la batteria",
        "stato della batteria", "devo caricare il telefono", "quanta carica rimane", "dimmi la batteria",
    ],
    "lookup_contact": [
        "qual è il numero di {name}", "cerca il telefono di {name}", "cerca {name} nei miei contatti",
        "dimmi il numero di {name}", "ho il numero di {name}", "numero di {name}", "dammi il telefono di {name}",
        "trova {name} nei contatti", "che numero ha {name}", "trova il contatto di {name}",
        "mi serve il numero di {name}", "mostrami il contatto di {name}",
    ],
    "append_note": [
        "aggiungi {text} alla mia nota {note}", "segna {text} nella nota {note}",
        "scrivi {text} nella mia nota {note}", "annota {text} in {note}", "aggiungi {text} a {note}",
        "nella mia nota {note} aggiungi {text}", "salva {text} nella nota {note}",
        "metti {text} nella mia nota {note}", "inserisci {text} nella nota {note}",
        "aggiungi alla nota {note} {text}",
    ],
    "read_note": [
        "leggi la mia nota {note}", "leggimi la nota {note}", "cosa c'è nella mia nota {note}",
        "leggi la nota {note}", "cosa dice la mia nota {note}", "apri la mia nota {note} e leggila",
        "dimmi cosa c'è nella nota {note}", "leggimi {note}", "leggi ad alta voce la nota {note}",
        "cosa ho scritto in {note}",
    ],
    "answer_web": [
        "chi è {person}", "chi era {person}", "quando è nato {person}", "qual è la capitale di {country}",
        "quante persone vivono a {city}", "parlami di {person}", "dove si trova {city}",
        "che cos'è {thing}", "come funziona {thing}", "spiegami {thing}", "qual è la popolazione di {country}",
        "cerca {thing}", "che lingua si parla in {country}", "quanti anni ha {person}", "cosa ha fatto {person}",
        "cerca informazioni su {thing}", "quanto dista {city}", "{city} è più grande di {country}",
        "perché è famoso {person}",
    ],
}

_ON = ["accendi la torcia", "torcia", "metti la torcia", "attiva la torcia", "accendi la luce",
       "ho bisogno di luce", "accendi la pila", "fammi luce", "accendimi la torcia",
       "non vedo niente accendi la torcia"]
_OFF = ["spegni la torcia", "togli la torcia", "disattiva la torcia", "spegni la luce",
        "non mi serve più la torcia", "spegnimi la torcia", "torcia spenta", "spegni subito la torcia",
        "puoi spegnere la torcia", "spegni la pila"]
_UP = ["alza il volume", "più alto", "alzalo", "alza un po' il volume", "alza la musica",
       "non sento niente alza", "più volume", "aumenta il volume", "un po' più alto", "alza l'audio"]
_DOWN = ["abbassa il volume", "più basso", "abbassalo", "abbassa un po' il volume", "abbassa la musica",
         "è troppo alto", "meno volume", "diminuisci il volume", "un po' più basso", "abbassa l'audio"]

FIXED = {
    "set_flashlight": [(u, {"on": True}) for u in _ON] + [(u, {"on": False}) for u in _OFF],
    "change_volume": [(u, {"direction": "up"}) for u in _UP] + [(u, {"direction": "down"}) for u in _DOWN],
    "set_volume": [("silenzia il telefono", {"percent": 0}), ("metti il muto", {"percent": 0}),
                   ("volume al massimo", {"percent": 100}), ("metti il volume al massimo", {"percent": 100}),
                   ("alza il volume al massimo", {"percent": 100}), ("togli l'audio", {"percent": 0}),
                   ("volume a metà", {"percent": 50}), ("metti il volume a metà", {"percent": 50}),
                   ("metti il telefono in silenzioso", {"percent": 0}), ("tutto il volume", {"percent": 100})],
    "set_timer": [("imposta un timer di mezz'ora", {"amount": 30, "unit": "minutes"}),
                  ("timer di un'ora", {"amount": 1, "unit": "hours"}),
                  ("conto alla rovescia di un minuto", {"amount": 1, "unit": "minutes"}),
                  ("avvisami tra mezz'ora", {"amount": 30, "unit": "minutes"}),
                  ("imposta un timer di un quarto d'ora", {"amount": 15, "unit": "minutes"}),
                  ("timer di un'ora e mezza", {"amount": 90, "unit": "minutes"}),
                  ("mettimi un minuto di timer", {"amount": 1, "unit": "minutes"}),
                  ("avvisami tra un'ora", {"amount": 1, "unit": "hours"}),
                  ("avvia un timer di un'ora", {"amount": 1, "unit": "hours"}),
                  ("mezz'ora di timer", {"amount": 30, "unit": "minutes"})],
    "answer_web": [(u, {}) for u in [
        "come stai", "raccontami una barzelletta", "come ti chiami", "grazie", "cosa sai fare",
        "manda una mail a marco", "traduci ciao in francese", "quanti grammi ha un'oncia", "che notizie ci sono oggi", "chi ha vinto la partita ieri sera",
        "come si fanno i pancake", "fai una foto", "accendi il wifi", "attiva il bluetooth", 
        "quanto è alto l'everest", "qual è il senso della vita", "scrivi una poesia sul mare", "buongiorno",
        "in che anno è finita la seconda guerra mondiale",
        "quanti anni ha l'universo", "come si scrive coscienza", "ordina una pizza", "prenota un taxi", "quante calorie ha una mela", "cosa significa effimero",
        "canta una canzone", "ci sei", "lascia stare", "che film ci sono al cinema",
        "converti 10 miglia in chilometri", "come si fa il nodo alla cravatta", "perché il cielo è blu",
        "com'è il traffico", "come si scrive scienza",
        "chi ha inventato il telefono", "mi annoio",
    ]],
}

APPS = ["fotocamera", "calcolatrice", "impostazioni", "orologio", "calendario", "galleria", "messaggi",
        "telefono", "note", "file"]
MUSIC = ["musica rilassante", "la mia playlist dei preferiti", "qualcosa di allegro", "musica classica",
         "musica italiana", "le hit del momento", "musica per allenarsi", "lucio dalla", "mina",
         "un po' di rap"]
NAMES = ["marco", "maria", "luca rossi", "giulia", "dottoressa bianchi", "mamma", "papà", "chiara",
         "michele", "zia paola", "paolo conti", "sofia", "davide russo", "nonna", "matteo", "elena",
         "marta ferrari", "alessandro", "anna", "giuseppe"]
TITLES = ["dentista", "riunione di team", "pranzo con anna", "palestra", "visita medica",
          "chiamata con la banca", "cena con la mamma", "parrucchiere", "lezione di yoga",
          "revisione del progetto", "colloquio con gli insegnanti", "volo per lisbona", "compleanno di luca",
          "tagliando dell'auto", "caffè con marco", "lezione di piano", "colloquio di lavoro", "veterinario",
          "serata cinema", "spesa settimanale"]
NOTES = ["lista della spesa", "idee", "cose da fare", "spesa", "lavoro", "diario", "ricette",
         "libri da leggere", "viaggi", "appunti riunione", "regali", "progetti"]
NOTE_TEXT = ["latte", "comprare uova e pane", "chiamare l'elettricista", "prenotare i voli",
             "pagare l'affitto", "rinnovare il passaporto", "scrivere a laura", "due pomodori",
             "ritirare il pacco", "annaffiare le piante", "finire la relazione", "nuova idea di progetto"]
COUNTRIES = ["francia", "giappone", "brasile", "germania", "spagna", "portogallo", "messico", "argentina",
             "canada", "egitto", "australia", "india", "norvegia", "grecia", "perù", "marocco", "cina", "svezia",
             "cile", "turchia"]
THINGS = ["la fotosintesi", "un buco nero", "l'inflazione", "la blockchain", "la teoria della relatività",
          "un motore elettrico", "l'intelligenza artificiale", "l'effetto serra", "un vaccino", "la borsa",
          "il dna", "un terremoto", "l'energia solare", "il wifi", "un vulcano", "la democrazia", "il bitcoin",
          "un mutuo", "la gravità", "il colesterolo"]

# Added with the search tools.
T["search_music"] = ["cerca {q} su metrolist", "cerca canzoni di {q}", "cerca musica di {q}", "cercami {q} nell'app di musica", "cerca la canzone {q}", "trova canzoni di {q}", "mostrami canzoni di {q}", "cerca {q} nella mia musica", "cerca l'album {q}", "trovami musica di {q}", "fammi vedere le canzoni di {q}", "cerca in metrolist {q}"]
T["search_maps"] = ["cerca {p} sulla mappa", "cerca {p} su google maps", "mostrami {p} sulla mappa", "come arrivo verso {p}", "portami verso {p}", "naviga verso {p}", "percorso verso {p}", "cerca su maps {p}", "trova {p} sulla mappa", "mostra {p} su google maps", "indicazioni verso {p}", "voglio andare verso {p}", "guidami verso {p}"]
PLACES = ["la farmacia più vicina", "un ristorante italiano", "un distributore di benzina", "l'aeroporto", "casa", "il lavoro", "un supermercato qui vicino", "la stazione dei treni", "bar vicino a me", "villa borghese", "il colosseo", "un ospedale", "un bancomat", "il centro", "un parcheggio", "il panificio più vicino", "un hotel a milano", "la spiaggia", "una pizzeria", "la biblioteca", "via roma 12", "la stazione degli autobus", "un ristorante vegano", "il cinema", "una ferramenta"]

# Added for router v4: the MASSIVE eval sent many plain music and alarm requests to answer_web.
T["play_music"] += ['ehi metti {q}', 'puoi mettere {q}', 'mi metti {q}', "metti un po' di {q}", 'fai partire {q}', 'suona {q}', 'metti musica {q}', 'ho voglia di {q}', 'vorrei ascoltare {q}', 'dai metti {q}', 'metti {q} per favore', 'puoi riprodurre {q}', 'ho bisogno di ascoltare {q}', "metti l'album {q}", 'metti la playlist {q}', 'metti canzoni di {q}', 'fai partire la playlist {q}', 'per favore metti {q}', 'fammi sentire {q}', 'accendi {q}']
T["set_alarm"] += ['metti la sveglia {time}', 'metti la sveglia per domani {time}', 'devo alzarmi {time}', 'svegliami per favore {time}', 'puoi svegliarmi {time}', 'attiva una sveglia {time}', 'sveglia per domani {time}', 'voglio una sveglia {time}', 'imposta una sveglia {time}', 'ho bisogno di svegliarmi {time}', 'ehi metti una sveglia {time}', 'domani svegliami {time}']
MUSIC += ['musica anni ottanta', 'rock anni novanta', 'musica per dormire', 'musica per concentrarmi', 'musica italiana', 'musica chill', 'rap italiano', 'la radio', 'la mia playlist', 'musica tranquilla', "canzoni d'amore", 'hip hop', 'musica elettronica', "l'ultimo album dei måneskin", 'i miei brani preferiti', 'musica per cucinare', 'jazz soft', 'musica indie', 'le hit del momento', 'cantautori italiani']

# Added for router v5: calls, reminders, and requests that depend on the previous one.
T["call_contact"] = ['chiama {name}', 'telefona a {name}', 'fai una chiamata a {name}', 'voglio chiamare {name}', 'puoi chiamare {name}', 'componi il numero di {name}', 'chiama il cellulare di {name}', 'avvia una chiamata con {name}', 'chiama subito {name}', 'devo chiamare {name}', 'chiamare {name}', 'fai partire una chiamata a {name}']
T["set_reminder"] = ['ricordami di {text} {when}', '{when} ricordami di {text}', 'imposta un promemoria {when} per {text}', 'ricordami {when} di {text}', 'crea un promemoria per {text} {when}', 'non farmi dimenticare di {text} {when}', '{when} devo {text} ricordamelo', 'promemoria {when} {text}', 'aggiungi un promemoria per {text} {when}', 'puoi ricordarmi di {text} {when}', 'mi serve un promemoria per {text} {when}', 'avvisami {when} di {text}']
REMIND_TEXT = ['comprare il pane', 'chiamare la mamma', 'stendere il bucato', 'prendere la medicina', 'annaffiare le piante', 'pagare la luce', 'portare fuori la spazzatura', 'chiamare il dentista', 'prendere i bambini', 'mandare il report', 'spegnere il forno', 'comprare il latte', 'controllare la posta', 'fare stretching', 'bere acqua', 'portare fuori il cane', 'prenotare il tavolo', "chiamare l'idraulico", 'prenotare una visita dal medico', 'restituire il libro']
IN = ['tra {dur}', 'fra {dur}']
INCOMPLETE = {'set_alarm': ['metti una sveglia', 'svegliami', 'imposta la sveglia', 'crea una sveglia', 'mi serve una sveglia', 'voglio una sveglia'], 'set_timer': ['metti un timer', 'avvia un timer', 'mi serve un timer', 'crea un timer', 'voglio un timer'], 'call_contact': ['fai una chiamata', 'voglio chiamare', 'chiama qualcuno', 'devo fare una telefonata', 'avvia una chiamata', 'voglio telefonare'], 'set_reminder': ['ricordami di {text}', 'crea un promemoria per {text}', 'non farmi dimenticare di {text}', 'imposta un promemoria per {text}', 'devo {text} ricordamelo', 'aggiungi un promemoria per {text}']}
ANSWER = {'set_alarm': ['{time}', '{time} per favore', 'mettila {time}', 'allora {time}', 'ehm {time}'], 'set_timer': ['{dur}', 'di {dur}', '{dur} per favore', 'allora {dur}', 'ehm {dur}'], 'call_contact': ['{name}', 'chiama {name}', '{name} per favore', 'allora {name}', 'ehm {name}'], 'set_reminder': ['{when}', '{when} per favore', 'ricordamelo {when}', 'allora {when}', 'ehm {when}']}
FOLLOW = {'read_agenda': ['e {day}', 'e {day}?', 'e per {day}', 'invece {day}', 'e cosa ho {day}'], 'set_alarm': ["e un'altra {time}", "mettine un'altra {time}", "un'altra {time}", 'e una {time}', 'aggiungine una {time}'], 'set_timer': ['e un altro di {dur}', 'mettine un altro di {dur}', 'un altro di {dur}', 'e uno di {dur}', 'aggiungine uno di {dur}'], 'lookup_contact': ['e quello di {name}', 'e {name}?', 'e il numero di {name}', 'anche quello di {name}', 'e il telefono di {name}']}
CALL_IT = ['chiamalo', 'chiamala', 'chiama quel numero', 'dai chiama', 'fai la chiamata', 'chiama adesso', 'telefonagli', 'ok chiama', 'avvia la chiamata', 'componilo']

# Added with weather, messages, cancelling, do not disturb, sums and notifications.
for _t in ("get_weather", "send_message", "cancel_timer", "cancel_alarm", "read_notifications", "calculate"):
    assert _t not in T
T["get_weather"] = ["che tempo fa", "che tempo farà", "pioverà", "mi serve l'ombrello", "quanti gradi ci sono", "che temperatura c'è fuori", "fa freddo fuori", "dimmi il meteo", "previsioni del tempo", "il meteo", "che tempo farà {day}", "pioverà {day}", "che temperatura ci sarà {day}", "il meteo per {day}", "che tempo fa a {place}", "piove a {place}", "quanti gradi ci sono a {place}", "il meteo a {place}", "che tempo farà a {place} {day}", "pioverà a {place} {day}", "previsioni per {place}", "c'è il sole a {place}", "mi serve la giacca {day}"]
T["send_message"] = ["manda un messaggio a {name} che dice {text}", "scrivi a {name} che {text}", "di' a {name} per messaggio che {text}", "manda un whatsapp a {name} con scritto {text}", "messaggio per {name} {text}", "invia a {name} il messaggio {text}", "scrivi un messaggio a {name} che dice {text}", "manda un sms a {name} con scritto che {text}", "manda un messaggio a {name}", "scrivi a {name}", "invia un messaggio a {name}", "scrivi un messaggio a {name}", "manda un whatsapp a {name}", "manda un sms a {name}"]
T["cancel_timer"] = ["annulla il timer", "ferma il timer", "cancella il timer", "spegni il timer", "togli il timer", "elimina il timer", "annulla il conto alla rovescia", "ferma il conto alla rovescia", "annulla il mio timer", "non mi serve più il timer", "stoppa il timer", "disattiva il timer"]
T["cancel_alarm"] = ["annulla la sveglia", "cancella la sveglia", "disattiva la sveglia", "togli la sveglia", "spegni la sveglia", "elimina la sveglia", "annulla l'allarme", "disattiva l'allarme", "non mi serve più la sveglia", "togli la sveglia di domani", "rimuovi la sveglia", "cancella l'allarme"]
T["read_notifications"] = ["leggi le mie notifiche", "che notifiche ho", "ho dei messaggi", "leggi i miei messaggi", "ho nuovi messaggi", "cosa mi sono perso", "leggimi le notifiche", "chi mi ha scritto", "ci sono nuove notifiche", "controlla le mie notifiche", "leggimi i messaggi", "ho notifiche"]
T["calculate"] = ["quanto fa {a} più {b}", "quanto fa {a} per {b}", "{a} per {b}", "{a} più {b}", "{a} meno {b}", "quanto fa {a} diviso {b}", "quanto fa {a} moltiplicato {b}", "calcola {a} per {b}", "quanto è il {pct}% di {a}", "quanto è il {pct} per cento di {a}", "radice quadrata di {a}", "qual è la radice quadrata di {a}", "{a} diviso {b}", "quanto fa {a} meno {b}", "somma {a} e {b}", "moltiplica {a} per {b}", "dividi {a} per {b}"]
FIXED["set_do_not_disturb"] = [(u, {"on": True}) for u in ["attiva non disturbare", "modalità non disturbare", "metti non disturbare", "attiva la modalità non disturbare", "silenzia le notifiche", "non voglio essere disturbato", "accendi non disturbare", "metti il telefono in non disturbare", "imposta non disturbare", "blocca le notifiche"]] + \
    [(u, {"on": False}) for u in ["disattiva non disturbare", "togli non disturbare", "disattiva la modalità non disturbare", "spegni non disturbare", "esci da non disturbare", "riattiva le notifiche", "togli la modalità non disturbare", "basta non disturbare", "rimetti le notifiche", "termina non disturbare"]]
TOWNS = ["milano", "napoli", "torino", "firenze", "bologna", "venezia", "palermo", "genova", "bari", "verona"]
MESSAGE_TEXT = ["arrivo tardi", "sto arrivando", "chiamami quando puoi", "sono a casa", "ci vediamo stasera", "buon compleanno", "la cena è pronta", "ho dimenticato le chiavi", "compra il pane", "grazie di tutto", "sono in stazione", "ci vediamo domani", "ti chiamo dopo", "non dimenticare la riunione", "arrivo tra dieci minuti"]
INCOMPLETE["send_message"] = ["manda un messaggio a {name}", "scrivi a {name}", "invia un messaggio a {name}", "scrivi un messaggio a {name}", "manda un whatsapp a {name}", "manda un sms a {name}"]
ANSWER["send_message"] = ["{text}", "che {text}", "digli che {text}", "scrivi che {text}", "metti che {text}"]
FOLLOW["get_weather"] = ["e {day}", "e {day}?", "e a {place}", "e a {place}?", "e {day} a {place}"]
