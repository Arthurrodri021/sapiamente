"""Gera os ícones Lottie autorais (64x64, 60fps) nas cores da marca Sapiamente.

Ícones: gift, dart, wave, masks, mail, moon, sun, stopwatch, lock e as medalhas das
divisões da Liga (league-bronze, -prata, -ouro, -safira, -rubi, -diamante) e search (lupa).
Uso: python scripts/lottie/gerar_icones.py frontend/src/assets/lottie [nome ...]
"""
import json, sys, os, math

OUT = sys.argv[1]
ONLY = set(sys.argv[2:])

def rgb(h):
    h = h.lstrip('#')
    return [round(int(h[i:i+2], 16) / 255, 3) for i in (0, 2, 4)] + [1]

CORAL, CORAL_D = rgb('#FF6B5E'), rgb('#E24B3E')
GOLD, GOLD_D = rgb('#FFC53D'), rgb('#E0A013')
LIME, LIME_D = rgb('#B7F23D'), rgb('#8AD019')
TEAL, TEAL_D = rgb('#0FB7A6'), rgb('#0A8C7E')
INK = rgb('#062421')
WHITE = [1, 1, 1, 1]
STEEL = rgb('#9FB5B1')
VIOLET, VIOLET_D = rgb('#8B7CF6'), rgb('#6A59E0')
PAPER = rgb('#F4F7F6')

EASE = {"i": {"x": [0.4], "y": [1]}, "o": {"x": [0.6], "y": [0]}}

def st(v):
    return {"a": 0, "k": v}

def an(keys, dims=1):
    """keys: [(t, value)]. value escalar ou lista."""
    out = []
    for i, (t, v) in enumerate(keys):
        k = {"t": t, "s": v if isinstance(v, list) else [v]}
        if i < len(keys) - 1:
            n = len(k["s"])
            k["i"] = {"x": [0.4] * n, "y": [1] * n}
            k["o"] = {"x": [0.6] * n, "y": [0] * n}
        out.append(k)
    return {"a": 1, "k": out}

def tr(p=(0, 0), a=(0, 0), s=(100, 100), r=0, o=100):
    return {"ty": "tr", "p": st(list(p)), "a": st(list(a)), "s": st(list(s)), "r": st(r), "o": st(o),
            "sk": st(0), "sa": st(0)}

def fill(c, o=100):
    return {"ty": "fl", "c": st(c), "o": st(o), "r": 1}

def stroke(c, w, o=100):
    return {"ty": "st", "c": st(c), "o": st(o), "w": st(w), "lc": 2, "lj": 2}

def rect(p, s, r=0):
    return {"ty": "rc", "p": st(list(p)), "s": st(list(s)), "r": st(r), "d": 1}

def ell(p, s):
    return {"ty": "el", "p": st(list(p)), "s": st(list(s)), "d": 1}

def path(pts, closed=True):
    z = [[0, 0]] * len(pts)
    return {"ty": "sh", "ks": st({"i": z, "o": z, "v": [list(p) for p in pts], "c": closed})}

def group(name, items, t=None):
    return {"ty": "gr", "nm": name, "it": items + [t or tr()]}

def layer(ind, name, shapes, p=(32, 32), a=(0, 0), s=None, r=None, o=None, op=90, parent=None):
    ks = {
        "o": o if o is not None else st(100),
        "r": r if r is not None else st(0),
        "p": p if isinstance(p, dict) else st(list(p) + [0]),
        "a": st(list(a) + [0]),
        "s": s if s is not None else st([100, 100, 100]),
    }
    lay = {"ddd": 0, "ind": ind, "ty": 4, "nm": name, "sr": 1, "ks": ks, "ao": 0,
           "shapes": shapes, "ip": 0, "op": op, "st": 0}
    if parent:
        lay["parent"] = parent
    return lay

def comp(name, layers, op):
    return {"v": "5.7.4", "fr": 60, "ip": 0, "op": op, "w": 64, "h": 64, "nm": name, "ddd": 0,
            "assets": [], "layers": layers}

def sparkle(cx, cy, size, color):
    h = size / 2
    q = size / 7
    return path([(cx, cy - h), (cx + q, cy - q), (cx + h, cy), (cx + q, cy + q),
                 (cx, cy + h), (cx - q, cy + q), (cx - h, cy), (cx - q, cy - q)])

