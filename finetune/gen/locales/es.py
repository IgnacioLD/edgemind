WRAP = ["{}", "{}", "{}", "por favor {}", "{} por favor", "oye {}", "vale {}", "nico {}"]
UNITS = {"seconds": ("segundo", "segundos"), "minutes": ("minuto", "minutos"), "hours": ("hora", "horas")}
_WEEK = {"monday": "lunes", "tuesday": "martes", "wednesday": "miércoles", "thursday": "jueves",
         "friday": "viernes", "saturday": "sábado", "sunday": "domingo"}
DAYS = {"today": ["hoy"], "tomorrow": ["mañana"]} | {
    k: [f"el {d}", f"este {d}", f"el próximo {d}", f"el {d} que viene"] for k, d in _WEEK.items()}


def _per(h):
    return "de la mañana" if h < 12 else "del mediodía" if h == 12 else "de la tarde" if h < 20 else "de la noche"


def _art(n):
    return "a la" if n == 1 else "a las"


def time(h, m):
    h12, nh = h % 12 or 12, (h + 1) % 24
    out = [f"{_art(h)} {h}:{m:02d}"]
    if m == 0:
        out += [f"{_art(h12)} {h12} {_per(h)}", f"{_art(h)} {h}"]
        out += ["a mediodía"] * (h == 12) + ["a medianoche"] * (h == 0)
    elif m == 30:
        out.append(f"{_art(h12)} {h12} y media {_per(h)}")
    elif m == 15:
        out.append(f"{_art(h12)} {h12} y cuarto {_per(h)}")
    elif m == 45:
        out.append(f"{_art(nh % 12 or 12)} {nh % 12 or 12} menos cuarto {_per(nh)}")
    else:
        out.append(f"{_art(h12)} {h12} y {m} {_per(h)}")
    return out


DURS = [("30 minutos", 30), ("media hora", 30), ("una hora", 60), ("1 hora", 60), ("2 horas", 120),
        ("45 minutos", 45), ("90 minutos", 90), ("15 minutos", 15), ("hora y media", 90), ("3 horas", 180)]

