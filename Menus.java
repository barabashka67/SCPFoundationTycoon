package dev.scp.tycoon.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.TranslatableTextContent;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.text.Text;

/** Работа с мирами: список, запуск, создание (через стандартный экран, автоматически) и удаление. */
final class Worlds {
    private static String pending; private static int wait; private static boolean nameSet;
    private Worlds() { }

    private static Path saves() { return MinecraftClient.getInstance().runDirectory.toPath().resolve("saves"); }

    /** Имена миров (папок), новые сверху. */
    public static List<String> list() {
        List<String> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(saves())) {
            s.filter(p -> Files.isDirectory(p) && Files.exists(p.resolve("level.dat")))
                    .sorted(Comparator.comparingLong((Path p) -> p.resolve("level.dat").toFile().lastModified()).reversed())
                    .forEach(p -> out.add(p.getFileName().toString()));
        } catch (IOException ignored) { }
        return out;
    }

    public static void play(Screen parent, String name) {
        MinecraftClient.getInstance().createIntegratedServerLoader().start(parent, name);
    }

    public static boolean delete(String name) {
        Path dir = saves().resolve(name);
        if (!dir.normalize().startsWith(saves().normalize()) || !Files.isDirectory(dir)) return false;
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.delete(p); } catch (IOException ignored) { } });
            return true;
        } catch (IOException e) { return false; }
    }

    public static String uniqueName(String base) {
        String n = base.trim().isEmpty() ? "SCP Foundation" : base.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        String cand = n; int i = 2;
        while (Files.exists(saves().resolve(cand))) cand = n + " " + i++;
        return cand;
    }

    /** Запускает создание мира: открывает стандартный экран и сам нажимает «Создать». */
    public static void create(Screen parent, String name) {
        pending = uniqueName(name); wait = 0; nameSet = false;
        CreateWorldScreen.create(MinecraftClient.getInstance(), parent);
    }

    public static void tick(MinecraftClient mc) {
        if (pending == null) return;
        Screen s = mc.currentScreen;
        if (!(s instanceof CreateWorldScreen)) { if (++wait > 600) pending = null; return; }
        if (++wait < 10) return;
        if (!nameSet) {
            for (ClickableWidget w : Screens.getButtons(s)) if (w instanceof TextFieldWidget tf) { tf.setText(pending); nameSet = true; break; }
            return;
        }
        for (ClickableWidget w : Screens.getButtons(s)) {
            if (w instanceof ButtonWidget bw && bw.active && bw.getMessage().getContent() instanceof TranslatableTextContent t && t.getKey().equals("selectWorld.create")) {
                pending = null; bw.onPress(); return;
            }
        }
    }

    public static boolean isTitle(Screen s) { return s != null && s.getClass() == TitleScreen.class; }
}

/** Общие элементы оформления: скруглённые панели. */
final class Ui {
    static final int BG = 0xF20E0E12, PANEL = 0xFF17171C, CARD = 0xFF202027, CARD_HOVER = 0xFF2B2B34, TEXT = 0xFFF2F2F5, MUTED = 0xFF8C8D99;
    private Ui() { }
    static void round(DrawContext c, int x1, int y1, int x2, int y2, int color) {
        c.fill(x1 + 2, y1, x2 - 2, y1 + 1, color); c.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 2, color);
        c.fill(x1, y1 + 2, x2, y2 - 2, color);
        c.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, color); c.fill(x1 + 2, y2 - 1, x2 - 2, y2, color);
    }
    /** Фон в стиле лаунчера: ночное небо, ромб-луна, силуэт комплекса. */
    static void backdrop(DrawContext c, int w, int h) {
        c.fillGradient(0, 0, w, h, 0xFF15151C, 0xFF08080A);
        long t = System.currentTimeMillis();
        for (int i = 0; i < 70; i++) {
            int x = (i * 137 + 31) % Math.max(1, w), y = (i * 89) % Math.max(1, h * 2 / 3);
            int a = 40 + (int) (80 * (0.5 + 0.5 * Math.sin(t / 600.0 + i)));
            c.fill(x, y, x + 1, y + 1, (a << 24) | 0xFFFFFF);
        }
        int mx = w * 3 / 4, my = h / 4 + (int) (3 * Math.sin(t / 900.0));
        for (int r = 16; r >= 0; r--) c.fill(mx - (16 - r), my + r - 16, mx + (16 - r), my + r - 15, 0xFFF4F6FF);
        for (int r = 1; r <= 16; r++) c.fill(mx - (16 - r), my + r - 1, mx + (16 - r), my + r, 0xFFF4F6FF);
        for (int x = 0, i = 0; x < w; x += 26, i++) {
            int bh = 24 + (i * 37) % 50;
            c.fill(x, h - bh, x + 24, h, 0xFF0C0C11);
            if (i % 3 == 0) c.fill(x + 11, h - bh - 3, x + 13, h - bh - 1, UiConfig.accentArgb());
        }
    }
}

