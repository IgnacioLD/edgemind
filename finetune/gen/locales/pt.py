WRAP = ["{}", "{}", "{}", "por favor {}", "{} por favor", "olha {}", "ok {}", "nico {}"]
UNITS = {"seconds": ("segundo", "segundos"), "minutes": ("minuto", "minutos"), "hours": ("hora", "horas")}
_FEM = {"monday": "segunda", "tuesday": "terça", "wednesday": "quarta", "thursday": "quinta", "friday": "sexta"}
_MASC = {"saturday": "sábado", "sunday": "domingo"}
DAYS = (
    {"today": ["hoje"], "tomorrow": ["amanhã"]}
    | {k: [f"na {d}", f"na {d}-feira", f"na próxima {d}", f"esta {d}-feira"] for k, d in _FEM.items()}
    | {k: [f"no {d}", f"no próximo {d}", f"este {d}", f"no {d} que vem"] for k, d in _MASC.items()}
)


def _per(h):
    return "da manhã" if h < 12 else "da tarde" if h < 19 else "da noite"


def _art(n):
    return "à" if n == 1 else "às"


def time(h, m):
    h12, nh = h % 12 or 12, (h + 1) % 24
    out = [f"{_art(h)} {h}:{m:02d}"]
    if m == 0:
        out += [f"{_art(h12)} {h12} {_per(h)}", f"{_art(h)} {h} horas" if h != 1 else "à 1 hora"]
        out += ["ao meio-dia"] * (h == 12) + ["à meia-noite"] * (h == 0)
    elif m == 30:
        out.append(f"{_art(h12)} {h12} e meia {_per(h)}")
    elif m == 15:
        out += [f"{_art(h12)} {h12} e um quarto {_per(h)}", f"{_art(h12)} {h12} e 15 {_per(h)}"]
    elif m == 45:
        out += [f"{_art(h12)} {h12} e 45 {_per(h)}", f"a um quarto para as {nh % 12 or 12} {_per(nh)}"]
    else:
        out.append(f"{_art(h12)} {h12} e {m} {_per(h)}")
    return out


DURS = [("30 minutos", 30), ("meia hora", 30), ("uma hora", 60), ("1 hora", 60), ("2 horas", 120),
        ("45 minutos", 45), ("90 minutos", 90), ("15 minutos", 15), ("uma hora e meia", 90), ("3 horas", 180)]

