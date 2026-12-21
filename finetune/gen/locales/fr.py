WRAP = ["{}", "{}", "{}", "s'il te plaît {}", "{} s'il te plaît", "dis {}", "ok {}", "nico {}"]
UNITS = {"seconds": ("seconde", "secondes"), "minutes": ("minute", "minutes"), "hours": ("heure", "heures")}
_WEEK = {"monday": "lundi", "tuesday": "mardi", "wednesday": "mercredi", "thursday": "jeudi",
         "friday": "vendredi", "saturday": "samedi", "sunday": "dimanche"}
DAYS = {"today": ["aujourd'hui"], "tomorrow": ["demain"]} | {
    k: [d, f"ce {d}", f"{d} prochain", f"{d} qui vient"] for k, d in _WEEK.items()}


def _per(h):
    return "du matin" if h < 12 else "de l'après-midi" if h < 18 else "du soir"


def _h(n):
    return f"{n} heure" if n == 1 else f"{n} heures"


def time(h, m):
    h12, nh = h % 12 or 12, (h + 1) % 24
    out = [f"à {h}h{m:02d}" if m else f"à {h}h", f"à {_h(h)} {m}" if m else f"à {_h(h)}"]
    if m == 0:
        out.append(f"à {_h(h12)} {_per(h)}")
        out += ["à midi"] * (h == 12) + ["à minuit"] * (h == 0)
    elif m == 30:
        out.append(f"à {_h(h12)} et demie {_per(h)}")
    elif m == 15:
        out.append(f"à {_h(h12)} et quart {_per(h)}")
    elif m == 45:
        out.append(f"à {_h(nh % 12 or 12)} moins le quart {_per(nh)}")
    else:
        out.append(f"à {_h(h12)} {m} {_per(h)}")
    return out


DURS = [("30 minutes", 30), ("une demi-heure", 30), ("une heure", 60), ("1 heure", 60), ("2 heures", 120),
        ("45 minutes", 45), ("90 minutes", 90), ("15 minutes", 15), ("une heure et demie", 90), ("3 heures", 180)]

