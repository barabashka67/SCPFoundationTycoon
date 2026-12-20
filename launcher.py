"""SCP: Foundation Tycoon Launcher — запускает ТОЛЬКО встроенный мод (Fabric 1.20.1)."""
import hashlib, json, os, shutil, subprocess, sys, time, urllib.request, uuid, webbrowser
from pathlib import Path

from PySide6.QtCore import Qt, QThread, Signal, QTimer, QPropertyAnimation, QEasingCurve
from PySide6.QtGui import QColor, QIcon, QImage, QPainter, QPixmap
from PySide6.QtWidgets import (QApplication, QButtonGroup, QComboBox, QFileDialog, QFrame, QGraphicsOpacityEffect, QHBoxLayout,
                               QInputDialog, QLabel, QLineEdit, QMessageBox, QProgressBar, QScrollArea, QSlider,
                               QStackedWidget, QVBoxLayout, QWidget, QGridLayout)

import minecraft_launcher_lib as mll
from ui_kit import ACCENTS, THEME, GlassCard, GlowButton, Hero, NavButton, Switch, col

APP_VERSION = "1.1.0"
MC_VERSION = "1.20.1"
MOD_PREFIX = "scp-foundation-tycoon"
MS_REDIRECT = "http://localhost"


def res_path(rel):
    return Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent)) / rel


def data_dir():
    if sys.platform == "win32": root = Path(os.environ.get("APPDATA", Path.home()))
    elif sys.platform == "darwin": root = Path.home() / "Library/Application Support"
    else: root = Path.home() / ".local/share"
    return root / ".scp-foundation-tycoon"


GAME = data_dir()
CFG_PATH = GAME / "launcher_config.json"
DEFAULTS = {
    "nick": "Director", "ram": 4, "res": "1920x1080", "graphics": "Высокая", "lang": "Русский", "fullscreen": False,
    "render": 12, "slim": False, "launches": 0, "seconds": 0,
    "account": "offline", "ms_client_id": "", "ms": {},
    "accent": "Красный", "alpha": 92, "radius": 12, "anim": True,
    "hud": True, "hud_corner": "Слева сверху", "hud_scale": 100, "hud_opacity": 60, "hud_anim": True, "auto_join": True,
    "maxfps": 120, "vsync": True, "ao": True, "sens": 50,
}


def load_cfg():
    try: return {**DEFAULTS, **json.loads(CFG_PATH.read_text(encoding="utf-8"))}
    except Exception: return dict(DEFAULTS)


def save_cfg(c):
    GAME.mkdir(parents=True, exist_ok=True)
    CFG_PATH.write_text(json.dumps(c, ensure_ascii=False, indent=2), encoding="utf-8")


def offline_uuid(name):
    h = bytearray(hashlib.md5(("OfflinePlayer:" + name).encode()).digest())
    h[6] = (h[6] & 0x0F) | 0x30; h[8] = (h[8] & 0x3F) | 0x80
    return str(uuid.UUID(bytes=bytes(h)))


def write_options(c):
    f = GAME / "options.txt"; opts = {}
    if f.exists():
        for line in f.read_text(encoding="utf-8").splitlines():
            if ":" in line:
                k, v = line.split(":", 1); opts[k] = v
    opts.update({
        "lang": "ru_ru" if c["lang"] == "Русский" else "en_us",
        "graphicsMode": {"Низкая": "0", "Средняя": "1", "Высокая": "1", "Ультра": "2"}.get(c["graphics"], "1"),
        "renderDistance": str(c["render"]), "fullscreen": "true" if c["fullscreen"] else "false",
        "maxFps": str(c["maxfps"] if c["maxfps"] < 260 else 260), "enableVsync": "true" if c["vsync"] else "false",
        "ao": "true" if c["ao"] else "false", "mouseSensitivity": f"{c['sens'] / 100 * 1.0:.3f}",
        "tutorialStep": "none", "onboardAccessibility": "false"})
    f.write_text("\n".join(f"{k}:{v}" for k, v in opts.items()) + "\n", encoding="utf-8")


def write_ui_json(c):
    corner = {"Слева сверху": "tl", "Справа сверху": "tr", "Слева снизу": "bl", "Справа снизу": "br"}.get(c["hud_corner"], "tl")
    (GAME / "scp_ui.json").write_text(json.dumps({
        "hud": c["hud"], "hudCorner": corner, "hudScale": c["hud_scale"] / 100, "hudOpacity": c["hud_opacity"] / 100,
        "hudAnim": c["hud_anim"], "accent": ACCENTS.get(c["accent"], "#d93a2c"), "autoJoin": c["auto_join"]}), encoding="utf-8")