T = {
    "set_timer": [
        "pon un temporizador de {dur}", "temporizador de {dur}", "pon una cuenta atrás de {dur}", "avísame en {dur}",
        "cuenta {dur}", "inicia un temporizador de {dur}", "ponme un temporizador de {dur}", "{dur} de temporizador",
        "avísame dentro de {dur}", "crea un temporizador de {dur}", "cronometra {dur}", "pon {dur} en el temporizador",
    ],
    "set_alarm": [
        "pon una alarma {time}", "despiértame {time}", "alarma {time}", "ponme la alarma {time}",
        "pon el despertador {time}", "necesito una alarma {time}", "despiértame mañana {time}",
        "crea una alarma {time}", "programa una alarma {time}", "quiero levantarme {time} ponme una alarma",
        "ponme una alarma para mañana {time}", "levántame {time}",
    ],
    "get_time": [
        "qué hora es", "dime la hora", "qué hora tienes", "me dices la hora", "qué día es hoy", "a qué día estamos",
        "qué fecha es hoy", "sabes qué hora es", "hora actual", "qué hora es ahora", "dime qué día es",
        "en qué fecha estamos",
    ],
    "read_agenda": [
        "qué tengo {day}", "qué hay en mi calendario {day}", "tengo algo {day}", "qué eventos tengo {day}",
        "qué planes tengo {day}", "estoy ocupado {day}", "mira mi calendario {day}", "qué reuniones tengo {day}",
        "tengo alguna cita {day}", "cómo tengo la agenda {day}", "dime mis eventos {day}",
        "hay algo en el calendario {day}",
    ],
    "create_event": [
        "añade {title} al calendario {day} {time}", "crea un evento {title} {day} {time}",
        "apunta {title} {day} {time}", "pon {title} en el calendario {day} {time}", "agenda {title} {day} {time}",
        "nuevo evento {title} {day} {time}", "{day} {time} tengo {title} apúntalo en el calendario",
        "programa {title} {day} {time}", "añade un evento {day} {time} que se llame {title}",
        "crea una cita {title} {day} {time}", "añade {title} {day} {time} durante {dur}",
        "crea un evento {title} {day} {time} de {dur}", "agenda {title} {day} {time} con una duración de {dur}",
        "apunta {title} {day} {time} que dura {dur}", "nuevo evento de {dur} {title} {day} {time}",
    ],
    "play_music": [
        "pon {q}", "reproduce {q}", "pon música de {q}", "quiero escuchar {q}", "ponme {q}", "pon algo de {q}",
        "escuchar {q}", "pon la canción {q}", "quiero oír {q}", "toca {q}", "ponme algo de {q}",
        "me apetece escuchar {q}",
    ],
    "pause_music": [
        "pausa", "pausa la música", "para la música", "para", "detén la música", "pausa la canción",
        "para la canción", "páralo", "quita la música", "detén la reproducción", "pausa eso",
        "para un momento la música",
    ],
    "resume_music": [
        "continúa", "sigue", "reanuda la música", "sigue con la música", "continúa la reproducción",
        "vuelve a poner la música", "dale al play", "reanuda", "sigue reproduciendo", "continúa con la canción",
        "quita la pausa", "sigue con la canción",
    ],
    "next_track": [
        "siguiente canción", "siguiente", "pasa de canción", "salta esta canción", "pon la siguiente", "sáltala",
        "otra canción", "cambia de canción", "pasa a la siguiente", "no me gusta esta pásala", "siguiente tema",
        "salta",
    ],
    "previous_track": [
        "canción anterior", "anterior", "vuelve a la anterior", "pon la anterior", "la de antes",
        "vuelve atrás una canción", "tema anterior", "pon la canción de antes", "retrocede una canción",
        "vuelve a la canción anterior", "la anterior otra vez", "pon otra vez la de antes",
    ],
    "now_playing": [
        "qué canción es esta", "qué está sonando", "qué suena", "quién canta esto", "qué estoy escuchando",
        "cómo se llama esta canción", "de quién es esta canción", "qué canción suena", "dime qué está sonando",
        "qué grupo es este", "nombre de esta canción", "qué tema es este",
    ],
    "set_volume": [
        "pon el volumen al {pct}", "volumen al {pct}", "volumen al {pct} por ciento", "sube el volumen al {pct}",
        "ajusta el volumen al {pct} por ciento", "pon el volumen en {pct}", "volumen {pct}",
        "deja el volumen al {pct}", "quiero el volumen al {pct} por ciento", "cambia el volumen a {pct}",
        "baja el volumen al {pct}", "pon el sonido al {pct} por ciento",
    ],
    "open_app": [
        "abre {app}", "abrir {app}", "lanza {app}", "entra en {app}", "abre la aplicación {app}", "inicia {app}",
        "quiero abrir {app}", "ábreme {app}", "abre la app de {app}", "ve a {app}",
        "arranca {app}",
    ],
    "battery_status": [
        "cuánta batería tengo", "nivel de batería", "cuánta batería me queda", "cómo va la batería",
        "porcentaje de batería", "tengo batería", "está cargado el móvil", "mira la batería",
        "estado de la batería", "tengo que cargar el móvil", "cuánta carga queda", "dime la batería",
    ],
    "lookup_contact": [
        "cuál es el número de {name}", "busca el teléfono de {name}", "busca a {name} en mis contactos",
        "dime el número de {name}", "tengo el número de {name}", "número de {name}", "dame el teléfono de {name}",
        "busca {name} en contactos", "qué número tiene {name}", "encuentra el contacto de {name}",
        "necesito el teléfono de {name}", "enséñame el contacto de {name}",
    ],
    "append_note": [
        "añade {text} a mi nota {note}", "apunta {text} en la nota {note}", "escribe {text} en mi nota de {note}",
        "anota {text} en {note}", "añade {text} a {note}", "en mi nota {note} añade {text}",
        "guarda {text} en la nota {note}", "pon {text} en mi nota de {note}", "agrega {text} a la nota {note}",
        "añade a la nota {note} {text}",
    ],
    "read_note": [
        "lee mi nota {note}", "léeme la nota {note}", "qué pone en mi nota {note}", "lee la nota de {note}",
        "qué dice mi nota {note}", "abre mi nota {note} y léela", "dime qué hay en la nota {note}",
        "léeme {note}", "lee en voz alta la nota {note}", "qué tengo apuntado en {note}",
    ],
    "answer_web": [
        "quién es {person}", "quién fue {person}", "cuándo nació {person}", "cuál es la capital de {country}",
        "cuánta gente vive en {city}", "háblame de {person}", "dónde está {city}",
        "qué es {thing}", "cómo funciona {thing}", "explícame {thing}", "cuál es la población de {country}",
        "busca {thing}", "qué idioma se habla en {country}", "cuántos años tiene {person}", "qué hizo {person}",
        "busca información sobre {thing}", "a qué distancia está {city}", "es {city} más grande que {country}",
        "por qué es famoso {person}",
    ],
}

