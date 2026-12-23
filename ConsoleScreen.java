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
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Меню Фонда: всё управление кнопками. Открывается клавишей K или блоками-терминалами. */
public class ConsoleScreen extends Screen {
    private static final String[] TABS = {"Обзор", "Персонал", "Постройки", "Содержание", "Камеры", "Исследования", "Операции", "Тревога", "Лаборатория", "Журнал"};
    private static final int W = 460, H = 304, PER_PAGE = 6;
    private static int labBase = 0, labCls = 0, labScale = 100, selCell = 0, oppCell = 0;
    private static String labName = "";
    private int tab, page, px, py;
    private TextFieldWidget nameField;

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

    private static class Item {
        final String label, tip; final int action, arg; boolean enabled = true;
        Item(String l, String t, int a, int g) { label = l; tip = t; action = a; arg = g; }
    }

    @Override
    protected void init() {
        px = (width - W) / 2; py = (height - H) / 2;
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            ButtonWidget b = ButtonWidget.builder(Text.literal(TABS[i]), bt -> { tab = t; page = 0; clearAndInit(); })
                    .dimensions(px + 8, py + 30 + i * 21, 92, 19).build();
            b.active = i != tab; addDrawableChild(b);
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b -> close()).dimensions(px + 8, py + H - 26, 92, 19).build());
        FoundationData d = ClientData.cur;
        if (d == null) return;
        List<Item> items = new ArrayList<>();
        switch (tab) {
            case 0 -> addDrawableChild(ButtonWidget.builder(Text.literal("Обновить скин"), b -> SkinHelper.reload()).dimensions(px + 112, py + 208, 150, 19).build());
            case 1 -> {
                items.add(new Item("Класс-D ×6 вертолётом  " + ((d.starter & 1) == 0 ? "FREE" : "$12K"), "Вертолёт доставит 6 заключённых на поверхность, их проводят вниз. Нужен Блок Класса-D.", 0, 0));
                items.add(new Item("Учёный  " + (d.staff() < 2 && (d.starter & 8) == 0 ? "FREE" : "$15K"), "Проводят опыты и наблюдают за ними.", 1, 0));
                items.add(new Item("Инженер  $12K", "Чинят камеры, сокращают блэкаут и пожары.", 1, 4));
                items.add(new Item("Отряд МОГ  $100K", "2 бойца. Нужна База МОГ. Защита и экспедиции.", 2, 0));
                items.add(new Item("Охрана +5%  " + k(d.securityCost()), "Меньше шанс прорыва содержания.", 3, 0));
                items.add(new Item("Маяк содержания  $20K", "ПКМ по дикой аномалии: группа захвата отвезёт её в камеру.", 10, 0));
                items.add(new Item("Камера наблюдения  $5K", "Ставится в камеру. Без неё SCP-173 прорывается!", 11, 0));
            }
            case 2 -> {
                for (int i = 0; i < Structures.SECS.length; i++) {
                    Structures.Sec s = Structures.SECS[i];
                    boolean fr = (i == 0 && (d.starter & 2) == 0) || (i == 2 && (d.starter & 4) == 0);
                    boolean building = (d.building & (1 << i)) != 0;
                    String lab = d.has(i) ? "✓ " + s.name : building ? "⚒ " + s.name : s.name + "  " + (fr ? "FREE" : k(s.cost)) + " ур." + s.tier;
                    Item it = new Item(lab, s.desc, 8, i); it.enabled = !d.has(i) && !building; items.add(it);
                }
                String[] st = {"Индустриальный", "Тёмный", "Лабораторный", "Красный"};
                for (int i = 0; i < 4; i++) { Item it = new Item("Стиль: " + st[i] + (d.style == i ? " ✓" : "  $40K"), "Перекрасит всю базу.", 9, i); it.enabled = d.style != i; items.add(it); }
            }
            case 3 -> {
                for (int i = 0; i < d.catalogSize(); i++) {
                    int code = d.codeAt(i); String nm = d.nameOf(code);
                    String sh = nm.length() > 19 ? nm.substring(0, 18) + "…" : nm;
                    boolean fr = code == 5 && (d.starter & 16) == 0;
                    items.add(new Item(sh + "  " + (fr ? "FREE" : k(d.costOf(code))), nm + " — " + Scp.CLS_NAMES[d.clsOf(code)] + ", нужен ур. " + d.tierOf(code) + ". Привозят с поверхности и ведут в камеру.", 4, code));
                }
            }
            case 4 -> initCells(d);
            case 5 -> {
                items.add(new Item("Ур. Фонда: " + d.levelCost() + " ОИ", "Больше камер, штата и лимитов.", 6, 0));
                for (int t = 0; t < FoundationData.TECH.length; t++) {
                    boolean has = (d.tech & (1 << t)) != 0;
                    Item it = new Item((has ? "✓ " : "") + FoundationData.TECH[t] + (has ? "" : " " + (60 + 40 * t)), FoundationData.TECH_TIP[t], 13, t); it.enabled = !has; items.add(it);
                }
            }
            case 6 -> {
                items.add(new Item("Экспедиция МОГ  $80K", "Отряд ищет аномалию 12 дней. Успех — SCP в камеру, провал — потери.", 15, 0));
                items.add(new Item("Контракт О5", "Взять задание: содержать N объектов к сроку.", 16, 0));
                items.add(new Item("Запросить фонд О5", "Деньги, но снижает доверие.", 7, 0));
                items.add(new Item("Премия персоналу", "Повышает мораль (доход и риск прорыва).", 17, 0));
                items.add(new Item("Дисциплина  $20K", "Реже бунты и инциденты.", 18, 0));
                Item q = new Item("Отменить задание", "Отказаться от текущего побочного задания (-1 доверия).", 27, 0); q.enabled = d.questType > 0; items.add(q);
            }
            case 7 -> {
                for (int i = 0; i < 4; i++) { Item it = new Item("Тревога: " + FoundationData.ALERTS[i], i >= 2 ? "Шлюзы блокируются, опыты запрещены." : "Обычный режим.", 14, i); it.enabled = d.alert != i; items.add(it); }
                items.add(new Item("Запустить генератор  $60K", "Мгновенно снимает блэкаут.", 19, 0));
                items.add(new Item("Подавить бунт  $40K", "МОГ усмиряют бунтующих Класса-D.", 23, 0));
                items.add(new Item(d.cutscenes ? "Катсцены: ВКЛ" : "Катсцены: ВЫКЛ", "Камера-кинематограф во время опытов и боёв (Shift — пропустить).", 26, 0));
                items.add(new Item(d.sandbox ? "Режим: ПЕСОЧНИЦА" : "Режим: КАМПАНИЯ", "Песочница: без стоимости и ограничений. Нажмите для переключения.", 20, 0));
            }
            case 8 -> initLab(d);
            default -> { }
        }
        int pages = Math.max(1, (items.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i; if (idx >= items.size()) break;
            Item it = items.get(idx);
            ButtonWidget b = ButtonWidget.builder(Text.literal(it.label), x -> send(it.action, it.arg))
                    .dimensions(px + 112 + (i % 2) * 172, py + 150 + (i / 2) * 23, 168, 19).tooltip(Tooltip.of(Text.literal(it.tip))).build();
            b.active = it.enabled; addDrawableChild(b);
        }
        if (pages > 1) {
            addDrawableChild(ButtonWidget.builder(Text.literal("◀"), b -> { page = Math.max(0, page - 1); clearAndInit(); }).dimensions(px + 112, py + 222, 40, 19).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("▶"), b -> { page = Math.min(pages - 1, page + 1); clearAndInit(); }).dimensions(px + 240, py + 222, 40, 19).build());
        }
    }

    private void initCells(FoundationData d) {
        List<Integer> occ = new ArrayList<>();
        for (int i = 0; i < FoundationData.MAX_CELLS; i++) if (d.cells[i] != 0) occ.add(i);
        if (occ.isEmpty()) return;
        if (!occ.contains(selCell)) selCell = occ.get(0);
        int at = occ.indexOf(selCell);
        addDrawableChild(ButtonWidget.builder(Text.literal("◀"), b -> { selCell = occ.get((at + occ.size() - 1) % occ.size()); clearAndInit(); }).dimensions(px + 112, py + 150, 30, 19).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("▶"), b -> { selCell = occ.get((at + 1) % occ.size()); clearAndInit(); }).dimensions(px + 448 - 30, py + 150, 30, 19).build());
        String[][] btn = {
            {"Шлюз 1 (кабинет)", "Открыть/закрыть шлюз со стороны кабинета.", "21", String.valueOf(selCell * 2)},
            {"Шлюз 2 (камера)", "Открыть/закрыть шлюз в камеру. Оба сразу открыть нельзя.", "21", String.valueOf(selCell * 2 + 1)},
            {"Провести опыт", "Врач проведёт Класс-D через оба шлюза. Учёные наблюдают.", "5", String.valueOf(selCell)},
            {"Блокировка камеры", "Закрыть оба шлюза.", "22", String.valueOf(selCell)},
            {"Починить камеру наблюдения", "Восстанавливает разбитую камеру в этой камере.", "24", String.valueOf(selCell)},
        };
        List<Integer> opp = new ArrayList<>(occ); opp.remove((Integer) selCell);
        if (!opp.isEmpty()) {
            if (!opp.contains(oppCell)) oppCell = opp.get(0);
            int oi = opp.indexOf(oppCell);
            addDrawableChild(ButtonWidget.builder(Text.literal("Противник: камера " + (oppCell + 1)), b -> { oppCell = opp.get((oi + 1) % opp.size()); clearAndInit(); })
                    .dimensions(px + 112 + 172, py + 176 + 2 * 23, 168, 19).tooltip(Tooltip.of(Text.literal("Выберите второго бойца для арены."))).build());
            ButtonWidget fight = ButtonWidget.builder(Text.literal("Бой на арене  $20K"), b -> send(25, selCell * 100 + oppCell))
                    .dimensions(px + 112, py + 176 + 3 * 23, 168, 19).tooltip(Tooltip.of(Text.literal("Бой двух SCP на арене: ОИ и деньги. Проигравший возвращается в камеру."))).build();
            fight.active = d.has(9); addDrawableChild(fight);
        }
        for (int i = 0; i < btn.length; i++) {
            final int ii = i;
            addDrawableChild(ButtonWidget.builder(Text.literal(btn[i][0]), b -> send(Integer.parseInt(btn[ii][2]), Integer.parseInt(btn[ii][3])))
                    .dimensions(px + 112 + (i % 2) * 172, py + 176 + (i / 2) * 23, 168, 19).tooltip(Tooltip.of(Text.literal(btn[i][1]))).build());
        }
    }

    private void initLab(FoundationData d) {
        nameField = new TextFieldWidget(textRenderer, px + 112, py + 40, 200, 18, Text.literal("Название"));
        nameField.setMaxLength(24); nameField.setText(labName); nameField.setChangedListener(s -> labName = s);
        addDrawableChild(nameField);
        String[] cl = {"Safe", "Euclid", "Keter"};
        addDrawableChild(ButtonWidget.builder(Text.literal("Модель: " + Scp.base(labBase).key), b -> { labBase = (labBase + 1) % Scp.values().length; clearAndInit(); })
                .dimensions(px + 112, py + 66, 168, 19).tooltip(Tooltip.of(Text.literal("Внешний вид и анимация берутся от этой аномалии."))).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Класс: " + cl[labCls]), b -> { labCls = (labCls + 1) % 3; clearAndInit(); })
                .dimensions(px + 284, py + 66, 168, 19).tooltip(Tooltip.of(Text.literal("Определяет здоровье, урон, доход и цену."))).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Размер: " + labScale + "%"), b -> { labScale = labScale >= 200 ? 60 : labScale + 20; clearAndInit(); })
                .dimensions(px + 112, py + 90, 168, 19).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Создать  $150K + 30 ОИ"), b -> {
            PacketByteBuf buf = PacketByteBufs.create(); buf.writeString(labName, 40); buf.writeInt(labBase); buf.writeInt(labCls); buf.writeInt(labScale);
            ClientPlayNetworking.send(Net.CREATE, buf);
        }).dimensions(px + 284, py + 90, 168, 19).build());
    }

    private void send(int action, int arg) {
        PacketByteBuf buf = PacketByteBufs.create(); buf.writeInt(action); buf.writeInt(arg);
        ClientPlayNetworking.send(Net.ACTION, buf);
    }

    private void line(DrawContext c, int row, String s, int color) { c.drawText(textRenderer, s, px + 112, py + 34 + row * 11, color, false); }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        renderBackground(c);
        int acc = UiConfig.accentArgb();
        c.fill(px - 2, py - 2, px + W + 2, py + H + 2, acc);
        c.fill(px, py, px + W, py + H, 0xF0121214);
        c.fill(px, py, px + 108, py + H, 0xFF18181B);
        c.fill(px, py, px + W, py + 24, 0xFF1D1D21);
        c.fill(px, py + 24, px + W, py + 25, acc);
        c.drawText(textRenderer, "SCP: FOUNDATION  —  КОНСОЛЬ ДИРЕКТОРА", px + 10, py + 8, 0xFFFFFF, false);
        FoundationData d = ClientData.cur;
        if (d == null) { c.drawText(textRenderer, "Нет данных…", px + 112, py + 40, 0xAAAAAA, false); super.render(c, mx, my, delta); return; }
        int alertCol = new int[]{0x55FF55, 0xFFFF55, 0xFFAA00, 0xFF5555}[d.alert];
        c.drawText(textRenderer, "Тревога: " + FoundationData.ALERTS[d.alert], px + W - 130, py + 8, alertCol, false);
        switch (tab) {
            case 0 -> {
                line(c, 0, "Баланс: " + FoundationData.fmt(d.money) + (d.sandbox ? "  [ПЕСОЧНИЦА]" : ""), 0x55FF55);
                line(c, 1, "Доход/день: +" + FoundationData.fmt(d.income()) + "   Расход: -" + FoundationData.fmt(d.upkeep()), 0xDDDDDD);
                line(c, 2, "День " + d.day + "   Уровень Фонда: " + d.level + "/" + FoundationData.MAX_LEVEL, 0xDDDDDD);
                line(c, 3, "Штат: " + d.staff() + "/" + d.maxStaff() + "  Класс-D: " + d.dclass + "/" + d.maxDClass() + "  МОГ: " + d.mtf + "/" + d.maxMtf(), 0xDDDDDD);
                line(c, 4, "Охрана: " + d.guards() + "  Безопасность: " + d.security + "%  Секретность: " + d.secrecy + "%", 0xDDDDDD);
                line(c, 5, "Аномалии: " + d.countCls(0) + " Safe / " + d.countCls(1) + " Euclid / " + d.countCls(2) + " Keter  (" + d.anomalies() + "/" + d.capacity() + ")", 0xFFD25A);
                line(c, 6, "ОИ: " + d.research + "  Доверие О5: " + d.favor + "%  Мораль: " + d.morale + "%  Дисциплина: " + d.discipline + "%", d.favor < 20 ? 0xFF5555 : 0x6FB6FF);
                line(c, 7, "Прорывов: " + d.breaches + "  Потери Класса-D: " + d.dclassDead + "  Опытов: " + d.experiments, 0xAAAAAA);
                if (d.outage > 0) line(c, 8, "БЛЭКАУТ: ещё " + d.outage + " дн.", 0xFF5555); else if (d.riot > 0) line(c, 8, "БУНТ КЛАССА-D: ещё " + d.riot + " дн.", 0xFF5555); else if (d.fire > 0) line(c, 8, "ПОЖАР: ещё " + d.fire + " дн.", 0xFFAA00);
                c.drawText(textRenderer, textRenderer.trimToWidth(d.nextStep(), 340), px + 112, py + 150, 0xFFE08A, false);
                c.drawText(textRenderer, textRenderer.trimToWidth(d.questText(), 340), px + 112, py + 166, 0x9FD0FF, false);
                c.drawText(textRenderer, "Лифт на базе: ПКМ по площадке. K — это меню везде.", px + 112, py + 182, 0x888888, false);
            }
            case 1 -> { line(c, 0, "Персонал", 0xFFFFFF); line(c, 1, "Штат " + d.staff() + "/" + d.maxStaff() + "  Класс-D " + d.dclass + "/" + d.maxDClass(), 0xDDDDDD); line(c, 2, "МОГ " + d.mtf + "/" + d.maxMtf() + "  Охрана " + d.guards() + "  Мораль " + d.morale + "%", 0xDDDDDD); line(c, 3, "Баланс: " + FoundationData.fmt(d.money), 0x55FF55); }
            case 2 -> { line(c, 0, "Постройки и оформление базы", 0xFFFFFF); line(c, 1, "Строит бригада: участок огораживается, затем появляется здание.", 0xAAAAAA); line(c, 2, "Баланс: " + FoundationData.fmt(d.money) + "   Наведите на кнопку — описание", 0x55FF55); }
            case 3 -> { line(c, 0, "Каталог содержания", 0xFFFFFF); line(c, 1, "Заказ → аномалию привозят к КПП, группа ведёт её вниз и в камеру.", 0xAAAAAA); line(c, 2, "Свободно камер: " + Math.max(0, d.capacity() - d.anomalies()) + "   Баланс: " + FoundationData.fmt(d.money), 0x55FF55); }
            case 4 -> drawCells(c, d);
            case 5 -> { line(c, 0, "Исследования и технологии", 0xFFFFFF); line(c, 1, "ОИ: " + d.research + "   Опытов: " + d.experiments, 0x6FB6FF); line(c, 2, "Уровень " + d.level + "/" + FoundationData.MAX_LEVEL + " — следующий стоит " + d.levelCost() + " ОИ", 0xDDDDDD); line(c, 3, "Лаборатории: +25% ОИ с опытов.", 0xAAAAAA); }
            case 6 -> {
                line(c, 0, "Операции и Совет О5", 0xFFFFFF);
                line(c, 1, "Экспедиция: " + (d.missionEnd > 0 ? "в пути, возврат к дню " + d.missionEnd : "нет"), 0xDDDDDD);
                line(c, 2, d.contractCount > 0 ? "Контракт: " + d.contractCount + "×" + Scp.CLS_NAMES[d.contractCls] + " до дня " + d.contractDeadline + " (" + FoundationData.fmt(d.contractReward) + ")" : "Контракт: нет", 0xFFD25A);
                line(c, 3, "Доверие О5: " + d.favor + "%  Запрос: " + (d.o5Cooldown > 0 ? "через " + d.o5Cooldown + " дн." : "доступен"), d.favor < 20 ? 0xFF5555 : 0x55FF55);
                line(c, 4, "Мораль " + d.morale + "%  Дисциплина " + d.discipline + "%  Секретность " + d.secrecy + "%", 0xDDDDDD);
                line(c, 5, textRenderer.trimToWidth(d.questText(), 340), 0x9FD0FF);
                line(c, 6, "Выполнено заданий: " + d.questsDone + "   " + d.objectiveText(), 0xAAAAAA);
            }
            case 7 -> { line(c, 0, "Тревога и аварии", 0xFFFFFF); line(c, 1, "Уровень: " + FoundationData.ALERTS[d.alert] + (d.alert >= 3 ? " — доход -20%, шлюзы заблокированы" : ""), alertCol); line(c, 2, "Блэкаут: " + (d.outage > 0 ? d.outage + " дн." : "нет") + "  Пожар: " + (d.fire > 0 ? d.fire + " дн." : "нет") + "  Бунт: " + (d.riot > 0 ? d.riot + " дн." : "нет"), 0xDDDDDD); }
            case 8 -> { c.drawText(textRenderer, "Лаборатория аномалий", px + 112, py + 28, 0xFFFFFF, false); line(c, 9, "Собственные аномалии: " + d.custom.size() + "/12   ОИ: " + d.research, 0xDDDDDD); line(c, 10, "Созданные SCP появятся в «Содержание».", 0x888888); }
            default -> {
                for (int i = 0; i < 19 && i < d.log.size(); i++) {
                    String s = d.log.get(d.log.size() - 1 - i);
                    line(c, i, textRenderer.trimToWidth(s, 340), s.contains("ПРОРЫВ") || s.contains("ИНЦИДЕНТ") || s.contains("БУНТ") || s.contains("БЛЭКАУТ") ? 0xFF6666 : 0xCCCCCC);
                }
            }
        }
        if (tab != 9 && tab != 0 && !d.log.isEmpty())
            c.drawText(textRenderer, textRenderer.trimToWidth(d.log.get(d.log.size() - 1), 340), px + 112, py + H - 16, 0xE0A040, false);
        super.render(c, mx, my, delta);
    }

    private void drawCells(DrawContext c, FoundationData d) {
        line(c, 0, "Камеры наблюдения", 0xFFFFFF);
        for (int i = 0; i < d.cellSlots() && i < FoundationData.MAX_CELLS; i++) {
            int col = d.cells[i] == 0 ? 0xFF3A3A3F : d.cellStat[i] == 2 ? 0xFFE02020 : d.cellStat[i] == 3 ? 0xFFE0C020 : 0xFF30C060;
            int x = px + 112 + i * 14;
            c.fill(x, py + 46, x + 11, py + 57, i == selCell ? 0xFFFFFFFF : 0xFF000000); c.fill(x + 1, py + 47, x + 10, py + 56, col);
        }
        if (d.cells[Math.max(0, Math.min(selCell, FoundationData.MAX_CELLS - 1))] == 0) { line(c, 4, "Нет аномалий в камерах. Закажите SCP во вкладке «Содержание».", 0xAAAAAA); return; }
        int code = d.cells[selCell] - 1;
        String[] stat = {"пусто", "в камере", "ПРОРЫВ!", "доставляется"};
        line(c, 3, "Камера " + (selCell + 1) + ": " + d.nameOf(code), 0xFFD25A);
        line(c, 4, "Класс: " + Scp.CLS_NAMES[d.clsOf(code)] + "  Состояние: " + stat[Math.max(0, Math.min(3, d.cellStat[selCell]))], d.cellStat[selCell] == 2 ? 0xFF5555 : 0x55FF55);
        line(c, 5, "Шлюз 1: " + (d.cellDoor(selCell, 0) ? "ОТКРЫТ" : "закрыт") + "   Шлюз 2: " + (d.cellDoor(selCell, 1) ? "ОТКРЫТ" : "закрыт") + "   Риск гибели в опыте: " + (int) (d.mortality(code) * 100) + "%", 0xDDDDDD);
        c.drawText(textRenderer, "Питание: " + (d.outage > 0 ? "ОТКЛЮЧЕНО" : "норма") + "  Зелёный=в камере, красный=прорыв, жёлтый=доставка", px + 112, py + 136, d.outage > 0 ? 0xFF5555 : 0x888888, false);
    }

    @Override public boolean shouldPause() { return false; }
}
