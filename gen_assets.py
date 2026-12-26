"""Генерирует текстуры/модели блоков мода и логотип. Запуск: python tools/gen_assets.py"""
import json, math, random
from pathlib import Path
from PIL import Image, ImageDraw

import sys
RES = Path(sys.argv[1]).resolve()
TEX = RES / "assets/scptycoon/textures/block"
random.seed(7)

def noise(img, amt):
    px = img.load()
    for x in range(img.width):
        for y in range(img.height):
            r, g, b, a = px[x, y]
            d = random.randint(-amt, amt)
            px[x, y] = (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), a)

def steel():
    im = Image.new("RGBA", (16, 16), (92, 96, 102, 255)); noise(im, 6); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(52, 55, 60, 255))
    d.rectangle([1, 1, 14, 14], outline=(118, 122, 130, 255))
    for x, y in [(2, 2), (13, 2), (2, 13), (13, 13)]:
        im.putpixel((x, y), (160, 165, 172, 255))
    return im

def concrete():
    im = Image.new("RGBA", (16, 16), (108, 108, 106, 255)); noise(im, 9); d = ImageDraw.Draw(im)
    d.line([0, 8, 15, 8], fill=(80, 80, 79, 255)); d.line([8, 0, 8, 7], fill=(80, 80, 79, 255)); d.line([4, 9, 4, 15], fill=(80, 80, 79, 255))
    return im

def hazard():
    im = Image.new("RGBA", (16, 16)); px = im.load()
    for x in range(16):
        for y in range(16):
            px[x, y] = (226, 182, 22, 255) if ((x + y) // 4) % 2 == 0 else (28, 28, 30, 255)
    noise(im, 5); return im

def console():
    im = Image.new("RGBA", (16, 16), (34, 36, 40, 255)); noise(im, 4); d = ImageDraw.Draw(im)
    d.rectangle([2, 2, 13, 10], fill=(6, 14, 10, 255), outline=(70, 74, 80, 255))
    for i, w in enumerate([8, 5, 9, 6]):
        d.line([3, 3 + i * 2, 3 + w, 3 + i * 2], fill=(60, 220, 110, 255))
    for i in range(4): d.point((3 + i * 2, 12), fill=(200, 40, 30, 255) if i == 0 else (90, 94, 100, 255))
    d.rectangle([9, 12, 13, 13], fill=(70, 74, 80, 255))
    return im

def terminal():
    im = Image.new("RGBA", (16, 16), (30, 34, 42, 255)); noise(im, 4); d = ImageDraw.Draw(im)
    d.rectangle([2, 2, 13, 11], fill=(8, 16, 32, 255), outline=(70, 80, 96, 255))
    pts = [(3, 9), (5, 6), (7, 8), (9, 4), (12, 5)]
    d.line(pts, fill=(90, 180, 255, 255))
    d.line([3, 10, 12, 10], fill=(40, 80, 130, 255))
    d.rectangle([5, 13, 10, 14], fill=(70, 80, 96, 255))
    return im

def cell():
    im = steel(); d = ImageDraw.Draw(im)
    d.rectangle([4, 3, 11, 12], fill=(14, 14, 16, 255), outline=(150, 28, 22, 255))
    d.line([5, 5, 10, 5], fill=(40, 40, 44, 255)); d.line([5, 8, 10, 8], fill=(40, 40, 44, 255))
    d.rectangle([7, 13, 8, 14], fill=(200, 40, 30, 255))
    return im

def light():
    im = Image.new("RGBA", (16, 16), (250, 238, 190, 255)); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(70, 72, 76, 255)); d.rectangle([1, 1, 14, 14], outline=(180, 170, 130, 255))
    d.line([8, 1, 8, 14], fill=(255, 252, 230, 255)); return im

def camera():
    im = Image.new("RGBA", (16, 16), (40, 42, 48, 255)); noise(im, 4); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(20, 20, 24, 255)); d.ellipse([4, 4, 11, 11], fill=(10, 10, 14, 255), outline=(90, 94, 100, 255))
    d.ellipse([6, 6, 9, 9], fill=(190, 40, 30, 255)); d.point((13, 2), fill=(255, 60, 50, 255)); return im

