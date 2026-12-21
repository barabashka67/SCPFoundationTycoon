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

/** Меню Фонда: всё управление кнопками, без команд. */
public class ConsoleScreen extends Screen {
    private static final String[] TABS = {"Обзор", "Персонал", "Постройки", "Содержание", "Лаборатория", "Исследования", "Совет О5", "Журнал", "Мониторинг камер"};
    private static final int W = 440, H = 280, PER_PAGE = 6;
    private static int labBase = 0, labCls = 0, labScale = 100;
    private static String labName = "";
    private int tab, page, px, py;
    private TextFieldWidget nameField;

    public ConsoleScreen(int tab) {
        super(Text.literal("Консоль Директора"));
        this.tab = Math.max(0, Math.min(TABS.length - 1, tab));
    }

    public void refresh() { clearAndInit(); }

    private static String k(long v) {
        if (v >= 1_000_000) return String.format(Locale.US, "$%.1fM", v / 1_000_000.0).replace(".0M", "M");
        if (v >= 1000) return "$" + (v / 1000) + "K";
        return "$" + v;
    }

    @Override
    protected void init() {
        px = (width - W) / 2; py = (height - H) / 2;
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            ButtonWidget b = ButtonWidget.builder(Text.literal(TABS[i]), bt -> { tab = t; page = 0; clearAndInit(); })
                    .dimensions(px + 8, py + 32 + i * 22, 92, 20).build();
            b.active = i != tab; addDrawableChild(b);
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b -> close()).dimensions(px + 8, py + H - 28, 92, 20).build());
        FoundationData d = ClientData.cur;
        if (d == null) return;
        List<Item> items = new ArrayList<>();
        switch (tab) {
            case 0 -> addDrawableChild(ButtonWidget.builder(Text.literal("Обновить скин"), b -> SkinHelper.reload()).dimensions(px + 112, py + 200, 150, 20).build());
            case 1 -> {
                items.add(new Item("Класс-D ×6 (вертолёт)  " + ((d.starter & 1) == 0 ? "FREE" : "$12K"), "Вертолёт доставит 6 заключённых. Нужен Блок Класса-D.", 0, 0));
                items.add(new Item("Учёный  " + (d.staff() < 2 && (d.starter & 8) == 0 ? "FREE" : "$15K"), "Учёные повышают доход и результат опытов.", 1, 0));
                items.add(new Item("Инженер  $12K", "Инженеры тоже считаются штатом.", 1, 4));
                items.add(new Item("Отряд МОГ  $100K", "2 бойца МОГ. Нужна База МОГ. Защищают от прорывов.", 2, 0));
                items.add(new Item("Охрана +5%  " + k(d.securityCost()), "Меньше шанс прорыва содержания.", 3, 0));
                items.add(new Item("Маяк содержания  $20K", "ПКМ по дикой аномалии: группа захвата отвезёт её в камеру.", 10, 0));
                items.add(new Item("Камера наблюдения  $5K", "Ставится в камеру. Без неё SCP-173 прорывается!", 11, 0));
                items.add(new Item(d.lockdown ? "Снять протокол изоляции" : "АВАРИЙНАЯ ИЗОЛЯЦИЯ", "Закрывает объект на 60 секунд и снижает риск прорыва. Повторное нажатие снимает блокировку.", 13, 0));
                items.add(new Item("Энергосистема: уровень " + d.powerLevel + "  " + k(d.powerCost()), "Улучшает питание комплекса и усиливает общую безопасность. Максимум 5 уровней.", 14, 0));
                if (d.incident != 0) items.add(new Item(d.incident == 1 ? "АВАРИЯ ЭНЕРГОБЛОКА — устранить" : "РАССЛЕДОВАТЬ САБОТАЖ", d.incident == 1 ? "Восстановить питание за " + k(45_000L + d.powerLevel * 5_000L) : "Вернуть безопасность за $30K.", 15, 0));
                items.add(new Item("Операция МОГ  " + (d.mtfCooldown > 0 ? "готовность через " + d.mtfCooldown + " дн." : "$20K"), "Отправить мобильную оперативную группу на выездную операцию. Успех приносит деньги, исследования и доверие О5; есть риск потерь.", 16, 0));
                if (d.dclassEvent != 0) items.add(new Item("РЕАГИРОВАТЬ: " + FoundationData.dClassEventName(d.dclassEvent).toUpperCase(Locale.ROOT) + "  $", "Отправить охрану, МОГ и администрацию блока. Шанс успеха зависит от охраны, МОГ и безопасности. Осталось циклов: " + d.dclassEventTicks + ".", 20, 0));
            }
            case 2 -> {
                for (int i = 0; i < Structures.SECS.length; i++) {
                    Structures.Sec s = Structures.SECS[i];
                    boolean fr = (i == 0 && (d.starter & 2) == 0) || (i == 2 && (d.starter & 4) == 0);
                    String lab = d.has(i) ? "✓ " + s.name : d.isBuilding(i) ? "СТРОИТСЯ " + d.constructionPercent() + "% — " + s.name : s.name + "  " + (fr ? "FREE" : k(s.cost)) + " ур." + s.tier;
                    String desc = d.isBuilding(i) ? "Строители огородили площадку и возводят объект. Прогресс: " + d.constructionPercent() + "%. " + s.desc : s.desc;
                    Item it = new Item(lab, desc, 8, i); it.enabled = !d.has(i) && d.constructionSector < 0; items.add(it);
                }
                items.add(new Item("Стены выше  " + k(80_000L * (d.wallLevel + 1)), "Увеличивает высоту периметра (макс. 3 уровня).", 12, 0));
                String[] st = {"Индустриальный", "Тёмный", "Лабораторный", "Красный"};
                for (int i = 0; i < 4; i++) { Item it = new Item("Стиль: " + st[i] + (d.style == i ? " ✓" : "  $40K"), "Перекрасит всю базу.", 9, i); it.enabled = d.style != i; items.add(it); }
            }
            case 3 -> {
                for (int i = 0; i < d.catalogSize(); i++) {
                    int code = d.codeAt(i); String nm = d.nameOf(code);
                    String shortN = nm.length() > 17 ? nm.substring(0, 16) + "…" : nm;
                    boolean fr = code == 5 && (d.starter & 16) == 0;
                    items.add(new Item(shortN + "  " + (fr ? "FREE" : k(d.costOf(code))), nm + " — " + Scp.CLS_NAMES[d.clsOf(code)] + ", нужен ур. " + d.tierOf(code) + ". Привозят из мира, группа забирает её в камеру.", 4, code));
                }
            }
            case 4 -> initLab(d);
            case 8 -> {
                for (int cell = 0; cell < d.cellSlots(); cell++) {
                    if (d.cells[cell] == 0) continue;
                    String name = d.nameOf(d.cells[cell] - 1);
                    items.add(new Item("Камера " + (cell + 1) + ": начать опыт", name + " — врач и Класс-D отправятся через гермошлюз. Результат после прибытия.", 18, cell));
                    items.add(new Item(d.cellOpen[cell] ? "Закрыть гермошлюз " + (cell + 1) : "Открыть гермошлюз " + (cell + 1), "Дистанционное управление двумя гермодверями камеры.", 19, cell));
                    items.add(new Item("Аварийный выпуск: " + name, "Опасная команда: открыть камеру и инициировать прорыв SCP.", 17, cell));
                }
            }
            case 5 -> {
                items.add(new Item("Провести эксперимент", "Запускает полноценную процедуру: врач, охрана и Класс-D идут к выбранной камере. Награда только после прибытия; есть риск гибели.", 5, 0));
                items.add(new Item("Ур. Фонда: " + d.levelCost() + " ОИ", "Больше камер, штата и лимитов.", 6, 0));
            }
            case 6 -> items.add(new Item("Запросить фонд О5", "Выдаёт деньги, но снижает доверие.", 7, 0));
            default -> { }
        }
        int pages = Math.max(1, (items.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i; if (idx >= items.size()) break;
            Item it = items.get(idx);
            ButtonWidget b = ButtonWidget.builder(Text.literal(it.label), x -> send(it.action, it.arg))
                    .dimensions(px + 112 + (i % 2) * 162, py + 140 + (i / 2) * 24, 158, 20).tooltip(Tooltip.of(Text.literal(it.tip))).build();
            b.active = it.enabled; addDrawableChild(b);
        }
        if (pages > 1) {
            addDrawableChild(ButtonWidget.builder(Text.literal("◀"), b -> { page = Math.max(0, page - 1); clearAndInit(); }).dimensions(px + 112, py + 214, 40, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("▶"), b -> { page = Math.min(pages - 1, page + 1); clearAndInit(); }).dimensions(px + 230, py + 214, 40, 20).build());
        }
    }

    private void initLab(FoundationData d) {
        nameField = new TextFieldWidget(textRenderer, px + 112, py + 40, 200, 18, Text.literal("Название"));
        nameField.setMaxLength(24); nameField.setText(labName); nameField.setChangedListener(s -> labName = s);
        addDrawableChild(nameField);
        String[] cl = {"Safe", "Euclid", "Keter"};
        addDrawableChild(ButtonWidget.builder(Text.literal("Модель: " + Scp.base(labBase).key), b -> { labBase = (labBase + 1) % Scp.values().length; clearAndInit(); })
                .dimensions(px + 112, py + 66, 158, 20).tooltip(Tooltip.of(Text.literal("Внешний вид и анимация берутся от этой аномалии."))).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Класс: " + cl[labCls]), b -> { labCls = (labCls + 1) % 3; clearAndInit(); })
                .dimensions(px + 274, py + 66, 158, 20).tooltip(Tooltip.of(Text.literal("Определяет здоровье, урон, доход и цену."))).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Размер: " + labScale + "%"), b -> { labScale = labScale >= 200 ? 60 : labScale + 20; clearAndInit(); })
                .dimensions(px + 112, py + 90, 158, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Создать  $150K + 30 ОИ"), b -> {
            PacketByteBuf buf = PacketByteBufs.create(); buf.writeString(labName, 40); buf.writeInt(labBase); buf.writeInt(labCls); buf.writeInt(labScale);
            ClientPlayNetworking.send(Net.CREATE, buf);
        }).dimensions(px + 274, py + 90, 158, 20).build());
    }

    private static class Item {
        final String label, tip; final int action, arg; boolean enabled = true;
        Item(String l, String t, int a, int g) { label = l; tip = t; action = a; arg = g; }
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
        c.fill(px - 2, py - 2, px + W + 2, py + H + 2, (acc & 0xFFFFFF) | 0xFF000000);
        c.fill(px, py, px + W, py + H, 0xF0121214);
        c.fill(px, py, px + 108, py + H, 0xFF18181B);
        c.fill(px, py, px + W, py + 24, 0xFF1D1D21);
        c.fill(px, py + 24, px + W, py + 25, acc);
        c.drawText(textRenderer, "SCP: FOUNDATION  —  КОНСОЛЬ ДИРЕКТОРА", px + 10, py + 8, 0xFFFFFF, false);
        FoundationData d = ClientData.cur;
        if (d == null) { c.drawText(textRenderer, "Нет данных…", px + 112, py + 40, 0xAAAAAA, false); super.render(c, mx, my, delta); return; }
        switch (tab) {
            case 0 -> {
                line(c, 0, "Баланс: " + FoundationData.fmt(d.money), 0x55FF55);
                line(c, 1, "Доход/день: +" + FoundationData.fmt(d.income()) + "   Расход: -" + FoundationData.fmt(d.upkeep()), 0xDDDDDD);
                line(c, 2, "День " + d.day + "   Уровень Фонда: " + d.level + "/" + FoundationData.MAX_LEVEL, 0xDDDDDD);
                line(c, 3, "Штат: " + d.staff() + "/" + d.maxStaff() + "   Класс-D: " + d.dclass + "/" + d.maxDClass() + "   МОГ: " + d.mtf + "/" + d.maxMtf(), 0xDDDDDD);
                line(c, 4, "Охрана: " + d.guards() + "   Безопасность: " + d.effectiveSecurity() + "%   Питание: " + d.powerLevel + "/5", 0xDDDDDD);
                line(c, 5, "Аномалии: " + d.countCls(0) + " Safe / " + d.countCls(1) + " Euclid / " + d.countCls(2) + " Keter  (" + d.anomalies() + "/" + d.capacity() + ")", 0xFFD25A);
                line(c, 6, "Очки исследований: " + d.research + "   Доверие О5: " + d.favor + "%", d.favor < 20 ? 0xFF5555 : 0x6FB6FF);
                line(c, 7, "Прорывов: " + d.breaches + "   Потери Класса-D: " + d.dclassDead + "   Опытов: " + d.experiments, 0xAAAAAA);
                c.drawText(textRenderer, textRenderer.trimToWidth(d.nextStep(), 320), px + 112, py + 150, 0xFFE08A, false);
                c.drawText(textRenderer, "Клавиша K открывает это меню в любом месте.", px + 112, py + 166, 0x888888, false);
            }
            case 1 -> { line(c, 0, "Персонал", 0xFFFFFF); line(c, 1, "Штат " + d.staff() + "/" + d.maxStaff() + "  ·  Класс-D " + d.dclass + "/" + d.maxDClass(), 0xDDDDDD); line(c, 2, "МОГ " + d.mtf + "/" + d.maxMtf() + "  ·  Охрана " + d.guards() + "  ·  Безопасность " + d.effectiveSecurity() + "%", 0xDDDDDD);
                line(c, 3, "Энергосистема: " + d.powerLevel + "/5  ·  Протокол: " + (d.lockdown ? "ИЗОЛЯЦИЯ АКТИВНА" : "штатный режим"), d.lockdown ? 0xFF5555 : 0x55FF55); line(c, 4, "Инцидент: " + (d.incident == 1 ? "АВАРИЯ ПИТАНИЯ" : d.incident == 2 ? "САБОТАЖ" : "нет"), d.incident == 0 ? 0x55FF55 : 0xFF5555); line(c, 5, "МОГ: " + d.mtf + " отрядов  ·  Операция: " + (d.mtfCooldown > 0 ? d.mtfCooldown + " дн." : "готова"), 0xDDDDDD); line(c, 6, "Баланс: " + FoundationData.fmt(d.money), 0x55FF55);
                line(c, 7, "Происшествие: " + (d.dclassEvent == 0 ? "нет" : FoundationData.dClassEventName(d.dclassEvent) + " · " + d.dclassEventTicks + " цик."), d.dclassEvent == 0 ? 0x55FF55 : 0xFF5555); }
            case 2 -> { line(c, 0, "Постройки и оформление базы", 0xFFFFFF); line(c, 1, "Камер: " + d.anomalies() + "/" + d.capacity() + " (слотов " + d.cellSlots() + ")", 0xDDDDDD); line(c, 2, "Баланс: " + FoundationData.fmt(d.money) + "   Наведите на кнопку — описание", 0x55FF55); }
            case 3 -> { line(c, 0, "Каталог содержания", 0xFFFFFF); line(c, 1, "Заказ → аномалия появляется у ворот, группа ведёт её в камеру.", 0xAAAAAA); line(c, 2, "Свободно камер: " + Math.max(0, d.capacity() - d.anomalies()) + "   Баланс: " + FoundationData.fmt(d.money), 0x55FF55); }
            case 4 -> { c.drawText(textRenderer, "Лаборатория аномалий", px + 112, py + 30 - 8 + 0, 0xFFFFFF, false); line(c, 9, "Собственные аномалии: " + d.custom.size() + "/12   ОИ: " + d.research, 0xDDDDDD); line(c, 10, "Созданные SCP появятся в «Содержание».", 0x888888); }
            case 5 -> { line(c, 0, "Исследования", 0xFFFFFF); line(c, 1, "ОИ: " + d.research + "   Опытов: " + d.experiments, 0x6FB6FF); line(c, 2, "Опыт тратит Класс-D. Исследовательский сектор: +25%.", 0xAAAAAA); line(c, 3, "Уровень " + d.level + "/" + FoundationData.MAX_LEVEL + " — следующий стоит " + d.levelCost() + " ОИ", 0xDDDDDD); }
            case 6 -> { line(c, 0, "Совет О5", 0xFFFFFF); line(c, 1, "Доверие: " + d.favor + "%", d.favor < 20 ? 0xFF5555 : 0x55FF55); line(c, 2, "Следующий запрос: " + (d.o5Cooldown > 0 ? "через " + d.o5Cooldown + " дн." : "доступен"), 0xDDDDDD); line(c, 3, "Опыты повышают доверие, прорывы — снижают.", 0xAAAAAA); }
            default -> {
                for (int i = 0; i < 17 && i < d.log.size(); i++) {
                    String s = d.log.get(d.log.size() - 1 - i);
                    line(c, i, textRenderer.trimToWidth(s, 320), s.contains("ПРОРЫВ") || s.contains("ИНЦИДЕНТ") ? 0xFF6666 : 0xCCCCCC);
                }
            }
        }
        if (tab != 7 && tab != 0 && !d.log.isEmpty())
            c.drawText(textRenderer, textRenderer.trimToWidth(d.log.get(d.log.size() - 1), 320), px + 112, py + H - 16, 0xE0A040, false);
        super.render(c, mx, my, delta);
    }

    @Override public boolean shouldPause() { return false; }
}