# ── 1. Presente ───────────────────────────────────────────────────────────────
def gift():
    op = 90
    # Faíscas: cada uma cresce e some, defasadas, logo após a tampa saltar.
    spark_layers = []
    for idx, (x, y, sz, t0, color) in enumerate([
        (14, 14, 9, 10, GOLD), (50, 11, 11, 16, LIME), (54, 26, 7, 24, GOLD)]):
        spark_layers.append(layer(
            10 + idx, f"faisca{idx}", [group("f", [sparkle(0, 0, sz, color), fill(color)])],
            p=(x, y),
            s=an([(0, [0, 0, 100]), (t0, [0, 0, 100]), (t0 + 10, [110, 110, 100]),
                  (t0 + 22, [0, 0, 100]), (op, [0, 0, 100])]),
            r=an([(t0, 0), (t0 + 22, 90)]), op=op))
    # Tampa (com laço): salta e balança; âncora no centro da base da tampa.
    lid = layer(2, "tampa", [
        group("laco-esq", [ell((-5, -7), (10, 7)), fill(GOLD), stroke(GOLD_D, 1.2)],
              tr(r=-28)),
        group("laco-dir", [ell((5, -7), (10, 7)), fill(GOLD), stroke(GOLD_D, 1.2)],
              tr(r=28)),
        group("no", [ell((0, -6), (5, 5)), fill(GOLD_D)]),
        group("fita-tampa", [rect((0, -0.5), (7, 9), 0.5), fill(GOLD)]),
        group("tampa", [rect((0, 0), (40, 10), 2.5), fill(CORAL), stroke(CORAL_D, 1.5)]),
    ], p=an([(0, [32, 31, 0]), (8, [32, 31, 0]), (16, [32, 24, 0]), (26, [32, 31, 0]),
              (32, [32, 28, 0]), (38, [32, 31, 0]), (op, [32, 31, 0])]),
        a=(0, 4),
        r=an([(8, 0), (16, -9), (26, 5), (32, -3), (38, 0)]), op=op)
    # Caixa: amassa no impulso e na aterrissagem (âncora na base).
    box = layer(3, "caixa", [
        group("fita", [rect((0, -12), (7, 24), 0.5), fill(GOLD)]),
        group("sombra", [rect((-11, -12), (6, 24), 2), fill(CORAL_D, 35)]),
        group("caixa", [rect((0, -12), (34, 24), 3), fill(CORAL), stroke(CORAL_D, 1.5)]),
    ], p=(32, 58),
        s=an([(0, [100, 100, 100]), (6, [106, 92, 100]), (14, [97, 104, 100]),
              (26, [104, 95, 100]), (34, [100, 100, 100]), (op, [100, 100, 100])]), op=op)
    shadow = layer(4, "chao", [group("s", [ell((0, 0), (36, 5)), fill(INK, 14)])], p=(32, 59), op=op)
    return comp("presente", spark_layers + [lid, box, shadow], op)