def airlock():
    im = Image.new("RGBA", (16, 16), (70, 76, 84, 255)); noise(im, 5); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(30, 32, 36, 255)); d.rectangle([2, 2, 13, 13], outline=(110, 116, 124, 255))
    d.line([8, 2, 8, 13], fill=(30, 32, 36, 255)); d.rectangle([6, 7, 7, 9], fill=(220, 180, 30, 255)); d.rectangle([9, 7, 10, 9], fill=(220, 180, 30, 255)); return im

def monitor():
    im = Image.new("RGBA", (16, 16), (26, 28, 32, 255)); d = ImageDraw.Draw(im)
    d.rectangle([1, 1, 14, 14], fill=(8, 18, 14, 255), outline=(60, 64, 70, 255))
    d.line([2, 11, 5, 8], fill=(60, 220, 110, 255)); d.line([5, 8, 8, 10], fill=(60, 220, 110, 255)); d.line([8, 10, 13, 4], fill=(60, 220, 110, 255))
    d.rectangle([3, 3, 6, 4], fill=(200, 60, 40, 255)); return im

def panel():
    im = Image.new("RGBA", (16, 16), (40, 44, 50, 255)); noise(im, 4); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(22, 24, 28, 255))
    for i, c in enumerate([(210, 50, 40), (230, 190, 40), (60, 200, 100), (60, 130, 220)]):
        d.rectangle([2 + i * 3, 3, 3 + i * 3, 4], fill=c + (255,)); d.rectangle([2 + i * 3, 7, 3 + i * 3, 8], fill=c + (255,))
    d.rectangle([2, 11, 13, 13], fill=(14, 22, 18, 255)); d.line([3, 12, 9, 12], fill=(60, 220, 110, 255)); return im

def lift():
    im = Image.new("RGBA", (16, 16), (60, 64, 70, 255)); noise(im, 4); d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], outline=(220, 180, 30, 255)); d.rectangle([2, 2, 13, 13], outline=(30, 32, 36, 255))
    d.polygon([(8, 3), (12, 7), (4, 7)], fill=(230, 230, 235, 255)); d.polygon([(8, 13), (12, 9), (4, 9)], fill=(230, 230, 235, 255)); return im

BLOCKS = {  # name: (texture fn, parent-type)
    "steel_plate": (steel, "all"), "reinforced_concrete": (concrete, "all"), "hazard_stripes": (hazard, "all"),
    "industrial_light": (light, "all"), "director_console": (console, "col"),
    "research_terminal": (terminal, "col"), "containment_cell": (cell, "col"), "security_camera": (camera, "all"),
    "airlock_door": (airlock, "all"), "monitor": (monitor, "col"), "control_panel": (panel, "col"), "lift_pad": (lift, "col"),
}
NAMES = {
    "steel_plate": ("Steel Plate", "Стальная плита"), "reinforced_concrete": ("Reinforced Concrete", "Армированный бетон"),
    "hazard_stripes": ("Hazard Stripes", "Предупреждающие полосы"), "industrial_light": ("Industrial Light", "Промышленный светильник"),
    "director_console": ("Director Console", "Консоль Директора"), "research_terminal": ("Research Terminal", "Исследовательский терминал"),
    "containment_cell": ("Containment Cell", "Камера содержания"), "security_camera": ("Security Camera", "Камера наблюдения"), "airlock_door": ("Airlock Door", "Герметичный шлюз"),
    "monitor": ("Monitor", "Монитор наблюдения"), "control_panel": ("Cell Control Panel", "Пульт управления камерой"), "lift_pad": ("Lift Pad", "Площадка лифта"),
}

def write(p, obj):
    p.parent.mkdir(parents=True, exist_ok=True); p.write_text(json.dumps(obj, indent=2, ensure_ascii=False), encoding="utf-8")