T = {
    "set_timer": [
        "mets un minuteur de {dur}", "minuteur de {dur}", "lance un compte à rebours de {dur}",
        "préviens-moi dans {dur}", "compte {dur}", "démarre un minuteur de {dur}", "mets-moi un minuteur de {dur}",
        "{dur} de minuteur", "lance un minuteur de {dur}", "crée un minuteur de {dur}", "chronomètre {dur}",
        "mets {dur} sur le minuteur",
    ],
    "set_alarm": [
        "mets une alarme {time}", "réveille-moi {time}", "alarme {time}", "règle l'alarme {time}",
        "mets le réveil {time}", "j'ai besoin d'une alarme {time}", "réveille-moi demain {time}",
        "crée une alarme {time}", "programme une alarme {time}", "je veux me lever {time} mets une alarme",
        "mets une alarme pour demain {time}", "règle le réveil {time}",
    ],
    "get_time": [
        "quelle heure est-il", "donne-moi l'heure", "tu as l'heure", "il est quelle heure",
        "quel jour sommes-nous", "on est quel jour", "quelle est la date d'aujourd'hui",
        "tu sais quelle heure il est", "heure actuelle", "quelle heure il est maintenant",
        "dis-moi quel jour on est", "on est le combien",
    ],
    "read_agenda": [
        "qu'est-ce que j'ai {day}", "qu'y a-t-il dans mon agenda {day}", "j'ai quelque chose {day}",
        "quels événements j'ai {day}", "quels sont mes plans {day}", "je suis occupé {day}",
        "regarde mon agenda {day}", "quelles réunions j'ai {day}", "j'ai un rendez-vous {day}",
        "c'est quoi mon programme {day}", "dis-moi mes événements {day}", "il y a quelque chose au calendrier {day}",
    ],
    "create_event": [
        "ajoute {title} au calendrier {day} {time}", "crée un événement {title} {day} {time}",
        "note {title} {day} {time}", "mets {title} dans le calendrier {day} {time}",
        "planifie {title} {day} {time}", "nouvel événement {title} {day} {time}",
        "{day} {time} j'ai {title} ajoute-le au calendrier", "programme {title} {day} {time}",
        "ajoute un événement {day} {time} qui s'appelle {title}", "crée un rendez-vous {title} {day} {time}",
        "ajoute {title} {day} {time} pendant {dur}", "crée un événement {title} {day} {time} de {dur}",
        "planifie {title} {day} {time} pour une durée de {dur}", "note {title} {day} {time} qui dure {dur}",
        "nouvel événement de {dur} {title} {day} {time}",
    ],
    "play_music": [
        "mets {q}", "joue {q}", "mets de la musique de {q}", "je veux écouter {q}", "mets-moi {q}",
        "mets un peu de {q}", "écouter {q}", "mets la chanson {q}", "je veux entendre {q}", "lance {q}",
        "fais-moi écouter {q}", "j'ai envie d'écouter {q}",
    ],
    "pause_music": [
        "pause", "mets la musique en pause", "arrête la musique", "arrête", "stoppe la musique",
        "mets la chanson en pause", "arrête la chanson", "arrête ça", "coupe la musique", "arrête la lecture",
        "mets en pause", "arrête la musique un instant",
    ],
    "resume_music": [
        "continue", "reprends", "reprends la musique", "continue la musique", "reprends la lecture",
        "remets la musique", "appuie sur play", "relance la musique", "continue de jouer",
        "continue la chanson", "enlève la pause", "reprends la chanson",
    ],
    "next_track": [
        "chanson suivante", "suivante", "passe la chanson", "saute cette chanson", "mets la suivante",
        "passe-la", "une autre chanson", "change de chanson", "passe à la suivante",
        "je n'aime pas celle-ci passe", "morceau suivant", "suivant",
    ],
    "previous_track": [
        "chanson précédente", "précédente", "reviens à la précédente", "mets la précédente", "celle d'avant",
        "reviens d'une chanson", "morceau précédent", "remets la chanson d'avant", "recule d'une chanson",
        "retourne à la chanson précédente", "encore la précédente", "rejoue celle d'avant",
    ],
    "now_playing": [
        "c'est quoi cette chanson", "qu'est-ce qui passe", "qu'est-ce qu'on écoute", "qui chante ça",
        "qu'est-ce que j'écoute", "comment s'appelle cette chanson", "c'est de qui cette chanson",
        "quelle chanson passe", "dis-moi ce qui passe", "c'est quel groupe", "le nom de cette chanson",
        "quel est ce morceau",
    ],
    "set_volume": [
        "mets le volume à {pct}", "volume à {pct}", "volume à {pct} pour cent", "monte le volume à {pct}",
        "règle le volume à {pct} pour cent", "mets le volume sur {pct}", "volume {pct}",
        "laisse le volume à {pct}", "je veux le volume à {pct} pour cent", "change le volume à {pct}",
        "baisse le volume à {pct}", "mets le son à {pct} pour cent",
    ],
    "open_app": [
        "ouvre {app}", "ouvrir {app}", "lance {app}", "va sur {app}", "ouvre l'application {app}",
        "démarre {app}", "je veux ouvrir {app}", "ouvre-moi {app}", "ouvre l'appli {app}",
        "affiche {app}", "lance l'application {app}",
    ],
    "battery_status": [
        "combien de batterie j'ai", "niveau de batterie", "combien de batterie il me reste",
        "comment va la batterie", "pourcentage de batterie", "j'ai de la batterie",
        "le téléphone est chargé", "regarde la batterie", "état de la batterie",
        "je dois charger mon téléphone", "combien de charge il reste", "dis-moi la batterie",
    ],
    "lookup_contact": [
        "quel est le numéro de {name}", "cherche le téléphone de {name}", "cherche {name} dans mes contacts",
        "dis-moi le numéro de {name}", "j'ai le numéro de {name}", "numéro de {name}",
        "donne-moi le téléphone de {name}", "trouve {name} dans les contacts", "c'est quoi le numéro de {name}",
        "trouve le contact de {name}", "j'ai besoin du numéro de {name}", "montre-moi le contact de {name}",
    ],
    "append_note": [
        "ajoute {text} à ma note {note}", "note {text} dans la note {note}", "écris {text} dans ma note {note}",
        "inscris {text} dans {note}", "ajoute {text} à {note}", "dans ma note {note} ajoute {text}",
        "enregistre {text} dans la note {note}", "mets {text} dans ma note {note}",
        "rajoute {text} à la note {note}", "ajoute à la note {note} {text}",
    ],
    "read_note": [
        "lis ma note {note}", "lis-moi la note {note}", "qu'est-ce qu'il y a dans ma note {note}",
        "lis la note {note}", "que dit ma note {note}", "ouvre ma note {note} et lis-la",
        "dis-moi ce qu'il y a dans la note {note}", "lis-moi {note}", "lis à voix haute la note {note}",
        "qu'est-ce que j'ai noté dans {note}",
    ],
    "answer_web": [
        "qui est {person}", "qui était {person}", "quand est né {person}", "quelle est la capitale de {country}",
        "combien de personnes vivent à {city}", "parle-moi de {person}",
        "où se trouve {city}", "qu'est-ce que {thing}", "comment fonctionne {thing}", "explique-moi {thing}",
        "quelle est la population de {country}", "cherche {thing}", "quelle langue parle-t-on en {country}",
        "quel âge a {person}", "qu'a fait {person}", "cherche des informations sur {thing}",
        "à quelle distance est {city}", "est-ce que {city} est plus grand que {country}",
        "pourquoi {person} est célèbre",
    ],
}