# ── 2. Dardo no alvo ──────────────────────────────────────────────────────────
def dart():
    op = 120
    cx, cy = 28, 36
    hit = 18
    # Onda de impacto saindo do centro do alvo.
    ping = layer(5, "onda", [group("o", [ell((0, 0), (46, 46)), stroke(CORAL, 3)])], p=(cx, cy),
                 o=an([(0, 0), (hit, 0), (hit + 1, 70), (hit + 40, 0), (op, 0)]),
                 s=an([(hit, [90, 90, 100]), (hit + 40, [140, 140, 100])]), op=op)
    # Dardo: desenhado apontando para a esquerda, ponta em (0,0); gira -45° (vem do canto superior direito).
    dart_shapes = [
        group("ponta", [path([(0, 0), (7, -1.6), (7, 1.6)]), fill(STEEL), stroke(INK, 0.8)]),
        group("corpo", [rect((12, 0), (10, 4.4), 1.6), fill(GOLD), stroke(GOLD_D, 0.9)]),
        group("haste", [rect((21, 0), (8, 1.8), 0.9), fill(INK)]),
        group("pena-sup", [path([(23, -0.6), (31, -0.6), (32, -7)]), fill(LIME), stroke(LIME_D, 0.9)]),
        group("pena-inf", [path([(23, 0.6), (31, 0.6), (32, 7)]), fill(LIME), stroke(LIME_D, 0.9)]),
    ]
    dart_l = layer(1, "dardo", dart_shapes,
                   p=an([(0, [cx + 34, cy - 34, 0]), (hit, [cx + 1, cy - 1, 0]), (op, [cx + 1, cy - 1, 0])]),
                   r=an([(0, -45), (hit, -45), (hit + 4, -37), (hit + 8, -52), (hit + 12, -41),
                         (hit + 16, -47), (hit + 20, -45), (op, -45)]),
                   o=an([(0, 0), (3, 100), (100, 100), (114, 0), (op, 0)]), op=op)
    # Alvo: anéis concêntricos; "recebe" o impacto com um pulso.
    rings = []
    for d, c in [(10, CORAL), (20, WHITE), (30, CORAL), (40, WHITE), (50, CORAL)]:
        rings.append(group(f"anel{d}", [ell((0, 0), (d, d)), fill(c)]))
    board = layer(3, "alvo", rings + [group("contorno", [ell((0, 0), (50, 50)), stroke(CORAL_D, 1.6)])],
                  p=(cx, cy),
                  s=an([(0, [100, 100, 100]), (hit, [100, 100, 100]), (hit + 5, [106, 106, 100]),
                        (hit + 14, [100, 100, 100]), (op, [100, 100, 100])]), op=op)
    stand = layer(4, "base", [group("pe", [path([(cx - 12, 62), (cx, 50), (cx + 12, 62)], closed=False),
                                           stroke(INK, 2.4, 40)])], p=(0, 0), op=op)
    return comp("dardo", [dart_l, ping, board, stand], op)

# ── 3. Mão acenando ───────────────────────────────────────────────────────────
def wave():
    op = 90
    def finger(x, length, rot=0):
        return group(f"dedo{x}", [rect((0, -length / 2), (5, length), 2.5), fill(GOLD), stroke(GOLD_D, 1.3)],
                     tr(p=(x, -17), r=rot))
    hand = [
        group("palma", [rect((0, -11), (20, 20), 7), fill(GOLD), stroke(GOLD_D, 1.3)]),
        group("polegar", [rect((0, -5.5), (5.5, 13), 2.75), fill(GOLD), stroke(GOLD_D, 1.3)],
              tr(p=(-9, -9), r=-48)),
        finger(-7.2, 11, -6), finger(-2.4, 14), finger(2.4, 15), finger(7.2, 13, 6),
    ]
    hand_l = layer(1, "mao", hand, p=(30, 56),
                   r=an([(0, -12), (10, 16), (20, -12), (30, 16), (40, -8), (50, 4), (58, 0), (op, 0)]),
                   op=op)
    marks = []
    for idx, (x1, y1, x2, y2, t0) in enumerate([(49, 14, 54, 10, 6), (52, 22, 58, 20, 12)]):
        marks.append(layer(5 + idx, f"risco{idx}", [group("r", [path([(x1, y1), (x2, y2)], closed=False),
                                                                stroke(TEAL, 2.6)])], p=(0, 0),
                           o=an([(0, 0), (t0, 0), (t0 + 6, 100), (t0 + 26, 100), (t0 + 36, 0), (op, 0)]),
                           op=op))
    return comp("aceno", [hand_l] + marks, op)



def arc_pts(cx, cy, r, a0, a1, n=24):
    """Pontos de um arco (graus; 0 = direita, sentido horário na tela)."""
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)),
             cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]

