"""Визуальная система лаунчера (стиль PlanClient): стекло, мягкое свечение, плавные анимации."""
import math, random
from PySide6.QtCore import (Qt, QVariantAnimation, QEasingCurve, QRectF, QPointF, QTimer, QPropertyAnimation, Property)
from PySide6.QtGui import (QColor, QPainter, QLinearGradient, QRadialGradient, QPen, QBrush, QFont, QPainterPath, QPixmap)
from PySide6.QtWidgets import QPushButton, QFrame, QAbstractButton, QWidget, QSizePolicy

ACCENTS = {"Красный": "#d93a2c", "Графит": "#aab0bd", "Синий": "#3b82f6", "Фиолетовый": "#8b5cf6"}
THEME = {"accent": "#d93a2c", "alpha": 0.92, "radius": 12, "anim": True}


def col(h, a=1.0):
    c = QColor(h); c.setAlphaF(max(0.0, min(1.0, a))); return c


def lerp(a, b, t): return a + (b - a) * t


class Hoverable:
    """Плавное значение наведения 0..1."""
    def _init_hover(self):
        self._h = 0.0
        self._ha = QVariantAnimation(self)
        self._ha.setDuration(180); self._ha.setEasingCurve(QEasingCurve.OutCubic)
        self._ha.valueChanged.connect(self._set_h)

    def _set_h(self, v):
        self._h = float(v); self.update()

    def _go(self, target):
        if not THEME["anim"]:
            self._set_h(target); return
        self._ha.stop(); self._ha.setStartValue(self._h); self._ha.setEndValue(target); self._ha.start()


def glow(p, rect, radius, color, strength):
    """Мягкое внешнее свечение вокруг скруглённого прямоугольника."""
    if strength <= 0.01: return
    for i in range(8, 0, -1):
        c = QColor(color); c.setAlphaF(0.045 * strength * (9 - i) / 8)
        p.setPen(QPen(c, i * 1.6)); p.setBrush(Qt.NoBrush)
        p.drawRoundedRect(rect, radius, radius)


class GlowButton(QPushButton, Hoverable):
    def __init__(self, text, primary=False, parent=None):
        super().__init__(text, parent)
        self._init_hover(); self.primary = primary
        self.setCursor(Qt.PointingHandCursor); self.setMinimumHeight(40 if not primary else 62)
        self._press = 0.0

    def enterEvent(self, e): self._go(1.0); super().enterEvent(e)
    def leaveEvent(self, e): self._go(0.0); super().leaveEvent(e)
    def mousePressEvent(self, e): self._press = 1; self.update(); super().mousePressEvent(e)
    def mouseReleaseEvent(self, e): self._press = 0; self.update(); super().mouseReleaseEvent(e)

    def paintEvent(self, _):
        p = QPainter(self); p.setRenderHint(QPainter.Antialiasing)
        r = QRectF(self.rect()).adjusted(7, 7, -7, -7)
        rad = THEME["radius"]; acc = THEME["accent"]; h = self._h
        en = self.isEnabled()
        if self.primary and en:
            glow(p, r, rad, col(acc), 0.5 + h * 1.6)
            g = QLinearGradient(r.topLeft(), r.bottomLeft())
            g.setColorAt(0, col(acc, 1).lighter(int(112 + 18 * h))); g.setColorAt(1, col(acc, 1).darker(int(120 - 8 * h)))
            p.setPen(QPen(col("#ffffff", 0.16 + 0.12 * h), 1)); p.setBrush(QBrush(g))
        else:
            glow(p, r, rad, col(acc), h * 0.9 if en else 0)
            g = QLinearGradient(r.topLeft(), r.bottomLeft())
            g.setColorAt(0, col("#2a2b30", 0.95)); g.setColorAt(1, col("#1c1d21", 0.95))
            p.setPen(QPen(col(acc, 0.15 + 0.6 * h), 1)); p.setBrush(QBrush(g))
        if not en: p.setOpacity(0.45)
        p.drawRoundedRect(r, rad, rad)
        # блик сверху
        hl = QLinearGradient(r.topLeft(), r.center()); hl.setColorAt(0, col("#ffffff", 0.10)); hl.setColorAt(1, col("#ffffff", 0))
        p.setPen(Qt.NoPen); p.setBrush(QBrush(hl)); p.drawRoundedRect(r.adjusted(1, 1, -1, -r.height() / 2), rad, rad)
        f = QFont(self.font()); f.setPointSize(15 if self.primary else 10); f.setWeight(QFont.DemiBold if not self.primary else QFont.Bold)
        p.setFont(f); p.setPen(QColor("#ffffff") if self.primary else QColor("#e8e8ee"))
        p.drawText(r.translated(0, 1 if self._press else 0), Qt.AlignCenter, self.text())