_ON = ["allume la lampe torche", "lampe torche", "mets la lampe torche", "active la lampe torche",
       "allume la lumière", "j'ai besoin de lumière", "allume la torche", "donne-moi de la lumière",
       "allume-moi la lampe", "je ne vois rien allume la lampe torche"]
_OFF = ["éteins la lampe torche", "enlève la lampe torche", "désactive la lampe torche", "éteins la lumière",
        "je n'ai plus besoin de la lampe", "éteins-moi la lampe", "éteins la torche", "coupe la lampe torche",
        "tu peux éteindre la lampe torche", "lampe torche éteinte"]
_UP = ["monte le volume", "plus fort", "monte le son", "monte un peu le volume", "monte la musique",
       "je n'entends rien monte le son", "plus de volume", "augmente le volume", "un peu plus fort",
       "augmente le son"]
_DOWN = ["baisse le volume", "moins fort", "baisse le son", "baisse un peu le volume", "baisse la musique",
         "c'est trop fort", "moins de volume", "diminue le volume", "un peu moins fort", "diminue le son"]

FIXED = {
    "set_flashlight": [(u, {"on": True}) for u in _ON] + [(u, {"on": False}) for u in _OFF],
    "change_volume": [(u, {"direction": "up"}) for u in _UP] + [(u, {"direction": "down"}) for u in _DOWN],
    "set_volume": [("mets le téléphone en silencieux", {"percent": 0}), ("coupe le son", {"percent": 0}),
                   ("volume au maximum", {"percent": 100}), ("mets le volume à fond", {"percent": 100}),
                   ("monte le volume au maximum", {"percent": 100}), ("enlève le son", {"percent": 0}),
                   ("volume à la moitié", {"percent": 50}), ("mets le volume à moitié", {"percent": 50}),
                   ("passe en mode silencieux", {"percent": 0}), ("tout le volume", {"percent": 100})],
    "set_timer": [("mets un minuteur d'une demi-heure", {"amount": 30, "unit": "minutes"}),
                  ("minuteur d'une heure", {"amount": 1, "unit": "hours"}),
                  ("compte à rebours d'une minute", {"amount": 1, "unit": "minutes"}),
                  ("préviens-moi dans une demi-heure", {"amount": 30, "unit": "minutes"}),
                  ("mets un minuteur d'un quart d'heure", {"amount": 15, "unit": "minutes"}),
                  ("minuteur d'une heure et demie", {"amount": 90, "unit": "minutes"}),
                  ("mets-moi une minute de minuteur", {"amount": 1, "unit": "minutes"}),
                  ("préviens-moi dans une heure", {"amount": 1, "unit": "hours"}),
                  ("lance un minuteur d'une heure", {"amount": 1, "unit": "hours"}),
                  ("une demi-heure de minuteur", {"amount": 30, "unit": "minutes"})],
    "answer_web": [(u, {}) for u in [
        "comment ça va", "raconte-moi une blague", "comment tu t'appelles", "merci", "que sais-tu faire",
        "envoie un mail à julien", "traduis bonjour en espagnol", "combien de grammes dans une once",
        "quelles sont les nouvelles aujourd'hui",
        "qui a gagné le match hier soir", "comment faire des crêpes", "prends une photo", "active le wifi",
        "active le bluetooth", "quelle est la hauteur de l'everest",
        "quel est le sens de la vie", "écris un poème sur la mer", "bonjour", "en quelle année s'est terminée la seconde guerre mondiale", "quel âge a l'univers",
        "comment s'écrit accueil", "commande une pizza",
        "réserve un taxi", "combien de calories dans une pomme", "que veut dire éphémère",
        "chante une chanson", "tu es là", "laisse tomber", "quels films passent au cinéma",
        "convertis 10 miles en kilomètres", "comment faire un nœud de cravate", "pourquoi le ciel est bleu",
        "comment est la circulation", "comment s'écrit rythme",
        "qui a inventé le téléphone", "je m'ennuie",
    ]],
}