T = {
    "set_timer": [
        "põe um temporizador de {dur}", "temporizador de {dur}", "inicia uma contagem decrescente de {dur}",
        "avisa-me daqui a {dur}", "conta {dur}", "inicia um temporizador de {dur}", "coloca um timer de {dur}",
        "{dur} de temporizador", "me avisa em {dur}", "cria um temporizador de {dur}", "cronometra {dur}",
        "põe {dur} no temporizador",
    ],
    "set_alarm": [
        "põe um alarme {time}", "acorda-me {time}", "alarme {time}", "coloca o alarme {time}",
        "põe o despertador {time}", "preciso de um alarme {time}", "acorda-me amanhã {time}",
        "cria um alarme {time}", "programa um alarme {time}", "quero acordar {time} põe um alarme",
        "põe um alarme para amanhã {time}", "me acorda {time}",
    ],
    "get_time": [
        "que horas são", "diz-me as horas", "tens horas", "me diz a hora", "que dia é hoje",
        "a quantos estamos", "qual é a data de hoje", "sabes que horas são", "hora atual",
        "que horas são agora", "diz-me que dia é", "em que dia estamos",
    ],
    "read_agenda": [
        "o que tenho {day}", "o que há no meu calendário {day}", "tenho alguma coisa {day}",
        "que eventos tenho {day}", "que planos tenho {day}", "estou ocupado {day}", "vê o meu calendário {day}",
        "que reuniões tenho {day}", "tenho algum compromisso {day}", "como está a minha agenda {day}",
        "diz-me os meus eventos {day}", "há alguma coisa no calendário {day}",
    ],
    "create_event": [
        "adiciona {title} ao calendário {day} {time}", "cria um evento {title} {day} {time}",
        "marca {title} {day} {time}", "põe {title} no calendário {day} {time}", "agenda {title} {day} {time}",
        "novo evento {title} {day} {time}", "{day} {time} tenho {title} põe no calendário",
        "programa {title} {day} {time}", "adiciona um evento {day} {time} chamado {title}",
        "cria um compromisso {title} {day} {time}", "adiciona {title} {day} {time} durante {dur}",
        "cria um evento {title} {day} {time} de {dur}", "agenda {title} {day} {time} com duração de {dur}",
        "marca {title} {day} {time} que dura {dur}", "novo evento de {dur} {title} {day} {time}",
    ],
    "play_music": [
        "toca {q}", "põe {q}", "põe música de {q}", "quero ouvir {q}", "coloca {q}", "põe um pouco de {q}",
        "ouvir {q}", "toca a música {q}", "quero escutar {q}", "reproduz {q}", "põe-me {q}",
        "apetece-me ouvir {q}",
    ],
    "pause_music": [
        "pausa", "pausa a música", "para a música", "para", "interrompe a música", "pausa a canção",
        "para a canção", "para isso", "tira a música", "interrompe a reprodução", "pausa isso",
        "para a música um momento",
    ],
    "resume_music": [
        "continua", "segue", "retoma a música", "continua com a música", "continua a reprodução",
        "volta a pôr a música", "dá play", "retoma", "continua a tocar", "continua com a canção",
        "tira da pausa", "volta a tocar",
    ],
    "next_track": [
        "próxima música", "próxima", "passa de música", "salta esta música", "põe a seguinte", "salta",
        "outra música", "muda de música", "passa para a próxima", "não gosto desta passa", "faixa seguinte",
        "pula essa",
    ],
    "previous_track": [
        "música anterior", "anterior", "volta à anterior", "põe a anterior", "a de antes",
        "volta uma música atrás", "faixa anterior", "põe a música de antes", "recua uma música",
        "volta para a música anterior", "a anterior outra vez", "toca de novo a de antes",
    ],
    "now_playing": [
        "que música é esta", "o que está a tocar", "o que está tocando", "quem canta isto",
        "o que estou a ouvir", "como se chama esta música", "de quem é esta música", "que canção está a tocar",
        "diz-me o que está a tocar", "que banda é esta", "nome desta música", "que faixa é esta",
    ],
    "set_volume": [
        "põe o volume a {pct}", "volume a {pct}", "volume a {pct} por cento", "sobe o volume para {pct}",
        "ajusta o volume para {pct} por cento", "coloca o volume em {pct}", "volume {pct}",
        "deixa o volume em {pct}", "quero o volume a {pct} por cento", "muda o volume para {pct}",
        "baixa o volume para {pct}", "põe o som a {pct} por cento",
    ],
    "open_app": [
        "abre {app}", "abrir {app}", "lança {app}", "entra em {app}", "abre a aplicação {app}", "inicia {app}",
        "quero abrir {app}", "abre-me {app}", "abre o app {app}", "vai para {app}",
        "arranca {app}",
    ],
    "battery_status": [
        "quanta bateria tenho", "nível de bateria", "quanta bateria me resta", "como está a bateria",
        "percentagem de bateria", "tenho bateria", "o telemóvel está carregado", "vê a bateria",
        "estado da bateria", "tenho de carregar o telemóvel", "quanta carga resta", "diz-me a bateria",
    ],
    "lookup_contact": [
        "qual é o número de {name}", "procura o telefone de {name}", "procura {name} nos meus contactos",
        "diz-me o número de {name}", "tenho o número de {name}", "número de {name}", "dá-me o telefone de {name}",
        "busca {name} nos contatos", "que número tem {name}", "encontra o contacto de {name}",
        "preciso do telefone de {name}", "mostra-me o contacto de {name}",
    ],
    "append_note": [
        "adiciona {text} à minha nota {note}", "aponta {text} na nota {note}", "escreve {text} na minha nota de {note}",
        "anota {text} em {note}", "adiciona {text} a {note}", "na minha nota {note} adiciona {text}",
        "guarda {text} na nota {note}", "põe {text} na minha nota de {note}", "acrescenta {text} à nota {note}",
        "adiciona à nota {note} {text}",
    ],
    "read_note": [
        "lê a minha nota {note}", "lê-me a nota {note}", "o que diz a minha nota {note}", "lê a nota de {note}",
        "o que está na minha nota {note}", "abre a minha nota {note} e lê", "diz-me o que há na nota {note}",
        "lê-me {note}", "lê em voz alta a nota {note}", "o que tenho apontado em {note}",
    ],
    "answer_web": [
        "quem é {person}", "quem foi {person}", "quando nasceu {person}", "qual é a capital de {country}",
        "quantas pessoas vivem em {city}", "fala-me de {person}", "onde fica {city}",
        "o que é {thing}", "como funciona {thing}", "explica-me {thing}", "qual é a população de {country}",
        "procura {thing}", "que língua se fala em {country}", "quantos anos tem {person}", "o que fez {person}",
        "procura informação sobre {thing}", "a que distância fica {city}", "{city} é maior que {country}",
        "porque é famoso {person}",
    ],
}