# ── 4. Máscaras (escolher avatar) ─────────────────────────────────────────────
def masks():
    op = 120
    def mask(color, dark, happy):
        face = group("rosto", [ell((0, 0), (24, 28)), fill(color), stroke(dark, 1.6)])
        eye_l = group("olho-e", [ell((-5.5, -4), (6, 3.6)), fill(INK)], tr(r=12 if happy else -12))
        eye_r = group("olho-d", [ell((5.5, -4), (6, 3.6)), fill(INK)], tr(r=-12 if happy else 12))
        # Boca: sorriso (arco para baixo) ou tristeza (arco para cima).
        mouth_pts = arc_pts(0, 2, 7, 20, 160) if happy else arc_pts(0, 13, 7, 200, 340)
        mouth = group("boca", [path(mouth_pts, closed=False), stroke(INK, 2.2)])
        return [eye_l, eye_r, mouth, face]
    back = layer(2, "mascara-tras", mask(VIOLET, VIOLET_D, False), p=(40, 28),
                 r=an([(0, 16), (30, 24), (60, 16), (90, 24), (op, 16)]),
                 s=an([(0, [92, 92, 100]), (60, [96, 96, 100]), (op, [92, 92, 100])]), op=op)
    front = layer(1, "mascara-frente", mask(LIME, LIME_D, True), p=(24, 36),
                  r=an([(0, -12), (30, -4), (60, -12), (90, -4), (op, -12)]),
                  s=an([(0, [100, 100, 100]), (60, [104, 104, 100]), (op, [100, 100, 100])]), op=op)
    spark = layer(3, "faisca", [group("f", [sparkle(0, 0, 9, GOLD), fill(GOLD)])], p=(53, 50),
                  s=an([(0, [0, 0, 100]), (40, [0, 0, 100]), (52, [110, 110, 100]), (70, [0, 0, 100]),
                        (op, [0, 0, 100])]), op=op)
    return comp("mascaras", [front, back, spark], op)

# ── 5. Envelope com cartão (resumo por e-mail) ────────────────────────────────
def mail():
    op = 120
    cy = 42           # centro do envelope
    top = cy - 14     # borda de cima (dobra da aba)
    body = [group("corpo", [rect((0, 0), (42, 28), 3), fill(TEAL), stroke(TEAL_D, 1.6)])]
    pocket = [group("bolso", [path([(-21, -12), (0, 3), (21, -12), (21, 13), (-21, 13)]),
                              fill(TEAL), stroke(TEAL_D, 1.6)]),
              group("dobra", [path([(-21, 13), (-4, 0)], closed=False), stroke(TEAL_D, 1.4)]),
              group("dobra2", [path([(21, 13), (4, 0)], closed=False), stroke(TEAL_D, 1.4)])]
    flap_shape = [group("aba", [path([(-21, 0), (21, 0), (0, 16)]), fill(TEAL_D), stroke(TEAL_D, 1.6)])]
    # Aba fechada (por cima) some ao abrir; aba aberta (atrás do cartão) cresce para cima.
    flap_closed = layer(1, "aba-fechada", flap_shape, p=(32, top),
                        s=an([(0, [100, 100, 100]), (10, [100, 100, 100]), (20, [100, 0, 100]),
                              (98, [100, 0, 100]), (108, [100, 100, 100]), (op, [100, 100, 100])]), op=op)
    flap_open = layer(5, "aba-aberta", flap_shape, p=(32, top),
                      s=an([(0, [100, 0, 100]), (20, [100, 0, 100]), (30, [100, -100, 100]),
                            (90, [100, -100, 100]), (98, [100, 0, 100]), (op, [100, 0, 100])]), op=op)
    bars = []
    for i, (x, hgt, c) in enumerate([(-7, 7, LIME), (0, 11, TEAL), (7, 5, GOLD)]):
        bars.append(group(f"barra{i}", [rect((x, 5 - hgt / 2), (4.5, hgt), 1), fill(c)]))
    card = layer(3, "cartao", bars + [
        group("linha", [rect((-4, -6), (14, 2.4), 1.2), fill(INK, 35)]),
        group("cartao", [rect((0, 0), (30, 24), 3), fill(PAPER), stroke(INK, 1, 25)]),
    ], p=an([(0, [32, cy + 1, 0]), (26, [32, cy + 1, 0]), (46, [32, cy - 16, 0]),
             (86, [32, cy - 16, 0]), (100, [32, cy + 1, 0]), (op, [32, cy + 1, 0])]), op=op)
    back = layer(4, "fundo", body, p=(32, cy), op=op)
    front = layer(2, "frente", pocket, p=(32, cy), op=op)
    return comp("envelope", [flap_closed, front, card, back, flap_open], op)

