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

/** Работа с мирами: список, запуск, создание (через стандартный экран, автоматически) и удаление. */
public final class Worlds {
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
