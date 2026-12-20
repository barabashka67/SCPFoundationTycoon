"""Generate all SCP Foundation Tycoon block textures, blockstates, models, loot tables and launcher logo."""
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
            r,g,b,a = px[x,y]; d=random.randint(-amt,amt)
            px[x,y]=(max(0,min(255,r+d)),max(0,min(255,g+d)),max(0,min(255,b+d)),a)

def tile(base, accent=None, pattern="plain"):
    im=Image.new("RGBA",(16,16),base); noise(im,5); d=ImageDraw.Draw(im)
    d.rectangle([0,0,15,15],outline=(max(0,base[0]-35),max(0,base[1]-35),max(0,base[2]-35),255))
    if pattern=="grid":
        for x in (4,8,12): d.line([x,1,x,14],fill=accent or (70,75,82,255))
        for y in (4,8,12): d.line([1,y,14,y],fill=accent or (70,75,82,255))
    elif pattern=="stripe":
        for x in range(-16,32,6): d.line([x,0,x-16,16],fill=accent or (210,45,35,255),width=2)
    elif pattern=="panel":
        d.rectangle([2,2,13,13],outline=accent or (130,140,150,255),width=1)
        d.rectangle([4,4,11,11],fill=(25,29,34,255))
    elif pattern=="cross":
        d.rectangle([6,2,9,13],fill=accent or (185,35,35,255)); d.rectangle([2,6,13,9],fill=accent or (185,35,35,255))
    return im

def write(p,obj):
    p.parent.mkdir(parents=True,exist_ok=True); p.write_text(json.dumps(obj,indent=2,ensure_ascii=False),encoding="utf-8")

BLOCKS = {
"steel_plate":((92,96,102,255),(150,155,165,255),"grid","all"),
"reinforced_concrete":((108,108,106,255),(80,80,79,255),"plain","all"),
"hazard_stripes":((226,182,22,255),(28,28,30,255),"stripe","all"),
"industrial_light":((245,232,185,255),(255,252,230,255),"panel","all"),
"director_console":((34,36,40,255),(60,220,110,255),"panel","column"),
"research_terminal":((30,34,42,255),(90,180,255,255),"panel","column"),
"containment_cell":((65,68,74,255),(190,35,28,255),"panel","column"),
"concrete_floor":((104,106,108,255),(75,78,82,255),"grid","all"),
"concrete_wall":((112,113,110,255),(75,77,78,255),"plain","all"),
"reinforced_glass":((65,110,125,210),(145,205,220,255),"panel","all"),
"security_door":((55,60,68,255),(190,35,28,255),"stripe","all"),
"class_d_cell":((75,67,62,255),(220,125,65,255),"panel","column"),
"laboratory":((58,68,76,255),(80,175,220,255),"panel","column"),
"power_generator":((54,59,64,255),(235,180,35,255),"panel","all"),
"cctv_camera":((38,43,50,255),(90,210,220,255),"panel","all"),
"cctv_monitor":((25,32,40,255),(60,220,170,255),"panel","all"),
"ventilation":((90,96,102,255),(150,155,165,255),"grid","all"),
"medical_bay":((225,225,218,255),(190,35,35,255),"cross","column"),
"cafeteria":((105,90,70,255),(210,175,105,255),"panel","all"),
"guard_post":((50,56,64,255),(210,55,40,255),"panel","column"),
"anomaly_scanner":((28,40,48,255),(80,220,190,255),"panel","column"),
"scp_containment_frame":((48,52,60,255),(195,40,32,255),"stripe","all"),
}
NAMES = {
"steel_plate":"Стальная плита","reinforced_concrete":"Армированный бетон","hazard_stripes":"Предупреждающие полосы","industrial_light":"Промышленный светильник",
"director_console":"Консоль Директора","research_terminal":"Исследовательский терминал","containment_cell":"Камера содержания",
"concrete_floor":"Бетонный пол","concrete_wall":"Бетонная стена","reinforced_glass":"Бронированное стекло","security_door":"Защитная дверь",
"class_d_cell":"Камера Класса-D","laboratory":"Лаборатория","power_generator":"Генератор питания","cctv_camera":"Камера видеонаблюдения","cctv_monitor":"Монитор видеонаблюдения","ventilation":"Вентиляция",
"medical_bay":"Медицинский блок","cafeteria":"Столовая","guard_post":"Пост охраны","anomaly_scanner":"Сканер аномалий","scp_containment_frame":"Каркас камеры SCP"
}
# SCP-173 texture uses the vanilla zombie UV layout but a cracked concrete palette.
entity_dir = RES / "assets/scptycoon/textures/entity"
entity_dir.mkdir(parents=True, exist_ok=True)
scp = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
pix = scp.load()
for x in range(64):
    for y in range(64):
        if (x < 32 and y < 32) or (16 <= x < 56 and 16 <= y < 64):
            grain = random.randint(-18, 18)
            pix[x,y] = (max(35,min(180,126+grain)), max(30,min(170,119+grain)), max(25,min(155,105+grain)), 255)