_ON = ["enciende la linterna", "linterna", "pon la linterna", "activa la linterna", "enciende la luz",
       "necesito luz", "prende la linterna", "dame luz", "enciéndeme la linterna",
       "no veo nada enciende la linterna"]
_OFF = ["apaga la linterna", "quita la linterna", "desactiva la linterna", "apaga la luz",
        "ya no necesito la linterna", "apágame la linterna", "linterna fuera", "apaga ya la linterna",
        "puedes apagar la linterna", "fuera la luz"]
_UP = ["sube el volumen", "más alto", "súbelo", "sube un poco el volumen", "sube la música",
       "no oigo nada súbelo", "más volumen", "dale más volumen", "un poco más alto", "sube el sonido"]
_DOWN = ["baja el volumen", "más bajo", "bájalo", "baja un poco el volumen", "baja la música", "está muy alto",
         "menos volumen", "un poco más bajo", "baja el sonido", "bájale"]

FIXED = {
    "set_flashlight": [(u, {"on": True}) for u in _ON] + [(u, {"on": False}) for u in _OFF],
    "change_volume": [(u, {"direction": "up"}) for u in _UP] + [(u, {"direction": "down"}) for u in _DOWN],
    "set_volume": [("silencia el móvil", {"percent": 0}), ("silencia el teléfono", {"percent": 0}),
                   ("volumen al máximo", {"percent": 100}), ("pon el volumen a tope", {"percent": 100}),
                   ("sube el volumen al máximo", {"percent": 100}), ("quita el sonido", {"percent": 0}),
                   ("volumen a la mitad", {"percent": 50}), ("pon el volumen a la mitad", {"percent": 50}),
                   ("pon el móvil en silencio", {"percent": 0}), ("todo el volumen", {"percent": 100})],
    "set_timer": [("pon un temporizador de media hora", {"amount": 30, "unit": "minutes"}),
                  ("temporizador de una hora", {"amount": 1, "unit": "hours"}),
                  ("cuenta atrás de un minuto", {"amount": 1, "unit": "minutes"}),
                  ("avísame en media hora", {"amount": 30, "unit": "minutes"}),
                  ("pon un temporizador de un cuarto de hora", {"amount": 15, "unit": "minutes"}),
                  ("temporizador de hora y media", {"amount": 90, "unit": "minutes"}),
                  ("ponme un minuto de temporizador", {"amount": 1, "unit": "minutes"}),
                  ("avísame dentro de una hora", {"amount": 1, "unit": "hours"}),
                  ("inicia un temporizador de una hora", {"amount": 1, "unit": "hours"}),
                  ("media hora de temporizador", {"amount": 30, "unit": "minutes"})],
    "answer_web": [(u, {}) for u in [
        "cómo estás", "cuéntame un chiste", "cómo te llamas", "gracias", "qué puedes hacer",
        "manda un correo a javier", "traduce hola al francés", "cuántos gramos tiene una onza", "qué noticias hay hoy", "quién ganó el partido de anoche", "cómo se hacen las tortitas",
        "haz una foto", "enciende el wifi", "activa el bluetooth", "cuánto mide el everest",
        "cuál es el sentido de la vida", "escribe un poema sobre el mar", "buenos días",
        "en qué año terminó la segunda guerra mundial", "qué edad tiene el universo",
        "cómo se escribe exhausto", "pide una pizza", "pide un taxi",
        "cuántas calorías tiene una manzana", "qué significa efímero", "canta una canción", "estás ahí",
        "déjalo", "qué películas hay en el cine", "convierte 10 millas a kilómetros",
        "cómo se hace el nudo de la corbata", "por qué el cielo es azul", "cómo está el tráfico", "cómo se escribe zanahoria", "quién inventó el teléfono", "me aburro",
    ]],
}

APPS = ["cámara", "calculadora", "ajustes", "reloj", "calendario", "galería", "mensajes", "teléfono", "notas",
        "archivos"]
MUSIC = ["música relajante", "mi lista de favoritos", "algo animado", "música clásica", "flamenco",
         "los éxitos del momento", "música para entrenar", "joaquín sabina", "vetusta morla", "algo de rap"]
