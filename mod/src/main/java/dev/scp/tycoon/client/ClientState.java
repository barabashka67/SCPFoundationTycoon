package dev.scp.tycoon.client;

import dev.scp.tycoon.FoundationData;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import java.nio.file.Files;
import java.nio.file.Path;

final class ClientData {
    public static FoundationData cur;
    private ClientData() { }
}

/** Настройки интерфейса из scp_ui.json (их пишет лаунчер). */
final class UiConfig {
    public static boolean hud = true, hudAnim = true, autoJoin = false;
    public static String corner = "tl";
    public static float scale = 1f, opacity = 0.6f;
    public static int accent = 0xD93A2C;

    private UiConfig() { }

    public static void load() {
        try {
            Path p = MinecraftClient.getInstance().runDirectory.toPath().resolve("scp_ui.json");
            if (!Files.exists(p)) return;
            JsonObject o = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
            if (o.has("hud")) hud = o.get("hud").getAsBoolean();
            if (o.has("hudAnim")) hudAnim = o.get("hudAnim").getAsBoolean();
            if (o.has("autoJoin")) autoJoin = o.get("autoJoin").getAsBoolean();
            if (o.has("hudCorner")) corner = o.get("hudCorner").getAsString();
            if (o.has("hudScale")) scale = Math.max(0.5f, Math.min(2.5f, o.get("hudScale").getAsFloat()));
            if (o.has("hudOpacity")) opacity = Math.max(0.05f, Math.min(1f, o.get("hudOpacity").getAsFloat()));
            if (o.has("accent")) accent = Integer.parseInt(o.get("accent").getAsString().replace("#", ""), 16) & 0xFFFFFF;
        } catch (Exception ignored) { }
    }

    public static int accentArgb() { return 0xFF000000 | accent; }
}