APPS = ["appareil photo", "calculatrice", "paramètres", "horloge", "calendrier", "galerie", "messages",
        "téléphone", "notes", "fichiers"]
MUSIC = ["de la musique relaxante", "ma playlist de favoris", "quelque chose d'entraînant",
         "de la musique classique", "de la chanson française", "les tubes du moment",
         "de la musique pour le sport", "jacques brel", "zaz", "un peu de rap"]
NAMES = ["julien", "marie", "pierre dupont", "camille", "docteur martin", "maman", "papa", "chloé",
         "nicolas", "tante sylvie", "paul lefebvre", "léa", "thomas bernard", "mamie", "hugo", "élodie",
         "claire moreau", "antoine", "anne", "louis"]
TITLES = ["dentiste", "réunion d'équipe", "déjeuner avec anne", "salle de sport", "rendez-vous chez le médecin",
          "appel avec la banque", "dîner avec maman", "coiffeur", "cours de yoga", "revue du projet",
          "réunion parents profs", "vol pour lisbonne", "anniversaire de pierre", "révision de la voiture",
          "café avec julien", "cours de piano", "entretien d'embauche", "vétérinaire", "soirée cinéma",
          "courses de la semaine"]
NOTES = ["liste de courses", "idées", "tâches", "courses", "travail", "journal", "recettes", "livres à lire",
         "voyages", "notes de réunion", "cadeaux", "projets"]
NOTE_TEXT = ["du lait", "acheter des œufs et du pain", "appeler l'électricien", "réserver les vols",
             "payer le loyer", "renouveler le passeport", "écrire à laura", "deux tomates",
             "récupérer le colis", "arroser les plantes", "finir le rapport", "nouvelle idée de projet"]
COUNTRIES = ["france", "japon", "brésil", "allemagne", "italie", "portugal", "mexique", "argentine", "canada",
             "égypte", "australie", "inde", "norvège", "grèce", "pérou", "maroc", "chine", "suède", "chili",
             "turquie"]
THINGS = ["la photosynthèse", "un trou noir", "l'inflation", "la blockchain", "la théorie de la relativité",
          "un moteur électrique", "l'intelligence artificielle", "l'effet de serre", "un vaccin", "la bourse",
          "l'adn", "un tremblement de terre", "l'énergie solaire", "le wifi", "un volcan", "la démocratie",
          "le bitcoin", "un prêt immobilier", "la gravité", "le cholestérol"]

