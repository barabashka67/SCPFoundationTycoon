package dev.scp.tycoon.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.List;

/** Миры Фонда: выбрать, играть, создать, удалить. */
public class WorldsScreen extends Screen {
    private final Screen parent; private int sel = -1, page;
    private List<String> worlds;
    private TextFieldWidget nameField;
    private static String newName = "";

    public WorldsScreen(Screen parent) { super(Text.literal("Миры")); this.parent = parent; }

    @Override
    protected void init() {
        worlds = Worlds.list();
        int cx = width / 2, top = 56, per = 6, pages = Math.max(1, (worlds.size() + per - 1) / per);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < per; i++) {
            int idx = page * per + i; if (idx >= worlds.size()) break;
            final int ii = idx;
            ButtonWidget b = ButtonWidget.builder(Text.literal((idx == sel ? "▶ " : "") + worlds.get(idx)), x -> { sel = ii; clearAndInit(); }).dimensions(cx - 130, top + i * 22, 260, 20).build();
            b.active = idx != sel; addDrawableChild(b);
        }
        int by = top + per * 22 + 6;
        if (pages > 1) {
            addDrawableChild(ButtonWidget.builder(Text.literal("◀"), b -> { page = Math.max(0, page - 1); clearAndInit(); }).dimensions(cx - 130, by, 30, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("▶"), b -> { page = Math.min(pages - 1, page + 1); clearAndInit(); }).dimensions(cx + 100, by, 30, 20).build());
        }
        ButtonWidget play = ButtonWidget.builder(Text.literal("Играть"), b -> Worlds.play(this, worlds.get(sel))).dimensions(cx - 130, by + 26, 128, 20).build();
        play.active = sel >= 0 && sel < worlds.size(); addDrawableChild(play);
        ButtonWidget del = ButtonWidget.builder(Text.literal("Удалить"), b -> {
            String name = worlds.get(sel);
            client.setScreen(new ConfirmScreen(ok -> { if (ok) { Worlds.delete(name); sel = -1; } client.setScreen(this); },
                    Text.literal("Удалить мир?"), Text.literal("Мир «" + name + "» будет удалён безвозвратно.")));
        }).dimensions(cx + 2, by + 26, 128, 20).build();
        del.active = sel >= 0 && sel < worlds.size(); addDrawableChild(del);
        nameField = new TextFieldWidget(textRenderer, cx - 130, by + 54, 170, 20, Text.literal("Название"));
        nameField.setMaxLength(32); nameField.setText(newName); nameField.setChangedListener(s -> newName = s);
        addDrawableChild(nameField);
        addDrawableChild(ButtonWidget.builder(Text.literal("Создать мир"), b -> Worlds.create(this, newName)).dimensions(cx + 44, by + 54, 86, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> client.setScreen(parent)).dimensions(cx - 50, by + 82, 100, 20).build());
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        c.fillGradient(0, 0, width, height, 0xFF0B0B0E, 0xFF1A0E10);
        c.fill(width / 2 - 130, 40, width / 2 + 130, 42, UiConfig.accentArgb());
        c.drawCenteredTextWithShadow(textRenderer, "МИРЫ ФОНДА", width / 2, 26, 0xFFFFFF);
        if (worlds.isEmpty()) c.drawCenteredTextWithShadow(textRenderer, "Миров пока нет — создайте первый.", width / 2, 90, 0xAAAAAA);
        super.render(c, mx, my, delta);
        c.drawText(textRenderer, "Внизу: название нового мира и кнопка «Создать мир».", 8, height - 14, 0x777777, false);
    }

    @Override public void close() { client.setScreen(parent); }
}