# Face details on the front of the head: deep sockets and a narrow red eye.
draw = ImageDraw.Draw(scp)
draw.rectangle([8, 11, 10, 12], fill=(25, 18, 16, 255))
draw.rectangle([13, 11, 14, 12], fill=(115, 24, 20, 255))
draw.point((14, 11), fill=(255, 65, 35, 255))
for x,y in [(22,23),(26,28),(19,30),(29,21),(35,35),(39,43),(44,24),(49,52)]:
    draw.line([x,y,x+2,y+2], fill=(48,42,39,255), width=1)
scp.save(entity_dir / "scp_173.png")
# Palette variants for the Plague Doctor and the Shy Guy.
for filename, tint, mark in [("scp_049.png", (58, 62, 66), (155, 25, 20)), ("scp_096.png", (205, 198, 185), (115, 25, 22))]:
    variant = scp.copy()
    vp = variant.load()
    for x in range(64):
        for y in range(64):
            r,g,b,a = vp[x,y]
            if a:
                vp[x,y] = (min(255,int(r*tint[0]/126)), min(255,int(g*tint[1]/119)), min(255,int(b*tint[2]/105)), a)
    vd = ImageDraw.Draw(variant)
    vd.line([9,13,14,13], fill=(*mark,255), width=2)
    variant.save(entity_dir / filename)

# Simple role uniforms using the same humanoid UV layout as the registered NPC renderer.
for filename, tint, accent in [
    ("scientist.png", (205, 205, 190), (55, 95, 130)),
    ("guard.png", (48, 56, 68), (155, 35, 30)),
    ("class_d.png", (190, 105, 48), (235, 185, 115)),
]:
    uniform = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    up = uniform.load()
    for x in range(64):
        for y in range(64):
            if (x < 32 and y < 32) or (16 <= x < 56 and 16 <= y < 64):
                if y >= 16:
                    stripe = y >= 32 and x >= 20 and x <= 44
                    color = accent if stripe else tint
                else:
                    color = (185, 155, 125)
                grain = random.randint(-5, 5)
                up[x,y] = tuple(max(0,min(255,v+grain)) for v in color) + (255,)
    ImageDraw.Draw(uniform).rectangle([20, 34, 27, 39], fill=(*accent,255))
    uniform.save(entity_dir / filename)


# Extended SCP roster: separate palettes and identifying markings per anomaly.
SCP_VARIANTS = {
    "scp_106": ((55,48,42),(25,18,14)),
    "scp_682": ((95,112,65),(190,65,35)),
    "scp_939": ((120,35,38),(230,95,65)),
    "scp_999": ((245,145,35),(255,215,85)),
    "scp_008": ((105,145,80),(65,190,75)),
    "scp_035": ((170,165,145),(45,20,20)),
    "scp_131": ((60,155,220),(245,210,65)),
    "scp_076": ((65,55,58),(185,35,30)),
    "scp_087_1": ((28,24,30),(180,25,25)),
    "scp_1048": ((130,88,58),(220,185,130)),
    "scp_1048_a": ((105,80,70),(155,30,25)),
    "scp_457": ((210,70,25),(255,190,35)),
    "scp_3199": ((165,155,130),(100,35,30)),
    "scp_966": ((145,150,155),(35,40,48)),
    "scp_1507": ((230,115,145),(245,210,190)),
}
for filename, (tint, mark) in SCP_VARIANTS.items():
    variant = scp.copy()
    vp = variant.load()
    for x in range(64):
        for y in range(64):
            r,g,b,a = vp[x,y]
            if a:
                # Palette conversion preserves the generated humanoid UV layout.
                vp[x,y] = (min(255,int(r*tint[0]/126)), min(255,int(g*tint[1]/119)), min(255,int(b*tint[2]/105)), a)
    vd = ImageDraw.Draw(variant)
    vd.rectangle([8,10,15,13], fill=(*mark,255))
    vd.line([20,34,27,38], fill=(*mark,255), width=2)
    vd.line([36,42,43,46], fill=(*mark,255), width=2)
    if filename in ("scp_682","scp_939","scp_3199"):
        for px,py in [(5,28),(11,30),(18,27),(30,29),(42,32),(50,28)]:
            vd.point((px,py), fill=(*mark,255))
    variant.save(entity_dir / f"{filename}.png")

