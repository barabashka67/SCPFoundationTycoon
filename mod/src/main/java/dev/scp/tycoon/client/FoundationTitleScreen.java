package dev.scp.tycoon.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.List;

/** Главное меню игры: НАЧАТЬ (миры), Настройки, Выход. */
public class FoundationTitleScreen extends Screen {
    private long t0 = System.currentTimeMillis();

    public FoundationTitleScreen() { super(Text.literal("SCP: Foundation Tycoon")); }

    @Override
    protected void init() {
        int cx = width / 2, y = height / 2 - 10;
        List<String> worlds = Worlds.list();
        if (!worlds.isEmpty())
            addDrawableChild(ButtonWidget.builder(Text.literal("ПРОДОЛЖИТЬ: " + worlds.get(0)), b -> Worlds.play(this, worlds.get(0))).dimensions(cx - 100, y - 26, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("НАЧАТЬ"), b -> client.setScreen(new WorldsScreen(this))).dimensions(cx - 100, y, 200, 24).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Настройки"), b -> client.setScreen(new OptionsScreen(this, client.options))).dimensions(cx - 100, y + 30, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Выход"), b -> client.scheduleStop()).dimensions(cx - 100, y + 56, 200, 20).build());
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        int acc = UiConfig.accentArgb();
        c.fillGradient(0, 0, width, height, 0xFF0B0B0E, 0xFF1A0E10);
        long t = System.currentTimeMillis() - t0;
        for (int i = 0; i < 30; i++) { // медленно плывущие красные частицы
            int x = (i * 97) % width, y = (int) (height - ((t / 20 + i * 53) % (height + 20)));
            c.fill(x, y, x + 2, y + 2, (acc & 0xFFFFFF) | ((40 + (i * 7) % 60) << 24));
        }
        int sy = (int) ((t / 12) % (height + 80)) - 40;
        c.fillGradient(0, sy - 20, width, sy + 20, 0x00000000, (acc & 0xFFFFFF) | 0x18000000);
        c.fill(width / 2 - 100, height / 2 - 80, width / 2 + 100, height / 2 - 78, acc);
        c.getMatrices().push(); c.getMatrices().scale(2.6f, 2.6f, 1f);
        c.drawCenteredTextWithShadow(textRenderer, "SCP: FOUNDATION", (int) (width / 2 / 2.6f), (int) ((height / 2 - 128) / 2.6f), 0xF2F2F5);
        c.getMatrices().pop();
        c.getMatrices().push(); c.getMatrices().scale(3.4f, 3.4f, 1f);
        c.drawCenteredTextWithShadow(textRenderer, "TYCOON", (int) (width / 2 / 3.4f), (int) ((height / 2 - 100) / 3.4f), acc);
        c.getMatrices().pop();
        c.drawCenteredTextWithShadow(textRenderer, "Строй · Исследуй · Содержи", width / 2, height / 2 - 70, 0xAAAAAA);
        c.drawText(textRenderer, "v2.0  ·  Minecraft 1.20.1  ·  Fabric", 8, height - 14, 0x666666, false);
        super.render(c, mx, my, delta);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
}