NAMES = ["javier", "maría", "juan garcía", "lucía", "doctora ruiz", "mamá", "papá", "carmen", "miguel",
         "tía pilar", "fernando ruiz", "sofía", "david lópez", "abuela", "pablo", "elena", "marta jiménez", "álvaro",
         "ana", "josé"]
TITLES = ["dentista", "reunión de equipo", "comida con ana", "gimnasio", "cita con el médico",
          "llamada con el banco", "cena con mamá", "peluquería", "clase de yoga", "revisión del proyecto",
          "tutoría del colegio", "vuelo a lisboa", "cumpleaños de pablo", "revisión del coche", "café con javier",
          "clase de piano", "entrevista de trabajo", "veterinario", "noche de cine", "compra semanal"]
NOTES = ["lista de la compra", "ideas", "tareas", "compra", "trabajo", "diario", "recetas", "libros por leer",
         "viajes", "notas de reunión", "regalos", "proyectos"]
NOTE_TEXT = ["leche", "comprar huevos y pan", "llamar al electricista", "reservar vuelos", "pagar el alquiler",
             "renovar el pasaporte", "escribir a laura", "dos tomates", "recoger el paquete", "regar las plantas",
             "terminar el informe", "nueva idea de proyecto"]
COUNTRIES = ["francia", "japón", "brasil", "alemania", "italia", "portugal", "méxico", "argentina", "canadá",
             "egipto", "australia", "india", "noruega", "grecia", "perú", "marruecos", "china", "suecia", "chile",
             "turquía"]
THINGS = ["la fotosíntesis", "un agujero negro", "la inflación", "el blockchain", "la teoría de la relatividad",
          "un motor eléctrico", "la inteligencia artificial", "el efecto invernadero", "una vacuna", "la bolsa",
          "el adn", "un terremoto", "la energía solar", "el wifi", "un volcán", "la democracia", "el bitcoin",
          "una hipoteca", "la gravedad", "el colesterol"]

# Added with the search tools.
T["search_music"] = ["busca {q} en metrolist", "busca canciones de {q}", "busca música de {q}", "búscame {q} en la app de música", "busca la canción {q}", "encuentra canciones de {q}", "enséñame canciones de {q}", "busca {q} en mi música", "busca el álbum {q}", "búscame música de {q}", "muéstrame canciones de {q}", "busca en metrolist {q}"]
T["search_maps"] = ["busca {p} en el mapa", "busca {p} en google maps", "enséñame {p} en el mapa", "cómo llego hasta {p}", "llévame hasta {p}", "navega hasta {p}", "ruta hasta {p}", "busca en maps {p}", "encuentra {p} en el mapa", "muéstrame {p} en google maps", "indicaciones hasta {p}", "quiero ir hasta {p}", "llévame a {p}"]
PLACES = ["la farmacia más cercana", "un restaurante italiano", "una gasolinera", "el aeropuerto", "casa", "el trabajo", "un supermercado cerca", "la estación de tren", "cafeterías cerca de mí", "el parque del retiro", "la sagrada familia", "un hospital", "un cajero", "el centro", "un aparcamiento", "la panadería más cercana", "un hotel en sevilla", "la playa", "una pizzería", "la biblioteca", "calle mayor 12", "la estación de autobuses", "un restaurante vegano", "el cine", "una ferretería"]

# Added for router v4: the MASSIVE eval sent many plain music and alarm requests to answer_web.
T["play_music"] += ['oye pon {q}', 'puedes poner {q}', 'me pones {q}', 'pon un poco de {q}', 'ponme un poco de {q}', 'dale a {q}', 'reproduce algo de {q}', 'pon música {q}', 'me apetece {q}', 'quiero música {q}', 'venga pon {q}', 'pon {q} por favor', 'puedes reproducir {q}', 'necesito escuchar {q}', 'pon el disco {q}', 'pon la lista {q}', 'ponme la playlist {q}', 'pon canciones de {q}', 'reproduce la lista {q}', 'por favor ponme {q}']
T["set_alarm"] += ['ponme el despertador {time}', 'pon el despertador para mañana {time}', 'tengo que levantarme {time}', 'despiértame por favor {time}', 'puedes despertarme {time}', 'activa una alarma {time}', 'alarma para mañana {time}', 'quiero una alarma {time}', 'configura una alarma {time}', 'necesito despertarme {time}', 'oye pon una alarma {time}', 'mañana despiértame {time}']
MUSIC += ['música de los ochenta', 'rock de los noventa', 'música para dormir', 'música para concentrarme', 'pop en español', 'música chill', 'salsa', 'bachata', 'la radio', 'mi lista de reproducción', 'música tranquila', 'canciones de amor', 'hip hop', 'música electrónica', 'el último disco de rosalía', 'mis canciones guardadas', 'música para cocinar', 'jazz suave', 'música indie', 'los cuarenta principales']