for n, (fn, kind) in BLOCKS.items():
    TEX.mkdir(parents=True, exist_ok=True)
    fn().save(TEX / f"{n}.png")
    write(RES / f"assets/scptycoon/blockstates/{n}.json", {"variants": {"": {"model": f"scptycoon:block/{n}"}}})
    if kind == "all":
        model = {"parent": "minecraft:block/cube_all", "textures": {"all": f"scptycoon:block/{n}"}}
    else:
        model = {"parent": "minecraft:block/cube_column", "textures": {"end": "scptycoon:block/steel_plate", "side": f"scptycoon:block/{n}"}}
    write(RES / f"assets/scptycoon/models/block/{n}.json", model)
    write(RES / f"assets/scptycoon/models/item/{n}.json", {"parent": f"scptycoon:block/{n}"})
    write(RES / f"data/scptycoon/loot_tables/blocks/{n}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"scptycoon:{n}"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})

lang_en = {f"block.scptycoon.{n}": v[0] for n, v in NAMES.items()}
lang_ru = {f"block.scptycoon.{n}": v[1] for n, v in NAMES.items()}
lang_en["item.scptycoon.containment_beacon"] = "Containment Beacon"; lang_ru["item.scptycoon.containment_beacon"] = "Маяк содержания"
for k, a, b in (("scp", "Anomaly", "Аномалия"), ("staff", "Foundation Staff", "Сотрудник Фонда"), ("helicopter", "Transport Helicopter", "Транспортный вертолёт")):
    lang_en["entity.scptycoon." + k] = a; lang_ru["entity.scptycoon." + k] = b
lang_en["key.scptycoon.console"] = "Open Director Console"; lang_ru["key.scptycoon.console"] = "Открыть консоль Директора"
lang_en["key.categories.scptycoon"] = "SCP: Foundation Tycoon"; lang_ru["key.categories.scptycoon"] = "SCP: Foundation Tycoon"
write(RES / "assets/scptycoon/lang/en_us.json", lang_en); write(RES / "assets/scptycoon/lang/ru_ru.json", lang_ru)

# ---------- логотип ----------
def logo(size=512, color=(255, 255, 255, 255)):
    S = size * 4; im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im); c = S / 2
    def ring(r, w, a0=0, a1=360):
        bb = [c - r * S, c - r * S, c + r * S, c + r * S]
        d.arc(bb, a0, a1, fill=color, width=int(w * S))
    ring(0.46, 0.055)
    angs = [-90, 30, 150]
    # внутреннее кольцо с тремя разрывами
    for i in range(3):
        a = angs[i] + 20; b = angs[(i + 1) % 3] - 20
        if b < a: b += 360
        ring(0.30, 0.045, a, b)
    for a in angs:
        t = math.radians(a)
        ux, uy = math.cos(t), math.sin(t); px, py = -uy, ux
        def pt(r, off): return (c + (ux * r + px * off) * S, c + (uy * r + py * off) * S)
        d.polygon([pt(0.12, 0), pt(0.30, 0.095), pt(0.30, -0.095)], fill=color)  # наконечник
        d.polygon([pt(0.30, 0.025), pt(0.46, 0.025), pt(0.46, -0.025), pt(0.30, -0.025)], fill=color)  # ножка
    return im.resize((size, size), Image.LANCZOS)

(RES / "assets/scptycoon").mkdir(parents=True, exist_ok=True)
bg = Image.new("RGBA", (512, 512), (14, 14, 16, 255)); bg.alpha_composite(logo(400, (230, 40, 30, 255)), (56, 56))
bg.save(RES / "assets/scptycoon/icon.png")
print("assets ok")


# ---------- текстуры существ (раскладка 64x32 для гуманоидной модели) ----------
ENT = RES / "assets/scptycoon/textures/entity"; ENT.mkdir(parents=True, exist_ok=True)
(RES / "assets/scptycoon/textures/item").mkdir(parents=True, exist_ok=True)