/** Плоская кнопка-карточка с плавным наведением и необязательной второй строкой. */
class Flat extends ButtonWidget {
    private final String sub; private final boolean primary; boolean selected; private float hover;

    Flat(int x, int y, int w, int h, String title, String sub, boolean primary, PressAction action) {
        super(x, y, w, h, Text.literal(title), action, DEFAULT_NARRATION_SUPPLIER);
        this.sub = sub; this.primary = primary;
    }

    public void renderButton(DrawContext c, int mouseX, int mouseY, float delta) {
        hover = Math.max(0f, Math.min(1f, hover + (isSelected() && active ? 0.15f : -0.1f)));
        var tr = MinecraftClient.getInstance().textRenderer;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight(), acc = UiConfig.accentArgb();
        int bg = primary ? 0xFFF2F2F5 : selected ? (acc & 0xFFFFFF) | 0x55000000 : hover > 0.5f ? Ui.CARD_HOVER : Ui.CARD;
        if (hover > 0) Ui.round(c, x - 1, y - 1, x + w + 1, y + h + 1, ((int) (hover * 150) << 24) | (acc & 0xFFFFFF));
        Ui.round(c, x, y, x + w, y + h, bg);
        if (selected) c.fill(x, y + 4, x + 2, y + h - 4, acc);
        int col = !active ? 0xFF66666E : primary ? 0xFF15151A : Ui.TEXT;
        String title = tr.trimToWidth(getMessage().getString(), w - 10);
        if (sub == null || sub.isEmpty()) c.drawText(tr, title, x + (w - tr.getWidth(title)) / 2, y + (h - 8) / 2, col, false);
        else {
            c.drawText(tr, title, x + 7, y + h / 2 - 9, col, false);
            c.drawText(tr, tr.trimToWidth(sub, w - 10), x + 7, y + h / 2 + 2, active ? (primary ? 0xFF55555C : Ui.MUTED) : 0xFF55555C, false);
        }
    }
}

/** Главное меню игры. */
class FoundationTitleScreen extends Screen {
    FoundationTitleScreen() { super(Text.literal("SCP: Foundation Tycoon")); }

    @Override
    protected void init() {
        int x = Math.max(16, width / 10), y = height / 2 - 20;
        List<String> worlds = Worlds.list();
        addDrawableChild(new Flat(x, y, 190, 34, "▶  НАЧАТЬ", null, true, b -> client.setScreen(new WorldsScreen(this))));
        int yy = y + 40;
        if (!worlds.isEmpty()) { addDrawableChild(new Flat(x, yy, 190, 28, "Продолжить", worlds.get(0), false, b -> Worlds.play(this, worlds.get(0)))); yy += 32; }
        addDrawableChild(new Flat(x, yy, 93, 22, "Настройки", null, false, b -> client.setScreen(new OptionsScreen(this, client.options))));
        addDrawableChild(new Flat(x + 97, yy, 93, 22, "Выход", null, false, b -> client.scheduleStop()));
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        Ui.backdrop(c, width, height);
        int x = Math.max(16, width / 10), y = height / 2 - 20;
        c.getMatrices().push(); c.getMatrices().translate(x, Math.max(8, y - 62), 0); c.getMatrices().scale(2.4f, 2.4f, 1f);
        c.drawText(textRenderer, "SCP: FOUNDATION", 0, 0, Ui.TEXT, false);
        c.drawText(textRenderer, "TYCOON", 0, 11, UiConfig.accentArgb(), false);
        c.getMatrices().pop();
        c.drawText(textRenderer, "Строй · Исследуй · Содержи", x, y - 10, Ui.MUTED, false);
        c.drawText(textRenderer, "v2.2  ·  1.20.1  ·  Fabric", 8, height - 12, 0xFF55555C, false);
        super.render(c, mx, my, delta);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
}

/** Миры Фонда: выбрать, играть, создать, удалить. */
class WorldsScreen extends Screen {
    private final Screen parent; private int sel = 0, page;
    private List<String> worlds;
    private static String newName = "";

