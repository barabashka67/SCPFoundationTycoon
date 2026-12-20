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
"class_d_cell":"Камера Класса-D","laboratory":"Лаборатория","power_generator":"Генератор питания","ventilation":"Вентиляция",
"medical_bay":"Медицинский блок","cafeteria":"Столовая","guard_post":"Пост охраны","anomaly_scanner":"Сканер аномалий","scp_containment_frame":"Каркас камеры SCP"
}
for name,(base,accent,pattern,kind) in BLOCKS.items():
    TEX.mkdir(parents=True,exist_ok=True)
    tile(base,accent,pattern).save(TEX/f"{name}.png")
    write(RES/f"assets/scptycoon/blockstates/{name}.json",{"variants":{"":{"model":f"scptycoon:block/{name}"}}})
    model={"parent":"minecraft:block/cube_column","textures":{"end":"scptycoon:block/steel_plate","side":f"scptycoon:block/{name}"}} if kind=="column" else {"parent":"minecraft:block/cube_all","textures":{"all":f"scptycoon:block/{name}"}}
    write(RES/f"assets/scptycoon/models/block/{name}.json",model)
    write(RES/f"assets/scptycoon/models/item/{name}.json",{"parent":f"scptycoon:block/{name}"})
    write(RES/f"data/scptycoon/loot_tables/blocks/{name}.json",{"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":f"scptycoon:{name}"}],"conditions":[{"condition":"minecraft:survives_explosion"}]}]})
en={f"block.scptycoon.{n}":n.replace("_"," ").title() for n in BLOCKS}
ru={f"block.scptycoon.{n}":v for n,v in NAMES.items()}
for d,k,v in [(en,"key.scptycoon.console","Open Director Console"),(ru,"key.scptycoon.console","Открыть консоль Директора")]: d[k]=v
en["key.categories.scptycoon"]="SCP: Foundation Tycoon"; ru["key.categories.scptycoon"]="SCP: Foundation Tycoon"
write(RES/"assets/scptycoon/lang/en_us.json",en); write(RES/"assets/scptycoon/lang/ru_ru.json",ru)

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