def biped(skin, body, legs, arms=None, head=None, face=None, hat=None, body_fn=None, seed=1):
    r = random.Random(seed)
    im = Image.new("RGBA", (64, 32), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    arms = arms or body
    def shade(c, n=6):
        v = r.randint(-n, n); return tuple(max(0, min(255, x + v)) for x in c[:3]) + (255,)
    def rect(x1, y1, x2, y2, c, n=6):
        for x in range(x1, x2):
            for y in range(y1, y2): im.putpixel((x, y), shade(c, n))
    rect(0, 0, 32, 16, head or skin)       # голова
    rect(16, 16, 40, 32, body)             # тело
    rect(40, 16, 56, 32, arms)             # рука
    rect(40, 29, 56, 32, skin)             # кисти
    rect(0, 16, 16, 32, legs)              # нога
    if body_fn: body_fn(im, d, r)
    # лицо (8,8)-(16,16)
    if face: face(im, d)
    if hat: hat(im, d)
    return im

def eyes(c, y=12, w=2):
    def f(im, d):
        d.rectangle([9, y, 9 + w - 1, y + 1], fill=c); d.rectangle([14 - w, y, 14, y + 1], fill=c)
    return f

def both(*fs):
    def f(im, d):
        for g in fs: g(im, d)
    return f

def mouth(c, y=14, x1=10, x2=13):
    return lambda im, d: d.line([x1, y, x2, y], fill=c)

def blotch(c, n=40):
    def f(im, d, r):
        for _ in range(n):
            x, y = r.randint(16, 39), r.randint(20, 31); im.putpixel((x, y), c + (255,))
    return f

def cracks(im, d, r):
    for _ in range(40):
        x, y = r.randint(0, 55), r.randint(0, 31)
        if im.getpixel((x, y))[3]: im.putpixel((x, y), (255, r.randint(120, 200), 30, 255))

K = {}
K["scp173"] = biped((178, 164, 134), (170, 156, 126), (160, 146, 118), face=both(eyes((20, 14, 12)), mouth((150, 30, 24), 14, 10, 13), lambda im, d: d.line([9, 9, 9, 15], fill=(150, 30, 24))), body_fn=blotch((150, 40, 30)), seed=2)
K["scp049"] = biped((200, 196, 180), (34, 34, 42), (28, 28, 34), head=(214, 210, 196), face=both(eyes((255, 70, 50), 11), lambda im, d: d.polygon([(11, 12), (13, 12), (12, 16)], fill=(225, 222, 208))),
                    hat=lambda im, d: (d.rectangle([32, 0, 63, 3], fill=(20, 20, 24, 255)), d.rectangle([32, 8, 63, 10], fill=(20, 20, 24, 255)), d.rectangle([40, 0, 47, 7], fill=(20, 20, 24, 255))), seed=3)
K["scp096"] = biped((225, 220, 214), (200, 195, 190), (190, 186, 180), face=both(eyes((20, 16, 14), 11), lambda im, d: d.rectangle([10, 13, 13, 15], fill=(120, 20, 16))), seed=4)
K["scp106"] = biped((24, 28, 24), (30, 32, 28), (26, 28, 24), face=both(eyes((235, 235, 220), 11, 1), mouth((90, 110, 40), 14)), body_fn=blotch((80, 100, 40), 60), seed=5)
K["scp682"] = biped((70, 112, 52), (60, 98, 46), (54, 86, 42), face=both(eyes((255, 50, 30), 11), lambda im, d: d.line([10, 14, 13, 14], fill=(240, 240, 230))), body_fn=blotch((40, 70, 30), 80), seed=6)
K["scp999"] = biped((244, 156, 44), (240, 150, 40), (236, 146, 38), face=both(eyes((20, 14, 10), 11), lambda im, d: d.arc([9, 11, 14, 16], 20, 160, fill=(20, 14, 10))), seed=7)
K["scp131"] = biped((214, 190, 110), (206, 180, 100), (198, 172, 96), face=both(lambda im, d: d.ellipse([9, 10, 11, 12], fill=(250, 250, 250)), lambda im, d: d.ellipse([13, 10, 15, 12], fill=(250, 250, 250)), lambda im, d: d.point((10, 11), fill=(20, 20, 20)), lambda im, d: d.point((14, 11), fill=(20, 20, 20))), seed=8)
K["scp035"] = biped((230, 226, 215), (52, 46, 40), (44, 40, 36), head=(232, 228, 218), face=both(eyes((10, 10, 12), 11, 2), lambda im, d: d.line([10, 14, 13, 14], fill=(30, 20, 20)), lambda im, d: d.point((9, 14), fill=(30, 20, 20))), seed=9)
K["scp457"] = biped((44, 32, 30), (36, 28, 26), (30, 24, 22), face=both(eyes((255, 190, 40), 11), mouth((255, 120, 30), 14)), body_fn=lambda im, d, r: cracks(im, d, r), seed=10)
K["scp939"] = biped((150, 74, 74), (140, 66, 66), (130, 60, 60), face=both(eyes((255, 230, 120), 11, 1), lambda im, d: d.rectangle([9, 13, 14, 15], fill=(230, 220, 210)), lambda im, d: d.line([9, 14, 14, 14], fill=(100, 20, 20))), seed=11)
K["scp1048"] = biped((142, 96, 60), (138, 92, 56), (130, 86, 52), face=both(eyes((10, 8, 6), 11, 1), lambda im, d: d.rectangle([11, 13, 12, 14], fill=(60, 36, 20))), body_fn=lambda im, d, r: d.rectangle([22, 24, 26, 28], fill=(200, 60, 50, 255)), seed=12)
K["scp066"] = biped((120, 132, 152), (110, 122, 142), (100, 112, 132), face=both(eyes((10, 10, 14), 11, 1), mouth((40, 40, 50), 14)), seed=13)
# роли
K["scientist"] = biped((232, 190, 160), (236, 236, 242), (70, 72, 84), arms=(236, 236, 242), face=both(eyes((60, 90, 150), 12, 1), mouth((150, 90, 80), 14)), hat=lambda im, d: d.rectangle([32, 0, 63, 6], fill=(90, 62, 38, 255)), seed=14)
K["guard"] = biped((214, 170, 140), (34, 40, 58), (28, 32, 46), face=both(eyes((30, 30, 30), 12, 1), mouth((120, 70, 60), 14)), hat=lambda im, d: (d.rectangle([32, 0, 63, 3], fill=(16, 18, 26, 255)), d.rectangle([32, 8, 63, 9], fill=(16, 18, 26, 255))), seed=15)
K["dclass"] = biped((222, 180, 150), (238, 122, 24), (230, 112, 20), face=both(eyes((40, 40, 40), 12, 1), mouth((130, 80, 70), 14)), hat=lambda im, d: d.rectangle([32, 0, 63, 2], fill=(60, 40, 30, 255)), body_fn=lambda im, d, r: d.rectangle([22, 22, 25, 26], fill=(40, 30, 20, 255)), seed=16)
K["mtf"] = biped((20, 20, 24), (22, 24, 28), (18, 20, 24), arms=(24, 26, 30), face=both(lambda im, d: d.rectangle([9, 11, 14, 12], fill=(200, 40, 30))), hat=lambda im, d: (d.rectangle([32, 0, 63, 7], fill=(14, 14, 18, 255)), d.rectangle([32, 8, 63, 10], fill=(14, 14, 18, 255))), seed=17)
K["builder"] = biped((222, 180, 150), (230, 130, 30), (70, 72, 80), arms=(230, 130, 30), face=both(eyes((40, 40, 40), 12, 1), mouth((130, 80, 70), 14)), hat=lambda im, d: (d.rectangle([32, 0, 63, 3], fill=(250, 210, 30, 255)), d.rectangle([32, 8, 63, 9], fill=(250, 210, 30, 255))), seed=19)
K["chaos"] = biped((200, 160, 130), (66, 82, 52), (48, 56, 40), arms=(66, 82, 52), face=both(lambda im, d: d.rectangle([8, 13, 15, 15], fill=(40, 46, 34)), eyes((20, 20, 20), 11, 1)), hat=lambda im, d: (d.rectangle([32, 0, 63, 4], fill=(52, 64, 40, 255)), d.rectangle([32, 8, 63, 10], fill=(52, 64, 40, 255))), seed=20)
K["engineer"] = biped((222, 180, 150), (226, 196, 40), (60, 70, 90), arms=(80, 90, 110), face=both(eyes((40, 60, 40), 12, 1), mouth((130, 80, 70), 14)), hat=lambda im, d: (d.rectangle([32, 0, 63, 3], fill=(240, 200, 30, 255)), d.rectangle([32, 8, 63, 9], fill=(240, 200, 30, 255))), seed=18)
for n, im in K.items(): im.save(ENT / f"{n}.png")

# вертолёт 128x128
h = Image.new("RGBA", (128, 128), (58, 62, 68, 255)); noise(h, 7); hd = ImageDraw.Draw(h)
for y in range(0, 128, 16): hd.line([0, y, 127, y], fill=(40, 43, 48, 255))
hd.rectangle([0, 60, 40, 80], fill=(30, 34, 40, 255)); hd.rectangle([2, 62, 38, 70], fill=(70, 150, 200, 255))
hd.rectangle([0, 120, 127, 127], fill=(24, 24, 26, 255)); h.save(ENT / "helicopter.png")

# предмет-маяк
b = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); bd = ImageDraw.Draw(b)
bd.rectangle([6, 9, 9, 14], fill=(70, 74, 82, 255)); bd.rectangle([5, 13, 10, 14], fill=(40, 42, 48, 255))
bd.ellipse([4, 2, 11, 9], fill=(220, 50, 40, 255), outline=(120, 20, 16, 255)); bd.point((6, 4), fill=(255, 190, 180, 255))
b.save(RES / "assets/scptycoon/textures/item/containment_beacon.png")
write(RES / "assets/scptycoon/models/item/containment_beacon.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "scptycoon:item/containment_beacon"}})
print("entities ok")
