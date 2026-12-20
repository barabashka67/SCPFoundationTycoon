"""SCP: Foundation Tycoon Launcher — запускает ТОЛЬКО встроенный мод (Fabric 1.20.1)."""
import hashlib, json, os, subprocess, sys, time, urllib.request, uuid, shutil, math
from pathlib import Path

from PySide6.QtCore import Qt, QThread, Signal, QPoint, QRectF, QTimer
from PySide6.QtGui import (QColor, QFont, QImage, QLinearGradient, QPainter, QPixmap, QIcon, QBrush, QPen, QPolygonF)
from PySide6.QtWidgets import (QApplication, QCheckBox, QComboBox, QFileDialog, QFrame, QHBoxLayout, QLabel, QLineEdit,
                               QMessageBox, QProgressBar, QPushButton, QSlider, QStackedWidget, QVBoxLayout, QWidget,
                               QButtonGroup, QPlainTextEdit, QGraphicsDropShadowEffect)
from PySide6.QtCore import QPointF
from PySide6.QtSvg import QSvgRenderer

import minecraft_launcher_lib as mll

APP_VERSION = "1.0.0"
MC_VERSION = "1.20.1"
MOD_PREFIX = "scp-foundation-tycoon"


def res_path(rel: str) -> Path:
    base = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))
    return base / rel


def data_dir() -> Path:
    if sys.platform == "win32":
        root = Path(os.environ.get("APPDATA", Path.home()))
    elif sys.platform == "darwin":
        root = Path.home() / "Library/Application Support"
    else:
        root = Path.home() / ".local/share"
    return root / ".scp-foundation-tycoon"


GAME = data_dir()
CFG_PATH = GAME / "launcher_config.json"
DEFAULTS = {"nick": "Director", "account_mode": "offline", "ram": 4, "res": "1920x1080", "graphics": "Высокая", "lang": "Русский",
            "fullscreen": False, "render": 12, "slim": False, "launches": 0, "seconds": 0}


def load_cfg():
    try:
        return {**DEFAULTS, **json.loads(CFG_PATH.read_text(encoding="utf-8"))}
    except Exception:
        return dict(DEFAULTS)


def save_cfg(c):
    GAME.mkdir(parents=True, exist_ok=True)
    CFG_PATH.write_text(json.dumps(c, ensure_ascii=False, indent=2), encoding="utf-8")


def offline_uuid(name: str) -> str:
    h = bytearray(hashlib.md5(("OfflinePlayer:" + name).encode()).digest())
    h[6] = (h[6] & 0x0F) | 0x30
    h[8] = (h[8] & 0x3F) | 0x80
    return str(uuid.UUID(bytes=bytes(h)))


def write_options(c):
    """Применяет настройки лаунчера к options.txt (не трогая остальные)."""
    f = GAME / "options.txt"
    opts = {}
    if f.exists():
        for line in f.read_text(encoding="utf-8").splitlines():
            if ":" in line:
                k, v = line.split(":", 1)
                opts[k] = v
    opts["lang"] = "ru_ru" if c["lang"] == "Русский" else "en_us"
    opts["graphicsMode"] = {"Низкая": "0", "Средняя": "1", "Высокая": "1", "Ультра": "2"}.get(c["graphics"], "1")
    opts["renderDistance"] = str(c["render"])
    opts["fullscreen"] = "true" if c["fullscreen"] else "false"
    opts["tutorialStep"] = "none"
    f.write_text("\n".join(f"{k}:{v}" for k, v in opts.items()) + "\n", encoding="utf-8")