# Added for router v5: calls, reminders, and requests that depend on the previous one.
T["call_contact"] = ['llama a {name}', 'haz una llamada a {name}', 'telefonea a {name}', 'quiero llamar a {name}', 'marca a {name}', 'puedes llamar a {name}', 'llama al móvil de {name}', 'pon una llamada a {name}', 'necesito llamar a {name}', 'llama ahora a {name}', 'llamar a {name}', 'llámame a {name}']
T["set_reminder"] = ['recuérdame {text} {when}', '{when} recuérdame {text}', 'pon un recordatorio {when} para {text}', 'recuérdame {when} que tengo que {text}', 'avísame {when} para {text}', 'crea un recordatorio para {text} {when}', 'no me dejes olvidar {text} {when}', '{when} tengo que {text} recuérdamelo', 'recordatorio {when} {text}', 'programa un recordatorio {when} para {text}', 'recuérdame que tengo que {text} {when}', 'ponme un recordatorio {when} para {text}']
REMIND_TEXT = ['comprar pan', 'llamar a mamá', 'sacar la ropa de la lavadora', 'tomar la pastilla', 'regar las plantas', 'pagar la luz', 'sacar la basura', 'llamar al dentista', 'recoger a los niños', 'mandar el informe', 'apagar el horno', 'comprar leche', 'revisar el correo', 'estirar', 'beber agua', 'sacar al perro', 'reservar la mesa', 'llamar al fontanero', 'pedir cita en el médico', 'devolver el libro']
IN = ['en {dur}', 'dentro de {dur}']
INCOMPLETE = {'set_alarm': ['pon una alarma', 'despiértame', 'ponme el despertador', 'crea una alarma', 'necesito una alarma', 'pon el despertador', 'quiero una alarma', 'programa una alarma'], 'set_timer': ['pon un temporizador', 'inicia un temporizador', 'ponme un temporizador', 'crea un temporizador', 'necesito un temporizador', 'quiero un temporizador'], 'call_contact': ['haz una llamada', 'quiero llamar', 'llama a alguien', 'pon una llamada', 'necesito llamar', 'quiero hacer una llamada'], 'set_reminder': ['recuérdame {text}', 'pon un recordatorio para {text}', 'tengo que {text} recuérdamelo', 'no me dejes olvidar {text}', 'crea un recordatorio para {text}', 'avísame para {text}']}
ANSWER = {'set_alarm': ['{time}', 'pues {time}', '{time} por favor', 'ponla {time}', 'vale {time}'], 'set_timer': ['{dur}', 'de {dur}', 'pues {dur}', '{dur} por favor', 'ponlo de {dur}'], 'call_contact': ['a {name}', '{name}', 'a {name} por favor', 'pues a {name}', 'llama a {name}'], 'set_reminder': ['{when}', 'pues {when}', '{when} por favor', 'vale {when}', 'recuérdamelo {when}']}
FOLLOW = {'read_agenda': ['y {day}', '¿y {day}?', 'y para {day}', 'qué tal {day}', 'y qué tengo {day}'], 'set_alarm': ['y otra {time}', 'pon otra {time}', 'y una más {time}', 'otra {time}', 'añade otra {time}'], 'set_timer': ['y otro de {dur}', 'pon otro de {dur}', 'otro de {dur}', 'y uno de {dur}', 'añade otro de {dur}'], 'lookup_contact': ['y el de {name}', '¿y {name}?', 'y el número de {name}', 'también el de {name}', 'y el teléfono de {name}']}
CALL_IT = ['llámale', 'llámala', 'llámalo', 'pues llámale', 'márcale', 'llama a ese número', 'llámala ahora', 'vale llámale', 'haz la llamada', 'llámale ya']

# Added with weather, messages, cancelling, do not disturb, sums and notifications.
for _t in ("get_weather", "send_message", "cancel_timer", "cancel_alarm", "read_notifications", "calculate"):
    assert _t not in T