# Added with the search tools.
T["search_music"] = ["cherche {q} dans metrolist", "cherche des chansons de {q}", "cherche de la musique de {q}", "recherche {q} dans l'appli de musique", "cherche la chanson {q}", "trouve des chansons de {q}", "montre-moi des chansons de {q}", "recherche {q} dans ma musique", "cherche l'album {q}", "trouve-moi de la musique de {q}", "affiche les titres de {q}", "recherche dans metrolist {q}"]
T["search_maps"] = ["cherche {p} sur la carte", "cherche {p} dans google maps", "montre-moi {p} sur la carte", "comment aller vers {p}", "emmène-moi vers {p}", "navigue vers {p}", "itinéraire vers {p}", "recherche dans maps {p}", "trouve {p} sur la carte", "affiche {p} dans google maps", "le chemin vers {p}", "je veux aller vers {p}", "guide-moi vers {p}"]
PLACES = ["la pharmacie la plus proche", "un restaurant italien", "une station-service", "l'aéroport", "la maison", "le travail", "un supermarché à proximité", "la gare", "des cafés près de moi", "le jardin du luxembourg", "la tour eiffel", "un hôpital", "un distributeur", "le centre-ville", "un parking", "la boulangerie la plus proche", "un hôtel à lyon", "la plage", "une pizzeria", "la bibliothèque", "12 rue de rivoli", "la gare routière", "un restaurant végétalien", "le cinéma", "une quincaillerie"]

# Added for router v4: the MASSIVE eval sent many plain music and alarm requests to answer_web.
T["play_music"] += ['dis mets {q}', 'tu peux mettre {q}', 'tu me mets {q}', 'mets un peu de {q}', 'lance {q}', 'lance un peu de {q}', 'mets de la musique {q}', "j'ai envie d'écouter {q}", 'je voudrais écouter {q}', 'allez mets {q}', "mets {q} s'il te plaît", 'tu peux jouer {q}', "j'ai besoin d'écouter {q}", "mets l'album {q}", 'mets la playlist {q}', 'joue des chansons de {q}', 'lance la playlist {q}', "s'il te plaît mets {q}", 'fais-moi écouter {q}', 'envoie {q}']
T["set_alarm"] += ['mets le réveil {time}', 'mets le réveil pour demain {time}', 'je dois me lever {time}', "réveille-moi s'il te plaît {time}", 'tu peux me réveiller {time}', 'active une alarme {time}', 'alarme pour demain {time}', 'je veux une alarme {time}', 'règle une alarme {time}', "j'ai besoin de me réveiller {time}", 'dis mets une alarme {time}', 'demain réveille-moi {time}']
MUSIC += ['de la musique des années quatre-vingt', 'du rock des années quatre-vingt-dix', 'de la musique pour dormir', 'de la musique pour me concentrer', 'de la variété française', 'de la musique chill', 'du rap français', 'la radio', 'ma playlist', 'de la musique calme', "des chansons d'amour", 'du hip hop', 'de la musique électronique', 'le dernier album de stromae', 'mes titres likés', 'de la musique pour cuisiner', 'du jazz doux', 'de la musique indé', 'les tubes du moment', 'de la chanson française']