# ------------------------------------------------------------------ фоновая работа
class LaunchWorker(QThread):
    status = Signal(str)
    progress = Signal(int, int)
    finished_ok = Signal()
    failed = Signal(str)
    game_started = Signal()
    game_closed = Signal(int)

    def __init__(self, cfg):
        super().__init__()
        self.cfg = dict(cfg)
        self._max = 1

    def run(self):
        try:
            GAME.mkdir(parents=True, exist_ok=True)
            self.status.emit("Проверка Fabric…")
            cb = {"setStatus": lambda s: self.status.emit(s),
                  "setProgress": lambda v: self.progress.emit(v, self._max),
                  "setMax": lambda v: setattr(self, "_max", max(1, v))}
            vid = self.find_version()
            if not vid:
                self.status.emit("Установка Minecraft 1.20.1…")
                mll.install.install_minecraft_version(MC_VERSION, str(GAME), callback=cb)

                # Fabric's installer is a Java program. Install the official
                # Mojang runtime for this Minecraft version instead of assuming
                # that the user has java.exe on PATH.
                self.status.emit("Подготовка Java 17…")
                runtime_info = mll.runtime.get_version_runtime_information(MC_VERSION, str(GAME))
                java_path = None
                if runtime_info and runtime_info.get("name"):
                    runtime_name = runtime_info["name"]
                    installed = mll.runtime.get_installed_jvm_runtimes(str(GAME))
                    if runtime_name not in installed:
                        mll.runtime.install_jvm_runtime(runtime_name, str(GAME), callback=cb)
                    java_path = mll.runtime.get_executable_path(runtime_name, str(GAME))

                if not java_path:
                    java_path = shutil.which("java")
                if not java_path:
                    raise RuntimeError("Не удалось подготовить Java 17. Проверьте подключение к интернету и повторите попытку.")

                self.status.emit("Установка Fabric…")
                mll.fabric.install_fabric(MC_VERSION, str(GAME), callback=cb, java=java_path)
                vid = self.find_version()
            if not vid:
                raise RuntimeError("Не удалось установить Fabric.")
            self.sync_mods()
            write_options(self.cfg)
            self.write_skin_flags()
            self.status.emit("Запуск…")
            c = self.cfg
            if c.get("account_mode", "offline") == "microsoft":
                raise RuntimeError(
                    "Вход Microsoft пока не настроен: для официального OAuth нужен зарегистрированный "
                    "Microsoft/Azure Application Client ID. Выберите «Офлайн-профиль» для локальной "
                    "одиночной игры. Этот режим не даёт доступ к серверам, требующим лицензионную авторизацию."
                )

            # Локальный профиль Minecraft для одиночной игры; не подменяет Microsoft-сессию.
            username = c["nick"]
            options = {
                "username": username,
                "uuid": offline_uuid(username),
                "token": "0",
                "user_type": "legacy",
                "version": vid,
                "gameDirectory": str(GAME),
                "launcherName": "SCP Foundation Tycoon",
                "launcherVersion": APP_VERSION,
            }
            cmd = mll.command.get_minecraft_command(vid, str(GAME), options)
            flags = 0x08000000 if sys.platform == "win32" else 0  # CREATE_NO_WINDOW
            proc = subprocess.Popen(cmd, cwd=str(GAME), creationflags=flags)
            self.game_started.emit()
            t0 = time.time()
            code = proc.wait()
            self.cfg["seconds"] = int(time.time() - t0)
            self.game_closed.emit(code)
        except Exception as e:  # noqa
            self.failed.emit(str(e))

    def find_version(self):
        for v in mll.utils.get_installed_versions(str(GAME)):
            if v["id"].startswith("fabric-loader-") and v["id"].endswith("-" + MC_VERSION):
                return v["id"]
        return None

    def sync_mods(self):
        """Оставляет в mods только наш мод и Fabric API — больше ничего."""
        mods = GAME / "mods"
        mods.mkdir(exist_ok=True)
        bundled = sorted(res_path("mods").glob(MOD_PREFIX + "*.jar"))
        if not bundled:
            raise RuntimeError("Мод не вшит в лаунчер: положите собранный .jar в папку launcher/mods и пересоберите.")
        mod = bundled[-1]
        api = next((p for p in mods.glob("fabric-api*.jar")), None)
        if api is None:
            self.status.emit("Загрузка Fabric API…")
            api = self.download_fabric_api(mods)
        for p in mods.glob("*.jar"):
            if p.name != api.name and p.name != mod.name:
                p.unlink()
        dst = mods / mod.name
        if not dst.exists() or dst.stat().st_size != mod.stat().st_size:
            shutil.copy2(mod, dst)

    def download_fabric_api(self, mods: Path) -> Path:
        url = ('https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%5B%22' + MC_VERSION +
               '%22%5D&loaders=%5B%22fabric%22%5D')
        req = urllib.request.Request(url, headers={"User-Agent": "SCP-Foundation-Tycoon-Launcher/1.0"})
        versions = json.load(urllib.request.urlopen(req, timeout=30))
        if not versions:
            raise RuntimeError("Fabric API для " + MC_VERSION + " не найден.")
        f = next((x for x in versions[0]["files"] if x.get("primary")), versions[0]["files"][0])
        dst = mods / f["filename"]
        req = urllib.request.Request(f["url"], headers={"User-Agent": "SCP-Foundation-Tycoon-Launcher/1.0"})
        data = urllib.request.urlopen(req, timeout=60).read()
        if hashlib.sha512(data).hexdigest() != f["hashes"]["sha512"]:
            raise RuntimeError("Контрольная сумма Fabric API не совпала.")
        dst.write_bytes(data)
        return dst

    def write_skin_flags(self):
        flag = GAME / "scp_skin_slim.flag"
        if self.cfg["slim"]:
            flag.write_text("slim")
        elif flag.exists():
            flag.unlink()