T["get_weather"] = ["qué tiempo hace", "qué tiempo va a hacer", "va a llover", "necesito paraguas", "cuántos grados hace", "qué temperatura hace fuera", "hace frío fuera", "dime el tiempo", "cómo está el tiempo", "previsión del tiempo", "qué tiempo hará {day}", "va a llover {day}", "qué temperatura hará {day}", "el tiempo para {day}", "qué tiempo hace en {place}", "está lloviendo en {place}", "cuántos grados hace en {place}", "el tiempo en {place}", "qué tiempo hará en {place} {day}", "va a llover en {place} {day}", "previsión para {place}", "hace sol en {place}", "necesito chaqueta {day}"]
T["send_message"] = ["manda un mensaje a {name} que diga {text}", "escríbele a {name} que {text}", "dile a {name} por mensaje que {text}", "mándale un mensaje a {name} diciendo {text}", "envía a {name} el mensaje {text}", "manda un whatsapp a {name} que {text}", "escribe a {name} {text}", "mensaje para {name} que {text}", "manda un sms a {name} diciendo que {text}", "manda un mensaje a {name}", "escríbele a {name}", "mándale un mensaje a {name}", "envía un mensaje a {name}", "escribe un mensaje a {name}", "manda un sms a {name}"]
T["cancel_timer"] = ["cancela el temporizador", "quita el temporizador", "para el temporizador", "apaga el temporizador", "borra el temporizador", "detén el temporizador", "anula el temporizador", "elimina el temporizador", "cancela la cuenta atrás", "para la cuenta atrás", "quita la cuenta atrás", "ya no necesito el temporizador"]
T["cancel_alarm"] = ["cancela la alarma", "quita la alarma", "apaga la alarma", "borra la alarma", "elimina la alarma", "desactiva la alarma", "quita el despertador", "cancela el despertador", "desactiva el despertador", "ya no necesito la alarma", "anula la alarma", "quita la alarma de mañana"]
T["read_notifications"] = ["lee mis notificaciones", "qué notificaciones tengo", "tengo mensajes", "lee mis mensajes", "tengo algún mensaje nuevo", "qué me he perdido", "léeme las notificaciones", "quién me ha escrito", "hay notificaciones nuevas", "mira mis notificaciones", "léeme los mensajes", "tengo notificaciones"]
T["calculate"] = ["cuánto es {a} más {b}", "cuánto es {a} por {b}", "{a} por {b}", "{a} más {b}", "{a} menos {b}", "cuánto es {a} entre {b}", "cuánto son {a} por {b}", "calcula {a} por {b}", "cuánto es el {pct}% de {a}", "cuánto es el {pct} por ciento de {a}", "raíz cuadrada de {a}", "cuál es la raíz cuadrada de {a}", "{a} entre {b}", "cuánto es {a} menos {b}", "suma {a} y {b}", "multiplica {a} por {b}", "divide {a} entre {b}"]
FIXED["set_do_not_disturb"] = [(u, {"on": True}) for u in ["activa no molestar", "pon el modo no molestar", "modo no molestar", "activa el modo no molestar", "silencia las notificaciones", "no quiero que me molesten", "pon el no molestar", "enciende no molestar", "pon el móvil en no molestar", "activa el no molestar"]] + \
    [(u, {"on": False}) for u in ["desactiva no molestar", "quita el modo no molestar", "quita el no molestar", "desactiva el modo no molestar", "apaga no molestar", "vuelve a activar las notificaciones", "sal del modo no molestar", "ya pueden molestarme", "apaga el modo no molestar", "desactiva el no molestar"]]
TOWNS = ["sevilla", "valencia", "bilbao", "málaga", "zaragoza", "granada", "salamanca", "alicante", "santander", "londres"]
MESSAGE_TEXT = ["llego tarde", "estoy de camino", "llámame cuando puedas", "ya estoy en casa", "nos vemos esta noche", "feliz cumpleaños", "la cena está lista", "me he dejado las llaves", "compra pan", "gracias por todo", "estoy en la estación", "quedamos mañana", "te llamo luego", "no te olvides de la reunión", "llego en diez minutos"]
INCOMPLETE["send_message"] = ["manda un mensaje a {name}", "escríbele a {name}", "mándale un mensaje a {name}", "envía un mensaje a {name}", "escribe a {name}", "manda un whatsapp a {name}"]
ANSWER["send_message"] = ["{text}", "que {text}", "dile que {text}", "pon que {text}", "pues que {text}"]
FOLLOW["get_weather"] = ["y {day}", "¿y {day}?", "y en {place}", "¿y en {place}?", "y {day} en {place}"]