# ── 6. Lua (modo escuro) ──────────────────────────────────────────────────────
def moon():
    op = 150
    # Crescente: arco externo (r=15) menos um círculo deslocado (r=12.5), amostrado em pontos.
    R, r2, ox, oy = 15.0, 12.5, -7.0, -5.0
    def inside_inner(px, py):
        return (px - ox) ** 2 + (py - oy) ** 2 < r2 ** 2
    ring = arc_pts(0, 0, R, 0, 360, 240)[:-1]
    # Gira a lista para começar logo depois de um trecho "dentro" — o arco externo fica contínuo.
    k = next(i for i in range(len(ring)) if inside_inner(*ring[i - 1]) and not inside_inner(*ring[i]))
    ring = ring[k:] + ring[:k]
    outer = [p for p in ring if not inside_inner(*p)]
    a0 = math.degrees(math.atan2(outer[-1][1] - oy, outer[-1][0] - ox))
    a1 = math.degrees(math.atan2(outer[0][1] - oy, outer[0][0] - ox))
    if a1 > a0:
        a1 -= 360
    inner = arc_pts(ox, oy, r2, a0, a1, 80)
    crescent = group("lua", [path(outer + inner), fill(GOLD), stroke(GOLD_D, 1.4)])
    moon_l = layer(1, "lua", [crescent], p=(34, 32), r=an([(0, -10), (75, 8), (op, -10)]), op=op)
    stars = []
    for idx, (x, y, sz, t0, c) in enumerate([(13, 16, 11, 0, TEAL), (53, 13, 9, 40, GOLD), (51, 51, 10, 80, TEAL)]):
        stars.append(layer(2 + idx, f"estrela{idx}", [group("e", [sparkle(0, 0, sz, c), fill(c)])], p=(x, y),
                           s=an([(0, [55, 55, 100]), (t0, [55, 55, 100]), (t0 + 20, [115, 115, 100]),
                                 (t0 + 40, [55, 55, 100]), (op, [55, 55, 100])]), op=op))
    return comp("lua", [moon_l] + stars, op)

# ── 7. Sol (alto contraste) ───────────────────────────────────────────────────
def sun():
    op = 120
    rays = [group(f"raio{i}", [rect((0, -19), (4.5, 9), 2.25), fill(GOLD), stroke(GOLD_D, 1)], tr(r=i * 45))
            for i in range(8)]
    rays_l = layer(2, "raios", rays, p=(32, 32), r=an([(0, 0), (op, 45)]),
                   s=an([(0, [100, 100, 100]), (30, [110, 110, 100]), (60, [100, 100, 100]),
                         (90, [110, 110, 100]), (op, [100, 100, 100])]), op=op)
    # Disco com metade escura: o "contraste".
    half = [(math.cos(math.radians(a)) * 11, math.sin(math.radians(a)) * 11) for a in range(-90, 91, 6)]
    disc = layer(1, "disco", [
        group("metade", [path(half), fill(INK, 85)]),
        group("disco", [ell((0, 0), (22, 22)), fill(GOLD), stroke(GOLD_D, 1.6)]),
    ], p=(32, 32), op=op)
    return comp("sol", [disc, rays_l], op)

# ── 8. Cronômetro (formato de tempo) ──────────────────────────────────────────
def stopwatch():
    op = 120
    cx, cy = 32, 36
    ticks = []
    for i in range(12):
        lng = 4 if i % 3 == 0 else 2.2
        ticks.append(group(f"marca{i}", [rect((0, -12.5 + lng / 2), (1.6, lng), 0.8), fill(INK, 70)], tr(r=i * 30)))
    face = layer(3, "mostrador", ticks + [
        group("mostrador", [ell((0, 0), (36, 36)), fill(PAPER), stroke(TEAL, 3.4)]),
    ], p=(cx, cy), op=op)
    hand = layer(1, "ponteiro", [
        group("centro", [ell((0, 0), (4.5, 4.5)), fill(INK)]),
        group("ponteiro", [rect((0, -6), (2.2, 13), 1.1), fill(CORAL)]),
    ], p=(cx, cy), r=an([(0, 0), (op, 360)]), op=op)
    button = layer(2, "botao", [
        group("coroa", [rect((0, 0), (8, 5), 1.5), fill(TEAL_D)]),
        group("haste", [rect((0, 4), (3.5, 4), 0.5), fill(TEAL_D)]),
    ], p=an([(0, [cx, cy - 23, 0]), (4, [cx, cy - 21, 0]), (10, [cx, cy - 23, 0]), (op, [cx, cy - 23, 0])]), op=op)
    side = layer(4, "lateral", [group("l", [rect((0, 0), (5, 3.5), 1), fill(TEAL_D)], tr(r=45))],
                 p=(cx + 15, cy - 15), op=op)
    return comp("cronometro", [hand, button, face, side], op)