for name,(base,accent,pattern,kind) in BLOCKS.items():
    TEX.mkdir(parents=True,exist_ok=True)
    tile(base,accent,pattern).save(TEX/f"{name}.png")
    write(RES/f"assets/scptycoon/blockstates/{name}.json",{"variants":{"":{"model":f"scptycoon:block/{name}"}}})
    model={"parent":"minecraft:block/cube_column","textures":{"end":"scptycoon:block/steel_plate","side":f"scptycoon:block/{name}"}} if kind=="column" else {"parent":"minecraft:block/cube_all","textures":{"all":f"scptycoon:block/{name}"}}
    write(RES/f"assets/scptycoon/models/block/{name}.json",model)
    write(RES/f"assets/scptycoon/models/item/{name}.json",{"parent":f"scptycoon:block/{name}"})
    write(RES/f"data/scptycoon/loot_tables/blocks/{name}.json",{"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":f"scptycoon:{name}"}],"conditions":[{"condition":"minecraft:survives_explosion"}]}]})
en={f"block.scptycoon.{n}":n.replace("_"," ").title() for n in BLOCKS}
for n in SCP_VARIANTS: en[f"entity.scptycoon.{n}"]=n.replace("scp_","SCP-").replace("_","-")
ru={f"block.scptycoon.{n}":v for n,v in NAMES.items()}
SCP_RU={"scp_106":"SCP-106 Старик","scp_682":"SCP-682 Неуничтожимая рептилия","scp_939":"SCP-939 Плотоядные","scp_999":"SCP-999 Желатиновый монстр","scp_008":"SCP-008 Чума","scp_035":"SCP-035 Одержимая маска","scp_131":"SCP-131 Глазки","scp_076":"SCP-076 Авель","scp_087_1":"SCP-087-1 Лицо в лестничной клетке","scp_1048":"SCP-1048 Медвежонок","scp_1048_a":"SCP-1048-A Ушастый монстр","scp_457":"SCP-457 Человек-огонь","scp_3199":"SCP-3199 Неизвестный гуманоид","scp_966":"SCP-966 Спящие убийцы","scp_1507":"SCP-1507 Фламинго"}
for n,v in SCP_RU.items(): ru[f"entity.scptycoon.{n}"]=v
for d,k,v in [(en,"key.scptycoon.console","Open Director Console"),(ru,"key.scptycoon.console","Открыть консоль Директора")]: d[k]=v
en["key.categories.scptycoon"]="SCP: Foundation Tycoon"; ru["key.categories.scptycoon"]="SCP: Foundation Tycoon"
write(RES/"assets/scptycoon/lang/en_us.json",en); write(RES/"assets/scptycoon/lang/ru_ru.json",ru)
for egg in ("scp_173", "scp_049", "scp_096", "scientist", "guard", "class_d"):
    write(RES/f"assets/scptycoon/models/item/{egg}_spawn_egg.json", {"parent":"minecraft:item/template_spawn_egg"})

def logo(size=512,color=(255,255,255,255)):
    S=size*4; im=Image.new("RGBA",(S,S),(0,0,0,0)); d=ImageDraw.Draw(im); c=S/2
    d.arc([c-.46*S,c-.46*S,c+.46*S,c+.46*S],0,360,fill=color,width=int(.055*S))
    for a in (-90,30,150):
        t=math.radians(a); ux,uy=math.cos(t),math.sin(t); px,py=-uy,ux
        def pt(r,o): return (c+(ux*r+px*o)*S,c+(uy*r+py*o)*S)
        d.polygon([pt(.12,0),pt(.30,.095),pt(.30,-.095)],fill=color)
        d.polygon([pt(.30,.025),pt(.46,.025),pt(.46,-.025),pt(.30,-.025)],fill=color)
    return im.resize((size,size),Image.LANCZOS)
(ROOT/"launcher/assets").mkdir(parents=True,exist_ok=True); logo().save(ROOT/"launcher/assets/logo.png")
bg=Image.new("RGBA",(512,512),(14,14,16,255)); bg.alpha_composite(logo(400,(230,40,30,255)),(56,56))
(RES/"assets/scptycoon").mkdir(parents=True,exist_ok=True); bg.save(RES/"assets/scptycoon/icon.png")
print(f"Generated assets for {len(BLOCKS)} blocks")
