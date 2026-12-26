package dev.scp.tycoon.client;

import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.Net;
import dev.scp.tycoon.Scp;
import dev.scp.tycoon.Structures;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Меню Фонда: боковые вкладки, карточки действий; размер подстраивается под масштаб интерфейса. */
public class ConsoleScreen extends Screen {
    private static final String[] TABS = {"⌂ Обзор", "☺ Персонал", "▦ Постройки", "☣ Содержание", "◉ Камеры", "✦ Наука", "➤ Операции", "⚠ Тревога", "⚗ Лаборатория", "≡ Журнал", "▣ Карта"};
    private static final int PER = 6;
    private static int labBase = 0, labCls = 0, labScale = 100, selCell = 0, oppCell = 0;
    private static String labName = "";
    private int tab, page, px, py, pw, ph, cx, cw;

    public ConsoleScreen(int tab) {
        super(Text.literal("Консоль Директора"));
        if (tab >= 100) { selCell = tab - 100; tab = 4; }
        this.tab = Math.max(0, Math.min(TABS.length - 1, tab));
    }

    public void refresh() { clearAndInit(); }

    private static String k(long v) {
        if (v >= 1_000_000) return String.format(Locale.US, "$%.1fM", v / 1_000_000.0).replace(".0M", "M");
        if (v >= 1000) return "$" + (v / 1000) + "K";
        return "$" + v;
    }

    private static final class Item {
        final String title, sub, tip; final int action, arg; boolean enabled = true;
        Item(String title, String sub, String tip, int action, int arg) { this.title = title; this.sub = sub; this.tip = tip; this.action = action; this.arg = arg; }
    }

    private Flat button(int x, int y, int w, int h, String title, String sub, String tip, Runnable run) {
        Flat b = new Flat(x, y, w, h, title, sub, false, z -> run.run());
        if (tip != null) b.setTooltip(Tooltip.of(Text.literal(tip)));
        addDrawableChild(b); return b;
    }