class NavButton(QPushButton, Hoverable):
    def __init__(self, text, parent=None):
        super().__init__(text, parent)
        self._init_hover(); self.setCheckable(True); self.setCursor(Qt.PointingHandCursor); self.setFixedHeight(46)

    def enterEvent(self, e): self._go(1.0); super().enterEvent(e)
    def leaveEvent(self, e): self._go(0.0); super().leaveEvent(e)

    def paintEvent(self, _):
        p = QPainter(self); p.setRenderHint(QPainter.Antialiasing)
        acc = THEME["accent"]; r = QRectF(self.rect()).adjusted(10, 3, -10, -3)
        if self.isChecked():
            g = QLinearGradient(r.topLeft(), r.topRight()); g.setColorAt(0, col(acc, 0.28)); g.setColorAt(1, col(acc, 0.03))
            p.setPen(Qt.NoPen); p.setBrush(QBrush(g)); p.drawRoundedRect(r, 9, 9)
            p.setBrush(col(acc)); p.drawRoundedRect(QRectF(r.left(), r.top() + 9, 3, r.height() - 18), 1.5, 1.5)
        elif self._h > 0.01:
            p.setPen(Qt.NoPen); p.setBrush(col("#ffffff", 0.05 * self._h)); p.drawRoundedRect(r, 9, 9)
        f = QFont(self.font()); f.setPointSize(11); f.setWeight(QFont.DemiBold if self.isChecked() else QFont.Normal); p.setFont(f)
        p.setPen(QColor("#ffffff") if self.isChecked() else QColor(180 + int(50 * self._h), 182 + int(50 * self._h), 192 + int(50 * self._h)))
        p.drawText(r.adjusted(18, 0, 0, 0), Qt.AlignVCenter | Qt.AlignLeft, self.text())


class GlassCard(QFrame, Hoverable):
    def __init__(self, hoverable=True, parent=None):
        super().__init__(parent)
        self._init_hover(); self.hoverable = hoverable
        self.setAttribute(Qt.WA_Hover, hoverable)
        if hoverable: self.setMouseTracking(True)

    def enterEvent(self, e):
        if self.hoverable: self._go(1.0)
        super().enterEvent(e)

    def leaveEvent(self, e):
        if self.hoverable: self._go(0.0)
        super().leaveEvent(e)

    def paintEvent(self, _):
        p = QPainter(self); p.setRenderHint(QPainter.Antialiasing)
        r = QRectF(self.rect()).adjusted(3, 3, -3, -3); rad = THEME["radius"]; acc = THEME["accent"]
        glow(p, r, rad, col(acc), self._h * 0.7)
        g = QLinearGradient(r.topLeft(), r.bottomRight())
        a = THEME["alpha"]
        g.setColorAt(0, col("#24252a", a)); g.setColorAt(1, col("#151518", a))
        p.setPen(QPen(col("#ffffff", 0.07 + 0.05 * self._h).lighter(100), 1)); p.setBrush(QBrush(g))
        p.drawRoundedRect(r, rad, rad)
        tl = QLinearGradient(r.topLeft(), QPointF(r.left(), r.top() + 40)); tl.setColorAt(0, col("#ffffff", 0.06)); tl.setColorAt(1, col("#ffffff", 0))
        p.setPen(Qt.NoPen); p.setBrush(QBrush(tl)); p.drawRoundedRect(r.adjusted(1, 1, -1, -r.height() + 40), rad, rad)