# ── 9. Cadeado (conteúdo Premium) ─────────────────────────────────────────────
def lock():
    op = 120
    body = [
        group("fechadura", [path([(-1.6, 1), (1.6, 1), (2.2, 7), (-2.2, 7)]), fill(INK)]),
        group("buraco", [ell((0, 0), (6, 6)), fill(INK)]),
        group("corpo", [rect((0, 2), (30, 24), 5), fill(GOLD), stroke(GOLD_D, 1.6)]),
    ]
    shackle_pts = [(-9, 4)] + arc_pts(0, -6, 9, 180, 360, 24) + [(9, 4)]
    shackle = layer(2, "alca", [group("alca", [path(shackle_pts, closed=False), stroke(STEEL, 4.6)])],
                    p=an([(0, [32, 32, 0]), (40, [32, 32, 0]), (46, [32, 28, 0]), (54, [32, 32, 0]),
                          (op, [32, 32, 0])]), op=op)
    body_l = layer(1, "corpo", body, p=(32, 42), op=op)
    # O conjunto balança, pendurado num pivô na base do corpo (camada nula, ty=3).
    holder = {"ddd": 0, "ind": 10, "ty": 3, "nm": "pivo", "sr": 1,
              "ks": {"o": st(100), "r": an([(0, 0), (6, -9), (12, 8), (18, -6), (24, 4), (30, 0), (op, 0)]),
                     "p": st([32, 55, 0]), "a": st([32, 55, 0]), "s": st([100, 100, 100])},
              "ao": 0, "ip": 0, "op": op, "st": 0}
    body_l["parent"] = 10
    shackle["parent"] = 10
    return comp("cadeado", [body_l, shackle, holder], op)

ICONS = {
    "gift": gift, "dart": dart, "wave": wave, "masks": masks, "mail": mail,
    "moon": moon, "sun": sun, "stopwatch": stopwatch, "lock": lock,
}


# ── 10. Medalhas das divisões da Liga ─────────────────────────────────────────
# Uma por divisão (Bronze → Diamante). Metais têm estrela; as pedras (Safira, Rubi, Diamante)
# têm uma gema lapidada. A medalha balança presa à fita e uma faísca pisca.
TIERS = {
    "league-bronze":   ("#D08A4E", "#9C5A26", "#F2C7A0", "star"),
    "league-prata":    ("#C9D3D9", "#8696A0", "#F4F7F9", "star"),
    "league-ouro":     ("#FFC53D", "#E0A013", "#FFE7A3", "star"),
    "league-safira":   ("#3B82F6", "#1D4ED8", "#BFDBFE", "gem"),
    "league-rubi":     ("#F0435A", "#B4162E", "#FECDD3", "gem"),
    "league-diamante": ("#5FD4F0", "#1A9BC0", "#E6FAFF", "gem"),
}

def star_pts(r_out, r_in, n=5):
    pts = []
    for i in range(n * 2):
        r = r_out if i % 2 == 0 else r_in
        a = math.radians(-90 + i * 180 / n)
        pts.append((r * math.cos(a), r * math.sin(a)))
    return pts

