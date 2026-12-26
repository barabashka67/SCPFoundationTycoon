package dev.scp.tycoon.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public final class SkinHelper {
    private static final Identifier TEX = new Identifier("scptycoon", "custom_skin");
    private static Identifier id;
    private static boolean slim, loaded;

    private SkinHelper() { }

    public static Identifier get(UUID profileId) {
        MinecraftClient mc = MinecraftClient.getInstance();
        UUID self = mc.getSession().getUuidOrNull();
        if (self == null || !self.equals(profileId)) return null;
        if (!loaded) load(mc);
        return id;
    }

    public static boolean isSlim() { return slim; }

    public static void reload() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (id != null) { mc.getTextureManager().destroyTexture(TEX); id = null; }
        loaded = false;
    }

    private static void load(MinecraftClient mc) {
        loaded = true;
        Path dir = mc.runDirectory.toPath();
        Path p = dir.resolve("scp_skin.png");
        if (!Files.exists(p)) return;
        try (InputStream in = Files.newInputStream(p)) {
            NativeImage img = NativeImage.read(in);
            if (img.getWidth() != 64 || img.getHeight() != 64) { img.close(); return; }
            mc.getTextureManager().registerTexture(TEX, new NativeImageBackedTexture(img));
            slim = Files.exists(dir.resolve("scp_skin_slim.flag"));
            id = TEX;
        } catch (Exception ignored) { }
    }
}