# ------------------------------------------------------------------ запуск в фоне
class LaunchWorker(QThread):
    status = Signal(str); progress = Signal(int, int); failed = Signal(str)
    game_started = Signal(); game_closed = Signal(int, int); ms_updated = Signal(dict)

    def __init__(self, cfg):
        super().__init__(); self.cfg = dict(cfg); self._max = 1

    def run(self):
        try:
            GAME.mkdir(parents=True, exist_ok=True)
            cb = {"setStatus": lambda s: self.status.emit(s), "setProgress": lambda v: self.progress.emit(v, self._max),
                  "setMax": lambda v: setattr(self, "_max", max(1, v))}
            vid = self.find_version()
            if not vid:
                self.status.emit("Установка Minecraft + Fabric (первый запуск)…")
                mll.fabric.install_fabric(MC_VERSION, str(GAME), callback=cb)
                vid = self.find_version()
            if not vid: raise RuntimeError("Не удалось установить Fabric.")
            exe = self.ensure_java(cb)
            self.sync_mods(); write_options(self.cfg); write_ui_json(self.cfg)
            flag = GAME / "scp_skin_slim.flag"
            if self.cfg["slim"]: flag.write_text("slim")
            elif flag.exists(): flag.unlink()
            name, uid, token = self.account()
            self.status.emit("Запуск…")
            w, h = self.cfg["res"].split("x")
            options = {"username": name, "uuid": uid, "token": token, "executablePath": exe, "gameDirectory": str(GAME),
                       "launcherName": "SCP Foundation Launcher", "launcherVersion": APP_VERSION, "customResolution": True,
                       "resolutionWidth": w, "resolutionHeight": h, "disableMultiplayer": True,
                       "jvmArguments": [f"-Xmx{self.cfg['ram']}G", f"-Xms{max(1, self.cfg['ram'] // 2)}G"]}
            cmd = mll.command.get_minecraft_command(vid, str(GAME), options)
            flags = 0x08000000 if sys.platform == "win32" else 0
            proc = subprocess.Popen(cmd, cwd=str(GAME), creationflags=flags)
            self.game_started.emit(); t0 = time.time()
            code = proc.wait(); self.game_closed.emit(code, int(time.time() - t0))
        except Exception as e:  # noqa
            self.failed.emit(str(e))

    def find_version(self):
        for v in mll.utils.get_installed_versions(str(GAME)):
            if v["id"].startswith("fabric-loader-") and v["id"].endswith("-" + MC_VERSION): return v["id"]

    def ensure_java(self, cb):
        """Скачивает Java от Mojang (нужна Java 17), при неудаче ищет системную."""
        exe = None
        try:
            info = mll.runtime.get_version_runtime_information(MC_VERSION, str(GAME))
            if info:
                comp = info["name"]
                if not mll.runtime.get_executable_path(comp, str(GAME)):
                    self.status.emit("Установка Java…"); mll.runtime.install_jvm_runtime(comp, str(GAME), callback=cb)
                exe = mll.runtime.get_executable_path(comp, str(GAME))
        except Exception:
            exe = None
        if not exe or not Path(exe).exists():
            exe = shutil.which("javaw") or shutil.which("java")
            jh = os.environ.get("JAVA_HOME")
            if not exe and jh:
                c = Path(jh) / "bin" / ("javaw.exe" if sys.platform == "win32" else "java")
                if c.exists(): exe = str(c)
        if not exe: raise RuntimeError("Java 17 не найдена и не удалось скачать. Проверьте интернет и повторите.")
        return exe

    def account(self):
        c = self.cfg
        if c["account"] == "microsoft" and c["ms"].get("refresh_token") and c["ms_client_id"]:
            self.status.emit("Вход в аккаунт Microsoft…")
            try:
                r = mll.microsoft_account.complete_refresh(c["ms_client_id"], None, MS_REDIRECT, c["ms"]["refresh_token"])
                self.ms_updated.emit({"name": r["name"], "id": r["id"], "refresh_token": r["refresh_token"]})
                return r["name"], r["id"], r["access_token"]
            except Exception as e:
                raise RuntimeError("Не удалось войти через Microsoft: " + str(e) + "\nПерейдите на вкладку «Аккаунт» и войдите снова или выберите офлайн.")
        return c["nick"], offline_uuid(c["nick"]), "0"

    def sync_mods(self):
        mods = GAME / "mods"; mods.mkdir(exist_ok=True)
        bundled = sorted(res_path("mods").glob(MOD_PREFIX + "*.jar"))
        if not bundled: raise RuntimeError("Мод не вшит в лаунчер: положите .jar в launcher/mods и пересоберите.")
        mod = bundled[-1]
        api = next(iter(mods.glob("fabric-api*.jar")), None)
        if api is None:
            self.status.emit("Загрузка Fabric API…"); api = self.download_fabric_api(mods)
        for p in mods.glob("*.jar"):
            if p.name not in (api.name, mod.name): p.unlink()
        dst = mods / mod.name
        if not dst.exists() or dst.stat().st_size != mod.stat().st_size: shutil.copy2(mod, dst)

    def download_fabric_api(self, mods):
        url = ('https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%5B%22' + MC_VERSION + '%22%5D&loaders=%5B%22fabric%22%5D')
        hdr = {"User-Agent": "SCP-Foundation-Tycoon-Launcher/1.1"}
        versions = json.load(urllib.request.urlopen(urllib.request.Request(url, headers=hdr), timeout=30))
        if not versions: raise RuntimeError("Fabric API для " + MC_VERSION + " не найден.")
        f = next((x for x in versions[0]["files"] if x.get("primary")), versions[0]["files"][0])
        data = urllib.request.urlopen(urllib.request.Request(f["url"], headers=hdr), timeout=60).read()
        if hashlib.sha512(data).hexdigest() != f["hashes"]["sha512"]: raise RuntimeError("Контрольная сумма Fabric API не совпала.")
        dst = mods / f["filename"]; dst.write_bytes(data); return dst