# Added for router v5: calls, reminders, and requests that depend on the previous one.
T["call_contact"] = ['appelle {name}', 'téléphone à {name}', 'passe un coup de fil à {name}', 'je veux appeler {name}', 'tu peux appeler {name}', 'compose le numéro de {name}', 'appelle le portable de {name}', 'lance un appel à {name}', 'appelle {name} maintenant', 'passe un appel à {name}', "j'ai besoin d'appeler {name}", 'appeler {name}']
T["set_reminder"] = ["rappelle-moi qu'il faut {text} {when}", "{when} rappelle-moi qu'il faut {text}", 'mets un rappel {when} pour {text}', 'fais-moi penser à {text} {when}', '{when} fais-moi penser à {text}', 'crée un rappel pour {text} {when}', "n'oublie pas de me rappeler qu'il faut {text} {when}", 'je dois {text} {when} rappelle-le-moi', 'rappel {when} {text}', 'programme un rappel {when} pour {text}', 'tu peux me faire penser à {text} {when}', 'ajoute un rappel pour {text} {when}']
REMIND_TEXT = ['acheter du pain', 'appeler maman', 'sortir le linge de la machine', 'prendre mon médicament', 'arroser les plantes', "payer l'électricité", 'sortir les poubelles', 'appeler le dentiste', 'récupérer les enfants', 'envoyer le rapport', 'éteindre le four', 'acheter du lait', 'vérifier mes mails', 'faire des étirements', "boire de l'eau", 'sortir le chien', 'réserver la table', 'appeler le plombier', 'prendre rendez-vous chez le médecin', 'rendre le livre']
IN = ['dans {dur}']
INCOMPLETE = {'set_alarm': ['mets une alarme', 'réveille-moi', 'mets le réveil', 'crée une alarme', "j'ai besoin d'une alarme", 'je veux une alarme'], 'set_timer': ['mets un minuteur', 'lance un minuteur', "j'ai besoin d'un minuteur", 'crée un minuteur', 'je veux un minuteur'], 'call_contact': ['passe un appel', 'je veux appeler', "appelle quelqu'un", "j'ai besoin de passer un appel", 'lance un appel', 'je voudrais téléphoner'], 'set_reminder': ['fais-moi penser à {text}', 'crée un rappel pour {text}', 'mets un rappel pour {text}', "rappelle-moi qu'il faut {text}", 'je dois {text} rappelle-le-moi', 'programme un rappel pour {text}']}
ANSWER = {'set_alarm': ['{time}', "{time} s'il te plaît", 'mets-la {time}', 'alors {time}', 'plutôt {time}'], 'set_timer': ['{dur}', 'de {dur}', "{dur} s'il te plaît", 'alors {dur}', 'mets {dur}'], 'call_contact': ['{name}', 'appelle {name}', "{name} s'il te plaît", 'alors {name}', 'euh {name}'], 'set_reminder': ['{when}', "{when} s'il te plaît", 'rappelle-le-moi {when}', 'alors {when}', 'euh {when}']}
FOLLOW = {'read_agenda': ['et {day}', 'et {day} ?', 'et pour {day}', 'et {day} alors', "et qu'est-ce que j'ai {day}"], 'set_alarm': ['et une autre {time}', 'mets-en une autre {time}', 'une de plus {time}', 'encore une {time}', 'ajoute-en une {time}'], 'set_timer': ['et un autre de {dur}', 'mets-en un autre de {dur}', 'un de plus de {dur}', 'encore un de {dur}', 'ajoute-en un de {dur}'], 'lookup_contact': ['et celui de {name}', 'et {name} ?', 'et le numéro de {name}', 'aussi celui de {name}', 'et le téléphone de {name}']}
CALL_IT = ['appelle-le', 'appelle-la', 'appelle ce numéro', 'vas-y appelle', "lance l'appel", 'appelle maintenant', 'téléphone-lui', 'ok appelle', "passe l'appel", 'compose-le']

# Added with weather, messages, cancelling, do not disturb, sums and notifications.
for _t in ("get_weather", "send_message", "cancel_timer", "cancel_alarm", "read_notifications", "calculate"):
    assert _t not in T