class Switch(QAbstractButton):
    def __init__(self, on=False, parent=None):
        super().__init__(parent)
        self.setCheckable(True); self.setChecked(on); self.setFixedSize(46, 26); self.setCursor(Qt.PointingHandCursor)
        self._p = 1.0 if on else 0.0
        self._a = QVariantAnimation(self); self._a.setDuration(170); self._a.setEasingCurve(QEasingCurve.OutCubic)
        self._a.valueChanged.connect(lambda v: (setattr(self, "_p", float(v)), self.update()))
        self.toggled.connect(self._t)

    def _t(self, on):
        if not THEME["anim"]: self._p = 1.0 if on else 0.0; self.update(); return
        self._a.stop(); self._a.setStartValue(self._p); self._a.setEndValue(1.0 if on else 0.0); self._a.start()

    def paintEvent(self, _):
        p = QPainter(self); p.setRenderHint(QPainter.Antialiasing)
        r = QRectF(self.rect()).adjusted(1, 3, -1, -3); acc = QColor(THEME["accent"])
        c = QColor(int(lerp(52, acc.red(), self._p)), int(lerp(54, acc.green(), self._p)), int(lerp(60, acc.blue(), self._p)))
        if self._p > 0.05: glow(p, r, 10, acc, self._p * 0.5)
        p.setPen(QPen(col("#ffffff", 0.1), 1)); p.setBrush(c); p.drawRoundedRect(r, 10, 10)
        x = lerp(r.left() + 10, r.right() - 10, self._p)
        p.setPen(Qt.NoPen); p.setBrush(QColor("#f4f4f7")); p.drawEllipse(QPointF(x, r.center().y()), 8, 8)


# ---------------------------------------------------------------- Hero: анимированные SCP без фона
def blocky(p, kind, t, phase):
    """Рисует пиксельную фигуру в локальных координатах (низ по центру в 0,0), единица = 1 «пиксель»."""
    sway = math.sin(t * 1.3 + phase)
    p.save()
    p.translate(sway * 7, 0); p.rotate(sway * 2.2)
    def R(x, y, w, h, c): p.setPen(Qt.NoPen); p.setBrush(QColor(c)); p.drawRect(QRectF(x, y, w, h))
    if kind == "173":
        R(-4, -12, 3.6, 12, "#a89c7e"); R(0.4, -12, 3.6, 12, "#988c70")
        R(-4, -24, 8, 12, "#bdb08f"); R(-8, -24, 4, 12, "#a89c7e"); R(4, -24, 4, 12, "#a89c7e")
        R(-4, -32, 8, 8, "#cfc3a1")
        R(-3, -30, 2, 2, "#1a1210"); R(1, -30, 2, 2, "#1a1210"); R(-2, -27, 4, 1, "#a8231b"); R(-3, -29, 1, 6, "#a8231b")
    elif kind == "049":
        R(-4, -14, 3.6, 14, "#202026"); R(0.4, -14, 3.6, 14, "#202026")
        R(-4.5, -26, 9, 12, "#2c2c34"); R(-8.5, -26, 4, 11, "#232329"); R(4.5, -26, 4, 11, "#232329")
        R(-4, -34, 8, 8, "#34343c"); R(-5, -36, 10, 3, "#1a1a1f")
        p.setBrush(QColor("#d9d6c8")); p.drawPolygon([QPointF(-1.5, -30), QPointF(1.5, -30), QPointF(0, -23)])
        R(-3, -32, 2, 2, "#ff4a3a"); R(1, -32, 2, 2, "#ff4a3a")
    elif kind == "096":
        R(-3, -17, 2.6, 17, "#d8d2cb"); R(0.4, -17, 2.6, 17, "#cfc9c2")
        R(-3.5, -34, 7, 17, "#e0dad3"); R(-12, -34, 3.5, 22, "#d8d2cb"); R(8.5, -34, 3.5, 22, "#d8d2cb")
        R(-3.5, -43, 7, 9, "#ece6df"); R(-1.5, -38, 3, 4, "#8a1810"); R(-2.5, -41, 1.6, 1.6, "#1a1210"); R(0.9, -41, 1.6, 1.6, "#1a1210")
    p.restore()