    WorldsScreen(Screen parent) { super(Text.literal("Миры")); this.parent = parent; }

    private int per() { return Math.max(2, Math.min(6, (height - 140) / 23)); }

    @Override
    protected void init() {
        worlds = Worlds.list();
        int cx = width / 2, top = 30, per = per(), pages = Math.max(1, (worlds.size() + per - 1) / per);
        page = Math.min(page, pages - 1); sel = Math.min(sel, worlds.size() - 1); if (sel < 0 && !worlds.isEmpty()) sel = 0;
        for (int i = 0; i < per; i++) {
            int idx = page * per + i; if (idx >= worlds.size()) break;
            Flat b = new Flat(cx - 130, top + i * 23, 260, 21, worlds.get(idx), null, false, x -> { sel = idx; clearAndInit(); });
            b.selected = idx == sel; addDrawableChild(b);
        }
        int by = top + per * 23 + 4;
        if (pages > 1) {
            addDrawableChild(new Flat(cx - 156, top, 22, 21, "◀", null, false, b -> { page = Math.max(0, page - 1); clearAndInit(); }));
            addDrawableChild(new Flat(cx + 134, top, 22, 21, "▶", null, false, b -> { page = Math.min(pages - 1, page + 1); clearAndInit(); }));
        }
        Flat play = new Flat(cx - 130, by, 172, 22, "▶  Играть", null, true, b -> Worlds.play(this, worlds.get(sel)));
        play.active = sel >= 0; addDrawableChild(play);
        Flat del = new Flat(cx + 46, by, 84, 22, "Удалить", null, false, b -> {
            String name = worlds.get(sel);
            client.setScreen(new ConfirmScreen(ok -> { if (ok) { Worlds.delete(name); sel = 0; } client.setScreen(this); },
                    Text.literal("Удалить мир?"), Text.literal("Мир «" + name + "» будет удалён безвозвратно.")));
        });
        del.active = sel >= 0; addDrawableChild(del);
        TextFieldWidget field = new TextFieldWidget(textRenderer, cx - 129, by + 37, 170, 18, Text.literal("Название мира"));
        field.setMaxLength(32); field.setText(newName); field.setChangedListener(s -> newName = s); addDrawableChild(field);
        addDrawableChild(new Flat(cx + 46, by + 36, 84, 20, "Создать", null, false, b -> Worlds.create(this, newName)));
        addDrawableChild(new Flat(cx - 45, by + 62, 90, 20, "Назад", null, false, b -> client.setScreen(parent)));
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        Ui.backdrop(c, width, height);
        int cx = width / 2, by = 30 + per() * 23 + 4;
        Ui.round(c, cx - 162, 8, cx + 162, by + 88, 0xEE121216);
        c.drawCenteredTextWithShadow(textRenderer, "МИРЫ ФОНДА", cx, 16, Ui.TEXT);
        if (worlds.isEmpty()) c.drawCenteredTextWithShadow(textRenderer, "Миров пока нет — создайте первый.", cx, 50, Ui.MUTED);
        c.drawText(textRenderer, "Новый мир (название):", cx - 129, by + 26, Ui.MUTED, false);
        super.render(c, mx, my, delta);
    }

    @Override public void close() { client.setScreen(parent); }
}