T["get_weather"] = ["quel temps fait-il", "il fait quel temps", "est-ce qu'il va pleuvoir", "j'ai besoin d'un parapluie", "il fait combien dehors", "quelle température fait-il", "il fait froid dehors", "donne-moi la météo", "la météo", "quelles sont les prévisions", "quel temps fera-t-il {day}", "il va pleuvoir {day}", "quelle température fera-t-il {day}", "la météo pour {day}", "quel temps fait-il à {place}", "il pleut à {place}", "il fait combien à {place}", "la météo à {place}", "quel temps fera-t-il à {place} {day}", "va-t-il pleuvoir à {place} {day}", "les prévisions pour {place}", "il fait beau à {place}", "j'ai besoin d'une veste {day}"]
T["send_message"] = ["envoie un message à {name} pour dire que {text}", "écris à {name} que {text}", "dis à {name} par message que {text}", "envoie un whatsapp à {name} pour dire {text}", "message pour {name} {text}", "envoie à {name} le message {text}", "écris un message à {name} qui dit {text}", "envoie un sms à {name} pour dire que {text}", "envoie un message à {name}", "écris à {name}", "envoie un sms à {name}", "écris un message à {name}", "envoie un whatsapp à {name}", "fais un message à {name}"]
T["cancel_timer"] = ["annule le minuteur", "arrête le minuteur", "supprime le minuteur", "éteins le minuteur", "enlève le minuteur", "stoppe le minuteur", "annule le compte à rebours", "arrête le compte à rebours", "annule mon minuteur", "je n'ai plus besoin du minuteur", "coupe le minuteur", "désactive le minuteur"]
T["cancel_alarm"] = ["annule mon alarme", "supprime l'alarme", "désactive l'alarme", "enlève l'alarme", "annule l'alarme", "éteins l'alarme", "annule le réveil", "désactive le réveil", "je n'ai plus besoin de l'alarme", "coupe l'alarme", "supprime l'alarme de demain", "retire mon alarme"]
T["read_notifications"] = ["lis mes notifications", "quelles notifications j'ai", "j'ai des messages", "lis mes messages", "j'ai un nouveau message", "qu'est-ce que j'ai raté", "lis-moi les notifications", "qui m'a écrit", "il y a des nouvelles notifications", "regarde mes notifications", "lis-moi mes messages", "est-ce que j'ai des notifications"]
T["calculate"] = ["combien font {a} plus {b}", "combien font {a} fois {b}", "{a} fois {b}", "{a} plus {b}", "{a} moins {b}", "combien font {a} divisé par {b}", "ça fait combien {a} fois {b}", "calcule {a} fois {b}", "combien font {pct}% de {a}", "combien font {pct} pour cent de {a}", "racine carrée de {a}", "quelle est la racine carrée de {a}", "{a} divisé par {b}", "combien font {a} moins {b}", "additionne {a} et {b}", "multiplie {a} par {b}", "divise {a} par {b}"]
FIXED["set_do_not_disturb"] = [(u, {"on": True}) for u in ["active ne pas déranger", "mode ne pas déranger", "mets le mode ne pas déranger", "active le mode ne pas déranger", "coupe les notifications", "je ne veux pas être dérangé", "mets ne pas déranger", "allume ne pas déranger", "passe en ne pas déranger", "mets le téléphone en ne pas déranger"]] + \
    [(u, {"on": False}) for u in ["désactive ne pas déranger", "enlève le mode ne pas déranger", "désactive le mode ne pas déranger", "coupe ne pas déranger", "quitte le mode ne pas déranger", "réactive les notifications", "enlève ne pas déranger", "arrête ne pas déranger", "remets les notifications", "sors du mode ne pas déranger"]]
TOWNS = ["lyon", "marseille", "nice", "bordeaux", "lille", "toulouse", "nantes", "strasbourg", "genève", "bruxelles"]
MESSAGE_TEXT = ["je suis en retard", "je suis en route", "rappelle-moi quand tu peux", "je suis à la maison", "à ce soir", "joyeux anniversaire", "le dîner est prêt", "j'ai oublié les clés", "achète du pain", "merci pour tout", "je suis à la gare", "on se voit demain", "je t'appelle plus tard", "n'oublie pas la réunion", "j'arrive dans dix minutes"]
INCOMPLETE["send_message"] = ["envoie un message à {name}", "écris à {name}", "envoie un sms à {name}", "écris un message à {name}", "envoie un whatsapp à {name}", "fais un message à {name}"]
ANSWER["send_message"] = ["{text}", "que {text}", "dis-lui que {text}", "écris que {text}", "mets que {text}"]
FOLLOW["get_weather"] = ["et {day}", "et {day} ?", "et à {place}", "et à {place} ?", "et {day} à {place}"]