_ON = ["liga a lanterna", "lanterna", "põe a lanterna", "ativa a lanterna", "acende a luz", "preciso de luz",
       "acende a lanterna", "dá-me luz", "liga-me a lanterna", "não vejo nada liga a lanterna"]
_OFF = ["desliga a lanterna", "tira a lanterna", "desativa a lanterna", "apaga a luz",
        "já não preciso da lanterna", "desliga-me a lanterna", "apaga a lanterna", "desliga já a lanterna",
        "podes desligar a lanterna", "lanterna desligada"]
_UP = ["sobe o volume", "mais alto", "aumenta", "sobe um pouco o volume", "aumenta a música",
       "não ouço nada aumenta", "mais volume", "aumenta o volume", "um pouco mais alto", "sobe o som"]
_DOWN = ["baixa o volume", "mais baixo", "baixa", "baixa um pouco o volume", "baixa a música", "está muito alto",
         "menos volume", "diminui o volume", "um pouco mais baixo", "baixa o som"]

FIXED = {
    "set_flashlight": [(u, {"on": True}) for u in _ON] + [(u, {"on": False}) for u in _OFF],
    "change_volume": [(u, {"direction": "up"}) for u in _UP] + [(u, {"direction": "down"}) for u in _DOWN],
    "set_volume": [("silencia o telemóvel", {"percent": 0}), ("silencia o celular", {"percent": 0}),
                   ("volume no máximo", {"percent": 100}), ("põe o volume no máximo", {"percent": 100}),
                   ("sobe o volume ao máximo", {"percent": 100}), ("tira o som", {"percent": 0}),
                   ("volume a metade", {"percent": 50}), ("põe o volume a metade", {"percent": 50}),
                   ("põe o telemóvel em silêncio", {"percent": 0}), ("volume todo", {"percent": 100})],
    "set_timer": [("põe um temporizador de meia hora", {"amount": 30, "unit": "minutes"}),
                  ("temporizador de uma hora", {"amount": 1, "unit": "hours"}),
                  ("contagem decrescente de um minuto", {"amount": 1, "unit": "minutes"}),
                  ("avisa-me daqui a meia hora", {"amount": 30, "unit": "minutes"}),
                  ("põe um temporizador de um quarto de hora", {"amount": 15, "unit": "minutes"}),
                  ("temporizador de uma hora e meia", {"amount": 90, "unit": "minutes"}),
                  ("põe-me um minuto de temporizador", {"amount": 1, "unit": "minutes"}),
                  ("avisa-me daqui a uma hora", {"amount": 1, "unit": "hours"}),
                  ("inicia um temporizador de uma hora", {"amount": 1, "unit": "hours"}),
                  ("meia hora de temporizador", {"amount": 30, "unit": "minutes"})],
    "answer_web": [(u, {}) for u in [
        "como estás", "conta-me uma piada", "como te chamas", "obrigado", "o que sabes fazer",
        "manda um email ao joão", "traduz olá para francês",
        "quantos gramas tem uma onça", "que notícias há hoje", "quem ganhou o jogo de ontem", "como se fazem panquecas", "tira uma foto",
        "liga o wifi", "ativa o bluetooth", "quanto mede o evereste",
        "qual é o sentido da vida", "escreve um poema sobre o mar", "bom dia", "em que ano acabou a segunda guerra mundial", "que idade tem o universo", "como se escreve exceção",
        "pede uma pizza", "chama um táxi", "quantas calorias tem uma maçã",
        "o que significa efémero", "canta uma música", "estás aí", "deixa estar", "que filmes há no cinema",
        "converte 10 milhas em quilómetros", "como se faz o nó da gravata", "porque é que o céu é azul",
        "como está o trânsito", "como se escreve cenoura",
        "quem inventou o telefone", "estou aborrecido",
    ]],
}

APPS = ["câmara", "calculadora", "definições", "relógio", "calendário", "galeria", "mensagens", "telefone",
        "notas", "ficheiros"]
MUSIC = ["música relaxante", "a minha lista de favoritos", "algo animado", "música clássica", "fado",
         "os êxitos do momento", "música para treinar", "mariza", "gilberto gil", "um pouco de samba"]
