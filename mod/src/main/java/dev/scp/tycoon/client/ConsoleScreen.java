package dev.scp.tycoon.client;

import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

import java.util.List;

/** Главное меню Фонда: всё управление через кнопки, без команд. */
public class ConsoleScreen extends Screen {
    private static final String[] TABS = {"Обзор", "Персонал", "Содержание", "Исследования", "Совет О5", "Журнал", "Архив SCP", "Объект", "Запуск"};
    private static final int W = 430, H = 300;
    private int tab, px, py;

    public ConsoleScreen(int tab) {
        super(Text.literal("Консоль Директора"));
        this.tab = Math.max(0, Math.min(TABS.length - 1, tab));
    }

    public void refresh() { /* данные читаются из ClientData при отрисовке */ }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = (height - H) / 2;
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            ButtonWidget b = ButtonWidget.builder(Text.literal(TABS[i]), bt -> { tab = t; clearAndInit(); })
                    .dimensions(px + 8, py + 34 + i * 22, 100, 20).build();
            b.active = i != tab;
            addDrawableChild(b);
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b -> close())
                .dimensions(px + 8, py + H - 28, 92, 20).build());

        FoundationData d = ClientData.cur;
        if (d == null) return;
        switch (tab) {
            case 0 -> addDrawableChild(ButtonWidget.builder(Text.literal("Обновить скин"), b -> SkinHelper.reload())
                    .dimensions(px + 112, py + 190, 138, 20).build());
            case 1 -> {
                act(0, "Класс-D +1  $2K", 0);
                act(1, "Класс-D +10  $20K", 1);
                act(2, "Сотрудник  $12K", 2);
                act(3, "Отряд МОГ  $100K", 3);
                act(4, "Охрана +5%  $" + (d.securityCost() / 1000) + "K", 4);
            }
            case 2 -> {
                act(0, "Безопасный  $60K", 5);
                act(1, "Евклид  $200K (ур.2)", 6);
                act(2, "Кетер  $700K (ур.3)", 7);
            }
            case 3 -> {
                act(0, "Провести эксперимент", 8);
                act(1, "Ур. Фонда: " + d.levelCost() + " ОИ", 9);
            }
            case 4 -> act(0, "Запросить фонд О5", 10);
            case 6 -> {
                act(0, "Полевая экспедиция  $25K", 11);
                act(1, "Создать собственный SCP  $50K / 30 ОИ", 12);
                act(2, "Заказать поиск SCP  $30K", 34);
            }
            case 7 -> {
                act(0, "Восточное крыло  $85K", 20);
                act(1, "Камера содержания  $65K", 21);
                act(2, "Жилое крыло  $55K", 22);
                act(3, "Улучшить питание  $90K+", 23);
                act(4, "Сменить стиль  $15K", 24);
            }
            case 8 -> {
                act(0, d.starterDDelivered ? "Класс-D доставлены" : "БЕСПЛАТНО: вертолёт +6", 30);
                act(1, d.starterSectorBuilt ? "Сектор построен" : "БЕСПЛАТНО: первый сектор", 31);
                act(2, d.starterWorkersHired ? "Сотрудники наняты" : "БЕСПЛАТНО: 3 сотрудника", 32);
                act(3, d.starterCameraInstalled ? "CCTV установлена" : "БЕСПЛАТНО: первая CCTV", 33);
            }
            default -> { }
        }
    }

    private void act(int slot, String label, int action) {
        int col = slot % 2, row = slot / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> send(action))
                .dimensions(px + 112 + col * 142, py + 146 + row * 24, 138, 20).build());
    }

    private void send(int action) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeInt(action);
        ClientPlayNetworking.send(Net.ACTION, buf);
    }

    private void line(DrawContext c, int row, String s, int color) {
        c.drawText(textRenderer, s, px + 112, py + 36 + row * 12, color, false);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        renderBackground(c);
        c.fill(px - 2, py - 2, px + W + 2, py + H + 2, 0xFF7A1410);
        c.fill(px, py, px + W, py + H, 0xFF121214);
        c.fill(px, py, px + 108, py + H, 0xFF18181B);
        c.fill(px, py, px + W, py + 24, 0xFF1D1D21);
        c.fill(px, py + 24, px + W, py + 25, 0xFFC8221A);
        c.drawText(textRenderer, "SCP: FOUNDATION  —  КОНСОЛЬ ДИРЕКТОРА", px + 10, py + 8, 0xFFFFFF, false);

        FoundationData d = ClientData.cur;
        if (d == null) {
            c.drawText(textRenderer, "Нет данных. Подождите синхронизации...", px + 112, py + 40, 0xAAAAAA, false);
        } else {
            switch (tab) {
                case 0 -> {
                    line(c, 0, "Баланс: " + FoundationData.fmt(d.money), 0x55FF55);
                    line(c, 1, "Доход/день: +" + FoundationData.fmt(d.income()) + "   Расход: -" + FoundationData.fmt(d.upkeep()), 0xDDDDDD);
                    line(c, 2, "День: " + d.day + "     Уровень Фонда: " + d.level + "/5", 0xDDDDDD);
                    line(c, 3, "Сотрудники: " + d.staff + "/" + d.maxStaff() + "   Класс-D: " + d.dclass + "/" + d.maxDClass(), 0xDDDDDD);
                    line(c, 4, "Отряды МОГ: " + d.mtf + "/" + d.maxMtf() + "   Безопасность: " + d.security + "%", 0xDDDDDD);
                    line(c, 5, "Аномалии: " + d.safe + " Safe / " + d.euclid + " Euclid / " + d.keter + " Keter  (" + d.anomalies() + "/" + d.capacity() + ")", 0xFFD25A);
                    line(c, 6, "Очки исследований: " + d.research, 0x6FB6FF);
                    line(c, 7, "Доверие Совета О5: " + d.favor + "%", d.favor < 20 ? 0xFF5555 : 0xDDDDDD);
                    line(c, 8, "Прорывов: " + d.breaches + "   Потерь Класса-D: " + d.dclassDead, 0xAAAAAA);
                }
                case 1 -> {
                    line(c, 0, "Персонал и безопасность", 0xFFFFFF);
                    line(c, 1, "Сотрудники: " + d.staff + "/" + d.maxStaff() + "   Класс-D: " + d.dclass + "/" + d.maxDClass(), 0xDDDDDD);
                    line(c, 2, "Отряды МОГ: " + d.mtf + "/" + d.maxMtf(), 0xDDDDDD);
                    line(c, 3, "Безопасность: " + d.security + "%  (меньше прорывов)", 0xDDDDDD);
                    line(c, 4, "Баланс: " + FoundationData.fmt(d.money), 0x55FF55);
                }
                case 2 -> {
                    line(c, 0, "Содержание аномалий", 0xFFFFFF);
                    line(c, 1, "Камер занято: " + d.anomalies() + "/" + d.capacity(), 0xDDDDDD);
                    line(c, 2, "Safe: " + d.safe + "   Euclid: " + d.euclid + "   Keter: " + d.keter, 0xFFD25A);
                    line(c, 3, "Опасные объекты приносят больше, но чаще прорываются.", 0xAAAAAA);
                    line(c, 4, "Баланс: " + FoundationData.fmt(d.money), 0x55FF55);
                }
                case 3 -> {
                    line(c, 0, "Исследования", 0xFFFFFF);
                    line(c, 1, "Очки исследований: " + d.research, 0x6FB6FF);
                    line(c, 2, "Экспериментов проведено: " + d.experiments, 0xDDDDDD);
                    line(c, 3, "Эксперимент тратит 1 Класс-D (риск смерти).", 0xAAAAAA);
                    line(c, 4, "Уровень Фонда: " + d.level + "/5 — больше камер и лимитов.", 0xDDDDDD);
                }
                case 4 -> {
                    line(c, 0, "Совет О5", 0xFFFFFF);
                    line(c, 1, "Доверие: " + d.favor + "%", d.favor < 20 ? 0xFF5555 : 0x55FF55);
                    line(c, 2, "Следующий запрос: " + (d.o5Cooldown > 0 ? "через " + d.o5Cooldown + " дн." : "доступен"), 0xDDDDDD);
                    line(c, 3, "Фонд = доверие × $4K × уровень. Запрос снижает доверие.", 0xAAAAAA);
                    line(c, 4, "Эксперименты повышают доверие, прорывы — снижают.", 0xAAAAAA);
                }
                case 6 -> {
                    line(c, 0, "АРХИВ ОБНАРУЖЕННЫХ И СОЗДАННЫХ АНОМАЛИЙ", 0xFFFFFF);
                    line(c, 1, "Записей: " + d.scpArchive.size() + "   Собственных SCP: " + d.customScpCount, 0x6FB6FF);
                    line(c, 2, "Экспедиция ищет новый объект; создание расходует 30 ОИ.", 0xAAAAAA);
                    for (int i = 0; i < 10 && i < d.scpArchive.size(); i++) {
                        String entry = d.scpArchive.get(d.scpArchive.size() - 1 - i);
                        line(c, 4 + i, textRenderer.trimToWidth(entry, 278), entry.contains("Кастомный") ? 0xD9A7FF : 0xDDDDDD);
                    }
                }
                case 7 -> {
                    String[] styles = {"Бетонный комплекс", "Индустриальная сталь", "Светлый лабораторный"};
                    line(c, 0, "ОБЪЕКТ ФОНДА", 0xFFFFFF);
                    line(c, 1, "Статус: " + (d.facilityBuilt ? "Построен" : "Не создан"), 0x55FF55);
                    line(c, 2, "Уровень: " + d.level + "/5   Стиль: " + styles[Math.floorMod(d.facilityStyle, 3)], 0xDDDDDD);
                    line(c, 3, "Крылья: исследовательское " + (d.eastWing > 0 ? "есть" : "нет") + ", жилое " + (d.staffWing > 0 ? "есть" : "нет"), 0xDDDDDD);
                    line(c, 4, "Доп. камеры: " + d.extraChambers + "/5   Энергия: " + d.powerLevel + "/3", 0xDDDDDD);
                    line(c, 5, "Баланс: " + FoundationData.fmt(d.money), 0x55FF55);
                    line(c, 6, "Улучшения физически достраивают комплекс рядом с базой.", 0xAAAAAA);
                    line(c, 7, "Смена стиля перекрашивает стены, пол и крышу.", 0xAAAAAA);
                }
                case 8 -> {
                    line(c, 0, "ЗАПУСК ФОНДА — бесплатный стартовый пакет", 0xFFFFFF);
                    line(c, 1, "1. Доставьте шесть заключённых вертолётом.", 0xDDDDDD);
                    line(c, 2, "2. Постройте первый исследовательский сектор.", 0xDDDDDD);
                    line(c, 3, "3. Нанимайте первых трёх сотрудников.", 0xDDDDDD);
                    line(c, 4, "4. Установите первую камеру CCTV.", 0xDDDDDD);
                    line(c, 5, "Все следующие закупки и расширения платные.", 0xAAAAAA);
                }
                default -> {
                    List<String> log = d.log;
                    for (int i = 0; i < 14 && i < log.size(); i++) {
                        String s = log.get(log.size() - 1 - i);
                        line(c, i, textRenderer.trimToWidth(s, 280), s.contains("ПРОРЫВ") || s.contains("ИНЦИДЕНТ") ? 0xFF6666 : 0xCCCCCC);
                    }
                }
            }
            if (tab != 5 && tab != 0 && tab != 6 && tab != 7 && tab != 8 && !d.log.isEmpty()) {
                String last = d.log.get(d.log.size() - 1);
                c.drawText(textRenderer, textRenderer.trimToWidth(last, 280), px + 112, py + H - 16, 0xE0A040, false);
            }
        }
        super.render(c, mx, my, delta);
    }

    @Override
    public boolean shouldPause() { return false; }
}
