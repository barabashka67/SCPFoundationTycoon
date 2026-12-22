package dev.scp.tycoon.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class FoundationTitleScreen extends Screen {
    public FoundationTitleScreen() { super(Text.literal("SCP: Foundation Tycoon")); }
    @Override protected void init() {
        int x = width / 2 - 110, y = height / 2 - 12;
        addDrawableChild(ButtonWidget.builder(Text.literal("НАЧАТЬ"), b -> client.setScreen(new WorldSelectScreen(this))).dimensions(x, y, 220, 28).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("НАСТРОЙКИ"), b -> client.setScreen(new OptionsScreen(this, client.options))).dimensions(x, y + 36, 220, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("ВЫХОД"), b -> client.scheduleStop()).dimensions(x, y + 64, 220, 22).build());
    }
    @Override public void render(DrawContext c, int mx, int my, float delta) {
        renderBackground(c);
        int x = width / 2;
        c.fill(0, 0, width, height, 0xB9080A0D);
        c.fill(x - 230, height / 2 - 116, x + 230, height / 2 + 112, 0xE512151A);
        c.fill(x - 230, height / 2 - 116, x + 230, height / 2 - 112, 0xFFD53A32);
        c.drawCenteredTextWithShadow(textRenderer, "SCP: FOUNDATION", x, height / 2 - 96, 0xFFF2F2F2);
        c.drawCenteredTextWithShadow(textRenderer, "TYCOON", x, height / 2 - 74, 0xFFE53935);
        c.drawCenteredTextWithShadow(textRenderer, "СТРОЙ • ИССЛЕДУЙ • СОДЕРЖИ", x, height / 2 - 48, 0xFFB8BEC8);
        super.render(c, mx, my, delta);
    }
    @Override public boolean shouldPause() { return true; }
}