NAMES = ["joão", "maria", "pedro silva", "inês", "doutora costa", "mãe", "pai", "beatriz", "miguel",
         "tia teresa", "carlos ferreira", "sofia", "rui santos", "avó", "tiago", "helena", "marta oliveira",
         "gonçalo", "ana", "josé"]
TITLES = ["dentista", "reunião de equipa", "almoço com a ana", "ginásio", "consulta médica",
          "chamada com o banco", "jantar com a mãe", "cabeleireiro", "aula de yoga", "revisão do projeto",
          "reunião da escola", "voo para lisboa", "aniversário do pedro", "revisão do carro", "café com o joão",
          "aula de piano", "entrevista de emprego", "veterinário", "noite de cinema", "compras da semana"]
NOTES = ["lista de compras", "ideias", "tarefas", "compras", "trabalho", "diário", "receitas",
         "livros para ler", "viagens", "notas de reunião", "presentes", "projetos"]
NOTE_TEXT = ["leite", "comprar ovos e pão", "ligar ao eletricista", "reservar voos", "pagar a renda",
             "renovar o passaporte", "escrever à laura", "dois tomates", "ir buscar a encomenda",
             "regar as plantas", "terminar o relatório", "nova ideia de projeto"]
COUNTRIES = ["frança", "japão", "brasil", "alemanha", "itália", "espanha", "méxico", "argentina", "canadá",
             "egito", "austrália", "índia", "noruega", "grécia", "peru", "marrocos", "china", "suécia", "chile",
             "turquia"]
THINGS = ["a fotossíntese", "um buraco negro", "a inflação", "a blockchain", "a teoria da relatividade",
          "um motor elétrico", "a inteligência artificial", "o efeito de estufa", "uma vacina", "a bolsa",
          "o adn", "um terramoto", "a energia solar", "o wifi", "um vulcão", "a democracia", "a bitcoin",
          "uma hipoteca", "a gravidade", "o colesterol"]

# Added with the search tools.
T["search_music"] = ["procura {q} no metrolist", "procura músicas de {q}", "procura música de {q}", "pesquisa {q} na app de música", "procura a canção {q}", "encontra músicas de {q}", "mostra-me músicas de {q}", "pesquisa {q} na minha música", "procura o álbum {q}", "pesquisa músicas de {q}", "busca músicas de {q}", "pesquisa no metrolist {q}"]
T["search_maps"] = ["procura {p} no mapa", "procura {p} no google maps", "mostra-me {p} no mapa", "como chego até {p}", "leva-me até {p}", "navega até {p}", "rota até {p}", "pesquisa no maps {p}", "encontra {p} no mapa", "mostra {p} no google maps", "direções até {p}", "quero ir até {p}", "leva-me para {p}"]
PLACES = ["a farmácia mais próxima", "um restaurante italiano", "uma bomba de gasolina", "o aeroporto", "casa", "o trabalho", "um supermercado perto", "a estação de comboios", "cafés perto de mim", "o parque eduardo sétimo", "a torre de belém", "um hospital", "um multibanco", "o centro", "um parque de estacionamento", "a padaria mais próxima", "um hotel no porto", "a praia", "uma pizzaria", "a biblioteca", "rua augusta 12", "a estação de autocarros", "um restaurante vegano", "o cinema", "uma loja de ferragens"]

# Added for router v4: the MASSIVE eval sent many plain music and alarm requests to answer_web.
T["play_music"] += ['olha põe {q}', 'podes pôr {q}', 'pões-me {q}', 'põe um pouco de {q}', 'toca um pouco de {q}', 'põe música {q}', 'apetece-me {q}', 'quero música {q}', 'vá põe {q}', 'põe {q} por favor', 'podes tocar {q}', 'preciso de ouvir {q}', 'põe o álbum {q}', 'põe a playlist {q}', 'toca canções de {q}', 'reproduz a lista {q}', 'por favor põe {q}', 'coloca {q}', 'bota {q}', 'toca aí {q}']
T["set_alarm"] += ['põe o despertador {time}', 'põe o despertador para amanhã {time}', 'tenho de me levantar {time}', 'acorda-me por favor {time}', 'podes acordar-me {time}', 'ativa um alarme {time}', 'alarme para amanhã {time}', 'quero um alarme {time}', 'configura um alarme {time}', 'preciso de acordar {time}', 'olha põe um alarme {time}', 'amanhã acorda-me {time}']
MUSIC += ['música dos anos oitenta', 'rock dos anos noventa', 'música para dormir', 'música para me concentrar', 'fado', 'música chill', 'samba', 'bossa nova', 'a rádio', 'a minha playlist', 'música calma', 'canções de amor', 'hip hop', 'música eletrónica', 'o último álbum da anitta', 'as minhas músicas guardadas', 'música para cozinhar', 'jazz suave', 'música indie', 'kizomba']