class Hero(QWidget):
    def __init__(self):
        super().__init__()
        self.setFixedHeight(210); self._t = 0.0
        self._tm = QTimer(self); self._tm.timeout.connect(self._tick); self._tm.start(33)
        rnd = random.Random(3)
        self.parts = [[rnd.random(), rnd.random(), rnd.uniform(0.03, 0.09), rnd.uniform(1, 2.4)] for _ in range(26)]
        self.logo = QPixmap()

    def set_logo(self, pm): self.logo = pm

    def _tick(self):
        self._t += 0.033 if THEME["anim"] else 0
        self.update()

    def paintEvent(self, _):
        p = QPainter(self); p.setRenderHint(QPainter.Antialiasing)
        w, h = self.width(), self.height(); acc = THEME["accent"]; t = self._t
        path = QPainterPath(); path.addRoundedRect(QRectF(0, 0, w, h), 16, 16); p.setClipPath(path)
        g = QLinearGradient(0, 0, w, h); g.setColorAt(0, QColor("#1b1c22")); g.setColorAt(0.6, QColor("#111216")); g.setColorAt(1, col(acc, 1).darker(420))
        p.fillRect(self.rect(), g)
        # сетка
        p.setPen(QPen(col("#ffffff", 0.025), 1))
        for x in range(0, w, 34): p.drawLine(x, 0, x, h)
        for y in range(0, h, 34): p.drawLine(0, y, w, y)
        # пульсирующее свечение и вращающийся логотип
        pulse = 0.55 + 0.25 * math.sin(t * 1.4)
        rg = QRadialGradient(QPointF(w * 0.74, h * 0.5), h * 0.95); rg.setColorAt(0, col(acc, 0.30 * pulse)); rg.setColorAt(1, col(acc, 0))
        p.fillRect(self.rect(), rg)
        if not self.logo.isNull():
            p.save(); p.translate(w * 0.74, h * 0.5); p.rotate(t * 6); p.setOpacity(0.10 + 0.05 * pulse)
            s = h * 1.15; p.drawPixmap(QRectF(-s / 2, -s / 2, s, s).toRect(), self.logo); p.restore()
        # частицы
        for x, y0, sp, sz in self.parts:
            y = (y0 - t * sp) % 1.0
            p.setPen(Qt.NoPen); p.setBrush(col(acc, 0.5 * (1 - y))); p.drawEllipse(QPointF(x * w, y * h), sz, sz)
        # SCP-фигуры (без фона, качаются туда-обратно)
        for kind, px, ph, sc in (("173", 0.60, 0.0, 3.0), ("096", 0.74, 1.7, 2.6), ("049", 0.88, 3.1, 3.0)):
            p.save(); p.translate(w * px, h - 14); p.scale(sc, sc)
            blocky(p, kind, t, ph); p.restore()
            eg = QRadialGradient(QPointF(w * px, h - 10), 42); eg.setColorAt(0, col(acc, 0.22)); eg.setColorAt(1, col(acc, 0))
            p.setPen(Qt.NoPen); p.setBrush(QBrush(eg)); p.drawEllipse(QPointF(w * px, h - 8), 46, 10)
        # линия сканирования
        sy = (t * 40) % (h + 60) - 30
        sg = QLinearGradient(0, sy - 24, 0, sy + 24); sg.setColorAt(0, col(acc, 0)); sg.setColorAt(0.5, col(acc, 0.10)); sg.setColorAt(1, col(acc, 0))
        p.fillRect(0, int(sy - 24), w, 48, sg)
        # текст
        f = QFont("Segoe UI", 11); f.setLetterSpacing(QFont.AbsoluteSpacing, 3); p.setFont(f); p.setPen(col(acc, 1).lighter(130))
        p.drawText(28, 42, "СТРОЙ  ·  ИССЛЕДУЙ  ·  СОДЕРЖИ")
        f = QFont("Segoe UI", 30, QFont.Black); p.setFont(f); p.setPen(QColor("#f4f4f7")); p.drawText(26, 88, "SCP: FOUNDATION")
        f = QFont("Segoe UI", 40, QFont.Black); p.setFont(f); p.setPen(QColor(acc)); p.drawText(26, 136, "TYCOON")
        f = QFont("Segoe UI", 10); p.setFont(f); p.setPen(col("#c9c9d4", 0.9))
        p.drawText(28, 166, "Постройте свой Фонд, содержите аномалии")
        p.drawText(28, 184, "и станьте настоящим директором.")
        p.setClipping(False); p.setPen(QPen(col("#ffffff", 0.08), 1)); p.setBrush(Qt.NoBrush)
        p.drawRoundedRect(QRectF(0.5, 0.5, w - 1, h - 1), 16, 16)