# ------------------------------------------------------------------ рисованные виджеты
RED = "#d12a1f"


def logo_pixmap(size, color=None):
    pm = QPixmap(str(res_path("assets/logo.png")))
    pm = pm.scaled(size, size, Qt.KeepAspectRatio, Qt.SmoothTransformation)
    if color:
        p = QPainter(pm)
        p.setCompositionMode(QPainter.CompositionMode_SourceIn)
        p.fillRect(pm.rect(), QColor(color))
        p.end()
    return pm


class Banner(QWidget):
    """Animated terminal hero with transparent SCP artwork."""
    def __init__(self):
        super().__init__(); self.setFixedHeight(184); self.frame=0
        self.art=QSvgRenderer(str(res_path("assets/scp173.svg")))
        self.timer=QTimer(self); self.timer.timeout.connect(self.tick); self.timer.start(40)
    def tick(self): self.frame+=1; self.update()
    def paintEvent(self, _):
        p=QPainter(self); p.setRenderHint(QPainter.Antialiasing); w,h=self.width(),self.height()
        g=QLinearGradient(0,0,w,h); g.setColorAt(0,QColor("#17191b")); g.setColorAt(.6,QColor("#0a0d0e")); g.setColorAt(1,QColor("#21100f"))
        p.setPen(Qt.NoPen); p.setBrush(g); p.drawRoundedRect(self.rect(),9,9)
        p.setPen(QPen(QColor("#34383b"),1)); p.setBrush(Qt.NoBrush); p.drawRoundedRect(QRectF(1,1,w-2,h-2),9,9)
        p.setPen(QPen(QColor(180,190,195,13),1))
        for x in range(12,w,24): p.drawLine(x,0,x,h)
        for y in range(12,h,24): p.drawLine(0,y,w,y)
        p.setPen(QPen(QColor("#d52c24"),2)); p.drawLine(18,18,58,18)
        p.setPen(QColor("#aeb5b8")); p.setFont(QFont("Consolas",8)); p.drawText(20,37,"SITE-19 // DIRECTOR TERMINAL")
        p.setPen(QColor("#f0f0ed")); p.setFont(QFont("Consolas",23,QFont.Bold)); p.drawText(20,83,"SCP FOUNDATION")
        p.setPen(QColor("#e04438")); p.setFont(QFont("Consolas",25,QFont.Bold)); p.drawText(20,116,"TYCOON")
        p.setPen(QColor("#aab0b2")); p.setFont(QFont("Consolas",9)); p.drawText(21,143,"> CONTAIN. RESEARCH. EXPAND.")
        p.setPen(QColor("#6c777a")); p.drawText(21,164,"SYSTEM READY / BUILD "+APP_VERSION)
        phase=self.frame*.045; x=w-220+math.sin(phase)*7; y=5+math.sin(phase*.65)*3
        p.save(); p.translate(x+100,y+88); p.rotate(math.sin(phase)*2.2); self.art.render(p,QRectF(-94,-88,188,176)); p.restore()
        p.setBrush(QColor("#e13b30" if (self.frame//18)%2==0 else "#7e201b")); p.setPen(Qt.NoPen); p.drawEllipse(w-24,17,7,7); p.end()


def face_pixmap(path: Path, scale=8):
    img = QImage(str(path)) if path and path.exists() else QImage()
    pm = QPixmap(64, 64)
    pm.fill(QColor("#1c1c20"))
    if not img.isNull() and img.width() == 64 and img.height() >= 32:
        p = QPainter(pm)
        p.drawImage(8, 8, img.copy(8, 8, 8, 8)); p.drawImage(8, 8, img.copy(40, 8, 8, 8))
        p.end()
        out = QPixmap(64, 64); out.fill(Qt.transparent)
        p = QPainter(out); p.drawImage(0, 0, img.copy(8, 8, 8, 8).scaled(64, 64)); p.drawImage(0, 0, img.copy(40, 8, 8, 8).scaled(64, 64)); p.end()
        return out.scaled(8 * scale, 8 * scale, Qt.KeepAspectRatio, Qt.FastTransformation)
    p = QPainter(pm); p.setPen(Qt.NoPen); p.setBrush(QColor("#3a3a44")); p.drawRect(8, 8, 48, 48)
    p.setBrush(QColor("#d12a1f")); p.drawRect(18, 28, 10, 6); p.drawRect(36, 28, 10, 6); p.end()
    return pm.scaled(8 * scale, 8 * scale, Qt.KeepAspectRatio, Qt.FastTransformation)


QSS = f"""
* {{ font-family: 'Segoe UI', 'Noto Sans', Arial; color: #e6e6ea; font-size: 13px; }}
#root {{ background: #0c0c0e; border: 1px solid #2a2a30; border-radius: 10px; }}
#side {{ background: #101013; border-right: 1px solid #1d1d22; border-top-left-radius: 10px; border-bottom-left-radius: 10px; }}
#top {{ background: transparent; }}
#card {{ background: #141417; border: 1px solid #222228; border-radius: 8px; }}
QLabel#h {{ font-size: 15px; font-weight: 600; }}
QLabel#muted {{ color: #8b8b95; }}
QPushButton#nav {{ text-align: left; padding: 11px 16px; border: none; border-left: 3px solid transparent; background: transparent; color: #b9b9c2; font-size: 14px; }}
QPushButton#nav:hover {{ background: #17171b; }}
QPushButton#nav:checked {{ background: #2a1212; border-left: 3px solid {RED}; color: white; }}
QPushButton#btn {{ background: #1d1d22; border: 1px solid #2c2c33; border-radius: 6px; padding: 8px 14px; }}
QPushButton#btn:hover {{ background: #26262d; }}
QPushButton#play {{ background: qlineargradient(x1:0,y1:0,x2:0,y2:1, stop:0 #e0392d, stop:1 #a81c14); border: 1px solid #ff5a4a; border-radius: 8px; font-size: 20px; font-weight: 700; padding: 14px; color: white; }}
QPushButton#play:hover {{ background: qlineargradient(x1:0,y1:0,x2:0,y2:1, stop:0 #f04a3c, stop:1 #b92018); }}
QPushButton#play:disabled {{ background: #3a2220; border-color: #4a2a28; color: #888; }}
QPushButton#win {{ background: transparent; border: none; font-size: 16px; color: #9a9aa4; padding: 4px 10px; }}
QPushButton#win:hover {{ color: white; background: #25252b; }}
QComboBox, QLineEdit {{ background: #1a1a1f; border: 1px solid #2c2c33; border-radius: 5px; padding: 5px 8px; }}
QComboBox QAbstractItemView {{ background: #1a1a1f; selection-background-color: #5a1a16; }}
QProgressBar {{ background: #1a1a1f; border: none; border-radius: 4px; height: 8px; text-align: center; color: transparent; }}
QProgressBar::chunk {{ background: {RED}; border-radius: 4px; }}
QCheckBox::indicator {{ width: 16px; height: 16px; border-radius: 3px; border: 1px solid #3a3a42; background: #1a1a1f; }}
QCheckBox::indicator:checked {{ background: #2f6fe4; border-color: #2f6fe4; }}
QSlider::groove:horizontal {{ height: 4px; background: #2a2a30; border-radius: 2px; }}
QSlider::sub-page:horizontal {{ background: {RED}; border-radius: 2px; }}
QSlider::handle:horizontal {{ width: 14px; margin: -6px 0; border-radius: 7px; background: #f0f0f4; }}
"""


def card(layout_cls=QVBoxLayout):
    f = QFrame(); f.setObjectName("card")
    l = layout_cls(f); l.setContentsMargins(14, 12, 14, 12); l.setSpacing(8)
    return f, l


def label(text, name=None):
    l = QLabel(text)
    if name: l.setObjectName(name)
    return l


# ------------------------------------------------------------------ окно
class Launcher(QWidget):
    def __init__(self):
        super().__init__()
        self.cfg = load_cfg()
        self.worker = None
        self.drag = None
        self.setWindowFlags(Qt.FramelessWindowHint | Qt.Window)
        self.setAttribute(Qt.WA_TranslucentBackground)
        self.setWindowTitle("SCP: Foundation Launcher")
        self.setWindowIcon(QIcon(logo_pixmap(64, "#d12a1f")))
        self.resize(940, 620)
        self.setStyleSheet(QSS)

        outer = QVBoxLayout(self); outer.setContentsMargins(0, 0, 0, 0)
        root = QFrame(); root.setObjectName("root"); outer.addWidget(root)
        rl = QHBoxLayout(root); rl.setContentsMargins(0, 0, 0, 0); rl.setSpacing(0)

        # ---- боковая панель
        side = QFrame(); side.setObjectName("side"); side.setFixedWidth(236)
        sl = QVBoxLayout(side); sl.setContentsMargins(0, 14, 0, 14); sl.setSpacing(2)
        head = QHBoxLayout(); head.setContentsMargins(16, 0, 10, 14)
        lg = QLabel(); lg.setPixmap(logo_pixmap(44)); head.addWidget(lg)
        t = QVBoxLayout(); t.setSpacing(0)
        t.addWidget(label("SCP: Foundation Launcher")); t.itemAt(0).widget().setStyleSheet("font-weight:600"); t.addWidget(label("Build · Research · Contain", "muted"))
        head.addLayout(t); sl.addLayout(head)
        self.pages = QStackedWidget()
        self.navgroup = QButtonGroup(self)
        for i, name in enumerate(["Главная", "Скины", "Настройки", "О проекте", "Терминал"]):
            b = QPushButton(name); b.setObjectName("nav"); b.setCheckable(True); b.setCursor(Qt.PointingHandCursor)
            self.navgroup.addButton(b, i); sl.addWidget(b)
            b.clicked.connect(lambda _, k=i: self.pages.setCurrentIndex(k))
        self.navgroup.button(0).setChecked(True)
        sl.addStretch()
        bg = QLabel(); bg.setPixmap(logo_pixmap(120, "#1b1b20")); bg.setAlignment(Qt.AlignCenter); sl.addWidget(bg)
        sl.addStretch()
        self.srv = label("●  Версия: " + APP_VERSION + "  ·  MC " + MC_VERSION, "muted"); self.srv.setContentsMargins(16, 0, 0, 0)
        sl.addWidget(self.srv)
        rl.addWidget(side)

        # ---- правая часть
        right = QVBoxLayout(); right.setContentsMargins(16, 6, 16, 16); right.setSpacing(10)
        top = QHBoxLayout(); top.addStretch()
        for sym, fn in [("–", self.showMinimized), ("✕", self.close)]:
            b = QPushButton(sym); b.setObjectName("win"); b.clicked.connect(fn); top.addWidget(b)
        right.addLayout(top)
        right.addWidget(self.pages, 1)

        self.pages.addWidget(self.page_home())
        self.pages.addWidget(self.page_skins())
        self.pages.addWidget(self.page_settings())
        self.pages.addWidget(self.page_about())
        self.pages.addWidget(self.page_terminal())

        # ---- запуск
        bottom = QHBoxLayout(); bottom.setSpacing(12)
        self.play = QPushButton("  Запустить Фонд  ›"); self.play.setObjectName("play"); self.play.setCursor(Qt.PointingHandCursor)
        self.play.setMinimumHeight(58); self.play.clicked.connect(self.launch)
        bottom.addWidget(self.play, 3)
        sc, sl2 = card(); self.stat = label("Готов к запуску!"); self.stat.setStyleSheet("color:#4cd964;font-weight:600")
        self.sub = label("Ваш мир будет создан автоматически.", "muted"); self.bar = QProgressBar(); self.bar.setFixedHeight(8); self.bar.setValue(0)
        sl2.addWidget(self.stat); sl2.addWidget(self.sub); sl2.addWidget(self.bar)
        bottom.addWidget(sc, 2)
        right.addLayout(bottom)
        rl.addLayout(right, 1)
        glow = QGraphicsDropShadowEffect(self.play); glow.setBlurRadius(26); glow.setOffset(0,0); glow.setColor(QColor(210,42,31,125)); self.play.setGraphicsEffect(glow)
        self.refresh_profile()

    # ---------- страницы
    def page_home(self):
        w = QWidget(); l = QVBoxLayout(w); l.setContentsMargins(0, 0, 0, 0); l.setSpacing(10)
        l.addWidget(Banner())
        l.addWidget(label("▶  Ваш профиль", "h"))
        auth_card, auth_layout = card()
        auth_layout.addWidget(label("Способ входа", "h"))
        self.account_mode = QComboBox()
        self.account_mode.addItems(["Офлайн-профиль (одиночная игра)", "Microsoft (официальный вход)"])
        self.account_mode.setCurrentIndex(1 if self.cfg.get("account_mode") == "microsoft" else 0)
        self.account_mode.currentIndexChanged.connect(self.account_mode_changed)
        auth_layout.addWidget(self.account_mode)
        self.auth_hint = label("", "muted")
        auth_layout.addWidget(self.auth_hint)
        self.update_auth_hint()
        l.addWidget(auth_card)
        pc, pl = card(QHBoxLayout); pl.setSpacing(16)
        self.face = QLabel(); self.face.setFixedSize(84, 84); pl.addWidget(self.face)
        col = QVBoxLayout()
        self.nick = QLineEdit(self.cfg["nick"]); self.nick.setMaxLength(16); self.nick.setFixedWidth(220)
        self.nick.editingFinished.connect(self.nick_changed)
        col.addWidget(self.nick); col.addWidget(label("Директор Фонда", "muted"))
        self.stats = label(""); col.addWidget(self.stats); pl.addLayout(col); pl.addStretch()
        b = QPushButton("👕  Сменить скин"); b.setObjectName("btn"); b.clicked.connect(lambda: (self.pages.setCurrentIndex(1), self.navgroup.button(1).setChecked(True)))
        pl.addWidget(b, 0, Qt.AlignTop)
        l.addWidget(pc)
        l.addWidget(label("⚙  Настройки игры", "h"))
        gc, gl = card(QHBoxLayout)
        form = QVBoxLayout()
        self.cb_res = self.combo(["1280x720", "1600x900", "1920x1080", "2560x1440"], "res", form, "Разрешение:")
        self.cb_gfx = self.combo(["Низкая", "Средняя", "Высокая", "Ультра"], "graphics", form, "Графика:")
        self.cb_lang = self.combo(["Русский", "English"], "lang", form, "Язык:")
        gl.addLayout(form); gl.addStretch()
        self.chk_fs = QCheckBox("Полный экран"); self.chk_fs.setChecked(self.cfg["fullscreen"])
        self.chk_fs.toggled.connect(lambda v: self.set("fullscreen", v)); gl.addWidget(self.chk_fs, 0, Qt.AlignTop)
        l.addWidget(gc); l.addStretch()
        return w

    def account_mode_changed(self, index):
        self.set("account_mode", "microsoft" if index == 1 else "offline")
        self.update_auth_hint()

    def update_auth_hint(self):
        if self.cfg.get("account_mode") == "microsoft":
            self.auth_hint.setText(
                "Microsoft: официальный вход ещё требует Client ID зарегистрированного приложения. "
                "Пока запуск в этом режиме заблокирован; пароль Microsoft лаунчер не запрашивает."
            )
        else:
            self.auth_hint.setText(
                "Локальный профиль без Microsoft. Предназначен для одиночного мира; "
                "серверы с проверкой лицензии недоступны."
            )

    def combo(self, items, key, layout, text):
        row = QHBoxLayout(); row.addWidget(label(text), 1)
        cb = QComboBox(); cb.addItems(items); cb.setCurrentText(str(self.cfg[key])); cb.setFixedWidth(180)
        cb.currentTextChanged.connect(lambda v: self.set(key, v)); row.addWidget(cb); layout.addLayout(row)
        return cb

    def page_skins(self):
        w = QWidget(); l = QVBoxLayout(w); l.setContentsMargins(0, 0, 0, 0); l.setSpacing(10)
        l.addWidget(label("Скины", "h"))
        c, cl = card(QHBoxLayout); cl.setSpacing(18)
        self.skin_big = QLabel(); self.skin_big.setFixedSize(160, 160); cl.addWidget(self.skin_big)
        col = QVBoxLayout()
        col.addWidget(label("Загрузите свой скин (PNG 64×64). Он появится в игре на вашем персонаже.", "muted"))
        b1 = QPushButton("Выбрать файл скина…"); b1.setObjectName("btn"); b1.clicked.connect(self.pick_skin); col.addWidget(b1)
        b2 = QPushButton("Сбросить скин"); b2.setObjectName("btn"); b2.clicked.connect(self.reset_skin); col.addWidget(b2)
        self.chk_slim = QCheckBox("Тонкие руки (Alex / slim)"); self.chk_slim.setChecked(self.cfg["slim"])
        self.chk_slim.toggled.connect(lambda v: self.set("slim", v)); col.addWidget(self.chk_slim)
        col.addWidget(label("Скин можно обновить и внутри игры: Консоль Директора → Обзор → «Обновить скин».", "muted"))
        col.addStretch(); cl.addLayout(col, 1)
        l.addWidget(c); l.addStretch()
        return w

    def page_settings(self):
        w = QWidget(); l = QVBoxLayout(w); l.setContentsMargins(0, 0, 0, 0); l.setSpacing(10)
        l.addWidget(label("Настройки", "h"))
        c, cl = card()
        self.ram_l = label(f"Оперативная память: {self.cfg['ram']} ГБ")
        s = QSlider(Qt.Horizontal); s.setRange(2, 16); s.setValue(self.cfg["ram"])
        s.valueChanged.connect(lambda v: (self.set("ram", v), self.ram_l.setText(f"Оперативная память: {v} ГБ")))
        cl.addWidget(self.ram_l); cl.addWidget(s)
        self.rd_l = label(f"Дальность прорисовки: {self.cfg['render']} чанков")
        s2 = QSlider(Qt.Horizontal); s2.setRange(4, 32); s2.setValue(self.cfg["render"])
        s2.valueChanged.connect(lambda v: (self.set("render", v), self.rd_l.setText(f"Дальность прорисовки: {v} чанков")))
        cl.addWidget(self.rd_l); cl.addWidget(s2)
        b = QPushButton("Открыть папку игры"); b.setObjectName("btn"); b.clicked.connect(self.open_dir); cl.addWidget(b, 0, Qt.AlignLeft)
        b = QPushButton("Переустановить мод и Fabric (починить)"); b.setObjectName("btn"); b.clicked.connect(self.repair); cl.addWidget(b, 0, Qt.AlignLeft)
        l.addWidget(c); l.addStretch()
        return w

    def page_about(self):
        w = QWidget(); l = QVBoxLayout(w); l.setContentsMargins(0, 0, 0, 0); l.setSpacing(10)
        l.addWidget(label("О проекте", "h"))
        c, cl = card()
        cl.addWidget(label("SCP: Foundation Tycoon — тайкун про собственный Фонд SCP.\n"
                           "Стройте комплекс, нанимайте персонал, содержите аномалии, проводите эксперименты\n"
                           "и держите под контролем Совет О5.\n\n"
                           "Управление: ПКМ по Консоли Директора или клавиша K.\n"
                           "Лаунчер запускает только встроенный мод и не предназначен для других сборок."))
        cl.addWidget(label(f"Версия лаунчера {APP_VERSION}  ·  Minecraft {MC_VERSION}  ·  Fabric", "muted"))
        l.addWidget(c); l.addStretch()
        return w


    def page_terminal(self):
        w=QWidget(); l=QVBoxLayout(w); l.setContentsMargins(0,0,0,0); l.setSpacing(8)
        l.addWidget(label("DIRECTOR CONSOLE / COMMAND INTERFACE","h"))
        self.term_output=QPlainTextEdit(); self.term_output.setObjectName("terminal"); self.term_output.setReadOnly(True); self.term_output.setMaximumBlockCount(500)
        self.term_output.appendPlainText("SCP FOUNDATION // SITE-19\nSecure terminal initialized.\nType 'help' to list available commands.\n")
        l.addWidget(self.term_output,1)
        row=QHBoxLayout(); prompt=label("director@site-19:~$"); prompt.setStyleSheet("color:#e04a3e;font-family:Consolas,monospace;font-weight:bold"); row.addWidget(prompt)
        self.term_input=QLineEdit(); self.term_input.setObjectName("terminalInput"); self.term_input.setPlaceholderText("Введите команду…"); self.term_input.returnPressed.connect(self.run_terminal_command); row.addWidget(self.term_input,1)
        l.addLayout(row); l.addWidget(label("help · status · launch · open · repair · version · clear","muted")); return w

    def terminal_write(self, message):
        self.term_output.appendPlainText(message)

    def run_terminal_command(self):
        command=self.term_input.text().strip(); self.term_input.clear()
        if not command: return
        self.terminal_write("director@site-19:~$ "+command); cmd=command.lower()
        if cmd=="help": self.terminal_write("help — команды\nstatus — состояние\nlaunch — запуск игры\nopen — папка игры\nrepair — восстановление\nversion — версии\nclear — очистить журнал")
        elif cmd=="status": self.terminal_write("STATUS: READY\nMinecraft: "+MC_VERSION+"\nProfile: "+self.cfg.get("nick","Director")+"\nLaunches: "+str(self.cfg.get("launches",0)))
        elif cmd=="launch": self.terminal_write("[BOOT] Starting Foundation environment…"); self.launch()
        elif cmd=="open": self.terminal_write("[FS] Opening game directory…"); self.open_dir()
        elif cmd=="repair": self.terminal_write("[MAINTENANCE] Repair requested."); self.repair()
        elif cmd=="version": self.terminal_write("SCP FOUNDATION TYCOON "+APP_VERSION+" / MINECRAFT "+MC_VERSION+" / FABRIC")
        elif cmd=="clear": self.term_output.clear()
        else: self.terminal_write("ERROR: unknown command. Type 'help'.")


    # ---------- логика
    def set(self, k, v):
        self.cfg[k] = v; save_cfg(self.cfg)

    def nick_changed(self):
        n = "".join(ch for ch in self.nick.text() if ch.isalnum() or ch == "_") or "Director"
        self.nick.setText(n); self.set("nick", n)

    def skin_file(self):
        return GAME / "scp_skin.png"

    def refresh_profile(self):
        self.face.setPixmap(face_pixmap(self.skin_file(), 10))
        self.skin_big.setPixmap(face_pixmap(self.skin_file(), 20))
        mins = self.cfg["seconds"] // 60
        self.stats.setText(f"Запусков: {self.cfg['launches']}   ·   В игре: {mins // 60} ч {mins % 60} мин")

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
        if QMessageBox.question(self, "Починка", "Удалить установленные версии и моды? Миры и скин сохранятся.") != QMessageBox.Yes: return
        for d in ("versions", "mods", "libraries"):
            shutil.rmtree(GAME / d, ignore_errors=True)
        self.stat.setText("Файлы очищены — при запуске всё скачается заново.")

    def launch(self):
        self.nick_changed()
        self.play.setEnabled(False)
        self.cfg["launches"] += 1; save_cfg(self.cfg)
        self.worker = LaunchWorker(self.cfg)
        self.worker.status.connect(lambda s: (self.stat.setText(s), self.stat.setStyleSheet("color:#f0b429;font-weight:600")))
        self.worker.progress.connect(lambda v, m: (self.bar.setMaximum(m), self.bar.setValue(v)))
        self.worker.game_started.connect(self.on_started)
        self.worker.game_closed.connect(self.on_closed)
        self.worker.failed.connect(self.on_failed)
        self.worker.start()

    def on_started(self):
        self.stat.setText("Игра запущена"); self.sub.setText("Закройте игру, чтобы вернуться в лаунчер.")
        self.bar.setValue(self.bar.maximum()); self.hide()

    def on_closed(self, code):
        self.cfg["seconds"] += self.worker.cfg.get("seconds", 0) if self.worker else 0
        save_cfg(self.cfg); self.refresh_profile()
        self.show(); self.play.setEnabled(True)
        self.stat.setText("Готов к запуску!" if code == 0 else f"Игра завершилась с кодом {code}")
        self.stat.setStyleSheet("color:#4cd964;font-weight:600" if code == 0 else "color:#ff6a5e;font-weight:600")
        self.sub.setText("Ваш мир будет создан автоматически.")

    def on_failed(self, msg):
        self.play.setEnabled(True)
        self.stat.setText("Ошибка"); self.stat.setStyleSheet("color:#ff6a5e;font-weight:600"); self.sub.setText(msg[:90])
        QMessageBox.critical(self, "Ошибка запуска", msg)

    # ---------- перетаскивание окна
    def mousePressEvent(self, e):
        if e.button() == Qt.LeftButton and e.position().y() < 44:
            self.drag = e.globalPosition().toPoint() - self.frameGeometry().topLeft()

    def mouseMoveEvent(self, e):
        if self.drag is not None and e.buttons() & Qt.LeftButton:
            self.move(e.globalPosition().toPoint() - self.drag)

    def mouseReleaseEvent(self, _):
        self.drag = None


def main():
    app = QApplication(sys.argv)
    w = Launcher(); w.show()
    if "--screenshot" in sys.argv:
        QTimer.singleShot(400, lambda: (w.grab().save(sys.argv[sys.argv.index("--screenshot") + 1]), app.quit()))
    sys.exit(app.exec())


if __name__ == "__main__":
    main()