# Added for router v5: calls, reminders, and requests that depend on the previous one.
T["call_contact"] = ['liga para {name}', 'telefona para {name}', 'quero ligar para {name}', 'faz uma chamada para {name}', 'podes ligar para {name}', 'liga já para {name}', 'marca o número de {name}', 'liga para o telemóvel de {name}', 'preciso de ligar para {name}', 'ligar para {name}', 'faz uma ligação para {name}', 'liga agora para {name}']
T["set_reminder"] = ['lembra-me de {text} {when}', '{when} lembra-me de {text}', 'cria um lembrete {when} para {text}', 'lembra-me {when} de {text}', 'põe um lembrete para {text} {when}', 'não me deixes esquecer de {text} {when}', '{when} tenho de {text} lembra-me', 'lembrete {when} {text}', 'me lembra de {text} {when}', 'avisa-me {when} para {text}', 'preciso de um lembrete para {text} {when}', 'faz um lembrete {when} para {text}']
REMIND_TEXT = ['comprar pão', 'ligar à mãe', 'tirar a roupa da máquina', 'tomar o comprimido', 'regar as plantas', 'pagar a luz', 'levar o lixo', 'ligar ao dentista', 'ir buscar as crianças', 'enviar o relatório', 'desligar o forno', 'comprar leite', 'ver o email', 'alongar', 'beber água', 'passear o cão', 'reservar a mesa', 'ligar ao canalizador', 'marcar consulta no médico', 'devolver o livro']
IN = ['daqui a {dur}', 'em {dur}']
INCOMPLETE = {'set_alarm': ['põe um alarme', 'acorda-me', 'põe o despertador', 'cria um alarme', 'preciso de um alarme', 'quero um alarme'], 'set_timer': ['põe um temporizador', 'inicia um temporizador', 'preciso de um temporizador', 'cria um temporizador', 'quero um temporizador'], 'call_contact': ['faz uma chamada', 'quero ligar', 'liga a alguém', 'preciso de fazer uma chamada', 'faz uma ligação', 'quero telefonar'], 'set_reminder': ['lembra-me de {text}', 'cria um lembrete para {text}', 'não me deixes esquecer de {text}', 'põe um lembrete para {text}', 'tenho de {text} lembra-me', 'me lembra de {text}']}
ANSWER = {'set_alarm': ['{time}', '{time} por favor', 'põe {time}', 'então {time}', 'pode ser {time}'], 'set_timer': ['{dur}', 'de {dur}', '{dur} por favor', 'então {dur}', 'põe {dur}'], 'call_contact': ['{name}', 'para {name}', 'liga para {name}', '{name} por favor', 'então para {name}'], 'set_reminder': ['{when}', '{when} por favor', 'lembra-me {when}', 'então {when}', 'pode ser {when}']}
FOLLOW = {'read_agenda': ['e {day}', 'e {day}?', 'então e {day}', 'e o que tenho {day}', 'e {day} o que tenho'], 'set_alarm': ['e outro {time}', 'põe outro {time}', 'mais um {time}', 'e mais um {time}', 'também um {time}'], 'set_timer': ['e outro de {dur}', 'põe outro de {dur}', 'mais um de {dur}', 'e mais um de {dur}', 'também um de {dur}'], 'lookup_contact': ['e o de {name}', 'e {name}?', 'e o número de {name}', 'também o de {name}', 'e o telefone de {name}']}
CALL_IT = ['liga-lhe', 'liga para ele', 'liga para ela', 'então liga', 'liga para esse número', 'faz a chamada', 'liga já', 'telefona-lhe', 'liga agora', 'podes ligar']

# Added with weather, messages, cancelling, do not disturb, sums and notifications.
for _t in ("get_weather", "send_message", "cancel_timer", "cancel_alarm", "read_notifications", "calculate"):
    assert _t not in T
