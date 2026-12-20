package dev.scpfoundation.client;

import dev.scpfoundation.network.BuildActionPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class FoundationMenuScreen extends Screen {
    public FoundationMenuScreen() {
        super(Text.literal("Центр управления Фондом"));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = this.height / 2 - 92;
        addDrawableChild(ButtonWidget.builder(Text.literal("ПОСТРОИТЬ СТАРТОВЫЙ КОМПЛЕКС"),
            b -> build(0, 0)).dimensions(cx - 145, y, 290, 30).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("КОМНАТА 7 × 7"),
            b -> build(1, 7)).dimensions(cx - 145, y + 40, 140, 30).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("КОМНАТА 11 × 11"),
            b -> build(1, 11)).dimensions(cx + 5, y + 40, 140, 30).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("КОМНАТА 15 × 15"),
            b -> build(1, 15)).dimensions(cx - 145, y + 80, 140, 30).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("ЗАКРЫТЬ"),
            b -> close()).dimensions(cx + 5, y + 80, 140, 30).build());
    }

    private void build(int action, int size) {
        if (client != null && client.getNetworkHandler() != null) {
            ClientPlayNetworking.send(new BuildActionPayload(action, size));
            close();
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "SCP FOUNDATION // ЦЕНТР УПРАВЛЕНИЯ",
            width / 2, height / 2 - 132, 0xFFE8EAED);
        context.drawCenteredTextWithShadow(textRenderer,
            "Выберите объект — строительство начнётся рядом с вами.",
            width / 2, height / 2 - 108, 0xFF9AA3AD);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return true;
    }
}
