package dev.scp.tycoon.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class WorldSelectScreen extends Screen {
    private final Screen parent;
    private final List<String> worlds = new ArrayList<>();
    private String selected;
    private int scroll;
    public WorldSelectScreen(Screen parent) { super(Text.literal("Объекты Фонда")); this.parent = parent; }
    @Override protected void init() { refreshWorlds(); rebuild(); }
    private void refreshWorlds() {
        worlds.clear();
        Path saves = client.runDirectory.toPath().resolve("saves");
        try {
            if (Files.isDirectory(saves)) try (var stream = Files.list(saves)) {
                stream.filter(Files::isDirectory).filter(p -> Files.isRegularFile(p.resolve("level.dat")))
                    .map(p -> p.getFileName().toString()).sorted().forEach(worlds::add);
            }
        } catch (IOException ignored) { }
        if (selected == null || !worlds.contains(selected)) selected = worlds.isEmpty() ? null : worlds.get(0);
    }
    private void rebuild() {
        clearChildren();
        int x = width / 2 - 150, y = height / 2 - 72;
        for (int i = 0; i < 5; i++) {
            int at = scroll + i;
            if (at >= worlds.size()) break;
            String name = worlds.get(at);
            addDrawableChild(ButtonWidget.builder(Text.literal((name.equals(selected) ? "▶ " : "  ") + name),
                b -> { selected = name; rebuild(); }).dimensions(x, y + i * 25, 300, 22).build());
        }
        ButtonWidget play = ButtonWidget.builder(Text.literal("ИГРАТЬ"), b -> {
            if (selected != null) client.createIntegratedServerLoader().start(this, selected);
        }).dimensions(x, y + 132, 145, 24).build();
        play.active = selected != null; addDrawableChild(play);
        addDrawableChild(ButtonWidget.builder(Text.literal("СОЗДАТЬ МИР"), b -> CreateWorldScreen.create(client, this))
            .dimensions(x + 155, y + 132, 145, 24).build());
        ButtonWidget delete = ButtonWidget.builder(Text.literal("УДАЛИТЬ"), b -> {
            if (selected == null) return;
            String doomed = selected;
            client.setScreen(new ConfirmScreen(yes -> {
                if (yes) {
                    Path dir = client.runDirectory.toPath().resolve("saves").resolve(doomed);
                    try {
                        if (Files.isDirectory(dir)) try (var walk = Files.walk(dir)) {
                            walk.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) { } });
                        }
                    } catch (IOException ignored) { }
                }
                client.setScreen(new WorldSelectScreen(parent));
            }, Text.literal("Удалить мир?"), Text.literal("Мир «" + doomed + "» будет удалён без возможности восстановления."),
                Text.literal("Удалить"), Text.literal("Отмена")));
        }).dimensions(x, y + 160, 145, 22).build();
        delete.active = selected != null; addDrawableChild(delete);
        addDrawableChild(ButtonWidget.builder(Text.literal("НАЗАД"), b -> client.setScreen(parent))
            .dimensions(x + 155, y + 160, 145, 22).build());
        if (worlds.size() > 5) {
            addDrawableChild(ButtonWidget.builder(Text.literal("▲"), b -> { scroll = Math.max(0, scroll - 1); rebuild(); }).dimensions(x + 308, y, 22, 22).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("▼"), b -> { scroll = Math.min(worlds.size() - 5, scroll + 1); rebuild(); }).dimensions(x + 308, y + 25, 22, 22).build());
        }
    }
    @Override public void render(DrawContext c, int mx, int my, float delta) {
        renderBackground(c);
        c.fill(width / 2 - 180, height / 2 - 112, width / 2 + 180, height / 2 + 112, 0xE512151A);
        c.fill(width / 2 - 180, height / 2 - 112, width / 2 + 180, height / 2 - 109, 0xFFD53A32);
        c.drawCenteredTextWithShadow(textRenderer, "ВЫБОР ОБЪЕКТА", width / 2, height / 2 - 98, 0xFFF2F2F2);
        if (worlds.isEmpty()) c.drawCenteredTextWithShadow(textRenderer, "Сохранённых миров пока нет — создайте первый объект.", width / 2, height / 2 - 65, 0xFFB8BEC8);
        super.render(c, mx, my, delta);
    }
    @Override public boolean shouldPause() { return true; }
}
