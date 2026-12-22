package dev.scp.tycoon.client;

import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.TextContent;
import net.minecraft.text.TranslatableTextContent;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;

public class ScpTycoonClient implements ClientModInitializer {
    private static final String WORLD = "SCP Foundation";
    private static KeyBinding openKey;
    private static int stage = 0, wait = 0;
    private static boolean done = false, nameSet = false;
    private static float hudT = 0f;

    @Override
    public void onInitializeClient() {
        openKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.scptycoon.console", GLFW.GLFW_KEY_K, "key.categories.scptycoon"));

        ClientPlayNetworking.registerGlobalReceiver(Net.STATE, (client, handler, buf, sender) -> {
            NbtCompound n = buf.readNbt();
            int tab = buf.readInt();
            client.execute(() -> {
                ClientData.cur = FoundationData.fromNbt(n);
                if (tab >= 0) client.setScreen(new ConsoleScreen(tab));
                else if (client.currentScreen instanceof ConsoleScreen cs) cs.refresh();
            });
        });

        UiConfig.load();
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(Renderers.BIPED, Renderers::bipedData);
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(Renderers.HELI, Renderers::heliData);
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(Renderers.SCP, Renderers::scpData);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(dev.scp.tycoon.ModEntities.SCP, Renderers.ScpRenderer::new);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(dev.scp.tycoon.ModEntities.STAFF, Renderers.StaffRenderer::new);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(dev.scp.tycoon.ModEntities.HELI, Renderers.HeliRenderer::new);
        ClientTickEvents.END_CLIENT_TICK.register(ScpTycoonClient::tick);

        // HUD (настраивается лаунчером: угол, размер, прозрачность, анимация)
        HudRenderCallback.EVENT.register((ctx, delta) -> {
            FoundationData d = ClientData.cur;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (d == null || mc.player == null || mc.options.hudHidden || !UiConfig.hud) return;
            var tr = mc.textRenderer;
            java.util.List<String> lines = new java.util.ArrayList<>();
            java.util.List<Integer> cols = new java.util.ArrayList<>();
            lines.add(FoundationData.fmt(d.money)); cols.add(0x55FF55);
            lines.add("Штат " + d.staff() + "  Кл.-D " + d.dclass + "  Охрана " + d.guards()); cols.add(0xFFFFFF);
            lines.add("Безопасность " + d.security + "%  Аном. " + d.anomalies() + "/" + d.capacity()); cols.add(0xFFD25A);
            lines.add("ОИ " + d.research + "  Ур." + d.level + "  День " + d.day); cols.add(0x6FB6FF);
            lines.add("Тревога: " + FoundationData.ALERTS[d.alert] + (d.outage > 0 ? "  БЛЭКАУТ" : d.riot > 0 ? "  БУНТ" : d.fire > 0 ? "  ПОЖАР" : "")); cols.add(new int[]{0x55FF55, 0xFFFF55, 0xFFAA00, 0xFF5555}[d.alert]);
            if (d.baseBuilt) {
                double dx = d.baseX - mc.player.getX(), dz = d.baseZ - mc.player.getZ(); int dist = (int) Math.sqrt(dx * dx + dz * dz);
                if (dist > 45) {
                    double ang = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYaw();
                    int dir = Math.floorMod((int) Math.round(ang / 45.0), 8);
                    String[] ar = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
                    lines.add("База: " + dist + " м " + ar[dir]); cols.add(0xFFE08A);
                }
            }
            int w = 150, h = 8 + lines.size() * 11;
            float sc = UiConfig.scale;
            int sw = (int) (mc.getWindow().getScaledWidth() / sc), sh = (int) (mc.getWindow().getScaledHeight() / sc);
            int x = UiConfig.corner.endsWith("r") ? sw - w - 8 : 8, y = UiConfig.corner.startsWith("b") ? sh - h - 8 : 8;
            if (UiConfig.hudAnim) { hudT = Math.min(1f, hudT + 0.06f); } else hudT = 1f;
            float e = 1f - (1f - hudT) * (1f - hudT);
            x += (int) ((UiConfig.corner.endsWith("r") ? 1 : -1) * (1 - e) * 40);
            ctx.getMatrices().push(); ctx.getMatrices().scale(sc, sc, 1f);
            int bgA = (int) (UiConfig.opacity * 255 * e) << 24;
            ctx.fill(x - 4, y - 4, x + w, y + h - 4, bgA);
            ctx.fill(x - 4, y - 4, x - 2, y + h - 4, UiConfig.accentArgb());
            for (int i = 0; i < lines.size(); i++) ctx.drawText(tr, lines.get(i), x, y + i * 11, cols.get(i), true);
            ctx.getMatrices().pop();
        });

        // Блокируем «чужие» режимы на титульном экране: мультиплеер и Realms
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof TitleScreen)) return;
            for (ClickableWidget b : Screens.getButtons(screen)) {
                TextContent c = b.getMessage().getContent();
                if (c instanceof TranslatableTextContent t) {
                    String k = t.getKey();
                    if (k.equals("menu.multiplayer") || k.equals("menu.online")) { b.visible = false; b.active = false; }
                }
            }
        });
    }

    private static boolean isKey(ClickableWidget w, String key) {
        return w.getMessage().getContent() instanceof TranslatableTextContent t && t.getKey().equals(key);
    }

    private static void tick(MinecraftClient mc) {
        while (openKey.wasPressed()) {
            if (mc.player != null && mc.currentScreen == null) {
                PacketByteBuf buf = PacketByteBufs.create();
                buf.writeInt(0);
                ClientPlayNetworking.send(Net.OPEN, buf);
            }
        }
        if (done) return;
        if (!UiConfig.autoJoin) { done = true; return; }
        Screen s = mc.currentScreen;

        if (stage == 0) {
            if (s instanceof TitleScreen) {
                if (++wait < 20) return;
                Path save = mc.runDirectory.toPath().resolve("saves").resolve(WORLD);
                if (Files.isDirectory(save)) {
                    done = true;
                    mc.createIntegratedServerLoader().start(s, WORLD); // мир уже есть — заходим
                } else {
                    stage = 1; wait = 0;
                    CreateWorldScreen.create(mc, s);                   // мира нет — создаём автоматически
                }
            }
        } else if (stage == 1 && s instanceof CreateWorldScreen) {
            if (++wait < 10) return;
            if (!nameSet) {
                for (ClickableWidget w : Screens.getButtons(s)) {
                    if (w instanceof TextFieldWidget tf) { tf.setText(WORLD); nameSet = true; break; }
                }
                return;
            }
            for (ClickableWidget w : Screens.getButtons(s)) {
                if (w instanceof ButtonWidget bw && isKey(bw, "selectWorld.create") && bw.active) {
                    done = true;
                    bw.onPress();
                    return;
                }
            }
        }
    }
}