# ------------------------------------------------------------------ вспомогательные
def logo_pixmap(size, color=None):
    pm = QPixmap(str(res_path("assets/logo.png"))).scaled(size, size, Qt.KeepAspectRatio, Qt.SmoothTransformation)
    if color:
        p = QPainter(pm); p.setCompositionMode(QPainter.CompositionMode_SourceIn); p.fillRect(pm.rect(), QColor(color)); p.end()
    return pm


def face_pixmap(path, scale=8):
    img = QImage(str(path)) if path and Path(path).exists() else QImage()
    out = QPixmap(64, 64); out.fill(Qt.transparent); p = QPainter(out)
    if not img.isNull() and img.width() == 64 and img.height() >= 32:
        p.drawImage(0, 0, img.copy(8, 8, 8, 8).scaled(64, 64)); p.drawImage(0, 0, img.copy(40, 8, 8, 8).scaled(64, 64))
    else:
        p.setPen(Qt.NoPen); p.setBrush(QColor("#2f3036")); p.drawRect(4, 4, 56, 56)
        p.setBrush(QColor(ACCENTS.get(THEME.get("name", "Красный"), "#d93a2c"))); p.drawRect(14, 26, 12, 7); p.drawRect(38, 26, 12, 7)
    p.end()
    return out.scaled(8 * scale, 8 * scale, Qt.KeepAspectRatio, Qt.FastTransformation)


def build_qss(acc):
    return f"""
* {{ font-family: 'Segoe UI Variable Text','Segoe UI','Noto Sans',Arial; color:#e6e6ea; font-size:13px; }}
#root {{ background: qlineargradient(x1:0,y1:0,x2:1,y2:1, stop:0 #131418, stop:1 #0b0b0e); border:1px solid #2a2b31; border-radius:14px; }}
#side {{ background: rgba(255,255,255,0.025); border-right:1px solid #1e1f24; border-top-left-radius:14px; border-bottom-left-radius:14px; }}
QLabel#h {{ font-size:17px; font-weight:600; color:#f4f4f7; }}
QLabel#sec {{ font-size:11px; font-weight:600; color:#7d7e89; letter-spacing:2px; }}
QLabel#muted {{ color:#8b8c97; }}
QLabel#cardt {{ font-size:14px; font-weight:600; color:#f4f4f7; }}
QPushButton#win {{ background:transparent; border:none; font-size:15px; color:#9a9aa4; padding:4px 12px; border-radius:6px; }}
QPushButton#win:hover {{ color:white; background:rgba(255,255,255,0.08); }}
QComboBox, QLineEdit {{ background:#1a1b20; border:1px solid #2d2e35; border-radius:8px; padding:7px 10px; selection-background-color:{acc}; }}
QComboBox:hover, QLineEdit:hover {{ border-color:{acc}; }}
QComboBox::drop-down {{ border:none; width:22px; }}
QComboBox QAbstractItemView {{ background:#1a1b20; border:1px solid #2d2e35; selection-background-color:{acc}; outline:none; }}
QProgressBar {{ background:#1a1b20; border:none; border-radius:4px; max-height:8px; text-align:center; color:transparent; }}
QProgressBar::chunk {{ background:qlineargradient(x1:0,y1:0,x2:1,y2:0, stop:0 {acc}, stop:1 #ffffff55); border-radius:4px; }}
QSlider::groove:horizontal {{ height:4px; background:#2b2c33; border-radius:2px; }}
QSlider::sub-page:horizontal {{ background:{acc}; border-radius:2px; }}
QSlider::handle:horizontal {{ width:16px; height:16px; margin:-6px 0; border-radius:8px; background:#f4f4f7; border:2px solid {acc}; }}
QScrollArea {{ background:transparent; border:none; }} QScrollArea > QWidget > QWidget {{ background:transparent; }}
QScrollBar:vertical {{ background:transparent; width:8px; margin:2px; }}
QScrollBar::handle:vertical {{ background:#34353d; border-radius:4px; min-height:30px; }}
QScrollBar::handle:vertical:hover {{ background:{acc}; }}
QScrollBar::add-line:vertical, QScrollBar::sub-line:vertical {{ height:0; }}
QToolTip {{ background:#1a1b20; color:#e6e6ea; border:1px solid #2d2e35; padding:4px 8px; }}
"""


def lbl(text, name=None, wrap=False):
    l = QLabel(text)
    if name: l.setObjectName(name)
    l.setWordWrap(wrap); return l


def card_box(layout_cls=QVBoxLayout, hover=True, margins=(18, 16, 18, 16), spacing=10):
    c = GlassCard(hover); l = layout_cls(c); l.setContentsMargins(*margins); l.setSpacing(spacing); return c, l