T["get_weather"] = ["como está o tempo", "que tempo faz", "vai chover", "preciso de guarda-chuva", "quantos graus estão", "que temperatura está lá fora", "está frio lá fora", "diz-me o tempo", "previsão do tempo", "como vai estar o tempo", "como vai estar o tempo {day}", "vai chover {day}", "que temperatura vai fazer {day}", "que tempo vai fazer {day}", "como está o tempo em {place}", "está a chover em {place}", "quantos graus estão em {place}", "o tempo em {place}", "como vai estar o tempo em {place} {day}", "vai chover em {place} {day}", "previsão para {place}", "está sol em {place}", "preciso de casaco {day}"]
T["send_message"] = ["manda uma mensagem para {name} a dizer que {text}", "escreve para {name} que {text}", "envia uma mensagem para {name} a dizer {text}", "manda um whatsapp para {name} a dizer que {text}", "diz por mensagem a {name} que {text}", "manda um sms para {name} a dizer {text}", "mensagem para {name} que {text}", "escreve a {name} que {text}", "envia para {name} a mensagem {text}", "manda uma mensagem para {name}", "escreve para {name}", "envia uma mensagem para {name}", "manda um whatsapp para {name}", "manda um sms para {name}", "escreve uma mensagem para {name}"]
T["cancel_timer"] = ["cancela o temporizador", "tira o temporizador", "para o temporizador", "desliga o temporizador", "apaga o temporizador", "anula o temporizador", "elimina o temporizador", "cancela a contagem decrescente", "para a contagem decrescente", "já não preciso do temporizador", "cancela o timer", "desliga o timer"]
T["cancel_alarm"] = ["cancela o alarme", "tira o alarme", "desliga o alarme", "apaga o alarme", "elimina o alarme", "desativa o alarme", "cancela o despertador", "desativa o despertador", "já não preciso do alarme", "anula o alarme", "tira o alarme de amanhã", "remove o alarme"]
T["read_notifications"] = ["lê as minhas notificações", "que notificações tenho", "tenho mensagens", "lê as minhas mensagens", "tenho alguma mensagem nova", "o que é que perdi", "lê-me as notificações", "quem me escreveu", "há notificações novas", "vê as minhas notificações", "lê-me as mensagens", "tenho notificações"]
T["calculate"] = ["quanto é {a} mais {b}", "quanto é {a} vezes {b}", "{a} vezes {b}", "{a} mais {b}", "{a} menos {b}", "quanto é {a} a dividir por {b}", "quanto dá {a} vezes {b}", "calcula {a} vezes {b}", "quanto é {pct}% de {a}", "quanto é {pct} por cento de {a}", "raiz quadrada de {a}", "qual é a raiz quadrada de {a}", "{a} a dividir por {b}", "quanto é {a} menos {b}", "soma {a} e {b}", "multiplica {a} por {b}", "divide {a} por {b}"]
FIXED["set_do_not_disturb"] = [(u, {"on": True}) for u in ["ativa o não incomodar", "liga o não incomodar", "modo não incomodar", "põe o telemóvel em não incomodar", "silencia as notificações", "não quero ser incomodado", "ativa o modo não incomodar", "põe o não incomodar", "liga o modo não incomodar", "bloqueia as notificações"]] + \
    [(u, {"on": False}) for u in ["desativa o não incomodar", "desliga o não incomodar", "tira o não incomodar", "desativa o modo não incomodar", "sai do modo não incomodar", "volta a ativar as notificações", "desliga o modo não incomodar", "ativa as notificações", "acaba com o não incomodar", "tira o modo não incomodar"]]
TOWNS = ["lisboa", "coimbra", "braga", "faro", "aveiro", "évora", "funchal", "setúbal", "viseu", "são paulo"]
MESSAGE_TEXT = ["chego atrasado", "estou a caminho", "liga-me quando puderes", "já estou em casa", "vemo-nos logo à noite", "parabéns", "o jantar está pronto", "esqueci-me das chaves", "compra pão", "obrigado por tudo", "estou na estação", "encontramo-nos amanhã", "ligo-te mais tarde", "não te esqueças da reunião", "chego daqui a dez minutos"]
INCOMPLETE["send_message"] = ["manda uma mensagem para {name}", "escreve para {name}", "envia uma mensagem para {name}", "manda um whatsapp para {name}", "manda um sms para {name}", "escreve uma mensagem para {name}"]
ANSWER["send_message"] = ["{text}", "que {text}", "diz-lhe que {text}", "escreve que {text}", "põe que {text}"]
FOLLOW["get_weather"] = ["e {day}", "e {day}?", "e em {place}", "e em {place}?", "e {day} em {place}"]
