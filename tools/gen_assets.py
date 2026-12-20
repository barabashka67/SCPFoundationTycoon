"""Генерирует текстуры/модели блоков мода и логотип. Запуск: python tools/gen_assets.py"""
import json, math, random
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "mod/src/main/resources"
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

BLOCKS = {  # name: (texture fn, parent-type)
    "steel_plate": (steel, "all"), "reinforced_concrete": (concrete, "all"), "hazard_stripes": (hazard, "all"),
    "industrial_light": (light, "all"), "director_console": (console, "col"),
    "research_terminal": (terminal, "col"), "containment_cell": (cell, "col"),
}
NAMES = {
    "steel_plate": ("Steel Plate", "Стальная плита"), "reinforced_concrete": ("Reinforced Concrete", "Армированный бетон"),
    "hazard_stripes": ("Hazard Stripes", "Предупреждающие полосы"), "industrial_light": ("Industrial Light", "Промышленный светильник"),
    "director_console": ("Director Console", "Консоль Директора"), "research_terminal": ("Research Terminal", "Исследовательский терминал"),
    "containment_cell": ("Containment Cell", "Камера содержания"),
}

def write(p, obj):
    p.parent.mkdir(parents=True, exist_ok=True); p.write_text(json.dumps(obj, indent=2, ensure_ascii=False), encoding="utf-8")

for n, (fn, kind) in BLOCKS.items():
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

(ROOT / "launcher/assets").mkdir(parents=True, exist_ok=True)
logo(512).save(ROOT / "launcher/assets/logo.png")
bg = Image.new("RGBA", (512, 512), (14, 14, 16, 255)); bg.alpha_composite(logo(400, (230, 40, 30, 255)), (56, 56))
bg.save(RES / "assets/scptycoon/icon.png")
print("assets ok")