# ------------------------------------------------------------------ окно
class Launcher(QWidget):
    def __init__(self):
        super().__init__()
        self.cfg = load_cfg(); self.worker = None; self.drag = None; self._anims = []
        self.apply_theme(rebuild=False)
        self.setWindowFlags(Qt.FramelessWindowHint | Qt.Window); self.setAttribute(Qt.WA_TranslucentBackground)
        self.setWindowTitle("SCP: Foundation Launcher"); self.setWindowIcon(QIcon(logo_pixmap(64, "#d93a2c")))
        self.resize(1040, 680); self.build()

    def apply_theme(self, rebuild=True):
        c = self.cfg
        THEME.update(accent=ACCENTS.get(c["accent"], "#d93a2c"), alpha=c["alpha"] / 100, radius=c["radius"], anim=c["anim"], name=c["accent"])
        self.setStyleSheet(build_qss(THEME["accent"]))
        if rebuild:
            for w in self.findChildren(QWidget): w.update()

    def build(self):
        outer = QVBoxLayout(self); outer.setContentsMargins(0, 0, 0, 0)
        root = QFrame(); root.setObjectName("root"); outer.addWidget(root)
        rl = QHBoxLayout(root); rl.setContentsMargins(0, 0, 0, 0); rl.setSpacing(0)

        side = QFrame(); side.setObjectName("side"); side.setFixedWidth(240)
        sl = QVBoxLayout(side); sl.setContentsMargins(0, 18, 0, 16); sl.setSpacing(2)
        head = QHBoxLayout(); head.setContentsMargins(20, 0, 10, 18)
        lg = QLabel(); lg.setPixmap(logo_pixmap(42)); head.addWidget(lg)
        tv = QVBoxLayout(); tv.setSpacing(0)
        t1 = lbl("SCP: Foundation"); t1.setStyleSheet("font-weight:700;font-size:14px"); tv.addWidget(t1); tv.addWidget(lbl("Tycoon Launcher", "muted"))
        head.addLayout(tv); sl.addLayout(head)
        sl.addWidget(self.sec_label("МЕНЮ"))
        self.pages = QStackedWidget(); self.navgroup = QButtonGroup(self)
        names = ["Главная", "Модули", "Скины", "Аккаунт", "Достижения", "Настройки", "О проекте"]
        for i, n in enumerate(names):
            b = NavButton(n); self.navgroup.addButton(b, i); sl.addWidget(b); b.clicked.connect(lambda _, k=i: self.switch(k))
        self.navgroup.button(0).setChecked(True)
        sl.addStretch()
        self.badge = lbl("●  MC " + MC_VERSION + "  ·  Fabric  ·  v" + APP_VERSION, "muted"); self.badge.setContentsMargins(22, 0, 0, 0); sl.addWidget(self.badge)
        rl.addWidget(side)

        right = QVBoxLayout(); right.setContentsMargins(22, 8, 22, 18); right.setSpacing(12)
        top = QHBoxLayout(); top.addStretch()
        for sym, fn in (("–", self.showMinimized), ("✕", self.close)):
            from PySide6.QtWidgets import QPushButton
            b = QPushButton(sym); b.setObjectName("win"); b.setCursor(Qt.PointingHandCursor); b.clicked.connect(fn); top.addWidget(b)
        right.addLayout(top); right.addWidget(self.pages, 1)
        for page in (self.page_home(), self.page_modules(), self.page_skins(), self.page_account(), self.page_ach(), self.page_settings(), self.page_about()):
            self.pages.addWidget(page)

        bottom = QHBoxLayout(); bottom.setSpacing(14)
        self.play = GlowButton("Запустить Фонд   ›", primary=True); self.play.clicked.connect(self.launch); bottom.addWidget(self.play, 3)
        sc, sv = card_box(hover=False, margins=(16, 10, 16, 10), spacing=4)
        self.stat = lbl("Готов к запуску"); self.stat.setObjectName("cardt"); self.stat.setStyleSheet("color:#4cd98a")
        self.sub = lbl("Ваш мир создастся автоматически", "muted"); self.bar = QProgressBar(); self.bar.setValue(0)
        sv.addWidget(self.stat); sv.addWidget(self.sub); sv.addWidget(self.bar); bottom.addWidget(sc, 2)
        right.addLayout(bottom); rl.addLayout(right, 1)
        self.refresh_profile()

    def sec_label(self, t):
        l = lbl(t, "sec"); l.setContentsMargins(22, 4, 0, 6); return l

    def scroll(self, inner):
        s = QScrollArea(); s.setWidgetResizable(True); s.setWidget(inner); s.setFrameShape(QFrame.NoFrame); return s

    def switch(self, i):
        self.pages.setCurrentIndex(i); self.navgroup.button(i).setChecked(True)
        if i == 4: self.fill_ach()
        if not THEME["anim"]: return
        w = self.pages.currentWidget(); eff = QGraphicsOpacityEffect(w); w.setGraphicsEffect(eff)
        a = QPropertyAnimation(eff, b"opacity", self); a.setDuration(240); a.setStartValue(0.0); a.setEndValue(1.0); a.setEasingCurve(QEasingCurve.OutCubic)
        a.finished.connect(lambda: w.setGraphicsEffect(None)); a.start(); self._anims = [a]

    # ---------- страницы
    def page_home(self):
        w = QWidget(); l = QVBoxLayout(w); l.setContentsMargins(0, 0, 0, 0); l.setSpacing(14)
        self.hero = Hero(); self.hero.set_logo(logo_pixmap(300, "#ffffff")); l.addWidget(self.hero)
        row = QHBoxLayout(); row.setSpacing(14)
        pc, pl = card_box(QHBoxLayout, spacing=16)
        self.face = QLabel(); self.face.setFixedSize(76, 76); pl.addWidget(self.face)
        col_ = QVBoxLayout(); col_.setSpacing(2)
        self.who = lbl("", "cardt"); col_.addWidget(self.who); col_.addWidget(lbl("Директор Фонда", "muted"))
        self.stats = lbl("", "muted"); col_.addWidget(self.stats); pl.addLayout(col_); pl.addStretch()
        b = GlowButton("Сменить скин"); b.clicked.connect(lambda: self.switch(2)); pl.addWidget(b)
        row.addWidget(pc, 3)
        cc, cl = card_box(spacing=6)
        cl.addWidget(lbl("Конфигурация", "sec")); cl.addWidget(lbl("SCP Tycoon · Fabric 1.20.1", "cardt"))
        cl.addWidget(lbl("Версия закреплена: запускается только наш мод.", "muted", True))
        row.addWidget(cc, 2); l.addLayout(row)
        l.addWidget(lbl("ЧТО НОВОГО", "sec"))
        nr = QHBoxLayout(); nr.setSpacing(14)
        for t, d in (("Стартовая база", "Фонд строится сам на ровной местности: ворота, вышки, штаб."),
                     ("SCP и персонал", "Аномалии, учёные, охрана и Класс-D живут на базе и в камерах."),
                     ("Команды для теста", "/scp — быстрое создание базы, аномалий и ресурсов.")):
            c, cl2 = card_box(spacing=6); cl2.addWidget(lbl(t, "cardt")); cl2.addWidget(lbl(d, "muted", True)); nr.addWidget(c)
        l.addLayout(nr); l.addStretch()
        return w

    def module(self, title, desc, key, grid, r, c, kind="switch", opts=None, rng=None, unit=""):
        card, cl = card_box(spacing=8, margins=(16, 14, 16, 14))
        top = QHBoxLayout(); tv = QVBoxLayout(); tv.setSpacing(2)
        tv.addWidget(lbl(title, "cardt")); tv.addWidget(lbl(desc, "muted", True)); top.addLayout(tv, 1)
        if kind == "switch":
            sw = Switch(self.cfg[key]); sw.toggled.connect(lambda v, k=key: self.set(k, v)); top.addWidget(sw, 0, Qt.AlignTop)
        cl.addLayout(top)
        if kind == "slider":
            sv = QHBoxLayout(); s = QSlider(Qt.Horizontal); s.setRange(*rng); s.setValue(self.cfg[key])
            v = lbl(f"{self.cfg[key]}{unit}"); v.setFixedWidth(64); v.setAlignment(Qt.AlignRight)
            s.valueChanged.connect(lambda x, k=key, vv=v: (self.set(k, x), vv.setText(f"{x}{unit}"))); sv.addWidget(s); sv.addWidget(v); cl.addLayout(sv)
        if kind == "combo":
            cb = QComboBox(); cb.addItems(opts); cb.setCurrentText(str(self.cfg[key])); cb.currentTextChanged.connect(lambda x, k=key: self.set(k, x)); cl.addWidget(cb)
        grid.addWidget(card, r, c)

    def page_modules(self):
        inner = QWidget(); l = QVBoxLayout(inner); l.setContentsMargins(0, 0, 6, 0); l.setSpacing(10)
        l.addWidget(lbl("Модули", "h")); l.addWidget(lbl("Каждый модуль реально применяется в игре. Изменения вступают в силу при следующем запуске.", "muted", True))
        def section(name, items):
            l.addSpacing(6); l.addWidget(lbl(name, "sec")); g = QGridLayout(); g.setSpacing(12)
            for i, it in enumerate(items): self.module(it[0], it[1], it[2], g, i // 2, i % 2, **it[3])
            l.addLayout(g)
        section("HUD", [
            ("Панель Фонда", "Баланс, персонал, безопасность и исследования прямо на экране.", "hud", {}),
            ("Положение HUD", "Угол экрана, где отображается панель.", "hud_corner", {"kind": "combo", "opts": ["Слева сверху", "Справа сверху", "Слева снизу", "Справа снизу"]}),
            ("Размер HUD", "Масштаб панели информации.", "hud_scale", {"kind": "slider", "rng": (60, 200), "unit": "%"}),
            ("Прозрачность панелей", "Непрозрачность фона панелей в игре.", "hud_opacity", {"kind": "slider", "rng": (10, 100), "unit": "%"}),
            ("Анимация HUD", "Плавное появление и обновление панелей.", "hud_anim", {})])
        section("Интерфейс", [
            ("Автовход в мир", "Сразу открывать мир «SCP Foundation» после загрузки.", "auto_join", {}),
            ("Анимации лаунчера", "Переходы, свечение и движение SCP в лаунчере.", "anim", {})])
        section("Оптимизация", [
            ("Лимит FPS", "Ограничивает частоту кадров.", "maxfps", {"kind": "slider", "rng": (30, 260), "unit": ""}),
            ("Вертикальная синхронизация", "Убирает разрывы изображения.", "vsync", {}),
            ("Мягкое освещение", "Красивее тени, чуть тяжелее для видеокарты.", "ao", {}),
            ("Дальность прорисовки", "Количество видимых чанков.", "render", {"kind": "slider", "rng": (4, 32), "unit": " ч."})])
        section("Управление", [("Чувствительность мыши", "Скорость поворота камеры.", "sens", {"kind": "slider", "rng": (0, 100), "unit": "%"})])
        l.addStretch(); return self.scroll(inner)

    def page_skins(self):
        w = QWidget(); l = QVBoxLayout(w); l.setContentsMargins(0, 0, 0, 0); l.setSpacing(12)
        l.addWidget(lbl("Скины", "h"))
        c, cl = card_box(QHBoxLayout, spacing=22, hover=False, margins=(22, 20, 22, 20))
        self.skin_big = QLabel(); self.skin_big.setFixedSize(180, 180); cl.addWidget(self.skin_big)
        col_ = QVBoxLayout(); col_.setSpacing(10)
        col_.addWidget(lbl("Загрузите PNG 64×64 — он появится на вашем персонаже в игре. Обновить скин можно и внутри игры: Консоль → Обзор.", "muted", True))
        b1 = GlowButton("Выбрать файл скина…"); b1.clicked.connect(self.pick_skin); col_.addWidget(b1)
        b2 = GlowButton("Сбросить скин"); b2.clicked.connect(self.reset_skin); col_.addWidget(b2)
        row = QHBoxLayout(); sw = Switch(self.cfg["slim"]); sw.toggled.connect(lambda v: self.set("slim", v)); row.addWidget(sw); row.addWidget(lbl("Тонкие руки (Alex / slim)")); row.addStretch()
        col_.addLayout(row); col_.addStretch(); cl.addLayout(col_, 1)
        l.addWidget(c); l.addStretch(); return w

    def page_account(self):
        w = QWidget(); l = QVBoxLayout(w); l.setContentsMargins(0, 0, 0, 0); l.setSpacing(12)
        l.addWidget(lbl("Аккаунт", "h"))
        oc, ol = card_box(hover=False)
        ol.addWidget(lbl("Офлайн-профиль", "cardt")); ol.addWidget(lbl("Игра без входа. Ник сохраняется в профиле.", "muted"))
        self.nick = QLineEdit(self.cfg["nick"]); self.nick.setMaxLength(16); self.nick.editingFinished.connect(self.nick_changed); ol.addWidget(self.nick)
        b = GlowButton("Играть офлайн"); b.clicked.connect(lambda: self.set_account("offline")); ol.addWidget(b)
        mc, ml = card_box(hover=False)
        ml.addWidget(lbl("Аккаунт Microsoft", "cardt"))
        self.ms_state = lbl("", "muted", True); ml.addWidget(self.ms_state)
        ml.addWidget(lbl("Для входа нужен Client ID вашего приложения Azure (тип «Mobile and desktop», Redirect URI: http://localhost, "
                         "разрешение XboxLive.signin). Вставьте его ниже.", "muted", True))
        self.msid = QLineEdit(self.cfg["ms_client_id"]); self.msid.setPlaceholderText("Azure Client ID"); self.msid.editingFinished.connect(lambda: self.set("ms_client_id", self.msid.text().strip()))
        ml.addWidget(self.msid)
        row = QHBoxLayout(); b1 = GlowButton("Войти через Microsoft"); b1.clicked.connect(self.ms_login); b2 = GlowButton("Выйти"); b2.clicked.connect(self.ms_logout)
        row.addWidget(b1); row.addWidget(b2); ml.addLayout(row)
        r = QHBoxLayout(); r.setSpacing(14); r.addWidget(oc); r.addWidget(mc); l.addLayout(r); l.addStretch()
        self.refresh_account(); return w

    def page_ach(self):
        inner = QWidget(); self.ach_box = QVBoxLayout(inner); self.ach_box.setContentsMargins(0, 0, 6, 0); self.ach_box.setSpacing(10)
        self.fill_ach(); return self.scroll(inner)

    def fill_ach(self):
        while self.ach_box.count():
            it = self.ach_box.takeAt(0)
            if it.widget(): it.widget().deleteLater()
        c = self.cfg
        items = [("Первый запуск", "Запустите Фонд хотя бы раз.", min(1, c["launches"] / 1)),
                 ("Постоянный директор", "10 запусков игры.", min(1, c["launches"] / 10)),
                 ("Час в Фонде", "Проведите в игре 1 час.", min(1, c["seconds"] / 3600)),
                 ("Ночная смена", "Проведите в игре 10 часов.", min(1, c["seconds"] / 36000)),
                 ("Свой стиль", "Установите собственный скин.", 1.0 if self.skin_file().exists() else 0.0),
                 ("Лицензия", "Войдите через аккаунт Microsoft.", 1.0 if c["ms"].get("name") else 0.0),
                 ("Дизайнер", "Смените цветовую тему лаунчера.", 1.0 if c["accent"] != "Красный" else 0.0)]
        done = sum(1 for x in items if x[2] >= 1)
        self.ach_box.addWidget(lbl("Достижения", "h")); self.ach_box.addWidget(lbl(f"Выполнено {done} из {len(items)}", "muted"))
        for t, d, v in items:
            card, cl = card_box(margins=(16, 12, 16, 12), spacing=6)
            row = QHBoxLayout(); row.addWidget(lbl(("✓  " if v >= 1 else "") + t, "cardt")); row.addStretch(); row.addWidget(lbl(f"{int(v * 100)}%", "muted"))
            cl.addLayout(row); cl.addWidget(lbl(d, "muted")); bar = QProgressBar(); bar.setMaximum(100); bar.setValue(int(v * 100)); cl.addWidget(bar)
            self.ach_box.addWidget(card)
        self.ach_box.addStretch()

    def page_settings(self):
        inner = QWidget(); l = QVBoxLayout(inner); l.setContentsMargins(0, 0, 6, 0); l.setSpacing(10)
        l.addWidget(lbl("Настройки", "h"))
        l.addWidget(lbl("ОФОРМЛЕНИЕ", "sec"))
        g = QGridLayout(); g.setSpacing(12)
        c, cl = card_box(hover=False); cl.addWidget(lbl("Цветовая тема", "cardt")); cb = QComboBox(); cb.addItems(list(ACCENTS)); cb.setCurrentText(self.cfg["accent"])
        cb.currentTextChanged.connect(lambda v: (self.set("accent", v), self.apply_theme(), self.hero.set_logo(logo_pixmap(300, "#ffffff")), self.refresh_profile())); cl.addWidget(cb); g.addWidget(c, 0, 0)
        self.module("Прозрачность панелей", "Прозрачность карточек в лаунчере.", "alpha", g, 0, 1, kind="slider", rng=(40, 100), unit="%")
        self.module("Скругление", "Радиус скругления карточек и кнопок.", "radius", g, 1, 0, kind="slider", rng=(2, 22), unit=" px")
        l.addLayout(g)
        l.addWidget(lbl("ИГРА", "sec")); g2 = QGridLayout(); g2.setSpacing(12)
        self.module("Оперативная память", "Память для игры.", "ram", g2, 0, 0, kind="slider", rng=(2, 16), unit=" ГБ")
        self.module("Разрешение", "Размер окна игры.", "res", g2, 0, 1, kind="combo", opts=["1280x720", "1600x900", "1920x1080", "2560x1440"])
        self.module("Графика", "Качество графики.", "graphics", g2, 1, 0, kind="combo", opts=["Низкая", "Средняя", "Высокая", "Ультра"])
        self.module("Язык", "Язык интерфейса игры.", "lang", g2, 1, 1, kind="combo", opts=["Русский", "English"])
        self.module("Полный экран", "Запуск на весь экран.", "fullscreen", g2, 2, 0)
        l.addLayout(g2)
        l.addWidget(lbl("СЛУЖЕБНОЕ", "sec")); row = QHBoxLayout()
        b = GlowButton("Открыть папку игры"); b.clicked.connect(self.open_dir); row.addWidget(b)
        b = GlowButton("Починить установку"); b.clicked.connect(self.repair); row.addWidget(b); row.addStretch(); l.addLayout(row)
        l.addStretch(); return self.scroll(inner)

    def page_about(self):
        w = QWidget(); l = QVBoxLayout(w); l.setContentsMargins(0, 0, 0, 0); l.setSpacing(12)
        l.addWidget(lbl("О проекте", "h"))
        c, cl = card_box(hover=False, margins=(22, 20, 22, 20))
        cl.addWidget(lbl("SCP: Foundation Tycoon — тайкун о собственном Фонде SCP: стройте комплекс, нанимайте персонал, "
                         "содержите аномалии, проводите эксперименты и держите под контролем Совет О5.\n\nУправление: ПКМ по Консоли Директора или клавиша K.\n"
                         "Лаунчер запускает только встроенный мод и не предназначен для других сборок.", wrap=True))
        cl.addWidget(lbl(f"Лаунчер {APP_VERSION}  ·  Minecraft {MC_VERSION}  ·  Fabric", "muted")); l.addWidget(c); l.addStretch(); return w

    # ---------- логика
    def set(self, k, v):
        self.cfg[k] = v; save_cfg(self.cfg)

    def nick_changed(self):
        n = "".join(ch for ch in self.nick.text() if ch.isalnum() or ch == "_") or "Director"
        self.nick.setText(n); self.set("nick", n); self.refresh_profile()

    def skin_file(self): return GAME / "scp_skin.png"

    def refresh_profile(self):
        self.face.setPixmap(face_pixmap(self.skin_file(), 9)); self.skin_big.setPixmap(face_pixmap(self.skin_file(), 22))
        ms = self.cfg["ms"] if self.cfg["account"] == "microsoft" else None
        self.who.setText((ms or {}).get("name") or self.cfg["nick"])
        m = self.cfg["seconds"] // 60
        self.stats.setText(f"Запусков: {self.cfg['launches']}   ·   В игре: {m // 60} ч {m % 60} мин   ·   {'Microsoft' if ms else 'Офлайн'}")

    def refresh_account(self):
        ms = self.cfg["ms"]
        self.ms_state.setText(("Вы вошли как " + ms["name"]) if ms.get("name") else "Не выполнен вход.")
        self.refresh_profile()

    def set_account(self, kind):
        self.set("account", kind); self.refresh_account()

    def ms_login(self):
        cid = self.msid.text().strip()
        if not cid: QMessageBox.information(self, "Microsoft", "Сначала вставьте Azure Client ID."); return
        self.set("ms_client_id", cid)
        try:
            url, state, verifier = mll.microsoft_account.get_secure_login_data(cid, MS_REDIRECT)
            webbrowser.open(url)
            text, ok = QInputDialog.getText(self, "Вход Microsoft", "После входа браузер перейдёт на страницу localhost (она может не открыться).\nСкопируйте адрес из строки браузера и вставьте сюда:")
            if not ok or not text: return
            code = mll.microsoft_account.parse_auth_code_url(text.strip(), state)
            r = mll.microsoft_account.complete_login(cid, None, MS_REDIRECT, code, verifier)
            self.cfg["ms"] = {"name": r["name"], "id": r["id"], "refresh_token": r["refresh_token"]}
            self.set("account", "microsoft"); self.refresh_account()
        except Exception as e:
            QMessageBox.critical(self, "Microsoft", "Не удалось войти:\n" + str(e))

    def ms_logout(self):
        self.cfg["ms"] = {}; self.set("account", "offline"); self.refresh_account()

    def pick_skin(self):
        f, _ = QFileDialog.getOpenFileName(self, "Выберите скин", "", "PNG (*.png)")
        if not f: return
        img = QImage(f)
        if img.isNull() or img.width() != 64 or img.height() != 64:
            QMessageBox.warning(self, "Скин", "Нужен PNG ровно 64×64 пикселя."); return
        GAME.mkdir(parents=True, exist_ok=True); shutil.copy2(f, self.skin_file()); self.refresh_profile()

    def reset_skin(self):
        if self.skin_file().exists(): self.skin_file().unlink()
        self.refresh_profile()

    def open_dir(self):
        GAME.mkdir(parents=True, exist_ok=True)
        if sys.platform == "win32": os.startfile(GAME)  # noqa
        elif sys.platform == "darwin": subprocess.Popen(["open", str(GAME)])
        else: subprocess.Popen(["xdg-open", str(GAME)])

    def repair(self):
        if QMessageBox.question(self, "Починка", "Удалить версии, Java и моды? Миры и скин сохранятся.") != QMessageBox.Yes: return
        for d in ("versions", "mods", "libraries", "runtime"): shutil.rmtree(GAME / d, ignore_errors=True)
        self.stat.setText("Очищено — всё скачается заново при запуске.")

    def launch(self):
        self.nick_changed(); self.play.setEnabled(False)
        self.cfg["launches"] += 1; save_cfg(self.cfg)
        self.worker = LaunchWorker(self.cfg)
        self.worker.status.connect(lambda s: (self.stat.setText(s), self.stat.setStyleSheet("color:#f0b429")))
        self.worker.progress.connect(lambda v, m: (self.bar.setMaximum(m), self.bar.setValue(v)))
        self.worker.ms_updated.connect(lambda d: (self.cfg.update(ms=d), save_cfg(self.cfg)))
        self.worker.game_started.connect(self.on_started); self.worker.game_closed.connect(self.on_closed); self.worker.failed.connect(self.on_failed)
        self.worker.start()

    def on_started(self):
        self.stat.setText("Игра запущена"); self.sub.setText("Закройте игру, чтобы вернуться."); self.bar.setValue(self.bar.maximum()); self.hide()

    def on_closed(self, code, secs):
        self.cfg["seconds"] += secs; save_cfg(self.cfg); self.refresh_profile(); self.show(); self.play.setEnabled(True)
        ok = code == 0
        self.stat.setText("Готов к запуску" if ok else f"Игра завершилась с кодом {code}")
        self.stat.setStyleSheet("color:#4cd98a" if ok else "color:#ff6a5e"); self.sub.setText("Ваш мир создастся автоматически")

    def on_failed(self, msg):
        self.play.setEnabled(True); self.stat.setText("Ошибка"); self.stat.setStyleSheet("color:#ff6a5e"); self.sub.setText(msg[:80])
        QMessageBox.critical(self, "Ошибка запуска", msg)

    def showEvent(self, e):
        super().showEvent(e)
        if THEME["anim"]:
            self.setWindowOpacity(0.0); a = QPropertyAnimation(self, b"windowOpacity", self); a.setDuration(320); a.setStartValue(0.0); a.setEndValue(1.0); a.start(); self._open = a

    def mousePressEvent(self, e):
        if e.button() == Qt.LeftButton and e.position().y() < 46: self.drag = e.globalPosition().toPoint() - self.frameGeometry().topLeft()

    def mouseMoveEvent(self, e):
        if self.drag is not None and e.buttons() & Qt.LeftButton: self.move(e.globalPosition().toPoint() - self.drag)

    def mouseReleaseEvent(self, _): self.drag = None


def main():
    app = QApplication(sys.argv); w = Launcher(); w.show()
    if "--screenshot" in sys.argv:
        i = sys.argv.index("--screenshot"); out = sys.argv[i + 1]; page = int(sys.argv[i + 2]) if len(sys.argv) > i + 2 else 0
        def snap():
            w.pages.setCurrentIndex(page); w.navgroup.button(page).setChecked(True)
            QTimer.singleShot(700, lambda: (w.grab().save(out), app.quit()))
        QTimer.singleShot(900, snap)
    sys.exit(app.exec())


if __name__ == "__main__":
    main()