    @Override
    protected void init() {
        pw = Math.min(480, width - 8); ph = Math.min(300, height - 8);
        px = (width - pw) / 2; py = (height - ph) / 2; cx = px + 104; cw = pw - 112;
        int step = Math.min(22, (ph - 54) / TABS.length);
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            button(px + 6, py + 28 + i * step, 90, step - 2, TABS[i], null, null, () -> { tab = t; page = 0; clearAndInit(); }).selected = i == tab;
        }
        button(px + 6, py + ph - 22, 90, 17, "✕ Закрыть", null, null, this::close);
        FoundationData d = ClientData.cur;
        if (d == null) return;
        List<Item> items = new ArrayList<>();
        switch (tab) {
            case 0 -> button(cx, py + ph - 36, 120, 20, "Обновить скин", null, null, SkinHelper::reload);
            case 1 -> {
                items.add(new Item("Класс-D ×6", (d.starter & 1) == 0 ? "бесплатно" : "$12K · вертолёт", "Вертолёт доставит 6 заключённых. Нужен Блок Класса-D.", 0, 0));
                items.add(new Item("Учёный", d.staff() < 2 && (d.starter & 8) == 0 ? "бесплатно" : "$15K", "Проводят опыты и наблюдают за ними.", 1, 0));
                items.add(new Item("Инженер", "$12K", "Чинят камеры, сокращают блэкаут и пожары.", 1, 4));
                items.add(new Item("Отряд МОГ", "$100K · 2 бойца", "Нужна База МОГ.", 2, 0));
                items.add(new Item("Охрана +5%", k(d.securityCost()), "Меньше шанс прорыва.", 3, 0));
                items.add(new Item("Маяк содержания", "$20K", "ПКМ по дикой аномалии.", 10, 0));
                items.add(new Item("Камера наблюдения", "$5K", "Без неё SCP-173 прорывается.", 11, 0));
            }
            case 2 -> {
                for (int i = 0; i < Structures.SECS.length; i++) {
                    Structures.Sec s = Structures.SECS[i];
                    boolean fr = (i == 0 && (d.starter & 2) == 0) || (i == 2 && (d.starter & 4) == 0);
                    boolean bld = (d.building & (1 << i)) != 0;
                    Item it = new Item(s.name, d.has(i) ? "✓ построено" : bld ? "⚒ строится" : (fr ? "бесплатно" : k(s.cost)) + " · уровень " + s.tier, s.desc, 8, i);
                    it.enabled = !d.has(i) && !bld; items.add(it);
                }
                String[] st = {"Индустриальный", "Тёмный", "Лабораторный", "Красный"};
                for (int i = 0; i < 4; i++) { Item it = new Item("Стиль: " + st[i], d.style == i ? "✓ выбран" : "$40K", "Перекрасит всю базу.", 9, i); it.enabled = d.style != i; items.add(it); }
            }
            case 3 -> {
                for (int i = 0; i < d.catalogSize(); i++) {
                    int code = d.codeAt(i);
                    boolean fr = code == 5 && (d.starter & 16) == 0;
                    items.add(new Item(d.nameOf(code), (fr ? "бесплатно" : k(d.costOf(code))) + " · " + Scp.CLS_NAMES[d.clsOf(code)] + " · ур. " + d.tierOf(code), d.nameOf(code) + ": привозят на поверхность и ведут в камеру.", 4, code));
                }
            }
            case 4 -> initCells(d);
            case 5 -> {
                items.add(new Item("Уровень Фонда", d.levelCost() + " ОИ", "Больше камер, штата и лимитов.", 6, 0));
                for (int t = 0; t < FoundationData.TECH.length; t++) {
                    boolean has = (d.tech & (1 << t)) != 0;
                    Item it = new Item(FoundationData.TECH[t], has ? "✓ изучено" : (60 + 40 * t) + " ОИ", FoundationData.TECH_TIP[t], 13, t); it.enabled = !has; items.add(it);
                }
            }
            case 6 -> {
                items.add(new Item("Экспедиция МОГ", "$80K · 12 дней", "Успех — новый SCP в камеру, провал — потери.", 15, 0));
                items.add(new Item("Контракт О5", "содержать объекты", "Задание к сроку за крупную награду.", 16, 0));
                items.add(new Item("Фонд О5", "запросить деньги", "Снижает доверие.", 7, 0));
                items.add(new Item("Премия персоналу", "мораль +15", "Мораль влияет на доход и прорывы.", 17, 0));
                items.add(new Item("Дисциплина", "$20K", "Реже бунты.", 18, 0));
                Item q = new Item("Отменить задание", "-1 доверия", "Отказаться от побочного задания.", 27, 0); q.enabled = d.questType > 0; items.add(q);
            }
            case 7 -> {
                for (int i = 0; i < 4; i++) { Item it = new Item(FoundationData.ALERTS[i] + " тревога", i >= 2 ? "шлюзы заблокированы" : "обычный режим", null, 14, i); it.enabled = d.alert != i; items.add(it); }
                items.add(new Item("Генератор", "$60K · снять блэкаут", null, 19, 0));
                items.add(new Item("Подавить бунт", "$40K", null, 23, 0));
                items.add(new Item("Катсцены", d.cutscenes ? "включены" : "выключены", "Камера во время опытов и боёв (Shift — пропустить).", 26, 0));
                items.add(new Item("Режим", d.sandbox ? "песочница" : "кампания", "Песочница: без стоимости и ограничений.", 20, 0));
            }
            case 8 -> initLab();
            default -> { }
        }
        int pages = Math.max(1, (items.size() + PER - 1) / PER);
        page = Math.min(page, pages - 1);
        int bw = (cw - 4) / 2, y0 = py + ph - 123;
        for (int i = 0; i < PER; i++) {
            int idx = page * PER + i; if (idx >= items.size()) break;
            Item it = items.get(idx);
            button(cx + (i % 2) * (bw + 4), y0 + (i / 2) * 29, bw, 26, it.title, it.sub, it.tip, () -> send(it.action, it.arg)).active = it.enabled;
        }
        if (pages > 1) {
            button(cx, py + ph - 34, 30, 16, "◀", null, null, () -> { page = Math.max(0, page - 1); clearAndInit(); });
            button(cx + cw - 30, py + ph - 34, 30, 16, "▶", null, null, () -> { page = Math.min(pages - 1, page + 1); clearAndInit(); });
        }
    }

    private void initCells(FoundationData d) {
        List<Integer> occ = new ArrayList<>();
        for (int i = 0; i < FoundationData.MAX_CELLS; i++) if (d.cells[i] != 0) occ.add(i);
        if (occ.isEmpty()) return;
        if (!occ.contains(selCell)) selCell = occ.get(0);
        int at = occ.indexOf(selCell), bw = (cw - 4) / 2, y0 = py + ph - 126;
        List<Integer> opp = new ArrayList<>(occ); opp.remove((Integer) selCell);
        if (!opp.isEmpty() && !opp.contains(oppCell)) oppCell = opp.get(0);
        button(cx, y0, bw, 20, "◀ пред. камера", null, null, () -> { selCell = occ.get((at + occ.size() - 1) % occ.size()); clearAndInit(); });
        button(cx + bw + 4, y0, bw, 20, "след. камера ▶", null, null, () -> { selCell = occ.get((at + 1) % occ.size()); clearAndInit(); });
        button(cx, y0 + 22, bw, 20, "Шлюз 1", null, "Со стороны кабинета.", () -> send(21, selCell * 2));
        button(cx + bw + 4, y0 + 22, bw, 20, "Шлюз 2", null, "Со стороны камеры. Оба сразу открыть нельзя.", () -> send(21, selCell * 2 + 1));
        button(cx, y0 + 44, bw, 20, "Провести опыт", null, "Врач проведёт Класс-D через оба шлюза.", () -> send(5, selCell));
        button(cx + bw + 4, y0 + 44, bw, 20, "Блокировка", null, "Закрыть оба шлюза.", () -> send(22, selCell));
        button(cx, y0 + 88, cw, 20, "Смотреть камеру", null, "Вид с камеры наблюдения. Shift — выйти.", () -> { send(28, selCell); close(); });
        button(cx, y0 + 66, bw, 20, "Починить камеру", null, "Восстанавливает разбитую камеру наблюдения.", () -> send(24, selCell));
        if (!opp.isEmpty()) {
            int oi = opp.indexOf(oppCell), half = (bw - 4) / 2;
            button(cx + bw + 4, y0 + 66, half, 20, "vs №" + (oppCell + 1), null, "Выбрать противника.", () -> { oppCell = opp.get((oi + 1) % opp.size()); clearAndInit(); });
            button(cx + bw + 8 + half, y0 + 66, half, 20, "Бой", null, "Бой на арене, $20K. Нужна Арена.", () -> send(25, selCell * 100 + oppCell)).active = d.has(9);
        }
    }

    private void initLab() {
        TextFieldWidget name = new TextFieldWidget(textRenderer, cx, py + 42, cw, 18, Text.literal("Название"));
        name.setMaxLength(24); name.setText(labName); name.setChangedListener(s -> labName = s); addDrawableChild(name);
        int bw = (cw - 4) / 2;
        button(cx, py + 66, bw, 26, "Модель", Scp.base(labBase).title, "Внешний вид и анимация.", () -> { labBase = (labBase + 1) % Scp.values().length; clearAndInit(); });
        button(cx + bw + 4, py + 66, bw, 26, "Класс", Scp.CLS_NAMES[labCls], "Здоровье, урон, доход и цена.", () -> { labCls = (labCls + 1) % 3; clearAndInit(); });
        button(cx, py + 96, bw, 26, "Размер", labScale + "%", null, () -> { labScale = labScale >= 200 ? 60 : labScale + 20; clearAndInit(); });
        button(cx + bw + 4, py + 96, bw, 26, "Создать аномалию", "$150K + 30 ОИ", null, () -> {
            PacketByteBuf buf = PacketByteBufs.create(); buf.writeString(labName, 40); buf.writeInt(labBase); buf.writeInt(labCls); buf.writeInt(labScale);
            ClientPlayNetworking.send(Net.CREATE, buf);
        });
    }

    private void send(int action, int arg) {
        PacketByteBuf buf = PacketByteBufs.create(); buf.writeInt(action); buf.writeInt(arg);
        ClientPlayNetworking.send(Net.ACTION, buf);
    }

    private void text(DrawContext c, int y, String s, int color) { c.drawText(textRenderer, textRenderer.trimToWidth(s, cw), cx, y, color, false); }
    private void line(DrawContext c, int row, String s, int color) { text(c, py + 30 + row * 11, s, color); }

    private void stat(DrawContext c, int col, int row, String label, String value, int color) {
        int w = (cw - 8) / 3, x = cx + col * (w + 4), y = py + 28 + row * 32;
        Ui.round(c, x, y, x + w, y + 29, Ui.CARD);
        c.drawText(textRenderer, label, x + 6, y + 5, Ui.MUTED, false);
        c.drawText(textRenderer, textRenderer.trimToWidth(value, w - 8), x + 6, y + 17, color, false);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        renderBackground(c);
        Ui.round(c, px, py, px + pw, py + ph, Ui.BG);
        Ui.round(c, px + 3, py + 3, px + 99, py + ph - 3, Ui.PANEL);
        c.drawText(textRenderer, "SCP FOUNDATION", px + 10, py + 11, UiConfig.accentArgb(), false);
        c.drawText(textRenderer, TABS[tab].substring(2), cx, py + 11, Ui.TEXT, false);
        FoundationData d = ClientData.cur;
        if (d == null) { text(c, py + 40, "Нет данных…", Ui.MUTED); super.render(c, mx, my, delta); return; }
        int alertCol = new int[]{0xFF55E08A, 0xFFF2D94E, 0xFFFF9A3C, 0xFFFF5A52}[d.alert];
        String top = FoundationData.fmt(d.money) + "  ·  " + FoundationData.ALERTS[d.alert];
        int tw = textRenderer.getWidth(top) + 14;
        Ui.round(c, px + pw - tw - 8, py + 6, px + pw - 8, py + 22, Ui.CARD);
        c.drawText(textRenderer, top, px + pw - tw - 1, py + 10, alertCol, false);
        switch (tab) {
            case 0 -> {
                stat(c, 0, 0, "Баланс", FoundationData.fmt(d.money), 0xFF55E08A);
                stat(c, 1, 0, "Доход / расход", k(d.income()) + " / " + k(d.upkeep()), Ui.TEXT);
                stat(c, 2, 0, "Уровень · день", d.level + " · " + d.day, Ui.TEXT);
                stat(c, 0, 1, "Штат · Класс-D", d.staff() + " · " + d.dclass, Ui.TEXT);
                stat(c, 1, 1, "Аномалии", d.anomalies() + " / " + d.capacity(), 0xFFFFD25A);
                stat(c, 2, 1, "Очки науки", String.valueOf(d.research), 0xFF7DB8FF);
                text(c, py + 96, "Безопасность " + d.security + "%  О5 " + d.favor + "%  Мораль " + d.morale + "%  Секретность " + d.secrecy + "%", Ui.MUTED);
                if (d.outage > 0 || d.riot > 0 || d.fire > 0) text(c, py + 108, d.outage > 0 ? "БЛЭКАУТ: ещё " + d.outage + " дн." : d.riot > 0 ? "БУНТ: ещё " + d.riot + " дн." : "ПОЖАР: ещё " + d.fire + " дн.", 0xFFFF5A52);
                int y = py + 122;
                for (var l : textRenderer.wrapLines(Text.literal(d.nextStep()), cw)) { c.drawText(textRenderer, l, cx, y, 0xFFFFE08A, false); y += 10; }
                y += 4;
                for (var l : textRenderer.wrapLines(Text.literal(d.questText()), cw)) { c.drawText(textRenderer, l, cx, y, 0xFF9FD0FF, false); y += 10; }
            }
            case 1 -> { line(c, 0, "Штат " + d.staff() + "/" + d.maxStaff() + "  ·  Класс-D " + d.dclass + "/" + d.maxDClass(), Ui.TEXT); line(c, 1, "МОГ " + d.mtf + "/" + d.maxMtf() + "  ·  Охрана " + d.guards() + "  ·  Безопасность " + d.security + "%", Ui.TEXT); line(c, 2, "Мораль " + d.morale + "%", Ui.MUTED); }
            case 2 -> { line(c, 0, "Строит бригада: участок огораживается, затем появляется здание.", Ui.MUTED); line(c, 1, "Камер занято: " + d.anomalies() + "/" + d.capacity(), Ui.TEXT); }
            case 3 -> { line(c, 0, "Свободно камер: " + Math.max(0, d.capacity() - d.anomalies()), Ui.TEXT); line(c, 1, "Группа захвата ведёт объект вниз и в камеру.", Ui.MUTED); }
            case 4 -> drawCells(c, d);
            case 5 -> { line(c, 0, "ОИ: " + d.research + "  ·  Опытов: " + d.experiments, 0xFF7DB8FF); line(c, 1, "Уровень " + d.level + "/" + FoundationData.MAX_LEVEL, Ui.TEXT); }
            case 6 -> {
                line(c, 0, "Экспедиция: " + (d.missionEnd > 0 ? "вернётся к дню " + d.missionEnd : "нет"), Ui.TEXT);
                line(c, 1, d.contractCount > 0 ? "Контракт: " + d.contractCount + "×" + Scp.CLS_NAMES[d.contractCls] + " до дня " + d.contractDeadline : "Контракт: нет", 0xFFFFD25A);
                line(c, 2, "Доверие О5: " + d.favor + "%" + (d.o5Cooldown > 0 ? "  (запрос через " + d.o5Cooldown + " дн.)" : ""), Ui.TEXT);
                line(c, 3, d.questText(), 0xFF9FD0FF); line(c, 4, d.objectiveText(), Ui.MUTED);
            }
            case 7 -> { line(c, 0, "Блэкаут: " + (d.outage > 0 ? d.outage + " дн." : "нет") + "  Пожар: " + (d.fire > 0 ? d.fire + " дн." : "нет") + "  Бунт: " + (d.riot > 0 ? d.riot + " дн." : "нет"), Ui.TEXT); }
            case 8 -> { line(c, 0, "Название аномалии (" + d.custom.size() + "/12, ОИ " + d.research + "):", Ui.MUTED); text(c, py + 128, "Созданные SCP появятся в «Содержание».", Ui.MUTED); }
            case 10 -> drawMap(c, d);
            default -> {
                int rows = (ph - 40) / 11;
                for (int i = 0; i < rows && i < d.log.size(); i++) {
                    String s = d.log.get(d.log.size() - 1 - i);
                    line(c, i, s, s.contains("ПРОРЫВ") || s.contains("БУНТ") || s.contains("БЛЭКАУТ") ? 0xFFFF6A62 : 0xFFCCCCD2);
                }
            }
        }
        if (tab < 9 && tab != 0 && !d.log.isEmpty()) text(c, py + ph - 14, d.log.get(d.log.size() - 1), 0xFFE0A040);
        super.render(c, mx, my, delta);
    }

    /** План подземного уровня: постройки, камеры и ваше положение. */
    private void drawMap(DrawContext c, FoundationData d) {
        float sc = Math.min(cw / 126f, (ph - 56) / 116f);
        int ox = cx + (int) (cw / 2f), oz = py + 28 + (int) (46 * sc);
        rect(c, ox, oz, sc, -3, -25, 3, 55, 0xFF3A3A44);
        rect(c, ox, oz, sc, -9, -44, 9, -26, 0xFF4A6FA5);
        rect(c, ox, oz, sc, -4, -14, 4, -8, 0xFFB0B0BA);
        for (int i = 0; i < Structures.SECS.length; i++) {
            Structures.Sec s = Structures.SECS[i];
            int col = d.has(i) ? 0xFF2F6B48 : (d.building & (1 << i)) != 0 ? 0xFF8A7426 : 0xFF26262E;
            rect(c, ox, oz, sc, s.ox, s.oz, s.ox + s.w, s.oz + s.d, col);
            if (i >= 2 && i <= 4 && d.has(i))
                for (int k = 0; k < 6; k++) {
                    int cell = (i - 2) * 6 + k;
                    int dot = d.cells[cell] == 0 ? 0xFF55555E : d.cellStat[cell] == 2 ? 0xFFFF3030 : 0xFF50FF90;
                    int x = s.ox + 3 + 6 * (k % 3), z = s.oz + (k < 3 ? 3 : 25);
                    rect(c, ox, oz, sc, x - 1, z - 1, x + 2, z + 2, dot);
                }
        }
        if (client.player != null && d.baseBuilt && client.player.getY() < d.baseY - 6) {
            int x = (int) client.player.getX() - d.baseX, z = (int) client.player.getZ() - d.baseZ;
            rect(c, ox, oz, sc, x - 1, z - 1, x + 2, z + 2, 0xFFFFFFFF);
        }
        text(c, py + ph - 14, "Синий — штаб · зелёный — построено · жёлтый — стройка · белый — вы", Ui.MUTED);
    }

    private void rect(DrawContext c, int ox, int oz, float sc, int x1, int z1, int x2, int z2, int color) {
        c.fill(ox + Math.round(x1 * sc), oz + Math.round(z1 * sc), ox + Math.round(x2 * sc), oz + Math.round(z2 * sc), color);
    }

    private void drawCells(DrawContext c, FoundationData d) {
        if (d.anomalies() == 0) { line(c, 0, "Камеры пусты. Закажите SCP во вкладке «Содержание».", Ui.MUTED); return; }
        for (int i = 0; i < d.cellSlots() && i < FoundationData.MAX_CELLS; i++) {
            int col = d.cells[i] == 0 ? 0xFF3A3A42 : d.cellStat[i] == 2 ? 0xFFE03030 : d.cellStat[i] == 3 ? 0xFFE0C030 : 0xFF38C870;
            int x = cx + i * Math.max(8, cw / 19);
            Ui.round(c, x, py + 28, x + 8, py + 37, col);
            if (i == selCell) c.fill(x, py + 39, x + 8, py + 40, 0xFFFFFFFF);
        }
        if (d.cells[selCell] == 0) return;
        int code = d.cells[selCell] - 1;
        String[] stat = {"пусто", "в камере", "ПРОРЫВ!", "доставляется"};
        text(c, py + 46, "Камера " + (selCell + 1) + ": " + d.nameOf(code), 0xFFFFD25A);
        text(c, py + 58, Scp.CLS_NAMES[d.clsOf(code)] + " · " + stat[Math.max(0, Math.min(3, d.cellStat[selCell]))] + " · риск в опыте " + (int) (d.mortality(code) * 100) + "%", d.cellStat[selCell] == 2 ? 0xFFFF5A52 : Ui.TEXT);
        text(c, py + 70, "Шлюз 1: " + (d.cellDoor(selCell, 0) ? "открыт" : "закрыт") + " · Шлюз 2: " + (d.cellDoor(selCell, 1) ? "открыт" : "закрыт"), Ui.MUTED);
    }

    @Override public boolean shouldPause() { return false; }
}