def league_medal(color, dark, light, emblem):
    op = 120
    c, d, l = rgb(color), rgb(dark), rgb(light)
    if emblem == "star":
        mark = [group("estrela", [path(star_pts(7.5, 3.3)), fill(l), stroke(d, 1)])]
    else:
        # Gema: coroa (trapézio) + pavilhão (triângulo) + facetas.
        mark = [
            group("faceta1", [path([(-3, -3), (0, 7)], closed=False), stroke(d, 0.9)]),
            group("faceta2", [path([(3, -3), (0, 7)], closed=False), stroke(d, 0.9)]),
            group("faceta3", [path([(-7, -3), (7, -3)], closed=False), stroke(d, 0.9)]),
            group("gema", [path([(-4, -7), (4, -7), (7.5, -3), (0, 7.5), (-7.5, -3)]), fill(l), stroke(d, 1.1)]),
        ]
    disc = mark + [
        group("aro-interno", [ell((0, 0), (19, 19)), stroke(d, 1, 60)]),
        group("disco", [ell((0, 0), (25, 25)), fill(c), stroke(d, 1.6)]),
    ]
    ribbon = [
        group("fita-e", [path([(-9, -26), (-2, -26), (3, -9), (-3, -9)]), fill(TEAL), stroke(TEAL_D, 1)]),
        group("fita-d", [path([(2, -26), (9, -26), (3, -9), (-3, -9)]), fill(LIME), stroke(LIME_D, 1)]),
    ]
    # Tudo pendurado num pivô no alto da fita (camada nula) que balança.
    pivot = {"ddd": 0, "ind": 10, "ty": 3, "nm": "pivo", "sr": 1,
             "ks": {"o": st(100), "r": an([(0, -12), (30, 12), (60, -12), (90, 12), (op, -12)]),
                    "p": st([32, 8, 0]), "a": st([0, 0, 0]), "s": st([100, 100, 100])},
             "ao": 0, "ip": 0, "op": op, "st": 0}
    medal = layer(1, "medalha", disc, p=(0, 30), op=op, parent=10)
    fita = layer(2, "fita", ribbon, p=(0, 30), op=op, parent=10)
    spark = layer(3, "faisca", [group("f", [sparkle(0, 0, 9, GOLD), fill(GOLD)])], p=(41, 36),
                  s=an([(0, [0, 0, 100]), (50, [0, 0, 100]), (62, [110, 110, 100]), (78, [0, 0, 100]),
                        (op, [0, 0, 100])]), op=op)
    return comp("divisao", [spark, medal, fita, pivot], op)

for _name, (_c, _d, _l, _e) in TIERS.items():
    ICONS[_name] = (lambda c=_c, d=_d, l=_l, e=_e: league_medal(c, d, l, e))



# ── 11. Lupa (busca sem resultado) ────────────────────────────────────────────
def search():
    op = 120
    lens = layer(1, "lupa", [
        group("brilho", [path(arc_pts(-1, -1, 6.5, 200, 260, 10), closed=False), stroke(WHITE, 2.2, 90)]),
        group("cabo", [rect((0, 0), (5.5, 14), 2.75), fill(TEAL_D)], tr(p=(12, 12), r=-45)),
        group("vidro", [ell((0, 0), (22, 22)), fill(rgb('#CFF5EF')), stroke(TEAL, 3.4)]),
    ], p=an([(0, [28, 30, 0]), (30, [36, 26, 0]), (60, [30, 34, 0]), (90, [24, 26, 0]), (op, [28, 30, 0])]),
        r=an([(0, 0), (30, 8), (60, -6), (90, 6), (op, 0)]), op=op)
    dots = []
    for idx, (x, y, t0) in enumerate([(14, 50, 10), (50, 50, 40), (52, 14, 70)]):
        dots.append(layer(2 + idx, f"ponto{idx}", [group("p", [ell((0, 0), (5, 5)), fill(LIME)])], p=(x, y),
                          s=an([(0, [40, 40, 100]), (t0, [40, 40, 100]), (t0 + 15, [120, 120, 100]),
                                (t0 + 30, [40, 40, 100]), (op, [40, 40, 100])]), op=op))
    return comp("lupa", [lens] + dots, op)

ICONS["search"] = search


os.makedirs(OUT, exist_ok=True)
for name, fn in ICONS.items():
    if ONLY and name not in ONLY:
        continue
    with open(os.path.join(OUT, f"{name}.json"), "w", encoding="utf-8") as f:
        json.dump(fn(), f, separators=(",", ":"))
    print(name, os.path.getsize(os.path.join(OUT, f"{name}.json")), "bytes")
